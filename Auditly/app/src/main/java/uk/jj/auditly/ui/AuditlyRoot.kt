// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import uk.jj.auditly.data.AuditlyModel
import uk.jj.auditly.data.UiSettings
import uk.jj.auditly.ui.components.LocalIcons
import uk.jj.auditly.ui.components.LocalReduceMotion
import uk.jj.auditly.ui.components.rememberReduceMotion
import uk.jj.auditly.ui.screens.*
import uk.jj.auditly.ui.theme.AuditlyTheme

private enum class Phase { OPENING, ONBOARDING, MAIN }

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Rounded.Shield),
    APPS("apps", "Apps", Icons.Rounded.Apps),
    PERMS("perms", "Permissions", Icons.Rounded.Key),
    TIMELINE("timeline", "Timeline", Icons.Rounded.Timeline),
    TOOLS("tools", "Tools", Icons.Rounded.Handyman),
}

@Composable
fun AuditlyRoot(model: AuditlyModel, startTab: Tab = Tab.HOME, skipIntro: Boolean = false, locked: Boolean? = false, onUnlock: () -> Unit = {}, canLock: () -> Boolean = { true },
                openTab: Tab? = null, onOpened: () -> Unit = {}) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val scan by model.scan.collectAsStateWithLifecycle()
    val auditNow by model.audit.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (model.scan.value.result == null) model.rescan() }
    val s = settings.takeIf { locked != null } ?: run { Box(Modifier.fillMaxSize().background(Color(0xFF04070E))); return }
    val reduce = rememberReduceMotion()
    var phase by rememberSaveable {
        mutableStateOf(
            when {
                skipIntro && s.onboarded -> Phase.MAIN
                s.openingAnimation && !reduce -> Phase.OPENING
                !s.onboarded -> Phase.ONBOARDING
                else -> Phase.MAIN
            }
        )
    }
    if (phase == Phase.MAIN && !s.onboarded) phase = Phase.ONBOARDING
    if (phase == Phase.ONBOARDING && s.onboarded) phase = Phase.MAIN
    val ctx = LocalContext.current
    val launcherApps by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .map { it.activityInfo.applicationInfo }
                    .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != ctx.packageName }
                    .map { it.packageName }.distinct().shuffled().take(10)
            }.getOrDefault(emptyList())
        }
    }

    CompositionLocalProvider(LocalIcons provides model.icons, LocalReduceMotion provides reduce) {
        AuditlyTheme(s, forceDarkBars = phase == Phase.OPENING) {
            // Locked means nothing of Auditly is on screen at all, so nothing can be tapped, read out or gone back to.
            // What was open is kept and comes back afterwards.
            val kept = rememberSaveableStateHolder()
            if (locked == true) { LockScreen(onUnlock); return@AuditlyTheme }
            kept.SaveableStateProvider("auditly") { AnimatedContent(phase, transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(350)) }, label = "phase") { p ->
                when (p) {
                    Phase.OPENING -> OpeningScreen(scan, launcherApps, score = auditNow?.phone?.score, onDone = { phase = if (s.onboarded) Phase.MAIN else Phase.ONBOARDING })
                    Phase.ONBOARDING -> OnboardingScreen(onFinish = { model.updateSettings { it.copy(onboarded = true) } })
                    Phase.MAIN -> MainShell(model, s, startTab, canLock, openTab, onOpened)
                }
            } }
        }
    }
}

