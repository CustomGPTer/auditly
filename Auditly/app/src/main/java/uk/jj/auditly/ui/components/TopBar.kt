// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.auditly.ui.theme.Auditly

@Composable
fun TopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    logo: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (onBack != null) 4.dp else 20.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        if (logo) { BrandMark(Modifier.size(34.dp)); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
fun TopIcon(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = MaterialTheme.colorScheme.onSurface) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = tint) }
}

@Composable
fun RescanButton(scanning: Boolean, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "spin")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "a")
    IconButton(onClick = onClick, enabled = !scanning) {
        Icon(Icons.Rounded.Refresh, "Scan again", modifier = Modifier.graphicsLayer { rotationZ = if (scanning) a else 0f },
            tint = if (scanning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

/** The Auditly mark: a shield inside radar rings with a tick. */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    val a = Auditly.colors.glowA
    val b = Auditly.colors.glowB
    Canvas(modifier) {
        val s = size.minDimension
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Brush.linearGradient(listOf(a.copy(alpha = 0.22f), b.copy(alpha = 0.12f))), s / 2, c)
        drawCircle(a.copy(alpha = 0.35f), s * 0.40f, c, style = Stroke(1.dp.toPx()))
        val h = s * 0.30f
        val p = Path().apply {
            moveTo(c.x, c.y - h)
            cubicTo(c.x + h * 0.4f, c.y - h * 0.8f, c.x + h * 0.75f, c.y - h * 0.75f, c.x + h * 0.78f, c.y - h * 0.72f)
            cubicTo(c.x + h * 0.8f, c.y + h * 0.2f, c.x + h * 0.5f, c.y + h * 0.7f, c.x, c.y + h)
            cubicTo(c.x - h * 0.5f, c.y + h * 0.7f, c.x - h * 0.8f, c.y + h * 0.2f, c.x - h * 0.78f, c.y - h * 0.72f)
            cubicTo(c.x - h * 0.75f, c.y - h * 0.75f, c.x - h * 0.4f, c.y - h * 0.8f, c.x, c.y - h)
            close()
        }
        drawPath(p, Brush.verticalGradient(listOf(a, b), startY = c.y - h, endY = c.y + h))
        val t = Path().apply { moveTo(c.x - h * 0.35f, c.y); lineTo(c.x - h * 0.08f, c.y + h * 0.28f); lineTo(c.x + h * 0.38f, c.y - h * 0.25f) }
        drawPath(t, Color.White, style = Stroke(s * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Expanding search field. */
@Composable
fun SearchField(visible: Boolean, query: String, onQuery: (String) -> Unit, hint: String) {
    AnimatedVisibility(visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(50))
                .background(Auditly.colors.chip).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, null, tint = Auditly.colors.muted)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(hint, color = Auditly.colors.muted, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(
                    query, onQuery, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
            }
            if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = Auditly.colors.muted, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onQuery("") }.padding(2.dp))
        }
    }
}
