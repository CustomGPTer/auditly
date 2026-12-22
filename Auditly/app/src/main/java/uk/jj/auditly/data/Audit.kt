// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.content.pm.ApplicationInfo

enum class Grade(val label: String, val blurb: String) {
    A("Excellent", "Asks for very little."),
    B("Good", "Some access, nothing worrying."),
    C("Fair", "Worth a look: a few things could be tightened."),
    D("Poor", "Holds a lot of sensitive access or tracking."),
    F("Risky", "Serious concerns. Review this app now.");

    companion object {
        fun of(score: Int): Grade = when {
            score >= 90 -> A
            score >= 75 -> B
            score >= 60 -> C
            score >= 40 -> D
            else -> F
        }
    }
}

enum class Severity { HIGH, MEDIUM, LOW }
enum class ReasonKind { ACCESS, SPECIAL, POWER, TRACKER, MISFIT, FLAG, MONITORING }

data class Reason(
    val title: String,
    val detail: String,
    val points: Int,
    val kind: ReasonKind,
    val permission: String? = null,
    val trackerId: String? = null,
) {
    val severity: Severity get() = when { points >= 10 -> Severity.HIGH; points >= 5 -> Severity.MEDIUM; else -> Severity.LOW }
}

/** How far the tracker check got for one app. */
enum class TrackerCheck { PENDING, CHECKED, UNREADABLE, BUILT_IN }

data class AppAudit(
    val pkg: String,
    val score: Int,
    val grade: Grade,
    val reasons: List<Reason>,
    val trackers: List<TrackerSig>,
    val powers: List<SpecialPower>,
    val trackerCheck: TrackerCheck,
) {
    val trackersChecked: Boolean get() = trackerCheck == TrackerCheck.CHECKED

    /** The grade in a sentence, true to what was found in this app. */
    val summary: String get() = when {
        grade != Grade.A || !trackersChecked -> grade.blurb
        trackers.isEmpty() -> "Asks for very little, and no known tracking code was found."
        trackers.size == 1 -> "Asks for very little, but has 1 known tracker in its code."
        else -> "Asks for very little, but has ${trackers.size} known trackers in its code."
    }

    val misfits: List<Reason> get() = reasons.filter { it.kind == ReasonKind.MISFIT }
}

data class Issue(val pkg: String?, val label: String, val reason: Reason)

/** One thing the Fix it wizard will walk through. */
data class FixItem(val key: String, val pkg: String, val label: String, val reason: Reason, val power: SpecialPower? = null)

data class PhoneAudit(
    val score: Int,
    val grade: Grade,
    val averageAppScore: Int,
    val gradeCounts: Map<Grade, Int>,
    val topIssues: List<Issue>,
    val deviceReasons: List<Reason>,
    val trackerApps: Map<String, List<String>>,
    val signerGroups: List<List<String>>,
    val trackersComplete: Boolean,
)

data class AuditResult(val apps: Map<String, AppAudit>, val phone: PhoneAudit) {
    operator fun get(pkg: String): AppAudit? = apps[pkg]
}

/** Turns the facts from a scan into grades and plain-English reasons. Pure and offline. */
object Auditor {

    private val specialPoints = mapOf(
        "android.permission.SYSTEM_ALERT_WINDOW" to 10,
        "android.permission.REQUEST_INSTALL_PACKAGES" to 12,
        "android.permission.MANAGE_EXTERNAL_STORAGE" to 12,
        "android.permission.PACKAGE_USAGE_STATS" to 8,
        "android.permission.WRITE_SETTINGS" to 4,
        "android.permission.MANAGE_MEDIA" to 4,
        "android.permission.INTERACT_ACROSS_PROFILES" to 4,
        "android.permission.SCHEDULE_EXACT_ALARM" to 1,
        "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" to 2,
        "android.permission.USE_FULL_SCREEN_INTENT" to 2,
    )
    private val powerPoints = mapOf(
        SpecialPower.ACCESSIBILITY to 20, SpecialPower.DEVICE_ADMIN to 15, SpecialPower.NOTIFICATIONS to 15,
        SpecialPower.KEYBOARD to 6, SpecialPower.DEFAULT_KEYBOARD to 3,
    )
    private val trackerPoints = mapOf(
        TrackerKind.ADS to 6, TrackerKind.PROFILING to 6, TrackerKind.ATTRIBUTION to 5,
        TrackerKind.ANALYTICS to 3, TrackerKind.MESSAGING to 2, TrackerKind.CRASH to 1,
    )

