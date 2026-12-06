package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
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
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.NetworkFaultType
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
import java.net.URLEncoder

const val SUPPORT_PHONE_NUMBER = "688137007"
const val SUPPORT_WHATSAPP_NUMBER = "237688137007"

/**
 * ChannelSelectionDialog — Modal de choix du canal de communication support FAI.
 * Design modernisé avec vraies icônes (WhatsApp, SMS, E-mail, Appel, Ticket).
 */
@Composable
fun ChannelSelectionDialog(
    faultType: NetworkFaultType,
    clientCode: String,
    onDismiss: () -> Unit,
    onCreateBackendTicket: () -> Unit
) {
    val context = LocalContext.current

    val diagnosticSummary = buildString {
        appendLine("Bonjour,")
        appendLine("Je signale une anomalie de connexion détectée par NetGuard.")
        if (clientCode.isNotBlank()) appendLine("Référence client : $clientCode")
        appendLine("Incident : ${faultType.title} (${faultType.errorCode})")
        appendLine("Priorité : ${faultType.severity}")
        appendLine("Observation : ${faultType.description}")
        appendLine("Action conseillée : ${faultType.recommendedFix}")
        appendLine("Merci de vérifier la ligne d'accès et de confirmer la prise en charge.")
        append("Cette analyse automatique reste à confirmer par un technicien.")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("channel_selection_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = NetCardSurface,
            shadowElevation = 20.dp,
            border = BorderStroke(1.dp, NetCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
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
                                imageVector = Icons.Default.Build,
                                contentDescription = null,
                                tint = NetSecondaryBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Contacter le Support",
                                color = NetTextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Choisissez un canal pour transmettre le diagnostic",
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
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fermer",
                            tint = NetTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Transparent Pricing & Network Note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFFFBEB))
                        .border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = NetWarningAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "SMS au tarif standard de votre opérateur (sans surcoût NetGuard). Idéal si votre connexion Internet est coupée.",
                        color = Color(0xFF92400E),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── Channel 1: SMS (Recommended without Internet) ─────────────
                ChannelOptionCard(
                    drawableRes = R.drawable.ic_sms_logo,
                    accentColor = Color(0xFF1A73E8),
                    badgeText = "RECOMMANDÉ SANS INTERNET",
                    title = "SMS de Secours Direct",
                    subtitle = "Envoie le diagnostic par SMS au support (688 13 70 07).",
                    actionLabel = "Envoyer par SMS",
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("smsto:$SUPPORT_PHONE_NUMBER")
                                putExtra("sms_body", diagnosticSummary)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                            onDismiss()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Impossible d'ouvrir les SMS : ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // ── Channel 2: WhatsApp ──────────────────────────────────────
                ChannelOptionCard(
                    drawableRes = R.drawable.ic_whatsapp_logo,
                    accentColor = Color(0xFF25D366),
                    badgeText = "DONNÉES MOBILES / 4G",
                    title = "WhatsApp Support",
                    subtitle = "Échangez en direct et envoyez des photos de vos voyants modem.",
                    actionLabel = "Ouvrir WhatsApp",
                    onClick = {
                        try {
                            val encoded = URLEncoder.encode(diagnosticSummary, "UTF-8")
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                data = Uri.parse("https://wa.me/$SUPPORT_WHATSAPP_NUMBER?text=$encoded")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                            onDismiss()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Application WhatsApp non installée.", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // ── Channel 3: Email Support ─────────────────────────────────
                ChannelOptionCard(
                    drawableRes = R.drawable.ic_email_logo,
                    accentColor = Color(0xFFEA4335),
                    badgeText = "RAPPORT COMPLET PAR E-MAIL",
                    title = "E-mail Support",
                    subtitle = "Transmet la fiche technique complète à support@netguard.cm.",
                    actionLabel = "Envoyer un E-mail",
                    onClick = {
                        try {
                            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support@netguard.cm")
                                putExtra(Intent.EXTRA_SUBJECT, "Incident réseau NetGuard - ${faultType.title}")
                                putExtra(Intent.EXTRA_TEXT, diagnosticSummary)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(emailIntent)
                            onDismiss()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Aucune application E-mail trouvée.", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // ── Channel 4: Direct Phone Call ─────────────────────────────
                ChannelOptionCard(
                    drawableRes = R.drawable.ic_phone_logo,
                    accentColor = Color(0xFF0891B2),
                    badgeText = "APPEL DIRECT 24/7",
                    title = "Appel Vocal Hotline",
                    subtitle = "Contactez directement un technicien d'astreinte au 688 13 70 07.",
                    actionLabel = "Appeler Hotline",
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_DIAL).apply {
                                data = Uri.parse("tel:$SUPPORT_PHONE_NUMBER")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                            onDismiss()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Erreur appel : ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // ── Channel 5: Automated Backend Ticket ──────────────────────
                ChannelOptionCard(
                    vectorIcon = Icons.AutoMirrored.Filled.Send,
                    accentColor = NetSecondaryBlue,
                    badgeText = "TICKET SYSTÈME CENTRAL",
                    title = "Créer un Ticket d'Incident",
                    subtitle = "Transmet le rapport directement au serveur central FAI.",
                    actionLabel = "Générer Ticket",
                    onClick = {
                        onCreateBackendTicket()
                        onDismiss()
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NetCardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = NetDarkBackground,
                        contentColor = NetTextSecondary
                    )
                ) {
                    Text("Fermer", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ChannelOptionCard(
    @DrawableRes drawableRes: Int? = null,
    vectorIcon: ImageVector? = null,
    accentColor: Color,
    badgeText: String,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = NetDarkBackground),
        border = BorderStroke(1.dp, NetCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Real Icon Container
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NetCardSurface)
                    .border(1.dp, NetCardBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (drawableRes != null) {
                    Image(
                        painter = painterResource(id = drawableRes),
                        contentDescription = title,
                        modifier = Modifier.size(28.dp)
                    )
                } else if (vectorIcon != null) {
                    Icon(
                        imageVector = vectorIcon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Main Content Column
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = accentColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = title,
                    color = NetTextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = subtitle,
                    color = NetTextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right Action Arrow
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = actionLabel,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
