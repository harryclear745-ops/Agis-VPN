package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.LaunchableApp
import com.example.model.ProviderType
import com.example.model.VpnProfile
import com.example.model.VpnSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.vpnDataStore: DataStore<Preferences> by preferencesDataStore(name = "aegis_vpn_prefs")

class VpnRepository(private val context: Context) {

    private object Keys {
        val PROFILES_JSON = stringPreferencesKey("profiles_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val DNS_OVERRIDE = stringPreferencesKey("dns_override")
        val USE_CUSTOM_DNS = booleanPreferencesKey("use_custom_dns")
        val MTU = intPreferencesKey("mtu")
        val IPV6_ENABLED = booleanPreferencesKey("ipv6_enabled")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
        val SELECTED_WARP_ENDPOINT = stringPreferencesKey("selected_warp_endpoint")
        val SELECTED_COUNTRY_CODE = stringPreferencesKey("selected_country_code")
        val IS_ADS_REMOVED = booleanPreferencesKey("is_ads_removed")
        val REWARD_PASS_EXPIRES_AT = longPreferencesKey("reward_pass_expires_at")
    }

    val profilesFlow: Flow<List<VpnProfile>> = context.vpnDataStore.data.map { prefs ->
        parseProfilesJson(prefs[Keys.PROFILES_JSON])
    }

