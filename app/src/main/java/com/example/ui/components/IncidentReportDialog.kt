package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.OutageLog
import com.example.data.TechnicianTicket
import com.example.model.NetworkFaultType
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Diagnostic codes used in incident reports
val NetworkFaultType.errorCode: String
    get() = when (this) {
        NetworkFaultType.NONE_ONLINE -> "SYS_NOMINAL_10G"
        NetworkFaultType.ISP_OUTAGE -> "ERR_OPTICAL_LOSS_NRO_DISCONNECT"
        NetworkFaultType.POWER_OUTAGE -> "ERR_POWER_SUPPLY_12V_OFF"
        NetworkFaultType.FIBER_SIGNAL_LOW -> "ERR_OPTICAL_ATTENUATION_HIGH_28DBM"
        NetworkFaultType.DNS_SERVER_DOWN -> "ERR_DNS_RESOLVER_TIMEOUT"
        NetworkFaultType.WIFI_INTERFERENCE -> "ERR_WIFI_RF_JAMMING_CHANNEL"
        NetworkFaultType.DHCP_POOL_EXHAUSTED -> "ERR_DHCP_SUBNET_FULL_EXHAUSTED"
        NetworkFaultType.MODEM_OVERHEAT -> "ERR_CPU_THERMAL_SHUTDOWN_88C"
        NetworkFaultType.ETHERNET_CABLE_FAULT -> "ERR_ETH_PHY_LINK_BRIDE_10M"
    }

