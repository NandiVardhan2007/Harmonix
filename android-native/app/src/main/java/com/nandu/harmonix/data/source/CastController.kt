package com.nandu.harmonix.data.source

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Kind of output device shown in the cast/output picker. Ports `CastDeviceType`. */
enum class CastDeviceType { PHONE, BLUETOOTH, SMART_TV, JAM_SURROUND }

/** One selectable audio-output device. Ports `CastDevice`. */
data class CastDevice(
    val id: String,
    val name: String,
    val description: String,
    val type: CastDeviceType,
    val isCurrent: Boolean = false,
)

/** Output-picker state. Ports `CastState`. */
data class CastState(
    val currentDevice: CastDevice,
    val availableDevices: List<CastDevice>,
    val isConnecting: Boolean = false,
)

/**
 * Simulated audio-output / cast switcher. Direct port of `CastService`
 * (`cast_service.dart`) — the Flutter app never wired real Cast SDK/route discovery,
 * it presented a static device list and swapped the "current" flag on selection. This
 * keeps that exact simulated behaviour so the output-picker sheet behaves identically;
 * real system-audio routing is still handled by the OS (Bluetooth/system output).
 */
@Singleton
class CastController @Inject constructor() {

    private val _state = MutableStateFlow(
        CastState(
            currentDevice = LOCAL_DEVICE,
            availableDevices = listOf(
                LOCAL_DEVICE,
                CastDevice(
                    id = "jam_surround",
                    name = "Harmonix Jam Surround",
                    description = "Multi-phone synchronized audio stream",
                    type = CastDeviceType.JAM_SURROUND,
                ),
                CastDevice(
                    id = "system_bluetooth",
                    name = "Bluetooth & External Audio Devices",
                    description = "Pair or switch to headphones, earbuds, car or speakers",
                    type = CastDeviceType.BLUETOOTH,
                ),
            ),
        ),
    )
    val state: StateFlow<CastState> = _state.asStateFlow()

    /** Switch the "current" device. Ports `connectToDevice` (200ms simulated handshake). */
    suspend fun connectToDevice(target: CastDevice) {
        _state.value = _state.value.copy(isConnecting = true)
        delay(200)
        val updated = _state.value.availableDevices.map { it.copy(isCurrent = it.id == target.id) }
        _state.value = _state.value.copy(
            currentDevice = target.copy(isCurrent = true),
            availableDevices = updated,
            isConnecting = false,
        )
    }

    private companion object {
        val LOCAL_DEVICE = CastDevice(
            id = "local_device",
            name = "This Device (System Audio)",
            description = "Direct lossless hardware output",
            type = CastDeviceType.PHONE,
            isCurrent = true,
        )
    }
}
