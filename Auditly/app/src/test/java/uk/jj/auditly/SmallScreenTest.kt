// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.activity.ComponentActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.auditly.data.LetterIcons
import uk.jj.auditly.data.Auditor
import uk.jj.auditly.data.ScanState
import uk.jj.auditly.data.ThemeMode
import uk.jj.auditly.data.UiSettings
import uk.jj.auditly.ui.AuditlyRoot
import uk.jj.auditly.ui.Tab
import uk.jj.auditly.ui.components.LocalIcons
import uk.jj.auditly.ui.components.LocalReduceMotion
import uk.jj.auditly.ui.screens.*
import uk.jj.auditly.ui.theme.AuditlyTheme
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", application = android.app.Application::class)
class SmallScreenTest {
    init { org.robolectric.RuntimeEnvironment.setFontScale(1.3f) }
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File(System.getProperty("auditly.shots") ?: "build/shots").apply { mkdirs() }
    private val dark = UiSettings(onboarded = true, openingAnimation = false, watcherAsked = true, watcherOn = true)
    private val darkNew = UiSettings(onboarded = true, openingAnimation = false)
    private val light = dark.copy(theme = ThemeMode.LIGHT)

    private fun shoot(name: String, advanceMs: Long = 2500) {
        rule.mainClock.advanceTimeBy(advanceMs)
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(outDir, "small_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun root(settings: UiSettings, tab: Tab) {
        rule.mainClock.autoAdvance = false
        val model = FakeData.model(settings, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
        rule.setContent { AuditlyRoot(model, startTab = tab, skipIntro = true) }
    }

    private fun screen(settings: UiSettings, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalIcons provides LetterIcons(), LocalReduceMotion provides false) {
                AuditlyTheme(settings) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
            }
        }
    }

    private val ready = ScanState(result = FakeData.result, done = FakeData.apps.size, total = FakeData.apps.size)