@Composable
fun IncidentReportDialog(
    faultType: NetworkFaultType,
    latencyMs: Int,
    packetLossPct: Double,
    outagesHistory: List<OutageLog>,
    ticket: TechnicianTicket?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val currentDateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRENCH).format(Date())
    val ticketNumber = ticket?.ticketNumber ?: "RPT-FR-${(10000..99999).random()}"

    var smsRecipientNumber by remember { mutableStateOf("688137007") }
    var showTechnicalDetails by remember { mutableStateOf(false) }

    val statusColor = when (faultType) {
        NetworkFaultType.NONE_ONLINE -> NetOnlineGreen
        NetworkFaultType.ISP_OUTAGE, NetworkFaultType.POWER_OUTAGE, NetworkFaultType.MODEM_OVERHEAT -> NetAlertRed
        else -> NetWarningAmber
    }

    val latencyText = when {
        latencyMs >= 999 -> "injoignable"
        latencyMs > 0 -> "$latencyMs ms"
        else -> "non disponible"
    }
    val packetLossText = if (packetLossPct.isFinite() && packetLossPct in 0.0..100.0) {
        "${String.format(Locale.FRANCE, "%.1f", packetLossPct)} %"
    } else {
        "non disponible"
    }
    val networkMeasures = "Latence : $latencyText • Perte de paquets : $packetLossText"
    val compactSmsText =
        "[NetGuard] Signalement #$ticketNumber : ${faultType.title} (${faultType.errorCode}). Merci de vérifier ma connexion."

    val fullReportText = buildString {
        appendLine("Bonjour,")
        appendLine("Je souhaite signaler une anomalie de connexion détectée par NetGuard.")
        appendLine()
        appendLine("Référence : $ticketNumber")
        appendLine("Date : $currentDateStr")
        appendLine("Priorité : ${faultType.severity}")
        appendLine("Problème détecté : ${faultType.title} (${faultType.errorCode})")
        appendLine("Mesures observées : $networkMeasures")
        appendLine("Analyse initiale : ${faultType.description}")
        appendLine("Action conseillée : ${faultType.recommendedFix}")
        appendLine()
        appendLine("Merci de vérifier la ligne d'accès et de me tenir informé(e) de la prise en charge.")
        append("Ce diagnostic automatique reste à confirmer par un technicien.")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
                .testTag("incident_report_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = NetCardSurface,
            shadowElevation = 20.dp,
            border = BorderStroke(1.dp, NetCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // ── Top Header Bar ─────────────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(NetSecondaryBlue.copy(alpha = 0.10f))
                                .border(1.dp, NetSecondaryBlue.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SupportAgent,
                                contentDescription = null,
                                tint = NetSecondaryBlue,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Signalement d'Incident",
                                color = NetTextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Transmettez l'alerte à votre intégrateur / FAI",
                                color = NetTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(NetDarkBackground)
                            .testTag("close_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fermer",
                            tint = NetTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── Diagnostic Summary Card ───────────────────────────────────
                Card(
                    colors = CardDefaults.cardColors(containerColor = NetDarkBackground),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "RÉFÉRENCE DOSSIER",
                                    color = NetTextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = ticketNumber,
                                    color = NetPrimaryCyan,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(statusColor.copy(alpha = 0.16f))
                                    .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = faultType.severity,
                                    color = statusColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = faultType.title,
                            color = NetTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = faultType.description,
                            color = NetTextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NetDarkBackground)
                                .border(1.dp, NetCardBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = NetPrimaryCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = faultType.recommendedFix,
                                color = NetTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── Canaux de Transmission (SMS / WhatsApp / Email / Appel) ───
                Card(
                    colors = CardDefaults.cardColors(containerColor = NetDarkBackground),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, NetCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NetWarningAmber.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CellTower,
                                    contentDescription = null,
                                    tint = NetWarningAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Envoyer le signalement",
                                    color = NetTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "SMS sans Internet, WhatsApp ou E-mail",
                                    color = NetTextMuted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = smsRecipientNumber,
                            onValueChange = { smsRecipientNumber = it },
                            label = { Text("N° Technicien / Intégrateur Télécom", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = null,
                                    tint = NetPrimaryCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NetPrimaryCyan,
                                unfocusedBorderColor = NetCardBorder,
                                focusedTextColor = NetTextPrimary,
                                unfocusedTextColor = NetTextPrimary,
                                focusedLabelColor = NetPrimaryCyan,
                                unfocusedLabelColor = NetTextMuted
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sms_recipient_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // 1. Primary Channel: SMS GSM (Recommended without Internet)
                        ChannelActionTile(
                            drawableRes = R.drawable.ic_sms_logo,
                            accentColor = Color(0xFF1A73E8),
                            title = "Envoyer par SMS GSM ($smsRecipientNumber)",
                            subtitle = "Fonctionne sans connexion Internet",
                            badge = "RECOMMANDÉ",
                            modifier = Modifier.testTag("send_sms_gsm_button"),
                            onClick = {
                                try {
                                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("smsto:${smsRecipientNumber.trim()}")
                                        putExtra("sms_body", compactSmsText)
                                    }
                                    context.startActivity(smsIntent)
                                    Toast.makeText(
                                        context,
                                        "Ouverture SMS pour envoi à $smsRecipientNumber",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Erreur lors de l'ouverture SMS: ${e.localizedMessage}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // 2. WhatsApp & Email Side-by-Side Cards with Real Icons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ChannelCompactCard(
                                drawableRes = R.drawable.ic_whatsapp_logo,
                                accentColor = Color(0xFF25D366),
                                title = "WhatsApp",
                                subtitle = "Message direct",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_whatsapp_button"),
                                onClick = {
                                    try {
                                        val cleanNum = smsRecipientNumber.trim().replace(" ", "").replace("+", "")
                                        val waNumber = if (cleanNum.startsWith("237")) cleanNum else "237$cleanNum"
                                        val waUri = Uri.parse("https://api.whatsapp.com/send?phone=$waNumber&text=${Uri.encode(fullReportText)}")
                                        val waIntent = Intent(Intent.ACTION_VIEW, waUri)
                                        context.startActivity(waIntent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Impossible d'ouvrir WhatsApp : ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )

                            ChannelCompactCard(
                                drawableRes = R.drawable.ic_email_logo,
                                accentColor = Color(0xFFEA4335),
                                title = "E-mail",
                                subtitle = "Support FAI",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_email_button"),
                                onClick = {
                                    try {
                                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:support@netguard.cm")
                                            putExtra(Intent.EXTRA_SUBJECT, "Rapport Incident Réseau #$ticketNumber")
                                            putExtra(Intent.EXTRA_TEXT, fullReportText)
                                        }
                                        context.startActivity(emailIntent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Erreur application E-mail : ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 3. Direct Phone Call
                        ChannelActionTile(
                            drawableRes = R.drawable.ic_phone_logo,
                            accentColor = NetPrimaryCyan,
                            title = "Appeler le technicien ($smsRecipientNumber)",
                            subtitle = "Appel vocal direct vers la hotline",
                            badge = null,
                            onClick = {
                                try {
                                    val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                        data = Uri.parse("tel:${smsRecipientNumber.trim()}")
                                    }
                                    context.startActivity(dialIntent)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Erreur appel : ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ── Quick Action Buttons (Copy / Share) ───────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(fullReportText))
                            Toast.makeText(context, "Fiche d'incident copiée !", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NetCardSurface, contentColor = NetTextPrimary),
                        border = BorderStroke(1.dp, NetCardBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("copy_report_button")
                    ) {
                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, tint = NetPrimaryCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Copier Fiche", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Incident Réseau - Ticket $ticketNumber")
                                putExtra(Intent.EXTRA_TEXT, fullReportText)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Partager le rapport"))
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NetPrimaryCyan),
                        border = BorderStroke(1.dp, NetPrimaryCyan.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("share_report_button")
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Partager", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ── Toggle Technical Details ──────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showTechnicalDetails = !showTechnicalDetails }
                        .background(NetCardSurface)
                        .border(1.dp, NetCardBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Assignment,
                            contentDescription = null,
                            tint = NetSecondaryBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Voir les détails techniques avancés",
                            color = NetTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = if (showTechnicalDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = NetTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(
                    visible = showTechnicalDetails,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NetCardSurface),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, NetCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Diagnostic de la connexion",
                                    color = NetPrimaryCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                TechnicalDataRow(label = "Incident", value = faultType.title)
                                TechnicalDataRow(label = "Code Erreur", value = faultType.errorCode)
                                TechnicalDataRow(label = "Latence", value = latencyText)
                                TechnicalDataRow(label = "Perte de paquets", value = packetLossText)
                                TechnicalDataRow(label = "Observation", value = faultType.description)
                                TechnicalDataRow(label = "Action conseillée", value = faultType.recommendedFix)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Rapport Brut (Format Texte) :",
                            color = NetTextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF020617))
                                .border(1.dp, NetCardBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = fullReportText,
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelActionTile(
    @DrawableRes drawableRes: Int,
    accentColor: Color,
    title: String,
    subtitle: String,
    badge: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = NetCardSurface,
        border = BorderStroke(1.dp, NetCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NetDarkBackground)
                    .border(1.dp, NetCardBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = title,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        color = NetTextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = subtitle,
                    color = NetTextSecondary,
                    fontSize = 11.sp
                )
            }
            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge,
                        color = accentColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelCompactCard(
    @DrawableRes drawableRes: Int,
    accentColor: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = NetCardSurface,
        border = BorderStroke(1.dp, NetCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NetDarkBackground)
                    .border(1.dp, NetCardBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = title,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    color = NetTextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = NetTextSecondary,
                    fontSize = 10.5.sp
                )
            }
        }
    }
}

@Composable
private fun TechnicalDataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = NetTextSecondary, fontSize = 11.sp)
        Text(text = value, color = NetTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
