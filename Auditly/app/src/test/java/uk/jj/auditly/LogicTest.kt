// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uk.jj.auditly.data.DeviceScanner
import uk.jj.auditly.data.InstallSource
import uk.jj.auditly.data.ManifestDecoder
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.PermissionCatalog
import uk.jj.auditly.data.Protection
import uk.jj.auditly.ui.screens.AppFlag
import uk.jj.auditly.ui.screens.AppsFilter
import uk.jj.auditly.ui.screens.Scope
import uk.jj.auditly.ui.screens.filterApps
import uk.jj.auditly.ui.screens.has
import java.io.File
import java.util.zip.ZipFile

class CatalogTest {
    @Test fun groups() {
        assertEquals(PermGroup.LOCATION, PermissionCatalog.groupOf("android.permission.ACCESS_FINE_LOCATION"))
        assertEquals(PermGroup.HEALTH, PermissionCatalog.groupOf("android.permission.health.READ_STEPS"))
        assertEquals(PermGroup.MESSAGING, PermissionCatalog.groupOf("android.permission.READ_SMS"))
        assertEquals(PermGroup.OTHER, PermissionCatalog.groupOf("com.example.permission.C2D_MESSAGE"))
        assertEquals(PermGroup.SPECIAL, PermissionCatalog.displayGroup("android.permission.SYSTEM_ALERT_WINDOW", Protection.SPECIAL))
        assertEquals(PermGroup.FILES, PermissionCatalog.displayGroup("android.permission.MANAGE_EXTERNAL_STORAGE", Protection.SPECIAL))
    }

    @Test fun sources() {
        assertEquals(InstallSource.PLAY, DeviceScanner.classify(false, "com.android.vending"))
        assertEquals(InstallSource.OEM, DeviceScanner.classify(false, "com.sec.android.app.samsungapps"))
        assertEquals(InstallSource.SIDELOADED, DeviceScanner.classify(false, "com.google.android.packageinstaller"))
        assertEquals(InstallSource.PREINSTALLED, DeviceScanner.classify(true, null))
        assertEquals(InstallSource.ADB, DeviceScanner.classify(false, "com.android.shell"))
    }

    @Test fun insightsCoverTheBigOnes() {
        listOf("ACCESS_FINE_LOCATION", "CAMERA", "RECORD_AUDIO", "READ_CONTACTS", "READ_SMS", "SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES", "INTERNET")
            .forEach { assertTrue(it, PermissionCatalog.insight("android.permission.$it") != null) }
    }

    @Test fun filters() {
        val r = FakeData.result
        val loc = r.filterApps(AppsFilter(scope = Scope.USER, group = PermGroup.LOCATION), "")
        assertTrue(loc.any { it.label == "Shiftwise" })
        assertTrue(loc.none { it.isSystem })
        val legacy = r.filterApps(AppsFilter(scope = Scope.ALL, flag = AppFlag.LEGACY), "")
        assertEquals(listOf("Super Torch Light"), legacy.map { it.label })
        assertTrue(r.apps.first { it.label == "Super Torch Light" }.has(AppFlag.CLEARTEXT))
        assertEquals(1, r.filterApps(AppsFilter(scope = Scope.ALL), "torch").size)
    }

