package com.looi.app.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.objects.custom.CustomObjectDetectorOptions
import com.google.mlkit.common.model.LocalModel
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.looi.app.model.PersonProfile
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class FaceSignal(
    val present: Boolean,
    val faceCount: Int,
    val lookX: Float,
    val lookY: Float,
    val smiling: Boolean,
    val eyesClosed: Boolean,
    val ts: Long
)

class VisionAnalyzer(
    private val context: Context,
    private val isAllowed: () -> Boolean,
    private val isPowerSave: () -> Boolean,
    private val getPeople: () -> List<PersonProfile>,
    private val onFace: (FaceSignal) -> Unit,
    private val onIdentity: (PersonProfile?, List<Float>) -> Unit,
    private val onObject: (String) -> Unit,
    private val onGesture: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val faceDetector: FaceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .enableTracking()
            .build()
    )
    private val baseObjectDetector: ObjectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )
    private val customObjectDetector: ObjectDetector? = try {
        val assets = context.assets.list("")?.toSet() ?: emptySet()
        if ("efficientdet_lite0.tflite" in assets) {
            ObjectDetection.getClient(
                CustomObjectDetectorOptions.Builder(LocalModel.Builder().setAssetFilePath("efficientdet_lite0.tflite").build())
                    .setDetectorMode(CustomObjectDetectorOptions.STREAM_MODE)
                    .enableMultipleObjects()
                    .enableClassification()
                    .setMaxPerObjectLabelCount(3)
                    .build()
            )
        } else null
    } catch (_: Exception) { null }
    val objectModelLoaded: Boolean get() = customObjectDetector != null
    private val textRecognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val embedder = FaceEmbedder(context)
    val faceModelLoaded: Boolean get() = embedder.modelLoaded

    private val handLandmarker: HandLandmarker? = try {
        val assets = context.assets.list("")?.toSet() ?: emptySet()
        if ("hand_landmarker.task" in assets) {
            val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
            HandLandmarker.createFromOptions(
                context,
                HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(base)
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setNumHands(1)
                    .setMinHandDetectionConfidence(0.55f)
                    .setMinTrackingConfidence(0.55f)
                    .setResultListener { result, _ ->
                        val pts = result.landmarks().firstOrNull() ?: return@setResultListener
                        val gesture = classifyGesture(pts)
                        if (gesture == "OPEN_PALM") {
                            val nowMs = System.currentTimeMillis()
                            val cx = (pts[0].x() + pts[9].x() + pts[12].x()) / 3f
                            if (nowMs - palmWindowStart > 1300L) {
                                palmWindowStart = nowMs
                                palmMinX = cx
                                palmMaxX = cx
                            } else {
                                palmMinX = minOf(palmMinX, cx)
                                palmMaxX = maxOf(palmMaxX, cx)
                            }
                            if (palmMaxX - palmMinX > 0.16f && nowMs - lastWaveAt > 2200L) {
                                lastWaveAt = nowMs
                                onGesture("WAVE")
                            } else if (nowMs - lastPalmEmitAt > 1500L) {
                                lastPalmEmitAt = nowMs
                                onGesture("OPEN_PALM")
                            }
                        } else {
                            gesture?.let(onGesture)
                        }
                    }
                    .setErrorListener { _ -> }
                    .build()
            )
        } else null
    } catch (_: Exception) { null }
    val gestureModelLoaded: Boolean get() = handLandmarker != null

    private var lastAnalyzeAt = 0L
    private var frameCount = 0
    private var lastObjectAt = 0L
    private var lastEmbedAt = 0L
    private var lastGestureAt = 0L
    private var lastIdentityAt = 0L
    private var palmWindowStart = 0L
    private var palmMinX = 1f
    private var palmMaxX = 0f
    private var lastPalmEmitAt = 0L
    private var lastWaveAt = 0L
    private val ocrCallback = AtomicReference<((String) -> Unit)?>(null)
    @Volatile private var lastBitmap: Bitmap? = null
    @Volatile private var lastTimestampMs = 0L

    fun requestOcr(callback: (String) -> Unit) {
        ocrCallback.set(callback)
    }

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        val minInterval = if (isPowerSave()) 330L else 200L
        if (!isAllowed() || now - lastAnalyzeAt < minInterval) {
            imageProxy.close()
            return
        }
        lastAnalyzeAt = now
        frameCount++
        val media = imageProxy.image
        if (media == null) {
            imageProxy.close()
            return
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        val image = InputImage.fromMediaImage(media, rotation)
        val tasks = ArrayList<com.google.android.gms.tasks.Task<*>>()

        val faceTask = faceDetector.process(image)
            .addOnSuccessListener { faces ->
                if (faces.isEmpty()) {
                    onFace(FaceSignal(false, 0, 0f, 0f, false, false, now))
                } else {
                    val primary = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }!!
                    val b = primary.boundingBox
                    val cx = (b.left + b.right) / 2f; val cy = (b.top + b.bottom) / 2f
                    val w = max(1, media.width); val h = max(1, media.height)
                    val lx = ((cx - w / 2f) / (w / 2f)).coerceIn(-1f, 1f)
                    val ly = ((cy - h / 2f) / (h / 2f)).coerceIn(-1f, 1f)
                    val smile = (primary.smilingProbability ?: 0f) > 0.55f
                    val closed = (primary.leftEyeOpenProbability ?: 1f) < 0.28f && (primary.rightEyeOpenProbability ?: 1f) < 0.28f
                    onFace(FaceSignal(true, faces.size, lx, ly, smile, closed, now))
                    maybeIdentify(primary, imageProxy, now)
                }
            }
            .addOnFailureListener { }
        tasks.add(faceTask)

        if (now - lastObjectAt >= 900L) {
            lastObjectAt = now
            val detector = customObjectDetector ?: baseObjectDetector
            val objTask = detector.process(image)
                .addOnSuccessListener { objects ->
                    val label = objects.mapNotNull { o ->
                        val raw = o.labels.maxByOrNull { it.confidence }?.text?.lowercase()
                        if (o.labels.isNotEmpty() && (o.labels.maxByOrNull { it.confidence }?.confidence ?: 0f) < 0.45f) null else raw
                    }.firstOrNull()
                    if (!label.isNullOrBlank()) onObject(com.looi.app.engine.ObjectPerceptionEngine.mapLabel(label))
                }
                .addOnFailureListener { }
            tasks.add(objTask)
        }

        val ocr = ocrCallback.getAndSet(null)
        if (ocr != null) {
            val task = textRecognizer.process(image)
                .addOnSuccessListener { result -> ocr(result.text.take(2000)) }
                .addOnFailureListener { ocr("") }
            tasks.add(task)
        }

        if (handLandmarker != null && now - lastGestureAt >= 900L) {
            lastGestureAt = now
            val bmp = proxyToBitmap(imageProxy, rotation)
            if (bmp != null) {
                try {
                    val mp = BitmapImageBuilder(bmp).build()
                    lastTimestampMs = max(lastTimestampMs + 1, now)
                    handLandmarker.detectAsync(mp, lastTimestampMs)
                } catch (_: Exception) {}
            }
        }

        Tasks.whenAllComplete(tasks).addOnCompleteListener {
            try { imageProxy.close() } catch (_: Exception) {}
        }
    }

    private fun maybeIdentify(face: Face, proxy: ImageProxy, now: Long) {
        if (!embedder.modelLoaded || now - lastEmbedAt < 1100L || now - lastIdentityAt < 900L) return
        lastEmbedAt = now
        val bmp = proxyToBitmap(proxy, proxy.imageInfo.rotationDegrees) ?: return
        val b = face.boundingBox
        val rect = Rect(
            (b.left * bmp.width / max(1, proxy.width)).coerceIn(0, max(0, bmp.width - 1)),
            (b.top * bmp.height / max(1, proxy.height)).coerceIn(0, max(0, bmp.height - 1)),
            (b.right * bmp.width / max(1, proxy.width)).coerceIn(1, bmp.width),
            (b.bottom * bmp.height / max(1, proxy.height)).coerceIn(1, bmp.height)
        )
        val emb = embedder.embedding(bmp, rect) ?: return
        val match = getPeople().mapNotNull { p ->
            if (p.embedding.isEmpty()) null else p to FaceEmbedder.cosine(p.embedding, emb)
        }.filter { it.second >= 0.68f }.maxByOrNull { it.second }?.first
        lastIdentityAt = now
        onIdentity(match, emb)
    }

    fun embeddingFromBitmap(bitmap: Bitmap, rect: Rect? = null): List<Float>? {
        if (rect != null) return embedder.embedding(bitmap, rect)
        return try {
            val faces = Tasks.await(faceDetector.process(InputImage.fromBitmap(bitmap, 0)), 3, TimeUnit.SECONDS)
            val box = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.boundingBox
            embedder.embedding(bitmap, box)
        } catch (_: Exception) {
            null
        }
    }

    private fun classifyGesture(pts: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>): String? {
        if (pts.size < 21) return null
        fun ext(tip: Int, pip: Int) = pts[tip].y() < pts[pip].y() - 0.03f
        val thumbOut = abs(pts[4].x() - pts[2].x()) > 0.05f
        val thumbUp = thumbOut && pts[4].y() < pts[2].y() - 0.05f
        val index = ext(8, 6); val middle = ext(12, 10); val ring = ext(16, 14); val pinky = ext(20, 18)
        return when {
            thumbUp && !index && !middle && !ring && !pinky -> "THUMB_UP"
            index && middle && !ring && !pinky -> "VICTORY"
            index && middle && ring && pinky -> "OPEN_PALM"
            else -> null
        }
    }

    private fun proxyToBitmap(proxy: ImageProxy, rotation: Int): Bitmap? {
        return try {
            val mime = proxy.format
            if (mime == android.graphics.ImageFormat.JPEG) {
                val buf = proxy.planes[0].buffer
                val bytes = ByteArray(buf.remaining()); buf.get(bytes)
                return rotateIfNeeded(BitmapFactory.decodeByteArray(bytes, 0, bytes.size), rotation)
            }
            val w = proxy.width; val h = proxy.height
            val yPlane = proxy.planes[0]; val uPlane = proxy.planes[1]; val vPlane = proxy.planes[2]
            val yBuf = yPlane.buffer; val uBuf = uPlane.buffer; val vBuf = vPlane.buffer
            val yRow = yPlane.rowStride; val yPix = yPlane.pixelStride
            val uRow = uPlane.rowStride; val uPix = uPlane.pixelStride
            val vRow = vPlane.rowStride; val vPix = vPlane.pixelStride
            val out = IntArray(w * h)
            for (j in 0 until h) {
                val yOff = j * yRow
                val uvRow = (j shr 1)
                val uOff = uvRow * uRow
                val vOff = uvRow * vRow
                for (i in 0 until w) {
                    val y = (yBuf.get(yOff + i * yPix).toInt() and 0xFF)
                    val u = (uBuf.get(uOff + (i shr 1) * uPix).toInt() and 0xFF) - 128
                    val v = (vBuf.get(vOff + (i shr 1) * vPix).toInt() and 0xFF) - 128
                    val r = (y + 1.402f * v).toInt().coerceIn(0, 255)
                    val g = (y - 0.344136f * u - 0.714136f * v).toInt().coerceIn(0, 255)
                    val b = (y + 1.772f * u).toInt().coerceIn(0, 255)
                    out[j * w + i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            rotateIfNeeded(Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888), rotation)
        } catch (_: Exception) {
            null
        }
    }

    private fun rotateIfNeeded(src: Bitmap?, rotation: Int): Bitmap? {
        if (src == null || rotation == 0) return src
        val m = Matrix().apply { postRotate(rotation.toFloat()) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    fun close() {
        try { faceDetector.close() } catch (_: Exception) {}
        try { baseObjectDetector.close() } catch (_: Exception) {}
        try { customObjectDetector?.close() } catch (_: Exception) {}
        try { textRecognizer.close() } catch (_: Exception) {}
        try { handLandmarker?.close() } catch (_: Exception) {}
        embedder.close()
    }
}
