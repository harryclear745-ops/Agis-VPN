package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LogLevel
import com.example.ui.VpnUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: VpnUiState,
    onBuyRemoveAds: () -> Unit,
    onRestorePurchases: () -> Unit,
    onUpdateDns: (Boolean, String) -> Unit,
    onUpdateMtu: (Int) -> Unit,
    onUpdateIpv6: (Boolean) -> Unit,
    onToggleExcludedApp: (String) -> Unit,
    onClearLogs: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var dnsInput by remember(uiState.settings.dnsOverride) { mutableStateOf(uiState.settings.dnsOverride) }
    var mtuInput by remember(uiState.settings.mtu) { mutableStateOf(uiState.settings.mtu.toString()) }
    var appQuery by remember { mutableStateOf("") }
    var showLogs by remember { mutableStateOf(false) }

    val filteredApps = remember(uiState.launchableApps, appQuery) {
        if (appQuery.isBlank()) uiState.launchableApps
        else uiState.launchableApps.filter {
            it.label.contains(appQuery, ignoreCase = true) ||
                it.packageName.contains(appQuery, ignoreCase = true)
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Text(
                    text = "Settings, Ad-Free & Split Tunnel",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Manage Ad-Free upgrade, DNS routing, MTU, and per-app split tunneling.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Remove Ads In-App Purchase Card
        item {
            Surface(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (uiState.settings.isAdsRemoved) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (uiState.settings.isAdsRemoved) Icons.Filled.CheckCircle else Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (uiState.settings.isAdsRemoved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.settings.isAdsRemoved) "Ad-Free Lifetime Active" else "Remove Ads (In-App Purchase)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (uiState.settings.isAdsRemoved) {
                            "All rewarded ad prompts are permanently disabled for your account."
                        } else {
                            "Unlock permanent ad-free VPN experience via Google Play Billing (one-time purchase)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!uiState.settings.isAdsRemoved && uiState.billingState.statusMessage != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.billingState.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!uiState.settings.isAdsRemoved) {
                            Button(
                                onClick = onBuyRemoveAds,
                                enabled = !uiState.billingState.isPurchasing,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("buy_remove_ads_button")
                            ) {
                                Text(
                                    text = uiState.billingState.formattedPrice?.let { "Remove Ads • $it" }
                                        ?: "Remove Ads",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onRestorePurchases,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_purchases_button")
                        ) {
                            Text("Restore Purchase", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_dns),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Encrypted Tunnel DNS",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Override ISP DNS inside tunnel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = uiState.settings.useCustomDns,
                            onCheckedChange = { onUpdateDns(it, dnsInput) },
                            modifier = Modifier.testTag("custom_dns_switch")
                        )
                    }

                    if (uiState.settings.useCustomDns) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Cloudflare" to "1.1.1.1, 1.0.0.1",
                                "Quad9" to "9.9.9.9, 149.112.112.112",
                                "Google" to "8.8.8.8, 8.8.4.4"
                            ).forEach { (label, servers) ->
                                FilterChip(
                                    selected = dnsInput == servers,
                                    onClick = {
                                        dnsInput = servers
                                        onUpdateDns(true, servers)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = dnsInput,
                                onValueChange = { dnsInput = it },
                                label = { Text("DNS IPv4/IPv6") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onUpdateDns(true, dnsInput) },
                                modifier = Modifier.testTag("apply_dns_button")
                            ) {
                                Text("Apply")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tune),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tunnel MTU & IPv6",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "IPv6 Dual-Stack Routing",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Disable if your carrier drops IPv6 UDP",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.settings.ipv6Enabled,
                            onCheckedChange = onUpdateIpv6,
                            modifier = Modifier.testTag("ipv6_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = mtuInput,
                            onValueChange = { mtuInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("MTU (576-1500)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateMtu(mtuInput.toIntOrNull() ?: 1280) },
                            modifier = Modifier.testTag("apply_mtu_button")
                        ) {
                            Text("Set MTU")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showLogs,
                    onClick = { showLogs = false },
                    label = { Text("Split Tunnel (${uiState.settings.excludedPackages.size} bypassed)") },
                    modifier = Modifier.testTag("tab_split_tunnel")
                )
                FilterChip(
                    selected = showLogs,
                    onClick = { showLogs = true },
                    label = { Text("Engine Logs (${uiState.logs.size})") },
                    modifier = Modifier.testTag("tab_engine_logs")
                )
            }
        }

        if (!showLogs) {
            item {
                OutlinedTextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    label = { Text("Filter installed apps (check to bypass VPN)") },
                    singleLine = true,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                )
            }

            items(filteredApps, key = { it.packageName }) { app ->
                val bypassed = uiState.settings.excludedPackages.contains(app.packageName)
                Surface(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .clickable { onToggleExcludedApp(app.packageName) }
                        .testTag("split_app_${app.packageName}"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = bypassed,
                            onCheckedChange = { onToggleExcludedApp(app.packageName) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (bypassed) "Bypass" else "VPN",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (bypassed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_terminal),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "WireGuard Engine Telemetry",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row {
                        IconButton(
                            onClick = {
                                val text = uiState.logs.joinToString("\n") { entry ->
                                    "[${timeFormat.format(Date(entry.timestampMillis))}] ${entry.level.name}: ${entry.message}"
                                }
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("AegisVPN Logs", text))
                            },
                            modifier = Modifier.testTag("copy_logs_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = "Copy diagnostic logs",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Clear diagnostic logs")
                        }
                    }
                }
            }

            items(uiState.logs, key = { it.id }) { entry ->
                val color = when (entry.level) {
                    LogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                    LogLevel.SUCCESS -> MaterialTheme.colorScheme.secondary
                    LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
                    LogLevel.ERROR -> MaterialTheme.colorScheme.error
                }
                Surface(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = "[${timeFormat.format(Date(entry.timestampMillis))}] ${entry.message}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = color,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
