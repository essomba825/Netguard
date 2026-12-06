package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.example.model.NetworkFaultType

/**
 * NetGuardOverlayManager — Gestionnaire de fenêtres d'urgence hors-application (WindowManager Overlay).
 *
 * Directives de design Vercel :
 * - Hiérarchie visuelle sobre et élégante (fond sombre Slate, bordure fine, typographie claire).
 * - Réduction de la charge cognitive : titre principal net, diagnostic synthétique.
 * - Note rassurante explicite sur la tarification standard SMS.
 * - Actions contextuelles claires : "Contacter le Support (SMS)" et "Ouvrir l'App".
 */
object NetGuardOverlayManager {

    private var overlayView: View? = null
    private var windowManager: WindowManager? = null

    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun requestOverlayPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                Toast.makeText(context, "Activez 'Autoriser la superposition' pour NetGuard", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Legacy entry point retained for old callers. NetGuard now uses a normal
     * dismissible Android notification instead of drawing a window over other apps.
     */
    fun showSystemOverlay(context: Context, faultType: NetworkFaultType, modemName: String) {
        hideSystemOverlay(context)
        if (faultType != NetworkFaultType.NONE_ONLINE) {
            OutageNotificationManager.showOutageSystemNotification(context, faultType, modemName)
        }
    }

    fun hideSystemOverlay(context: Context) {
        Handler(Looper.getMainLooper()).post {
            try {
                val view = overlayView
                if (view != null) {
                    // 1. Masquer immédiatement le composant visuel de l'écran
                    view.visibility = View.GONE
                    
                    // 2. Supprimer la vue du WindowManager de façon synchrone
                    val wm = windowManager 
                        ?: (context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                    wm?.removeViewImmediate(view)
                }
            } catch (e: Exception) {
                try {
                    val wm = windowManager 
                        ?: (context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                    overlayView?.let { wm?.removeView(it) }
                } catch (e2: Exception) {
                    e2.printStackTrace()
                }
            } finally {
                overlayView = null
                windowManager = null
            }
        }
    }
}
