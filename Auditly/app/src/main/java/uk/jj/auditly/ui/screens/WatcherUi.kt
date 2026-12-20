// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import uk.jj.auditly.ui.components.AuditCard
import uk.jj.auditly.ui.components.IconBubble
import uk.jj.auditly.ui.components.RadarPulse
import uk.jj.auditly.ui.theme.Auditly

/**
 * Returns a function that turns the watcher on. It first explains, in plain English, why Auditly
 * would like to show notifications, then asks Android. Saying no still turns the watcher on;
 * changes are recorded in the timeline without alerts.
 */
@Composable
fun rememberWatcherStarter(onEnable: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var explain by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onEnable() }
    if (explain) AlertDialog(
        onDismissRequest = { explain = false },
        icon = { IconBubble(Icons.Rounded.NotificationsActive, MaterialTheme.colorScheme.primary, 48.dp) },
        title = { Text("Why Auditly asks to notify you") },
        text = {
            Column {
                Text("The watcher checks your apps about once an hour, entirely on this phone. When an app gains risky access, Auditly tells you with a notification.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text("Android will ask you to allow notifications next. It's optional: if you say no, changes are still recorded in the Timeline, you just won't get alerts.", style = MaterialTheme.typography.bodyMedium, color = Auditly.colors.muted)
            }
        },
        confirmButton = {
            Button({
                explain = false
                val needs = Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needs) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onEnable()
            }) { Text("Continue") }
        },
        dismissButton = { TextButton({ explain = false }) { Text("Cancel") } },
    )
    return { explain = true }
}

/** The offer to switch the watcher on. */
@Composable
fun WatcherOffer(onTurnOn: () -> Unit, onNotNow: (() -> Unit)?, modifier: Modifier = Modifier) {
    AuditCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadarPulse(Modifier.padding(end = 4.dp).width(64.dp).height(64.dp)) {
                androidx.compose.material3.Icon(Icons.Rounded.Radar, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Watch for changes", style = MaterialTheme.typography.titleMedium)
                Text("Get told when an app update adds risky access, changes its signing key or adds tracker code. Recommended.", style = MaterialTheme.typography.bodySmall, color = Auditly.colors.muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            if (onNotNow != null) TextButton(onNotNow) { Text("Not now") }
            Button(onTurnOn, shape = RoundedCornerShape(50)) { Text("Turn on watcher") }
        }
    }
}
