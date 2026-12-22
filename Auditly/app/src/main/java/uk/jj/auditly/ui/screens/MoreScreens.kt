// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.jj.auditly.BuildConfig
import uk.jj.auditly.data.PermissionCatalog
import uk.jj.auditly.data.AlertMode
import uk.jj.auditly.data.ThemeMode
import uk.jj.auditly.data.UiSettings
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly

private data class Tool(val icon: ImageVector, val title: String, val body: String, val stage: Int)

private val tools = listOf(
    Tool(Icons.Rounded.AdminPanelSettings, "Special access audit", "Accessibility, device admins, notification readers, keyboards, VPNs and default apps in one place.", 0),
    Tool(Icons.Rounded.TrackChanges, "Tracker scanner", "Every tracker found in your apps, and which apps carry each one.", 0),
    Tool(Icons.Rounded.AutoFixHigh, "Fix it wizard", "Walks you through switching off risky access, one issue at a time.", 0),
    Tool(Icons.Rounded.CompareArrows, "Compare two apps", "Side by side: grade, permissions, trackers and more.", 0),
    Tool(Icons.Rounded.HourglassBottom, "Unused apps", "Apps you haven't opened in months that still hold sensitive access.", 0),
    Tool(Icons.Rounded.PictureAsPdf, "Reports", "A full PDF privacy report, plus CSV and JSON exports.", 0),
    Tool(Icons.Rounded.Bolt, "Power mode", "Optional, with Shizuku: last-used times, one-tap switch-off and freezing.", 0),
)

