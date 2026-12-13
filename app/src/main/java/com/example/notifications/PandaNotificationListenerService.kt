package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.CloneLaunchActivity
import com.example.R
import com.example.data.PandaClonePreferences
import com.example.data.local.CloneNotificationEntity
import com.example.data.local.PandaCloneDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Escucha notificaciones reales en el perfil normal para atribuir alertas por cada paquete clonado.
 */
class PandaNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val extras = sbn.notification?.extras
        val title = extras?.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val body = extras?.getCharSequence("android.text")?.toString()?.trim().orEmpty()
        val sbnKey = sbn.key ?: "${pkg}_${sbn.id}"

        serviceScope.launch {
            val dao = PandaCloneDatabase.getInstance(applicationContext).pandaCloneDao()
            val clone = dao.findCloneByClonedPackage(pkg) ?: return@launch
            if (!clone.notificationsEnabled) return@launch

            dao.insertNotification(
                CloneNotificationEntity(
                    cloneId = clone.id,
                    clonedPackageName = pkg,
                    cloneName = clone.customName,
                    badgeColorHex = clone.badgeColorHex,
                    title = title.ifEmpty { clone.customName },
                    body = body.ifEmpty { "Actividad en ${clone.customName}" },
                    postedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    isActive = true,
                    sbnKey = sbnKey,
                )
            )

            val globalMirror = PandaClonePreferences(applicationContext)
                .settingsFlow
                .first()
                .globalNotificationMirroring

            if (globalMirror && clone.mirrorNotifications && hasPostNotificationsPermission()) {
                postTaggedCloneNotification(
                    cloneId = clone.id,
                    cloneName = clone.customName,
                    clonedPkg = clone.clonedPackageName,
                    badgeColor = clone.badgeColorHex,
                    title = title.ifEmpty { clone.originalAppName },
                    body = body.ifEmpty { "Nueva alerta en ${clone.customName}" },
                )
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        val key = sbn.key ?: return
        serviceScope.launch {
            PandaCloneDatabase.getInstance(applicationContext)
                .pandaCloneDao()
                .markNotificationRemoved(key)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_CLONE_ALERTS,
                "Alertas por instancia clonada",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Identifica claramente de qué clon proviene cada notificación."
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun postTaggedCloneNotification(
        cloneId: String,
        cloneName: String,
        clonedPkg: String,
        badgeColor: Long,
        title: String,
        body: String,
    ) {
        val launchIntent = Intent(applicationContext, CloneLaunchActivity::class.java).apply {
            action = CloneLaunchActivity.ACTION_LAUNCH_CLONE
            putExtra(CloneLaunchActivity.EXTRA_CLONE_ID, cloneId)
            putExtra(CloneLaunchActivity.EXTRA_CLONED_PACKAGE, clonedPkg)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            cloneId.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_CLONE_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setColor(badgeColor.toInt())
            .setContentTitle("[$cloneName] $title")
            .setContentText(body)
            .setGroup("panda_clone_$cloneId")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(cloneId.hashCode(), notification)
        }
    }

    companion object {
        const val CHANNEL_CLONE_ALERTS = "panda_clone_tagged_alerts"
    }
}
