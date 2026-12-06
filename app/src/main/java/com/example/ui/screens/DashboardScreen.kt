package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConnectivityState
import com.example.model.NetworkFaultType
import com.example.ui.NetworkUiState
import com.example.ui.theme.NetAlertRed
import com.example.ui.theme.NetCardBorder
import com.example.ui.theme.NetCardSurface
import com.example.ui.theme.NetDarkBackground
import com.example.ui.theme.NetOnlineGreen
import com.example.ui.theme.NetPrimaryCyan
import com.example.ui.theme.NetSecondaryBlue
import com.example.ui.theme.NetTextMuted
import com.example.ui.theme.NetTextPrimary
import com.example.ui.theme.NetTextSecondary
import com.example.ui.theme.NetWarningAmber

// ============================================================================
//  Dashboard Screen — Redesigned for Clarity & Decisive UX
//  Design principles from Vercel's agent design guide:
//  • One clear hero state — user knows their status in <1 second
//  • Progressive disclosure — actions surface only when contextually relevant
//  • Reduce cognitive load — plain language, strong hierarchy
//  • Micro-animations — living interface, not a static form
// ============================================================================

@Composable
fun DashboardScreen(
    uiState: NetworkUiState,
    onNavigateToSpeedTest: () -> Unit,
    onNavigateToModem3D: () -> Unit,
    onReportTechnician: () -> Unit,
    onSimulateFault: (NetworkFaultType) -> Unit = {},
    onOpenIncidentReport: () -> Unit = {},
    onToggleLiveMode: (Boolean) -> Unit = {},
    onOpenRegistration: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Utiliser directement networkConnectivityState comme source de vérité
    val connectivityState = uiState.networkConnectivityState
    val isHealthy = connectivityState == ConnectivityState.ONLINE
    val isOffline = connectivityState == ConnectivityState.OFFLINE
    val isDegraded = connectivityState == ConnectivityState.DEGRADED
    val isNoInternet = connectivityState == ConnectivityState.NO_INTERNET

    // Couleur de statut selon l'état réel
    val targetStatusColor = when (connectivityState) {
        ConnectivityState.ONLINE                -> NetOnlineGreen
        ConnectivityState.DEGRADED              -> NetWarningAmber
        ConnectivityState.NO_INTERNET           -> NetAlertRed
        ConnectivityState.OFFLINE               -> NetAlertRed
        ConnectivityState.CONNECTING            -> NetWarningAmber
        ConnectivityState.UNKNOWN               -> NetTextMuted
    }
    val statusColor by animateColorAsState(
        targetValue = targetStatusColor,
        animationSpec = tween(700, easing = EaseInOutCubic),
        label = "statusColor"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NetDarkBackground)
            .verticalScroll(rememberScrollState())
            .testTag("dashboard_screen")
    ) {

        // ── Section 1: Hero Status Card ─────────────────────────────────────
        // This is the single most important thing the user needs to see.
        // It answers: "Is my internet working right now?"
        HeroStatusCard(
            connectivityState = connectivityState,
            transportType = uiState.transportType,
            transportDetail = uiState.connectionTransportDetail,
            statusColor = statusColor,
            faultType = uiState.faultType,
            ssid = uiState.connectedSsid,
            supervisedSsid = uiState.supervisedSsid,
            latencyMs = uiState.latencyMs,
            jitterMs = uiState.jitterMs,
            packetLossPct = uiState.packetLossPct,
            hasFirstMeasurement = uiState.hasFirstMeasurement,
            wifiSignalLevel = uiState.wifiSignalLevelPct,
            wifiFrequencyBand = uiState.wifiFrequencyBand,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)
        )

        Spacer(Modifier.height(20.dp))

        // ── Section 2: Contextual Primary Action ────────────────────────────
        // Progressive disclosure: only show "Report Problem" action when offline/degraded.
        // When healthy, show "Inspect Modem" instead — a positive, forward action.
        PrimaryContextualAction(
            connectivityState = connectivityState,
            statusColor = statusColor,
            onReportTechnician = onReportTechnician,
            onOpenIncidentReport = onOpenIncidentReport,
            onNavigateToModem3D = onNavigateToModem3D,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(20.dp))

        // ── Section 3: Real-Time Metrics Pill Bar ───────────────────────────
        // Les métriques affichent "—" si le réseau est perdu (metricsUnavailable = true)
        // pour ne jamais montrer de vieilles valeurs comme actuelles.
        MetricPillRow(
            latencyMs = uiState.latencyMs,
            jitterMs = uiState.jitterMs,
            packetLoss = uiState.packetLossPct,
            isOnline = isHealthy,
            hasFirstMeasurement = uiState.hasFirstMeasurement,
            metricsUnavailable = uiState.metricsUnavailable,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(20.dp))

        // ── Section 4: Live Latency Chart ───────────────────────────────────
        // N'afficher l'historique que si online ou dégradé — pas pendant une panne
        if (uiState.pingHistory.isNotEmpty() && !uiState.metricsUnavailable) {
            LatencyChartCard(
                pingHistory = uiState.pingHistory,
                isOnline = isHealthy,
                statusColor = statusColor,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(20.dp))
        }

        // ── Section 5: Diagnostic hint ──────────────────────────────────────
        // Affiché pour tout état problématique (offline, no_internet, dégradé).
        if (connectivityState.hasProblem) {
            DiagnosticHintCard(
                connectivityState = connectivityState,
                faultType = uiState.faultType,
                statusColor = statusColor,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(20.dp))
        }

        // ── Section 6: Quick Navigation Row ─────────────────────────────────
        // Secondary actions, always available but visually subordinate
        QuickActionRow(
            onNavigateToSpeedTest = onNavigateToSpeedTest,
            onNavigateToModem3D = onNavigateToModem3D,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(24.dp))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Hero Status Card
