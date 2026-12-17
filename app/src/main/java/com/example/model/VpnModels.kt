package com.example.model

enum class ProviderType {
    WARP_AUTO,
    CUSTOM_WIREGUARD
}

enum class LogLevel {
    INFO,
    SUCCESS,
    WARN,
    ERROR
}

sealed interface TunnelConnectionState {
    data object Disconnected : TunnelConnectionState
    data object Provisioning : TunnelConnectionState
    data object Connecting : TunnelConnectionState
    data class Connected(val profileId: String, val handshakeVerified: Boolean) : TunnelConnectionState
    data class Error(val message: String) : TunnelConnectionState
}

data class VpnProfile(
    val id: String,
    val name: String,
    val providerType: ProviderType,
    val privateKey: String,
    val publicKey: String,
    val addresses: String,
    val dnsServers: String,
    val mtu: Int,
    val peerPublicKey: String,
    val presharedKey: String = "",
    val endpoint: String,
    val allowedIps: String = "0.0.0.0/0, ::/0",
    val persistentKeepalive: Int = 25,
    val countryCode: String = "",
    val countryName: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun toWireGuardText(
        dnsOverride: String? = null,
        mtuOverride: Int? = null,
        ipv6Enabled: Boolean = true
    ): String {
        val effectiveDns = dnsOverride?.takeIf { it.isNotBlank() } ?: dnsServers
        val effectiveMtu = mtuOverride?.takeIf { it in 576..1500 } ?: mtu
        val filteredAddresses = if (ipv6Enabled) {
            addresses
        } else {
            addresses.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.contains(":") }
                .joinToString(", ")
        }
        val filteredAllowedIps = if (ipv6Enabled) {
            allowedIps
        } else {
            allowedIps.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.contains(":") }
                .joinToString(", ")
                .ifBlank { "0.0.0.0/0" }
        }

        return buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = $privateKey")
            appendLine("Address = $filteredAddresses")
            if (effectiveDns.isNotBlank()) {
                appendLine("DNS = $effectiveDns")
            }
            if (effectiveMtu > 0) {
                appendLine("MTU = $effectiveMtu")
            }
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = $peerPublicKey")
            if (presharedKey.isNotBlank()) {
                appendLine("PresharedKey = $presharedKey")
            }
            appendLine("Endpoint = $endpoint")
            appendLine("AllowedIPs = $filteredAllowedIps")
            if (persistentKeepalive > 0) {
                appendLine("PersistentKeepalive = $persistentKeepalive")
            }
        }
    }
}

data class IpTelemetry(
    val ip: String = "Checking...",
    val country: String = "",
    val countryCode: String = "",
    val city: String = "",
    val isp: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val checkedAtMillis: Long = 0L
)

data class TrafficStats(
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val latestHandshakeEpochMillis: Long = 0L,
    val connectedDurationSec: Long = 0L
)

data class DiagnosticLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val level: LogLevel,
    val message: String
)

data class LaunchableApp(
    val packageName: String,
    val label: String
)

data class VpnSettings(
    val dnsOverride: String = "1.1.1.1, 1.0.0.1",
    val useCustomDns: Boolean = true,
    val mtu: Int = 1280,
    val ipv6Enabled: Boolean = true,
    val excludedPackages: Set<String> = emptySet(),
    val selectedWarpEndpoint: String = "engage.cloudflareclient.com:2408",
    val selectedCountryCode: String = "AUTO",
    val isAdsRemoved: Boolean = false,
    val rewardPassExpiresAtMillis: Long = 0L
) {
    fun isRewardPassActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        rewardPassExpiresAtMillis > nowMillis
}

data class WarpEndpointOption(
    val label: String,
    val endpoint: String,
    val detail: String,
    val latencyMs: Long? = null
)
