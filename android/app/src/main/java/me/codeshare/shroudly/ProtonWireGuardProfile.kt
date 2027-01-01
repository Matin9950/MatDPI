package me.codeshare.shroudly

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.InetAddress
import java.security.KeyStore
import java.util.Base64 as JBase64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Validated WireGuard profile and encrypted local storage for Proton manual configs. */
object ProtonWireGuardProfile {
    private const val PREFS = "proton_wireguard_secure"
    private const val VALUE = "encrypted_profile"
    private const val ALIAS = "matdpi.proton.wireguard.profile.v1"

    data class Summary(val endpoint: String, val address: String)
    data class Prefix(val address: InetAddress, val length: Int)
    data class Peer(
        val publicKey: String,
        val presharedKey: String?,
        val endpointHost: String,
        val endpointPort: Int,
        val allowedIps: List<Prefix>,
        val keepalive: Int?,
    )
    data class Parsed(
        val privateKey: String,
        val addresses: List<Prefix>,
        val dns: List<String>,
        val mtu: Int?,
        val peer: Peer,
    )

    fun validate(raw: String): Summary {
        val parsed = parse(raw)
        return Summary("${parsed.peer.endpointHost}:${parsed.peer.endpointPort}",
            parsed.addresses.joinToString(", ") { "${it.address.hostAddress}/${it.length}" })
    }

    /** Parse the supported WireGuard subset without resolving hostnames or logging secrets. */
    fun parse(raw: String): Parsed {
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
        fun key(value: String?, name: String): String {
            val encoded = value ?: error("Missing $name.")
            val decoded = try { JBase64.getDecoder().decode(encoded) }
                catch (_: IllegalArgumentException) { error("Invalid $name.") }
            require(decoded.size == 32 && JBase64.getEncoder().encodeToString(decoded) == encoded) {
                "Invalid $name length or encoding."
            }
            return encoded
        }
        fun prefixes(value: String?, name: String): List<Prefix> {
            val rawValues = value ?: error("Missing $name.")
            val values = rawValues.split(",").map { it.trim() }
            require(values.isNotEmpty() && values.all { it.isNotEmpty() }) { "Invalid $name." }
            return values.map { item ->
                val slash = item.lastIndexOf('/')
                require(slash > 0 && slash < item.lastIndex) { "Invalid $name prefix." }
                val host = item.substring(0, slash)
                require(host.matches(Regex("[0-9.]+")) || host.contains(':') && host.matches(Regex("[0-9a-fA-F:]+"))) {
                    "Invalid $name address."
                }
                val ip = try { InetAddress.getByName(host) } catch (_: Exception) { error("Invalid $name address.") }
                val length = item.substring(slash + 1).toIntOrNull() ?: error("Invalid $name prefix.")
                require(length in 0..(if (ip.address.size == 4) 32 else 128)) { "Invalid $name prefix length." }
                Prefix(ip, length)
            }
        }
        val privateKey = key(a["privatekey"], "PrivateKey")
        val publicKey = key(p["publickey"], "PublicKey")
        val presharedKey = p["presharedkey"]?.let { key(it, "PresharedKey") }
        val addresses = prefixes(a["address"], "Address")
        require(addresses.any { it.address.hostAddress == "10.2.0.2" && it.length == 32 }) {
            "This ProTUN SDK revision requires tunnel address 10.2.0.2/32."
        }
        require(presharedKey == null) {
            "This ProTUN SDK revision does not expose WireGuard PresharedKey support."
        }
        val dns = a["dns"]?.split(",")?.map { it.trim() } ?: emptyList()
        require(dns.all { host ->
            host.matches(Regex("[0-9.]+")) || host.contains(':') && host.matches(Regex("[0-9a-fA-F:]+"))
        }) { "DNS must contain IP addresses." }
        dns.forEach { host ->
            val ip = try { InetAddress.getByName(host) } catch (_: Exception) { error("Invalid DNS address.") }
            require((host.contains(':') && ip.address.size == 16) || (!host.contains(':') && ip.address.size == 4)) {
                "Invalid DNS address."
            }
        }
        val mtu = a["mtu"]?.toIntOrNull()?.also { require(it in 576..9000) { "Invalid MTU." } }
        val listenPort = a["listenport"]?.toIntOrNull()
        require(listenPort == null || listenPort in 1..65535) { "Invalid ListenPort." }
        val allowed = prefixes(p["allowedips"], "AllowedIPs")
        val endpoint = p["endpoint"] ?: error("Missing Endpoint.")
        val endpointMatch = Regex("^(\\[[0-9a-fA-F:]+]|[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?):([0-9]{1,5})$").matchEntire(endpoint)
            ?: error("Invalid Endpoint.")
        val endpointHost = endpointMatch.groupValues[1].removePrefix("[").removeSuffix("]")
        val endpointPort = endpointMatch.groupValues[2].toIntOrNull() ?: error("Invalid endpoint port.")
        require(endpointPort in 1..65535) { "Invalid endpoint port." }
        val keepalive = p["persistentkeepalive"]?.toIntOrNull()
        require(keepalive == null || keepalive in 0..65535) { "Invalid PersistentKeepalive." }
        require(a.keys.all { it in setOf("privatekey", "address", "dns", "mtu", "listenport") }) {
            "Unsupported interface setting."
        }
        require(p.keys.all { it in setOf("publickey", "presharedkey", "allowedips", "endpoint", "persistentkeepalive") }) {
            "Unsupported peer setting."
        }
        return Parsed(privateKey, addresses, dns, mtu,
            Peer(publicKey, presharedKey, endpointHost, endpointPort, allowed, keepalive))
    }

    fun isConfigured(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(VALUE)

    fun save(ctx: Context, raw: String) {
        parse(raw)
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

    fun delete(ctx: Context) {
        check(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(VALUE).commit())
    }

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
