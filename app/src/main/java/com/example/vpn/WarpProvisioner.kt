package com.example.vpn

import com.example.model.ProviderType
import com.example.model.VpnProfile
import com.example.model.WarpEndpointOption
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

class WarpProvisioner(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {

    companion object {
        val DEFAULT_WARP_ENDPOINTS = listOf(
            WarpEndpointOption(
                label = "Cloudflare Anycast (Auto)",
                endpoint = "engage.cloudflareclient.com:2408",
                detail = "Lowest-latency regional edge via DNS"
            ),
            WarpEndpointOption(
                label = "Cloudflare Edge 162.159.192.1",
                endpoint = "162.159.192.1:2408",
                detail = "Direct IPv4 endpoint (bypasses DNS blocks)"
            ),
            WarpEndpointOption(
                label = "Cloudflare Edge 162.159.193.1",
                endpoint = "162.159.193.1:2408",
                detail = "Alternate IPv4 route (Port 2408)"
            ),
            WarpEndpointOption(
                label = "Cloudflare Edge 162.159.195.1",
                endpoint = "162.159.195.1:2408",
                detail = "High-availability IPv4 route (Port 2408)"
            ),
            WarpEndpointOption(
                label = "Cloudflare Edge 188.114.96.1",
                endpoint = "188.114.96.1:2408",
                detail = "Secondary backbone IPv4 route"
            ),
            WarpEndpointOption(
                label = "Cloudflare Port 500 Fallback",
                endpoint = "162.159.192.1:500",
                detail = "UDP 500 for strict ISP UDP filtering"
            )
        )

        private const val FALLBACK_WARP_PUBKEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    suspend fun provisionWarpProfile(
        preferredEndpoint: String,
        profileName: String = "Cloudflare WARP"
    ): Result<VpnProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val keyPair = KeyPair()
            val privateKeyBase64 = keyPair.privateKey.toBase64()
            val publicKeyBase64 = keyPair.publicKey.toBase64()
            val tos = Instant.now().toString()

            val payload = JSONObject().apply {
                put("key", publicKeyBase64)
                put("install_id", "")
                put("fcm_token", "")
                put("tos", tos)
                put("model", "Android")
                put("type", "Android")
                put("locale", "en_US")
            }.toString()

            // Try primary v0a2158 endpoint first, then v0i1909051800 fallback
            val regJson = executePost("https://api.cloudflareclient.com/v0a2158/reg", payload)
                ?: executePost("https://api.cloudflareclient.com/v0i1909051800/reg", payload)
                ?: error("Unable to reach Cloudflare WARP registration API. Check your internet connection or import a custom WireGuard .conf file.")

            val rootOrResult = regJson.optJSONObject("result") ?: regJson
            val deviceId = rootOrResult.optString("id")
            val token = rootOrResult.optString("token")

            var configObj = rootOrResult.optJSONObject("config")

            // If config isn't active yet and we have id + token, PATCH warp_enabled=true
            if ((configObj == null || configObj.optJSONArray("peers") == null) &&
                deviceId.isNotBlank() && token.isNotBlank()
            ) {
                val patchBody = JSONObject().put("warp_enabled", true).toString()
                val patched = executePatch(
                    url = "https://api.cloudflareclient.com/v0a2158/reg/$deviceId",
                    jsonBody = patchBody,
                    bearerToken = token
                ) ?: executePatch(
                    url = "https://api.cloudflareclient.com/v0i1909051800/reg/$deviceId",
                    jsonBody = patchBody,
                    bearerToken = token
                )
                if (patched != null) {
                    val patchedInner = patched.optJSONObject("result") ?: patched
                    configObj = patchedInner.optJSONObject("config") ?: configObj
                }
            }

            if (configObj == null) {
                error("Cloudflare WARP returned an incomplete registration payload.")
            }

            val interfaceObj = configObj.optJSONObject("interface")
            val addressesObj = interfaceObj?.optJSONObject("addresses")
            val v4Addr = addressesObj?.optString("v4")?.takeIf { it.isNotBlank() } ?: "172.16.0.2"
            val v6Addr = addressesObj?.optString("v6")?.takeIf { it.isNotBlank() }

            val normalizedAddresses = buildList {
                add(if (v4Addr.contains("/")) v4Addr else "$v4Addr/32")
                if (v6Addr != null) {
                    add(if (v6Addr.contains("/")) v6Addr else "$v6Addr/128")
                }
            }.joinToString(", ")

            val peersArray = configObj.optJSONArray("peers")
            val peer0 = peersArray?.optJSONObject(0)
            val serverPublicKey = peer0?.optString("public_key")
                ?.takeIf { it.isNotBlank() }
                ?: FALLBACK_WARP_PUBKEY

            val endpointObj = peer0?.optJSONObject("endpoint")
            val apiEndpoint = endpointObj?.optString("v4")?.takeIf { it.isNotBlank() }
                ?: endpointObj?.optString("host")?.takeIf { it.isNotBlank() }
                ?: "engage.cloudflareclient.com:2408"

            val selectedEndpoint = preferredEndpoint.takeIf { it.isNotBlank() } ?: apiEndpoint

            VpnProfile(
                id = "warp-${UUID.randomUUID().toString().take(8)}",
                name = profileName,
                providerType = ProviderType.WARP_AUTO,
                privateKey = privateKeyBase64,
                publicKey = publicKeyBase64,
                addresses = normalizedAddresses,
                dnsServers = "1.1.1.1, 1.0.0.1",
                mtu = 1280,
                peerPublicKey = serverPublicKey,
                endpoint = selectedEndpoint,
                allowedIps = "0.0.0.0/0, ::/0",
                persistentKeepalive = 25
            )
        }
    }

    suspend fun measureEndpointTcpProbe(endpoint: String): Long? = withContext(Dispatchers.IO) {
        val host = parseHost(endpoint) ?: return@withContext null
        // Probe HTTPS 443 on Cloudflare edge IP to estimate real RTT to that POP
        val start = System.nanoTime()
        return@withContext try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, 443), 2000)
            }
            (System.nanoTime() - start) / 1_000_000L
        } catch (_: Exception) {
            null
        }
    }

    private fun parseHost(endpoint: String): String? {
        val trimmed = endpoint.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("[")) {
            trimmed.substringAfter("[").substringBefore("]")
        } else {
            trimmed.substringBeforeLast(":")
        }
    }

    private fun executePost(url: String, jsonBody: String): JSONObject? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "okhttp/4.12.0")
                .header("CF-Client-Version", "a-6.30-3596")
                .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) null else JSONObject(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun executePatch(url: String, jsonBody: String, bearerToken: String): JSONObject? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "okhttp/4.12.0")
                .header("CF-Client-Version", "a-6.30-3596")
                .header("Authorization", "Bearer $bearerToken")
                .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) null else JSONObject(body)
            }
        } catch (_: Exception) {
            null
        }
    }
}
