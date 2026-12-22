// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.auditly.data.ScanState
import uk.jj.auditly.ui.components.FitText
import uk.jj.auditly.ui.components.LocalIcons
import uk.jj.auditly.ui.theme.Manrope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val Teal = Color(0xFF2EE6C5)
private val Cyan = Color(0xFF38BDF8)
private val Night = Color(0xFF04070E)
private val Deep = Color(0xFF0A1630)
private val Soft = Color(0xFF93A0B8)
private val Smooth = CubicBezierEasing(0.2f, 0f, 0f, 1f)

const val OPENING_MS = 3500

private fun seg(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun ease(x: Float) = Smooth.transform(x)

/** Blip positions on the radar: angle (degrees from 12 o'clock, clockwise), radius fraction. */
private val blips = listOf(
    24f to 0.86f, 62f to 0.74f, 100f to 0.90f, 138f to 0.78f, 172f to 0.88f,
    208f to 0.74f, 246f to 0.90f, 282f to 0.76f, 318f to 0.88f, 348f to 0.76f
)

/**
 * The 3.5-second opening: radar rings bloom, a shield draws itself, the sweep finds your apps,
 * then the name settles in. Tap anywhere to skip.
 */
@Composable
fun OpeningScreen(
    scan: ScanState,
    packages: List<String>,
    onDone: () -> Unit,
    frozenProgress: Float? = null,
    score: Int? = null,
) {
    val progress = remember { Animatable(frozenProgress ?: 0f) }
    LaunchedEffect(frozenProgress) {
        if (frozenProgress == null) {
            progress.animateTo(1f, tween(OPENING_MS, easing = LinearEasing))
            onDone()
        }
    }
    val icons = LocalIcons.current
    // A splash, not reading matter: very large text settings would push the name off a small screen.
    val real = LocalDensity.current
    val density = Density(real.density, real.fontScale.coerceAtMost(if (LocalConfiguration.current.screenWidthDp < 360) 1f else 1.15f))
    val iconPx = with(density) { 30.dp.roundToPx() }
    val bitmaps: List<ImageBitmap?> by produceState(List(blips.size) { null as ImageBitmap? }, packages) {
        value = packages.take(blips.size).map { icons.icon(it, iconPx) } + List((blips.size - packages.size).coerceAtLeast(0)) { null }
    }
    val t = frozenProgress ?: progress.value
    val exit = ease(seg(t, 0.92f, 1f))

    CompositionLocalProvider(LocalDensity provides density) { BoxWithConstraints(
        Modifier.fillMaxSize().background(Night)
            .clickable(remember { MutableInteractionSource() }, indication = null) { onDone() }
            .graphicsLayer { alpha = 1f - exit; scaleX = 1f + 0.06f * exit; scaleY = 1f + 0.06f * exit }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        // Leave room for the name, the line under it, the three labels and the scan status, then fit the radar above.
        val below = with(density) { 36.dp.toPx() + 60.sp.toPx() + 6.dp.toPx() + 21.sp.toPx() + 18.dp.toPx() + 30.sp.toPx() + 24.dp.toPx() + 90.dp.toPx() }
        val room = h - below
        val r = min(min(w, h) * 0.40f, room * 0.47f).coerceAtLeast(with(density) { 44.dp.toPx() })
        val cy = min(h * 0.40f, room - r).coerceAtLeast(r)
        val labels = room >= with(density) { 80.dp.toPx() }

        Canvas(Modifier.fillMaxSize()) { drawRadar(t, Offset(w / 2, cy), r, bitmaps, iconPx) }

        // Wordmark: letters rise in one by one.
        val wordTop = with(density) { (cy + r).toDp() + 36.dp }
        Column(Modifier.fillMaxWidth().padding(top = wordTop), horizontalAlignment = Alignment.CenterHorizontally) {
            Row {
                "Auditly".forEachIndexed { i, ch ->
                    val k = ease(seg(t, 0.50f + i * 0.028f, 0.66f + i * 0.028f))
                    Text(
                        ch.toString(),
                        style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, letterSpacing = (1.5 + 6 * (1 - k)).sp),
                        color = Color.White,
                        modifier = Modifier.graphicsLayer { alpha = k; translationY = (1 - k) * 36f }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val tag = ease(seg(t, 0.68f, 0.80f))
            FitText(
                "Every app. Every permission. In plain English.",
                TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 15.sp),
                Soft, Modifier.padding(horizontal = 16.dp).graphicsLayer { alpha = tag; translationY = (1 - tag) * 18f }
            )
            Spacer(Modifier.height(18.dp))
            if (labels) Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("On-device", "No internet", "No tracking").forEachIndexed { i, s ->
                    val k = ease(seg(t, 0.74f + i * 0.03f, 0.84f + i * 0.03f))
                    Text(
                        s, style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.4.sp),
                        color = Teal, maxLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = k; scaleX = 0.9f + 0.1f * k; scaleY = 0.9f + 0.1f * k }
                            .clip(RoundedCornerShape(50)).background(Teal.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Live scan status at the bottom.
        val st = ease(seg(t, 0.18f, 0.32f))
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 36.dp).graphicsLayer { alpha = st },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val total = scan.result?.apps?.size ?: scan.total
            val done = if (scan.result != null) total else scan.done
            val label = when {
                total == 0 -> "Preparing on-device scan"
                scan.result != null && score != null -> "$total apps audited  ·  privacy score $score"
                scan.result != null -> "$total apps audited"
                else -> "Scanning apps  $done / $total"
            }
            Text(label, style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.6.sp), color = Soft)
            Spacer(Modifier.height(10.dp))
            val frac = if (total == 0) 0f else done / total.toFloat()
            Canvas(Modifier.width(160.dp).height(3.dp)) {
                drawRoundRect(Color.White.copy(alpha = 0.08f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                drawRoundRect(Brush.horizontalGradient(listOf(Teal, Cyan)), size = Size(size.width * frac, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f))
            }
        }
    } }
}

private fun DrawScope.drawRadar(t: Float, c: Offset, r: Float, icons: List<ImageBitmap?>, iconPx: Int) {
    // Backdrop glow.
    drawRect(Brush.verticalGradient(listOf(Night, Deep, Night)))
    val glow = ease(seg(t, 0f, 0.6f))
    drawCircle(Brush.radialGradient(listOf(Teal.copy(alpha = 0.20f * glow), Color.Transparent), center = c, radius = r * 1.7f), radius = r * 1.7f, center = c)

    // Faint dot grid.
    val gridA = 0.07f * ease(seg(t, 0f, 0.3f))
    if (gridA > 0f) {
        val step = 26.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) { drawCircle(Color.White.copy(alpha = gridA), 1.2f, Offset(x, y)); x += step }
            y += step
        }
    }

    // Rings bloom outwards.
    val ringFr = floatArrayOf(0.30f, 0.52f, 0.74f, 0.96f)
    ringFr.forEachIndexed { i, f ->
        val k = ease(seg(t, 0.02f + i * 0.05f, 0.30f + i * 0.05f))
        if (k > 0f) drawCircle(Teal.copy(alpha = 0.10f + 0.10f * (i == 3).toInt()), radius = r * f * (0.7f + 0.3f * k), center = c, style = Stroke(1.2.dp.toPx()), alpha = k)
    }
    // Crosshair.
    val ch = ease(seg(t, 0.10f, 0.35f))
    if (ch > 0f) {
        val len = r * 0.96f * ch
        drawLine(Teal.copy(alpha = 0.10f), Offset(c.x - len, c.y), Offset(c.x + len, c.y), 1.dp.toPx())
        drawLine(Teal.copy(alpha = 0.10f), Offset(c.x, c.y - len), Offset(c.x, c.y + len), 1.dp.toPx())
    }

    // Sweep: one and a half turns between 15% and 88%.
    val sweepK = seg(t, 0.15f, 0.88f)
    val sweepAlpha = seg(t, 0.15f, 0.22f) * (1f - seg(t, 0.82f, 0.90f))
    val angle = -90f + 540f * FastOutSlowInEasing.transform(sweepK)
    if (sweepAlpha > 0f) {
        rotate(angle, c) {
            drawCircle(
                Brush.sweepGradient(0f to Color.Transparent, 0.80f to Color.Transparent, 0.995f to Teal.copy(alpha = 0.42f), 1f to Color.Transparent, center = c),
                radius = r * 0.96f, center = c, alpha = sweepAlpha
            )
            drawLine(Brush.linearGradient(listOf(Teal.copy(alpha = 0.05f), Teal), c, Offset(c.x + r * 0.96f, c.y)), c, Offset(c.x + r * 0.96f, c.y), 2.dp.toPx(), cap = StrokeCap.Round, alpha = sweepAlpha)
        }
    }
    // Blips appear as the sweep passes them; real app icons where we have them.
    val travelled = 540f * FastOutSlowInEasing.transform(sweepK)
    blips.forEachIndexed { i, (deg, rf) ->
        if (travelled < deg) return@forEachIndexed
        val since = ((travelled - deg) / 160f).coerceIn(0f, 1f)
        val fade = 1f - seg(t, 0.86f, 0.93f)
        val a = (deg - 90f) * (PI / 180f).toFloat()
        val p = Offset(c.x + cos(a) * r * rf, c.y + sin(a) * r * rf)
        // ping ring
        drawCircle(Teal.copy(alpha = (1f - since) * 0.6f * fade), radius = 8.dp.toPx() + since * 22.dp.toPx(), center = p, style = Stroke(1.5.dp.toPx()))
        val pop = ease((since * 2.5f).coerceAtMost(1f))
        val bmp = icons.getOrNull(i)
        if (bmp != null) {
            val s = iconPx * (0.6f + 0.4f * pop)
            withTransform({ translate(p.x - s / 2, p.y - s / 2) }) {
                drawImage(bmp, dstSize = IntSize(s.roundToInt(), s.roundToInt()), dstOffset = IntOffset.Zero, alpha = pop * fade)
            }
        } else {
            drawCircle(Teal.copy(alpha = 0.25f * fade), 9.dp.toPx() * pop, p)
            drawCircle(Teal.copy(alpha = fade), 4.dp.toPx() * pop, p)
        }
    }

    // Shield draws itself, fills, then a tick.
    val sh = r * 0.58f
    val shield = shieldPath(c, sh)
    val draw = ease(seg(t, 0.10f, 0.48f))
    val bump = seg(t, 0.56f, 0.70f).let { 1f + 0.07f * sin(it * PI.toFloat()) }
    scale(bump, c) {
        val fill = ease(seg(t, 0.40f, 0.62f))
        if (fill > 0f) {
            drawPath(shield, Brush.verticalGradient(listOf(Teal.copy(alpha = 0.30f), Cyan.copy(alpha = 0.10f)), startY = c.y - sh, endY = c.y + sh), alpha = fill)
        }
        if (draw > 0f) {
            val part = partialPath(shield, draw)
            drawPath(part, Teal.copy(alpha = 0.12f), style = Stroke(14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(part, Teal.copy(alpha = 0.28f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(part, Brush.verticalGradient(listOf(Teal, Cyan), startY = c.y - sh, endY = c.y + sh), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val tick = ease(seg(t, 0.46f, 0.62f))
        if (tick > 0f) {
            val tp = Path().apply {
                moveTo(c.x - sh * 0.30f, c.y + sh * 0.02f)
                lineTo(c.x - sh * 0.07f, c.y + sh * 0.25f)
                lineTo(c.x + sh * 0.34f, c.y - sh * 0.22f)
            }
            val part = partialPath(tp, tick)
            drawPath(part, Color.White.copy(alpha = 0.25f), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(part, Color.White, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun Boolean.toInt() = if (this) 1 else 0

private fun shieldPath(c: Offset, s: Float): Path = Path().apply {
    val top = c.y - s * 0.95f
    moveTo(c.x, top)
    cubicTo(c.x + s * 0.28f, top + s * 0.16f, c.x + s * 0.56f, top + s * 0.22f, c.x + s * 0.78f, top + s * 0.22f)
    cubicTo(c.x + s * 0.80f, c.y + s * 0.20f, c.x + s * 0.55f, c.y + s * 0.70f, c.x, c.y + s * 0.98f)
    cubicTo(c.x - s * 0.55f, c.y + s * 0.70f, c.x - s * 0.80f, c.y + s * 0.20f, c.x - s * 0.78f, top + s * 0.22f)
    cubicTo(c.x - s * 0.56f, top + s * 0.22f, c.x - s * 0.28f, top + s * 0.16f, c.x, top)
    close()
}

private fun partialPath(p: Path, f: Float): Path {
    val pm = PathMeasure().apply { setPath(p, false) }
    val out = Path()
    pm.getSegment(0f, pm.length * f, out, true)
    return out
}
