package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.ConnectivityState
import com.example.util.NetworkStateEngine
import com.example.util.NetworkTransportType
import com.example.util.OutageNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * NetworkMonitorService — Service de surveillance réseau en arrière-plan (24/7).
 *
 * Permet à NetGuard Pro de détecter les coupures Internet, pertes de Wi-Fi supervisé
 * et restaurations même lorsque l'application est fermée ou en arrière-plan, et d'envoyer
 * immédiatement les notifications système via [OutageNotificationManager].
 */
class NetworkMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var periodicTransportJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OutageNotificationManager.createNotificationChannels(applicationContext)
        createServiceChannel()
        startForegroundWithType(buildPersistentNotification("Surveillance Wi-Fi active en arrière-plan"))
        startMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (monitorJob == null || monitorJob?.isActive != true) {
            startMonitoring()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        periodicTransportJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun getSupervisedSsid(): String {
        val prefs = getSharedPreferences("netguard_prefs", Context.MODE_PRIVATE)
        return prefs.getString("supervised_ssid", "")?.trim().orEmpty()
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        periodicTransportJob?.cancel()

        // 1. Flux réactif Android NetworkCallback (immédiat dès qu'un changement survient)
        monitorJob = serviceScope.launch {
            NetworkStateEngine.observeConnectivity(applicationContext).collectLatest { state ->
                val ssid = getSupervisedSsid()
                val transport = NetworkStateEngine.getNetworkTransportType(applicationContext, ssid)

                // Si le téléphone est sur données mobiles alors qu'un Wi-Fi est supervisé,
                // ne pas notifier comme "ONLINE" sur le Wi-Fi supervisé
                val effectiveState = when {
                    ssid.isNotBlank() && transport == NetworkTransportType.OFFLINE -> ConnectivityState.OFFLINE
                    else -> state
                }

                OutageNotificationManager.notifyConnectivityChange(
                    context = applicationContext,
                    state = effectiveState,
                    ssid = ssid.takeIf { it.isNotBlank() }
                )

                updatePersistentStatus(effectiveState, transport, ssid)
            }
        }

        // 2. Vérification périodique (toutes les 30s) pour suivre les changements de SSID/transport
        periodicTransportJob = serviceScope.launch {
            var lastTransport: NetworkTransportType? = null
            while (isActive) {
                delay(30_000L)
                val ssid = getSupervisedSsid()
                val transport = NetworkStateEngine.getNetworkTransportType(applicationContext, ssid)
                if (transport != lastTransport) {
                    lastTransport = transport
                    val currentConnectivity = NetworkStateEngine.getCurrentConnectivityState(applicationContext)
                    updatePersistentStatus(currentConnectivity, transport, ssid)
                }
            }
        }
    }

    private fun updatePersistentStatus(
        state: ConnectivityState,
        transport: NetworkTransportType,
        ssid: String
    ) {
        val ssidLabel = ssid.ifBlank { "Wi-Fi" }
        val statusText = when {
            state == ConnectivityState.OFFLINE -> "Hors ligne — aucune connexion active"
            state == ConnectivityState.NO_INTERNET -> "Coupure Internet détectée ($ssidLabel)"
            transport == NetworkTransportType.MOBILE_DATA && ssid.isNotBlank() ->
                "Sur Données Mobiles (hors $ssidLabel)"
            transport == NetworkTransportType.WIFI_OTHER && ssid.isNotBlank() ->
                "Connecté à un autre Wi-Fi (hors $ssidLabel)"
            state == ConnectivityState.ONLINE ->
                "Surveillance active — $ssidLabel en ligne"
            else -> "Surveillance réseau active ($ssidLabel)"
        }

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIF_ID_SERVICE, buildPersistentNotification(statusText))
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID_SERVICE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID_SERVICE, notification)
        }
    }

    private fun createServiceChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_SERVICE,
            "Surveillance en arrière-plan — NetGuard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Maintient la détection des coupures réseau lorsque l'application est fermée."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildPersistentNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_sms_logo)
            .setContentTitle("NetGuard Pro")
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_SERVICE = "netguard_monitor_service"
        private const val NOTIF_ID_SERVICE = 99801

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, NetworkMonitorService::class.java)
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (_: Exception) {
            }
        }

        fun startIfConfigured(context: Context) {
            val prefs = context.getSharedPreferences("netguard_prefs", Context.MODE_PRIVATE)
            val registered = prefs.getBoolean("django_registered", false)
            val ssid = prefs.getString("supervised_ssid", "").orEmpty()
            if (registered || ssid.isNotBlank()) {
                start(context)
            }
        }
    }
}