    /** What sort of app this looks like, for "doesn't fit" checks. */
    enum class AppKind(val title: String, val words: List<String>, val misfit: Set<PermGroup>) {
        TORCH("torch", listOf("torch", "flashlight", "flash light"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.MICROPHONE, PermGroup.LOCATION)),
        CALCULATOR("calculator", listOf("calculator", "calc"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.MICROPHONE, PermGroup.CAMERA, PermGroup.LOCATION)),
        WALLPAPER("wallpaper", listOf("wallpaper"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.MICROPHONE, PermGroup.CAMERA, PermGroup.LOCATION)),
        CLOCK("clock or timer", listOf("clock", "stopwatch", "timer"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CAMERA, PermGroup.MICROPHONE)),
        WEATHER("weather", listOf("weather", "forecast"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.MICROPHONE, PermGroup.CAMERA)),
        COMPASS("measuring", listOf("compass", "spirit level", "ruler", "bubble level"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.MICROPHONE)),
        QR("QR scanner", listOf("qr ", "qr code", "barcode"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.MICROPHONE)),
        GAME("game", listOf("sudoku", "solitaire", "puzzle", "chess", "game"), setOf(PermGroup.CONTACTS, PermGroup.CALLS, PermGroup.MESSAGING, PermGroup.CALENDAR));
    }

    fun kindOf(a: AppEntry): AppKind? {
        val text = (a.label + " " + a.packageName.replace('.', ' ')).lowercase() + " "
        AppKind.entries.filter { it != AppKind.GAME }.firstOrNull { k -> k.words.any { it in text } }?.let { return it }
        if (a.category == ApplicationInfo.CATEGORY_GAME || AppKind.GAME.words.any { it in text }) return AppKind.GAME
        return null
    }

