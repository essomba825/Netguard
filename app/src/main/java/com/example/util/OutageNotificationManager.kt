package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.model.ConnectivityState
import com.example.model.NetworkFaultType
import com.example.ui.components.errorCode

/**
 * OutageNotificationManager — Gestionnaire de notifications NetGuard.
 *
 * Architecture multi-canal selon Material Design 3 et les bonnes pratiques Android :
 *
 * Canal CRITIQUE (netguard_critical) : IMPORTANCE_HIGH
 *   → Pannes réseau majeures : OFFLINE, NO_INTERNET
 *   → Heads-up notification avec vibration
 *
 * Canal AVERTISSEMENT (netguard_warning) : IMPORTANCE_DEFAULT
 *   → Connexion dégradée : DEGRADED
 *   → Pas de heads-up, pas de vibration — indicateur discret
 *
 * Canal INFO (netguard_info) : IMPORTANCE_LOW
 *   → Restauration de connexion
 *   → Affiché uniquement si une panne a été notifiée au préalable
 *   → Pas de son, pas de vibration
 *
 * Règles de spam-protection :
 * - Cooldown de 60 secondes entre deux notifications critiques du même type
 * - La notification de restauration n'est envoyée QUE si une panne a été notifiée
 * - DEGRADED → indicateur discret (pas de heads-up, pas de vibration)
 */
object OutageNotificationManager {

    // ── Canaux ──────────────────────────────────────────────────────────────
    private const val CHANNEL_CRITICAL = "netguard_critical"
    private const val CHANNEL_WARNING  = "netguard_warning"
    private const val CHANNEL_INFO     = "netguard_info"

    // ── IDs de notification ──────────────────────────────────────────────────
    private const val NOTIF_ID_OUTAGE   = 99881  // Panne active (critique)
    private const val NOTIF_ID_DEGRADED = 99882  // Connexion dégradée (avertissement)
    private const val NOTIF_ID_RESTORED = 99883  // Restauration (info)
    private const val NOTIF_ID_SMS_BASE = 99900  // Tickets SMS (range)

    // ── État de cooldown ─────────────────────────────────────────────────────
    @Volatile private var lastCriticalNotifTimestamp: Long = 0L
    @Volatile private var lastNotifiedConnectivityState: ConnectivityState? = null
    @Volatile private var outageHasBeenNotified: Boolean = false

    private const val COOLDOWN_MS = 60_000L // 60 secondes entre deux notifications critiques

    // ─────────────────────────────────────────────────────────────────────────
    // Initialisation des canaux de notification
    // ─────────────────────────────────────────────────────────────────────────

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

        // Canal critique : pannes importantes avec heads-up + vibration
        val criticalChannel = NotificationChannel(
            CHANNEL_CRITICAL,
            "Alertes de Panne — NetGuard",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications prioritaires lors d'une panne ou perte d'Internet."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 150, 300)
            setShowBadge(true)
        }

        // Canal avertissement : connexion dégradée — discret, sans vibration
        val warningChannel = NotificationChannel(
            CHANNEL_WARNING,
            "Performances Réseau — NetGuard",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Indicateur discret lorsque la connexion est ralentie."
            enableVibration(false)
            setShowBadge(true)
        }

        // Canal info : restauration de connexion — silencieux
        val infoChannel = NotificationChannel(
            CHANNEL_INFO,
            "Restauration de Connexion — NetGuard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Confirmation discrète lorsque la connexion est rétablie."
            enableVibration(false)
            setShowBadge(false)
        }

