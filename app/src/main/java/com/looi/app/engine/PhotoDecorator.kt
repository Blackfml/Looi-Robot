package com.looi.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.looi.app.model.PhotoFilter
import java.io.File
import java.io.FileOutputStream

object PhotoDecorator {
    fun applyFilter(src: Bitmap, filter: PhotoFilter): Bitmap {
        val matrix = when (filter) {
            PhotoFilter.NATURAL -> ColorMatrix()
            PhotoFilter.VIBRANTE -> ColorMatrix().apply { setSaturation(1.45f) }
            PhotoFilter.RETRO -> ColorMatrix().apply { setSaturation(0.75f); postConcat(ColorMatrix(floatArrayOf(1.06f,0f,0f,0f,8f, 0f,1.02f,0f,0f,4f, 0f,0f,0.88f,0f,0f, 0f,0f,0f,1f,0f))) }
            PhotoFilter.SEPIA -> ColorMatrix(floatArrayOf(0.393f,0.769f,0.189f,0f,0f, 0.349f,0.686f,0.168f,0f,0f, 0.272f,0.534f,0.131f,0f,0f, 0f,0f,0f,1f,0f))
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
        c.drawBitmap(src, 0f, 0f, p)
        return out
    }

    fun decorate(
        src: Bitmap,
        filter: PhotoFilter,
        caption: String,
        footer: String,
        frame: Boolean = true,
        looiEyes: Boolean = true,
        hearts: Boolean = true
    ): Bitmap {
        val filtered = applyFilter(src, filter)
        val border = if (frame) (filtered.width * 0.045f).toInt().coerceAtLeast(16) else 0
        val band = if (frame) (filtered.height * 0.16f).toInt().coerceAtLeast(70) else 0
        val out = Bitmap.createBitmap(filtered.width + border * 2, filtered.height + border * 2 + band, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(if (frame) Color.rgb(250, 248, 244) else Color.BLACK)
        c.drawBitmap(filtered, border.toFloat(), border.toFloat(), null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (frame) {
            paint.color = Color.rgb(40, 48, 58); paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = band * 0.20f
            c.drawText("Férias com LOOI", border.toFloat(), border + filtered.height + band * 0.30f, paint)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = band * 0.15f; paint.color = Color.rgb(95, 105, 118)
            c.drawText(caption.take(46), border.toFloat(), border + filtered.height + band * 0.58f, paint)
            paint.textSize = band * 0.12f
            c.drawText(footer.take(60), border.toFloat(), border + filtered.height + band * 0.82f, paint)
        }
        if (looiEyes) {
            val cx = out.width - border - 54f; val cy = border + 48f
            paint.color = Color.argb(200, 0, 0, 0); c.drawCircle(cx, cy, 46f, paint)
            paint.color = Color.rgb(95, 242, 255)
            c.drawOval(RectF(cx - 30f, cy - 19f, cx - 6f, cy + 19f), paint)
            c.drawOval(RectF(cx + 6f, cy - 19f, cx + 30f, cy + 19f), paint)
            paint.color = Color.WHITE
            c.drawCircle(cx - 20f, cy - 6f, 4f, paint); c.drawCircle(cx + 16f, cy - 6f, 4f, paint)
        }
        if (hearts) {
            paint.color = Color.rgb(255, 111, 150)
            val hx = border + 28f; val hy = border + 30f
            for (i in 0..2) {
                val x = hx + i * 26f; val y = hy + (i % 2) * 16f
                c.drawCircle(x, y, 6f, paint); c.drawCircle(x + 10f, y, 6f, paint)
                c.drawRect(x, y, x + 10f, y + 10f, paint)
                val path = android.graphics.Path().apply { moveTo(x, y + 10f); lineTo(x + 15f, y + 10f); lineTo(x + 7.5f, y + 21f); close() }
                c.drawPath(path, paint)
            }
        }
        return out
    }

    fun savePhoto(context: Context, bitmap: Bitmap, filter: PhotoFilter, caption: String, footer: String, frame: Boolean, looiEyes: Boolean, hearts: Boolean): Pair<File, PhotoFilter> {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(dir, "looi_${System.currentTimeMillis()}.jpg")
        val finalBmp = decorate(bitmap, filter, caption, footer, frame, looiEyes, hearts)
        FileOutputStream(file).use { out -> finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        if (finalBmp !== bitmap) finalBmp.recycle()
        return file to filter
    }

    fun decodeFile(path: String): Bitmap? = try { BitmapFactory.decodeFile(path) } catch (_: Exception) { null }
}
