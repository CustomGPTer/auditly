// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import uk.jj.auditly.data.TrackerCheck
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uk.jj.auditly.data.AppAudit
import uk.jj.auditly.data.AppEntry
import uk.jj.auditly.data.Severity
import uk.jj.auditly.data.TrackerCatalog
import uk.jj.auditly.data.TrackerKind
import uk.jj.auditly.data.CertInfo
import uk.jj.auditly.data.ComponentKind
import uk.jj.auditly.data.ComponentRow
import uk.jj.auditly.data.DetailSource
import uk.jj.auditly.data.PermDef
import uk.jj.auditly.data.PermUse
import uk.jj.auditly.data.PermissionCatalog
import uk.jj.auditly.data.Protection
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly

private enum class DetailTab(val title: String) { PERMISSIONS("Permissions"), TRACKERS("Trackers"), DETAILS("Details"), COMPONENTS("Components"), MANIFEST("Manifest") }

@Composable
fun AppDetailScreen(
    r: ScanResult,
    pkg: String,
    details: DetailSource,
    onBack: () -> Unit,
    onOpenPermission: (String) -> Unit,
    openPermission: String? = null,
    audit: AppAudit? = null,
    power: PowerActions? = null,
) {
    val app = r.byPackage[pkg]
    if (app == null) {
        Column { TopBar("App", onBack = onBack); EmptyState(Icons.Rounded.SearchOff, "App not found", "It may have been uninstalled. Scan again to refresh.") }
        return
    }
    var tab by rememberSaveable { mutableStateOf(DetailTab.PERMISSIONS) }
    // Read again if the app is updated while this page is open.
    var certs by remember(app.versionCode, app.lastUpdate) { mutableStateOf<List<CertInfo>?>(null) }
    var comps by remember(app.versionCode, app.lastUpdate) { mutableStateOf<List<ComponentRow>?>(null) }
    var manifest by remember(app.versionCode, app.lastUpdate) { mutableStateOf<Result<List<String>>?>(null) }
    LaunchedEffect(tab, app.versionCode, app.lastUpdate) {
        when (tab) {
            DetailTab.DETAILS -> if (certs == null) certs = details.certificates(pkg)
            DetailTab.COMPONENTS -> if (comps == null) comps = details.components(pkg)
            DetailTab.MANIFEST -> if (manifest == null) manifest = runCatching { details.manifest(app).lines() }
            else -> {}
        }
    }
    val sensitive = remember(app) { app.requested.filter { r.permDef(it.name).protection.userControlled } }
    val others = remember(app) { app.requested.filterNot { r.permDef(it.name).protection.userControlled } }

    val manifestScroll = androidx.compose.foundation.rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        TopBar(app.label, subtitle = app.packageName, onBack = onBack)
        androidx.compose.runtime.CompositionLocalProvider(LocalManifestScroll provides manifestScroll) {
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Header(r, app, audit) }
            item { Actions(app, power) }
            if (power != null && power.ready) item { RecentUseCard(app.packageName, power) }
            stickyHeader {
                SecondaryScrollableTabRow(
                    selectedTabIndex = tab.ordinal, edgePadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.background,
                ) {
                    DetailTab.entries.forEach { t ->
                        Tab(tab == t, { tab = t }, text = { Text(t.title, style = MaterialTheme.typography.labelLarge) })
                    }
                }
            }
            when (tab) {
                DetailTab.PERMISSIONS -> permissionsTab(r, sensitive, others, onOpenPermission, openPermission, app.packageName, power)
                DetailTab.TRACKERS -> trackersTab(audit)
                DetailTab.DETAILS -> item { DetailsTab(r, app, certs) }
                DetailTab.COMPONENTS -> componentsTab(comps)
                DetailTab.MANIFEST -> manifestTab(app.packageName, manifest)
            }
        }
        }
    }
}

