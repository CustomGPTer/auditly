// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.auditly.data.AppAudit
import uk.jj.auditly.data.AppEntry
import uk.jj.auditly.data.AuditResult
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.data.ScanState
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly

private val filterGroups = listOf(
    PermGroup.LOCATION, PermGroup.CAMERA, PermGroup.MICROPHONE, PermGroup.CONTACTS, PermGroup.FILES, PermGroup.CALLS,
    PermGroup.MESSAGING, PermGroup.CALENDAR, PermGroup.SENSORS, PermGroup.NEARBY, PermGroup.SPECIAL, PermGroup.HEALTH
)

@Composable
fun AppsScreen(
    state: ScanState,
    audit: AuditResult?,
    trackers: Map<String, Set<String>>,
    filter: AppsFilter,
    onFilter: (AppsFilter) -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val r = state.result
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    val list = remember(r, filter, query, audit, trackers) { r?.filterApps(filter, query, audit, trackers) ?: emptyList() }
    val listState = rememberLazyListState()

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "Apps",
            subtitle = r?.let { "${list.size} shown · sorted by ${filter.sort.label.lowercase()}" },
            actions = {
                TopIcon(if (searching) Icons.Rounded.SearchOff else Icons.Rounded.Search, "Search", { searching = !searching; if (!searching) query = "" })
                Box {
                    TopIcon(Icons.AutoMirrored.Rounded.Sort, "Sort", { sortMenu = true })
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        SortBy.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label) },
                                leadingIcon = { if (s == filter.sort) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) else Spacer(Modifier.size(24.dp)) },
                                onClick = { onFilter(filter.copy(sort = s)); sortMenu = false }
                            )
                        }
                    }
                }
            }
        )
        SearchField(searching, query, { query = it }, "Search apps or package names")
        if (r == null) { repeat(8) { ShimmerRow() }; return@Column }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Scope.entries.forEach { s ->
                ChoiceChip(s.label, filter.scope == s, { onFilter(filter.copy(scope = s)) }, count = r.apps.count { inScope(it, s) })
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("Has trackers", filter.trackersOnly, { onFilter(filter.copy(trackersOnly = !filter.trackersOnly)) }, icon = Icons.Rounded.TrackChanges)
            filterGroups.forEach { g ->
                ChoiceChip(g.title, filter.group == g, { onFilter(filter.copy(group = if (filter.group == g) null else g)) }, icon = groupIcon(g))
            }
        }
        AnimatedVisibility(filter.permission != null || filter.source != null || filter.flag != null || filter.grade != null || filter.packages != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filter.permission?.let { p -> ActiveFilter("Has ${r.permDef(p).label.lowercase()}") { onFilter(filter.copy(permission = null)) } }
                filter.source?.let { s -> ActiveFilter(s.label) { onFilter(filter.copy(source = null)) } }
                filter.flag?.let { f -> ActiveFilter(f.title) { onFilter(filter.copy(flag = null)) } }
                filter.grade?.let { g -> ActiveFilter("Grade ${g.name}") { onFilter(filter.copy(grade = null)) } }
                filter.packages?.let { ActiveFilter(filter.packagesLabel ?: "Selected apps") { onFilter(filter.copy(packages = null, packagesLabel = null)) } }
            }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Rounded.SearchOff, "No apps match", "Try a different filter or search.")
            return@Column
        }
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp, top = 4.dp)) {
            itemsIndexed(list, key = { _, a -> a.packageName }) { i, a ->
                AppRow(r, a, audit?.get(a.packageName), Modifier.animateItem().enterStagger(i)) { onOpenApp(a.packageName) }
                if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 82.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun ActiveFilter(text: String, onClear: () -> Unit) {
    val c = MaterialTheme.colorScheme.primary
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.16f)).clickable(onClick = onClear).padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = c, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.Close, "Remove filter", tint = c, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun AppRow(r: ScanResult, a: AppEntry, au: AppAudit?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val groups = remember(a, r) { r.grantedGroups(a) }
    val n = remember(a, r) { r.sensitiveGranted(a) }
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(a.packageName, 46.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (a.isSystem) { Spacer(Modifier.width(6.dp)); Pill("Built-in", Auditly.colors.muted) }
                if (!a.enabled) { Spacer(Modifier.width(6.dp)); Pill("Disabled", Auditly.colors.muted) }
            }
            val tn = au?.trackers?.size ?: 0
            Text("${a.source.short} · Updated ${fmtMonth(a.lastUpdate)}" + if (tn > 0) " · $tn tracker${if (tn == 1) "" else "s"}" else "", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1)
            if (groups.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    groups.take(2).forEach { g -> GroupDot(g) }
                    if (groups.size > 2) Pill("+${groups.size - 2}", Auditly.colors.muted)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        if (au != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GradeBadge(au.grade, 40.dp)
            Text("${au.score}", style = MaterialTheme.typography.labelSmall, color = Auditly.colors.muted)
        } else AccessBadge(n)
    }
}

@Composable
private fun GroupDot(g: PermGroup) {
    val c = when (g) {
        PermGroup.LOCATION, PermGroup.CAMERA, PermGroup.MICROPHONE -> Auditly.colors.danger
        PermGroup.CONTACTS, PermGroup.MESSAGING, PermGroup.CALLS -> Auditly.colors.warning
        PermGroup.SPECIAL -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }
    Pill(g.title.substringBefore(" &").substringBefore(" "), c, icon = groupIcon(g))
}

@Composable
fun AccessBadge(n: Int) {
    val c = when {
        n == 0 -> Auditly.colors.safe
        n <= 3 -> MaterialTheme.colorScheme.secondary
        n <= 7 -> Auditly.colors.warning
        else -> Auditly.colors.danger
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(c.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text(n.toString(), color = c, style = MaterialTheme.typography.titleMedium)
        }
        Text("access", style = MaterialTheme.typography.labelSmall, color = Auditly.colors.muted)
    }
}
