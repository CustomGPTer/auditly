// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.os.Build
import uk.jj.auditly.data.AppEntry
import uk.jj.auditly.data.InstallSource
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.ScanResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Scope(val label: String) { USER("Your apps"), SYSTEM("Built-in"), ALL("All") }

enum class AppFlag(val title: String, val blurb: String) {
    LEGACY("Skips permission pop-ups", "Built for Android 5 or older, so it gets dangerous permissions at install without asking."),
    DEBUGGABLE("Debug build", "A developer build that other tools can inspect and change while it runs."),
    CLEARTEXT("Allows unencrypted traffic", "Allowed to send data over plain HTTP, which others on the network could read."),
    NO_LAUNCHER("No app icon", "Has no icon in your app drawer, so it is easy to forget it is installed."),
}

enum class SortBy(val label: String) { NAME("Name"), GRADE("Worst grade first"), UPDATED("Recently updated"), INSTALLED("Recently installed"), GRANTED("Most access granted"), REQUESTED("Most permissions"), SIZE("Size") }

data class AppsFilter(
    val scope: Scope = Scope.USER,
    val group: PermGroup? = null,
    val permission: String? = null,
    val source: InstallSource? = null,
    val flag: AppFlag? = null,
    val sort: SortBy = SortBy.NAME,
    val grade: uk.jj.auditly.data.Grade? = null,
    val trackersOnly: Boolean = false,
    val packages: Set<String>? = null,
    val packagesLabel: String? = null,
) {
    val hasExtra: Boolean get() = group != null || permission != null || source != null || flag != null || grade != null || packages != null
}

fun AppEntry.has(flag: AppFlag): Boolean = when (flag) {
    AppFlag.LEGACY -> targetSdk in 1..22 && requested.isNotEmpty()
    AppFlag.DEBUGGABLE -> debuggable
    AppFlag.CLEARTEXT -> cleartextAllowed
    AppFlag.NO_LAUNCHER -> !hasLauncher
}

fun inScope(a: AppEntry, s: Scope) = when (s) { Scope.USER -> a.isUser; Scope.SYSTEM -> a.isSystem; Scope.ALL -> true }

/** Number of sensitive permissions (dangerous or special access) this app currently holds. */
fun ScanResult.sensitiveGranted(a: AppEntry): Int = a.requested.count { it.granted && permDef(it.name).protection.userControlled }

fun ScanResult.grantedGroups(a: AppEntry): List<PermGroup> =
    a.requested.asSequence().filter { it.granted }.map { permDef(it.name) }
        .filter { it.protection.userControlled && it.group.sensitive }.map { it.group }.distinct().sortedBy { it.ordinal }.toList()

fun ScanResult.filterApps(f: AppsFilter, query: String, audit: uk.jj.auditly.data.AuditResult? = null, trackers: Map<String, Set<String>> = emptyMap()): List<AppEntry> {
    val q = query.trim().lowercase()
    val list = apps.filter { a ->
        inScope(a, f.scope) &&
            (f.group == null || a.requested.any { it.granted && permDef(it.name).let { d -> d.group == f.group && d.protection.userControlled } }) &&
            (f.permission == null || f.permission in a.grantedNames) &&
            (f.source == null || a.source == f.source) &&
            (f.flag == null || a.has(f.flag)) &&
            (f.grade == null || audit?.get(a.packageName)?.grade == f.grade) &&
            (!f.trackersOnly || trackers[a.packageName].orEmpty().isNotEmpty()) &&
            (f.packages == null || a.packageName in f.packages) &&
            (q.isEmpty() || a.label.lowercase().contains(q) || a.packageName.lowercase().contains(q))
    }
    return when (f.sort) {
        SortBy.NAME -> list.sortedBy { it.label.lowercase() }
        SortBy.GRADE -> list.sortedBy { audit?.get(it.packageName)?.score ?: 100 }
        SortBy.UPDATED -> list.sortedByDescending { it.lastUpdate }
        SortBy.INSTALLED -> list.sortedByDescending { it.firstInstall }
        SortBy.GRANTED -> list.sortedByDescending { sensitiveGranted(it) }
        SortBy.REQUESTED -> list.sortedByDescending { it.requested.size }
        SortBy.SIZE -> list.sortedByDescending { it.sizeBytes }
    }
}

private val dateFmt = SimpleDateFormat("d MMM yyyy", Locale.UK)
private val monthFmt = SimpleDateFormat("MMM yyyy", Locale.UK)
private val timeFmt = SimpleDateFormat("HH:mm", Locale.UK)
fun fmtDate(ms: Long): String = if (ms <= 0) "Unknown" else dateFmt.format(Date(ms))
fun fmtMonth(ms: Long): String = if (ms <= 0) "Unknown" else monthFmt.format(Date(ms))
fun fmtTime(ms: Long): String = timeFmt.format(Date(ms))
/** Just the time for today; the day as well for anything older. */
fun fmtWhen(ms: Long, now: Long = System.currentTimeMillis()): String =
    if (fmtDate(ms) == fmtDate(now)) fmtTime(ms) else SimpleDateFormat("d MMM", Locale.UK).format(Date(ms)) + ", " + fmtTime(ms)

fun fmtSize(b: Long): String = when {
    b >= 1L shl 30 -> String.format(Locale.UK, "%.1f GB", b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> String.format(Locale.UK, "%.1f MB", b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> String.format(Locale.UK, "%.0f KB", b / (1L shl 10).toDouble())
    else -> "$b B"
}

/** "Android 14" for API 34, etc. */
fun androidName(api: Int): String = when (api) {
    0 -> "Unknown"
    in 1..8 -> "Android 2.2 or older"
    9, 10 -> "Android 2.3"; 11, 12, 13 -> "Android 3"; 14, 15 -> "Android 4.0"; 16 -> "Android 4.1"; 17 -> "Android 4.2"
    18 -> "Android 4.3"; 19, 20 -> "Android 4.4"; 21 -> "Android 5.0"; 22 -> "Android 5.1"; 23 -> "Android 6"; 24 -> "Android 7.0"
    25 -> "Android 7.1"; 26 -> "Android 8.0"; 27 -> "Android 8.1"; 28 -> "Android 9"; 29 -> "Android 10"; 30 -> "Android 11"
    31 -> "Android 12"; 32 -> "Android 12L"; 33 -> "Android 13"; 34 -> "Android 14"; 35 -> "Android 15"; 36 -> "Android 16"
    else -> "Android ${api - 20}"
}

data class DeviceFacts(val name: String, val android: String, val patch: String)

fun deviceFacts(): DeviceFacts {
    val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    val model = Build.MODEL ?: ""
    val name = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
    val patch = runCatching { Build.VERSION.SECURITY_PATCH }.getOrNull()?.let { p ->
        runCatching { SimpleDateFormat("d MMM yyyy", Locale.UK).format(SimpleDateFormat("yyyy-MM-dd", Locale.UK).parse(p)!!) }.getOrDefault(p)
    } ?: "Unknown"
    return DeviceFacts(name.ifBlank { "This phone" }, "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", patch)
}