@Composable
private fun MainShell(model: AuditlyModel, s: UiSettings, startTab: Tab, canLock: () -> Boolean, openTab: Tab?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    val scan by model.scan.collectAsStateWithLifecycle()
    val audit by model.audit.collectAsStateWithLifecycle()
    val trackers by model.trackers.collectAsStateWithLifecycle()
    val progress by model.trackerProgress.collectAsStateWithLifecycle()
    val special by model.special.collectAsStateWithLifecycle()
    val events by model.events.collectAsStateWithLifecycle()
    val fresh by model.fresh.collectAsStateWithLifecycle()
    val powerState by model.power.state.collectAsStateWithLifecycle()
    val uiScope = androidx.compose.runtime.rememberCoroutineScope()
    val ctx = LocalContext.current
    var wizardStart by rememberSaveable { mutableStateOf<Int?>(null) }
    val powerActions = remember(powerState) {
        PowerActions(
            ready = powerState == uk.jj.auditly.data.PowerState.READY,
            recent = { model.power.recentUse(it) },
            switchOff = { pkg, perm -> uiScope.launch {
                val ok = model.power.switchOff(pkg, perm)
                android.widget.Toast.makeText(ctx, if (ok) "Switched off" else "Couldn't switch it off", android.widget.Toast.LENGTH_SHORT).show()
                if (ok) model.rescan(keepFresh = true)
            } },
            freeze = { pkg, f -> uiScope.launch {
                val ok = model.power.freeze(pkg, f)
                android.widget.Toast.makeText(ctx, if (!ok) "Couldn't change it" else if (f) "Frozen" else "Unfrozen", android.widget.Toast.LENGTH_SHORT).show()
                if (ok) model.rescan(keepFresh = true)
            } },
        )
    }
    val defaultScope = if (s.showSystemApps) Scope.ALL else Scope.USER
    var appsFilter by remember(defaultScope) { mutableStateOf(AppsFilter(scope = defaultScope)) }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = Tab.entries.any { it.route == route } || route == null
    val haptic = LocalHapticFeedback.current

    fun openApp(pkg: String) = nav.navigate("app/${Uri.encode(pkg)}")
    fun openPerm(name: String) = nav.navigate("perm/${Uri.encode(name)}")
    fun goTab(t: Tab) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        nav.navigate(t.route) { popUpTo(startTab.route) { saveState = true }; launchSingleTop = true; restoreState = true }
    }

    LaunchedEffect(openTab, entry != null) {
        if (openTab == null || entry == null) return@LaunchedEffect
        if (route != openTab.route) nav.navigate(openTab.route) { popUpTo(startTab.route) { saveState = false }; launchSingleTop = true }
        onOpened()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(onTab, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                // One size for all five labels, small enough for the longest to fit its fifth of the bar.
                val slot = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 32.dp) / 5
                val labelSize = with(androidx.compose.ui.platform.LocalDensity.current) { minOf(MaterialTheme.typography.labelSmall.fontSize.toDp(), slot / 6f).toSp() }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route || (route == null && t == startTab),
                            onClick = { goTab(t) },
                            icon = { Icon(t.icon, null) },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = labelSize, letterSpacing = 0.sp), maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            )
                        )
                    }
                }
            }
        }
    ) { inner ->
        NavHost(
            nav, startDestination = startTab.route,
            modifier = Modifier.padding(inner).then(if (onTab) Modifier else Modifier.navigationBarsPadding()),
            enterTransition = { fadeIn(tween(260)) + slideInHorizontally(tween(320)) { it / 12 } },
            exitTransition = { fadeOut(tween(200)) },
            popEnterTransition = { fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.97f) },
            popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(260)) { it / 12 } },
        ) {
            composable(Tab.HOME.route) {
                HomeScreen(scan, audit, progress, s, fresh, defaultScope,
                    onOpenApps = { f -> appsFilter = f; goTab(Tab.APPS) },
                    onOpenPermission = ::openPerm,
                    onOpenApp = ::openApp,
                    onRescan = { model.rescan() },
                    onSettings = { nav.navigate("settings") },
                    onTimeline = { goTab(Tab.TIMELINE) },
                    onSpecial = { nav.navigate("special") },
                    onWatcher = { on -> if (on) model.setWatcher(true) else model.dismissWatcherOffer() })
            }
            composable(Tab.APPS.route) { AppsScreen(scan, audit, trackers, appsFilter, { appsFilter = it }, ::openApp) }
            composable(Tab.PERMS.route) { PermissionsScreen(scan, defaultScope, ::openPerm) }
            composable(Tab.TIMELINE.route) { TimelineScreen(events, scan.result, s, model::setWatcher, ::openApp) }
            composable(Tab.TOOLS.route) {
                ToolsScreen({ nav.navigate("special") }, { nav.navigate("trackers") }, { nav.navigate("fix") }, { nav.navigate("compare") }, { nav.navigate("unused") },
                    { nav.navigate("reports") }, { nav.navigate("power") }, fixCount = audit?.let { model.fixList(s.keptIssues).size }, powerLabel = if (s.powerOn) powerState.title else null)
            }
            composable("fix") {
                LaunchedEffect(Unit) { if (wizardStart == null) wizardStart = audit?.phone?.score }
                val items = remember(audit, s.keptIssues) { model.fixList(s.keptIssues) }
                FixWizardScreen(items, audit?.phone?.score, wizardStart, powerState,
                    onSwitchOff = { item, done -> uiScope.launch { done(model.power.switchOff(item.pkg, item.reason.permission ?: "")) } },
                    onKeep = { model.keepIssue(it.key) }, onRescan = { model.rescan(keepFresh = true) }, onOpenApp = ::openApp, onBack = { wizardStart = null; nav.popBackStack() })
            }
            composable("compare") { scan.result?.let { CompareScreen(it, audit, { nav.popBackStack() }, ::openApp) } }
            composable("unused") { scan.result?.let { UnusedScreen(it, audit, model.usage, { nav.popBackStack() }, ::openApp) } }
            composable("reports") { scan.result?.let { ReportsScreen(it, audit, special, { nav.popBackStack() }) } }
            composable("power") { PowerScreen(powerState, s.powerOn, model::setPower, { model.power.connect() }, { model.power.refresh(s.powerOn) }, { nav.popBackStack() }) }
            composable("special") { scan.result?.let { SpecialAccessScreen(it, special, audit, { nav.popBackStack() }, ::openApp, ::openPerm) } }
            composable("trackers") { scan.result?.let { TrackersScreen(it, audit, progress, { nav.popBackStack() }, ::openApp) } }
            composable("app/{pkg}", listOf(navArgument("pkg") { type = NavType.StringType })) { e ->
                val pkg = Uri.decode(e.arguments?.getString("pkg").orEmpty())
                scan.result?.let { AppDetailScreen(it, pkg, model.details, { nav.popBackStack() }, ::openPerm, audit = audit?.get(pkg), power = powerActions) }
            }
            composable("perm/{name}", listOf(navArgument("name") { type = NavType.StringType })) { e ->
                val name = Uri.decode(e.arguments?.getString("name").orEmpty())
                scan.result?.let { PermissionDetailScreen(it, name, defaultScope, { nav.popBackStack() }, ::openApp) }
            }
            composable("settings") {
                SettingsScreen(s, model::updateSettings, model::wipe, { nav.popBackStack() }, model::setWatcher, model::clearTimeline,
                    onPower = { nav.navigate("power") }, onResetKept = model::resetKept, canLock = canLock)
            }
        }
    }
}
