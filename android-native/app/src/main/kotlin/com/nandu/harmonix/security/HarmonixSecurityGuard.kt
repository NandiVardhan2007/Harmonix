package com.nandu.harmonix.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import android.os.Process
import com.nandu.harmonix.BuildConfig
import java.io.File

/**
 * Runtime integrity and anti-tamper guard for release builds.
 * Detects repackaged debuggable flags, attached debuggers, and common hooking frameworks.
 */
object HarmonixSecurityGuard {
  private val hookMarkers =
    arrayOf("frida", "xposed", "lsposed", "edxposed", "substrate", "magiskhide")

  fun verify(context: Context) {
    if (BuildConfig.DEBUG) return

    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    if (isDebuggable || Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
      terminate()
      return
    }

    if (hasHookFrameworkLoaded()) {
      terminate()
    }
  }

  private fun hasHookFrameworkLoaded(): Boolean {
    return try {
      val mapsFile = File("/proc/self/maps")
      if (!mapsFile.canRead()) return false
      mapsFile.bufferedReader().useLines { lines ->
        lines.any { line ->
          val lower = line.lowercase()
          hookMarkers.any { marker -> lower.contains(marker) }
        }
      }
    } catch (_: Throwable) {
      false
    }
  }

  private fun terminate() {
    Process.killProcess(Process.myPid())
  }
}