@Composable
private fun Header(r: ScanResult, a: AppEntry, au: AppAudit?) {
    val glow = Auditly.colors.glowA
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(128.dp).background(Brush.radialGradient(listOf(glow.copy(alpha = 0.28f), Color.Transparent))))
            AppIcon(a.packageName, 76.dp)
        }
        Text(a.label, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(a.source.short, MaterialTheme.colorScheme.secondary, icon = sourceIcon(a.source))
            if (a.versionName.isNotBlank()) Pill("v${a.versionName.take(18)}", Auditly.colors.muted)
            Pill("Targets ${androidName(a.targetSdk)}", if (a.targetSdk in 1..22) Auditly.colors.danger else Auditly.colors.muted)
        }
        Spacer(Modifier.height(16.dp))
        if (au != null) GradeCard(r, a, au) else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat(r.sensitiveGranted(a), "Sensitive on", Auditly.colors.warning, Modifier.weight(1f))
            MiniStat(a.requested.size, "Permissions", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            MiniStat(a.declared.size, "Defines own", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GradeCard(r: ScanResult, a: AppEntry, au: AppAudit) {
    var all by rememberSaveable(a.packageName) { mutableStateOf(false) }
    AuditCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(au.score, 104.dp, 9.dp, label = "Grade ${au.grade.name}")
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(au.grade.label, style = MaterialTheme.typography.titleLarge, color = gradeColor(au.grade))
                Text(au.summary, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("${r.sensitiveGranted(a)} sensitive on", Auditly.colors.warning)
                    when (au.trackerCheck) {
                        TrackerCheck.PENDING -> Pill("Trackers…", MaterialTheme.colorScheme.tertiary)
                        TrackerCheck.CHECKED -> Pill("${au.trackers.size} tracker${if (au.trackers.size == 1) "" else "s"}", MaterialTheme.colorScheme.tertiary)
                        TrackerCheck.UNREADABLE -> Pill("Trackers ?", Auditly.colors.muted)
                        TrackerCheck.BUILT_IN -> {}
                    }
                }
            }
        }
        if (au.reasons.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("WHY THIS GRADE", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp), color = Auditly.colors.muted)
            Spacer(Modifier.height(4.dp))
            val shown = if (all) au.reasons else au.reasons.take(4)
            shown.forEach { rs ->
                val c = when (rs.severity) { Severity.HIGH -> Auditly.colors.danger; Severity.MEDIUM -> Auditly.colors.warning; Severity.LOW -> MaterialTheme.colorScheme.secondary }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Dot(c, 8.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rs.title, style = MaterialTheme.typography.titleSmall)
                        Text(rs.detail, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("−${rs.points}", style = MaterialTheme.typography.labelLarge, color = c)
                }
            }
            if (au.reasons.size > 4) Text(
                if (all) "Show fewer" else "Show all ${au.reasons.size} reasons", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { all = !all }.padding(vertical = 6.dp)
            )
        } else {
            Spacer(Modifier.height(10.dp))
            Text("Nothing counts against this app.", style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.safe)
        }
    }
}

private fun LazyListScope.trackersTab(au: AppAudit?) {
    if (au?.trackerCheck == TrackerCheck.BUILT_IN) { item { EmptyState(Icons.Rounded.PhoneAndroid, "Part of the phone", "Auditly checks the code of apps you installed, and of built-in apps once they've been updated. This one came with the phone and hasn't been.") }; return }
    if (au?.trackerCheck == TrackerCheck.UNREADABLE) { item { EmptyState(Icons.Rounded.SearchOff, "Couldn't check this app", "Auditly couldn't read this app's code, so it can't say whether it contains trackers. It tries again at the next audit.") }; return }
    if (au == null || !au.trackersChecked) { item { ShimmerRow() }; item { Text("Checking this app's code for trackers…", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(20.dp)) }; return }
    item {
        Text(
            "Auditly looked inside this app's code, on your phone, for ${TrackerCatalog.all.size} known advertising, analytics and tracking libraries. Code being present doesn't prove it's used, but it usually is.",
            style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)
        )
    }
    if (au.trackers.isEmpty()) { item { EmptyState(Icons.Rounded.VerifiedUser, "No known trackers found", "None of the tracking libraries Auditly knows about are in this app.") }; return }
    itemsIndexed(au.trackers, key = { _, t -> t.id }) { i, t ->
        val c = when (t.kind) { TrackerKind.ADS, TrackerKind.PROFILING -> Auditly.colors.danger; TrackerKind.ATTRIBUTION -> Auditly.colors.warning; TrackerKind.CRASH -> Auditly.colors.safe; else -> MaterialTheme.colorScheme.tertiary }
        AuditCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).enterStagger(i)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(Icons.Rounded.TrackChanges, c, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.titleMedium)
                    Text("by ${t.company}", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
                }
                Pill(t.kind.title, c)
            }
            Spacer(Modifier.height(8.dp))
            Text(t.kind.blurb, style = MaterialTheme.typography.bodyMedium)
            Text(t.prefixes.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp), color = Auditly.colors.muted, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** What power mode can do from an app's page. */
