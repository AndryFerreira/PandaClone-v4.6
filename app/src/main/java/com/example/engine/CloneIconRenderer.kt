package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import com.example.model.CloneIconStyle
import java.io.File
import java.io.FileOutputStream

/**
 * Genera y almacena iconos personalizados para instancias clonadas (Bitmap real con marco/sello o foto del usuario).
 */
object CloneIconRenderer {

    private const val ICON_DIR = "clone_icons"
    private const val RENDER_SIZE_PX = 192

    fun savePickedIconImage(context: Context, cloneId: String, uri: Uri): String? = runCatching {
        val dir = File(context.filesDir, ICON_DIR).apply { mkdirs() }
        val safeName = cloneId.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".png"
        val outFile = File(dir, safeName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            val decoded = BitmapFactory.decodeStream(input) ?: return@runCatching null
            val scaled = Bitmap.createScaledBitmap(decoded, RENDER_SIZE_PX, RENDER_SIZE_PX, true)
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
        }
        outFile.absolutePath
    }.getOrNull()

    fun deleteCustomIconFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun clearOrphanIcons(context: Context, activePaths: Set<String>) {
        val dir = File(context.filesDir, ICON_DIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.absolutePath !in activePaths) {
                runCatching { file.delete() }
            }
        }
    }

    fun renderBadgedCloneBitmap(
        context: Context,
        packageName: String,
        badgeColorHex: Long,
        iconStyle: CloneIconStyle,
        customIconPath: String?,
        slotBadgeText: String = "P",
        badgeText: String? = null,
    ): Bitmap {
        val output = Bitmap.createBitmap(RENDER_SIZE_PX, RENDER_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val badgeColor = badgeColorHex.toInt()

        val sourceBitmap: Bitmap? = when {
            iconStyle == CloneIconStyle.CUSTOM_PHOTO && !customIconPath.isNullOrBlank() -> {
                runCatching { BitmapFactory.decodeFile(customIconPath) }.getOrNull()
            }
            else -> {
                val drawable = runCatching {
                    context.packageManager.getApplicationIcon(packageName)
                }.getOrNull()
                drawable?.let { drawableToBitmap(it, RENDER_SIZE_PX, RENDER_SIZE_PX) }
            }
        }

        val padding = if (iconStyle == CloneIconStyle.GRADIENT_RING) 18f else 8f
        val rect = RectF(padding, padding, RENDER_SIZE_PX - padding, RENDER_SIZE_PX - padding)

        if (iconStyle == CloneIconStyle.GRADIENT_RING) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(RectF(4f, 4f, RENDER_SIZE_PX - 4f, RENDER_SIZE_PX - 4f), 42f, 42f, bgPaint)

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f,
                    0f,
                    RENDER_SIZE_PX.toFloat(),
                    RENDER_SIZE_PX.toFloat(),
                    intArrayOf(0xFF00BCD4.toInt(), 0xFFFFB300.toInt(), badgeColor),
                    null,
                    android.graphics.Shader.TileMode.CLAMP,
                )
                style = Paint.Style.STROKE
                strokeWidth = 9f
            }
            canvas.drawRoundRect(RectF(8f, 8f, RENDER_SIZE_PX - 8f, RENDER_SIZE_PX - 8f), 38f, 38f, ringPaint)
        }

        if (sourceBitmap != null) {
            val clipPath = Path().apply {
                addRoundRect(rect, 32f, 32f, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(sourceBitmap, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
            canvas.drawRoundRect(rect, 32f, 32f, fallbackPaint)
        }

        if (!badgeText.isNullOrBlank()) {
            // Badge personalizado (texto/emoji) esquina superior derecha
            val text = badgeText.trim().take(4)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = if (text.length <= 2) 34f else 26f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val textWidth = textPaint.measureText(text)
            val pillWidth = maxOf(52f, textWidth + 24f)
            val pillHeight = 52f
            val right = RENDER_SIZE_PX - 4f
            val top = 4f
            val pillRect = RectF(right - pillWidth, top, right, top + pillHeight)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(
                RectF(pillRect.left - 4f, pillRect.top - 4f, pillRect.right + 4f, pillRect.bottom + 4f),
                30f, 30f, borderPaint,
            )
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB400FF.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, 26f, 26f, pillPaint)
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(text, pillRect.centerX(), pillRect.centerY() - yOffset, textPaint)
        }

        if (iconStyle == CloneIconStyle.ORIGINAL_BADGED) {
            // Sello Panda Clone en esquina inferior derecha cuando se elige estilo con sello
            val badgeRadius = 26f
            val cx = RENDER_SIZE_PX - badgeRadius - 6f
            val cy = RENDER_SIZE_PX - badgeRadius - 6f

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, badgeRadius + 4f, borderPaint)

            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = badgeColor
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, badgeRadius, pillPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = 24f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(slotBadgeText.take(2), cx, cy - yOffset, textPaint)
        }

        return output
    }

    private fun drawableToBitmap(drawable: Drawable, width: Int, height: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, width, height, true)
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
