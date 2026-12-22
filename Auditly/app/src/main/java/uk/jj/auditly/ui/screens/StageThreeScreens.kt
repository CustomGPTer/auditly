// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import uk.jj.auditly.data.AppAudit
import uk.jj.auditly.data.AppEntry
import uk.jj.auditly.data.AuditResult
import uk.jj.auditly.data.FixItem
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.PowerState
import uk.jj.auditly.data.Protection
import uk.jj.auditly.data.Reports
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.data.Severity
import uk.jj.auditly.data.SpecialPower
import uk.jj.auditly.data.SpecialReport
import uk.jj.auditly.data.UsageSource
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The Android settings page where a person can switch off this access themselves. */
fun settingsIntentFor(pkg: String, permission: String?, power: SpecialPower?): Intent {
    val uri = Uri.parse("package:$pkg")
    return when {
        power == SpecialPower.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        power == SpecialPower.NOTIFICATIONS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        power == SpecialPower.DEVICE_ADMIN -> Intent(Settings.ACTION_SECURITY_SETTINGS)
        power == SpecialPower.KEYBOARD || power == SpecialPower.DEFAULT_KEYBOARD -> Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
        permission == "android.permission.SYSTEM_ALERT_WINDOW" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri)
        permission == "android.permission.REQUEST_INSTALL_PACKAGES" -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, uri)
        permission == "android.permission.MANAGE_EXTERNAL_STORAGE" && Build.VERSION.SDK_INT >= 30 -> Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, uri)
        permission == "android.permission.WRITE_SETTINGS" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, uri)
        permission == "android.permission.PACKAGE_USAGE_STATS" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        permission == "android.permission.SCHEDULE_EXACT_ALARM" && Build.VERSION.SDK_INT >= 31 -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri)
        else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
    }
}

fun Context.openSafely(i: Intent) {
    runCatching { startActivity(i) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
}

// ------------------------------------------------------------------------------------ Fix it wizard

@Composable
fun FixWizardScreen(
    items: List<FixItem>,
    score: Int?,
    startScore: Int?,
    power: PowerState,
    onSwitchOff: (FixItem, (Boolean) -> Unit) -> Unit,
    onKeep: (FixItem) -> Unit,
    onRescan: () -> Unit,
    onOpenApp: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var skipped by rememberSaveable { mutableStateOf(setOf<String>()) }
    /** Everything that has come up since the wizard was opened. What is no longer listed has been fixed or kept. */
    var seen by rememberSaveable { mutableStateOf(setOf<String>()) }
    var waitingForSettings by remember { mutableStateOf(false) }
    val keys = items.mapTo(HashSet()) { it.key }
    if (!seen.containsAll(keys)) seen = seen + keys
    val queue = items.filter { it.key !in skipped }
    val current = queue.firstOrNull()
    val done = seen.count { it !in keys }
    val later = skipped.count { it in keys }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (waitingForSettings) { waitingForSettings = false; onRescan() } }

    Column(Modifier.fillMaxSize()) {
        TopBar("Fix it", subtitle = if (current != null) "${queue.size} left · $done fixed or kept" + (if (later > 0) " · $later skipped" else "") else if (later > 0) "$done fixed or kept · $later skipped" else "All done", onBack = onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GrowBar(if (seen.isEmpty()) 1f else (seen.size - queue.size) / seen.size.toFloat(), MaterialTheme.colorScheme.primary, Modifier.weight(1f), height = 6.dp)
                Spacer(Modifier.width(12.dp))
                if (score != null) Pill("Score $score", gradeColor(uk.jj.auditly.data.Grade.of(score)))
            }
        }
        AnimatedContent(
            current?.key, transitionSpec = {
                (slideInHorizontally(tween(380)) { it / 3 } + fadeIn(tween(380))) togetherWith (slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut(tween(250)))
            }, label = "fix", modifier = Modifier.weight(1f)
        ) { key ->
            val item = items.firstOrNull { it.key == key }
            if (item == null) WizardDone(score, startScore, later, onBack, onReset = { skipped = emptySet() })
            else FixCard(item, power,
                onSwitchOff = {
                    val canDirect = power == PowerState.READY && item.reason.permission != null && item.power == null
                    if (canDirect) onSwitchOff(item) { ok ->
                        Toast.makeText(ctx, if (ok) "Switched off for ${item.label}" else "Couldn't switch it off. Opening Android settings.", Toast.LENGTH_SHORT).show()
                        if (ok) onRescan() else { waitingForSettings = true; ctx.openSafely(settingsIntentFor(item.pkg, item.reason.permission, item.power)) }
                    } else { waitingForSettings = true; ctx.openSafely(settingsIntentFor(item.pkg, item.reason.permission, item.power)) }
                },
                onKeep = { onKeep(item) },
                onSkip = { skipped = skipped + item.key },
                onUninstall = { waitingForSettings = true; ctx.openSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:${item.pkg}"))) },
                onOpenApp = { onOpenApp(item.pkg) })
        }
    }
}

