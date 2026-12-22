// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.auditly.data.AuditResult
import uk.jj.auditly.data.ChangeEvent
import uk.jj.auditly.data.ChangeType
import uk.jj.auditly.data.Grade
import uk.jj.auditly.data.InstallSource
import uk.jj.auditly.data.Severity
import uk.jj.auditly.data.TrackerProgress
import uk.jj.auditly.data.UiSettings
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.data.ScanState
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly

private val accessTiles = listOf(
    PermGroup.LOCATION, PermGroup.CAMERA, PermGroup.MICROPHONE, PermGroup.CONTACTS, PermGroup.FILES, PermGroup.CALLS,
    PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.SENSORS, PermGroup.NEARBY, PermGroup.HEALTH,
)

private data class WatchItem(val icon: ImageVector, val title: String, val blurb: String, val count: Int, val permission: String? = null, val flag: AppFlag? = null)

@Composable
fun HomeScreen(
    state: ScanState,
    audit: AuditResult?,
    trackerProgress: TrackerProgress?,
    settings: UiSettings,
    fresh: List<ChangeEvent>,
    defaultScope: Scope,
    onOpenApps: (AppsFilter) -> Unit,
    onOpenPermission: (String) -> Unit,
    onOpenApp: (String) -> Unit,
    onRescan: () -> Unit,
    onSettings: () -> Unit,
    onTimeline: () -> Unit,
    onSpecial: () -> Unit,
    onWatcher: (Boolean) -> Unit,
) {
    val r = state.result
    var scope by rememberSaveable(defaultScope) { mutableStateOf(defaultScope) }
    val startWatcher = rememberWatcherStarter { onWatcher(true) }
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "Auditly",
            subtitle = r?.let { "Audited ${fmtWhen(it.scannedAt)} · ${it.apps.size} apps in ${"%.1f".format(it.durationMs / 1000f)}s" } ?: "Scanning…",
            logo = true,
            actions = {
                RescanButton(state.scanning || trackerProgress != null, onRescan)
                TopIcon(Icons.Rounded.Settings, "Settings", onSettings)
            }
        )
        if (r == null) { repeat(6) { ShimmerRow() }; return@Column }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item { Hero(r, audit, trackerProgress, Modifier.enterStagger(0)) }
            if (!settings.watcherAsked) item { WatcherOffer(startWatcher, { onWatcher(false) }, Modifier.padding(top = 12.dp).enterStagger(1)) }
            val changes = fresh.filter { it.type != ChangeType.BASELINE }
            if (changes.isNotEmpty()) item { ChangesCard(changes, onTimeline, Modifier.padding(top = 12.dp)) }
            if (audit != null && audit.phone.topIssues.isNotEmpty()) {
                item { SectionTitle("Top things to fix") }
                item { TopIssues(audit, r, onOpenApp, onSpecial) }
            }
            if (audit != null) {
                item { SectionTitle("Grades across your apps") }
                item { GradeSpread(audit, onOpenApps) }
            }
            item {
                SectionTitle("What your apps can access", trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniToggle("Yours", scope == Scope.USER) { scope = Scope.USER }
                        MiniToggle("All", scope == Scope.ALL) { scope = Scope.ALL }
                    }
                })
            }
            val tiles = accessTiles.filter { g -> g != PermGroup.HEALTH || r.apps.any { a -> a.requested.any { r.permDef(it.name).group == g } } }
            tiles.chunked(2).forEachIndexed { row, pair ->
                item(key = "tiles$row") {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).enterStagger(row + 2), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { g -> AccessTile(r, g, scope, Modifier.weight(1f)) { onOpenApps(AppsFilter(scope = scope, group = g)) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { SectionTitle("Worth a look") }
            item { WatchList(r, scope, onOpenApps, onOpenPermission) }
            item { SectionTitle("Where your apps came from") }
            item { Sources(r, onOpenApps) }
            item { SectionTitle("This phone") }
            item { PhoneCard(r) }
        }
    }
}

@Composable
private fun ChangesCard(changes: List<ChangeEvent>, onTimeline: () -> Unit, modifier: Modifier) {
    val risky = changes.count { it.risky }
    AuditCard(modifier.fillMaxWidth(), onClick = onTimeline) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Rounded.Timeline, if (risky > 0) Auditly.colors.danger else MaterialTheme.colorScheme.primary, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${changes.size} change${if (changes.size == 1) "" else "s"} since last time", style = MaterialTheme.typography.titleMedium)
                Text(changes.take(3).joinToString(" · ") { "${it.label}: ${it.type.title.lowercase()}" }, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 2)
            }
            if (risky > 0) Pill("$risky risky", Auditly.colors.danger, filled = true)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Auditly.colors.muted)
        }
    }
}

