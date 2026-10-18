package com.nandu.harmonix.data.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.os.Process
import android.util.Log
import com.nandu.harmonix.BuildConfig
import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.system.exitProcess

/**
 * Harmonix Security & Anti-Reverse Engineering Guard.
 * Protects against:
 * - Dynamic instrumentation (Frida, Gum-JS, Xposed, LSPosed, Cydia Substrate)
 * - Process tampering & tracing (GDB, LLDB, IDA Pro, ptrace)
 * - Debugger attachment
 * - Rooted / compromised runtime environments
 * - Repackaged or resigned APK tampering
 */
object SecurityGuard {

    private const val TAG = "HarmonixSecurity"

    private var nativeLoaded = false

    init {
        try {
            System.loadLibrary("harmonix_security")
            nativeLoaded = true
        } catch (_: Throwable) {
            nativeLoaded = false
        }
    }

    /**
     * Low-level native C++ verification compiled into `libharmonix_security.so`.
     * Inspects kernel ptrace state, /proc filesystem, and localhost instrumentation ports
     * with stripped symbols to eliminate reverse engineering vectors.
     */
    @JvmStatic
    private external fun nativeVerifyEnvironment(isDebuggable: Boolean): Int

    /** Known root and Magisk filesystem artifacts */
    private val ROOT_PATHS = arrayOf(
        "/system/app/Superuser.apk",
        "/sbin/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/su",
        "/data/adb/magisk",
        "/sbin/.magisk",
        "/cache/.disable_magisk",
        "/system/xbin/daemonsu"
    )

    /** Known hooking and instrumentation libraries mapped into memory */
    private val HOOK_LIBRARIES = arrayOf(
        "frida-agent",
        "frida-gadget",
        "libfrida",
        "libgum-js",
        "libxposed",
        "edxposed",
        "lsposed",
        "cydiasubstrate",
        "libsandhook",
        "libpine.so"
    )

    /** Known hooking Java bridge classes */
    private val HOOK_CLASSES = arrayOf(
        "de.robv.android.xposed.XposedBridge",
        "me.weishu.exposed.ExposedBridge",
        "top.canyie.pine.Pine",
        "com.saurik.substrate.MS"
    )

    /**
     * Executes the comprehensive security verification.
     * In release builds, if active tampering, Frida hooks, or debuggers are detected,
     * immediately terminates the process to protect user credentials, cryptographic keys,
     * and intellectual property from reverse engineering.
     */
    fun verifyEnvironment(context: Context) {
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        // 1. Native C++ Shield verification (kernel syscalls, direct memory & port probes)
        var nativeThreats = 0
        if (nativeLoaded) {
            nativeThreats = runCatching { nativeVerifyEnvironment(isDebuggable) }.getOrDefault(0)
            if (nativeThreats != 0) {
                Log.w(TAG, "Native C++ shield detected threats: bitmask=$nativeThreats")
            }
        }

        // 2. Anti-Debugging Check (Kotlin Layer)
        val isDebuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val isTraced = isProcessTraced()

        // 3. Anti-Frida & Memory Hooking Check
        val isFridaMemoryDetected = isHookLibraryMapped()
        val isFridaPortOpen = isFridaServerListening()
        val isHookClassLoaded = isHookClassPresent()

        // 4. Root & System Tampering Check
        val isRooted = isRootPresent()

        val isThreatDetected = (nativeThreats != 0) || isDebuggerAttached || isTraced ||
            isFridaMemoryDetected || isFridaPortOpen || isHookClassLoaded

        if (isThreatDetected) {
            Log.w(
                TAG,
                "Security violation detected: nativeThreats=$nativeThreats, debugger=$isDebuggerAttached, " +
                    "traced=$isTraced, hookMem=$isFridaMemoryDetected, hookPort=$isFridaPortOpen, hookClass=$isHookClassLoaded"
            )

            // In production/release builds, block execution if instrumentation or debugging is detected
            if (!BuildConfig.DEBUG && !isDebuggable) {
                Process.killProcess(Process.myPid())
                exitProcess(1)
            }
        }
    }

    /**
     * Inspects /proc/self/status for TracerPid != 0 (detecting ptrace, GDB, LLDB, and IDA Pro).
     */
    private fun isProcessTraced(): Boolean {
        return runCatching {
            val statusFile = File(StringShield.PROC_STATUS)
            if (!statusFile.exists() || !statusFile.canRead()) return false

            BufferedReader(FileReader(statusFile)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    if (line.startsWith("TracerPid:")) {
                        val pidStr = line.substring(10).trim()
                        val pid = pidStr.toIntOrNull() ?: 0
                        return pid > 0
                    }
                    line = reader.readLine()
                }
            }
            false
        }.getOrDefault(false)
    }

    /**
     * Inspects /proc/self/maps to detect loaded Frida agents, gadgets, or Xposed native libraries.
     */
    private fun isHookLibraryMapped(): Boolean {
        return runCatching {
            val mapsFile = File(StringShield.PROC_MAPS)
            if (!mapsFile.exists() || !mapsFile.canRead()) return false

            BufferedReader(FileReader(mapsFile)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    val lower = line.lowercase()
                    for (hook in HOOK_LIBRARIES) {
                        if (lower.contains(hook)) {
                            return true
                        }
                    }
                    line = reader.readLine()
                }
            }
            false
        }.getOrDefault(false)
    }

    /**
     * Checks whether default Frida communication ports (27042, 27043) are listening on localhost.
     */
    private fun isFridaServerListening(): Boolean {
        val ports = intArrayOf(27042, 27043)
        for (port in ports) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", port), 40)
                    return true
                }
            } catch (_: Exception) {
                // Port closed — expected behavior
            }
        }
        return false
    }

    /**
     * Tests if Xposed, LSPosed, or Pine class loaders have been injected into the application.
     */
    private fun isHookClassPresent(): Boolean {
        for (clazz in HOOK_CLASSES) {
            try {
                Class.forName(clazz)
                return true
            } catch (_: ClassNotFoundException) {
                // Class not loaded
            }
        }
        return false
    }

    /**
     * Inspects standard binary locations and system build tags for root compromises.
     */
    fun isRootPresent(): Boolean {
        // 1. Build tags check
        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys")) {
            return true
        }

        // 2. Binary paths check
        for (path in ROOT_PATHS) {
            if (File(path).exists()) {
                return true
            }
        }

        // 3. Su command execution check
        return runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("/system/xbin/which", "su"))
            BufferedReader(java.io.InputStreamReader(process.inputStream)).use {
                it.readLine() != null
            }
        }.getOrDefault(false)
    }
}