@Composable
private fun FixCard(item: FixItem, power: PowerState, onSwitchOff: () -> Unit, onKeep: () -> Unit, onSkip: () -> Unit, onUninstall: () -> Unit, onOpenApp: () -> Unit) {
    val c = when (item.reason.severity) { Severity.HIGH -> Auditly.colors.danger; Severity.MEDIUM -> Auditly.colors.warning; Severity.LOW -> MaterialTheme.colorScheme.secondary }
    val direct = power == PowerState.READY && item.reason.permission != null && item.power == null
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        val small = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700
        RadarPulse(Modifier.size(if (small) 104.dp else 170.dp)) { AppIcon(item.pkg, if (small) 54.dp else 72.dp, Modifier.clickable(onClick = onOpenApp)) }
        Text(item.label, style = MaterialTheme.typography.titleMedium, color = Auditly.colors.muted)
        Spacer(Modifier.height(6.dp))
        Text(item.reason.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(when (item.reason.severity) { Severity.HIGH -> "High risk"; Severity.MEDIUM -> "Worth fixing"; Severity.LOW -> "Minor" }, c)
            Pill("Costs ${item.reason.points} points", Auditly.colors.muted)
        }
        Spacer(Modifier.height(14.dp))
        Text(item.reason.detail, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = Auditly.colors.muted)
      }
        Spacer(Modifier.height(12.dp))
        Button(onSwitchOff, Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(50)) {
            Icon(if (direct) Icons.Rounded.Bolt else Icons.AutoMirrored.Rounded.OpenInNew, null)
            Spacer(Modifier.width(8.dp))
            FitText(if (direct) "Switch it off now" else "Switch off in Android settings", MaterialTheme.typography.labelLarge, androidx.compose.material3.LocalContentColor.current)
        }
        if (!direct) Text("Auditly opens the right page. Come back here when you're done and it will check.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onKeep, Modifier.weight(1f), shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 8.dp)) { FitText("Keep it", MaterialTheme.typography.labelLarge, androidx.compose.material3.LocalContentColor.current) }
            OutlinedButton(onSkip, Modifier.weight(1f), shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 8.dp)) { FitText("Skip", MaterialTheme.typography.labelLarge, androidx.compose.material3.LocalContentColor.current) }
            OutlinedButton(onUninstall, Modifier.weight(1f), shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 8.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Auditly.colors.danger)) { FitText("Uninstall", MaterialTheme.typography.labelLarge, androidx.compose.material3.LocalContentColor.current) }
        }
    }
}

