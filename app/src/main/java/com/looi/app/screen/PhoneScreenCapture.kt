package com.looi.app.screen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.looi.app.MainActivity
import com.looi.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

object PhoneScreenCapture {
    @Volatile private var reader: ImageReader? = null
    @Volatile private var virtualDisplay: VirtualDisplay? = null
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    fun isActive(): Boolean = _active.value

    internal fun register(display: VirtualDisplay, imageReader: ImageReader) {
        virtualDisplay = display
        reader = imageReader
        _active.value = true
    }

    internal fun unregister() {
        virtualDisplay = null
        reader = null
        _active.value = false
    }

    suspend fun awaitActive(timeoutMs: Long = 3500L): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (!_active.value && SystemClock.elapsedRealtime() < deadline) delay(80L)
        return _active.value
    }

    suspend fun capture(maxSide: Int = 1024, quality: Int = 68): ByteArray? = withContext(Dispatchers.IO) {
        val r = reader ?: return@withContext null
        var image: Image? = try {
            r.acquireLatestImage()
        } catch (_: Exception) {
            null
        }
        if (image == null) {
            image = withTimeoutOrNull(2500L) {
                suspendCancellableCoroutine<Image?> { cont ->
                    val listener = ImageReader.OnImageAvailableListener { ir ->
                        val img = try {
                            ir.acquireLatestImage()
                        } catch (_: Exception) {
                            null
                        }
                        runCatching { ir.setOnImageAvailableListener(null, null) }
                        if (cont.isActive) cont.resume(img)
                    }
                    try {
                        r.setOnImageAvailableListener(listener, Handler(Looper.getMainLooper()))
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                        return@suspendCancellableCoroutine
                    }
                    cont.invokeOnCancellation {
                        runCatching { r.setOnImageAvailableListener(null, null) }
                    }
                }
            }
        }
        val img = image ?: return@withContext null
        val bmp = try {
            imageToBitmap(img)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { img.close() }
        }
        bmp ?: return@withContext null
        try {
            val maxDim = maxOf(bmp.width, bmp.height).coerceAtLeast(1)
            val scale = minOf(1f, maxSide.toFloat() / maxDim)
            val outBmp = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bmp
            ByteArrayOutputStream().use { out ->
                outBmp.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 95), out)
                if (outBmp !== bmp) outBmp.recycle()
                out.toByteArray()
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride.coerceAtLeast(1)
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth.coerceAtLeast(image.width), image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        if (cropped !== padded) padded.recycle()
        return cropped
    }
}

class PhoneScreenService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var tearingDown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseAll(stopProjection = true)
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA) as? Intent
        }
        if (intent == null || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        releaseAll(stopProjection = true)
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val proj = manager.getMediaProjection(resultCode, data)
            if (proj == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            projection = proj
            proj.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    releaseAll(stopProjection = false)
                    stopSelf()
                }
            }, Handler(Looper.getMainLooper()))
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            val density = metrics.densityDpi.coerceAtLeast(120)
            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            val display = proj.createVirtualDisplay(
                "LooiPhoneScreen",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                Handler(Looper.getMainLooper())
            )
            imageReader = reader
            virtualDisplay = display
            PhoneScreenCapture.register(display, reader)
        } catch (_: Exception) {
            releaseAll(stopProjection = true)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        releaseAll(stopProjection = true)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        releaseAll(stopProjection = true)
        super.onDestroy()
    }

    private fun releaseAll(stopProjection: Boolean) {
        if (tearingDown) return
        tearingDown = true
        try {
            val display = virtualDisplay
            virtualDisplay = null
            val reader = imageReader
            imageReader = null
            val proj = projection
            if (stopProjection) projection = null
            PhoneScreenCapture.unregister()
            runCatching { display?.release() }
            runCatching { reader?.close() }
            if (stopProjection) {
                runCatching { proj?.stop() }
            }
        } finally {
            tearingDown = false
        }
    }

    private fun startForegroundCompat() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "LOOI vendo a tela", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Captura da tela do celular quando você pede ao LOOI"
                    setShowBadge(false)
                }
            )
        }
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_chat", true)
        }
        val openPi = PendingIntent.getActivity(this, 4401, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = Intent(this, PhoneScreenService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(this, 4402, stop, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("LOOI pode olhar sua tela")
            .setContentText("Toque para abrir o LOOI ou desligue a visualização da tela.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("A captura só acontece quando você pede ao LOOI. Toque para abrir o chat ou desligue a visualização da tela."))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, "Desligar", stopPi)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.looi.app.action.SCREEN_STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"
        private const val CHANNEL_ID = "looi_screen_capture"
        private const val NOTIF_ID = 9941

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, PhoneScreenService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PhoneScreenService::class.java)) }
        }
    }
}
