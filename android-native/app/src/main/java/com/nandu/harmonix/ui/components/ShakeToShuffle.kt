package com.nandu.harmonix.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlin.math.sqrt

/**
 * Opt-in "shake to shuffle": while [enabled], registers an accelerometer listener and
 * invokes [onShake] when a deliberate shake is detected (debounced). Automatically
 * unregisters when disabled or when it leaves the composition, so there's no sensor leak.
 * Renders nothing.
 */
@Composable
fun ShakeToShuffle(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val currentOnShake by rememberUpdatedState(onShake)
    DisposableEffect(enabled) {
        if (!enabled) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            var lastShakeAt = 0L
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                    if (gForce > SHAKE_G_THRESHOLD) {
                        val now = System.currentTimeMillis()
                        if (now - lastShakeAt > SHAKE_COOLDOWN_MS) {
                            lastShakeAt = now
                            currentOnShake()
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            if (accelerometer != null) {
                sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
            }
            onDispose { sensorManager?.unregisterListener(listener) }
        }
    }
}

private const val SHAKE_G_THRESHOLD = 2.7f
private const val SHAKE_COOLDOWN_MS = 1200L
