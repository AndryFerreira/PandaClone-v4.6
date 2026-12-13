package com.example.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.CloneLaunchActivity
import com.example.model.CloneInstance

/**
 * Fija accesos directos en el launcher del perfil normal con nombre e icono personalizado.
 */
object ShortcutHelper {

    fun isPinSupported(context: Context): Boolean =
        ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun pinCloneShortcut(context: Context, clone: CloneInstance): Result<Unit> {
        if (!isPinSupported(context)) {
            return Result.failure(IllegalStateException("El launcher actual no soporta accesos directos fijados."))
        }

        val launchIntent = Intent(context, CloneLaunchActivity::class.java).apply {
            action = CloneLaunchActivity.ACTION_LAUNCH_CLONE
            putExtra(CloneLaunchActivity.EXTRA_CLONE_ID, clone.id)
            putExtra(CloneLaunchActivity.EXTRA_CLONED_PACKAGE, clone.clonedPackageName)
        }

        val iconBitmap = CloneIconRenderer.renderBadgedCloneBitmap(
            context = context,
            packageName = clone.sourcePackageName,
            badgeColorHex = clone.badgeColorHex,
            iconStyle = clone.iconStyle,
            customIconPath = clone.customIconPath,
            slotBadgeText = clone.slotNumber.toString(),
            badgeText = clone.badgeText,
        )

        val shortcut = ShortcutInfoCompat.Builder(context, "panda_clone_${clone.id}")
            .setShortLabel(clone.customName.take(24))
            .setLongLabel(clone.customName)
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(launchIntent)
            .build()

        val callbackIntent = ShortcutManagerCompat.createShortcutResultIntent(context, shortcut)
        val successCallback = PendingIntent.getBroadcast(
            context,
            clone.id.hashCode(),
            callbackIntent,
            PendingIntent.FLAG_IMMUTABLE,
        )

        val pinned = ShortcutManagerCompat.requestPinShortcut(
            context,
            shortcut,
            successCallback.intentSender,
        )
        return if (pinned) Result.success(Unit)
        else Result.failure(IllegalStateException("No se pudo fijar el acceso directo."))
    }

    fun disableCloneShortcut(context: Context, cloneId: String) {
        runCatching {
            ShortcutManagerCompat.disableShortcuts(
                context,
                listOf("panda_clone_$cloneId"),
                "Instancia eliminada en Panda Clone",
            )
        }
    }
}
