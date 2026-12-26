package com.example.ambient

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import com.example.telemetry.ThermalLevel
import kotlin.math.roundToInt

data class BatterySnapshot(
    val percent: Int,
    val isCharging: Boolean,
    val tempC: Float?,
    val thermalLevel: ThermalLevel
)

/**
 * Zero-LLM reactive & proactive environment listener ("Spinal Cord" / Спинной мозг).
 * Watches ACTION_BATTERY_CHANGED, ACTION_SCREEN_OFF / ACTION_USER_PRESENT,
 * ConnectivityManager (Wi-Fi / VPN / Tailscale), and Sensor.TYPE_LIGHT with minimal overhead.
 */
class ProactiveMonitor(
    private val context: Context,
    private val onBatteryUpdate: (BatterySnapshot) -> Unit,
    private val onUserPresent: (pausedMs: Long) -> Unit,
    private val onNetworkChanged: (hasLanOrVpn: Boolean) -> Unit,
    private val onAmbientLightChanged: (lux: Float) -> Unit
) {
    private var started = false
    private var lastPauseStartMs: Long = 0L

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    parseBatteryIntent(intent)?.let(onBatteryUpdate)
                }
                Intent.ACTION_SCREEN_OFF -> {
                    lastPauseStartMs = System.currentTimeMillis()
                }
                Intent.ACTION_USER_PRESENT -> {
                    val now = System.currentTimeMillis()
                    if (lastPauseStartMs > 0L) {
                        val pausedMs = (now - lastPauseStartMs).coerceAtLeast(0L)
                        lastPauseStartMs = 0L
                        onUserPresent(pausedMs)
                    }
                }
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onNetworkChanged(hasLanOrVpnTransport())
        }

        override fun onLost(network: Network) {
            onNetworkChanged(hasLanOrVpnTransport())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val usable = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (usable) {
                onNetworkChanged(true)
            }
        }
    }

    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val lux = event?.values?.firstOrNull() ?: return
            if (lux >= 0f && lux.isFinite()) {
                onAmbientLightChanged(lux)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        if (started) return
        started = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val stickyBattery = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(systemReceiver, filter)
            }
        }.getOrNull()

        stickyBattery?.let { parseBatteryIntent(it)?.let(onBatteryUpdate) }

        runCatching {
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            connectivityManager?.registerNetworkCallback(req, networkCallback)
        }

        lightSensor?.let { sensor ->
            runCatching {
                sensorManager?.registerListener(lightListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(systemReceiver) }
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        runCatching { sensorManager?.unregisterListener(lightListener) }
    }

    fun hasLanOrVpnTransport(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
    }

    private fun parseBatteryIntent(intent: Intent): BatterySnapshot? {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val percent = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            .takeIf { it != Int.MIN_VALUE && it > -200 && it < 1200 }
            ?.let { it / 10f }

        val thermalLevel = when {
            tempC != null && tempC >= 45f -> ThermalLevel.CRITICAL
            tempC != null && tempC >= 39.5f -> ThermalLevel.ELEVATED
            else -> ThermalLevel.NORMAL
        }
        return BatterySnapshot(
            percent = percent,
            isCharging = isCharging,
            tempC = tempC,
            thermalLevel = thermalLevel
        )
    }
}
