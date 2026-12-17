package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ProviderType
import com.example.model.TunnelConnectionState
import com.example.ui.VpnUiState
import com.example.ui.components.ConnectionStatusBanner
import com.example.ui.components.DisconnectedRewardAdCard
import com.example.ui.components.IpTelemetryCard
import com.example.ui.components.PowerOrbButton
import com.example.ui.components.StatsMetricCard
import com.example.ui.components.formatBytes
import com.example.ui.components.formatSpeed
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun TunnelScreen(
    uiState: VpnUiState,
    onConnectClick: () -> Unit,
    onRefreshIp: () -> Unit,
    onWatchRewardedAd: () -> Unit,
    onRemoveAdsClick: () -> Unit,
    onNavigateToServers: () -> Unit,
    onNavigateToSettings: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val isDisconnected = uiState.connectionState is TunnelConnectionState.Disconnected ||
        uiState.connectionState is TunnelConnectionState.Error

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ConnectionStatusBanner(connectionState = uiState.connectionState)

            Spacer(modifier = Modifier.height(14.dp))

            // Turbo-style Country IP Switcher Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToServers)
                    .testTag("select_server_card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiState.selectedCountry.flagEmoji,
                                fontSize = 22.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = uiState.selectedCountry.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (uiState.settings.isAdsRemoved) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "AD-FREE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        val detail = uiState.activeProfile?.let {
                            val kind = if (it.providerType == ProviderType.WARP_AUTO) "WARP" else "WireGuard"
                            "$kind • ${it.endpoint}"
                        } ?: "Auto-provision WARP (${uiState.settings.selectedWarpEndpoint})"
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Switch",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Switch country or server",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            PowerOrbButton(
                connectionState = uiState.connectionState,
                durationSec = uiState.trafficStats.connectedDurationSec,
                onClick = onConnectClick
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Rewarded Ad Card — strictly visible ONLY when disconnected and ads are not removed
            if (isDisconnected && !uiState.settings.isAdsRemoved) {
                DisconnectedRewardAdCard(
                    rewardedAdState = uiState.rewardedAdState,
                    rewardPassExpiresAtMillis = uiState.settings.rewardPassExpiresAtMillis,
                    formattedPrice = uiState.billingState.formattedPrice,
                    onWatchRewardedAd = onWatchRewardedAd,
                    onRemoveAdsClick = onRemoveAdsClick
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatsMetricCard(
                    title = "DOWNLOAD",
                    value = formatSpeed(uiState.trafficStats.rxBytesPerSec),
                    subValue = "Total ${formatBytes(uiState.trafficStats.rxBytes)}",
                    iconRes = R.drawable.ic_arrow_down,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                StatsMetricCard(
                    title = "UPLOAD",
                    value = formatSpeed(uiState.trafficStats.txBytesPerSec),
                    subValue = "Total ${formatBytes(uiState.trafficStats.txBytes)}",
                    iconRes = R.drawable.ic_arrow_up,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            IpTelemetryCard(
                currentIp = uiState.currentIp,
                baselineIp = uiState.baselineIp,
                connectionState = uiState.connectionState,
                onRefreshIp = onRefreshIp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToSettings)
                    .testTag("routing_summary_card"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Full Device Tunnel • Web & Telegram",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val bypassedCount = uiState.settings.excludedPackages.size
                            val dnsText = if (uiState.settings.useCustomDns) uiState.settings.dnsOverride else "Profile DNS"
                            Text(
                                text = "DNS: $dnsText • MTU ${uiState.settings.mtu}" +
                                    if (bypassedCount > 0) " • $bypassedCount bypassed" else " • All apps protected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_dns),
                        contentDescription = "Configure DNS and split tunnel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (uiState.connectionState is TunnelConnectionState.Connected &&
                !uiState.connectionState.handshakeVerified
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Tip: If handshake stays pending on mobile data, try switching WARP Edge IP or Port 500 in Locations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}
