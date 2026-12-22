// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.auditly.AlertNotifier
import uk.jj.auditly.data.AuditResult
import uk.jj.auditly.data.ChangeEvent
import uk.jj.auditly.data.ChangeType
import uk.jj.auditly.data.PermissionCatalog
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.data.SpecialReport
import uk.jj.auditly.data.TrackerCatalog
import uk.jj.auditly.data.TrackerKind
import uk.jj.auditly.data.UiSettings
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------------------------ Timeline

private enum class TimelineFilter(val label: String) { ALL("All"), ALERTS("Risky"), INSTALLS("Installs"), UPDATES("Updates"), PERMS("Permissions"), REMOVED("Removed") }

private fun TimelineFilter.keep(e: ChangeEvent) = when (this) {
    TimelineFilter.ALL -> true
    TimelineFilter.ALERTS -> e.risky
    TimelineFilter.INSTALLS -> e.type == ChangeType.INSTALLED
    TimelineFilter.UPDATES -> e.type == ChangeType.UPDATED || e.type == ChangeType.SIGNER_CHANGED
    TimelineFilter.PERMS -> e.type in setOf(ChangeType.PERMISSION_ADDED, ChangeType.PERMISSION_REMOVED, ChangeType.ACCESS_ON, ChangeType.ACCESS_OFF, ChangeType.TRACKER_ADDED, ChangeType.TRACKER_REMOVED)
    TimelineFilter.REMOVED -> e.type == ChangeType.UNINSTALLED
}

private fun dayLabel(ms: Long, now: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = now }
    val d = Calendar.getInstance().apply { timeInMillis = ms }
    fun same(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (same(c, d)) return "Today"
    c.add(Calendar.DAY_OF_YEAR, -1)
    if (same(c, d)) return "Yesterday"
    return SimpleDateFormat("EEE d MMM yyyy", Locale.UK).format(Date(ms))
}

@Composable
fun TimelineScreen(
    events: List<ChangeEvent>,
    r: ScanResult?,
    settings: UiSettings,
    onWatcher: (Boolean) -> Unit,
    onOpenApp: (String) -> Unit,
    now: Long = System.currentTimeMillis(),
) {
    var filter by rememberSaveable { mutableStateOf(TimelineFilter.ALL) }
    val startWatcher = rememberWatcherStarter { onWatcher(true) }
    val shown = remember(events, filter) { events.filter { filter.keep(it) } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Timeline", subtitle = if (settings.watcherOn) "Watching ${r?.apps?.size ?: 0} apps · checks about hourly" else "Watcher is off")
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            if (!settings.watcherOn) item { WatcherOffer(startWatcher, null, Modifier.padding(bottom = 12.dp)) }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimelineFilter.entries.forEach { f -> ChoiceChip(f.label, filter == f, { filter = f }, count = if (f == TimelineFilter.ALERTS) events.count { it.risky } else null) }
                }
            }
            if (shown.isEmpty()) {
                item {
                    EmptyState(Icons.Rounded.Radar, if (events.isEmpty()) "Nothing recorded yet" else "No changes of this kind",
                        if (settings.watcherOn) "Auditly is watching. Installs, updates and permission changes will appear here." else "Turn the watcher on to start recording changes.")
                }
            }
            var lastDay = ""
            shown.forEachIndexed { i, e ->
                val day = dayLabel(e.at, now)
                if (day != lastDay) { lastDay = day; item(key = "d$day$i") { SectionTitle(day) } }
                item(key = e.id + i) {
                    EventRow(e, r, Modifier.enterStagger(i)) { if (r?.byPackage?.containsKey(e.pkg) == true) onOpenApp(e.pkg) }
                }
            }
        }
    }
}

