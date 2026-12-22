// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

/** How Android protects a permission, in the terms Auditly shows to people. */
enum class Protection(val label: String) {
    DANGEROUS("Dangerous"),
    SPECIAL("Special access"),
    SIGNATURE("Signature"),
    NORMAL("Normal"),
    INTERNAL("Internal"),
    UNKNOWN("Unknown");

    /** Permissions the person can actually be asked about and switch off. */
    val userControlled: Boolean get() = this == DANGEROUS || this == SPECIAL
}

/** Where an app came from. */
enum class InstallSource(val label: String, val short: String) {
    PLAY("Google Play", "Play"),
    OEM("Manufacturer store", "Maker store"),
    OTHER_STORE("Other app store", "Other store"),
    SIDELOADED("Installed from a file", "From file"),
    ADB("Installed by computer (ADB)", "ADB"),
    PREINSTALLED("Came with the phone", "Built-in"),
    UNKNOWN("Unknown source", "Unknown")
}

/** One permission as requested by one app. */
data class PermUse(
    val name: String,
    /** True when the app currently holds it (for normal permissions this is always true). */
    val granted: Boolean,
)

/** A permission known on this phone, with everything Auditly knows about it. */
data class PermDef(
    val name: String,
    val label: String,
    val androidDescription: String?,
    val protection: Protection,
    val group: PermGroup,
    val declaredBy: String?,
) {
    val shortName: String get() = name.substringAfterLast('.')
    val isPlatform: Boolean get() = declaredBy == "android" || name.startsWith("android.permission.")
}

data class AppEntry(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val isUpdatedSystem: Boolean,
    val enabled: Boolean,
    val source: InstallSource,
    val installerPackage: String?,
    val firstInstall: Long,
    val lastUpdate: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val sizeBytes: Long,
    val uid: Int,
    val requested: List<PermUse>,
    val declared: List<String>,
    val debuggable: Boolean,
    val allowBackup: Boolean,
    val cleartextAllowed: Boolean,
    val hasLauncher: Boolean,
    val sourceDir: String?,
    val splitCount: Int,
    val splitDirs: List<String> = emptyList(),
    /** Android's own app category (game, social, maps…), or -1. */
    val category: Int = -1,
    /** SHA-256 of the signing certificate, as hex, for spotting apps from the same developer. */
    val signer: String? = null,
    val debugSigned: Boolean = false,
) {
    val isUser: Boolean get() = !isSystem
    /** Apps whose code is searched for trackers: yours, and built-in ones that have been updated since. */
    val trackersWanted: Boolean get() = isUser || isUpdatedSystem
    val grantedNames: Set<String> by lazy { requested.filter { it.granted }.mapTo(HashSet()) { it.name } }
    val requestedNames: Set<String> by lazy { requested.mapTo(HashSet()) { it.name } }
}

/** Everything one scan produced. */
data class ScanResult(
    val apps: List<AppEntry>,
    val perms: Map<String, PermDef>,
    val otherProfileApps: Int,
    val scannedAt: Long,
    val durationMs: Long,
) {
    val byPackage: Map<String, AppEntry> by lazy { apps.associateBy { it.packageName } }

    /** For each permission, the apps that request it. */
    val requesters: Map<String, List<AppEntry>> by lazy {
        val m = HashMap<String, MutableList<AppEntry>>()
        for (a in apps) for (p in a.requested) m.getOrPut(p.name) { ArrayList() }.add(a)
        m
    }

    /** For each permission, the apps that declare (define) it. */
    val declarers: Map<String, List<AppEntry>> by lazy {
        val m = HashMap<String, MutableList<AppEntry>>()
        for (a in apps) for (p in a.declared) m.getOrPut(p) { ArrayList() }.add(a)
        m
    }

    fun permDef(name: String): PermDef = perms[name] ?: PermissionCatalog.fallbackDef(name)

    /** Apps holding at least one granted permission from [group]. */
    fun appsWithGroupGranted(group: PermGroup): List<AppEntry> =
        apps.filter { a -> a.requested.any { it.granted && permDef(it.name).let { d -> d.group == group && d.protection.userControlled } } }

    fun appsWithGranted(permission: String): List<AppEntry> =
        apps.filter { permission in it.grantedNames }
}
