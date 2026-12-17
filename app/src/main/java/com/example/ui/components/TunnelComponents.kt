package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ads.RewardedAdUiState
import com.example.model.CountryCatalog
import com.example.model.IpTelemetry
import com.example.model.TunnelConnectionState
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

fun formatDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
}

@Composable
fun PowerOrbButton(
    connectionState: TunnelConnectionState,
    durationSec: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState is TunnelConnectionState.Connected
    val isHandshakeOk = (connectionState as? TunnelConnectionState.Connected)?.handshakeVerified == true
    val isBusy = connectionState is TunnelConnectionState.Connecting ||
        connectionState is TunnelConnectionState.Provisioning
    val isError = connectionState is TunnelConnectionState.Error

    val accentColor by animateColorAsState(
        targetValue = when {
            isConnected && isHandshakeOk -> MaterialTheme.colorScheme.secondary
            isConnected -> MaterialTheme.colorScheme.tertiary
            isBusy -> MaterialTheme.colorScheme.tertiary
            isError -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(300),
        label = "orbAccent"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    val actionLabel = when (connectionState) {
        TunnelConnectionState.Disconnected -> "CONNECT"
        TunnelConnectionState.Provisioning -> "PROVISIONING"
        TunnelConnectionState.Connecting -> "CONNECTING"
        is TunnelConnectionState.Connected -> "DISCONNECT"
        is TunnelConnectionState.Error -> "RETRY"
    }

    val cdText = when (connectionState) {
        is TunnelConnectionState.Connected -> "Disconnect VPN tunnel"
        else -> "Connect VPN tunnel"
    }

    Box(
        modifier = modifier
            .size(216.dp)
            .semantics { contentDescription = cdText },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.37f

            if (isConnected || isBusy) {
                val expandingRadius = baseRadius + (size.minDimension * 0.13f * pulseProgress)
                drawCircle(
                    color = accentColor.copy(alpha = (1f - pulseProgress) * 0.32f),
                    radius = expandingRadius,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isConnected) 0.24f else 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.5f
                ),
                radius = size.minDimension * 0.5f,
                center = center
            )

            drawCircle(
                color = accentColor.copy(alpha = 0.28f),
                radius = baseRadius + 8.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            if (isBusy) {
                drawArc(
                    color = accentColor,
                    startAngle = sweepAngle,
                    sweepAngle = 110f,
                    useCenter = false,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Surface(
            modifier = Modifier
                .size(152.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag("vpn_connect_button"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(2.dp, accentColor),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = accentColor,
                        strokeWidth = 3.dp
                    )
                } else if (isConnected) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(36.dp)
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_power),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isConnected) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatDuration(durationSec),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        ),
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
fun IpTelemetryCard(
    currentIp: IpTelemetry,
    baselineIp: IpTelemetry?,
    connectionState: TunnelConnectionState,
    onRefreshIp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState is TunnelConnectionState.Connected
    val ipChanged = isConnected &&
        baselineIp != null &&
        !currentIp.isLoading &&
        currentIp.ip != "Unavailable" &&
        currentIp.ip != baselineIp.ip

    val badgeColor = when {
        ipChanged -> MaterialTheme.colorScheme.secondary
        isConnected -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (ipChanged) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(
                            if (ipChanged) R.drawable.ic_verified_user else R.drawable.ic_public
                        ),
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            ipChanged -> "REAL IP CHANGED & VERIFIED"
                            isConnected -> "TUNNEL EGRESS IP"
                            else -> "CURRENT PUBLIC IP"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = badgeColor
                    )
                }
                IconButton(
                    onClick = onRefreshIp,
                    modifier = Modifier.testTag("refresh_ip_button")
                ) {
                    if (currentIp.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh public IP",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Text(
                text = currentIp.ip,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            val locationParts = listOf(currentIp.city, currentIp.country)
                .filter { it.isNotBlank() }
                .joinToString(", ")
            val flagPrefix = if (currentIp.countryCode.isNotBlank()) {
                "${CountryCatalog.flagForCountryCode(currentIp.countryCode)} "
            } else ""
            val subtitle = buildString {
                if (locationParts.isNotBlank()) {
                    append(flagPrefix)
                    append(locationParts)
                }
                if (currentIp.isp.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(currentIp.isp)
                }
                if (isEmpty()) {
                    append(currentIp.errorMessage ?: "Querying network interface...")
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (isConnected && baselineIp != null && baselineIp.ip != "Unavailable") {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Original ISP IP",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = baselineIp.ip,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsMetricCard(
    title: String,
    value: String,
    subValue: String,
    @DrawableRes iconRes: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ConnectionStatusBanner(
    connectionState: TunnelConnectionState,
    modifier: Modifier = Modifier
) {
    val (bg, fg, iconRes, text) = when (connectionState) {
        TunnelConnectionState.Disconnected -> BannerStyle(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurfaceVariant,
            R.drawable.ic_public,
            "Ready • Tap Connect for full WireGuard tunnel"
        )
        TunnelConnectionState.Provisioning -> BannerStyle(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
            null,
            "Generating Curve25519 keys & provisioning node..."
        )
        TunnelConnectionState.Connecting -> BannerStyle(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
            null,
            "Establishing WireGuard TUN interface..."
        )
        is TunnelConnectionState.Connected -> if (connectionState.handshakeVerified) {
            BannerStyle(
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.secondary,
                R.drawable.ic_verified_user,
                "Encrypted • Handshake verified (Web & Telegram tunneled)"
            )
        } else {
            BannerStyle(
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.tertiary,
                null,
                "TUN active • Completing peer handshake..."
            )
        }
        is TunnelConnectionState.Error -> BannerStyle(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            -1,
            connectionState.message
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (iconRes) {
                null -> Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                -1 -> Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                else -> Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class BannerStyle(
    val bg: Color,
    val fg: Color,
    val iconRes: Int?,
    val text: String
)

@Composable
fun DisconnectedRewardAdCard(
    rewardedAdState: RewardedAdUiState,
    rewardPassExpiresAtMillis: Long,
    formattedPrice: String?,
    onWatchRewardedAd: () -> Unit,
    onRemoveAdsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val passRemainingMins = ((rewardPassExpiresAtMillis - now) / 60_000L).coerceAtLeast(0L)
    val passActive = passRemainingMins > 0L

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (passActive) {
                            "Priority Country Pass ($passRemainingMins min left)"
                        } else {
                            "Rewarded Boost (Offline Only)"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (passActive) {
                    "Watch another short rewarded ad while disconnected to extend your Priority Pass by +60 min, or upgrade permanently."
                } else {
                    "Watch a short rewarded video ad while disconnected to unlock +60 min Priority Pass, or remove all ads forever."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onWatchRewardedAd,
                    enabled = rewardedAdState !is RewardedAdUiState.Showing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("watch_rewarded_ad_button")
                ) {
                    if (rewardedAdState is RewardedAdUiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Loading Ad...", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (passActive) "+60m Ad" else "Watch Ad",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRemoveAdsClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("remove_ads_card_button")
                ) {
                    Text(
                        text = formattedPrice?.let { "No Ads • $it" } ?: "Remove Ads",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
