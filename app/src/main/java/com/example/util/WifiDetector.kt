package com.example.util

import android.content.Context
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class WifiConnectionDetails(
    val isWifiConnected: Boolean,
    val ssid: String,
    val bssid: String?,
    val signalLevelPct: Int,
    val frequencyBand: String
)

object WifiDetector {
    fun isSystemLocationEnabled(context: Context): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return LocationManagerCompat.isLocationEnabled(locationManager)
    }

    /**
     * Version asynchrone recommandée sur Android 12+ (API 31+) :
     * utilise NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) car l'appel synchrone
     * getNetworkCapabilities(activeNetwork) masque toujours le SSID en "<unknown ssid>".
     */
    suspend fun getConnectedWifiInfoAsync(context: Context): WifiConnectionDetails {
        val syncDetails = getConnectedWifiInfo(context)
        if (!syncDetails.isWifiConnected) return syncDetails
        if (syncDetails.ssid != "SSID indisponible") return syncDetails
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return syncDetails

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return syncDetails

        val callbackResult = withTimeoutOrNull(1500L) {
            suspendCancellableCoroutine<WifiConnectionDetails?> { cont ->
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()

                val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities
                    ) {
                        val transportInfo = networkCapabilities.transportInfo
                        if (transportInfo is WifiInfo) {
                            val rawSsid = transportInfo.ssid?.replace("\"", "").orEmpty()
                            if (rawSsid.isNotBlank() && rawSsid != "<unknown ssid>") {
                                val details = buildDetailsFromWifiInfo(
                                    ssid = rawSsid,
                                    bssid = transportInfo.bssid,
                                    rssi = transportInfo.rssi,
                                    frequency = transportInfo.frequency
                                )
                                try {
                                    connectivityManager.unregisterNetworkCallback(this)
                                } catch (_: Exception) {
                                }
                                if (cont.isActive) cont.resume(details)
                            }
                        }
                    }
                }

                try {
                    connectivityManager.registerNetworkCallback(request, callback)
                    cont.invokeOnCancellation {
                        try {
                            connectivityManager.unregisterNetworkCallback(callback)
                        } catch (_: Exception) {
                        }
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

        return callbackResult ?: syncDetails
    }

    /**
     * Récupère les informations du réseau Wi-Fi actuellement connecté (synchrone).
     */
    @Suppress("DEPRECATION")
    fun getConnectedWifiInfo(context: Context): WifiConnectionDetails {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivityManager?.activeNetwork
        val capabilities = connectivityManager?.getNetworkCapabilities(activeNetwork)

        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        if (!isWifi) {
            return WifiConnectionDetails(
                isWifiConnected = false,
                ssid = "Données Mobiles / Non Connecté",
                bssid = null,
                signalLevelPct = 0,
                frequencyBand = "N/A"
            )
        }

        var ssid = ""
        var bssid: String? = null
        var rssi = -65
        var frequency = 5000

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val transportInfo = capabilities?.transportInfo
            if (transportInfo is WifiInfo) {
                ssid = transportInfo.ssid?.replace("\"", "") ?: ""
                bssid = transportInfo.bssid
                rssi = transportInfo.rssi
                frequency = transportInfo.frequency
            }
            if (ssid.isBlank() || ssid == "<unknown ssid>") {
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val legacyInfo: WifiInfo? = wifiManager?.connectionInfo
                val legacySsid = legacyInfo?.ssid?.replace("\"", "").orEmpty()
                if (legacySsid.isNotBlank() && legacySsid != "<unknown ssid>") {
                    ssid = legacySsid
                    if (bssid.isNullOrBlank()) bssid = legacyInfo?.bssid
                    if (rssi == -65) rssi = legacyInfo?.rssi ?: -65
                    if (frequency == 5000) frequency = legacyInfo?.frequency ?: 5000
                }
            }
        } else {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val wifiInfo: WifiInfo? = wifiManager?.connectionInfo
            ssid = wifiInfo?.ssid?.replace("\"", "") ?: ""
            bssid = wifiInfo?.bssid
            rssi = wifiInfo?.rssi ?: -65
            frequency = wifiInfo?.frequency ?: 5000
        }

        return buildDetailsFromWifiInfo(
            ssid = ssid,
            bssid = bssid,
            rssi = rssi,
            frequency = frequency
        )
    }

    private fun buildDetailsFromWifiInfo(
        ssid: String,
        bssid: String?,
        rssi: Int,
        frequency: Int
    ): WifiConnectionDetails {
        val cleanSsid = if (ssid.isBlank() || ssid == "<unknown ssid>") {
            "SSID indisponible"
        } else {
            ssid
        }

        val signalLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WifiManager.calculateSignalLevel(rssi, 5) * 25
        } else {
            @Suppress("DEPRECATION")
            WifiManager.calculateSignalLevel(rssi, 100)
        }

        val band = when {
            frequency >= 5925 -> "6 GHz"
            frequency >= 4900 -> "5 GHz"
            else -> "2.4 GHz"
        }

        return WifiConnectionDetails(
            isWifiConnected = true,
            ssid = cleanSsid,
            bssid = bssid,
            signalLevelPct = signalLevel.coerceIn(10, 100),
            frequencyBand = band
        )
    }
}