    val activeProfileIdFlow: Flow<String?> = context.vpnDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PROFILE_ID]
    }

    val settingsFlow: Flow<VpnSettings> = context.vpnDataStore.data.map { prefs ->
        VpnSettings(
            dnsOverride = prefs[Keys.DNS_OVERRIDE] ?: "1.1.1.1, 1.0.0.1",
            useCustomDns = prefs[Keys.USE_CUSTOM_DNS] ?: true,
            mtu = prefs[Keys.MTU] ?: 1280,
            ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: true,
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
            selectedWarpEndpoint = prefs[Keys.SELECTED_WARP_ENDPOINT]
                ?: "engage.cloudflareclient.com:2408",
            selectedCountryCode = prefs[Keys.SELECTED_COUNTRY_CODE] ?: "AUTO",
            isAdsRemoved = prefs[Keys.IS_ADS_REMOVED] ?: false,
            rewardPassExpiresAtMillis = prefs[Keys.REWARD_PASS_EXPIRES_AT] ?: 0L
        )
    }

    suspend fun saveProfile(profile: VpnProfile, setActive: Boolean = true) {
        context.vpnDataStore.edit { prefs ->
            val current = parseProfilesJson(prefs[Keys.PROFILES_JSON]).toMutableList()
            val existingIdx = current.indexOfFirst { it.id == profile.id }
            if (existingIdx >= 0) {
                current[existingIdx] = profile
            } else {
                current.add(0, profile)
            }
            prefs[Keys.PROFILES_JSON] = encodeProfilesJson(current)
            if (setActive || prefs[Keys.ACTIVE_PROFILE_ID].isNullOrBlank()) {
                prefs[Keys.ACTIVE_PROFILE_ID] = profile.id
            }
            if (setActive) {
                prefs[Keys.SELECTED_COUNTRY_CODE] = when {
                    profile.countryCode.isNotBlank() -> profile.countryCode
                    profile.providerType == ProviderType.WARP_AUTO -> "AUTO"
                    else -> prefs[Keys.SELECTED_COUNTRY_CODE] ?: "AUTO"
                }
            }
        }
    }

    suspend fun deleteProfile(profileId: String) {
        context.vpnDataStore.edit { prefs ->
            val current = parseProfilesJson(prefs[Keys.PROFILES_JSON])
                .filterNot { it.id == profileId }
            prefs[Keys.PROFILES_JSON] = encodeProfilesJson(current)
            if (prefs[Keys.ACTIVE_PROFILE_ID] == profileId) {
                prefs[Keys.ACTIVE_PROFILE_ID] = current.firstOrNull()?.id ?: ""
            }
        }
    }

    suspend fun setActiveProfile(profileId: String) {
        context.vpnDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROFILE_ID] = profileId
        }
    }

    suspend fun setAdsRemoved(removed: Boolean) {
        context.vpnDataStore.edit { prefs ->
            prefs[Keys.IS_ADS_REMOVED] = removed
        }
    }

    suspend fun grantRewardPass(durationMillis: Long) {
        context.vpnDataStore.edit { prefs ->
            val now = System.currentTimeMillis()
            val currentExpiry = prefs[Keys.REWARD_PASS_EXPIRES_AT] ?: 0L
            val base = maxOf(now, currentExpiry)
            prefs[Keys.REWARD_PASS_EXPIRES_AT] = base + durationMillis
        }
    }

    suspend fun updateSettings(transform: (VpnSettings) -> VpnSettings) {
        context.vpnDataStore.edit { prefs ->
            val current = VpnSettings(
                dnsOverride = prefs[Keys.DNS_OVERRIDE] ?: "1.1.1.1, 1.0.0.1",
                useCustomDns = prefs[Keys.USE_CUSTOM_DNS] ?: true,
                mtu = prefs[Keys.MTU] ?: 1280,
                ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: true,
                excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
                selectedWarpEndpoint = prefs[Keys.SELECTED_WARP_ENDPOINT]
                    ?: "engage.cloudflareclient.com:2408",
                selectedCountryCode = prefs[Keys.SELECTED_COUNTRY_CODE] ?: "AUTO",
                isAdsRemoved = prefs[Keys.IS_ADS_REMOVED] ?: false,
                rewardPassExpiresAtMillis = prefs[Keys.REWARD_PASS_EXPIRES_AT] ?: 0L
            )
            val updated = transform(current)
            prefs[Keys.DNS_OVERRIDE] = updated.dnsOverride
            prefs[Keys.USE_CUSTOM_DNS] = updated.useCustomDns
            prefs[Keys.MTU] = updated.mtu
            prefs[Keys.IPV6_ENABLED] = updated.ipv6Enabled
            prefs[Keys.EXCLUDED_PACKAGES] = updated.excludedPackages
            prefs[Keys.SELECTED_WARP_ENDPOINT] = updated.selectedWarpEndpoint
            prefs[Keys.SELECTED_COUNTRY_CODE] = updated.selectedCountryCode
            prefs[Keys.IS_ADS_REMOVED] = updated.isAdsRemoved
            prefs[Keys.REWARD_PASS_EXPIRES_AT] = updated.rewardPassExpiresAtMillis
        }
    }

    suspend fun loadLaunchableApps(): List<LaunchableApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
                LaunchableApp(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun parseProfilesJson(raw: String?): List<VpnProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        VpnProfile(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            providerType = ProviderType.valueOf(obj.getString("providerType")),
                            privateKey = obj.getString("privateKey"),
                            publicKey = obj.getString("publicKey"),
                            addresses = obj.getString("addresses"),
                            dnsServers = obj.optString("dnsServers", "1.1.1.1, 1.0.0.1"),
                            mtu = obj.optInt("mtu", 1280),
                            peerPublicKey = obj.getString("peerPublicKey"),
                            presharedKey = obj.optString("presharedKey", ""),
                            endpoint = obj.getString("endpoint"),
                            allowedIps = obj.optString("allowedIps", "0.0.0.0/0, ::/0"),
                            persistentKeepalive = obj.optInt("persistentKeepalive", 25),
                            countryCode = obj.optString("countryCode", ""),
                            countryName = obj.optString("countryName", ""),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeProfilesJson(profiles: List<VpnProfile>): String {
        val array = JSONArray()
        for (p in profiles) {
            array.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("providerType", p.providerType.name)
                    put("privateKey", p.privateKey)
                    put("publicKey", p.publicKey)
                    put("addresses", p.addresses)
                    put("dnsServers", p.dnsServers)
                    put("mtu", p.mtu)
                    put("peerPublicKey", p.peerPublicKey)
                    put("presharedKey", p.presharedKey)
                    put("endpoint", p.endpoint)
                    put("allowedIps", p.allowedIps)
                    put("persistentKeepalive", p.persistentKeepalive)
                    put("countryCode", p.countryCode)
                    put("countryName", p.countryName)
                    put("createdAtMillis", p.createdAtMillis)
                }
            )
        }
        return array.toString()
    }
}
