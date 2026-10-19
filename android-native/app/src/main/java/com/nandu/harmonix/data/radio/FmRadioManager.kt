package com.nandu.harmonix.data.radio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class FmStationPreset(
    val name: String,
    val frequencyMhz: Float,
    val cityOrGenre: String,
)

/**
 * Manages over-the-air offline FM Radio receiver capabilities.
 * Detects antenna presence (wired headset), OEM hardware FM tuner packages,
 * frequency stepping, and hardware FM launch.
 */
@Singleton
class FmRadioManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _frequency = MutableStateFlow(98.3f)
    val frequency: StateFlow<Float> = _frequency.asStateFlow()

    private val _isAntennaConnected = MutableStateFlow(checkAntennaConnected())
    val isAntennaConnected: StateFlow<Boolean> = _isAntennaConnected.asStateFlow()

    private val _hardwarePackage = MutableStateFlow(detectHardwareFmPackage())
    val hardwarePackage: StateFlow<String?> = _hardwarePackage.asStateFlow()

    val presets = listOf(
        FmStationPreset("Radio Mirchi", 98.3f, "Top Hits & Music"),
        FmStationPreset("Red FM", 93.5f, "Superhits & Entertainment"),
        FmStationPreset("Radio City", 91.1f, "Classic & Pop"),
        FmStationPreset("Big FM", 92.7f, "Retro & Melodies"),
        FmStationPreset("AIR FM Rainbow", 100.1f, "National & Regional"),
        FmStationPreset("Fever FM", 104.0f, "Bollywood & Global"),
        FmStationPreset("AIR FM Gold", 106.4f, "Vintage Classics & News"),
        FmStationPreset("BBC Radio", 90.3f, "World Broadcast"),
    )

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_HEADSET_PLUG) {
                    val state = intent.getIntExtra("state", -1)
                    _isAntennaConnected.value = state == 1
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_HEADSET_PLUG)
        context.registerReceiver(receiver, filter)
    }

    fun tuneTo(mhz: Float) {
        val clamped = (Math.round(mhz * 10) / 10f).coerceIn(87.5f, 108.0f)
        _frequency.value = clamped
    }

    fun stepUp() {
        val next = (_frequency.value + 0.1f)
        tuneTo(if (next > 108.0f) 87.5f else next)
    }

    fun stepDown() {
        val prev = (_frequency.value - 0.1f)
        tuneTo(if (prev < 87.5f) 108.0f else prev)
    }

    fun launchHardwareFm(ctx: Context): Boolean {
        val pkg = _hardwarePackage.value ?: return false
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun checkAntennaConnected(): Boolean {
        val am = audioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            devices.any { dev ->
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && dev.type == AudioDeviceInfo.TYPE_USB_HEADSET)
            }
        } else {
            @Suppress("DEPRECATION")
            am.isWiredHeadsetOn
        }
    }

    private fun detectHardwareFmPackage(): String? {
        val candidates = listOf(
            "com.caf.fmradio",
            "com.miui.fm",
            "com.sec.android.app.fm",
            "com.motorola.fmplayer",
            "com.mediatek.FMRadio",
            "com.huawei.android.FMRadio",
            "com.lge.fmradio",
            "com.sonyericsson.fmradio",
            "com.android.fmradio",
        )
        val pm = context.packageManager
        for (pkg in candidates) {
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                return pkg
            }
        }
        return null
    }
}
