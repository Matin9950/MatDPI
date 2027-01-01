package me.codeshare.shroudly

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypted local storage and structural validation for a Proton WireGuard profile. */
object ProtonWireGuardProfile {
    private const val PREFS = "proton_wireguard_secure"
    private const val VALUE = "encrypted_profile"
    private const val ALIAS = "matdpi.proton.wireguard.profile.v1"

    data class Summary(val endpoint: String, val address: String)

    fun validate(raw: String): Summary {
        require(raw.isNotBlank() && raw.length <= 32768) { "Configuration is empty or too large." }
        val sections = linkedMapOf<String, MutableMap<String, String>>()
        var section = ""
        raw.lineSequence().forEach { line ->
            val v = line.trim()
            if (v.isEmpty() || v.startsWith("#") || v.startsWith(";")) return@forEach
            if (v.startsWith("[") && v.endsWith("]")) {
                section = v.substring(1, v.length - 1).lowercase()
                require(section == "interface" || section == "peer") { "Unsupported section." }
                require(section !in sections) { "Duplicate section." }
                sections[section] = linkedMapOf()
            } else {
                require(section.isNotEmpty()) { "Setting outside a section." }
                val i = v.indexOf('=')
                require(i > 0) { "Invalid configuration line." }
                val k = v.substring(0, i).trim().lowercase()
                val value = v.substring(i + 1).trim()
                require(value.isNotEmpty() && k !in sections.getValue(section)) { "Empty or duplicate setting." }
                sections.getValue(section)[k] = value
            }
        }
        val a = sections["interface"] ?: error("Missing [Interface].")
        val p = sections["peer"] ?: error("Missing [Peer].")
        fun key(value: String?, name: String) {
            val decoded = try { Base64.decode(value ?: error("Missing $name."), Base64.DEFAULT) }
                catch (_: IllegalArgumentException) { error("Invalid $name.") }
            require(decoded.size == 32) { "Invalid $name length." }
        }
        key(a["privatekey"], "PrivateKey")
        key(p["publickey"], "PublicKey")
        p["presharedkey"]?.let { key(it, "PresharedKey") }
        val address = a["address"] ?: error("Missing Address.")
        require(address.split(",").all { it.trim().matches(Regex("[0-9a-fA-F:.]+/[0-9]{1,3}")) }) { "Invalid Address." }
        require(!a["dns"].isNullOrBlank()) { "Missing DNS." }
        require(p["allowedips"]?.split(",")?.all { it.trim().matches(Regex("[0-9a-fA-F:.]+/[0-9]{1,3}")) } == true) { "Invalid AllowedIPs." }
        val endpoint = p["endpoint"] ?: error("Missing Endpoint.")
        require(endpoint.matches(Regex("(\\[[0-9a-fA-F:]+]|[A-Za-z0-9.-]+):[0-9]{1,5}"))) { "Invalid Endpoint." }
        val endpointPort = endpoint.substringAfterLast(':').toIntOrNull() ?: error("Invalid endpoint port.")
        require(endpointPort in 1..65535) { "Invalid endpoint port." }
        p["persistentkeepalive"]?.let { value ->
            val keepalive = value.toIntOrNull() ?: error("Invalid PersistentKeepalive.")
            require(keepalive in 0..65535) { "Invalid PersistentKeepalive." }
        }
        require(a.keys.all { it in setOf("privatekey", "address", "dns", "mtu", "listenport") }) { "Unsupported interface setting." }
        require(p.keys.all { it in setOf("publickey", "presharedkey", "allowedips", "endpoint", "persistentkeepalive") }) { "Unsupported peer setting." }
        return Summary(endpoint, address)
    }

    fun isConfigured(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(VALUE)

    fun save(ctx: Context, raw: String) {
        validate(raw)
        val nonce = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, nonce))
        val encrypted = nonce + cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
        check(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(VALUE, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }

    fun read(ctx: Context): String? {
        val value = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(VALUE, null) ?: return null
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        require(bytes.size > 28) { "Stored profile is damaged." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
    }

    fun delete(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(VALUE).commit() }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
}
