package com.nandu.harmonix.ui.radio

import android.content.Context
import androidx.lifecycle.ViewModel
import com.nandu.harmonix.data.radio.FmRadioManager
import com.nandu.harmonix.data.radio.FmStationPreset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class FmRadioViewModel @Inject constructor(
    private val fmRadioManager: FmRadioManager,
) : ViewModel() {

    val frequency: StateFlow<Float> = fmRadioManager.frequency
    val isAntennaConnected: StateFlow<Boolean> = fmRadioManager.isAntennaConnected
    val hardwarePackage: StateFlow<String?> = fmRadioManager.hardwarePackage
    val presets: List<FmStationPreset> = fmRadioManager.presets

    fun tuneTo(mhz: Float) {
        fmRadioManager.tuneTo(mhz)
    }

    fun stepUp() {
        fmRadioManager.stepUp()
    }

    fun stepDown() {
        fmRadioManager.stepDown()
    }

    fun launchHardwareTuner(context: Context): Boolean {
        return fmRadioManager.launchHardwareFm(context)
    }
}
