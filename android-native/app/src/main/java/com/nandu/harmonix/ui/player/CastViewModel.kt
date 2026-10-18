package com.nandu.harmonix.ui.player

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.source.CastDevice
import com.nandu.harmonix.data.source.CastDeviceType
import com.nandu.harmonix.data.source.CastController
import com.nandu.harmonix.data.source.CastState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the audio-output/device picker sheet. Thin wrapper over [CastController] (simulated
 * routing, ports `castProvider`); Bluetooth selection also opens system Bluetooth settings
 * so the OS handles the actual route, matching the Flutter `openBluetoothSettings` channel call.
 */
@HiltViewModel
class CastViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val controller: CastController,
) : ViewModel() {

    val state: StateFlow<CastState> = controller.state

    fun connect(device: CastDevice) {
        if (device.type == CastDeviceType.BLUETOOTH) {
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        viewModelScope.launch { controller.connectToDevice(device) }
    }

    fun refresh() {
        controller.refreshDevices()
    }
}
