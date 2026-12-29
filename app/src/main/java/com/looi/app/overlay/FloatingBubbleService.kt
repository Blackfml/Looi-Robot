package com.looi.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.looi.app.MainActivity
import com.looi.app.R

class FloatingBubbleService : Service() {
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        running = true
        startForegroundCompat()
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager = wm
            val size = dp(60)
            val view = BubbleView(this)
            val lp = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                val metrics = resources.displayMetrics
                x = (metrics.widthPixels - size - dp(10)).coerceAtLeast(0)
                y = (metrics.heightPixels * 0.62f).toInt().coerceAtLeast(0)
            }
            view.setOnTouchListener(object : View.OnTouchListener {
                private var downRawX = 0f
                private var downRawY = 0f
                private var startX = 0
                private var startY = 0
                private var moved = false
                private val slop = (8 * resources.displayMetrics.density).toInt().coerceAtLeast(8)

                override fun onTouch(v: View, event: MotionEvent): Boolean {
                    val p = params ?: return false
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downRawX = event.rawX
                            downRawY = event.rawY
                            startX = p.x
                            startY = p.y
                            moved = false
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (event.rawX - downRawX).toInt()
                            val dy = (event.rawY - downRawY).toInt()
                            if (!moved && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) moved = true
                            if (moved) {
                                p.x = startX + dx
                                p.y = startY + dy
                                runCatching { windowManager?.updateViewLayout(v, p) }
                            }
                            return true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (event.actionMasked == MotionEvent.ACTION_UP && !moved) openChat()
                            return true
                        }
                    }
                    return false
                }
            })
            wm.addView(view, lp)
            bubbleView = view
            params = lp
        } catch (_: Exception) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val view = bubbleView
        bubbleView = null
        if (view != null) runCatching { windowManager?.removeView(view) }
        running = false
        super.onDestroy()
    }

    private fun openChat() {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_chat", true)
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun startForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Botão flutuante do LOOI", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Atalho flutuante para conversar com o LOOI em outros apps"
                    setShowBadge(false)
                }
            )
        }
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_chat", true)
        }
        val openPi = PendingIntent.getActivity(this, 4403, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("LOOI está por perto")
            .setContentText("Toque na bolinha flutuante para abrir o chat.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(openPi)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private class BubbleView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0C1926") }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#55ECFF")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * context.resources.displayMetrics.density
        }
        private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#55ECFF") }
        private val blushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF6E9C") }
        private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#55ECFF")
            style = Paint.Style.STROKE
            strokeWidth = 2f * context.resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
        }
        private val softGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2255ECFF") }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val r = minOf(w, h) * 0.5f
            canvas.drawCircle(w / 2f, h / 2f, r, fillPaint)
            canvas.drawCircle(w / 2f, h / 2f, r * 0.94f, softGlow)
            canvas.drawCircle(w / 2f, h / 2f, r - ringPaint.strokeWidth, ringPaint)
            val eyeW = w * 0.14f
            val eyeH = h * 0.21f
            val left = RectF(w * 0.27f, h * 0.31f, w * 0.27f + eyeW, h * 0.31f + eyeH)
            val right = RectF(w * 0.59f, h * 0.31f, w * 0.59f + eyeW, h * 0.31f + eyeH)
            canvas.drawRoundRect(left, eyeW / 2f, eyeW / 2f, eyePaint)
            canvas.drawRoundRect(right, eyeW / 2f, eyeW / 2f, eyePaint)
            canvas.drawArc(w * 0.34f, h * 0.55f, w * 0.32f, h * 0.18f, 15f, 150f, false, mouthPaint)
            canvas.drawCircle(w * 0.22f, h * 0.58f, w * 0.045f, blushPaint)
            canvas.drawCircle(w * 0.78f, h * 0.58f, w * 0.045f, blushPaint)
        }
    }

    companion object {
        private const val CHANNEL_ID = "looi_floating_bubble"
        private const val NOTIF_ID = 9942
        @Volatile private var running = false

        fun start(context: Context) {
            if (running) return
            if (!Settings.canDrawOverlays(context)) return
            try {
                running = true
                ContextCompat.startForegroundService(context, Intent(context, FloatingBubbleService::class.java))
            } catch (_: Exception) {
                running = false
            }
        }

        fun stop(context: Context) {
            running = false
            runCatching { context.stopService(Intent(context, FloatingBubbleService::class.java)) }
        }
    }
}