@Composable
private fun TopIssues(audit: AuditResult, r: ScanResult, onOpenApp: (String) -> Unit, onSpecial: () -> Unit) {
    AuditCard(padding = PaddingValues(vertical = 6.dp)) {
        audit.phone.topIssues.forEachIndexed { i, issue ->
            val c = when (issue.reason.severity) { Severity.HIGH -> Auditly.colors.danger; Severity.MEDIUM -> Auditly.colors.warning; Severity.LOW -> MaterialTheme.colorScheme.secondary }
            Row(
                Modifier.fillMaxWidth().clickable { if (issue.pkg != null) onOpenApp(issue.pkg) else onSpecial() }.padding(horizontal = 16.dp, vertical = 11.dp).enterStagger(i),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (issue.pkg != null) AppIcon(issue.pkg, 38.dp) else IconBubble(Icons.Rounded.PhoneAndroid, c, 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(issue.reason.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(issue.label + (issue.pkg?.let { p -> audit[p]?.let { " · grade ${it.grade.name}" } } ?: ""), style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1)
                }
                Pill("−${issue.reason.points}", c)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Auditly.colors.muted)
            }
        }
    }
}

@Composable
private fun GradeSpread(audit: AuditResult, onOpenApps: (AppsFilter) -> Unit) {
    val counts = audit.phone.gradeCounts
    val total = counts.values.sum().coerceAtLeast(1)
    AuditCard {
        Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            Grade.entries.forEachIndexed { i, g ->
                val n = counts[g] ?: 0
                val c = gradeColor(g)
                val anim = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(n) { anim.animateTo(n / total.toFloat(), tween(900, delayMillis = 80 * i)) }
                Column(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(12.dp)).clickable { onOpenApps(AppsFilter(scope = Scope.USER, grade = g)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(n.toString(), style = MaterialTheme.typography.labelLarge, color = c)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().fillMaxHeight((0.06f + anim.value * 0.94f).coerceAtMost(1f) * 0.62f).clip(RoundedCornerShape(8.dp))
                        .background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.45f)))))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Grade.entries.forEach { g -> Text(g.name, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleSmall, color = gradeColor(g)) }
        }
        Spacer(Modifier.height(6.dp))
        Text("Tap a grade to see those apps. A is best; F needs attention.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
    }
}

@Composable
private fun MiniToggle(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme.primary
    Text(
        text, style = MaterialTheme.typography.labelMedium,
        color = if (selected) c else Auditly.colors.muted,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) c.copy(alpha = 0.15f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun Hero(r: ScanResult, audit: AuditResult?, progress: TrackerProgress?, modifier: Modifier) {
    val user = r.apps.count { it.isUser }
    val sys = r.apps.size - user
    val userApps = r.apps.filter { it.isUser }
    val sensitive = userApps.sumOf { r.sensitiveGranted(it) }
    val trackerCount = audit?.let { au -> userApps.sumOf { au[it.packageName]?.trackers?.size ?: 0 } }
    val outside = r.apps.count { it.isUser && it.source in setOf(InstallSource.SIDELOADED, InstallSource.UNKNOWN, InstallSource.ADB) }
    val shape = RoundedCornerShape(26.dp)
    val c = Auditly.colors
    val t = rememberInfiniteTransition(label = "hero")
    val ang by t.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "a")
    val reduce = LocalReduceMotion.current
    Box(modifier.fillMaxWidth().padding(top = 4.dp).clip(shape).background(Brush.linearGradient(listOf(c.heroTop, c.heroBottom)))) {
        val teal = Color(0xFF2EE6C5)
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width * 0.92f; val cy = size.height * 0.10f; val rr = size.height * 0.55f
            for (k in 1..4) drawCircle(teal.copy(alpha = 0.08f), rr * k / 4f, Offset(cx, cy), style = Stroke(1.dp.toPx()))
            rotate(if (reduce) 40f else ang, Offset(cx, cy)) {
                drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.82f to Color.Transparent, 1f to teal.copy(alpha = 0.22f), center = Offset(cx, cy)), rr, Offset(cx, cy))
            }
            drawCircle(Brush.radialGradient(listOf(teal.copy(alpha = 0.16f), Color.Transparent), Offset(size.width * 0.1f, size.height), size.width * 0.7f), size.width * 0.7f, Offset(size.width * 0.1f, size.height))
        }
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreRing(audit?.phone?.score, 128.dp, 11.dp, onDark = true)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = teal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PRIVACY SCORE", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp), color = teal)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(audit?.phone?.grade?.let { "Grade ${it.name} · ${it.label}" } ?: "Working it out…", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text("${r.apps.size} apps audited\n$user yours · $sys built-in" + if (r.otherProfileApps > 0) " · ${r.otherProfileApps} in other profiles" else "",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f))
                }
            }
            if (progress != null) {
                Spacer(Modifier.height(12.dp))
                Text("Checking apps for tracker code  ${progress.done} / ${progress.total}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.height(6.dp))
                GrowBar(progress.done / progress.total.toFloat().coerceAtLeast(1f), teal, height = 4.dp)
            }
            Spacer(Modifier.height(16.dp))
            val stats = listOf(
                Triple(sensitive, "Sensitive\npermissions on", Auditly.colors.warning),
                Triple(trackerCount, "Trackers in\nyour apps", Color(0xFFB4A9FF)),
                Triple(outside, "Apps from\noutside a store", Color(0xFF7DD3FC)),
            )
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Side by side when the words fit; one under another on a small screen or with large text.
                if (maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale >= 260.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    stats.forEach { (n, l, c) -> HeroStat(n, l, c, Modifier.weight(1f)) }
                } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    stats.forEach { (n, l, c) -> HeroLine(n, l.replace('\n', ' '), c) }
                }
            }
        }
    }
}