class PowerActions(
    val ready: Boolean,
    val recent: suspend (String) -> List<uk.jj.auditly.data.RecentUse>,
    val switchOff: (String, String) -> Unit,
    val freeze: (String, Boolean) -> Unit,
)

@Composable
private fun RecentUseCard(pkg: String, power: PowerActions) {
    val list by androidx.compose.runtime.produceState<List<uk.jj.auditly.data.RecentUse>?>(null, pkg) { value = power.recent(pkg) }
    AuditCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Rounded.History, MaterialTheme.colorScheme.primary, 36.dp); Spacer(Modifier.width(10.dp))
            Text("Recent use", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Pill("Power mode", MaterialTheme.colorScheme.tertiary)
        }
        Spacer(Modifier.height(6.dp))
        when {
            list == null -> Text("Asking Android…", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
            list!!.isEmpty() -> Text("Android has no record of this app using sensitive access recently.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.safe)
            else -> list!!.take(8).forEach { u ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(u.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (u.running) Pill("In use now", Auditly.colors.danger, filled = true) else Text(ago(u.msAgo), style = MaterialTheme.typography.labelLarge, color = Auditly.colors.muted)
                }
            }
        }
    }
}

private fun ago(ms: Long): String = when {
    ms < 60_000 -> "just now"
    ms < 3_600_000 -> "${ms / 60_000} min ago"
    ms < 86_400_000 -> "${ms / 3_600_000} h ago"
    else -> "${ms / 86_400_000} days ago"
}

@Composable
private fun MiniStat(n: Int, label: String, c: Color, modifier: Modifier) {
    AuditCard(modifier, padding = PaddingValues(vertical = 12.dp, horizontal = 9.dp)) {
        CountUp(n, MaterialTheme.typography.headlineSmall, c)
        FitText(label, MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp), Auditly.colors.muted, min = 6.sp)
    }
}