    @Test fun decodesFrameworkManifest() {
        val jar = System.getProperty("auditly.androidJar") ?: return
        if (!File(jar).exists()) return
        val bytes = ZipFile(jar).use { z -> z.getInputStream(z.getEntry("AndroidManifest.xml")).readBytes() }
        val xml = ManifestDecoder.decode(bytes)
        File(System.getProperty("java.io.tmpdir"), "auditly-framework-manifest.xml").writeText(xml)
        assertTrue(xml.startsWith("<?xml"))
        assertTrue(xml.contains("<manifest"))
        assertTrue(xml.contains("android.permission.READ_CONTACTS"))
        assertTrue(xml.contains("android:protectionLevel="))
        assertTrue(xml.contains("</manifest>"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ScannerTest {
    @Test fun scansInstalledPackages() = runBlocking<Unit> {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pi = PackageInfo().apply {
            packageName = "com.example.torch"
            requestedPermissions = arrayOf("android.permission.CAMERA", "android.permission.INTERNET")
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED, PackageInfo.REQUESTED_PERMISSION_GRANTED)
            applicationInfo = ApplicationInfo().apply { packageName = "com.example.torch"; flags = 0; targetSdkVersion = 22; sourceDir = "/nonexistent.apk" }
        }
        shadowOf(ctx.packageManager).installPackage(pi)
        val r = DeviceScanner(ctx).scan { _, _ -> }
        val a = r.byPackage.getValue("com.example.torch")
        assertTrue(a.grantedNames.contains("android.permission.CAMERA"))
        assertEquals(PermGroup.CAMERA, r.permDef("android.permission.CAMERA").group)
        assertTrue(a.has(AppFlag.LEGACY))
    }
}

class AuditTest {
    private val r = FakeData.result
    private val au = FakeData.audit

    @Test fun torchIsFlagged() {
        val t = au.apps.getValue("com.supertorch.flashlight")
        assertTrue(t.misfits.any { it.permission == "android.permission.READ_CONTACTS" })
        assertTrue(t.reasons.any { it.title == "Skips permission pop-ups" })
        assertEquals(uk.jj.auditly.data.Grade.F, t.grade)
    }

    @Test fun monitoringPatternCaught() {
        val m = au.apps.getValue("com.syncsvc.helper")
        assertTrue(m.reasons.first().kind == uk.jj.auditly.data.ReasonKind.MONITORING)
        assertEquals(0, m.score)
        assertTrue(au.phone.topIssues.first().pkg == "com.syncsvc.helper")
    }

    @Test fun quietAppsScoreWell() {
        assertEquals(uk.jj.auditly.data.Grade.A, au.apps.getValue("uk.jj.deckhand").grade)
        assertEquals(100, au.apps.getValue("uk.jj.fairdraw").score)
    }

    @Test fun phoneScoreInRange() {
        assertTrue(au.phone.score in 0..100)
        assertEquals(r.apps.count { it.isUser }, au.phone.gradeCounts.values.sum())
        assertTrue(au.phone.signerGroups.any { "com.snapframe.studio" in it && "com.snapframe.editor" in it })
        assertEquals(setOf("com.chatterbox.app"), au.phone.trackerApps.getValue("appsflyer").toSet())
    }

    @Test fun dexReaderFindsTrackers() {
        val types = listOf("Lcom/facebook/ads/AdView;", "Lcom/example/Main;", "[I", "Lcom/appsflyer/AppsFlyerLib;")
        val strings = types.map { it.toByteArray() }
        val stringIdsOff = 0x70; val typeIdsOff = stringIdsOff + 4 * strings.size
        var dataOff = typeIdsOff + 4 * strings.size
        val buf = java.io.ByteArrayOutputStream()
        val offs = ArrayList<Int>()
        for (s in strings) { offs += dataOff + buf.size(); buf.write(s.size); buf.write(s); buf.write(0) }
        val out = java.nio.ByteBuffer.allocate(dataOff + buf.size()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        out.put("dex\n035\u0000".toByteArray())
        out.putInt(0x38, strings.size); out.putInt(0x3C, stringIdsOff); out.putInt(0x40, strings.size); out.putInt(0x44, typeIdsOff)
        offs.forEachIndexed { i, o -> out.putInt(stringIdsOff + i * 4, o); out.putInt(typeIdsOff + i * 4, i) }
        out.position(dataOff); out.put(buf.toByteArray())
        val names = uk.jj.auditly.data.DexReader.classNames(out.array()).toList()
        assertEquals(listOf("com.facebook.ads.AdView", "com.example.Main", "com.appsflyer.AppsFlyerLib"), names)
        assertEquals(setOf("fb_ads", "appsflyer"), uk.jj.auditly.data.TrackerCatalog.match(names.asSequence()))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class WatcherTest {
    private fun snap(granted: Set<String>, requested: Set<String>, signer: String = "a", version: String = "1", code: Long = 1) =
        uk.jj.auditly.data.Snapshot(1000, mapOf("com.x" to uk.jj.auditly.data.AppSnap("X", version, code, 1, signer, requested, granted, emptySet(), true, InstallSource.PLAY)))

    @Test fun diffFindsRiskyChanges() {
        val defOf: (String) -> uk.jj.auditly.data.PermDef = { FakeData.result.permDef(it) }
        val old = snap(setOf("android.permission.INTERNET"), setOf("android.permission.INTERNET"))
        val new = snap(setOf("android.permission.INTERNET", "android.permission.CAMERA"), setOf("android.permission.INTERNET", "android.permission.CAMERA"), signer = "b", version = "2", code = 2)
        val ev = uk.jj.auditly.data.Snapshots.diff(old, new, defOf)
        val types = ev.map { it.type }.toSet()
        assertTrue(uk.jj.auditly.data.ChangeType.UPDATED in types)
        assertTrue(uk.jj.auditly.data.ChangeType.SIGNER_CHANGED in types)
        assertTrue(ev.first { it.type == uk.jj.auditly.data.ChangeType.PERMISSION_ADDED }.risky)
        val gone = uk.jj.auditly.data.Snapshots.diff(old, uk.jj.auditly.data.Snapshot(2000, emptyMap()), defOf)
        assertEquals(uk.jj.auditly.data.ChangeType.UNINSTALLED, gone.single().type)
        assertEquals(uk.jj.auditly.data.ChangeType.BASELINE, uk.jj.auditly.data.Snapshots.diff(null, new, defOf).single().type)
    }

    @Test fun vaultRoundTrips() {
        val v = uk.jj.auditly.data.Vault(uk.jj.auditly.data.MemoryBlobStore())
        val s = uk.jj.auditly.data.Snapshots.of(FakeData.result, FakeData.trackers)
        v.saveSnapshot(s); v.saveEvents(FakeData.events)
        assertEquals(s, v.snapshot())
        assertEquals(FakeData.events, v.events())
    }

    @Test fun modelRecordsChanges() = runBlocking<Unit> {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        val m = FakeData.model(uk.jj.auditly.data.UiSettings(onboarded = true, watcherOn = true, watcherAsked = true), scope)
        m.backgroundCheck()
        assertEquals(uk.jj.auditly.data.ChangeType.BASELINE, m.events.value.single().type)
    }
}

class StageThreeTest {
    @Test fun fixListWorstFirst() {
        val f = uk.jj.auditly.data.Auditor.fixes(FakeData.result, FakeData.audit)
        assertTrue(f.isNotEmpty())
        assertEquals("com.syncsvc.helper", f.first().pkg)
        assertTrue(f.zipWithNext().all { (a, b) -> a.reason.points >= b.reason.points })
        assertTrue(f.none { FakeData.result.byPackage.getValue(it.pkg).isSystem })
    }

    @Test fun appOpsParsing() {
        val out = """
            CAMERA: allow; time=+2h3m5s12ms ago; duration=+3s1ms
            RECORD_AUDIO: allow; time=+45s ago; duration=-1
            COARSE_LOCATION: allow
            READ_CONTACTS: allow; time=+3d1h ago
            WAKE_LOCK: allow; time=+1s ago
        """.trimIndent()
        val u = uk.jj.auditly.data.PowerOps.parseAppOps(out)
        assertEquals(listOf("RECORD_AUDIO", "CAMERA", "READ_CONTACTS"), u.map { it.op })
        assertTrue(u.first().running)
        assertEquals(2 * 3_600_000L + 3 * 60_000 + 5_000 + 12, u[1].msAgo)
        assertTrue(!uk.jj.auditly.data.PowerOps.safe("com.x; rm -rf /"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ReportsTest {
    @Test fun reportsWrite() {
        // The PDF writer uses Android's native PdfDocument, which the test runtime doesn't provide; CSV and JSON are checked here.
        val csv = java.io.ByteArrayOutputStream(); uk.jj.auditly.data.Reports.csv(FakeData.result, FakeData.audit, csv)
        val lines = String(csv.toByteArray()).trim().lines()
        assertEquals(FakeData.result.apps.size + 1, lines.size)
        val json = java.io.ByteArrayOutputStream(); uk.jj.auditly.data.Reports.json(FakeData.result, FakeData.audit, FakeData.special, json)
        assertTrue(org.json.JSONObject(String(json.toByteArray())).getJSONArray("apps").length() == FakeData.result.apps.size)
    }
}