        notificationManager.createNotificationChannel(criticalChannel)
        notificationManager.createNotificationChannel(warningChannel)
        notificationManager.createNotificationChannel(infoChannel)
    }

    // ── Compatibilité avec l'ancien appel createNotificationChannel() ──────
    fun createNotificationChannel(context: Context) = createNotificationChannels(context)

    // ─────────────────────────────────────────────────────────────────────────
    // Notification principale basée sur ConnectivityState
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Envoie (ou annule) la notification appropriée selon l'état de connectivité.
     *
     * Cette méthode est la source unique de vérité pour les notifications réseau.
     * Elle respecte le cooldown et évite le spam.
     *
     * @param state        État réseau actuel détecté
     * @param ssid         SSID supervisé (pour contextualiser le message)
     * @param latencyMs    Latence mesurée (pour DEGRADED)
     */
    fun notifyConnectivityChange(
        context: Context,
        state: ConnectivityState,
        ssid: String? = null,
        latencyMs: Int? = null
    ) {
        createNotificationChannels(context)

        val previousState = lastNotifiedConnectivityState

        // Éviter les notifications redondantes du même état
        if (state == previousState) {
            // Exception : si une panne active est toujours là, pas besoin de respammer
            return
        }

        val now = System.currentTimeMillis()

        when (state) {
            ConnectivityState.OFFLINE -> {
                // Cooldown pour éviter le spam en cas de reconnexions rapides
                if (now - lastCriticalNotifTimestamp < COOLDOWN_MS && previousState == ConnectivityState.OFFLINE) return

                lastCriticalNotifTimestamp = now
                lastNotifiedConnectivityState = state
                outageHasBeenNotified = true

                showOfflineNotification(context, ssid)
            }

            ConnectivityState.NO_INTERNET -> {
                if (now - lastCriticalNotifTimestamp < COOLDOWN_MS && previousState == ConnectivityState.NO_INTERNET) return

                lastCriticalNotifTimestamp = now
                lastNotifiedConnectivityState = state
                outageHasBeenNotified = true

                showNoInternetNotification(context, ssid)
            }

            ConnectivityState.DEGRADED -> {
                // DEGRADED → notification discrète, uniquement lors de la transition
                // (pas lors d'un maintien en état DEGRADED)
                lastNotifiedConnectivityState = state
                // outageHasBeenNotified reste false pour DEGRADED — on ne veut pas
                // déclencher une "restauration" si on passe de DEGRADED à ONLINE
                // sans avoir eu de panne critique.
                if (previousState != ConnectivityState.DEGRADED) {
                    showDegradedNotification(context, latencyMs)
                }
            }

            ConnectivityState.ONLINE, ConnectivityState.CONNECTING -> {
                lastNotifiedConnectivityState = state
                // Envoyer une notification de restauration UNIQUEMENT si une panne critique
                // a été notifiée précédemment (pas si on part de DEGRADED ou UNKNOWN).
                if (outageHasBeenNotified &&
                    (previousState == ConnectivityState.OFFLINE || previousState == ConnectivityState.NO_INTERNET)
                ) {
                    outageHasBeenNotified = false
                    showRestoredNotification(context, ssid)
                } else {
                    // Annuler les notifications actives sans envoyer de restauration
                    clearAllOutageNotifications(context)
                }
            }

            ConnectivityState.UNKNOWN -> {
                // Aucune notification pour l'état inconnu
                lastNotifiedConnectivityState = state
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Notifications individuelles
    // ─────────────────────────────────────────────────────────────────────────

    private fun showOfflineNotification(context: Context, ssid: String?) {
        val ssidInfo = if (!ssid.isNullOrBlank()) " (réseau : $ssid)" else ""
        val builder = buildNotification(
            context = context,
            channelId = CHANNEL_CRITICAL,
            title = "Connexion perdue",
            summary = "NetGuard ne détecte plus d'accès Internet$ssidInfo.",
            bigText = "Votre connexion réseau a été interrompue. Vérifiez que votre modem et votre routeur sont opérationnels.",
            priority = NotificationCompat.PRIORITY_HIGH,
            iconRes = android.R.drawable.stat_sys_warning
        )

        notify(context, NOTIF_ID_OUTAGE, builder)
        // Annuler la notification dégradée si elle était active
        cancel(context, NOTIF_ID_DEGRADED)
    }

    private fun showNoInternetNotification(context: Context, ssid: String?) {
        val ssidInfo = if (!ssid.isNullOrBlank()) " ($ssid)" else ""
        val builder = buildNotification(
            context = context,
            channelId = CHANNEL_CRITICAL,
            title = "Pas d'accès Internet",
            summary = "Wi-Fi connecté$ssidInfo mais Internet indisponible.",
            bigText = "Votre appareil est connecté au réseau Wi-Fi, mais l'accès Internet est coupé. Le problème est probablement du côté de votre opérateur (WAN).",
            priority = NotificationCompat.PRIORITY_HIGH,
            iconRes = android.R.drawable.stat_sys_warning
        )

        notify(context, NOTIF_ID_OUTAGE, builder)
        cancel(context, NOTIF_ID_DEGRADED)
    }

    private fun showDegradedNotification(context: Context, latencyMs: Int?) {
        val latencyInfo = if (latencyMs != null) " (latence : ${latencyMs}ms)" else ""
        val builder = buildNotification(
            context = context,
            channelId = CHANNEL_WARNING,
            title = "Connexion ralentie",
            summary = "Votre connexion semble plus lente que d'habitude$latencyInfo.",
            bigText = "Des performances réseau dégradées ont été détectées. La connexion reste active mais est ralentie. NetGuard continue de surveiller.",
            priority = NotificationCompat.PRIORITY_DEFAULT,
            iconRes = android.R.drawable.ic_dialog_info
        )

        notify(context, NOTIF_ID_DEGRADED, builder)
    }

    private fun showRestoredNotification(context: Context, ssid: String?) {
        val ssidInfo = if (!ssid.isNullOrBlank()) " ($ssid)" else ""
        val builder = buildNotification(
            context = context,
            channelId = CHANNEL_INFO,
            title = "Connexion rétablie",
            summary = "Votre accès Internet fonctionne à nouveau$ssidInfo.",
            bigText = "La connexion Internet a été rétablie. NetGuard surveille à nouveau votre réseau.",
            priority = NotificationCompat.PRIORITY_LOW,
            iconRes = android.R.drawable.ic_dialog_info
        )

        notify(context, NOTIF_ID_RESTORED, builder)
        // Annuler les notifications de panne
        cancel(context, NOTIF_ID_OUTAGE)
        cancel(context, NOTIF_ID_DEGRADED)
    }

    // ── Compatibilité avec l'ancien système de pannes NetworkFaultType ──────

    /**
     * Ancienne API conservée pour compatibilité avec le système de pannes simulées.
     * Délègue vers le nouveau système basé sur ConnectivityState.
     */
    fun showOutageSystemNotification(
        context: Context,
        faultType: NetworkFaultType,
        modemName: String
    ) {
        createNotificationChannels(context)

        // Intent d'ouverture de l'application
        val appIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val appPendingIntent = PendingIntent.getActivity(
            context, 0, appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isCritical = when (faultType) {
            NetworkFaultType.ISP_OUTAGE, NetworkFaultType.POWER_OUTAGE,
            NetworkFaultType.MODEM_OVERHEAT, NetworkFaultType.DNS_SERVER_DOWN -> true
            else -> false
        }

        val channelId = if (isCritical) CHANNEL_CRITICAL else CHANNEL_WARNING
        val priority  = if (isCritical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT

        val title   = if (isCritical) "Panne réseau détectée" else "Connexion dégradée"
        val summary = faultType.title
        val bigText = buildString {
            append("Équipement : $modemName\n")
            append("Diagnostic : ${faultType.title}\n\n")
            append(faultType.description)
            append("\n\nConseil : ${faultType.recommendedFix}")
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(if (isCritical) android.R.drawable.stat_sys_warning else android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setColor(if (isCritical) 0xFFEF4444.toInt() else 0xFFF59E0B.toInt())
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(appPendingIntent)

        notify(context, if (isCritical) NOTIF_ID_OUTAGE else NOTIF_ID_DEGRADED, builder)

        if (isCritical) {
            outageHasBeenNotified = true
            lastCriticalNotifTimestamp = System.currentTimeMillis()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Notification de suivi ticket SMS
    // ─────────────────────────────────────────────────────────────────────────

    fun showSmsTicketUpdateNotification(
        context: Context,
        sender: String,
        message: String,
        ticketRef: String,
        readableStatus: String
    ) {
        createNotificationChannels(context)

        val appIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val appPendingIntent = PendingIntent.getActivity(
            context, 2, appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_INFO)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Suivi ticket $ticketRef")
            .setContentText("Statut : $readableStatus")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Ticket : $ticketRef\nStatut : $readableStatus\nSupport : $sender\nMessage : $message")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setColor(0xFF0284C7.toInt())
            .setAutoCancel(true)
            .setContentIntent(appPendingIntent)

        notify(context, NOTIF_ID_SMS_BASE + (ticketRef.hashCode() % 100).coerceIn(0, 99), builder)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers permissions et nettoyage
    // ─────────────────────────────────────────────────────────────────────────

    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else true
    }

    fun openOverlaySettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
        }
    }

    /** Annule la notification de panne active (ancienne API). */
    fun clearNotification(context: Context) {
        clearAllOutageNotifications(context)
    }

    /** Annule toutes les notifications de panne et de dégradation. */
    fun clearAllOutageNotifications(context: Context) {
        cancel(context, NOTIF_ID_OUTAGE)
        cancel(context, NOTIF_ID_DEGRADED)
    }

    /** Réinitialise le cooldown et l'état de notification. */
    fun resetNotificationState() {
        lastCriticalNotifTimestamp = 0L
        lastNotifiedConnectivityState = null
        outageHasBeenNotified = false
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Constructeur de notification centralisé (DRY)
    // ─────────────────────────────────────────────────────────────────────────

    private fun buildNotification(
        context: Context,
        channelId: String,
        title: String,
        summary: String,
        bigText: String,
        priority: Int,
        iconRes: Int
    ): NotificationCompat.Builder {
        val appIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Couleur accent selon la gravité du canal
        val accentColor = when (channelId) {
            CHANNEL_CRITICAL -> 0xFFEF4444.toInt()  // Rouge
            CHANNEL_WARNING  -> 0xFFF59E0B.toInt()  // Ambre
            else             -> 0xFF22C55E.toInt()  // Vert (restauration)
        }

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(iconRes)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setColor(accentColor)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
    }

    private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        try {
            notificationManager?.notify(id, builder.build())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun cancel(context: Context, id: Int) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        try {
            notificationManager?.cancel(id)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