@Composable
private fun HeroLine(value: Int?, label: String, color: Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
        Spacer(Modifier.width(8.dp))
        if (value == null) Text("…", style = MaterialTheme.typography.titleLarge, color = color) else CountUp(value, MaterialTheme.typography.titleLarge, color)
    }
}

@Composable
private fun HeroStat(value: Int?, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.06f)).padding(12.dp)) {
        if (value == null) Text("…", style = MaterialTheme.typography.headlineSmall, color = color) else CountUp(value, MaterialTheme.typography.headlineSmall, color)
        FitText(label, MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), Color.White.copy(alpha = 0.65f), maxLines = 2)
    }
}

@Composable
private fun AccessTile(r: ScanResult, g: PermGroup, scope: Scope, modifier: Modifier, onClick: () -> Unit) {
    val apps = r.apps.filter { inScope(it, scope) }
    val asking = apps.count { a -> a.requested.any { r.permDef(it.name).let { d -> d.group == g && d.protection.userControlled } } }
    val granted = apps.count { a -> a.requested.any { it.granted && r.permDef(it.name).let { d -> d.group == g && d.protection.userControlled } } }
    val color = when (g) {
        PermGroup.LOCATION, PermGroup.CAMERA, PermGroup.MICROPHONE -> Auditly.colors.danger
        PermGroup.CONTACTS, PermGroup.MESSAGING, PermGroup.CALLS -> Auditly.colors.warning
        PermGroup.FILES, PermGroup.CALENDAR -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    AuditCard(modifier, onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(groupIcon(g), color, 36.dp)
            Spacer(Modifier.weight(1f))
            CountUp(granted, MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(10.dp))
        Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text("$granted of $asking asking have it", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1)
        Spacer(Modifier.height(10.dp))
        GrowBar(if (asking == 0) 0f else granted / asking.toFloat(), color, height = 5.dp)
    }
}

@Composable
private fun WatchList(r: ScanResult, scope: Scope, onOpenApps: (AppsFilter) -> Unit, onOpenPermission: (String) -> Unit) {
    val apps = r.apps.filter { inScope(it, scope) }
    fun granted(p: String) = apps.count { p in it.grantedNames }
    val items = listOf(
        WatchItem(Icons.Rounded.ShareLocation, "Location all the time", "Can check where you are even when closed", granted("android.permission.ACCESS_BACKGROUND_LOCATION"), permission = "android.permission.ACCESS_BACKGROUND_LOCATION"),
        WatchItem(Icons.Rounded.Layers, "Can appear on top", "Can draw over other apps", granted("android.permission.SYSTEM_ALERT_WINDOW"), permission = "android.permission.SYSTEM_ALERT_WINDOW"),
        WatchItem(Icons.Rounded.InstallMobile, "Can install other apps", "Allowed to install unknown apps", granted("android.permission.REQUEST_INSTALL_PACKAGES"), permission = "android.permission.REQUEST_INSTALL_PACKAGES"),
        WatchItem(Icons.Rounded.FolderOpen, "All files access", "Can read and change almost every file", granted("android.permission.MANAGE_EXTERNAL_STORAGE"), permission = "android.permission.MANAGE_EXTERNAL_STORAGE"),
        WatchItem(Icons.Rounded.QueryStats, "Usage access", "Can see which apps you use", granted("android.permission.PACKAGE_USAGE_STATS"), permission = "android.permission.PACKAGE_USAGE_STATS"),
        WatchItem(Icons.Rounded.Sms, "Can read your texts", "Including one-time bank codes", granted("android.permission.READ_SMS"), permission = "android.permission.READ_SMS"),
        WatchItem(Icons.Rounded.History, AppFlag.LEGACY.title, "Old apps that get access without asking", apps.count { it.has(AppFlag.LEGACY) }, flag = AppFlag.LEGACY),
        WatchItem(Icons.Rounded.NoEncryption, AppFlag.CLEARTEXT.title, "May send data without encryption", apps.count { it.has(AppFlag.CLEARTEXT) }, flag = AppFlag.CLEARTEXT),
        WatchItem(Icons.Rounded.BugReport, "Debug builds", "Developer builds that can be inspected", apps.count { it.has(AppFlag.DEBUGGABLE) }, flag = AppFlag.DEBUGGABLE),
    )
    AuditCard(padding = PaddingValues(vertical = 6.dp)) {
        items.forEachIndexed { i, w ->
            val color = when {
                w.count == 0 -> Auditly.colors.safe
                i < 4 -> Auditly.colors.danger
                else -> Auditly.colors.warning
            }
            Row(
                Modifier.fillMaxWidth().clickable {
                    if (w.permission != null) onOpenPermission(w.permission) else onOpenApps(AppsFilter(scope = scope, flag = w.flag))
                }.padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBubble(w.icon, color, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(w.title, style = MaterialTheme.typography.titleSmall)
                    Text(w.blurb, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1)
                }
                Pill(if (w.count == 0) "None" else w.count.toString(), color)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Auditly.colors.muted)
            }
        }
    }
}

