package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CountryCatalog
import com.example.model.CountryNode
import com.example.model.CountryRegion
import com.example.model.ProviderType
import com.example.model.VpnProfile
import com.example.ui.VpnUiState
import com.example.ui.components.CountryConfigureDialog
import com.example.ui.components.ManualProfileDialog
import com.example.ui.components.PasteConfigDialog
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ServersScreen(
    uiState: VpnUiState,
    onSelectCountry: (CountryNode, onNeedsConfig: (CountryNode) -> Unit) -> Unit,
    onProvisionWarp: (String) -> Unit,
    onSelectWarpEndpoint: (String) -> Unit,
    onProbeEndpoints: () -> Unit,
    onImportConfFile: (CountryNode?) -> Unit,
    onPasteConfig: (rawText: String, name: String, countryCode: String, countryName: String) -> Unit,
    onSaveManualProfile: (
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
        countryCode: String,
        countryName: String
    ) -> Unit,
    onGenerateKeyPair: () -> Pair<String, String>,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf(CountryRegion.ALL) }
    var configureTargetCountry by remember { mutableStateOf<CountryNode?>(null) }
    var pasteTargetCountry by remember { mutableStateOf<CountryNode?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var manualTargetCountry by remember { mutableStateOf<CountryNode?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }

    val filteredCountries = remember(uiState.countries, searchQuery, selectedRegion) {
        uiState.countries.filter { node ->
            val matchesRegion = selectedRegion == CountryRegion.ALL ||
                node.isAutoWarp ||
                node.region == selectedRegion
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                node.name.contains(q, ignoreCase = true) ||
                node.city.contains(q, ignoreCase = true) ||
                node.code.contains(q, ignoreCase = true)
            matchesRegion && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Text(
                    text = "Global Locations & Profiles",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pick a country to switch IP route, use Fastest Auto (Cloudflare WARP), or import any WireGuard .conf file.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onImportConfFile(null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_conf_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_file_open),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import .conf", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            pasteTargetCountry = null
                            showPasteDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("paste_conf_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_paste),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste Config", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        manualTargetCountry = null
                        showManualDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_server_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Custom WireGuard Server")
                }
            }
        }

        // Turbo-style Country IP Switcher Directory
        item {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Text(
                    text = "Country IP Switch (${uiState.countries.size - 1} Countries)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    label = { Text("Search country, city, or code (e.g. US, DE, SG)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("country_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CountryRegion.entries.forEach { region ->
                        FilterChip(
                            selected = selectedRegion == region,
                            onClick = { selectedRegion = region },
                            label = { Text(region.label) },
                            modifier = Modifier.testTag("region_chip_${region.name}")
                        )
                    }
                }
            }
        }

        items(filteredCountries, key = { it.code }) { country ->
            val linkedProfile = remember(uiState.profiles, country) {
                if (country.isAutoWarp) {
                    uiState.profiles.firstOrNull { it.providerType == ProviderType.WARP_AUTO }
                } else {
                    uiState.profiles.firstOrNull {
                        it.countryCode.equals(country.code, ignoreCase = true) ||
                            it.name.contains(country.name, ignoreCase = true)
                    }
                }
            }
            val isSelected = uiState.selectedCountry.code.equals(country.code, ignoreCase = true)
            CountryNodeRow(
                country = country,
                linkedProfile = linkedProfile,
                isSelected = isSelected,
                onClick = {
                    onSelectCountry(country) { needsConfig ->
                        configureTargetCountry = needsConfig
                    }
                },
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // Cloudflare WARP Anycast Edge Section
        item {
            Surface(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cloud),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Cloudflare WARP Anycast Edges",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Auto-routes via nearest encrypted edge",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = onProbeEndpoints,
                            enabled = !uiState.isProbingEndpoints,
                            modifier = Modifier.testTag("probe_endpoints_button")
                        ) {
                            if (uiState.isProbingEndpoints) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_speed),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ping")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    uiState.warpEndpoints.forEach { option ->
                        val isSelected = uiState.settings.selectedWarpEndpoint == option.endpoint
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { onSelectWarpEndpoint(option.endpoint) }
                                .testTag("warp_endpoint_${option.endpoint}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_radio_unchecked),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${option.endpoint} • ${option.detail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (option.latencyMs != null) {
                                    Text(
                                        text = "${option.latencyMs} ms",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (option.latencyMs < 150) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = { onProvisionWarp(uiState.settings.selectedWarpEndpoint) },
                        enabled = !uiState.isProvisioningWarp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provision_warp_button")
                    ) {
                        if (uiState.isProvisioningWarp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Registering WireGuard Keypair...")
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_key),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Provision New Free WARP Profile")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Saved Profiles (${uiState.profiles.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (uiState.profiles.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No saved profiles yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap any country above to attach a .conf file, or tap Connect on the Tunnel tab to auto-provision WARP.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.profiles, key = { it.id }) { profile ->
                ProfileRowCard(
                    profile = profile,
                    isActive = uiState.activeProfile?.id == profile.id,
                    onSelect = { onSelectProfile(profile.id) },
                    onDelete = { onDeleteProfile(profile.id) },
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }
        }
    }

    configureTargetCountry?.let { country ->
        CountryConfigureDialog(
            country = country,
            onDismiss = { configureTargetCountry = null },
            onImportConfFile = { target ->
                configureTargetCountry = null
                onImportConfFile(target)
            },
            onPasteConf = { target ->
                configureTargetCountry = null
                pasteTargetCountry = target
                showPasteDialog = true
            },
            onManualEntry = { target ->
                configureTargetCountry = null
                manualTargetCountry = target
                showManualDialog = true
            }
        )
    }

    if (showPasteDialog) {
        PasteConfigDialog(
            initialCountry = pasteTargetCountry,
            onDismiss = {
                showPasteDialog = false
                pasteTargetCountry = null
            },
            onConfirm = { raw, name, code, cName ->
                onPasteConfig(raw, name, code, cName)
                showPasteDialog = false
                pasteTargetCountry = null
            }
        )
    }

    if (showManualDialog) {
        ManualProfileDialog(
            initialCountry = manualTargetCountry,
            onGenerateKeyPair = onGenerateKeyPair,
            onDismiss = {
                showManualDialog = false
                manualTargetCountry = null
            },
            onSave = { name, priv, addr, dns, mtu, peerPub, psk, endpoint, allowed, keepalive, code, cName ->
                onSaveManualProfile(name, priv, addr, dns, mtu, peerPub, psk, endpoint, allowed, keepalive, code, cName)
                showManualDialog = false
                manualTargetCountry = null
            }
        )
    }
}

@Composable
private fun CountryNodeRow(
    country: CountryNode,
    linkedProfile: VpnProfile?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isReady = country.isAutoWarp || linkedProfile != null
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("country_node_${country.code}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.44f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = country.flagEmoji, fontSize = 24.sp)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = country.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (linkedProfile != null) {
                        "${country.city} • ${linkedProfile.endpoint}"
                    } else if (country.isAutoWarp) {
                        "${country.city} • Instant Free Tunnel"
                    } else {
                        "${country.city} • Tap to link WireGuard .conf"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    isReady -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Text(
                    text = when {
                        isSelected -> "ACTIVE"
                        country.isAutoWarp -> "FREE"
                        linkedProfile != null -> "READY"
                        else -> "ADD .CONF"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isReady -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfileRowCard(
    profile: VpnProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("profile_card_${profile.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Active profile",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_radio_unchecked),
                    contentDescription = "Inactive profile",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val flag = if (profile.countryCode.isNotBlank()) {
                    "${CountryCatalog.flagForCountryCode(profile.countryCode)} "
                } else ""
                Text(
                    text = "$flag${profile.name}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${if (profile.providerType == ProviderType.WARP_AUTO) "WARP" else "WireGuard"} • ${profile.endpoint}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "IP: ${profile.addresses} • Key: ${profile.publicKey.take(12)}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_profile_${profile.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete profile ${profile.name}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
