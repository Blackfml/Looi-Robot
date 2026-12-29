package com.looi.app.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class FaceEmbedder(private val context: Context) {
    private var interpreter: Interpreter? = null
    var modelLoaded: Boolean = false
        private set
    private var inputSize = 112
    private var outputSize = 128

    init {
        try {
            val assets = context.assets.list("")?.toSet() ?: emptySet()
            if ("mobilefacenet.tflite" in assets) {
                val bytes = context.assets.open("mobilefacenet.tflite").use { it.readBytes() }
                val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { rewind() }
                val it = Interpreter(buf)
                val inShape = it.getInputTensor(0).shape()
                val outShape = it.getOutputTensor(0).shape()
                inputSize = inShape.getOrNull(1) ?: 112
                outputSize = outShape.lastOrNull() ?: 128
                interpreter = it
                modelLoaded = true
            }
        } catch (_: Exception) {
            modelLoaded = false
        }
    }

    fun embedding(bitmap: Bitmap, faceRect: Rect? = null): List<Float>? {
        val it = interpreter ?: return null
        return try {
            val src = if (faceRect != null && faceRect.width() > 4 && faceRect.height() > 4) {
                val side = maxOf(faceRect.width(), faceRect.height())
                val cx = faceRect.centerX(); val cy = faceRect.centerY()
                val half = side / 2
                val x = (cx - half).coerceIn(0, maxOf(0, bitmap.width - 1))
                val y = (cy - half).coerceIn(0, maxOf(0, bitmap.height - 1))
                val w = (half * 2).coerceIn(1, bitmap.width - x)
                val h = (half * 2).coerceIn(1, bitmap.height - y)
                Bitmap.createBitmap(bitmap, x, y, w, h)
            } else bitmap
            val scaled = Bitmap.createScaledBitmap(src, inputSize, inputSize, true)
            val input = ByteBuffer.allocateDirect(inputSize * inputSize * 3 * 4).order(ByteOrder.nativeOrder())
            val pixels = IntArray(inputSize * inputSize)
            scaled.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
            for (p in pixels) {
                val r = ((p shr 16) and 0xFF); val g = ((p shr 8) and 0xFF); val b = (p and 0xFF)
                input.putFloat((r - 127.5f) / 128f); input.putFloat((g - 127.5f) / 128f); input.putFloat((b - 127.5f) / 128f)
            }
            input.rewind()
            val out = Array(1) { FloatArray(outputSize) }
            it.run(input, out)
            val raw = out[0]
            var norm = 0f
            for (v in raw) norm += v * v
            norm = sqrt(norm).coerceAtLeast(1e-6f)
            val list = raw.map { it / norm }
            if (scaled !== src) scaled.recycle()
            if (src !== bitmap) src.recycle()
            list
        } catch (_: Exception) {
            null
        }
    }

    fun close() {
        try { interpreter?.close() } catch (_: Exception) {}
        interpreter = null
        modelLoaded = false
    }

    companion object {
        fun cosine(a: List<Float>, b: List<Float>): Float {
            if (a.isEmpty() || a.size != b.size) return -1f
            var dot = 0f; var na = 0f; var nb = 0f
            for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
            if (na == 0f || nb == 0f) return -1f
            return dot / (sqrt(na) * sqrt(nb))
        }
    }
}