// The #1 design rule: user answers "what is my status?" in under 1 second.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun HeroStatusCard(
    connectivityState: ConnectivityState,
    transportType: com.example.util.NetworkTransportType,
    transportDetail: String,
    statusColor: Color,
    faultType: NetworkFaultType,
    ssid: String?,
    supervisedSsid: String,
    latencyMs: Int,
    jitterMs: Int,
    packetLossPct: Double,
    hasFirstMeasurement: Boolean,
    wifiSignalLevel: Int,
    wifiFrequencyBand: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "heroPulse")

    // Pulse ring animation for the status orb
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringScale"
    )
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringAlpha"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = NetCardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            Brush.verticalGradient(
                colors = listOf(
                    statusColor.copy(alpha = 0.6f),
                    NetCardBorder.copy(alpha = 0.3f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            statusColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        radius = 600f
                    )
                )
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Status Orb with glowing outer ring
            Box(contentAlignment = Alignment.Center) {
                // Outer glowing aura
                Box(
                    modifier = Modifier
                        .size((76 * ringScale).dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = ringAlpha * 0.35f))
                )
                // Middle border ring
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.15f))
                        .border(2.dp, statusColor.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = when (connectivityState) {
                        ConnectivityState.ONLINE      -> Icons.Default.CloudDone
                        ConnectivityState.DEGRADED    -> Icons.Default.Warning
                        ConnectivityState.NO_INTERNET -> Icons.Default.WifiOff
                        ConnectivityState.OFFLINE     -> Icons.Default.WifiOff
                        ConnectivityState.CONNECTING  -> Icons.Default.Warning
                        ConnectivityState.UNKNOWN     -> Icons.Default.Warning
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Animated status title swap
            AnimatedContent(
                targetState = connectivityState,
                transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(200)) },
                label = "statusTitle"
            ) { state ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // ALL-CAPS Status state header
                    Text(
                        text = state.displayLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        letterSpacing = 1.4.sp
                    )

                    Spacer(Modifier.height(6.dp))

                    // Hero Headline Title
                    Text(
                        text = state.heroTitle,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = NetTextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(12.dp))

                    // Transport Pill Badge (Données Mobiles vs Wi-Fi Supervisé vs Autre Wi-Fi)
                    val (transportBadgeText, transportBadgeColor) = when (transportType) {
                        com.example.util.NetworkTransportType.WIFI_SUPERVISED ->
                            "📶 Wi-Fi Supervisé" to NetOnlineGreen
                        com.example.util.NetworkTransportType.WIFI_OTHER ->
                            "🌐 Autre Wi-Fi" to NetSecondaryBlue
                        com.example.util.NetworkTransportType.WIFI_PERMISSION_REQ ->
                            "📶 Wi-Fi Supervisé" to NetOnlineGreen
                        com.example.util.NetworkTransportType.MOBILE_DATA ->
                            "📱 Données Mobiles (4G/5G)" to NetPrimaryCyan
                        com.example.util.NetworkTransportType.OFFLINE ->
                            "❌ Hors Ligne" to NetAlertRed
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(transportBadgeColor.copy(alpha = 0.12f))
                                .border(1.dp, transportBadgeColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = transportBadgeText,
                                color = transportBadgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // WiFi Signal Level & Frequency Band (if on WiFi)
                        if (transportType.isWifi && wifiSignalLevel > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NetCardBorder.copy(alpha = 0.3f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "📶 $wifiSignalLevel% • $wifiFrequencyBand",
                                    color = NetTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Explanatory detail line
                    Text(
                        text = transportDetail,
                        fontSize = 13.sp,
                        color = NetTextSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            // Live Latency / Quality Pill Bar (Inline in Hero)
            if (connectivityState == ConnectivityState.ONLINE || connectivityState == ConnectivityState.DEGRADED) {
                Spacer(Modifier.height(16.dp))
                val badgeColor = if (connectivityState == ConnectivityState.ONLINE) NetOnlineGreen else NetWarningAmber
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(badgeColor.copy(alpha = 0.08f))
                            .border(1.dp, badgeColor.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (hasFirstMeasurement) "Ping ${latencyMs} ms" else "Mesure en cours...",
                            color = badgeColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (hasFirstMeasurement && jitterMs > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(NetSecondaryBlue.copy(alpha = 0.08f))
                                .border(1.dp, NetSecondaryBlue.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Jitter ${jitterMs} ms",
                                color = NetSecondaryBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Primary Contextual Action
// The one button that matters most in each state.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PrimaryContextualAction(
    connectivityState: ConnectivityState,
    statusColor: Color,
    onReportTechnician: () -> Unit,
    onOpenIncidentReport: () -> Unit,
    onNavigateToModem3D: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = connectivityState,
        transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(250)) },
        label = "primaryAction",
        modifier = modifier
    ) { state ->
        when (state) {
            ConnectivityState.ONLINE -> {
                // When healthy: offer a forward-looking action, not crisis management
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateToModem3D),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NetCardSurface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NetCardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NetSecondaryBlue.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Router, contentDescription = null, tint = NetSecondaryBlue, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("Visualiser le Modem 3D", color = NetTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text("Diagnostics avancés en temps réel", color = NetTextMuted, fontSize = 12.sp)
                            }
                        }
                        Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = NetTextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            ConnectivityState.DEGRADED, ConnectivityState.NO_INTERNET -> {
                // When degraded: show both options, primary being "report"
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = onReportTechnician,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = NetWarningAmber.copy(alpha = 0.12f),
                            contentColor = NetWarningAmber
                        )
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Signaler au Technicien", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    FilledTonalButton(
                        onClick = onOpenIncidentReport,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = NetCardSurface,
                            contentColor = NetTextSecondary
                        )
                    ) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Exporter le Rapport d'Incident", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
            }

            ConnectivityState.OFFLINE -> {
                // When completely offline: single unambiguous primary CTA
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = onReportTechnician,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = NetAlertRed,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Contacter un Technicien Maintenant", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    FilledTonalButton(
                        onClick = onOpenIncidentReport,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = NetCardSurface,
                            contentColor = NetTextSecondary
                        )
                    ) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Générer le Rapport d'Incident", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
            }

            ConnectivityState.CONNECTING, ConnectivityState.UNKNOWN -> {
                // État transitoire — pas d'action contextuelle affichée
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Metric Pill Row — compact, non-overwhelming network stats strip
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun MetricPillRow(
    latencyMs: Int,
    jitterMs: Int,
    packetLoss: Double,
    isOnline: Boolean,
    hasFirstMeasurement: Boolean,
    metricsUnavailable: Boolean = false,
    modifier: Modifier = Modifier
) {
    // "—" indique "pas encore mesuré" ou métriques invalides. "N/A" indique "hors ligne".
    val notMeasuredYet = isOnline && !hasFirstMeasurement
    // Si le réseau est perdu, ne jamais afficher les anciennes valeurs comme actuelles
    val showUnavailable = metricsUnavailable || !isOnline
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MetricPill(
            label = "Ping",
            value = when {
                showUnavailable -> "—"
                notMeasuredYet  -> "—"
                else            -> "${latencyMs}ms"
            },
            color = when {
                showUnavailable -> NetTextMuted
                notMeasuredYet  -> NetTextMuted
                latencyMs < 50  -> NetOnlineGreen
                latencyMs < 150 -> NetWarningAmber
                else            -> NetAlertRed
            },
            modifier = Modifier.weight(1f)
        )
        MetricPill(
            label = "Jitter",
            value = when {
                showUnavailable -> "—"
                notMeasuredYet  -> "—"
                else            -> "${jitterMs}ms"
            },
            color = if (!showUnavailable && hasFirstMeasurement) NetSecondaryBlue else NetTextMuted,
            modifier = Modifier.weight(1f)
        )
        MetricPill(
            label = "Perte",
            value = when {
                showUnavailable -> "—"
                notMeasuredYet  -> "—"
                else            -> "${packetLoss.toInt()}%"
            },
            color = when {
                showUnavailable  -> NetTextMuted
                notMeasuredYet   -> NetTextMuted
                packetLoss == 0.0 -> NetOnlineGreen
                packetLoss < 5.0  -> NetWarningAmber
                else              -> NetAlertRed
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = NetCardSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, NetCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = NetTextMuted,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Latency Chart Card — live sparkline, not overwhelming
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun LatencyChartCard(
    pingHistory: List<Int>,
    isOnline: Boolean,
    statusColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NetCardSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, NetCardBorder)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Latence Réseau",
                        color = NetTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Historique temps réel (ms)",
                        color = NetTextMuted,
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NetPrimaryCyan.copy(alpha = 0.07f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "LIVE · 3s",
                        color = NetPrimaryCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Latency sparkline chart
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
            ) {
                val history = pingHistory.map { it.toFloat() }
                if (history.size < 2) return@Canvas

                val maxVal = (history.max() * 1.2f).coerceAtLeast(1f)
                val minVal = 0f
                val range = maxVal - minVal

                val pts = history.mapIndexed { i, v ->
                    Offset(
                        x = i.toFloat() / (history.size - 1).coerceAtLeast(1) * size.width,
                        y = size.height - ((v - minVal) / range * size.height)
                    )
                }

                // Fill gradient under line
                val fillPath = Path().apply {
                    moveTo(pts.first().x, size.height)
                    pts.forEach { lineTo(it.x, it.y) }
                    lineTo(pts.last().x, size.height)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(statusColor.copy(alpha = 0.15f), statusColor.copy(alpha = 0f)),
                        startY = 0f,
                        endY = size.height
                    )
                )

                // Stroke line
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = path,
                    color = statusColor,
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                )

                // Terminal dot
                pts.lastOrNull()?.let {
                    drawCircle(color = statusColor, radius = 5f, center = it)
                    drawCircle(color = Color.White, radius = 3f, center = it)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Diagnostic Hint Card — shown only when a fault exists (progressive disclosure)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun DiagnosticHintCard(
    connectivityState: ConnectivityState,
    faultType: NetworkFaultType,
    statusColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = statusColor.copy(alpha = 0.06f)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CellTower, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Diagnostic • ${connectivityState.displayLabel}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
                Spacer(Modifier.height(4.dp))
                // Afficher le message contextuel selon l'état réel détecté
                val diagnosticText = when (connectivityState) {
                    ConnectivityState.NO_INTERNET ->
                        "Votre Wi-Fi fonctionne localement mais Internet est indisponible. " +
                        "Le problème vient probablement de votre opérateur (WAN/FAI). " +
                        "Vérifiez les voyants de votre modem."
                    ConnectivityState.OFFLINE ->
                        "Aucun réseau actif détecté. Vérifiez que le Wi-Fi est activé " +
                        "ou que vous avez une connexion données mobiles."
                    ConnectivityState.DEGRADED ->
                        "La connexion est active mais les performances sont dégradées. " +
                        faultType.recommendedFix
                    else -> faultType.recommendedFix
                }
                Text(
                    text = diagnosticText,
                    fontSize = 13.sp,
                    color = NetTextSecondary,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Quick Action Row — secondary navigation, visually lower priority
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun QuickActionRow(
    onNavigateToSpeedTest: () -> Unit,
    onNavigateToModem3D: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = "Outils Réseau",
            color = NetTextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionTile(
                icon = Icons.Default.Speed,
                label = "Test Débit",
                description = "Mesure téléchargement & upload",
                onClick = onNavigateToSpeedTest,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Default.Router,
                label = "Modem 3D",
                description = "Vue détaillée de l'équipement",
                onClick = onNavigateToModem3D,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NetCardSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, NetCardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NetSecondaryBlue.copy(alpha = 0.09f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = NetSecondaryBlue, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(label, color = NetTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.height(2.dp))
            Text(description, color = NetTextMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}
