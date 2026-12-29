package com.looi.app.sensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.sqrt

@Composable
fun SensorBridge(
    onDarkChanged: (Boolean) -> Unit,
    onProximityNear: () -> Unit,
    onShake: () -> Unit,
    onTilt: (Offset) -> Unit,
    onPowerConnected: (Boolean) -> Unit,
    onBatteryLevel: (Int, Boolean) -> Unit
) {
    val context = LocalContext.current
    val currentDark by rememberUpdatedState(onDarkChanged)
    val currentNear by rememberUpdatedState(onProximityNear)
    val currentShake by rememberUpdatedState(onShake)
    val currentTilt by rememberUpdatedState(onTilt)
    val currentPower by rememberUpdatedState(onPowerConnected)
    val currentBattery by rememberUpdatedState(onBatteryLevel)

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        var lastDark = false
        var lastNear = false
        var lastShakeAt = 0L
        var lastTiltAt = 0L
        var gx = 0f; var gy = 0f; var gz = 9.8f
        val lightListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val lux = event.values.getOrNull(0) ?: return
                if (!lastDark && lux < 12f) { lastDark = true; currentDark(true) }
                else if (lastDark && lux > 45f) { lastDark = false; currentDark(false) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val proximityListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val v = event.values.getOrNull(0) ?: return
                val range = event.sensor.maximumRange.takeIf { it > 0f && it < 100f } ?: 5f
                val near = v < range * 0.55f
                if (near && !lastNear) currentNear()
                lastNear = near
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val accelListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values.getOrNull(0) ?: 0f
                val y = event.values.getOrNull(1) ?: 0f
                val z = event.values.getOrNull(2) ?: 0f
                val now = System.currentTimeMillis()
                val mag = sqrt(x * x + y * y + z * z)
                if (mag > 24f && now - lastShakeAt > 1800L) {
                    lastShakeAt = now
                    currentShake()
                }
                val a = 0.12f
                gx += (x - gx) * a; gy += (y - gy) * a; gz += (z - gz) * a
                if (now - lastTiltAt > 90L) {
                    lastTiltAt = now
                    val tx = (-gx / 9.8f).coerceIn(-1f, 1f)
                    val ty = (-(gy + 2.0f) / 9.8f).coerceIn(-1f, 1f)
                    if (abs(tx) > 0.03f || abs(ty) > 0.03f) currentTilt(Offset(tx, ty))
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        try {
            sm?.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sm.registerListener(lightListener, it, SensorManager.SENSOR_DELAY_NORMAL) }
            sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sm.registerListener(proximityListener, it, SensorManager.SENSOR_DELAY_NORMAL) }
            sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(accelListener, it, SensorManager.SENSOR_DELAY_GAME) }
        } catch (_: Exception) {}

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_POWER_CONNECTED -> currentPower(true)
                    Intent.ACTION_POWER_DISCONNECTED -> currentPower(false)
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                        val pct = if (level >= 0) level * 100 / scale else -1
                        val charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) in listOf(BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL)
                        if (pct >= 0) currentBattery(pct, charging)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) receiver.onReceive(context, sticky)
        } catch (_: Exception) {}

        onDispose {
            try { sm?.unregisterListener(lightListener) } catch (_: Exception) {}
            try { sm?.unregisterListener(proximityListener) } catch (_: Exception) {}
            try { sm?.unregisterListener(accelListener) } catch (_: Exception) {}
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        }
    }
}
