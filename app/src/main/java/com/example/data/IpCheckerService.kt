package com.example.data

import com.example.model.IpTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class IpCheckerService {

    // Fresh connection pool per check so we never reuse pre-VPN keep-alive sockets after tunnel flips
    private fun newClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun fetchPublicIp(): IpTelemetry = withContext(Dispatchers.IO) {
        val client = newClient()
        try {
            // Primary: ipwho.is returns IPv4/IPv6 + country + city + ISP without API key
            fetchFromIpWhoIs(client)?.let { return@withContext it }
            // Secondary: ipapi.co
            fetchFromIpApiCo(client)?.let { return@withContext it }
            // Tertiary: Cloudflare trace (always works over WARP and direct connections)
            fetchFromCloudflareTrace(client)?.let { return@withContext it }
            // Final fallback: ipify
            fetchFromIpify(client)?.let { return@withContext it }

            IpTelemetry(
                ip = "Unavailable",
                isLoading = false,
                errorMessage = "Could not reach public IP check endpoints.",
                checkedAtMillis = System.currentTimeMillis()
            )
        } finally {
            client.connectionPool.evictAll()
        }
    }

    private fun fetchFromIpWhoIs(client: OkHttpClient): IpTelemetry? {
        return try {
            val req = Request.Builder()
                .url("https://ipwho.is/")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (!json.optBoolean("success", true)) return null
                val ip = json.optString("ip").takeIf { it.isNotBlank() } ?: return null
                val conn = json.optJSONObject("connection")
                val isp = conn?.optString("isp")?.takeIf { it.isNotBlank() }
                    ?: conn?.optString("org").orEmpty()
                IpTelemetry(
                    ip = ip,
                    country = json.optString("country"),
                    countryCode = json.optString("country_code"),
                    city = json.optString("city"),
                    isp = isp,
                    isLoading = false,
                    checkedAtMillis = System.currentTimeMillis()
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromIpApiCo(client: OkHttpClient): IpTelemetry? {
        return try {
            val req = Request.Builder()
                .url("https://ipapi.co/json/")
                .header("User-Agent", "AegisVPN-Android/1.0")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val ip = json.optString("ip").takeIf { it.isNotBlank() } ?: return null
                IpTelemetry(
                    ip = ip,
                    country = json.optString("country_name"),
                    countryCode = json.optString("country_code"),
                    city = json.optString("city"),
                    isp = json.optString("org"),
                    isLoading = false,
                    checkedAtMillis = System.currentTimeMillis()
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromCloudflareTrace(client: OkHttpClient): IpTelemetry? {
        return try {
            val req = Request.Builder()
                .url("https://1.1.1.1/cdn-cgi/trace")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val lines = resp.body?.string().orEmpty().lines()
                val map = lines.mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx > 0) line.substring(0, idx) to line.substring(idx + 1) else null
                }.toMap()
                val ip = map["ip"]?.takeIf { it.isNotBlank() } ?: return null
                val loc = map["loc"].orEmpty()
                val warp = map["warp"].orEmpty()
                IpTelemetry(
                    ip = ip,
                    country = if (loc.isNotBlank()) loc else "Unknown",
                    countryCode = loc,
                    city = "",
                    isp = if (warp.equals("on", ignoreCase = true) || warp.equals("plus", ignoreCase = true)) {
                        "Cloudflare WARP ($warp)"
                    } else {
                        "Direct / Edge ($loc)"
                    },
                    isLoading = false,
                    checkedAtMillis = System.currentTimeMillis()
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromIpify(client: OkHttpClient): IpTelemetry? {
        return try {
            val req = Request.Builder()
                .url("https://api.ipify.org?format=json")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val ip = json.optString("ip").takeIf { it.isNotBlank() } ?: return null
                IpTelemetry(
                    ip = ip,
                    isLoading = false,
                    checkedAtMillis = System.currentTimeMillis()
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
