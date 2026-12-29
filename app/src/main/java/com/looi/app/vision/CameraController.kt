package com.looi.app.vision

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.looi.app.model.PersonProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CameraController(
    private val appContext: Context,
    private val onFace: (FaceSignal) -> Unit,
    private val onIdentity: (PersonProfile?, List<Float>) -> Unit,
    private val onObject: (String) -> Unit,
    private val onGesture: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var analyzer: VisionAnalyzer? = null
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var boundOwner: LifecycleOwner? = null
    private var previewView: PreviewView? = null
    private var paused = true
    private var powerSave = false
    private var allowed = true
    private var peopleProvider: () -> List<PersonProfile> = { emptyList() }
    private var bound = false

    private val _cameraActive = MutableStateFlow(false)
    val cameraActive: StateFlow<Boolean> = _cameraActive.asStateFlow()
    private val _faceModel = MutableStateFlow(false)
    val faceModelLoaded: StateFlow<Boolean> = _faceModel.asStateFlow()
    private val _gestureModel = MutableStateFlow(false)
    val gestureModelLoaded: StateFlow<Boolean> = _gestureModel.asStateFlow()
    private val _objectModel = MutableStateFlow(false)
    val objectModelLoaded: StateFlow<Boolean> = _objectModel.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun setPeopleProvider(provider: () -> List<PersonProfile>) { peopleProvider = provider }

    fun bind(owner: LifecycleOwner, view: PreviewView) {
        main.post {
            boundOwner = owner
            previewView = view
            ensureAnalyzer()
            if (!paused && allowed) bindInternal()
        }
    }

    fun unbind() {
        main.post {
            try { provider?.unbindAll() } catch (_: Exception) {}
            bound = false
            _cameraActive.value = false
        }
    }

    fun setPaused(shouldPause: Boolean) {
        main.post {
            if (paused == shouldPause) return@post
            paused = shouldPause
            if (paused) {
                try { provider?.unbindAll() } catch (_: Exception) {}
                bound = false
                _cameraActive.value = false
            } else if (allowed) bindInternal()
        }
    }

    fun setPowerSave(save: Boolean) {
        powerSave = save
    }

    fun setCaptureAllowed(allowedNow: Boolean) {
        allowed = allowedNow
        if (!allowedNow) {
            try { provider?.unbindAll() } catch (_: Exception) {}
            bound = false
            _cameraActive.value = false
        } else if (!paused) main.post { bindInternal() }
    }

    private fun ensureAnalyzer() {
        if (analyzer != null) return
        val a = VisionAnalyzer(
            context = appContext,
            isAllowed = { allowed && !paused },
            isPowerSave = { powerSave },
            getPeople = { peopleProvider() },
            onFace = onFace,
            onIdentity = onIdentity,
            onObject = onObject,
            onGesture = onGesture
        )
        analyzer = a
        _faceModel.value = a.faceModelLoaded
        _gestureModel.value = a.gestureModelLoaded
        _objectModel.value = a.objectModelLoaded
    }

    private fun bindInternal() {
        val owner = boundOwner ?: return
        val view = previewView ?: return
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            _error.value = "Permissão de câmera não concedida."
            _cameraActive.value = false
            return
        }
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            try {
                val prov = future.get()
                provider = prov
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(android.util.Size(480, 360))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor, analyzer!!)
                try { prov.unbindAll() } catch (_: Exception) {}
                val selector = when {
                    prov.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    prov.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    else -> throw IllegalStateException("Nenhuma câmera disponível")
                }
                prov.bindToLifecycle(owner, selector, preview, capture, analysis)
                imageCapture = capture
                bound = true
                _error.value = null
                _cameraActive.value = true
            } catch (e: Exception) {
                _error.value = "Câmera indisponível: ${e.message ?: "erro"}"
                _cameraActive.value = false
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun capturePhoto(callback: (Bitmap?) -> Unit) {
        main.post {
            val cap = imageCapture
            if (cap == null || !bound) {
                callback(null)
                return@post
            }
            cap.takePicture(analysisExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = try {
                        val buf = image.planes[0].buffer
                        val bytes = ByteArray(buf.remaining()); buf.get(bytes)
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        val rotation = image.imageInfo.rotationDegrees
                        if (decoded != null && rotation != 0) {
                            val m = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
                            val r = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
                            if (r !== decoded) decoded.recycle()
                            r
                        } else decoded
                    } catch (_: Exception) { null } finally { image.close() }
                    main.post { callback(bmp) }
                }

                override fun onError(exception: ImageCaptureException) {
                    main.post { callback(null) }
                }
            })
        }
    }

    fun requestOcr(callback: (String) -> Unit) {
        main.post {
            val a = analyzer
            if (a == null || !bound) {
                callback("")
                return@post
            }
            a.requestOcr(callback)
        }
    }

    fun enrollmentEmbedding(bitmap: Bitmap, faceRect: Rect? = null): List<Float>? = analyzer?.embeddingFromBitmap(bitmap, faceRect)

    fun snapshotPreview(): Bitmap? = try { previewView?.bitmap } catch (_: Exception) { null }

    fun close() {
        try { provider?.unbindAll() } catch (_: Exception) {}
        try { analysisExecutor.shutdown() } catch (_: Exception) {}
        try { analyzer?.close() } catch (_: Exception) {}
        analyzer = null
        bound = false
        _cameraActive.value = false
    }
}
