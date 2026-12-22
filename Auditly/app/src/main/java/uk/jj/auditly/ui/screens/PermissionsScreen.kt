// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.auditly.data.PermDef
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.Protection
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.data.ScanState
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly

data class PermStat(val def: PermDef, val asking: Int, val granted: Int)

fun ScanResult.permStats(scope: Scope, kinds: Set<Protection>?): List<PermStat> =
    requesters.mapNotNull { (name, apps) ->
        val d = permDef(name)
        if (kinds != null && d.protection !in kinds) return@mapNotNull null
        val inS = apps.filter { inScope(it, scope) }
        if (inS.isEmpty()) null else PermStat(d, inS.size, inS.count { name in it.grantedNames })
    }

private enum class KindFilter(val label: String, val kinds: Set<Protection>?) {
    ALL("Everything", null),
    SENSITIVE("Sensitive", setOf(Protection.DANGEROUS, Protection.SPECIAL)),
    DANGEROUS("Dangerous", setOf(Protection.DANGEROUS)),
    SPECIAL("Special access", setOf(Protection.SPECIAL)),
    NORMAL("Automatic", setOf(Protection.NORMAL, Protection.SIGNATURE, Protection.INTERNAL, Protection.UNKNOWN)),
}

@Composable
fun PermissionsScreen(state: ScanState, defaultScope: Scope, onOpenPermission: (String) -> Unit, initialExpanded: Set<String> = emptySet()) {
    val r = state.result
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable(defaultScope) { mutableStateOf(defaultScope) }
    var kind by rememberSaveable { mutableStateOf(KindFilter.ALL) }
    var expanded by rememberSaveable { mutableStateOf(initialExpanded) }
    val stats = remember(r, scope, kind) { r?.permStats(scope, kind.kinds) ?: emptyList() }
    val q = query.trim().lowercase()
    val shown = remember(stats, q) {
        if (q.isEmpty()) stats else stats.filter { it.def.name.lowercase().contains(q) || it.def.label.lowercase().contains(q) || it.def.group.title.lowercase().contains(q) }
    }
    val byGroup = remember(shown) { shown.groupBy { it.def.group }.toSortedMap(compareBy { it.ordinal }) }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            "Permissions",
            subtitle = r?.let { "${byGroup.size} groups · ${shown.size} permissions in use" },
            actions = { TopIcon(if (searching) Icons.Rounded.SearchOff else Icons.Rounded.Search, "Search", { searching = !searching; if (!searching) query = "" }) }
        )
        SearchField(searching, query, { query = it }, "Search e.g. camera or READ_SMS")
        if (r == null) { repeat(8) { ShimmerRow() }; return@Column }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Scope.entries.forEach { s -> ChoiceChip(s.label, scope == s, { scope = s }) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindFilter.entries.forEach { k -> ChoiceChip(k.label, kind == k, { kind = k }) }
        }
        if (shown.isEmpty()) { EmptyState(Icons.Rounded.SearchOff, "Nothing matches", "Try another search or filter."); return@Column }
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp)) {
            var idx = 0
            byGroup.forEach { (g, list) ->
                val i = idx++
                val open = q.isNotEmpty() || g.name in expanded
                item(key = g.name) {
                    GroupCard(g, list.sortedByDescending { it.asking }, open, Modifier.padding(bottom = 10.dp).enterStagger(i),
                        onToggle = { expanded = if (g.name in expanded) expanded - g.name else expanded + g.name },
                        onOpenPermission = onOpenPermission)
                }
            }
        }
    }
}

@Composable
private fun GroupCard(g: PermGroup, list: List<PermStat>, open: Boolean, modifier: Modifier, onToggle: () -> Unit, onOpenPermission: (String) -> Unit) {
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "rot")
    AuditCard(modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBubble(groupIcon(g), if (g.sensitive) MaterialTheme.colorScheme.primary else Auditly.colors.muted, 42.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Pill(list.size.toString(), MaterialTheme.colorScheme.secondary)
                }
                Text(g.blurb, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ExpandMore, null, tint = Auditly.colors.muted, modifier = Modifier.graphicsLayer { rotationZ = rot })
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                list.forEachIndexed { i, s ->
                    PermStatRow(s, Modifier.clickable { onOpenPermission(s.def.name) }, i * 40)
                    if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
fun PermStatRow(s: PermStat, modifier: Modifier = Modifier, delay: Int = 0) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.def.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(s.def.shortName, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp), color = Auditly.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            ProtectionPill(s.def.protection)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GrowBar(if (s.asking == 0) 0f else s.granted / s.asking.toFloat(), protectionColor(s.def.protection), Modifier.weight(1f), delayMs = delay.coerceAtMost(600))
            Spacer(Modifier.width(10.dp))
            Text("${s.granted}/${s.asking}", style = MaterialTheme.typography.labelMedium, color = Auditly.colors.muted)
        }
    }
}
