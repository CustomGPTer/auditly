// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class PowerState(val title: String, val blurb: String) {
    OFF("Off", "Power mode is switched off."),
    NOT_INSTALLED("Shizuku not installed", "Install the free Shizuku app first."),
    NOT_RUNNING("Shizuku not running", "Open Shizuku and start it with Wireless debugging. It needs starting again after every restart."),
    NEEDS_PERMISSION("Allow Auditly in Shizuku", "Tap Connect and allow Auditly when Shizuku asks."),
    READY("Connected", "Last-used times, one-tap switch-off and freezing are available."),
}

/** When an app last used something sensitive, as reported by Android's own records. */
data class RecentUse(val op: String, val label: String, val msAgo: Long, val running: Boolean)

/** Optional extra powers through Shizuku. Everything falls back to Android's own settings pages without it. */
interface PowerControl {
    val state: StateFlow<PowerState>
    fun refresh(enabled: Boolean) {}
    fun connect() {}
    suspend fun recentUse(pkg: String): List<RecentUse> = emptyList()
    suspend fun switchOff(pkg: String, permission: String): Boolean = false
    suspend fun switchOn(pkg: String, permission: String): Boolean = false
    suspend fun freeze(pkg: String, frozen: Boolean): Boolean = false
}

class NoPower : PowerControl {
    override val state: StateFlow<PowerState> = MutableStateFlow(PowerState.OFF)
}

object PowerOps {
    /** The app-op names `appops get` reports, with friendly labels. */
    val watched = linkedMapOf(
        "CAMERA" to "Camera", "RECORD_AUDIO" to "Microphone", "FINE_LOCATION" to "Precise location", "COARSE_LOCATION" to "Approximate location",
        "READ_CONTACTS" to "Contacts", "READ_SMS" to "Text messages", "READ_CALL_LOG" to "Call history", "READ_CALENDAR" to "Calendar",
        "READ_MEDIA_IMAGES" to "Photos", "READ_MEDIA_VIDEO" to "Videos", "READ_EXTERNAL_STORAGE" to "Files", "BODY_SENSORS" to "Body sensors",
        "ACTIVITY_RECOGNITION" to "Physical activity", "READ_CLIPBOARD" to "Clipboard", "SYSTEM_ALERT_WINDOW" to "Drawing over apps",
        "GET_USAGE_STATS" to "Usage data", "BLUETOOTH_SCAN" to "Nearby devices", "READ_PHONE_STATE" to "Phone status",
    )

    /** Special access permissions are switched with `appops set`, not `pm revoke`. */
    val specialOp = mapOf(
        "android.permission.SYSTEM_ALERT_WINDOW" to "SYSTEM_ALERT_WINDOW",
        "android.permission.WRITE_SETTINGS" to "WRITE_SETTINGS",
        "android.permission.PACKAGE_USAGE_STATS" to "GET_USAGE_STATS",
        "android.permission.REQUEST_INSTALL_PACKAGES" to "REQUEST_INSTALL_PACKAGES",
        "android.permission.MANAGE_EXTERNAL_STORAGE" to "MANAGE_EXTERNAL_STORAGE",
        "android.permission.SCHEDULE_EXACT_ALARM" to "SCHEDULE_EXACT_ALARM",
        "android.permission.USE_FULL_SCREEN_INTENT" to "USE_FULL_SCREEN_INTENT",
        "android.permission.MANAGE_MEDIA" to "MANAGE_MEDIA",
    )

    private val safePkg = Regex("^[A-Za-z0-9_.]+$")
    fun safe(s: String) = safePkg.matches(s)

    /** Parses "+1d2h3m4s5ms" into milliseconds. */
    fun duration(s: String): Long? {
        val m = Regex("""(\d+)(ms|d|h|m|s)""").findAll(s.removePrefix("+")).toList()
        if (m.isEmpty()) return null
        return m.sumOf { val n = it.groupValues[1].toLong(); when (it.groupValues[2]) { "d" -> n * 86_400_000; "h" -> n * 3_600_000; "m" -> n * 60_000; "s" -> n * 1000; else -> n } }
    }