    fun auditApp(r: ScanResult, a: AppEntry, trackers: Set<String>?, special: SpecialReport, trackersComplete: Boolean = false): AppAudit {
        val reasons = ArrayList<Reason>()
        val granted = a.requested.filter { it.granted }.map { r.permDef(it.name) }
        val grantedNames = granted.map { it.name }.toSet()

        // Sensitive access that is switched on.
        for (d in granted) {
            when (d.protection) {
                Protection.DANGEROUS -> {
                    val risk = PermissionCatalog.insight(d.name)?.risk
                    var pts = when (risk) { null -> 5; 0 -> 1; 1 -> 3; 2 -> 7; else -> 12 }
                    if (d.name == "android.permission.ACCESS_COARSE_LOCATION" && "android.permission.ACCESS_FINE_LOCATION" in grantedNames) pts = 1
                    reasons += Reason(d.label, PermissionCatalog.insight(d.name)?.what ?: (d.androidDescription ?: "A sensitive permission that is switched on."), pts, ReasonKind.ACCESS, permission = d.name)
                }
                Protection.SPECIAL -> {
                    val pts = specialPoints[d.name] ?: 2
                    reasons += Reason(PermissionCatalog.specialByName[d.name]?.title ?: d.label, PermissionCatalog.insight(d.name)?.what ?: "Special access switched on in Settings.", pts, ReasonKind.SPECIAL, permission = d.name)
                }
                else -> {}
            }
        }

        // Powers from the special access audit.
        val powers = special.powersOf(a.packageName)
        for (p in powers) {
            val pts = powerPoints[p] ?: 0
            if (pts > 0) reasons += Reason(p.title, p.what, pts, ReasonKind.POWER)
        }

        // Trackers.
        val sigs = trackers.orEmpty().mapNotNull { TrackerCatalog.byId[it] }.sortedBy { it.kind.ordinal }
        var trackerTotal = 0
        for (s in sigs) {
            val pts = (trackerPoints[s.kind] ?: 2).coerceAtMost(30 - trackerTotal).coerceAtLeast(0)
            trackerTotal += pts
            reasons += Reason("${s.name} tracker", "${s.kind.title} code from ${s.company}. ${s.kind.blurb}", pts, ReasonKind.TRACKER, trackerId = s.id)
        }

        // Access that doesn't fit what the app is.
        val kind = kindOf(a)
        if (kind != null && a.isUser) {
            granted.filter { it.protection == Protection.DANGEROUS && it.group in kind.misfit }.distinctBy { it.group }.forEach { d ->
                reasons += Reason("${d.group.title} access for a ${kind.title} app",
                    "${a.label} looks like a ${kind.title} app. Those don't normally need ${d.group.title.lowercase()} access.", 8, ReasonKind.MISFIT, permission = d.name)
            }
        }
        if (a.isUser) {
            val sms = listOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.SEND_SMS").firstOrNull { it in grantedNames }
            if (sms != null && a.packageName != special.defaultSms && kind == null)
                reasons += Reason("Text messages, but not your messaging app", "It can read or send texts even though it isn't your default messaging app.", 8, ReasonKind.MISFIT, permission = sms)
            if ("android.permission.READ_CALL_LOG" in grantedNames && a.packageName != special.defaultDialer && kind == null)
                reasons += Reason("Call history, but not your phone app", "It can read who you call even though it isn't your default phone app.", 8, ReasonKind.MISFIT, permission = "android.permission.READ_CALL_LOG")
        }

        // Build and install flags.
        if (a.targetSdk in 1..22 && a.requested.isNotEmpty()) reasons += Reason("Skips permission pop-ups", "Built for Android 5 or older, so it was given dangerous permissions without asking.", 12, ReasonKind.FLAG)
        if (a.debuggable) reasons += Reason("Debug build", "A developer build that other tools can inspect and change while it runs.", 5, ReasonKind.FLAG)
        if (a.debugSigned) reasons += Reason("Signed with a test key", "Signed with Android's public debug key, so anyone could make an 'update' for it.", 6, ReasonKind.FLAG)
        if (a.cleartextAllowed && "android.permission.INTERNET" in a.requestedNames) reasons += Reason("Allows unencrypted traffic", "Allowed to send data over plain HTTP, which others on the network could read.", 4, ReasonKind.FLAG)
        if (a.isUser && a.source == InstallSource.UNKNOWN) reasons += Reason("Unknown source", "Android doesn't record where this app came from.", 3, ReasonKind.FLAG)
        val sensitiveOn = granted.any { it.protection.userControlled && it.group.sensitive && it.name != "android.permission.POST_NOTIFICATIONS" }
        if (a.isUser && !a.hasLauncher && sensitiveOn) reasons += Reason("Hidden, with sensitive access", "It has no app icon, so it's easy to forget it's there, yet it holds sensitive access.", 6, ReasonKind.FLAG)

        // Behaviour typical of monitoring (stalkerware) apps.
        val watching = powers.any { it == SpecialPower.ACCESSIBILITY || it == SpecialPower.DEVICE_ADMIN || it == SpecialPower.NOTIFICATIONS }
        val spyAccess = granted.any { it.group in setOf(PermGroup.LOCATION, PermGroup.MICROPHONE, PermGroup.MESSAGING, PermGroup.CAMERA, PermGroup.CALLS) && it.protection.userControlled }
        if (a.isUser && watching && spyAccess && (!a.hasLauncher || a.source != InstallSource.PLAY))
            reasons += Reason("Behaves like monitoring software", "It combines deep phone access (${powers.joinToString { it.title.lowercase() }}) with location, microphone, camera, call or text access${if (!a.hasLauncher) " and hides its icon" else ""}. If you didn't install it yourself, check it with SpyFind.", 25, ReasonKind.MONITORING)

        val total = reasons.sumOf { it.points }
        val score = (100 - total).coerceIn(0, 100)
        return AppAudit(a.packageName, score, Grade.of(score), reasons.filter { it.points > 0 }.sortedByDescending { it.points }, sigs, powers,
            when {
                trackers != null -> TrackerCheck.CHECKED
                !a.trackersWanted -> TrackerCheck.BUILT_IN
                trackersComplete -> TrackerCheck.UNREADABLE
                else -> TrackerCheck.PENDING
            })
    }