@Composable
fun ToolsScreen(onSpecial: () -> Unit, onTrackers: () -> Unit, onFix: () -> Unit = {}, onCompare: () -> Unit = {}, onUnused: () -> Unit = {}, onReports: () -> Unit = {}, onPower: () -> Unit = {}, fixCount: Int? = null, powerLabel: String? = null) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Tools", subtitle = "More ways to tighten your privacy")
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tools.forEachIndexed { i, t ->
                item {
                    val action: (() -> Unit)? = when (i) { 0 -> onSpecial; 1 -> onTrackers; 2 -> onFix; 3 -> onCompare; 4 -> onUnused; 5 -> onReports; 6 -> onPower; else -> null }
                    AuditCard(Modifier.fillMaxWidth().enterStagger(i), onClick = action) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(t.icon, if (action != null) MaterialTheme.colorScheme.primary else Auditly.colors.muted, 44.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.titleMedium)
                                Text(t.body, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                            }
                            Spacer(Modifier.width(8.dp))
                            when {
                                i == 2 && fixCount != null && fixCount > 0 -> Pill("$fixCount to fix", Auditly.colors.warning)
                                i == 6 && powerLabel != null -> Pill(powerLabel, MaterialTheme.colorScheme.tertiary)
                                else -> androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Auditly.colors.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: UiSettings,
    onChange: ((UiSettings) -> UiSettings) -> Unit,
    onWipe: () -> Unit,
    onBack: () -> Unit,
    onWatcher: (Boolean) -> Unit = {},
    onClearTimeline: () -> Unit = {},
    onPower: () -> Unit = {},
    onResetKept: () -> Unit = {},
    canLock: () -> Boolean = { true },
) {
    val ctx = LocalContext.current
    val own = remember { ownPermissions(ctx) }
    var confirmWipe by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val startWatcher = rememberWatcherStarter { onWatcher(true) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                SectionTitle("Appearance")
                AuditCard(padding = PaddingValues(vertical = 8.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { m -> ChoiceChip(m.label, settings.theme == m, { onChange { it.copy(theme = m) } }) }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (Build.VERSION.SDK_INT >= 31) ToggleRow(Icons.Rounded.Palette, "Wallpaper colours", "Use Material You colours from your wallpaper instead of Auditly's.", settings.dynamicColour) { v -> onChange { it.copy(dynamicColour = v) } }
                    ToggleRow(Icons.Rounded.Animation, "Opening animation", "The 3.5-second radar intro each time Auditly opens. Tap to skip it any time.", settings.openingAnimation) { v -> onChange { it.copy(openingAnimation = v) } }
                }
            }
            item {
                SectionTitle("Watcher")
                AuditCard(padding = PaddingValues(vertical = 8.dp)) {
                    ToggleRow(Icons.Rounded.Radar, "Watch for changes", "Checks your apps about once an hour, on this phone only, and records every change in the Timeline.", settings.watcherOn) { v ->
                        if (v) startWatcher() else onWatcher(false)
                    }
                    Text("Alerts", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertMode.entries.forEach { m -> ChoiceChip(m.label, settings.alertMode == m, { onChange { it.copy(alertMode = m) } }) }
                    }
                    Text(settings.alertMode.blurb, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    Text("Keep history for", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3 to "3 months", 6 to "6 months", 12 to "12 months", 24 to "2 years", 0 to "Forever").forEach { (m, l) ->
                            ChoiceChip(l, settings.keepMonths == m, { onChange { it.copy(keepMonths = m) } })
                        }
                    }
                    Text(
                        "Clear timeline", style = MaterialTheme.typography.labelLarge, color = Auditly.colors.danger,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).clickable { confirmClear = true }
                    )
                }
            }
            item {
                SectionTitle("App lock")
                AuditCard(padding = PaddingValues(vertical = 8.dp)) {
                    ToggleRow(Icons.Rounded.Fingerprint, "Lock Auditly", "Ask for your fingerprint, face or screen lock to open Auditly.", settings.lockOn) { v ->
                        if (!v || canLock()) onChange { it.copy(lockOn = v) }
                        else android.widget.Toast.makeText(ctx, "Set up a screen lock on the phone first", android.widget.Toast.LENGTH_LONG).show()
                    }
                    if (settings.lockOn) {
                        Text("Ask again after", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Every time", 1 to "1 minute", 5 to "5 minutes", 30 to "30 minutes").forEach { (m, l) -> ChoiceChip(l, settings.lockAfter == m, { onChange { it.copy(lockAfter = m) } }) }
                        }
                    }
                    ToggleRow(Icons.Rounded.VisibilityOff, "Hide in recent apps", "Blank Auditly's preview in the recent apps screen. This also blocks screenshots of Auditly.", settings.hideInRecents) { v -> onChange { it.copy(hideInRecents = v) } }
                }
            }
            item {
                SectionTitle("Power mode")
                AuditCard(onClick = onPower) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.Bolt, MaterialTheme.colorScheme.tertiary, 40.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (settings.powerOn) "On" else "Off", style = MaterialTheme.typography.titleMedium)
                            Text("Optional extras through the free Shizuku app: last-used times, one-tap switch-off and freezing.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                        }
                        androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Auditly.colors.muted)
                    }
                }
                if (settings.keptIssues.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    AuditCard(onClick = onResetKept) {
                        Text("Show ${settings.keptIssues.size} kept issue${if (settings.keptIssues.size == 1) "" else "s"} again", style = MaterialTheme.typography.titleSmall)
                        Text("Things you chose to keep in the Fix it wizard come back into the list.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                    }
                }
            }
            item {
                SectionTitle("Lists")
                AuditCard(padding = PaddingValues(vertical = 8.dp)) {
                    ToggleRow(Icons.Rounded.PhoneAndroid, "Include built-in apps", "Start lists and totals with the apps that came with the phone included.", settings.showSystemApps) { v -> onChange { it.copy(showSystemApps = v) } }
                }
            }
            item {
                SectionTitle("Privacy")
                AuditCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.WifiOff, Auditly.colors.safe, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Auditly cannot go online", style = MaterialTheme.typography.titleMedium)
                            Text("It has no internet permission, no ads, no analytics and no account. Everything stays on this phone.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Auditly's own permissions, read live from Android:", style = MaterialTheme.typography.labelLarge, color = Auditly.colors.muted)
                    Spacer(Modifier.height(6.dp))
                    own.forEach { p ->
                        val i = PermissionCatalog.insight(p)
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                            Dot(MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(p.substringAfterLast('.'), style = MaterialTheme.typography.titleSmall)
                                Text(ownReason(p) ?: i?.what ?: "Required by Android for the app to work.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                            }
                        }
                    }
                    Text(
                        if (own.none { it == "android.permission.INTERNET" }) "No INTERNET permission. ✓" else "Warning: internet permission present.",
                        style = MaterialTheme.typography.labelLarge, color = Auditly.colors.safe, modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                AuditCard(onClick = { confirmWipe = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.DeleteForever, Auditly.colors.danger, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Wipe all Auditly data", style = MaterialTheme.typography.titleMedium, color = Auditly.colors.danger)
                            Text("Resets settings and anything Auditly has stored. Your apps are not touched.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                        }
                    }
                }
            }
            item {
                SectionTitle("About")
                AuditCard {
                    InfoLine("App", "Auditly ${BuildConfig.VERSION_NAME}")
                    InfoLine("Developed by", "Jonathan Jackson")
                    InfoLine("Credit", "Auditly by Jonathan Jackson – torusapps.com. Free software under GPL-3.0.")
                    InfoLine("Font", "Manrope (SIL Open Font Licence)")
                }
                Spacer(Modifier.height(10.dp))
                AuditCard(padding = PaddingValues(vertical = 6.dp)) {
                    LinkRow(Icons.Rounded.SystemUpdate, "Check for updates", "Opens the Auditly page on torusapps.com in your browser. Auditly itself never goes online.") { openWeb(ctx, "https://torusapps.com/auditly/") }
                    LinkRow(Icons.Rounded.Language, "Website", "torusapps.com/auditly") { openWeb(ctx, "https://torusapps.com/auditly/") }
                    LinkRow(Icons.Rounded.Apps, "More apps", "Free apps by the same developer, on torusapps.com") { openWeb(ctx, "https://torusapps.com/") }
                    LinkRow(Icons.Rounded.PrivacyTip, "Privacy policy", "torusapps.com/privacy") { openWeb(ctx, "https://torusapps.com/privacy/") }
                    LinkRow(Icons.Rounded.Email, "Email", "hello@torusapps.com") { openWeb(ctx, "mailto:hello@torusapps.com") }
                    LinkRow(Icons.Rounded.Code, "Open source (GPL-3.0)", "View source and licence") { openWeb(ctx, "https://github.com/CustomGPTer/auditly") }
                }
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear the timeline?") },
        text = { Text("Every recorded change is deleted. The watcher keeps running and starts a fresh history. This cannot be undone.") },
        confirmButton = { TextButton({ confirmClear = false; onClearTimeline() }) { Text("Clear", color = Auditly.colors.danger) } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } },
    )
    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false },
        title = { Text("Wipe all Auditly data?") },
        text = { Text("This deletes the timeline, tracker results and every setting, switches the watcher off and shows the welcome screens again. It cannot be undone. Your apps and their permissions are not changed.") },
        confirmButton = { TextButton({ confirmWipe = false; onWipe() }) { Text("Wipe", color = Auditly.colors.danger) } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } },
    )
}

