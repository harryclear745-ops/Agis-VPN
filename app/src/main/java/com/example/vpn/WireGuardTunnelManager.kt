package com.example.vpn

import android.content.Context
import android.content.Intent
import com.example.model.ProviderType
import com.example.model.TrafficStats
import com.example.model.VpnProfile
import com.example.model.VpnSettings
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.InetNetwork
import com.wireguard.config.Interface
import com.wireguard.config.Peer
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.util.UUID

class WireGuardTunnelManager(
    private val context: Context,
    private val onStateChanged: (Tunnel.State) -> Unit
) {
    private val backend: GoBackend by lazy { GoBackend(context.applicationContext) }

    private val activeTunnel = object : Tunnel {
        override fun getName(): String = "aegis0"
        override fun onStateChange(newState: Tunnel.State) {
            onStateChanged(newState)
        }
    }

    fun prepareVpnIntent(): Intent? = GoBackend.VpnService.prepare(context)

    fun currentState(): Tunnel.State = try {
        backend.getState(activeTunnel)
    } catch (_: Exception) {
        Tunnel.State.DOWN
    }

    suspend fun connect(profile: VpnProfile, settings: VpnSettings): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val config = buildWireGuardConfig(profile, settings)
                backend.setState(activeTunnel, Tunnel.State.UP, config)
                Unit
            }
        }

    suspend fun disconnect(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (backend.getState(activeTunnel) != Tunnel.State.DOWN) {
                backend.setState(activeTunnel, Tunnel.State.DOWN, null)
            }
            Unit
        }
    }

    fun readStatistics(): TrafficStats? {
        return try {
            if (backend.getState(activeTunnel) != Tunnel.State.UP) return null
            val stats = backend.getStatistics(activeTunnel)
            var latestHandshake = 0L
            for (peerKey in stats.peers()) {
                val peerStats = stats.peer(peerKey)
                if (peerStats != null && peerStats.latestHandshakeEpochMillis() > latestHandshake) {
                    latestHandshake = peerStats.latestHandshakeEpochMillis()
                }
            }
            TrafficStats(
                rxBytes = stats.totalRx(),
                txBytes = stats.totalTx(),
                latestHandshakeEpochMillis = latestHandshake
            )
        } catch (_: Exception) {
            null
        }
    }

    fun buildWireGuardConfig(profile: VpnProfile, settings: VpnSettings): Config {
        val interfaceBuilder = Interface.Builder()
            .parsePrivateKey(profile.privateKey.trim())

        val addressTokens = profile.addresses.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { settings.ipv6Enabled || !it.contains(":") }

        require(addressTokens.isNotEmpty()) {
            "Profile has no valid IPv4 interface address."
        }
        for (addr in addressTokens) {
            interfaceBuilder.addAddress(InetNetwork.parse(addr))
        }

        val dnsRaw = if (settings.useCustomDns && settings.dnsOverride.isNotBlank()) {
            settings.dnsOverride
        } else {
            profile.dnsServers
        }
        dnsRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { settings.ipv6Enabled || !it.contains(":") }
            .forEach { dnsHost ->
                interfaceBuilder.addDnsServer(InetAddress.getByName(dnsHost))
            }

        val effectiveMtu = settings.mtu.takeIf { it in 576..1500 } ?: profile.mtu
        if (effectiveMtu > 0) {
            interfaceBuilder.setMtu(effectiveMtu)
        }

        // Always exclude our own package? No, let our own package go through VPN so IP check reflects the real tunnel IP!
        // Only exclude user-selected split-tunnel packages.
        val excluded = settings.excludedPackages.filter { it.isNotBlank() && it != context.packageName }
        if (excluded.isNotEmpty()) {
            interfaceBuilder.excludeApplications(excluded)
        }

        val peerBuilder = Peer.Builder()
            .parsePublicKey(profile.peerPublicKey.trim())
            .parseEndpoint(profile.endpoint.trim())

        if (profile.presharedKey.isNotBlank()) {
            peerBuilder.parsePreSharedKey(profile.presharedKey.trim())
        }

        val allowedTokens = profile.allowedIps.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { settings.ipv6Enabled || !it.contains(":") }
            .ifEmpty { listOf("0.0.0.0/0") }

        for (cidr in allowedTokens) {
            peerBuilder.addAllowedIp(InetNetwork.parse(cidr))
        }

        if (profile.persistentKeepalive > 0) {
            peerBuilder.setPersistentKeepalive(profile.persistentKeepalive)
        }

        return Config.Builder()
            .setInterface(interfaceBuilder.build())
            .addPeer(peerBuilder.build())
            .build()
    }

    fun parseImportedConfig(
        rawText: String,
        fallbackName: String,
        countryCode: String = "",
        countryName: String = ""
    ): Result<VpnProfile> = runCatching {
        val stream = ByteArrayInputStream(rawText.toByteArray(StandardCharsets.UTF_8))
        val parsed = Config.parse(stream)
        val iface = parsed.`interface`
        val peer = parsed.peers.firstOrNull()
            ?: error("WireGuard config must contain at least one [Peer] block.")

        val privKey = iface.keyPair.privateKey.toBase64()
        val pubKey = iface.keyPair.publicKey.toBase64()
        val addresses = iface.addresses.joinToString(", ") { it.toString() }
        val dns = iface.dnsServers.joinToString(", ") { it.hostAddress ?: "" }
            .ifBlank { "1.1.1.1, 1.0.0.1" }
        val mtu = iface.mtu.orElse(1280)
        val endpoint = peer.endpoint.map { it.toString() }.orElse("")
        require(endpoint.isNotBlank()) { "Peer Endpoint is required." }

        val allowed = peer.allowedIps.joinToString(", ") { it.toString() }
            .ifBlank { "0.0.0.0/0, ::/0" }
        val psk = peer.preSharedKey.map { it.toBase64() }.orElse("")
        val keepalive = peer.persistentKeepalive.orElse(25)

        val resolvedName = fallbackName.ifBlank { "Custom WireGuard" }
        val inferredCountry = if (countryCode.isBlank()) {
            com.example.model.CountryCatalog.inferCountryFromText("$resolvedName $endpoint")
        } else null
        val finalCountryCode = countryCode.ifBlank { inferredCountry?.code ?: "" }
        val finalCountryName = countryName.ifBlank { inferredCountry?.name ?: "" }

        VpnProfile(
            id = "wg-${UUID.randomUUID().toString().take(8)}",
            name = resolvedName,
            providerType = ProviderType.CUSTOM_WIREGUARD,
            privateKey = privKey,
            publicKey = pubKey,
            addresses = addresses,
            dnsServers = dns,
            mtu = mtu,
            peerPublicKey = peer.publicKey.toBase64(),
            presharedKey = psk,
            endpoint = endpoint,
            allowedIps = allowed,
            persistentKeepalive = keepalive,
            countryCode = finalCountryCode,
            countryName = finalCountryName
        )
    }

    fun generateKeyPair(): Pair<String, String> {
        val kp = KeyPair()
        return kp.privateKey.toBase64() to kp.publicKey.toBase64()
    }

    fun derivePublicKey(privateKeyBase64: String): String? {
        return try {
            val priv = Key.fromBase64(privateKeyBase64.trim())
            KeyPair(priv).publicKey.toBase64()
        } catch (_: Exception) {
            null
        }
    }
}