    @Test fun opening1() { screen(dark) { OpeningScreen(ScanState(done = 214, total = 611), FakeData.apps.map { it.packageName }, {}, frozenProgress = 0.30f) }; shoot("01_opening_a", 300) }
    @Test fun opening2() { screen(dark) { OpeningScreen(ScanState(done = 488, total = 611), FakeData.apps.map { it.packageName }, {}, frozenProgress = 0.62f) }; shoot("02_opening_b", 300) }
    @Test fun opening3() { screen(dark) { OpeningScreen(ready.copy(), FakeData.apps.map { it.packageName }, {}, frozenProgress = 0.86f, score = FakeData.audit.phone.score) }; shoot("03_opening_c", 300) }
    @Test fun onboarding() { screen(dark) { OnboardingScreen {} }; shoot("04_onboarding") }
    @Test fun home() { root(dark, Tab.HOME); shoot("10_home") }
    @Test fun apps() { root(dark, Tab.APPS); shoot("11_apps") }
    @Test fun perms() { screen(dark) { PermissionsScreen(ready, Scope.USER, {}, initialExpanded = setOf("LOCATION")) }; shoot("12_permissions") }
    @Test fun appDetail() { screen(dark) { AppDetailScreen(FakeData.result, "com.pulse.social", FakeData.details, {}, {}, audit = FakeData.audit["com.pulse.social"]) }; shoot("13_app_detail") }
    @Test fun appTrackers() {
        screen(dark) { AppDetailScreen(FakeData.result, "com.chatterbox.app", FakeData.details, {}, {}, audit = FakeData.audit["com.chatterbox.app"]) }
        rule.mainClock.advanceTimeBy(800); rule.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.2f) }; rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Trackers").performClick(); shoot("23_app_trackers")
    }
    @Test fun monitoring() { screen(dark) { AppDetailScreen(FakeData.result, "com.syncsvc.helper", FakeData.details, {}, {}, audit = FakeData.audit["com.syncsvc.helper"]) }; shoot("27_monitoring_app") }
    @Test fun timeline() { screen(dark) { TimelineScreen(FakeData.events, FakeData.result, dark.copy(watcherOn = true, watcherAsked = true), {}, {}, now = FakeData.NOW_MS) }; shoot("24_timeline") }
    @Test fun special() { screen(dark) { SpecialAccessScreen(FakeData.result, FakeData.special, FakeData.audit, {}, {}, {}) }; shoot("25_special_access") }
    @Test fun trackersOverview() { screen(dark) { TrackersScreen(FakeData.result, FakeData.audit, null, {}, {}) }; shoot("26_trackers") }
    @Test fun fixWizard() {
        val items = Auditor.fixes(FakeData.result, FakeData.audit)
        screen(dark) { FixWizardScreen(items, FakeData.audit.phone.score, FakeData.audit.phone.score, uk.jj.auditly.data.PowerState.OFF, { _, _ -> }, {}, {}, {}, {}) }
        shoot("30_fix_wizard")
    }
    @Test fun fixWizardDone() { screen(dark) { FixWizardScreen(emptyList(), 86, 58, uk.jj.auditly.data.PowerState.READY, { _, _ -> }, {}, {}, {}, {}) }; shoot("31_fix_done", 2600) }
    @Test fun compare() { screen(dark) { CompareScreen(FakeData.result, FakeData.audit, {}, {}) }; shoot("32_compare") }
    @Test fun unused() { screen(dark) { UnusedScreen(FakeData.result, FakeData.audit, FakeData.usage, {}, {}) }; shoot("33_unused") }
    @Test fun reports() { screen(dark) { ReportsScreen(FakeData.result, FakeData.audit, FakeData.special, {}) }; shoot("34_reports") }
    @Test fun power() { screen(dark) { PowerScreen(uk.jj.auditly.data.PowerState.READY, true, {}, {}, {}, {}) }; shoot("35_power") }
    @Test fun lock() { screen(dark) { LockScreen {} }; shoot("36_lock") }
    @Test fun toolsAll() { root(dark, Tab.TOOLS); shoot("19_tools") }
    @Test fun settingsFull() { screen(dark) { SettingsScreen(dark.copy(lockOn = true), {}, {}, {}) }; shoot("18_settings") }
    @Test fun homeTall() { root(darkNew, Tab.HOME); shoot("10b_home_offer") }
    @Test fun appDetailExpanded() {
        screen(dark) { AppDetailScreen(FakeData.result, "com.supertorch.flashlight", FakeData.details, {}, {}, openPermission = "android.permission.READ_CONTACTS", audit = FakeData.audit["com.supertorch.flashlight"]) }
        shoot("14_app_detail_explained")
    }
    @Test fun appDetails() {
        screen(dark) { AppDetailScreen(FakeData.result, "uk.jj.shiftwise", FakeData.details, {}, {}) }
        rule.mainClock.advanceTimeBy(800); rule.onNodeWithText("Details").performClick(); shoot("15_app_details_tab")
    }
    @Test fun appManifest() {
        screen(dark) { AppDetailScreen(FakeData.result, "uk.jj.parkwise", FakeData.details, {}, {}) }
        rule.mainClock.advanceTimeBy(800); rule.onNodeWithText("Manifest").performClick(); shoot("16_app_manifest")
    }
    @Test fun permDetail() { screen(dark) { PermissionDetailScreen(FakeData.result, "android.permission.ACCESS_FINE_LOCATION", Scope.USER, {}, {}) }; shoot("17_permission_detail") }
    @Test fun homeLight() { root(light, Tab.HOME); shoot("20_light_home") }
    @Test fun appsLight() { root(light, Tab.APPS); shoot("21_light_apps") }
    @Test fun permDetailLight() { screen(light) { PermissionDetailScreen(FakeData.result, "android.permission.SYSTEM_ALERT_WINDOW", Scope.ALL, {}, {}) }; shoot("22_light_permission") }
}
