// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.components

import android.provider.Settings
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uk.jj.auditly.data.IconProvider
import uk.jj.auditly.data.InstallSource
import uk.jj.auditly.data.PermGroup
import uk.jj.auditly.data.Protection
import uk.jj.auditly.ui.theme.Auditly
import kotlin.math.roundToInt

val LocalIcons = staticCompositionLocalOf<IconProvider> { error("No icon provider") }

/** True when the person has switched animations off in Android settings. */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

@Composable
fun AppIcon(pkg: String, size: Dp, modifier: Modifier = Modifier) {
    val icons = LocalIcons.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bmp: ImageBitmap? by produceState(icons.cached(pkg, px), pkg, px) { if (value == null) value = icons.icon(pkg, px) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, contentDescription = null, modifier = Modifier.size(size))
        else Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Auditly.colors.chip))
    }
}

fun groupIcon(g: PermGroup): ImageVector = when (g) {
    PermGroup.SPECIAL -> Icons.Rounded.AdminPanelSettings
    PermGroup.LOCATION -> Icons.Rounded.MyLocation
    PermGroup.CAMERA -> Icons.Rounded.PhotoCamera
    PermGroup.MICROPHONE -> Icons.Rounded.Mic
    PermGroup.CONTACTS -> Icons.Rounded.Contacts
    PermGroup.CALLS -> Icons.Rounded.Call
    PermGroup.MESSAGING -> Icons.Rounded.Sms
    PermGroup.CALENDAR -> Icons.Rounded.CalendarMonth
    PermGroup.FILES -> Icons.Rounded.Folder
    PermGroup.SENSORS -> Icons.Rounded.MonitorHeart
    PermGroup.HEALTH -> Icons.Rounded.HealthAndSafety
    PermGroup.NEARBY -> Icons.Rounded.SettingsBluetooth
    PermGroup.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    PermGroup.NETWORK -> Icons.Rounded.Language
    PermGroup.SYSTEM -> Icons.Rounded.Tune
    PermGroup.OTHER -> Icons.Rounded.Extension
}

fun sourceIcon(s: InstallSource): ImageVector = when (s) {
    InstallSource.PLAY -> Icons.Rounded.Shop
    InstallSource.OEM -> Icons.Rounded.Storefront
    InstallSource.OTHER_STORE -> Icons.Rounded.LocalMall
    InstallSource.SIDELOADED -> Icons.Rounded.InstallMobile
    InstallSource.ADB -> Icons.Rounded.Terminal
    InstallSource.PREINSTALLED -> Icons.Rounded.PhoneAndroid
    InstallSource.UNKNOWN -> Icons.Rounded.HelpOutline
}

@Composable
fun protectionColor(p: Protection): Color = when (p) {
    Protection.DANGEROUS -> Auditly.colors.danger
    Protection.SPECIAL -> MaterialTheme.colorScheme.tertiary
    Protection.SIGNATURE, Protection.INTERNAL -> Auditly.colors.info
    Protection.NORMAL -> Auditly.colors.safe
    Protection.UNKNOWN -> Auditly.colors.muted
}

/** Text that shrinks a little when it has to, instead of being cut off or splitting a word. */
@Composable
fun FitText(
    text: String, style: androidx.compose.ui.text.TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1,
    align: androidx.compose.ui.text.style.TextAlign? = null, min: androidx.compose.ui.unit.TextUnit = 8.sp,
) {
    Text(
        text, modifier, color = color, style = style.copy(lineHeight = 1.25.em), textAlign = align, maxLines = maxLines, softWrap = maxLines > 1, overflow = TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = min, maxFontSize = style.fontSize, stepSize = 0.25.sp),
    )
}

/** Small rounded label. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, filled: Boolean = false) {
    val bg = if (filled) color else color.copy(alpha = if (Auditly.colors.isDark) 0.14f else 0.11f)
    val fg = if (filled) Color.White else color
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.2.sp), maxLines = 1)
    }
}

@Composable
fun ProtectionPill(p: Protection) = Pill(p.label, protectionColor(p))

/** Card used everywhere: soft surface, hairline border, press-scale. */
@Composable
fun AuditCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "press")
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Auditly.colors.card)
            .border(1.dp, Auditly.colors.cardStroke, shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = src, indication = androidx.compose.material3.ripple(), onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 18.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp), color = Auditly.colors.muted, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** A bar that grows in from zero, with a soft glow. */
@Composable
fun GrowBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp, delayMs: Int = 0) {
    val reduce = LocalReduceMotion.current
    val anim = remember { Animatable(if (reduce) fraction else 0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(if (reduce) 0 else 900, delayMillis = delayMs, easing = FastOutSlowInEasing)) }
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(modifier.fillMaxWidth().height(height).drawBehind {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * anim.value
        if (w > 0f) drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color), endX = w), size = size.copy(width = w.coerceAtLeast(size.height)), cornerRadius = r)
    })
}

/** A number that counts up. */
@Composable
fun CountUp(target: Int, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified, modifier: Modifier = Modifier, durationMs: Int = 1100) {
    val reduce = LocalReduceMotion.current
    val anim = remember { Animatable(if (reduce) target.toFloat() else 0f) }
    LaunchedEffect(target) { anim.animateTo(target.toFloat(), tween(if (reduce) 0 else durationMs, easing = FastOutSlowInEasing)) }
    Text(anim.value.roundToInt().toString(), style = style, color = color, modifier = modifier)
}

/** Fade-and-rise entry for list items; only the first screenful animates. */
fun Modifier.enterStagger(index: Int, enabled: Boolean = true): Modifier =
    if (!enabled || index > 14) this else this.composed {
        val reduce = LocalReduceMotion.current
        val a = remember { Animatable(if (reduce) 1f else 0f) }
        LaunchedEffect(Unit) { a.animateTo(1f, tween(420, delayMillis = 35 * index, easing = FastOutSlowInEasing)) }
        Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 28.dp.toPx() }
    }

/** Shimmer placeholder row while loading. */
@Composable
fun ShimmerRow(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    val base = Auditly.colors.chip
    val hi = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).shimmer(x, base, hi))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.55f).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer(x, base, hi))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(RoundedCornerShape(5.dp)).shimmer(x, base, hi))
        }
    }
}

private fun Modifier.shimmer(x: Float, base: Color, hi: Color) = drawBehind {
    val w = size.width
    drawRect(Brush.linearGradient(listOf(base, hi, base), start = Offset(w * x - w, 0f), end = Offset(w * x, size.height)))
}

@Composable
fun IconBubble(icon: ImageVector, tint: Color, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(tint.copy(alpha = if (Auditly.colors.isDark) 0.15f else 0.12f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f)) }
}

/** One label/value line used in detail cards. */
@Composable
fun InfoLine(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified) {
    Row(modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, modifier = Modifier.width(130.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = valueColor, modifier = Modifier.weight(1f))
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        RadarPulse(Modifier.size(150.dp)) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Gently pulsing radar rings behind a centred icon. */
@Composable
fun RadarPulse(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduce = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "p")
    val c = MaterialTheme.colorScheme.primary
    Box(modifier.drawBehind {
        val maxR = size.minDimension / 2
        for (k in 0..2) {
            val f = if (reduce) (k + 1) / 3f else ((p + k / 3f) % 1f)
            drawCircle(c.copy(alpha = (1f - f) * 0.35f), radius = maxR * (0.3f + 0.7f * f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
        drawCircle(c.copy(alpha = 0.10f), radius = maxR * 0.3f)
    }, contentAlignment = Alignment.Center) { content() }
}

/** Filter chip that animates its selected state. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null, count: Int? = null) {
    val primary = MaterialTheme.colorScheme.primary
    val bg by androidx.compose.animation.animateColorAsState(if (selected) primary.copy(alpha = 0.18f) else Auditly.colors.chip, label = "bg")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) primary else MaterialTheme.colorScheme.onSurface, label = "fg")
    val stroke by androidx.compose.animation.animateColorAsState(if (selected) primary.copy(alpha = 0.6f) else Color.Transparent, label = "st")
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).border(1.dp, stroke, RoundedCornerShape(50)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) { Spacer(Modifier.width(6.dp)); Text(count.toString(), color = fg.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** Remembers whether an entry animation has already played on this screen. */
@Composable
fun rememberPlayedOnce(key: String): androidx.compose.runtime.MutableState<Boolean> = rememberSaveable(key) { mutableStateOf(false) }

@Composable
fun gradeColor(g: uk.jj.auditly.data.Grade): Color = when (g) {
    uk.jj.auditly.data.Grade.A -> Auditly.colors.safe
    uk.jj.auditly.data.Grade.B -> MaterialTheme.colorScheme.primary
    uk.jj.auditly.data.Grade.C -> Color(0xFFE9C23B)
    uk.jj.auditly.data.Grade.D -> Auditly.colors.warning
    uk.jj.auditly.data.Grade.F -> Auditly.colors.danger
}

/** Rounded-square letter grade. Shows a soft placeholder while unknown. */
@Composable
fun GradeBadge(grade: uk.jj.auditly.data.Grade?, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val c = grade?.let { gradeColor(it) } ?: Auditly.colors.muted
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(c.copy(alpha = if (Auditly.colors.isDark) 0.16f else 0.13f))
            .border(1.dp, c.copy(alpha = 0.45f), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        Text(grade?.name ?: "·", color = c, style = MaterialTheme.typography.titleLarge.copy(fontSize = with(LocalDensity.current) { (size * 0.48f).toSp() }, fontWeight = FontWeight.ExtraBold))
    }
}

/** Animated ring that sweeps round to the score, with the number counting up in the middle. */
@Composable
fun ScoreRing(score: Int?, size: Dp, stroke: Dp = 10.dp, modifier: Modifier = Modifier, onDark: Boolean = false, label: String? = null) {
    val reduce = LocalReduceMotion.current
    val anim = remember { Animatable(0f) }
    LaunchedEffect(score) { if (score != null) anim.animateTo(score / 100f, tween(if (reduce) 0 else 1400, easing = FastOutSlowInEasing)) }
    val g = score?.let { uk.jj.auditly.data.Grade.of(it) }
    val c = g?.let { gradeColor(it) } ?: Auditly.colors.muted
    val track = if (onDark) Color.White.copy(alpha = 0.10f) else MaterialTheme.colorScheme.outlineVariant
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val s = stroke.toPx()
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 135f, 270f, false, tl, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(s, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            val sweep = 270f * anim.value
            if (sweep > 0f) {
                drawArc(c.copy(alpha = 0.25f), 135f, sweep, false, tl, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(s * 2.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawArc(Brush.sweepGradient(listOf(c.copy(alpha = 0.7f), c, c.copy(alpha = 0.7f))), 135f, sweep, false, tl, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(s, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (score == null) "—" else (anim.value * 100).roundToInt().toString(),
                style = MaterialTheme.typography.displaySmall.copy(fontSize = with(LocalDensity.current) { (size * 0.30f).toSp() }, fontWeight = FontWeight.ExtraBold),
                color = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface)
            // Kept to the gap inside the ring, whatever text size the phone is set to.
            FitText(label ?: g?.label ?: "Checking", MaterialTheme.typography.labelMedium.copy(fontSize = with(LocalDensity.current) { (size * 0.085f).coerceAtLeast(10.dp).toSp() }), c,
                Modifier.widthIn(max = size * 0.56f), align = androidx.compose.ui.text.style.TextAlign.Center, min = 6.sp)
        }
    }
}
