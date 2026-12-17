package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AegisVpnApp
import com.example.ads.RewardedAdUiState
import com.example.billing.BillingManager
import com.example.billing.BillingUiState
import com.example.model.CountryCatalog
import com.example.model.CountryNode
import com.example.model.DiagnosticLogEntry
import com.example.model.IpTelemetry
import com.example.model.LaunchableApp
import com.example.model.LogLevel
import com.example.model.ProviderType
import com.example.model.TrafficStats
import com.example.model.TunnelConnectionState
import com.example.model.VpnProfile
import com.example.model.VpnSettings
import com.example.model.WarpEndpointOption
import com.example.vpn.WarpProvisioner
import com.example.vpn.WireGuardTunnelManager
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class VpnUiState(
    val connectionState: TunnelConnectionState = TunnelConnectionState.Disconnected,
    val profiles: List<VpnProfile> = emptyList(),
    val activeProfile: VpnProfile? = null,
    val settings: VpnSettings = VpnSettings(),
    val selectedCountry: CountryNode = CountryCatalog.AUTO_NODE,
    val countries: List<CountryNode> = CountryCatalog.ALL_COUNTRIES,
    val baselineIp: IpTelemetry? = null,
    val currentIp: IpTelemetry = IpTelemetry(isLoading = true),
    val trafficStats: TrafficStats = TrafficStats(),
    val warpEndpoints: List<WarpEndpointOption> = WarpProvisioner.DEFAULT_WARP_ENDPOINTS,
    val isProbingEndpoints: Boolean = false,
    val isProvisioningWarp: Boolean = false,
    val launchableApps: List<LaunchableApp> = emptyList(),
    val logs: List<DiagnosticLogEntry> = emptyList(),
    val pendingConnectAfterPermission: Boolean = false,
    val bannerMessage: String? = null,
    val rewardedAdState: RewardedAdUiState = RewardedAdUiState.Idle,
    val billingState: BillingUiState = BillingUiState()
)

class VpnViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AegisVpnApp
    private val repository = app.repository
    private val ipChecker = app.ipCheckerService
    private val warpProvisioner = app.warpProvisioner
    private val rewardedAdsManager = app.rewardedAdsManager

    private val _connectionState = MutableStateFlow<TunnelConnectionState>(TunnelConnectionState.Disconnected)
    private val _baselineIp = MutableStateFlow<IpTelemetry?>(null)
    private val _currentIp = MutableStateFlow(IpTelemetry(isLoading = true))
    private val _trafficStats = MutableStateFlow(TrafficStats())
    private val _warpEndpoints = MutableStateFlow(WarpProvisioner.DEFAULT_WARP_ENDPOINTS)
    private val _isProbingEndpoints = MutableStateFlow(false)
    private val _isProvisioningWarp = MutableStateFlow(false)
    private val _launchableApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    private val _pendingConnect = MutableStateFlow(false)
    private val _bannerMessage = MutableStateFlow<String?>(null)

    private var logSeq = 0L
    private var statsMonitorJob: Job? = null
    private var connectedStartMillis: Long = 0L
    private var lastRxBytes: Long = 0L
    private var lastTxBytes: Long = 0L
    private var lastStatTimeMillis: Long = 0L

    private val billingManager = BillingManager(
        context = application,
        onAdsRemovedUnlocked = {
            repository.setAdsRemoved(true)
            rewardedAdsManager.syncAdsDisabled(true)
            addLog(LogLevel.SUCCESS, "Remove Ads purchase verified. Ad-Free Lifetime is active.")
        },
        onEventMessage = { message ->
            _bannerMessage.value = message
            addLog(LogLevel.INFO, message)
        }
    )

    private val tunnelManager = WireGuardTunnelManager(application) { newState ->
        handleBackendStateChange(newState)
    }

    private val coreDataFlow = combine(
        repository.profilesFlow,
        repository.activeProfileIdFlow,
        repository.settingsFlow
    ) { profiles, activeId, settings ->
        Triple(profiles, activeId, settings)
    }

    private val statusFlow = combine(
        _connectionState,
        _baselineIp,
        _currentIp,
        _trafficStats
    ) { conn, baseline, current, stats ->
        StatusQuad(conn, baseline, current, stats)
    }

    private val auxFlow = combine(
        _warpEndpoints,
        _isProbingEndpoints,
        _isProvisioningWarp,
        _launchableApps,
        _logs
    ) { endpoints, probing, provisioning, apps, logs ->
        AuxPenta(endpoints, probing, provisioning, apps, logs)
    }

    private val monetizationFlow = combine(
        rewardedAdsManager.adState,
        billingManager.billingState,
        _pendingConnect,
        _bannerMessage
    ) { adState, billingState, pending, banner ->
        MonetizationQuad(adState, billingState, pending, banner)
    }

    val uiState: StateFlow<VpnUiState> = combine(
        coreDataFlow,
        statusFlow,
        auxFlow,
        monetizationFlow
    ) { (profiles, activeId, settings), status, aux, monetization ->
        val active = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        val selectedCountry = CountryCatalog.findByCode(
            when {
                active != null && active.countryCode.isNotBlank() -> active.countryCode
                else -> settings.selectedCountryCode
            }
        )
        VpnUiState(
            connectionState = status.connectionState,
            profiles = profiles,
            activeProfile = active,
            settings = settings,
            selectedCountry = selectedCountry,
            countries = CountryCatalog.ALL_COUNTRIES,
            baselineIp = status.baselineIp,
            currentIp = status.currentIp,
            trafficStats = status.trafficStats,
            warpEndpoints = aux.endpoints,
            isProbingEndpoints = aux.isProbing,
            isProvisioningWarp = aux.isProvisioning,
            launchableApps = aux.apps,
            logs = aux.logs,
            pendingConnectAfterPermission = monetization.pending,
            bannerMessage = monetization.banner,
            rewardedAdState = monetization.adState,
            billingState = monetization.billingState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VpnUiState()
    )

    init {
        addLog(LogLevel.INFO, "AegisVPN engine initialized (userspace WireGuard GoBackend).")
        if (tunnelManager.currentState() == Tunnel.State.UP) {
            connectedStartMillis = System.currentTimeMillis()
            _connectionState.value = TunnelConnectionState.Connected("", handshakeVerified = true)
            startStatsLoop()
        }
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                rewardedAdsManager.syncAdsDisabled(settings.isAdsRemoved)
            }
        }
        billingManager.startConnection()
        refreshPublicIp(recordAsBaselineIfDisconnected = true)
        loadInstalledApps()
    }

    fun refreshBillingOnResume() {
        billingManager.refreshPurchases()
    }

    fun launchRemoveAdsPurchase(activity: Activity) {
        billingManager.launchRemoveAdsPurchase(activity)
    }

    fun restorePurchases() {
        billingManager.restorePurchases()
    }

    fun showRewardedAd(activity: Activity) {
        val isDisconnected = _connectionState.value is TunnelConnectionState.Disconnected ||
            _connectionState.value is TunnelConnectionState.Error
        rewardedAdsManager.showRewardedAdWhenDisconnected(
            activity = activity,
            isDisconnected = isDisconnected,
            onRewardEarned = { amount, type ->
                viewModelScope.launch {
                    repository.grantRewardPass(durationMillis = 60L * 60L * 1000L)
                    addLog(
                        LogLevel.SUCCESS,
                        "Rewarded Ad completed ($amount $type). Granted +60m Priority Country Pass!"
                    )
                    _bannerMessage.value = "Reward earned! +60 min Priority Pass activated."
                }
            },
            onNotReady = { msg ->
                addLog(LogLevel.INFO, msg)
                _bannerMessage.value = msg
            },
            onError = { err ->
                addLog(LogLevel.WARN, err)
                _bannerMessage.value = err
            }
        )
    }

    fun preloadRewardedAd() {
        rewardedAdsManager.loadRewardedAd()
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun onConnectClicked(onRequestVpnPermission: (Intent) -> Unit) {
        val state = _connectionState.value
        if (state is TunnelConnectionState.Connected ||
            state is TunnelConnectionState.Connecting ||
            state is TunnelConnectionState.Provisioning
        ) {
            disconnect()
            return
        }
        val prepareIntent = tunnelManager.prepareVpnIntent()
        if (prepareIntent != null) {
            _pendingConnect.value = true
            addLog(LogLevel.INFO, "Requesting Android VPN system permission...")
            onRequestVpnPermission(prepareIntent)
        } else {
            startConnectionFlow()
        }
    }

    fun onVpnPermissionResult(granted: Boolean) {
        val shouldConnect = _pendingConnect.value
        _pendingConnect.value = false
        if (granted) {
            addLog(LogLevel.SUCCESS, "Android VPN permission granted.")
            if (shouldConnect) {
                startConnectionFlow()
            }
        } else {
            addLog(LogLevel.WARN, "VPN permission denied by user.")
            _connectionState.value = TunnelConnectionState.Error("VPN permission is required to route device traffic.")
        }
    }

    fun switchToCountry(
        country: CountryNode,
        onRequestVpnPermission: (Intent) -> Unit,
        onNeedsProfileForCountry: (CountryNode) -> Unit
    ) {
        viewModelScope.launch {
            val profiles = repository.profilesFlow.first()
            if (country.isAutoWarp) {
                val warpProfile = profiles.firstOrNull { it.providerType == ProviderType.WARP_AUTO }
                repository.updateSettings { it.copy(selectedCountryCode = CountryCatalog.AUTO_NODE.code) }
                if (warpProfile != null) {
                    repository.setActiveProfile(warpProfile.id)
                }
                addLog(LogLevel.INFO, "Switched location to ${country.flagEmoji} ${country.name}.")
                if (_connectionState.value is TunnelConnectionState.Connected) {
                    reconnectTunnel(onRequestVpnPermission)
                } else {
                    _bannerMessage.value = "Selected ${country.name}. Tap Connect to start."
                }
                return@launch
            }

            val matchingProfile = profiles.firstOrNull {
                it.countryCode.equals(country.code, ignoreCase = true)
            } ?: profiles.firstOrNull {
                it.name.contains(country.name, ignoreCase = true)
            }

            if (matchingProfile != null) {
                repository.updateSettings { it.copy(selectedCountryCode = country.code) }
                repository.setActiveProfile(matchingProfile.id)
                addLog(
                    LogLevel.INFO,
                    "Switched country IP route to ${country.flagEmoji} ${country.name} (${matchingProfile.endpoint})."
                )
                if (_connectionState.value is TunnelConnectionState.Connected) {
                    reconnectTunnel(onRequestVpnPermission)
                } else {
                    _bannerMessage.value = "Country set to ${country.flagEmoji} ${country.name} (${matchingProfile.name})."
                }
            } else {
                onNeedsProfileForCountry(country)
            }
        }
    }

    private suspend fun reconnectTunnel(onRequestVpnPermission: (Intent) -> Unit) {
        addLog(LogLevel.INFO, "Switching active WireGuard tunnel to new country node...")
        statsMonitorJob?.cancel()
        statsMonitorJob = null
        tunnelManager.disconnect()
        _connectionState.value = TunnelConnectionState.Disconnected
        _trafficStats.value = TrafficStats()
        delay(350)
        val prepareIntent = tunnelManager.prepareVpnIntent()
        if (prepareIntent != null) {
            _pendingConnect.value = true
            onRequestVpnPermission(prepareIntent)
        } else {
            startConnectionFlow()
        }
    }

    private fun startConnectionFlow() {
        viewModelScope.launch {
            val currentProfiles = repository.profilesFlow.first()
            val activeId = repository.activeProfileIdFlow.first()
            val settings = repository.settingsFlow.first()
            var targetProfile = currentProfiles.firstOrNull { it.id == activeId } ?: currentProfiles.firstOrNull()

            if (targetProfile == null) {
                _connectionState.value = TunnelConnectionState.Provisioning
                _isProvisioningWarp.value = true
                addLog(LogLevel.INFO, "No profile selected. Generating Curve25519 keys & provisioning Cloudflare WARP...")
                val provisioned = warpProvisioner.provisionWarpProfile(
                    preferredEndpoint = settings.selectedWarpEndpoint
                )
                _isProvisioningWarp.value = false
                if (provisioned.isFailure) {
                    val err = provisioned.exceptionOrNull()?.message ?: "WARP registration failed"
                    addLog(LogLevel.ERROR, err)
                    _connectionState.value = TunnelConnectionState.Error(err)
                    return@launch
                }
                targetProfile = provisioned.getOrThrow().copy(
                    countryCode = CountryCatalog.AUTO_NODE.code,
                    countryName = CountryCatalog.AUTO_NODE.name
                )
                repository.saveProfile(targetProfile, setActive = true)
                addLog(LogLevel.SUCCESS, "Provisioned WARP profile (${targetProfile.endpoint}).")
            }

            if (_baselineIp.value == null && !_currentIp.value.isLoading && _currentIp.value.ip != "Unavailable") {
                _baselineIp.value = _currentIp.value
            }

            _connectionState.value = TunnelConnectionState.Connecting
            addLog(
                LogLevel.INFO,
                "Starting WireGuard tunnel to ${targetProfile.endpoint} (DNS: ${if (settings.useCustomDns) settings.dnsOverride else targetProfile.dnsServers})..."
            )

            val result = tunnelManager.connect(targetProfile, settings)
            if (result.isFailure) {
                val msg = result.exceptionOrNull()?.message ?: "Failed to start WireGuard tunnel."
                addLog(LogLevel.ERROR, msg)
                _connectionState.value = TunnelConnectionState.Error(msg)
                return@launch
            }

            connectedStartMillis = System.currentTimeMillis()
            lastRxBytes = 0L
            lastTxBytes = 0L
            lastStatTimeMillis = System.currentTimeMillis()
            _connectionState.value = TunnelConnectionState.Connected(
                profileId = targetProfile.id,
                handshakeVerified = false
            )
            startStatsLoop()
            addLog(LogLevel.INFO, "TUN interface active. Waiting for cryptographic handshake & verifying egress IP...")

            delay(1400)
            refreshPublicIp(recordAsBaselineIfDisconnected = false)
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            statsMonitorJob?.cancel()
            statsMonitorJob = null
            val res = tunnelManager.disconnect()
            if (res.isFailure) {
                addLog(LogLevel.ERROR, res.exceptionOrNull()?.message ?: "Failed to stop tunnel.")
            } else {
                addLog(LogLevel.INFO, "VPN tunnel disconnected.")
            }
            _connectionState.value = TunnelConnectionState.Disconnected
            _trafficStats.value = TrafficStats()
            rewardedAdsManager.loadRewardedAd()
            delay(600)
            refreshPublicIp(recordAsBaselineIfDisconnected = true)
        }
    }

    fun provisionNewWarpProfile(endpoint: String? = null) {
        viewModelScope.launch {
            _isProvisioningWarp.value = true
            val settings = repository.settingsFlow.first()
            val chosenEndpoint = endpoint ?: settings.selectedWarpEndpoint
            addLog(LogLevel.INFO, "Generating Curve25519 keypair & registering WARP node ($chosenEndpoint)...")
            val result = warpProvisioner.provisionWarpProfile(
                preferredEndpoint = chosenEndpoint,
                profileName = "Cloudflare WARP (${chosenEndpoint.substringBefore(":")})"
            )
            _isProvisioningWarp.value = false
            result.onSuccess { rawProfile ->
                val profile = rawProfile.copy(
                    countryCode = CountryCatalog.AUTO_NODE.code,
                    countryName = CountryCatalog.AUTO_NODE.name
                )
                repository.saveProfile(profile, setActive = true)
                addLog(LogLevel.SUCCESS, "Created WARP profile: ${profile.name}")
                _bannerMessage.value = "WARP profile ready (${profile.endpoint})"
            }.onFailure { err ->
                val msg = err.message ?: "WARP registration failed"
                addLog(LogLevel.ERROR, msg)
                _bannerMessage.value = msg
            }
        }
    }

    fun importWireGuardConfig(
        rawText: String,
        name: String,
        countryCode: String = "",
        countryName: String = ""
    ) {
        viewModelScope.launch {
            val result = tunnelManager.parseImportedConfig(rawText, name, countryCode, countryName)
            result.onSuccess { profile ->
                repository.saveProfile(profile, setActive = true)
                val tag = if (profile.countryCode.isNotBlank()) " [${profile.countryCode}]" else ""
                addLog(LogLevel.SUCCESS, "Imported WireGuard profile '${profile.name}'$tag -> ${profile.endpoint}")
                _bannerMessage.value = "Imported '${profile.name}'$tag"
            }.onFailure { err ->
                val msg = err.message ?: "Invalid WireGuard configuration"
                addLog(LogLevel.ERROR, "Import failed: $msg")
                _bannerMessage.value = "Import failed: $msg"
            }
        }
    }

    fun saveManualProfile(
        name: String,
        privateKey: String,
        addresses: String,
        dns: String,
        mtu: Int,
        peerPublicKey: String,
        presharedKey: String,
        endpoint: String,
        allowedIps: String,
        keepalive: Int,
        countryCode: String = "",
        countryName: String = ""
    ) {
        viewModelScope.launch {
            val derivedPub = tunnelManager.derivePublicKey(privateKey)
            if (derivedPub == null) {
                _bannerMessage.value = "Invalid WireGuard private key (must be 32-byte Base64)."
                return@launch
            }
            val resolvedName = name.ifBlank {
                if (countryName.isNotBlank()) "$countryName WireGuard" else "Custom Server"
            }
            val inferred = if (countryCode.isBlank()) {
                CountryCatalog.inferCountryFromText("$resolvedName $endpoint")
            } else null
            val finalCode = countryCode.ifBlank { inferred?.code ?: "" }
            val finalCountryName = countryName.ifBlank { inferred?.name ?: "" }

            val draft = VpnProfile(
                id = "wg-${UUID.randomUUID().toString().take(8)}",
                name = resolvedName,
                providerType = ProviderType.CUSTOM_WIREGUARD,
                privateKey = privateKey.trim(),
                publicKey = derivedPub,
                addresses = addresses.ifBlank { "10.0.0.2/32" },
                dnsServers = dns.ifBlank { "1.1.1.1, 1.0.0.1" },
                mtu = mtu.coerceIn(576, 1500),
                peerPublicKey = peerPublicKey.trim(),
                presharedKey = presharedKey.trim(),
                endpoint = endpoint.trim(),
                allowedIps = allowedIps.ifBlank { "0.0.0.0/0, ::/0" },
                persistentKeepalive = keepalive.coerceIn(0, 600),
                countryCode = finalCode,
                countryName = finalCountryName
            )
            val settings = repository.settingsFlow.first()
            val validation = runCatching { tunnelManager.buildWireGuardConfig(draft, settings) }
            validation.onSuccess {
                repository.saveProfile(draft, setActive = true)
                addLog(LogLevel.SUCCESS, "Saved manual WireGuard profile '${draft.name}'.")
                _bannerMessage.value = "Saved '${draft.name}'"
            }.onFailure { err ->
                val msg = err.message ?: "Invalid WireGuard fields"
                addLog(LogLevel.ERROR, "Validation error: $msg")
                _bannerMessage.value = msg
            }
        }
    }

    fun selectProfile(profileId: String) {
        viewModelScope.launch {
            repository.setActiveProfile(profileId)
            val profiles = repository.profilesFlow.first()
            val chosen = profiles.firstOrNull { it.id == profileId }
            if (chosen != null) {
                val targetCode = when {
                    chosen.countryCode.isNotBlank() -> chosen.countryCode
                    chosen.providerType == ProviderType.WARP_AUTO -> CountryCatalog.AUTO_NODE.code
                    else -> null
                }
                if (targetCode != null) {
                    repository.updateSettings { it.copy(selectedCountryCode = targetCode) }
                }
                addLog(LogLevel.INFO, "Selected profile '${chosen.name}' (${chosen.endpoint}).")
            }
            if (_connectionState.value is TunnelConnectionState.Connected) {
                _bannerMessage.value = "Reconnect to switch tunnel to ${chosen?.name ?: "new profile"}."
            }
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            val active = uiState.value.activeProfile
            if (_connectionState.value is TunnelConnectionState.Connected && active?.id == profileId) {
                disconnect()
            }
            repository.deleteProfile(profileId)
            addLog(LogLevel.INFO, "Deleted VPN profile.")
        }
    }

    fun selectWarpEndpoint(endpoint: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(selectedWarpEndpoint = endpoint) }
            val active = uiState.value.activeProfile
            if (active != null && active.providerType == ProviderType.WARP_AUTO) {
                repository.saveProfile(active.copy(endpoint = endpoint), setActive = true)
            }
            addLog(LogLevel.INFO, "Selected WARP endpoint: $endpoint")
        }
    }

    fun probeWarpEndpoints() {
        viewModelScope.launch {
            if (_isProbingEndpoints.value) return@launch
            _isProbingEndpoints.value = true
            addLog(LogLevel.INFO, "Probing real TCP/TLS latency to Cloudflare edge endpoints...")
            val updated = _warpEndpoints.value.map { option ->
                val rtt = warpProvisioner.measureEndpointTcpProbe(option.endpoint)
                option.copy(latencyMs = rtt)
            }
            _warpEndpoints.value = updated
            _isProbingEndpoints.value = false
            val fastest = updated.filter { it.latencyMs != null }.minByOrNull { it.latencyMs!! }
            if (fastest != null) {
                addLog(LogLevel.SUCCESS, "Fastest WARP edge: ${fastest.endpoint} (${fastest.latencyMs} ms)")
            } else {
                addLog(LogLevel.WARN, "Endpoint probe timed out; check internet connectivity.")
            }
        }
    }

    fun refreshPublicIp(recordAsBaselineIfDisconnected: Boolean = false) {
        viewModelScope.launch {
            _currentIp.value = _currentIp.value.copy(isLoading = true, errorMessage = null)
            val result = ipChecker.fetchPublicIp()
            _currentIp.value = result
            if (recordAsBaselineIfDisconnected && _connectionState.value is TunnelConnectionState.Disconnected && result.errorMessage == null) {
                _baselineIp.value = result
            }
            if (result.errorMessage == null) {
                val loc = listOf(result.city, result.country).filter { it.isNotBlank() }.joinToString(", ")
                addLog(
                    LogLevel.INFO,
                    "Public IP check: ${result.ip}" +
                        (if (loc.isNotBlank()) " ($loc)" else "") +
                        (if (result.isp.isNotBlank()) " • ${result.isp}" else "")
                )
            } else {
                addLog(LogLevel.WARN, "IP check failed: ${result.errorMessage}")
            }
        }
    }

    fun updateDnsSettings(useCustomDns: Boolean, dnsServers: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(useCustomDns = useCustomDns, dnsOverride = dnsServers.trim())
            }
            addLog(LogLevel.INFO, "Updated DNS config (custom=$useCustomDns, servers=$dnsServers)")
        }
    }

    fun updateMtu(mtu: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(mtu = mtu.coerceIn(576, 1500)) }
            addLog(LogLevel.INFO, "Updated tunnel MTU to ${mtu.coerceIn(576, 1500)}")
        }
    }

    fun updateIpv6Enabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(ipv6Enabled = enabled) }
            addLog(LogLevel.INFO, "IPv6 dual-stack routing ${if (enabled) "enabled" else "disabled"}.")
        }
    }

    fun toggleExcludedApp(packageName: String) {
        viewModelScope.launch {
            repository.updateSettings { settings ->
                val next = settings.excludedPackages.toMutableSet()
                if (next.contains(packageName)) next.remove(packageName) else next.add(packageName)
                settings.copy(excludedPackages = next)
            }
        }
    }

    fun generateKeyPair(): Pair<String, String> = tunnelManager.generateKeyPair()

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            _launchableApps.value = repository.loadLaunchableApps()
        }
    }

    private fun handleBackendStateChange(newState: Tunnel.State) {
        if (newState == Tunnel.State.DOWN && _connectionState.value is TunnelConnectionState.Connected) {
            statsMonitorJob?.cancel()
            statsMonitorJob = null
            _connectionState.value = TunnelConnectionState.Disconnected
            _trafficStats.value = TrafficStats()
            rewardedAdsManager.loadRewardedAd()
            addLog(LogLevel.WARN, "VPN tunnel stopped by system or user.")
        }
    }

    private fun startStatsLoop() {
        statsMonitorJob?.cancel()
        statsMonitorJob = viewModelScope.launch {
            var announcedHandshake = false
            while (true) {
                val stats = tunnelManager.readStatistics()
                if (stats != null) {
                    val now = System.currentTimeMillis()
                    val dtMs = (now - lastStatTimeMillis).coerceAtLeast(500L)
                    val rxRate = if (lastStatTimeMillis > 0L && stats.rxBytes >= lastRxBytes) {
                        ((stats.rxBytes - lastRxBytes) * 1000L) / dtMs
                    } else 0L
                    val txRate = if (lastStatTimeMillis > 0L && stats.txBytes >= lastTxBytes) {
                        ((stats.txBytes - lastTxBytes) * 1000L) / dtMs
                    } else 0L

                    lastRxBytes = stats.rxBytes
                    lastTxBytes = stats.txBytes
                    lastStatTimeMillis = now

                    val durationSec = if (connectedStartMillis > 0L) (now - connectedStartMillis) / 1000L else 0L
                    val handshakeOk = stats.latestHandshakeEpochMillis > 0L

                    _trafficStats.value = stats.copy(
                        rxBytesPerSec = rxRate,
                        txBytesPerSec = txRate,
                        connectedDurationSec = durationSec
                    )

                    val currentConn = _connectionState.value
                    if (currentConn is TunnelConnectionState.Connected && currentConn.handshakeVerified != handshakeOk) {
                        _connectionState.value = currentConn.copy(handshakeVerified = handshakeOk)
                    }
                    if (handshakeOk && !announcedHandshake) {
                        announcedHandshake = true
                        addLog(LogLevel.SUCCESS, "WireGuard cryptographic handshake verified! All web & Telegram traffic tunneled.")
                    }
                }
                delay(1000)
            }
        }
    }

    private fun addLog(level: LogLevel, message: String) {
        val entry = DiagnosticLogEntry(
            id = ++logSeq,
            timestampMillis = System.currentTimeMillis(),
            level = level,
            message = message
        )
        _logs.value = (listOf(entry) + _logs.value).take(80)
    }

    override fun onCleared() {
        super.onCleared()
        statsMonitorJob?.cancel()
        billingManager.destroy()
    }

    private data class StatusQuad(
        val connectionState: TunnelConnectionState,
        val baselineIp: IpTelemetry?,
        val currentIp: IpTelemetry,
        val trafficStats: TrafficStats
    )

    private data class AuxPenta(
        val endpoints: List<WarpEndpointOption>,
        val isProbing: Boolean,
        val isProvisioning: Boolean,
        val apps: List<LaunchableApp>,
        val logs: List<DiagnosticLogEntry>
    )

    private data class MonetizationQuad(
        val adState: RewardedAdUiState,
        val billingState: BillingUiState,
        val pending: Boolean,
        val banner: String?
    )
}