private fun eventIcon(t: ChangeType): ImageVector = when (t) {
    ChangeType.BASELINE -> Icons.Rounded.Radar
    ChangeType.INSTALLED -> Icons.Rounded.AddCircleOutline
    ChangeType.UNINSTALLED -> Icons.Rounded.RemoveCircleOutline
    ChangeType.UPDATED -> Icons.Rounded.Update
    ChangeType.PERMISSION_ADDED -> Icons.Rounded.AddModerator
    ChangeType.PERMISSION_REMOVED -> Icons.Rounded.RemoveModerator
    ChangeType.ACCESS_ON -> Icons.Rounded.ToggleOn
    ChangeType.ACCESS_OFF -> Icons.Rounded.ToggleOff
    ChangeType.SIGNER_CHANGED -> Icons.Rounded.GppMaybe
    ChangeType.TRACKER_ADDED, ChangeType.TRACKER_REMOVED -> Icons.Rounded.TrackChanges
}

@Composable
private fun EventRow(e: ChangeEvent, r: ScanResult?, modifier: Modifier, onClick: () -> Unit) {
    val c = when {
        e.risky -> Auditly.colors.danger
        e.type == ChangeType.ACCESS_OFF || e.type == ChangeType.PERMISSION_REMOVED || e.type == ChangeType.TRACKER_REMOVED -> Auditly.colors.safe
        e.type == ChangeType.UNINSTALLED -> Auditly.colors.muted
        else -> MaterialTheme.colorScheme.secondary
    }
    val defOf: (String) -> uk.jj.auditly.data.PermDef = { r?.permDef(it) ?: PermissionCatalog.fallbackDef(it) }
    AuditCard(modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                if (e.type == ChangeType.BASELINE || r?.byPackage?.containsKey(e.pkg) != true) IconBubble(eventIcon(e.type), c, 42.dp)
                else {
                    AppIcon(e.pkg, 42.dp)
                    Box(Modifier.align(Alignment.BottomEnd).offset(x = 5.dp, y = 5.dp).size(22.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.background).padding(2.dp)
                        .clip(RoundedCornerShape(50)).background(c), contentAlignment = Alignment.Center) {
                        Icon(eventIcon(e.type), null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (e.type == ChangeType.BASELINE) "Watcher started" else e.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (e.risky) { Spacer(Modifier.width(6.dp)); Pill("Risky", Auditly.colors.danger, filled = true) }
                }
                Text(AlertNotifier.describe(e, defOf), style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(fmtTime(e.at), style = MaterialTheme.typography.labelSmall, color = Auditly.colors.muted)
        }
    }
}

// ------------------------------------------------------------------------------------ Special access

private data class PowerSection(val icon: ImageVector, val title: String, val blurb: String, val apps: List<String>?, val capable: List<String>, val settingsAction: String, val color: @Composable () -> Color)

@Composable
fun SpecialAccessScreen(r: ScanResult, report: SpecialReport?, audit: AuditResult?, onBack: () -> Unit, onOpenApp: (String) -> Unit, onOpenPermission: (String) -> Unit) {
    val ctx = LocalContext.current
    fun open(action: String) = runCatching { ctx.startActivity(Intent(action)) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Special access", subtitle = "The powerful access Android keeps out of sight", onBack = onBack)
        if (report == null) { repeat(5) { ShimmerRow() }; return@Column }
        val sections = listOf(
            PowerSection(Icons.Rounded.AccessibilityNew, "Accessibility services", "Can read everything on screen, see what you type and tap for you. Banking trojans and stalkerware rely on this.", report.accessibilityOn, report.accessibilityCapable, Settings.ACTION_ACCESSIBILITY_SETTINGS) { Auditly.colors.danger },
            PowerSection(Icons.Rounded.AdminPanelSettings, "Device admins", "Can lock or wipe the phone and make themselves hard to uninstall.", report.deviceAdmins, emptyList(), Settings.ACTION_SECURITY_SETTINGS) { Auditly.colors.danger },
            PowerSection(Icons.Rounded.MarkChatRead, "Notification access", "Can read every notification, including messages and one-time codes.", report.notificationReadersOn, report.notificationReadersCapable, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) { Auditly.colors.warning },
            PowerSection(Icons.Rounded.Keyboard, "Keyboards switched on", "A keyboard sees everything you type with it.", report.keyboardsOn, emptyList(), Settings.ACTION_INPUT_METHOD_SETTINGS) { MaterialTheme.colorScheme.secondary },
            PowerSection(Icons.Rounded.VpnLock, "Apps that can act as a VPN", "A VPN app can see where your traffic goes. Only one can be on at a time.", null, report.vpnCapable, Settings.ACTION_VPN_SETTINGS) { MaterialTheme.colorScheme.tertiary },
        )
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            sections.forEachIndexed { i, s ->
                item(key = s.title) {
                    AuditCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).enterStagger(i)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(s.icon, s.color(), 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = MaterialTheme.typography.titleMedium)
                                Text(s.blurb, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val list = s.apps ?: s.capable
                        val label = when {
                            s.apps == null && s.capable.isNotEmpty() && s.title.startsWith("Notification") -> "Android didn't say which are switched on. These apps can ask for it:"
                            s.apps == null -> "${s.capable.size} app${if (s.capable.size == 1) "" else "s"} can do this:"
                            s.apps.isEmpty() -> "None switched on."
                            else -> "Switched on for ${s.apps.size}:"
                        }
                        Text(label, style = MaterialTheme.typography.labelLarge, color = if (s.apps != null && s.apps.isEmpty()) Auditly.colors.safe else Auditly.colors.muted)
                        list.forEach { p -> PkgRow(r, p, audit) { onOpenApp(p) } }
                        Text("Open Android settings  →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).clickable { open(s.settingsAction) }.padding(vertical = 6.dp))
                    }
                }
            }
            item {
                SectionTitle("Your default apps")
                AuditCard(padding = PaddingValues(vertical = 6.dp)) {
                    listOf("Messages" to report.defaultSms, "Phone" to report.defaultDialer, "Home screen" to report.defaultHome, "Browser" to report.defaultBrowser, "Keyboard" to report.defaultKeyboard).forEach { (k, p) ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = p != null && r.byPackage.containsKey(p)) { p?.let(onOpenApp) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(k, style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, modifier = Modifier.width(110.dp))
                            if (p != null && r.byPackage.containsKey(p)) { AppIcon(p, 28.dp); Spacer(Modifier.width(8.dp)) }
                            Text(p?.let { r.byPackage[it]?.label ?: it } ?: "Not set", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text("Change default apps  →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(8.dp)).clickable { open(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) })
                }
            }
            item {
                SectionTitle("Special access permissions")
                AuditCard(padding = PaddingValues(vertical = 6.dp)) {
                    PermissionCatalog.specialAccess.forEach { sa ->
                        val holders = r.apps.filter { it.isUser && sa.permission in it.grantedNames }
                        Row(Modifier.fillMaxWidth().clickable { onOpenPermission(sa.permission) }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(sa.title, style = MaterialTheme.typography.titleSmall)
                                Text(if (holders.isEmpty()) "None of your apps" else holders.take(3).joinToString { it.label } + if (holders.size > 3) " +${holders.size - 3}" else "",
                                    style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Pill(holders.size.toString(), if (holders.isEmpty()) Auditly.colors.safe else MaterialTheme.colorScheme.tertiary)
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Auditly.colors.muted)
                        }
                    }
                }
            }
            val groups = audit?.phone?.signerGroups.orEmpty()
            if (groups.isNotEmpty()) item {
                SectionTitle("Apps signed by the same developer")
                Text("These apps share a signing key, so they come from the same developer and can share data with each other more easily.",
                    style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
                groups.forEach { g ->
                    AuditCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), padding = PaddingValues(vertical = 4.dp)) { g.forEach { p -> PkgRow(r, p, audit) { onOpenApp(p) } } }
                }
            }
        }
    }
}

@Composable
private fun PkgRow(r: ScanResult, pkg: String, audit: AuditResult?, onClick: () -> Unit) {
    val a = r.byPackage[pkg]
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = a != null, onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(pkg, 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(a?.label ?: pkg, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (a?.isSystem == true) "Built-in · $pkg" else pkg, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        audit?.get(pkg)?.let { if (a?.isUser == true) GradeBadge(it.grade, 30.dp) }
    }
}

// ------------------------------------------------------------------------------------ Trackers overview

@Composable
fun TrackersScreen(r: ScanResult, audit: AuditResult?, progress: uk.jj.auditly.data.TrackerProgress?, onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    var kind by rememberSaveable { mutableStateOf<TrackerKind?>(null) }
    var open by rememberSaveable { mutableStateOf(setOf<String>()) }
    val map = audit?.phone?.trackerApps.orEmpty()
    val rows = remember(map, kind) {
        map.entries.mapNotNull { (id, apps) -> TrackerCatalog.byId[id]?.let { it to apps } }
            .filter { kind == null || it.first.kind == kind }.sortedByDescending { it.second.size }
    }
    val userApps = r.apps.count { it.isUser }
    val withTrackers = map.values.flatten().toSet().size
    Column(Modifier.fillMaxSize()) {
        TopBar("Tracker scanner", subtitle = "${TrackerCatalog.all.size} known trackers · checked offline", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox(withTrackers, "of your $userApps apps carry trackers", Auditly.colors.warning, Modifier.weight(1f))
                    StatBox(map.size, "different trackers found", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                }
                if (progress != null) {
                    Spacer(Modifier.height(10.dp))
                    Text("Still checking ${progress.done} / ${progress.total}", style = MaterialTheme.typography.labelMedium, color = Auditly.colors.muted)
                    GrowBar(progress.done / progress.total.toFloat().coerceAtLeast(1f), MaterialTheme.colorScheme.primary, height = 4.dp)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("All kinds", kind == null, { kind = null })
                    TrackerKind.entries.forEach { k -> ChoiceChip(k.title, kind == k, { kind = if (kind == k) null else k }) }
                }
            }
            if (rows.isEmpty()) item { EmptyState(Icons.Rounded.VerifiedUser, "No trackers found", if (progress != null) "Still checking your apps." else "None of your apps contain the trackers Auditly knows about.") }
            itemsIndexed(rows, key = { _, p -> p.first.id }) { i, (t, apps) ->
                val isOpen = t.id in open
                val rot by animateFloatAsState(if (isOpen) 180f else 0f, label = "rot")
                val c = when (t.kind) { TrackerKind.ADS, TrackerKind.PROFILING -> Auditly.colors.danger; TrackerKind.ATTRIBUTION -> Auditly.colors.warning; TrackerKind.CRASH -> Auditly.colors.safe; else -> MaterialTheme.colorScheme.tertiary }
                AuditCard(Modifier.fillMaxWidth().padding(bottom = 8.dp).enterStagger(i), padding = PaddingValues(0.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { open = if (isOpen) open - t.id else open + t.id }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Rounded.TrackChanges, c, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleMedium)
                            Text("${t.company} · ${t.kind.title}", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                        }
                        Pill("${apps.size} app${if (apps.size == 1) "" else "s"}", c)
                        Icon(Icons.Rounded.ExpandMore, null, tint = Auditly.colors.muted, modifier = Modifier.graphicsLayer { rotationZ = rot })
                    }
                    AnimatedVisibility(isOpen) {
                        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                            Text(t.kind.blurb, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            apps.sortedBy { r.byPackage[it]?.label?.lowercase() }.forEach { p -> PkgRow(r, p, audit) { onOpenApp(p) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(n: Int, label: String, c: Color, modifier: Modifier) {
    AuditCard(modifier, padding = PaddingValues(14.dp)) {
        CountUp(n, MaterialTheme.typography.headlineMedium, c)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
    }
}
