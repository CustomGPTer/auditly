// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Anything that can produce a scan: the real phone, or test data. */
fun interface AppSource {
    suspend fun scan(onProgress: (done: Int, total: Int) -> Unit): ScanResult
}

/** Reads installed apps and their permissions from Android's PackageManager. Nothing leaves the phone. */
class DeviceScanner(context: Context) : AppSource {
    private val ctx = context.applicationContext
    private val pm: PackageManager = ctx.packageManager
    private val appOps = ctx.getSystemService(AppOpsManager::class.java)
    private val power = ctx.getSystemService(PowerManager::class.java)

    override suspend fun scan(onProgress: (Int, Int) -> Unit): ScanResult = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        val basics = installedPackages(0)
        val launchable = launcherPackages()
        val total = basics.size
        val done = AtomicInteger(0)
        onProgress(0, total)
        val permCache = ConcurrentHashMap<String, PermDef>()

        val chunks = basics.chunked(((total + 3) / 4).coerceAtLeast(1))
        val apps = coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.IO) {
                    chunk.mapNotNull { basic ->
                        val entry = runCatching { readApp(basic.packageName, launchable, permCache) }.getOrNull()
                        onProgress(done.incrementAndGet(), total)
                        entry
                    }
                }
            }.awaitAll().flatten()
        }.sortedBy { it.label.lowercase() }

        // Make sure every requested permission has a definition, even unusual ones.
        for (a in apps) for (p in a.requested) permCache.getOrPut(p.name) { permDef(p.name) }

        ScanResult(
            apps = apps,
            perms = HashMap(permCache),
            otherProfileApps = otherProfileApps(),
            scannedAt = System.currentTimeMillis(),
            durationMs = SystemClock.elapsedRealtime() - start,
        )
    }

    @Suppress("DEPRECATION")
    private fun installedPackages(flags: Int): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getInstalledPackages(flags)

    @Suppress("DEPRECATION")
    private fun packageInfo(pkg: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getPackageInfo(pkg, flags)

    @Suppress("DEPRECATION")
    private fun launcherPackages(): Set<String> = runCatching {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0))
        else pm.queryIntentActivities(i, 0)
        list.mapTo(HashSet()) { it.activityInfo.packageName }
    }.getOrDefault(emptySet())

    /** A frozen or disabled app has no icon while it's off. This tells that apart from an app that hides its icon. */
    @Suppress("DEPRECATION")
    private fun hasIconWhenOn(pkg: String): Boolean = runCatching {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val flags = PackageManager.MATCH_DISABLED_COMPONENTS
        val list = if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        else pm.queryIntentActivities(i, flags)
        list.any {
            when (pm.getComponentEnabledSetting(ComponentName(it.activityInfo.packageName, it.activityInfo.name))) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> it.activityInfo.enabled
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
        }
    }.getOrDefault(false)

    private fun otherProfileApps(): Int = runCatching {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: return 0
        val me = Process.myUserHandle()
        la.profiles.filter { it != me }.sumOf { profile ->
            la.getActivityList(null, profile).map { it.applicationInfo.packageName }.distinct().size
        }
    }.getOrDefault(0)

    private fun readApp(pkg: String, launchable: Set<String>, cache: ConcurrentHashMap<String, PermDef>): AppEntry {
        val info = packageInfo(pkg, PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES)
        val ai = info.applicationInfo ?: error("no application info")
        val isSystem = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val names = info.requestedPermissions ?: emptyArray()
        val flags = info.requestedPermissionsFlags ?: IntArray(0)
        val requested = names.mapIndexed { i, name ->
            val flagGranted = (flags.getOrElse(i) { 0 } and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            val def = cache.getOrPut(name) { permDef(name) }
            PermUse(name, grantedFor(def, ai, flagGranted))
        }.distinctBy { it.name }

        val installer = installerOf(pkg)
        val cert = runCatching {
            val si = info.signingInfo ?: return@runCatching null
            val s = (if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory)?.lastOrNull() ?: return@runCatching null
            val bytes = s.toByteArray()
            val sha = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val x = java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as java.security.cert.X509Certificate
            sha to x.subjectX500Principal.name.contains("CN=Android Debug")
        }.getOrNull()
        val size = runCatching {
            (listOfNotNull(ai.sourceDir) + (ai.splitSourceDirs?.toList() ?: emptyList())).sumOf { File(it).length() }
        }.getOrDefault(0L)

        return AppEntry(
            packageName = pkg,
            label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg).ifBlank { pkg },
            versionName = info.versionName ?: "",
            versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong(),
            isSystem = isSystem,
            isUpdatedSystem = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0,
            enabled = ai.enabled,
            source = classify(isSystem, installer.first),
            installerPackage = installer.second ?: installer.first,
            firstInstall = info.firstInstallTime,
            lastUpdate = info.lastUpdateTime,
            targetSdk = ai.targetSdkVersion,
            minSdk = ai.minSdkVersion,
            sizeBytes = size,
            uid = ai.uid,
            requested = requested,
            declared = info.permissions?.map { it.name } ?: emptyList(),
            debuggable = ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            allowBackup = ai.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0,
            cleartextAllowed = ai.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC != 0,
            hasLauncher = pkg in launchable || (!ai.enabled && hasIconWhenOn(pkg)),
            sourceDir = ai.sourceDir,
            splitCount = ai.splitSourceDirs?.size ?: 0,
            splitDirs = ai.splitSourceDirs?.toList() ?: emptyList(),
            category = ai.category,
            signer = cert?.first,
            debugSigned = cert?.second == true,
        )
    }

    /** installing package, initiating package. */
    @Suppress("DEPRECATION")
    private fun installerOf(pkg: String): Pair<String?, String?> = runCatching {
        if (Build.VERSION.SDK_INT >= 30) {
            val s = pm.getInstallSourceInfo(pkg)
            s.installingPackageName to s.initiatingPackageName
        } else pm.getInstallerPackageName(pkg) to null
    }.getOrDefault(null to null)

    private fun grantedFor(def: PermDef, ai: ApplicationInfo, flagGranted: Boolean): Boolean {
        if (def.protection != Protection.SPECIAL) return flagGranted
        if (def.name == "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS") {
            return runCatching { power?.isIgnoringBatteryOptimizations(ai.packageName) == true }.getOrDefault(false)
        }
        val op = PermissionCatalog.specialByName[def.name]?.appOp ?: return flagGranted
        val mode = runCatching { appOps?.unsafeCheckOpNoThrow(op, ai.uid, ai.packageName) }.getOrNull() ?: return flagGranted
        return when (mode) {
            AppOpsManager.MODE_ALLOWED, AppOpsManager.MODE_FOREGROUND -> true
            AppOpsManager.MODE_DEFAULT -> flagGranted
            else -> false
        }
    }

    private fun permDef(name: String): PermDef {
        val info: PermissionInfo = runCatching { pm.getPermissionInfo(name, 0) }.getOrNull()
            ?: return PermissionCatalog.fallbackDef(name)
        val base = if (Build.VERSION.SDK_INT >= 28) info.protection else @Suppress("DEPRECATION") (info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)
        val pflags = if (Build.VERSION.SDK_INT >= 28) info.protectionFlags else @Suppress("DEPRECATION") (info.protectionLevel and PermissionInfo.PROTECTION_MASK_FLAGS)
        val special = name in PermissionCatalog.specialByName ||
            (pflags and PermissionInfo.PROTECTION_FLAG_APPOP != 0 && base != PermissionInfo.PROTECTION_DANGEROUS && name.startsWith("android.permission."))
        val protection = when {
            base == PermissionInfo.PROTECTION_DANGEROUS -> Protection.DANGEROUS
            special -> Protection.SPECIAL
            base == PermissionInfo.PROTECTION_NORMAL -> Protection.NORMAL
            base == PermissionInfo.PROTECTION_SIGNATURE -> Protection.SIGNATURE
            base == 4 -> Protection.INTERNAL
            else -> Protection.UNKNOWN
        }
        val raw = runCatching { info.loadLabel(pm).toString() }.getOrDefault(name)
        val label = if (raw.isBlank() || raw == name) PermissionCatalog.prettify(name) else raw.replaceFirstChar { it.uppercase() }
        val desc = runCatching { info.loadDescription(pm)?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
        return PermDef(name, label, desc, protection, PermissionCatalog.displayGroup(name, protection), info.packageName)
    }

    companion object {
        private val oemStores = setOf(
            "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.xiaomi.market", "com.xiaomi.mipicks",
            "com.heytap.market", "com.oppo.market", "com.bbk.appstore", "com.vivo.appstore", "com.oneplus.market",
            "com.motorola.ccc.ota", "com.lenovo.leos.appstore", "com.amazon.venezia.preinstall"
        )
        private val otherStores = setOf(
            "uk.jj.torusapps", "org.fdroid.fdroid", "org.fdroid.basic", "com.aurora.store", "com.amazon.venezia", "com.looker.droidify",
            "com.machiav3lli.fdroid", "dev.imranr.obtainium", "dev.imranr.obtainium.fdroid", "app.accrescent.client", "com.apkpure.aegon", "com.uptodown", "in.sunilpaulmathew.izzyondroid",
            "com.android.vending.billing"
        )
        private val packageInstallers = setOf(
            "com.google.android.packageinstaller", "com.android.packageinstaller", "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller", "com.android.documentsui"
        )

        fun classify(isSystem: Boolean, installer: String?): InstallSource = when {
            installer == "com.android.vending" || installer == "com.google.android.feedback" -> InstallSource.PLAY
            installer in oemStores -> InstallSource.OEM
            installer in otherStores -> InstallSource.OTHER_STORE
            isSystem -> InstallSource.PREINSTALLED
            installer == "com.android.shell" -> InstallSource.ADB
            installer in packageInstallers -> InstallSource.SIDELOADED
            installer == null -> InstallSource.UNKNOWN
            else -> InstallSource.SIDELOADED
        }
    }
}
