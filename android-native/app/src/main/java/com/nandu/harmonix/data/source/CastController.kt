package com.nandu.harmonix.data.source

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Kind of output device shown in the cast/output picker. */
enum class CastDeviceType { PHONE, BLUETOOTH, WIRED, SMART_TV, JAM_SURROUND }

/** One selectable audio-output device. */
data class CastDevice(
    val id: String,
    val name: String,
    val description: String,
    val type: CastDeviceType,
    val isCurrent: Boolean = false,
)

/** Output-picker state. */
data class CastState(
    val currentDevice: CastDevice,
    val availableDevices: List<CastDevice>,
    val isConnecting: Boolean = false,
)

/**
 * Real-time audio-output device manager.
 *
 * Automatically inspects Android [AudioManager] and listens for hardware routing changes
 * (Bluetooth A2DP connect/disconnect, wired 3.5mm/USB-C headsets, internal stereo speakers).
 * Surfaces the real device name (e.g. "AirPods Pro", "OnePlus Bullets Wireless", "Galaxy Buds")
 * so the user knows exactly where audio is currently streaming.
 */
@Singleton
class CastController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<CastState> = _state.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            refreshDevices()
        }
    }

    init {
        // Register native AudioDeviceCallback for real-time peripheral detection
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        }

        // Register broadcast receivers for Bluetooth connection transitions with Android 14+ compatibility
        runCatching {
            val filter = IntentFilter().apply {
                addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                bluetoothReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
            )
        }

        refreshDevices()
    }

    /**
     * Re-query the system AudioManager and update the state flow.
     */
    fun refreshDevices() {
        scope.launch {
            val outputs = runCatching {
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            }.getOrDefault(emptyArray())

            val bluetoothDevices = mutableListOf<AudioDeviceInfo>()
            val wiredDevices = mutableListOf<AudioDeviceInfo>()
            var speakerDevice: AudioDeviceInfo? = null

            for (d in outputs) {
                if (!d.isSink) continue
                when (d.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLE_SPEAKER,
                    23, // AudioDeviceInfo.TYPE_HEARING_AID
                    28, // AudioDeviceInfo.TYPE_BLE_BROADCAST
                    -> bluetoothDevices.add(d)

                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET -> wiredDevices.add(d)

                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> {
                        if (speakerDevice == null) speakerDevice = d
                    }
                }
            }

            val hasBtPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.BLUETOOTH_CONNECT,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.BLUETOOTH,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }

            @android.annotation.SuppressLint("MissingPermission", "WrongConstant")
            val isBtProfileConnected = if (hasBtPermission) {
                runCatching {
                    @Suppress("DEPRECATION")
                    val adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
                    adapter?.getProfileConnectionState(android.bluetooth.BluetoothProfile.A2DP) == android.bluetooth.BluetoothAdapter.STATE_CONNECTED
                }.getOrDefault(false)
            } else false

            val isBluetoothActive = bluetoothDevices.isNotEmpty() || isBtProfileConnected
            val isWiredActive = !isBluetoothActive && wiredDevices.isNotEmpty()
            val isSpeakerActive = !isBluetoothActive && !isWiredActive

            val available = mutableListOf<CastDevice>()
            var current: CastDevice? = null

            // 1. Bluetooth devices
            if (bluetoothDevices.isNotEmpty()) {
                for (bt in bluetoothDevices) {
                    val rawName = bt.productName?.toString()?.trim()
                    val cleanName = if (!rawName.isNullOrBlank()) rawName else "Bluetooth Audio Output"
                    val isCur = current == null
                    val dev = CastDevice(
                        id = "bt_${bt.id}_${bt.type}",
                        name = cleanName,
                        description = if (isCur) "Active • Bluetooth Audio Output" else "Connected Bluetooth Device",
                        type = CastDeviceType.BLUETOOTH,
                        isCurrent = isCur,
                    )
                    available.add(dev)
                    if (isCur) current = dev
                }
            } else if (isBtProfileConnected) {
                val dev = CastDevice(
                    id = "bt_active_connected",
                    name = "Bluetooth Audio Output",
                    description = "Active • Bluetooth Audio Output",
                    type = CastDeviceType.BLUETOOTH,
                    isCurrent = true,
                )
                available.add(dev)
                current = dev
            }

            // 2. Wired headsets
            if (wiredDevices.isNotEmpty()) {
                for (w in wiredDevices) {
                    val rawName = w.productName?.toString()?.trim()
                    val cleanName = if (!rawName.isNullOrBlank()) rawName else "Wired Headphones (3.5mm/USB-C)"
                    val isCur = isWiredActive && (current == null)
                    val dev = CastDevice(
                        id = "wired_${w.id}",
                        name = cleanName,
                        description = if (isCur) "Active • Analogue / USB Audio Output" else "Connected Headphones",
                        type = CastDeviceType.WIRED,
                        isCurrent = isCur,
                    )
                    available.add(dev)
                    if (isCur) current = dev
                }
            }

            // 3. Built-in Speaker
            val speakerName = getPhoneModelName()
            val isSpkCur = isSpeakerActive || current == null
            val speaker = CastDevice(
                id = "builtin_speaker",
                name = speakerName,
                description = if (isSpkCur) "Active • Internal Stereo Speakers" else "Device Built-in Speaker",
                type = CastDeviceType.PHONE,
                isCurrent = isSpkCur,
            )
            available.add(speaker)
            if (isSpkCur) current = speaker

            // 4. Connect Bluetooth Helper
            available.add(
                CastDevice(
                    id = "connect_bluetooth",
                    name = "Pair / Connect Bluetooth Device...",
                    description = "Open Android Bluetooth settings to pair earbuds or speakers",
                    type = CastDeviceType.BLUETOOTH,
                    isCurrent = false,
                ),
            )

            // 5. Harmonix Jam Surround virtual room
            available.add(
                CastDevice(
                    id = "jam_surround",
                    name = "Harmonix Jam Surround",
                    description = "Multi-device synchronized low-latency audio stream",
                    type = CastDeviceType.JAM_SURROUND,
                    isCurrent = false,
                ),
            )

            _state.value = CastState(
                currentDevice = current ?: speaker,
                availableDevices = available,
                isConnecting = false,
            )
        }
    }

    private fun getPhoneModelName(): String {
        val model = Build.MODEL
        val manufacturer = Build.MANUFACTURER
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model".trim()
        }.ifBlank { "This Device (Phone Speaker)" }
    }

    private fun buildInitialState(): CastState {
        val defaultDevice = CastDevice(
            id = "initial_device",
            name = "This Device (Phone Speaker)",
            description = "Hardware stereo audio output",
            type = CastDeviceType.PHONE,
            isCurrent = true,
        )
        return CastState(
            currentDevice = defaultDevice,
            availableDevices = listOf(defaultDevice),
        )
    }

    /**
     * Switch device selection or request Bluetooth settings.
     */
    suspend fun connectToDevice(target: CastDevice) {
        if (target.id == "connect_bluetooth") return
        val updated = _state.value.availableDevices.map { it.copy(isCurrent = it.id == target.id) }
        _state.value = _state.value.copy(
            currentDevice = target.copy(isCurrent = true),
            availableDevices = updated,
        )
    }
}