@Composable
private fun Actions(a: AppEntry, power: PowerActions?) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val launch = remember(a) { ctx.packageManager.getLaunchIntentForPackage(a.packageName) }
        ActionButton(Icons.AutoMirrored.Rounded.OpenInNew, "Open", Modifier.weight(1f), enabled = launch != null) { launch?.let { runCatching { ctx.startActivity(it) } } }
        ActionButton(Icons.Rounded.Tune, "Android settings", Modifier.weight(1f)) {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}"))) }
        }
        if (power?.ready == true && a.isUser) ActionButton(if (a.enabled) Icons.Rounded.AcUnit else Icons.Rounded.WbSunny, if (a.enabled) "Freeze" else "Unfreeze", Modifier.weight(1f)) {
            power.freeze(a.packageName, a.enabled)
        }
        ActionButton(Icons.Rounded.DeleteOutline, "Uninstall", Modifier.weight(1f), enabled = a.isUser || a.isUpdatedSystem, danger = true) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.packageName}"))) }
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val c = if (danger) Auditly.colors.danger else MaterialTheme.colorScheme.primary
    // Room for two lines, so every button in the row is the same height at any text size.
    val tall = with(androidx.compose.ui.platform.LocalDensity.current) { 46.dp + 30.sp.toDp() }
    Column(
        modifier.height(tall).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.clip(RoundedCornerShape(18.dp)).background(c.copy(alpha = 0.12f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = c, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        FitText(label, MaterialTheme.typography.labelMedium, c, maxLines = if (' ' in label) 2 else 1, align = TextAlign.Center)
    }
}

private fun LazyListScope.permissionsTab(r: ScanResult, sensitive: List<PermUse>, others: List<PermUse>, onOpenPermission: (String) -> Unit, openPermission: String?, pkg: String, power: PowerActions?) {
    val on = sensitive.filter { it.granted }.sortedBy { r.permDef(it.name).group.ordinal }
    val off = sensitive.filterNot { it.granted }.sortedBy { r.permDef(it.name).group.ordinal }
    item { SectionTitle("Turned on · ${on.size}", Modifier.padding(horizontal = 16.dp)) }
    if (on.isEmpty()) item { Text("No sensitive access is switched on for this app.", style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, modifier = Modifier.padding(horizontal = 20.dp)) }
    itemsIndexed(on, key = { _, p -> "on" + p.name }) { i, p -> PermRow(r.permDef(p.name), p, Modifier.enterStagger(i), onOpenPermission, startOpen = p.name == openPermission, pkg = pkg, power = power) }
    if (off.isNotEmpty()) {
        item { SectionTitle("Asked for, but off · ${off.size}", Modifier.padding(horizontal = 16.dp)) }
        itemsIndexed(off, key = { _, p -> "off" + p.name }) { _, p -> PermRow(r.permDef(p.name), p, Modifier, onOpenPermission) }
    }
    if (others.isNotEmpty()) {
        item { SectionTitle("Automatic permissions · ${others.size}", Modifier.padding(horizontal = 16.dp)) }
        item { Text("Android grants these without asking. Most are harmless; tap any to see what it does.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        itemsIndexed(others.sortedWith(compareBy({ r.permDef(it.name).group.ordinal }, { it.name })), key = { _, p -> "o" + p.name }) { _, p ->
            PermRow(r.permDef(p.name), p, Modifier, onOpenPermission)
        }
    }
}

@Composable
fun PermRow(d: PermDef, use: PermUse?, modifier: Modifier, onOpenPermission: (String) -> Unit, startOpen: Boolean = false, pkg: String? = null, power: PowerActions? = null) {
    var open by rememberSaveable(d.name) { mutableStateOf(startOpen) }
    val insight = remember(d.name) { PermissionCatalog.insight(d.name) }
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "rot")
    val statusColor = when {
        use == null -> Auditly.colors.muted
        !d.protection.userControlled -> Auditly.colors.muted
        use.granted -> if (d.protection == Protection.DANGEROUS) Auditly.colors.danger else MaterialTheme.colorScheme.tertiary
        else -> Auditly.colors.safe
    }
    val status = when {
        use == null -> null
        !d.protection.userControlled -> "Automatic"
        use.granted -> "On"
        else -> "Off"
    }
    Column(modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(groupIcon(d.group), protectionColor(d.protection), 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.label, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(d.shortName, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp), color = Auditly.colors.muted, maxLines = 1)
            }
            if (status != null) { Pill(status, statusColor, filled = use?.granted == true && d.protection.userControlled); Spacer(Modifier.width(4.dp)) }
            Icon(Icons.Rounded.ExpandMore, null, tint = Auditly.colors.muted, modifier = Modifier.graphicsLayer { rotationZ = rot })
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 50.dp, top = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { ProtectionPill(d.protection); Pill(d.group.title, Auditly.colors.muted) }
                Spacer(Modifier.height(8.dp))
                if (insight != null) {
                    Explain("What it allows", insight.what)
                    Explain("How it can be misused", insight.misuse)
                    Explain("Who normally needs it", insight.normal)
                } else {
                    Explain("What Android says", d.androidDescription ?: "Android gives no description for this permission. It is defined by ${d.declaredBy ?: "an app or the phone maker"}.")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Every app with this  →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenPermission(d.name) }.padding(vertical = 8.dp)
                    )
                    if (pkg != null && use?.granted == true && d.protection.userControlled) {
                        val ctx = LocalContext.current
                        Text(
                            if (power?.ready == true) "Switch off" else "Switch off in Android", style = MaterialTheme.typography.labelLarge, color = Auditly.colors.danger,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                if (power?.ready == true) power.switchOff(pkg, d.name) else ctx.openSafely(settingsIntentFor(pkg, d.name, null))
                            }.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Explain(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun DetailsTab(r: ScanResult, a: AppEntry, certs: List<CertInfo>?) {
    val ctx = LocalContext.current
    val clip = LocalClipboard.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 16.dp)) {
        SectionTitle("About this app")
        AuditCard {
            InfoLine("Version", "${a.versionName.ifBlank { "—" }} (${a.versionCode})")
            InfoLine("Package", a.packageName)
            InfoLine("Installed", fmtDate(a.firstInstall))
            InfoLine("Last updated", fmtDate(a.lastUpdate))
            InfoLine("Came from", a.source.label)
            a.installerPackage?.let { InfoLine("Installed via", r.byPackage[it]?.label ?: it) }
            InfoLine("Built for", "${androidName(a.targetSdk)} (API ${a.targetSdk})")
            InfoLine("Runs on", "${androidName(a.minSdk)} and newer")
            InfoLine("Size on phone", fmtSize(a.sizeBytes) + if (a.splitCount > 0) " · ${a.splitCount + 1} parts" else "")
            InfoLine("User ID", a.uid.toString())
            InfoLine("Status", if (a.enabled) "Enabled" else "Disabled")
        }
        SectionTitle("Safety checks")
        AuditCard(padding = PaddingValues(vertical = 6.dp)) {
            Check(a.targetSdk in 1..22, "Asks before taking access", "Skips permission pop-ups", "Built for a modern Android, so it has to ask you before using sensitive access.", AppFlag.LEGACY.blurb)
            Check(a.cleartextAllowed, "Encrypted traffic only", "Allows unencrypted traffic", "The app is set to refuse plain, unencrypted web connections.", AppFlag.CLEARTEXT.blurb)
            Check(a.debuggable, "Release build", "Debug build", "A normal build. Other tools cannot attach to it while it runs.", AppFlag.DEBUGGABLE.blurb)
            Check(a.allowBackup, "Backups off", "Backups allowed", "The app's data is not copied into phone backups.", "Its data can be copied into phone or cloud backups. Usually fine, but worth knowing for sensitive apps.", warnColor = MaterialTheme.colorScheme.secondary)
            Check(!a.hasLauncher, "Has an app icon", "No app icon", "You can see and open it from your app drawer.", AppFlag.NO_LAUNCHER.blurb, warnColor = MaterialTheme.colorScheme.secondary)
        }
        SectionTitle("Signing certificate")
        when {
            certs == null -> ShimmerRow()
            certs.isEmpty() -> Text("No certificate could be read.", color = Auditly.colors.muted, style = MaterialTheme.typography.bodyMedium)
            else -> certs.forEach { c ->
                AuditCard(Modifier.padding(bottom = 10.dp)) {
                    if ("Android Debug" in c.subject) { Pill("Signed with a debug key", Auditly.colors.danger, icon = Icons.Rounded.Warning); Spacer(Modifier.height(8.dp)) }
                    InfoLine("Issued to", c.subject)
                    InfoLine("Issued by", c.issuer)
                    InfoLine("Valid", "${c.validFrom} to ${c.validTo}")
                    InfoLine("Algorithm", c.algorithm)
                    Text("SHA-256 fingerprint", style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, modifier = Modifier.padding(top = 6.dp))
                    Text(
                        c.sha256, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            scope.launch { clip.setClipEntry(androidx.compose.ui.platform.ClipEntry(ClipData.newPlainText("SHA-256", c.sha256))) }
                            Toast.makeText(ctx, "Fingerprint copied", Toast.LENGTH_SHORT).show()
                        }.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Check(bad: Boolean, goodTitle: String, badTitle: String, goodBody: String, badBody: String, warnColor: Color = Auditly.colors.warning) {
    val c = if (bad) warnColor else Auditly.colors.safe
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
        IconBubble(if (bad) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle, c, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (bad) badTitle else goodTitle, style = MaterialTheme.typography.titleSmall)
            Text(if (bad) badBody else goodBody, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
        }
    }
}

private fun LazyListScope.componentsTab(comps: List<ComponentRow>?) {
    if (comps == null) { item { ShimmerRow() }; item { ShimmerRow() }; return }
    if (comps.isEmpty()) { item { EmptyState(Icons.Rounded.Widgets, "No components", "This app has no screens or services Android could list.") }; return }
    item {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                "Components are the building blocks of an app. \"Exported\" ones can be started by other apps, which is normal for screens you open but worth knowing for services and receivers.",
                style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
    ComponentKind.entries.forEach { k ->
        val list = comps.filter { it.kind == k }
        if (list.isEmpty()) return@forEach
        item(key = "h$k") { SectionTitle("${k.title} · ${list.size} · ${list.count { it.exported }} exported", Modifier.padding(horizontal = 16.dp)) }
        itemsIndexed(list, key = { _, c -> "$k${c.name}" }) { i, c ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.name.substringAfterLast('.'), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(c.name, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp), color = Auditly.colors.muted, maxLines = 2)
                    c.permission?.let { Text("Protected by ${it.substringAfterLast('.')}", style = MaterialTheme.typography.labelSmall, color = Auditly.colors.safe) }
                }
                if (!c.enabled) { Pill("Off", Auditly.colors.muted); Spacer(Modifier.width(4.dp)) }
                if (c.exported) Pill("Exported", if (c.permission == null && k != ComponentKind.ACTIVITY) Auditly.colors.warning else MaterialTheme.colorScheme.secondary)
            }
            if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

private fun LazyListScope.manifestTab(name: String, m: Result<List<String>>?) {
    if (m == null) { item { ShimmerRow() }; return }
    m.onFailure { e -> item { EmptyState(Icons.Rounded.Code, "Manifest unavailable", e.message ?: "Android would not let Auditly read this app's package file.") } }
    m.onSuccess { lines ->
        item { ManifestToolbar(name, lines) }
        item { Text("Swipe sideways to see long lines.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)) }
        itemsIndexed(lines, key = { i, _ -> "m$i" }) { i, l -> ManifestLine(i + 1, l) }
    }
}

/** Longest text handed over directly. Android stops an app that passes much more than this at once. */
private const val PLAIN_TEXT_MAX = 100_000

/** Short manifests go as text; long ones as an .xml file, which any app that takes files can open. */
suspend fun shareManifest(ctx: android.content.Context, name: String, text: String): Intent {
    if (text.length <= PLAIN_TEXT_MAX) return Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val dir = java.io.File(ctx.cacheDir, "manifests").apply { deleteRecursively(); mkdirs() }
        val f = java.io.File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_") + "-AndroidManifest.xml").apply { writeText(text) }
        androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }
    return Intent(Intent.ACTION_SEND).setType("text/xml").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri("AndroidManifest.xml", uri) }
}

@Composable
private fun ManifestToolbar(name: String, lines: List<String>) {
    val ctx = LocalContext.current
    val clip = LocalClipboard.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val text = remember(lines) { lines.joinToString("\n") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${lines.size} lines", style = MaterialTheme.typography.labelLarge, color = Auditly.colors.muted, modifier = Modifier.weight(1f))
        ChoiceChip("Copy", false, {
            // Android's clipboard can't hold a very long text; trying would close the app.
            if (text.length > PLAIN_TEXT_MAX) Toast.makeText(ctx, "Too long to copy. Use Share to send it as a file.", Toast.LENGTH_LONG).show()
            else scope.launch {
                val ok = runCatching { clip.setClipEntry(androidx.compose.ui.platform.ClipEntry(ClipData.newPlainText("AndroidManifest.xml", text))) }.isSuccess
                Toast.makeText(ctx, if (ok) "Manifest copied" else "Couldn't copy it. Use Share instead.", Toast.LENGTH_SHORT).show()
            }
        }, icon = Icons.Rounded.ContentCopy)
        ChoiceChip("Share", false, {
            scope.launch {
                val ok = runCatching { ctx.startActivity(Intent.createChooser(shareManifest(ctx, name, text), "Share manifest")) }.isSuccess
                if (!ok) Toast.makeText(ctx, "Couldn't share it", Toast.LENGTH_SHORT).show()
            }
        }, icon = Icons.Rounded.Share)
    }
}

/** One scroll position shared by every manifest line, so the whole file pans sideways together. */
val LocalManifestScroll = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.ScrollState> { error("no scroll") }

private val tagRe = Regex("""(</?)([\w:.\-]+)|([\w:.\-]+)(=)("[^"]*")|(/?>)""")

@Composable
private fun ManifestLine(n: Int, line: String) {
    val tag = MaterialTheme.colorScheme.primary
    val attr = MaterialTheme.colorScheme.secondary
    val value = Auditly.colors.warning
    val muted = Auditly.colors.muted
    val styled = remember(line, tag) { highlight(line, tag, attr, value, muted) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        val hs = LocalManifestScroll.current
        Text(n.toString(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp), color = muted.copy(alpha = 0.6f), modifier = Modifier.width(34.dp), textAlign = TextAlign.End)
        Spacer(Modifier.width(10.dp))
        Text(styled, softWrap = false, maxLines = 1, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 17.sp),
            modifier = Modifier.weight(1f).horizontalScroll(hs))
    }
}

private fun highlight(line: String, tag: Color, attr: Color, value: Color, muted: Color): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in tagRe.findAll(line)) {
        append(line.substring(last, m.range.first))
        val g = m.groups
        when {
            g[1] != null -> { withStyle(SpanStyle(color = muted)) { append(g[1]!!.value) }; withStyle(SpanStyle(color = tag, fontWeight = FontWeight.Bold)) { append(g[2]!!.value) } }
            g[3] != null -> {
                val name = g[3]!!.value
                if (':' in name) { withStyle(SpanStyle(color = muted)) { append(name.substringBefore(':') + ":") }; withStyle(SpanStyle(color = attr)) { append(name.substringAfter(':')) } }
                else withStyle(SpanStyle(color = attr)) { append(name) }
                withStyle(SpanStyle(color = muted)) { append("=") }
                withStyle(SpanStyle(color = value)) { append(g[5]!!.value) }
            }
            else -> withStyle(SpanStyle(color = muted)) { append(m.value) }
        }
        last = m.range.last + 1
    }
    if (last < line.length) append(line.substring(last))
}