@Composable
private fun WizardDone(score: Int?, startScore: Int?, skipped: Int, onBack: () -> Unit, onReset: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        RadarPulse(Modifier.size(230.dp)) { ScoreRing(score, 150.dp, 12.dp) }
        Spacer(Modifier.height(12.dp))
        Text(if (skipped > 0) "Nearly there" else "All done", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        val gain = if (score != null && startScore != null) score - startScore else 0
        Text(
            buildString {
                append(if (gain > 0) "Your privacy score went up by $gain points. " else "")
                append(if (skipped > 0) "You skipped $skipped for now." else "Nothing left that Auditly would change.")
            }, style = MaterialTheme.typography.bodyLarge, color = Auditly.colors.muted, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        if (skipped > 0) OutlinedButton(onReset, shape = RoundedCornerShape(50)) { Text("Go through skipped ones") }
        Spacer(Modifier.height(8.dp))
        Button(onBack, shape = RoundedCornerShape(50)) { Text("Finish") }
    }
}

// ------------------------------------------------------------------------------------ Compare

@Composable
fun CompareScreen(r: ScanResult, audit: AuditResult?, onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    var left by rememberSaveable { mutableStateOf<String?>(null) }
    var right by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(0) }
    if (left == null && right == null) {
        val worst = r.apps.filter { it.isUser }.sortedBy { audit?.get(it.packageName)?.score ?: 100 }
        LaunchedEffect(Unit) { left = worst.getOrNull(0)?.packageName; right = worst.lastOrNull()?.packageName }
    }
    val a = left?.let { r.byPackage[it] }
    val b = right?.let { r.byPackage[it] }
    Column(Modifier.fillMaxSize()) {
        TopBar("Compare apps", subtitle = "Side by side", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Slot(r, audit, a, Modifier.weight(1f)) { picking = 1 }
                    Slot(r, audit, b, Modifier.weight(1f)) { picking = 2 }
                }
            }
            if (a != null && b != null) {
                val au = audit?.get(a.packageName); val bu = audit?.get(b.packageName)
                item { SectionTitle("At a glance") }
                item {
                    AuditCard(padding = PaddingValues(vertical = 6.dp)) {
                        CompareRow("Privacy score", au?.score?.toString() ?: "—", bu?.score?.toString() ?: "—", better((au?.score ?: 0), (bu?.score ?: 0), higherBetter = true))
                        CompareRow("Sensitive access on", r.sensitiveGranted(a).toString(), r.sensitiveGranted(b).toString(), better(r.sensitiveGranted(a), r.sensitiveGranted(b), false))
                        CompareRow("Trackers", trackerCount(au), trackerCount(bu), if (au?.trackersChecked == true && bu?.trackersChecked == true) better(au.trackers.size, bu.trackers.size, false) else 0)
                        val sa = a.requested.count { it.granted && r.permDef(it.name).protection == Protection.SPECIAL }
                        val sb = b.requested.count { it.granted && r.permDef(it.name).protection == Protection.SPECIAL }
                        CompareRow("Special access", sa.toString(), sb.toString(), better(sa, sb, false))
                        CompareRow("Permissions asked", a.requested.size.toString(), b.requested.size.toString(), better(a.requested.size, b.requested.size, false))
                        CompareRow("Came from", a.source.short, b.source.short, 0)
                        CompareRow("Built for", androidName(a.targetSdk), androidName(b.targetSdk), better(a.targetSdk, b.targetSdk, true))
                        CompareRow("Size", fmtSize(a.sizeBytes), fmtSize(b.sizeBytes), better(a.sizeBytes, b.sizeBytes, false))
                        CompareRow("Last updated", fmtDate(a.lastUpdate), fmtDate(b.lastUpdate), 0)
                    }
                }
                item { SectionTitle("Sensitive access") }
                item {
                    AuditCard(padding = PaddingValues(vertical = 6.dp)) {
                        PermGroup.entries.filter { it.sensitive }.forEach { g ->
                            fun state(x: AppEntry): Int = when {
                                x.requested.any { it.granted && r.permDef(it.name).let { d -> d.group == g && d.protection.userControlled } } -> 2
                                x.requested.any { r.permDef(it.name).let { d -> d.group == g && d.protection.userControlled } } -> 1
                                else -> 0
                            }
                            val la = state(a); val lb = state(b)
                            if (la == 0 && lb == 0) return@forEach
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AccessMark(la) }
                                Row(Modifier.weight(1.4f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(groupIcon(g), null, tint = Auditly.colors.muted, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                                    Text(g.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AccessMark(lb) }
                            }
                        }
                    }
                }
                item { SectionTitle("Trackers") }
                item {
                    AuditCard {
                        Row {
                            TrackerNames(au, Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            TrackerNames(bu, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    if (picking != 0) AppPicker(r, audit, onDismiss = { picking = 0 }) { pkg -> if (picking == 1) left = pkg else right = pkg; picking = 0 }
}

private fun better(a: Int, b: Int, higherBetter: Boolean): Int = better(a.toLong(), b.toLong(), higherBetter)

private fun better(a: Long, b: Long, higherBetter: Boolean): Int = when {
    a == b -> 0
    (a > b) == higherBetter -> -1
    else -> 1
}

private fun trackerCount(a: AppAudit?) = if (a?.trackersChecked == true) a.trackers.size.toString() else "?"

@Composable
private fun TrackerNames(a: AppAudit?, modifier: Modifier) {
    Column(modifier) {
        when {
            a?.trackersChecked != true -> Text("Not checked", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
            a.trackers.isEmpty() -> Text("None found", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.safe)
            else -> a.trackers.forEach { Text("• ${it.name}", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun AccessMark(level: Int) {
    when (level) {
        2 -> Pill("On", Auditly.colors.danger, filled = true)
        1 -> Pill("Asked, off", Auditly.colors.safe)
        else -> Text("—", color = Auditly.colors.muted)
    }
}

@Composable
private fun CompareRow(label: String, a: String, b: String, winner: Int) {
    val good = Auditly.colors.safe
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (winner == -1) FontWeight.ExtraBold else FontWeight.SemiBold), color = if (winner == -1) good else MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, Modifier.weight(1.4f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = Auditly.colors.muted)
        Text(b, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (winner == 1) FontWeight.ExtraBold else FontWeight.SemiBold), color = if (winner == 1) good else MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

@Composable
private fun Slot(r: ScanResult, audit: AuditResult?, a: AppEntry?, modifier: Modifier, onPick: () -> Unit) {
    AuditCard(modifier, onClick = onPick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (a == null) {
                IconBubble(Icons.Rounded.Add, MaterialTheme.colorScheme.primary, 56.dp)
                Spacer(Modifier.height(8.dp)); Text("Choose an app", style = MaterialTheme.typography.titleSmall)
            } else {
                AppIcon(a.packageName, 52.dp)
                Spacer(Modifier.height(6.dp))
                Text(a.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                ScoreRing(audit?.get(a.packageName)?.score, 84.dp, 7.dp)
                Text("Tap to change", style = MaterialTheme.typography.labelSmall, color = Auditly.colors.muted)
            }
        }
    }
}

@Composable
fun AppPicker(r: ScanResult, audit: AuditResult?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
        title = { Text("Choose an app") },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Auditly.colors.chip).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, tint = Auditly.colors.muted); Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Search", color = Auditly.colors.muted)
                        BasicTextField(q, { q = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(8.dp))
                val list = r.apps.filter { it.isUser && (q.isBlank() || it.label.contains(q, true) || it.packageName.contains(q, true)) }.sortedBy { it.label.lowercase() }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(list, key = { it.packageName }) { a ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(a.packageName) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(a.packageName, 36.dp); Spacer(Modifier.width(10.dp))
                            Text(a.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            audit?.get(a.packageName)?.let { GradeBadge(it.grade, 28.dp) }
                        }
                    }
                }
            }
        }
    )
}

// ------------------------------------------------------------------------------------ Unused apps

@Composable
fun UnusedScreen(r: ScanResult, audit: AuditResult?, usage: UsageSource, onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    val ctx = LocalContext.current
    var access by remember { mutableStateOf(usage.hasAccess()) }
    var days by rememberSaveable { mutableStateOf(60) }
    var explain by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = usage.hasAccess() }
    val last by produceState<Map<String, Long>?>(null, access) { value = if (access) usage.lastUsed() else null }
    Column(Modifier.fillMaxSize()) {
        TopBar("Unused apps", subtitle = "Apps you don't open that still hold access", onBack = onBack)
        if (!access) {
            Column(Modifier.padding(16.dp)) {
                AuditCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.HourglassBottom, MaterialTheme.colorScheme.primary, 48.dp); Spacer(Modifier.width(12.dp))
                        Text("Find apps you've stopped using", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("To see when you last opened each app, Auditly needs Android's \"Usage access\". It's optional, it only reads the date each app was last opened, and it never leaves this phone.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Android will open the Usage access page. Find Auditly, switch it on, then come back.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                    Spacer(Modifier.height(14.dp))
                    Button({ explain = true }, shape = RoundedCornerShape(50)) { Text("Allow usage access") }
                }
                Spacer(Modifier.height(10.dp))
                Text("Good to know: Android also removes permissions from apps you haven't used for a few months, unless the app is exempt.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(4.dp))
            }
        } else {
            val now = System.currentTimeMillis()
            val cutoff = now - days * 86_400_000L
            val list = remember(last, days, r) {
                val l = last ?: return@remember emptyList<Pair<AppEntry, Long?>>()
                r.apps.filter { it.isUser && it.firstInstall < cutoff }.map { it to l[it.packageName] }.filter { (_, t) -> t == null || t < cutoff }
                    .sortedWith(compareByDescending<Pair<AppEntry, Long?>> { r.sensitiveGranted(it.first) }.thenBy { it.second ?: 0L })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 90, 180, 365).forEach { d -> ChoiceChip(if (d == 365) "1 year" else "$d days", days == d, { days = d }) }
            }
            if (last == null) { repeat(5) { ShimmerRow() } }
            else if (list.isEmpty()) EmptyState(Icons.Rounded.CheckCircle, "Nothing gathering dust", "You've opened every app in the last $days days.")
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                item { Text("${list.size} app${if (list.size == 1) "" else "s"} not opened in $days days. Removing apps you don't use is the quickest privacy win.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(vertical = 8.dp)) }
                itemsIndexed(list, key = { _, p -> p.first.packageName }) { i, (a, t) ->
                    val n = r.sensitiveGranted(a)
                    AuditCard(Modifier.fillMaxWidth().padding(bottom = 8.dp).enterStagger(i), onClick = { onOpenApp(a.packageName) }, padding = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(a.packageName, 42.dp); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t?.let { "Last opened ${fmtDate(it)}" } ?: "No record of being opened", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                                if (n > 0) Text("$n sensitive permission${if (n == 1) "" else "s"} still on", style = MaterialTheme.typography.labelMedium, color = Auditly.colors.warning)
                            }
                            audit?.get(a.packageName)?.let { GradeBadge(it.grade, 34.dp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("Uninstall", false, { ctx.openSafely(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.packageName}"))) }, icon = Icons.Rounded.DeleteOutline)
                            ChoiceChip("Android settings", false, { ctx.openSafely(settingsIntentFor(a.packageName, null, null)) }, icon = Icons.Rounded.Tune)
                        }
                    }
                }
            }
        }
    }
    if (explain) AlertDialog(
        onDismissRequest = { explain = false },
        title = { Text("Allow usage access?") },
        text = { Text("Auditly will only read the date each app was last opened, to find ones you don't use. Nothing is sent anywhere. You can switch it off again on the same page.") },
        confirmButton = { Button({ explain = false; ctx.openSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Open Usage access") } },
        dismissButton = { TextButton({ explain = false }) { Text("Not now") } },
    )
}

// ------------------------------------------------------------------------------------ Reports

@Composable
fun ReportsScreen(r: ScanResult, audit: AuditResult?, special: SpecialReport?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val stamp = remember { SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date()) }
    fun write(uri: Uri?, block: (java.io.OutputStream) -> Unit) {
        if (uri == null || audit == null) return
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use(block) }.isSuccess
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { Toast.makeText(ctx, if (ok) "Report saved" else "Couldn't save the report", Toast.LENGTH_SHORT).show() }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> write(u) { Reports.pdf(r, audit!!, special, deviceFacts().name, it) } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> write(u) { Reports.csv(r, audit!!, it) } }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> write(u) { Reports.json(r, audit!!, special, it) } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Reports", subtitle = "Saved only where you choose", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { ReportCard(Icons.Rounded.PictureAsPdf, "Privacy report (PDF)", "A printable report: your score, grades, top fixes, special access and every one of your apps.", Auditly.colors.danger, audit != null) { pdf.launch("Auditly report $stamp.pdf") } }
            item { ReportCard(Icons.Rounded.TableChart, "Spreadsheet (CSV)", "Every app with its grade, score, sensitive access and trackers. Opens in Excel or Google Sheets.", Auditly.colors.safe, audit != null) { csv.launch("Auditly apps $stamp.csv") } }
            item { ReportCard(Icons.Rounded.DataObject, "Full data (JSON)", "Everything Auditly found, including every permission, for keeping records or comparing later.", MaterialTheme.colorScheme.secondary, audit != null) { json.launch("Auditly data $stamp.json") } }
            item { Text("Reports are made on the phone. Android asks where to save each one, so nothing is shared unless you share it.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(4.dp)) }
        }
    }
}

@Composable
private fun ReportCard(icon: ImageVector, title: String, body: String, c: Color, enabled: Boolean, onClick: () -> Unit) {
    AuditCard(Modifier.fillMaxWidth(), onClick = if (enabled) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, c, 48.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
            }
            Icon(Icons.Rounded.Download, null, tint = if (enabled) MaterialTheme.colorScheme.primary else Auditly.colors.muted)
        }
    }
}

// ------------------------------------------------------------------------------------ Power mode

@Composable
fun PowerScreen(state: PowerState, on: Boolean, onToggle: (Boolean) -> Unit, onConnect: () -> Unit, onRefresh: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onRefresh() }
    val c = when (state) { PowerState.READY -> Auditly.colors.safe; PowerState.OFF -> Auditly.colors.muted; else -> Auditly.colors.warning }
    Column(Modifier.fillMaxSize()) {
        TopBar("Power mode", subtitle = "Optional · uses the free Shizuku app", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                AuditCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Bolt, c, 52.dp); Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(state.title, style = MaterialTheme.typography.titleLarge, color = c)
                            Text(state.blurb, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                        }
                        androidx.compose.material3.Switch(on, onToggle)
                    }
                    if (on && state == PowerState.NEEDS_PERMISSION) { Spacer(Modifier.height(12.dp)); Button(onConnect, shape = RoundedCornerShape(50)) { Text("Connect") } }
                }
            }
            item { SectionTitle("What it adds") }
            item {
                AuditCard {
                    listOf(
                        Triple(Icons.Rounded.History, "Last-used times", "See when each app last used your camera, microphone, location, contacts and more."),
                        Triple(Icons.Rounded.ToggleOff, "One-tap switch-off", "Switch off a permission or special access straight from Auditly and the Fix it wizard."),
                        Triple(Icons.Rounded.AcUnit, "Freeze apps", "Stop an app running at all without uninstalling it, and unfreeze it later."),
                    ).forEach { (i, t, b) ->
                        Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
                            IconBubble(i, MaterialTheme.colorScheme.primary, 38.dp); Spacer(Modifier.width(12.dp))
                            Column { Text(t, style = MaterialTheme.typography.titleSmall); Text(b, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted) }
                        }
                    }
                }
            }
            item { SectionTitle("How to set it up") }
            item {
                AuditCard {
                    listOf(
                        "Install Shizuku (free, open source) from Google Play or its website.",
                        "In Settings › Developer options, switch on Wireless debugging. Shizuku explains how to turn on Developer options if you haven't.",
                        "Open Shizuku and tap Start under \"Start via Wireless debugging\". Follow its pairing steps once.",
                        "Come back here, switch Power mode on and tap Connect, then allow Auditly in Shizuku.",
                        "After the phone restarts, open Shizuku and tap Start again.",
                    ).forEachIndexed { i, s ->
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(12.dp)); Text(s, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("Get Shizuku", false, { ctx.openSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }, icon = Icons.Rounded.Download)
                        ChoiceChip("Open Shizuku", false, { ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { ctx.openSafely(it) } ?: Toast.makeText(ctx, "Shizuku isn't installed", Toast.LENGTH_SHORT).show() }, icon = Icons.AutoMirrored.Rounded.OpenInNew)
                    }
                }
            }
            item {
                Text("Power mode runs commands as Android's own \"shell\" user through Shizuku, the same level as a computer connected by USB debugging. It never roots the phone, and Auditly still has no internet access.",
                    style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp))
            }
        }
    }
}

// ------------------------------------------------------------------------------------ Lock

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        // Nothing underneath can be reached, even if something ever is underneath.
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
        .padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        RadarPulse(Modifier.size(200.dp)) { BrandMark(Modifier.size(84.dp)) }
        Spacer(Modifier.height(16.dp))
        Text("Auditly is locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Use your fingerprint, face or screen lock to open it.", style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onUnlock, shape = RoundedCornerShape(50), modifier = Modifier.height(52.dp)) {
            Icon(Icons.Rounded.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Unlock")
        }
    }
}