    /** Reads the output of `appops get <pkg>`. */
    fun parseAppOps(out: String): List<RecentUse> = out.lineSequence().mapNotNull { line ->
        val key = line.substringBefore(':').trim()
        val label = watched[key] ?: return@mapNotNull null
        val running = "duration=-1" in line || "Running" in line
        val t = Regex("""time=(\+[0-9dhms]+) ago""").find(line)?.groupValues?.get(1)?.let(::duration)
        if (t == null && !running) null else RecentUse(key, label, t ?: 0L, running)
    }.distinctBy { it.op }.sortedBy { it.msAgo }.toList()
}

/** Shizuku-backed power mode. Commands run as Android's shell user, never as root. */
class ShizukuPower(context: Context) : PowerControl {
    private val ctx = context.applicationContext
    private val _state = MutableStateFlow(PowerState.OFF)
    override val state: StateFlow<PowerState> = _state.asStateFlow()
    private var enabled = false

    init {
        runCatching {
            rikka.shizuku.Shizuku.addBinderReceivedListenerSticky { if (enabled) refresh(true) }
            rikka.shizuku.Shizuku.addBinderDeadListener { if (enabled) refresh(true) }
            rikka.shizuku.Shizuku.addRequestPermissionResultListener { _, _ -> refresh(enabled) }
        }
    }

    private fun installed() = runCatching { ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0); true }.getOrDefault(false)

    override fun refresh(enabled: Boolean) {
        this.enabled = enabled
        _state.value = when {
            !enabled -> PowerState.OFF
            !installed() -> PowerState.NOT_INSTALLED
            !runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false) -> PowerState.NOT_RUNNING
            runCatching { rikka.shizuku.Shizuku.checkSelfPermission() }.getOrDefault(-1) != PackageManager.PERMISSION_GRANTED -> PowerState.NEEDS_PERMISSION
            else -> PowerState.READY
        }
    }

    override fun connect() {
        runCatching { if (rikka.shizuku.Shizuku.pingBinder()) rikka.shizuku.Shizuku.requestPermission(4242) }
        refresh(enabled)
    }

    private suspend fun run(vararg args: String): String? = withContext(Dispatchers.IO) {
        if (_state.value != PowerState.READY) return@withContext null
        withTimeoutOrNull(15_000) {
            runCatching {
                val m = rikka.shizuku.Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
                m.isAccessible = true
                val p = m.invoke(null, arrayOf(*args), null, null) as Process
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                if (p.exitValue() == 0) out else null
            }.getOrNull()
        }
    }

    override suspend fun recentUse(pkg: String): List<RecentUse> {
        if (!PowerOps.safe(pkg)) return emptyList()
        return run("appops", "get", pkg)?.let { PowerOps.parseAppOps(it) } ?: emptyList()
    }

    override suspend fun switchOff(pkg: String, permission: String): Boolean {
        if (!PowerOps.safe(pkg) || !PowerOps.safe(permission)) return false
        val op = PowerOps.specialOp[permission]
        return if (op != null) run("appops", "set", pkg, op, "ignore") != null else run("pm", "revoke", pkg, permission) != null
    }

    override suspend fun switchOn(pkg: String, permission: String): Boolean {
        if (!PowerOps.safe(pkg) || !PowerOps.safe(permission)) return false
        val op = PowerOps.specialOp[permission]
        return if (op != null) run("appops", "set", pkg, op, "allow") != null else run("pm", "grant", pkg, permission) != null
    }

    override suspend fun freeze(pkg: String, frozen: Boolean): Boolean {
        if (!PowerOps.safe(pkg)) return false
        return (if (frozen) run("pm", "disable-user", "--user", "0", pkg) else run("pm", "enable", pkg)) != null
    }
}
