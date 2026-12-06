package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.model.ConnectivityState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/**
 * NetworkTransportType — Type de transport physique et statut d'association au SSID.
 *
 * Permet de faire la différence exacte entre :
 * - WIFI_SUPERVISED     : Wi-Fi connecté et correspond au SSID supervisé
 * - WIFI_OTHER          : Wi-Fi connecté mais à un autre réseau que le SSID supervisé
 * - WIFI_PERMISSION_REQ : Wi-Fi connecté mais SSID inaccessible (permission Localisation manquante)
 * - MOBILE_DATA         : Données Mobiles / Cellulaire (GSM / 4G / 5G)
 * - OFFLINE             : Aucun réseau actif
 */
enum class NetworkTransportType {
    WIFI_SUPERVISED,
    WIFI_OTHER,
    WIFI_PERMISSION_REQ,
    MOBILE_DATA,
    OFFLINE;

    val isWifi: Boolean get() = this == WIFI_SUPERVISED || this == WIFI_OTHER || this == WIFI_PERMISSION_REQ
    val isMobileData: Boolean get() = this == MOBILE_DATA

    val displayLabel: String get() = when (this) {
        WIFI_SUPERVISED     -> "Wi-Fi Supervisé"
        WIFI_OTHER          -> "Wi-Fi Externe"
        WIFI_PERMISSION_REQ -> "Wi-Fi (SSID Inconnu)"
        MOBILE_DATA         -> "Données Mobiles (4G/5G)"
        OFFLINE             -> "Hors Ligne"
    }
}

/**
 * NetworkStateEngine — Moteur de détection réseau réactif basé sur NetworkCallback.
 *
 * Architecture :
 * - Enregistre un [ConnectivityManager.NetworkCallback] pour recevoir les événements
 *   réseau immédiatement (sans polling).
 * - Distingue correctement Wi-Fi connecté vs Internet validé via NET_CAPABILITY_VALIDATED.
 * - Distingue Wi-Fi supervisé vs Données Mobiles vs Wi-Fi tiers vs Permission manquante.
 * - Expose un [Flow] distinctUntilChanged pour éviter les mises à jour redondantes.
 */
object NetworkStateEngine {

    /**
     * Détermine le type de transport réseau et d'association SSID actuel.
     */
    fun getNetworkTransportType(context: Context, supervisedSsid: String): NetworkTransportType {
        val wifiDetails = WifiDetector.getConnectedWifiInfo(context)
        if (wifiDetails.isWifiConnected) {
            val ssid = wifiDetails.ssid
            return when {
                supervisedSsid.isNotBlank() && (ssid == supervisedSsid || ssid == "SSID indisponible" || ssid.isBlank()) -> NetworkTransportType.WIFI_SUPERVISED
                supervisedSsid.isBlank() -> NetworkTransportType.WIFI_SUPERVISED
                ssid != supervisedSsid && ssid != "SSID indisponible" && ssid.isNotBlank() -> NetworkTransportType.WIFI_OTHER
                else -> NetworkTransportType.WIFI_SUPERVISED
            }
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        return if (isCellular) NetworkTransportType.MOBILE_DATA else NetworkTransportType.OFFLINE
    }

    /**
     * Retourne un [Flow] qui émet un [ConnectivityState] à chaque changement
     * de l'état réseau réel détecté par Android.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeConnectivity(context: Context): Flow<ConnectivityState> = callbackFlow {

        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: run {
                    trySend(ConnectivityState.UNKNOWN)
                    awaitClose {}
                    return@callbackFlow
                }

        val availableNetworks = mutableSetOf<Network>()
        val validatedNetworks = mutableSetOf<Network>()

        fun recomputeAndEmit() {
            val state = when {
                validatedNetworks.isNotEmpty() -> ConnectivityState.ONLINE
                availableNetworks.isNotEmpty()  -> ConnectivityState.NO_INTERNET
                else                            -> ConnectivityState.OFFLINE
            }
            trySend(state)
        }

        val callback = object : ConnectivityManager.NetworkCallback() {

            override fun onAvailable(network: Network) {
                availableNetworks.add(network)
                if (validatedNetworks.isEmpty()) {
                    trySend(ConnectivityState.CONNECTING)
                }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val hasInternet = networkCapabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                )
                val isValidated = networkCapabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )

                if (hasInternet && isValidated) {
                    validatedNetworks.add(network)
                } else {
                    validatedNetworks.remove(network)
                }

                availableNetworks.add(network)
                recomputeAndEmit()
            }

            override fun onLost(network: Network) {
                availableNetworks.remove(network)
                validatedNetworks.remove(network)
                recomputeAndEmit()
            }

            override fun onUnavailable() {
                availableNetworks.clear()
                validatedNetworks.clear()
                trySend(ConnectivityState.OFFLINE)
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val initialState = getCurrentConnectivityState(connectivityManager)
        if (initialState == ConnectivityState.ONLINE) {
            val activeNetwork = connectivityManager.activeNetwork
            if (activeNetwork != null) {
                availableNetworks.add(activeNetwork)
                validatedNetworks.add(activeNetwork)
            }
        }
        trySend(initialState)

        try {
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (e: Exception) {
            trySend(ConnectivityState.UNKNOWN)
            awaitClose {}
            return@callbackFlow
        }

        awaitClose {
            try {
                connectivityManager.unregisterNetworkCallback(callback)
            } catch (e: Exception) {
                // Ignorer les erreurs de désenregistrement
            }
        }
    }.distinctUntilChanged().transformLatest { state ->
        if (state == ConnectivityState.OFFLINE || state == ConnectivityState.NO_INTERNET) {
            delay(8_000L)
        }
        emit(state)
    }

    /**
     * Lit l'état de connectivité actuel de façon synchrone.
     */
    fun getCurrentConnectivityState(context: Context): ConnectivityState {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ConnectivityState.UNKNOWN
        return getCurrentConnectivityState(cm)
    }

    private fun getCurrentConnectivityState(cm: ConnectivityManager): ConnectivityState {
        val activeNetwork = cm.activeNetwork ?: return ConnectivityState.OFFLINE
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return ConnectivityState.OFFLINE

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        return when {
            hasInternet && isValidated -> ConnectivityState.ONLINE
            hasInternet                -> ConnectivityState.NO_INTERNET
            else                       -> ConnectivityState.OFFLINE
        }
    }

    /**
     * Détermine si un réseau Wi-Fi est actuellement le transport actif.
     */
    fun isWifiTransport(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /**
     * Détermine si les données mobiles (cellulaire) sont le transport actif.
     */
    fun isMobileDataTransport(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }
}