private fun openWeb(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, body: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, MaterialTheme.colorScheme.primary, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
        }
        androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Auditly.colors.muted)
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, body: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, MaterialTheme.colorScheme.primary, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
    }
}

private fun ownReason(p: String): String? = when (p) {
    "android.permission.QUERY_ALL_PACKAGES" -> "Lets Auditly list every installed app so it can audit them. The list never leaves the phone."
    "android.permission.REQUEST_DELETE_PACKAGES" -> "Only used when you tap Uninstall. Android always asks you to confirm."
    "android.permission.POST_NOTIFICATIONS" -> "Only for watcher alerts, and only if you allow it. You can say no."
    "android.permission.RECEIVE_BOOT_COMPLETED" -> "Keeps the watcher's hourly check scheduled after the phone restarts."
    "android.permission.PACKAGE_USAGE_STATS" -> "Only if you switch on Usage access for Unused apps. Reads the date each app was last opened."
    "moe.shizuku.manager.permission.API_V23" -> "Lets the Shizuku app connect, only if you switch on Power mode."
    "android.permission.USE_BIOMETRIC", "android.permission.USE_FINGERPRINT" -> "Only for App lock, if you switch it on. Auditly never sees your fingerprint."
    else -> null
}

@Suppress("DEPRECATION")
private fun ownPermissions(ctx: Context): List<String> = runCatching {
    ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toList()
}.getOrNull().orEmpty().filterNot { it.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }
