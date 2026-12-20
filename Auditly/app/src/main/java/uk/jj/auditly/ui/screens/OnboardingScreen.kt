// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.jj.auditly.ui.components.IconBubble
import uk.jj.auditly.ui.components.RadarPulse
import uk.jj.auditly.ui.theme.Auditly
import kotlin.math.absoluteValue

private data class Point(val icon: ImageVector, val title: String, val body: String)
private data class Page(val icon: ImageVector, val title: String, val lead: String, val points: List<Point>)

private val pages = listOf(
    Page(
        Icons.Rounded.Shield, "Your private app audit",
        "Auditly checks every app on your phone and tells you, in plain English, what each one can see and do.",
        listOf(
            Point(Icons.Rounded.Apps, "Every app", "Including the ones that came with the phone."),
            Point(Icons.Rounded.Translate, "Plain English", "What each permission allows, how it can be misused, and who normally needs it."),
            Point(Icons.Rounded.Code, "Full detail", "Certificates, components and the full manifest for anyone who wants to dig deeper."),
        )
    ),
    Page(
        Icons.Rounded.CloudOff, "Nothing leaves your phone",
        "Auditly has no internet permission at all, so it physically cannot send your data anywhere.",
        listOf(
            Point(Icons.Rounded.WifiOff, "No internet", "You can check: Settings › Apps › Auditly shows no network access."),
            Point(Icons.Rounded.Block, "No ads, no tracking", "No analytics, no account and no sign-in."),
            Point(Icons.Rounded.Lock, "Stays on the phone", "Everything Auditly works out is kept on this phone only."),
        )
    ),
    Page(
        Icons.Rounded.VerifiedUser, "What Auditly needs, and why",
        "So nothing comes as a surprise. You won't see a pop-up for any of these.",
        listOf(
            Point(Icons.Rounded.FormatListBulleted, "See your installed apps", "Needed to list your apps and read the permissions they ask for. Android grants it automatically, and the list never leaves the phone."),
            Point(Icons.Rounded.DeleteOutline, "Ask to uninstall", "Only used when you tap Uninstall. Android always asks you to confirm."),
            Point(Icons.Rounded.ToggleOff, "Optional extras", "Anything extra is optional and only asked for when you switch that feature on, with a plain explanation first. You can always say no and keep using everything else."),
        )
    ),
)

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onFinish) { Text("Skip") }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { index ->
            val page = pages[index]
            val offset = ((pager.currentPage - index) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)
                    .graphicsLayer { alpha = 1f - offset * 0.6f; translationX = offset * 60f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(12.dp))
                RadarPulse(Modifier.size(170.dp)) {
                    Box(
                        Modifier.size(84.dp).clip(RoundedCornerShape(28.dp))
                            .background(Brush.linearGradient(listOf(Auditly.colors.glowA, Auditly.colors.glowB))),
                        contentAlignment = Alignment.Center
                    ) { Icon(page.icon, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp)) }
                }
                Spacer(Modifier.height(18.dp))
                Text(page.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(page.lead, style = MaterialTheme.typography.bodyLarge, color = Auditly.colors.muted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                page.points.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
                        IconBubble(p.icon, MaterialTheme.colorScheme.primary, 42.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(p.body, style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size) { i ->
                    val selected = pager.currentPage == i
                    val w by animateDpAsState(if (selected) 26.dp else 8.dp, label = "w")
                    val c by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, label = "c")
                    Box(Modifier.height(8.dp).width(w).clip(RoundedCornerShape(50)).background(c))
                }
            }
            val last = pager.currentPage == pages.lastIndex
            Button(
                onClick = { if (last) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                shape = RoundedCornerShape(50),
                contentPadding = ButtonDefaults.ContentPadding.let { androidx.compose.foundation.layout.PaddingValues(horizontal = 26.dp, vertical = 14.dp) }
            ) {
                Text(if (last) "Start audit" else "Next", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(6.dp))
                Icon(if (last) Icons.Rounded.Radar else Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
            }
        }
    }
}