@Composable
private fun Sources(r: ScanResult, onOpenApps: (AppsFilter) -> Unit) {
    val counts = InstallSource.entries.associateWith { s -> r.apps.count { it.source == s } }.filterValues { it > 0 }
    val total = counts.values.sum().coerceAtLeast(1)
    val colors = mapOf(
        InstallSource.PLAY to Color(0xFF3DDC97), InstallSource.OEM to Color(0xFF38BDF8), InstallSource.OTHER_STORE to Color(0xFF8B7CFF),
        InstallSource.SIDELOADED to Color(0xFFFFB547), InstallSource.ADB to Color(0xFFFF8A4C), InstallSource.PREINSTALLED to Color(0xFF64748B),
        InstallSource.UNKNOWN to Color(0xFFFF5D6C),
    )
    val track = MaterialTheme.colorScheme.outlineVariant
    AuditCard {
        val anim = remember { androidx.compose.animation.core.Animatable(0f) }
        androidx.compose.runtime.LaunchedEffect(Unit) { anim.animateTo(1f, tween(1100)) }
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(20f, 20f))
            var x = 0f
            val gap = 3.dp.toPx()
            counts.forEach { (s, n) ->
                val w = size.width * n / total * anim.value
                if (w > gap) drawRoundRect(colors.getValue(s), Offset(x, 0f), Size(w - gap, size.height), androidx.compose.ui.geometry.CornerRadius(20f, 20f))
                x += w
            }
        }
        Spacer(Modifier.height(8.dp))
        counts.forEach { (s, n) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpenApps(AppsFilter(scope = Scope.ALL, source = s)) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Dot(colors.getValue(s), 10.dp)
                Spacer(Modifier.width(10.dp))
                Icon(sourceIcon(s), null, tint = Auditly.colors.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(n.toString(), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun PhoneCard(r: ScanResult) {
    val d = remember { deviceFacts() }
    AuditCard {
        InfoLine("Phone", d.name)
        InfoLine("Android", d.android)
        InfoLine("Security patch", d.patch)
        InfoLine("Permissions seen", "${r.perms.size} different permissions")
        InfoLine("Last audit", "${fmtDate(r.scannedAt)}, ${fmtTime(r.scannedAt)}")
    }
}