    /** patchAgeDays: how old the phone's security patch is, if known. */
    fun audit(r: ScanResult, trackers: Map<String, Set<String>>, trackersComplete: Boolean, special: SpecialReport, patchAgeDays: Int?): AuditResult {
        val apps = r.apps.associate { a -> a.packageName to auditApp(r, a, trackers[a.packageName], special, trackersComplete) }
        val user = r.apps.filter { it.isUser }
        val userAudits = user.mapNotNull { apps[it.packageName] }
        val avg = if (userAudits.isEmpty()) 100 else userAudits.map { it.score }.average().toInt()

        val device = ArrayList<Reason>()
        if (patchAgeDays != null) {
            if (patchAgeDays > 180) device += Reason("Security updates are over six months old", "Your phone's last security patch is ${patchAgeDays / 30} months old. Check Settings › Software update.", 10, ReasonKind.FLAG)
            else if (patchAgeDays > 90) device += Reason("Security updates are over three months old", "Your phone's last security patch is ${patchAgeDays / 30} months old. Check Settings › Software update.", 5, ReasonKind.FLAG)
        }
        val installers = user.count { "android.permission.REQUEST_INSTALL_PACKAGES" in it.grantedNames }
        if (installers > 0) device += Reason("$installers app${s(installers)} can install other apps", "Every app allowed to install apps is a way in for malware. Switch it off for any you don't use to install apps.", (installers * 3).coerceAtMost(9), ReasonKind.SPECIAL, permission = "android.permission.REQUEST_INSTALL_PACKAGES")
        val accUser = special.accessibilityOn.count { p -> r.byPackage[p]?.isUser == true }
        if (accUser > 0) device += Reason("$accUser downloaded app${s(accUser)} with accessibility on", "Accessibility services can read your screen and act for you. Keep only ones you trust.", (accUser * 4).coerceAtMost(12), ReasonKind.POWER)
        val adminUser = special.deviceAdmins.count { p -> r.byPackage[p]?.isUser == true }
        if (adminUser > 0) device += Reason("$adminUser downloaded device admin${s(adminUser)}", "Device admins can lock or wipe the phone and resist removal.", (adminUser * 4).coerceAtMost(8), ReasonKind.POWER)
        val phoneScore = (avg - device.sumOf { it.points }).coerceIn(0, 100)

        val issues = ArrayList<Issue>()
        device.filter { it.points >= 5 }.forEach { issues += Issue(null, "This phone", it) }
        userAudits.flatMap { au -> au.reasons.filter { it.points >= 5 }.take(2).map { Issue(au.pkg, r.byPackage[au.pkg]?.label ?: au.pkg, it) } }
            .sortedWith(compareByDescending<Issue> { it.reason.points }.thenBy { it.label.lowercase() })
            .forEach { if (issues.none { i -> i.pkg == it.pkg && it.pkg != null && i.reason.kind == it.reason.kind }) issues += it }

        val trackerApps = HashMap<String, MutableList<String>>()
        for (a in user) for (t in trackers[a.packageName].orEmpty()) trackerApps.getOrPut(t) { ArrayList() } += a.packageName
        val signerGroups = user.filter { it.signer != null }.groupBy { it.signer }.values.filter { it.size >= 2 }.map { g -> g.map { it.packageName } }

        return AuditResult(
            apps,
            PhoneAudit(
                score = phoneScore, grade = Grade.of(phoneScore), averageAppScore = avg,
                gradeCounts = Grade.entries.associateWith { g -> userAudits.count { it.grade == g } },
                topIssues = issues.sortedByDescending { it.reason.points }.take(5),
                deviceReasons = device, trackerApps = trackerApps, signerGroups = signerGroups, trackersComplete = trackersComplete,
            )
        )
    }

    private fun s(n: Int) = if (n == 1) "" else "s"

    /** Issues that can actually be switched off, worst first. */
    fun fixes(r: ScanResult, a: AuditResult): List<FixItem> {
        val out = ArrayList<FixItem>()
        for (app in r.apps.filter { it.isUser }) {
            val au = a[app.packageName] ?: continue
            val misfitPerms = au.reasons.filter { it.kind == ReasonKind.MISFIT }.mapNotNull { it.permission }.toSet()
            for (rs in au.reasons) {
                val take = when (rs.kind) {
                    ReasonKind.MISFIT, ReasonKind.MONITORING -> true
                    ReasonKind.ACCESS -> rs.points >= 12 && rs.permission !in misfitPerms && au.grade >= Grade.D
                    ReasonKind.SPECIAL -> rs.points >= 8 || (rs.points >= 4 && au.grade >= Grade.D)
                    // The keyboard in use can't simply be switched off: there'd be nothing to type with.
                    ReasonKind.POWER -> rs.title != SpecialPower.DEFAULT_KEYBOARD.title
                    else -> false
                }
                if (!take) continue
                val power = if (rs.kind == ReasonKind.POWER) SpecialPower.entries.firstOrNull { it.title == rs.title } else null
                out += FixItem("${app.packageName}|${rs.permission ?: rs.title}", app.packageName, app.label, rs, power)
            }
        }
        return out.distinctBy { it.key }.sortedWith(compareByDescending<FixItem> { it.reason.points }.thenBy { it.label.lowercase() })
    }
}
