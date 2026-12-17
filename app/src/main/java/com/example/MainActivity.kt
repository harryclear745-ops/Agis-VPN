package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.CountryNode
import com.example.model.TunnelConnectionState
import com.example.ui.VpnViewModel
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TunnelScreen
import com.example.ui.theme.AegisVpnTheme
import java.io.BufferedReader
import java.io.InputStreamReader

const val ROUTE_TUNNEL = "tunnel"
const val ROUTE_SERVERS = "servers"
const val ROUTE_SETTINGS = "settings"

private data class NavDestination(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AegisVpnTheme(darkTheme = true) {
                AegisVpnRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AegisVpnRoot(viewModel: VpnViewModel = viewModel()) {
    val context = LocalContext.current
    val activity = context as? Activity
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingImportCountry by remember { mutableStateOf<CountryNode?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshBillingOnResume()
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val confFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetCountry = pendingImportCountry
        pendingImportCountry = null
        if (uri != null) {
            runCatching {
                var displayName = targetCountry?.let { "${it.name} (${it.city})" } ?: "Imported WireGuard"
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && cursor.moveToFirst()) {
                        val fileTitle = cursor.getString(nameIdx).removeSuffix(".conf")
                        if (targetCountry == null && fileTitle.isNotBlank()) {
                            displayName = fileTitle
                        }
                    }
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val text = BufferedReader(InputStreamReader(input)).readText()
                    viewModel.importWireGuardConfig(
                        rawText = text,
                        name = displayName,
                        countryCode = targetCountry?.code.orEmpty(),
                        countryName = targetCountry?.name.orEmpty()
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(ROUTE_TUNNEL, "Tunnel", R.drawable.ic_shield, "nav_tunnel"),
            NavDestination(ROUTE_SERVERS, "Countries", R.drawable.ic_hub, "nav_servers"),
            NavDestination(ROUTE_SETTINGS, "Settings", R.drawable.ic_tune, "nav_settings")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_TUNNEL

    val navigateTo: (String) -> Unit = { route ->
        if (route != currentRoute) {
            navController.navigate(route) {
                popUpTo(ROUTE_TUNNEL) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val statusChipText = when (val st = uiState.connectionState) {
        TunnelConnectionState.Disconnected -> "OFFLINE"
        TunnelConnectionState.Provisioning -> "PROVISIONING"
        TunnelConnectionState.Connecting -> "CONNECTING"
        is TunnelConnectionState.Connected -> if (st.handshakeVerified) "PROTECTED" else "HANDSHAKING"
        is TunnelConnectionState.Error -> "ERROR"
    }
    val statusChipColor = when (val st = uiState.connectionState) {
        TunnelConnectionState.Disconnected -> MaterialTheme.colorScheme.onSurfaceVariant
        TunnelConnectionState.Provisioning, TunnelConnectionState.Connecting -> MaterialTheme.colorScheme.tertiary
        is TunnelConnectionState.Connected -> if (st.handshakeVerified) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
        is TunnelConnectionState.Error -> MaterialTheme.colorScheme.error
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_shield),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AegisVPN",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    },
                    actions = {
                        Surface(
                            modifier = Modifier.padding(end = 12.dp),
                            shape = MaterialTheme.shapes.small,
                            color = statusChipColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = statusChipText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusChipColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(dest.iconRes),
                                        contentDescription = dest.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(dest.iconRes),
                                        contentDescription = dest.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_TUNNEL
                    ) {
                        composable(ROUTE_TUNNEL) {
                            TunnelScreen(
                                uiState = uiState,
                                onConnectClick = {
                                    viewModel.onConnectClicked { intent ->
                                        vpnPermissionLauncher.launch(intent)
                                    }
                                },
                                onRefreshIp = { viewModel.refreshPublicIp() },
                                onWatchRewardedAd = {
                                    if (activity != null) {
                                        viewModel.showRewardedAd(activity)
                                    }
                                },
                                onRemoveAdsClick = {
                                    if (activity != null) {
                                        viewModel.launchRemoveAdsPurchase(activity)
                                    }
                                },
                                onNavigateToServers = { navigateTo(ROUTE_SERVERS) },
                                onNavigateToSettings = { navigateTo(ROUTE_SETTINGS) },
                                contentPadding = innerPadding
                            )
                        }
                        composable(ROUTE_SERVERS) {
                            BackHandler { navigateTo(ROUTE_TUNNEL) }
                            ServersScreen(
                                uiState = uiState,
                                onSelectCountry = { country, onNeedsConfig ->
                                    viewModel.switchToCountry(
                                        country = country,
                                        onRequestVpnPermission = { intent ->
                                            vpnPermissionLauncher.launch(intent)
                                        },
                                        onNeedsProfileForCountry = onNeedsConfig
                                    )
                                },
                                onProvisionWarp = { endpoint -> viewModel.provisionNewWarpProfile(endpoint) },
                                onSelectWarpEndpoint = { endpoint -> viewModel.selectWarpEndpoint(endpoint) },
                                onProbeEndpoints = { viewModel.probeWarpEndpoints() },
                                onImportConfFile = { targetCountry ->
                                    pendingImportCountry = targetCountry
                                    confFilePickerLauncher.launch(arrayOf("*/*"))
                                },
                                onPasteConfig = { raw, name, code, cName ->
                                    viewModel.importWireGuardConfig(raw, name, code, cName)
                                },
                                onSaveManualProfile = { name, priv, addr, dns, mtu, peerPub, psk, endpoint, allowed, keepalive, code, cName ->
                                    viewModel.saveManualProfile(
                                        name, priv, addr, dns, mtu, peerPub, psk, endpoint, allowed, keepalive, code, cName
                                    )
                                },
                                onGenerateKeyPair = { viewModel.generateKeyPair() },
                                onSelectProfile = { viewModel.selectProfile(it) },
                                onDeleteProfile = { viewModel.deleteProfile(it) },
                                contentPadding = innerPadding
                            )
                        }
                        composable(ROUTE_SETTINGS) {
                            BackHandler { navigateTo(ROUTE_TUNNEL) }
                            SettingsScreen(
                                uiState = uiState,
                                onBuyRemoveAds = {
                                    if (activity != null) {
                                        viewModel.launchRemoveAdsPurchase(activity)
                                    }
                                },
                                onRestorePurchases = { viewModel.restorePurchases() },
                                onUpdateDns = { custom, servers -> viewModel.updateDnsSettings(custom, servers) },
                                onUpdateMtu = { viewModel.updateMtu(it) },
                                onUpdateIpv6 = { viewModel.updateIpv6Enabled(it) },
                                onToggleExcludedApp = { viewModel.toggleExcludedApp(it) },
                                onClearLogs = { viewModel.clearLogs() },
                                contentPadding = innerPadding
                            )
                        }
                    }
                }
            }
        }
    }
}
