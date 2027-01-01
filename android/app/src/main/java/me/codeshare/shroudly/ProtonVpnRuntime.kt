package me.codeshare.shroudly

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.VpnService
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.proton.vpn.core.api.Dependencies
import me.proton.vpn.core.api.ForegroundServiceNotificationFactory
import me.proton.vpn.core.api.Logger
import me.proton.vpn.core.api.ProtonVpnConnectionManager
import me.proton.vpn.core.api.ProtonVpnCore
import me.proton.vpn.core.api.SystemEventHandler
import me.proton.vpn.core.api.VpnConnectionState
import me.proton.vpn.core.api.VpnDisconnectError
import me.proton.vpn.core.api.VpnState
import uniffi.protun.LogLevel
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

/** Initializes the official Proton core once, before its VpnService can be restored by Android. */
class ShroudlyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ProtonVpnRuntime.initialize(this)
    }
}

object ProtonVpnRuntime {
    private const val PREFS = "proton_runtime"
    private const val WANTED = "connection_wanted"
    private const val CHANNEL = "proton_connection"
    private const val NOTIFICATION_ID = 42
    private val scope: CoroutineScope = MainScope()
    @Volatile private var core: ProtonVpnCore? = null

    fun initialize(context: Context): ProtonVpnConnectionManager {
        core?.let { return it.connectionManager }
        synchronized(this) {
            core?.let { return it.connectionManager }
            val app = context.applicationContext
            val logger = Logger { _, message ->
                // Proton diagnostics may contain WireGuard key material. Redact
                // canonical 32-byte Base64 keys before forwarding to logcat.
                val safeMessage = message.replace(Regex("[A-Za-z0-9+/]{43}="), "[redacted-key]")
                Log.i("MatDPI.Proton", safeMessage)
            }
            val created = ProtonVpnCore.create(
                context = app,
                logger = logger,
                persistentCacheCipher = ProtonCacheCipher,
                includeNativeLogs = false,
                initDependencies = { vpn ->
                    ensureNotificationChannel(app)
                    Dependencies(
                        notificationFactory = ProtonNotificationFactory(),
                        systemEventHandler = object : SystemEventHandler {
                            override fun onProcessRestored() {
                                reconnectSaved(app, vpn.connectionManager)
                            }
                            override fun onAlwaysOnEnabled() {
                                reconnectSaved(app, vpn.connectionManager, force = true)
                            }
                        },
                    )
                },
            )
            core = created
            // If Android revokes Proton because the user starts MatDPI (or
            // another VPN), do not auto-restore Proton over the new VPN.
            scope.launch {
                created.connectionManager.state.collect { state ->
                    val disconnected = state.connectionState as? VpnConnectionState.Disconnected
                    if (disconnected?.error == VpnDisconnectError.ServiceRevoked) {
                        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                            .edit().putBoolean(WANTED, false).apply()
                    }
                }
            }
            return created.connectionManager
        }
    }

    fun connectionManager(context: Context): ProtonVpnConnectionManager = initialize(context)

    fun connect(context: Context, onError: (String) -> Unit = {}) {
        val app = context.applicationContext
        scope.launch {
            // Profile decryption and endpoint DNS resolution may involve disk
            // and network I/O; keep both off the main thread.
            val config = try {
                withContext(Dispatchers.IO) {
                    val raw = ProtonWireGuardProfile.read(app)
                        ?: throw IllegalStateException(app.getString(R.string.protonProfileAdd))
                    require(raw.isNotBlank()) { app.getString(R.string.protonProfileAdd) }
                    ProtonWireGuardProfile.parse(raw).toInitialConfig()
                }
            } catch (e: Exception) {
                onError(e.message ?: app.getString(R.string.protonError))
                return@launch
            }
            val manager = initialize(app)
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(WANTED, true).apply()
            try {
                // Android permits one active VPN interface. Stop MatDPI's own
                // service first and wait for its TUN to be released.
                if (Protection.state != Protection.State.OFF) {
                    if (Protection.proxyOnly) {
                        // The proxy engine is not a VPN, but its unprotected
                        // sockets would otherwise be captured by ProTUN and loop.
                        ShroudlyProxyService.stop(app, "switching to Proton VPN")
                    } else {
                        ShroudlyVpnService.stop(app, "switching to Proton VPN")
                    }
                    withTimeout(15_000) {
                        while (Protection.state != Protection.State.OFF) delay(50)
                    }
                }
                manager.connect(config)
            } catch (e: Exception) {
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(WANTED, false).apply()
                onError(e.message ?: "Could not start Proton VPN.")
            }
        }
    }

    fun disconnect(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(WANTED, false).apply()
        initialize(context).disconnect()
    }

    private fun reconnectSaved(context: Context, manager: ProtonVpnConnectionManager, force: Boolean = false) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!force && !prefs.getBoolean(WANTED, false)) return
        try {
            val raw = ProtonWireGuardProfile.read(context) ?: return
            manager.connect(ProtonWireGuardProfile.parse(raw).toInitialConfig())
            prefs.edit().putBoolean(WANTED, true).apply()
        } catch (e: Exception) {
            prefs.edit().putBoolean(WANTED, false).apply()
            Log.e("MatDPI.Proton", "Could not restore saved Proton profile", e)
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
    }

    private class ProtonNotificationFactory : ForegroundServiceNotificationFactory {
        override val notificationId: Int = NOTIFICATION_ID
        override fun buildNotification(context: Context, state: VpnState): Notification {
            val label = when (state.connectionState) {
                is VpnConnectionState.Connected -> context.getString(R.string.protonConnected)
                is VpnConnectionState.Connecting, is VpnConnectionState.ConnectingToLocalAgent ->
                    context.getString(R.string.protonConnecting)
                else -> context.getString(R.string.protonDisconnected)
            }
            return Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(label)
                .setOngoing(state.connectionState !is VpnConnectionState.Disconnected)
                .build()
        }
    }
}

/** AES-GCM cache cipher backed by Android Keystore; Proton must not persist secrets in plaintext. */
private object ProtonCacheCipher : me.proton.vpn.core.api.PersistentCacheCipher {
    private const val ALIAS = "matdpi.proton.cache.v1"

    override fun encrypt(data: ByteArray): Result<ByteArray> = runCatching {
        val nonce = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, nonce))
        nonce + cipher.doFinal(data)
    }

    override fun decrypt(data: ByteArray): Result<ByteArray> = runCatching {
        require(data.size >= 28) { "Invalid encrypted Proton cache." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        cipher.doFinal(data.copyOfRange(12, data.size))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}
