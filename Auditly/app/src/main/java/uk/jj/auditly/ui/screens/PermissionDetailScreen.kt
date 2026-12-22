// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.content.ClipData
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uk.jj.auditly.data.AppEntry
import uk.jj.auditly.data.PermissionCatalog
import uk.jj.auditly.data.Protection
import uk.jj.auditly.data.ScanResult
import uk.jj.auditly.ui.components.*
import uk.jj.auditly.ui.theme.Auditly

@Composable
fun PermissionDetailScreen(r: ScanResult, name: String, defaultScope: Scope, onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    val d = remember(name) { r.permDef(name) }
    val insight = remember(name) { PermissionCatalog.insight(name) }
    val requesters = remember(name) { r.requesters[name].orEmpty() }
    val declarers = remember(name) { r.declarers[name].orEmpty() }
    var scope by rememberSaveable(defaultScope) { mutableStateOf(defaultScope) }
    var showOn by rememberSaveable { mutableStateOf(true) }
    val inScope = requesters.filter { inScope(it, scope) }
    val on = inScope.filter { name in it.grantedNames }.sortedBy { it.label.lowercase() }
    val off = inScope.filterNot { name in it.grantedNames }.sortedBy { it.label.lowercase() }
    val userControlled = d.protection.userControlled
    val ctx = LocalContext.current
    val clip = LocalClipboard.current
    val cs = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        TopBar("Permission", subtitle = d.shortName, onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                val c = protectionColor(d.protection)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(c.copy(alpha = 0.20f), Auditly.colors.card)))) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(groupIcon(d.group), c, 56.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.label, style = MaterialTheme.typography.titleLarge)
                                Row(
                                    Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        cs.launch { clip.setClipEntry(ClipEntry(ClipData.newPlainText("Permission", d.name))) }
                                        Toast.makeText(ctx, "Permission name copied", Toast.LENGTH_SHORT).show()
                                    }.padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(d.name, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp), color = Auditly.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Rounded.ContentCopy, "Copy", tint = Auditly.colors.muted, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProtectionPill(d.protection)
                            if (d.protection == Protection.DANGEROUS) Pill("Pop-up to allow", MaterialTheme.colorScheme.secondary)
                            if (d.protection == Protection.SPECIAL) Pill("Switched on in Settings", MaterialTheme.colorScheme.secondary)
                            if (!userControlled) Pill("Granted automatically", Auditly.colors.muted)
                            if (d.group.title != d.protection.label) Pill(d.group.title, Auditly.colors.muted)
                            insight?.let { Pill(listOf("Low risk", "Moderate risk", "High risk", "Very high risk")[it.risk], listOf(Auditly.colors.safe, MaterialTheme.colorScheme.secondary, Auditly.colors.warning, Auditly.colors.danger)[it.risk]) }
                        }
                    }
                }
            }
            item {
                SectionTitle("In plain English")
                AuditCard {
                    if (insight != null) {
                        Explain("What it allows", insight.what)
                        Explain("How it can be misused", insight.misuse)
                        Explain("Who normally needs it", insight.normal)
                    }
                    Explain("What Android says", d.androidDescription ?: "Android gives no description for this permission.")
                }
            }
            item {
                SectionTitle("How many apps have it")
                AuditCard {
                    UsageBar("Your apps", requesters.filter { it.isUser }, name, protectionColor(d.protection), userControlled)
                    Spacer(Modifier.height(14.dp))
                    UsageBar("Built-in apps", requesters.filter { it.isSystem }, name, protectionColor(d.protection), userControlled)
                }
            }
            item {
                SectionTitle("Defined by")
                AuditCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                    if (declarers.isEmpty()) {
                        Text(if (d.isPlatform) "Android itself" else (d.declaredBy ?: "Not defined on this phone"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp))
                    } else declarers.forEach { a -> MiniAppRow(a, null) { onOpenApp(a.packageName) } }
                }
            }
            item {
                SectionTitle("Apps asking for it · ${requesters.size}")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Scope.entries.forEach { s -> ChoiceChip(s.label, scope == s, { scope = s }) }
                }
                Spacer(Modifier.height(8.dp))
                if (userControlled) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("On", showOn, { showOn = true }, icon = Icons.Rounded.ToggleOn, count = on.size)
                    ChoiceChip("Off", !showOn, { showOn = false }, icon = Icons.Rounded.ToggleOff, count = off.size)
                }
                Spacer(Modifier.height(8.dp))
            }
            val list = if (!userControlled) inScope.sortedBy { it.label.lowercase() } else if (showOn) on else off
            if (list.isEmpty()) item { Text("No apps here.", style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, modifier = Modifier.padding(8.dp)) }
            itemsIndexed(list, key = { _, a -> a.packageName }) { i, a ->
                MiniAppRow(a, if (!userControlled) null else name in a.grantedNames, Modifier.animateItem().enterStagger(i)) { onOpenApp(a.packageName) }
                if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun UsageBar(label: String, apps: List<AppEntry>, name: String, color: Color, userControlled: Boolean) {
    val on = apps.count { name in it.grantedNames }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(if (userControlled) "$on on · ${apps.size} asking" else "${apps.size} apps", style = MaterialTheme.typography.labelMedium, color = Auditly.colors.muted)
    }
    Spacer(Modifier.height(8.dp))
    GrowBar(if (apps.isEmpty()) 0f else on / apps.size.toFloat(), color, height = 8.dp)
}

@Composable
private fun MiniAppRow(a: AppEntry, granted: Boolean?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(a.packageName, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (a.isSystem) { Spacer(Modifier.width(6.dp)); Pill("Built-in", Auditly.colors.muted) }
            }
            Text(a.packageName, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when (granted) {
            true -> Pill("On", Auditly.colors.danger, filled = true)
            false -> Pill("Off", Auditly.colors.safe)
            null -> {}
        }
    }
}
