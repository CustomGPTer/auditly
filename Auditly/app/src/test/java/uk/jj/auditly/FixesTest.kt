// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot as Snapshot_
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.auditly.data.*
import uk.jj.auditly.ui.AuditlyRoot
import uk.jj.auditly.ui.Tab
import uk.jj.auditly.ui.components.LocalIcons
import uk.jj.auditly.ui.components.LocalReduceMotion
import uk.jj.auditly.ui.screens.FixWizardScreen
import uk.jj.auditly.ui.screens.shareManifest
import uk.jj.auditly.ui.theme.AuditlyTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class FixesTest {
    private val user = FakeData.result.apps.first { it.isUser }
    private fun app(pkg: String = "x.y", vararg on: String) = user.copy(packageName = pkg, label = "Notes", requested = on.map { PermUse("android.permission.$it", true) },
        targetSdk = 36, debuggable = false, cleartextAllowed = false, source = InstallSource.PLAY, hasLauncher = true, debugSigned = false, signer = pkg)

    @Test fun helperCodeIsNotATracker() {
        assertEquals(emptySet<String>(), TrackerCatalog.match(sequenceOf("com.google.firebase.messaging.FirebaseMessaging",
            "com.google.firebase.analytics.connector.AnalyticsConnector", "com.google.android.gms.ads.identifier.AdvertisingIdClient")))
        assertEquals(setOf("firebase_analytics", "admob"), TrackerCatalog.match(sequenceOf("com.google.firebase.analytics.FirebaseAnalytics", "com.google.android.gms.ads.AdView")))
    }

    @Test fun gradeATellsTheTruthAboutTrackers() {
        val a = app(); val r = FakeData.result.copy(apps = listOf(a))
        fun of(t: Set<String>?, complete: Boolean = true) = Auditor.auditApp(r, a, t, SpecialReport(), complete)
        val with = of(setOf("firebase_analytics", "crashlytics"))
        assertEquals(Grade.A, with.grade)
        assertTrue(with.summary, "has 2 known trackers" in with.summary)
        assertTrue("no known tracking code" in of(emptySet()).summary)
        assertFalse("tracking" in of(null).summary)
        assertEquals(TrackerCheck.UNREADABLE, of(null).trackerCheck)
        assertEquals(TrackerCheck.PENDING, of(null, complete = false).trackerCheck)
        val built = Auditor.auditApp(r, a.copy(isSystem = true), null, SpecialReport(), true)
        assertEquals(TrackerCheck.BUILT_IN, built.trackerCheck)
    }

    @Test fun unreadableCodeIsNotClean() = runBlocking<Unit> {
        assertNull(DexTrackerScanner().trackers(app().copy(sourceDir = "/no/such.apk", splitDirs = emptyList())))
        assertNull(DexTrackerScanner().trackers(app().copy(sourceDir = null, splitDirs = emptyList())))
    }

    @Test fun trackersOnlyChangeWithAnUpdate() {
        val def: (String) -> PermDef = { FakeData.result.permDef(it) }
        fun snap(t: Set<String>?, code: Long, rules: Int = TrackerCatalog.RULES) =
            Snapshot(code, mapOf("x" to AppSnap("X", "1.$code", code, code, "a", emptySet(), emptySet(), t, true, InstallSource.PLAY)), rules)
        fun kinds(o: Snapshot, n: Snapshot) = Snapshots.diff(o, n, def).map { it.type }
        assertEquals(emptyList<ChangeType>(), kinds(snap(setOf("admob"), 1), snap(emptySet(), 1)))
        assertTrue(ChangeType.TRACKER_REMOVED in kinds(snap(setOf("admob"), 1), snap(emptySet(), 2)))
        // The list itself changed with this version of Auditly: that isn't news about the app.
        assertEquals(listOf(ChangeType.UPDATED), kinds(snap(setOf("admob"), 1, rules = 1), snap(emptySet(), 2)))
        // Unreadable this time: what was known before is kept.
        val a = app("x"); val r = FakeData.result.copy(apps = listOf(a))
        assertEquals(setOf("admob"), Snapshots.of(r, emptyMap(), snap(setOf("admob"), 1)).apps.getValue("x").trackers)
        assertEquals(1, Snapshots.fromJson("""{"at":1,"apps":{}}""".toByteArray())!!.trackerRules)
    }

    @Test fun torusAppsIsAStore() {
        assertEquals(InstallSource.OTHER_STORE, DeviceScanner.classify(false, "uk.jj.torusapps"))
        assertEquals(InstallSource.SIDELOADED, DeviceScanner.classify(false, "com.google.android.packageinstaller"))
    }

    @Test fun theKeyboardInUseIsNotAThingToFix() {
        val a = app("k.b"); val b = app("k.c"); val r = FakeData.result.copy(apps = listOf(a, b))
        val sp = SpecialReport(keyboardsOn = listOf("k.b", "k.c"), defaultKeyboard = "k.b")
        assertEquals(listOf("k.c"), Auditor.fixes(r, Auditor.audit(r, emptyMap(), true, sp, null)).map { it.pkg })
        assertEquals(emptyList<SpecialPower>(), sp.copy(defaultKeyboard = null).powersOf("k.b"))
    }

    @Test fun lockFollowsTheTimeChosen() {
        var now = 1000L
        val k = LockKeeper { now }
        assertNull(k.locked)
        k.opened(on = true, afterMinutes = 5); assertEquals(true, k.locked)
        k.unlocked(); assertEquals(false, k.locked)
        // Turned or folded: the screen is rebuilt, but nobody left.
        k.left(turning = true); k.opened(true, 0); assertEquals(false, k.locked)
        k.left(false); now += 60_000; k.opened(true, 5); assertEquals("one minute away", false, k.locked)
        k.left(false); now += 300_000; k.opened(true, 5); assertEquals("five minutes away", true, k.locked)
        k.opened(true, 5); assertEquals("still locked until unlocked", true, k.locked)
        k.unlocked(); k.left(false); k.opened(true, 0); assertEquals("every time", true, k.locked)
        k.opened(on = false, afterMinutes = 0); assertEquals(false, k.locked)
    }

    @Test fun listsCatchUpAfterAnUninstall() = runBlocking<Unit> {
        var apps = listOf(app("a.a"), app("b.b", "CAMERA"))
        var stamp = 1L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val m = AuditlyModel({ _ -> FakeData.result.copy(apps = apps, scannedAt = stamp++) }, FakeData.details,
            MemorySettings(UiSettings(onboarded = true, watcherOn = true)), LetterIcons(), scope, { emptySet() })
        m.rescan(); waitFor { m.scan.value.result?.apps?.size == 2 && m.events.value.isNotEmpty() }
        apps = apps.take(1); m.appsChanged()
        waitFor { m.scan.value.result?.apps?.size == 1 && m.fresh.value.any { it.type == ChangeType.UNINSTALLED } }
        // A second look that finds nothing new doesn't wipe the list of what changed.
        m.appsChanged(); delay(200)
        assertTrue(m.fresh.value.any { it.type == ChangeType.UNINSTALLED })
        assertNull(m.audit.value!!["b.b"])
    }

    @Test fun aChangeDuringALongScanIsNotLost() = runBlocking<Unit> {
        var apps = (1..40).map { app("p.a$it") }
        var stamp = 1L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val m = AuditlyModel({ _ -> FakeData.result.copy(apps = apps, scannedAt = stamp++) }, FakeData.details,
            MemorySettings(UiSettings(onboarded = true)), LetterIcons(), scope, { Thread.sleep(30); emptySet() })
        m.rescan(); waitFor { m.scan.value.result != null }
        apps = apps.drop(1); m.rescan()
        waitFor { m.scan.value.result!!.apps.size == 39 && m.trackerProgress.value == null && m.audit.value?.phone?.trackersComplete == true }
        assertEquals(39, m.trackers.value.size)
    }

    private suspend fun waitFor(ok: () -> Boolean) { repeat(300) { if (ok()) return; delay(20) }; throw AssertionError("never happened") }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi", application = android.app.Application::class)
class FixesScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val set = UiSettings(onboarded = true, openingAnimation = false, watcherAsked = true)
    private fun model(s: UiSettings = set) = FakeData.model(s, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    @Test fun lockedShowsNothingAndComesBackToTheSamePage() {
        var locked by mutableStateOf<Boolean?>(false)
        val m = model()
        rule.mainClock.autoAdvance = false
        rule.setContent { AuditlyRoot(m, skipIntro = true, locked = locked) }
        rule.mainClock.advanceTimeBy(1500); rule.onNodeWithText("Tools").performClick(); rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("Tracker scanner").performClick(); rule.mainClock.advanceTimeBy(1500)
        rule.onAllNodes(hasText("known trackers", substring = true)).assertCountEquals(1)
        locked = true; Snapshot_.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1000)
        rule.onAllNodesWithText("Auditly is locked").assertCountEquals(1)
        rule.onAllNodes(hasText("known trackers", substring = true)).assertCountEquals(0)
        locked = false; Snapshot_.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1500)
        rule.onAllNodes(hasText("known trackers", substring = true)).assertCountEquals(1)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.mainClock.advanceTimeBy(1500)
        rule.onAllNodesWithText("Special access audit").assertCountEquals(1)
    }

    /** Settings take a moment to save on a real phone; the welcome must not come back while they do. */
    @Test fun welcomeFinishesInOneTap() {
        val slow = object : SettingsStore {
            val inner = MemorySettings(UiSettings(openingAnimation = false))
            override val flow: Flow<UiSettings> = inner.flow
            override suspend fun update(change: (UiSettings) -> UiSettings) { delay(120); inner.update(change) }
            override suspend fun wipe() = inner.wipe()
        }
        val m = AuditlyModel(FakeData.source, FakeData.details, slow, LetterIcons(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), FakeData.trackerSource)
        rule.mainClock.autoAdvance = false
        // Opened from the widget: the welcome screens still come first.
        rule.setContent { AuditlyRoot(m, skipIntro = true) }
        rule.mainClock.advanceTimeBy(1000); rule.onAllNodesWithText("Your private app audit").assertCountEquals(1)
        rule.onNodeWithText("Skip").performClick()
        repeat(30) { rule.mainClock.advanceTimeBy(100); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)) }
        rule.onAllNodesWithText("Your private app audit").assertCountEquals(0)
        rule.onAllNodesWithText("Timeline").assertCountEquals(1)
    }

    @Test fun widgetOpensTheTimeline() {
        var tab by mutableStateOf<Tab?>(null)
        val m = model()
        rule.mainClock.autoAdvance = false
        rule.setContent { AuditlyRoot(m, skipIntro = true, openTab = tab, onOpened = { tab = null }) }
        rule.mainClock.advanceTimeBy(1500); tab = Tab.TIMELINE; rule.mainClock.advanceTimeBy(2000)
        assertNull(tab)
        assertTrue(rule.onAllNodesWithText("Timeline").fetchSemanticsNodes().size >= 2) // the title as well as the tab
    }

    @Test fun skippingIsNotFixing() {
        var items by mutableStateOf(Auditor.fixes(FakeData.result, FakeData.audit))
        val n = items.size
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalIcons provides LetterIcons(), LocalReduceMotion provides true) { AuditlyTheme(set) {
            FixWizardScreen(items, 50, 50, PowerState.OFF, { _, _ -> }, {}, {}, {}, {}) } } }
        repeat(3) { rule.onAllNodesWithText("Skip")[0].performClick(); rule.mainClock.advanceTimeBy(1500) }
        rule.onAllNodesWithText("${n - 3} left · 0 fixed or kept · 3 skipped").assertCountEquals(1)
        items = items.drop(4); rule.mainClock.advanceTimeBy(1500) // the three skipped ones and one more are gone
        rule.onAllNodesWithText("${n - 4} left · 4 fixed or kept").assertCountEquals(1)
    }

    @Test fun longManifestsAreSharedAsAFile() = runBlocking<Unit> {
        val ctx = rule.activity
        assertEquals("text/plain", shareManifest(ctx, "a.b", "<manifest/>").type)
        val i = shareManifest(ctx, "a.b", "x".repeat(700_000))
        assertNull(i.getStringExtra(Intent.EXTRA_TEXT))
        @Suppress("DEPRECATION") val uri = i.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertEquals(700_000, ctx.contentResolver.openInputStream(uri!!)!!.use { it.readBytes().size })
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun manyChangesAreAllMentionedRiskiestFirst() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(ctx).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val ev = (1..10).map { ChangeEvent(1, ChangeType.ACCESS_ON, "p$it", "App $it", listOf("android.permission.CAMERA"), risky = it >= 9) }
        val n = AlertNotifier(ctx); val def: (String) -> PermDef = { FakeData.result.permDef(it) }
        n.notify(ev, AlertMode.ALL, def)
        val nm = shadowOf(ctx.getSystemService(NotificationManager::class.java))
        val titles = nm.allNotifications.map { it.extras.getCharSequence("android.title").toString() }
        assertEquals(6, titles.size)
        assertTrue(titles.toString(), "App 9: check this change" in titles && "App 10: check this change" in titles && "5 more apps changed" in titles)
        // Another change to the same app replaces its alert instead of adding one.
        n.notify(listOf(ev[9].copy(type = ChangeType.ACCESS_OFF)), AlertMode.ALL, def)
        assertEquals(6, nm.allNotifications.size)
    }

    @Test fun aFrozenAppIsNotHiding() = runBlocking<Unit> {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pm = shadowOf(ctx.packageManager)
        fun install(pkg: String, icon: Boolean) {
            pm.installPackage(android.content.pm.PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply { packageName = pkg; flags = 0; targetSdkVersion = 36; enabled = true; sourceDir = "/none" }
            })
            pm.addActivityIfNotPresent(android.content.ComponentName(pkg, "$pkg.Main"))
            pm.addIntentFilterForActivity(android.content.ComponentName(pkg, "$pkg.Main"), android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
            if (!icon) ctx.packageManager.setComponentEnabledSetting(android.content.ComponentName(pkg, "$pkg.Main"), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            ctx.packageManager.setApplicationEnabledSetting(pkg, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER, 0)
        }
        install("f.frozen", icon = true); install("f.hider", icon = false)
        val r = DeviceScanner(ctx).scan { _, _ -> }
        assertTrue(r.byPackage.getValue("f.frozen").hasLauncher)
        assertFalse(r.byPackage.getValue("f.hider").hasLauncher)
    }
}
