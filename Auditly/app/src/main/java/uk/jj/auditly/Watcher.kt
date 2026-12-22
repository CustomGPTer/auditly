// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uk.jj.auditly.data.AlertMode
import uk.jj.auditly.data.ChangeEvent
import uk.jj.auditly.data.ChangeNotifier
import uk.jj.auditly.data.ChangeType
import uk.jj.auditly.data.PermDef
import uk.jj.auditly.data.WatchControl

/** Schedules the watcher with Android's own job scheduler. No network, no extra permissions beyond start-up. */
class WatchScheduler(context: Context) : WatchControl {
    private val ctx = context.applicationContext
    private val js get() = ctx.getSystemService(JobScheduler::class.java)

    override fun enable() {
        js.schedule(
            JobInfo.Builder(PERIODIC, ComponentName(ctx, WatchJob::class.java))
                .setPeriodic(60 * 60 * 1000L, 15 * 60 * 1000L)
                .setPersisted(true)
                .setRequiresBatteryNotLow(true)
                .build()
        )
        ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, PackageGoneReceiver::class.java), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    }

    override fun disable() {
        js.cancel(PERIODIC); js.cancel(SOON)
        ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, PackageGoneReceiver::class.java), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }

    fun runSoon() {
        js.schedule(JobInfo.Builder(SOON, ComponentName(ctx, WatchJob::class.java)).setMinimumLatency(5_000).setOverrideDeadline(60_000).build())
    }

    companion object { const val PERIODIC = 4101; const val SOON = 4102 }
}

/** The background check: re-reads apps and records anything that changed. */
class WatchJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val model = (application as AuditlyApp).model
        work = scope.launch {
            runCatching { model.backgroundCheck() }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { work?.cancel(); return true }
}

/** Android tells apps straight away when another app is fully removed; anything else is caught by the hourly check. */
class PackageGoneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_PACKAGE_FULLY_REMOVED) WatchScheduler(context).runSoon()
    }
}

class AlertNotifier(context: Context) : ChangeNotifier {
    private val ctx = context.applicationContext

    private fun channels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_RISKY, "Risky permission changes", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When an app gains dangerous or special access, or its signing key changes."
        })
        nm.createNotificationChannel(NotificationChannel(CH_OTHER, "Other app changes", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Installs, updates and other permission changes."
        })
    }

    override fun notify(events: List<ChangeEvent>, mode: AlertMode, defOf: (String) -> PermDef) {
        if (mode == AlertMode.NONE || events.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        channels()
        val pick = if (mode == AlertMode.RISKY) events.filter { it.risky } else events
        if (pick.isEmpty()) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "timeline").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nm = NotificationManagerCompat.from(ctx)
        // Risky ones first. Beyond six, the rest share one alert so nothing goes unmentioned.
        val byApp = pick.groupBy { it.pkg }.entries.sortedByDescending { (_, l) -> l.count { it.risky } }
        val single = if (byApp.size > MOST) byApp.take(MOST - 1) else byApp
        single.forEach { (pkg, list) ->
            val risky = list.any { it.risky }
            val title = list.first().label
            val text = list.joinToString(" · ") { describe(it, defOf) }
            val n = NotificationCompat.Builder(ctx, if (risky) CH_RISKY else CH_OTHER)
                .setSmallIcon(R.drawable.ic_stat_auditly)
                .setContentTitle(if (risky) "$title: check this change" else title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true)
                .setPriority(if (risky) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
                .setGroup("auditly_changes")
                .build()
            // One alert per app: a newer one replaces what the last one said.
            runCatching { nm.notify(pkg, CHANGE_ID, n) }
        }
        val rest = byApp.drop(single.size)
        if (rest.isNotEmpty()) {
            val risky = rest.count { (_, l) -> l.any { it.risky } }
            val names = rest.joinToString(", ") { (_, l) -> l.first().label }
            val n = NotificationCompat.Builder(ctx, if (risky > 0) CH_RISKY else CH_OTHER)
                .setSmallIcon(R.drawable.ic_stat_auditly)
                .setContentTitle("${rest.size} more apps changed" + if (risky > 0) ", $risky risky" else "")
                .setContentText(names)
                .setStyle(NotificationCompat.BigTextStyle().bigText(names))
                .setContentIntent(open).setAutoCancel(true)
                .setPriority(if (risky > 0) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
                .setGroup("auditly_changes")
                .build()
            runCatching { nm.notify(MORE_ID, n) }
        }
    }

    companion object {
        const val CH_RISKY = "risky_changes"
        const val CH_OTHER = "other_changes"
        private const val MOST = 6
        private const val CHANGE_ID = 1
        private const val MORE_ID = 2

        fun describe(e: ChangeEvent, defOf: (String) -> PermDef): String {
            fun names() = e.items.take(3).joinToString(", ") { defOf(it).label.lowercase() } + if (e.items.size > 3) " and ${e.items.size - 3} more" else ""
            return when (e.type) {
                ChangeType.BASELINE -> "Started watching ${e.items.firstOrNull() ?: ""} apps"
                ChangeType.INSTALLED -> "Installed" + (e.toVersion?.let { " v$it" } ?: "")
                ChangeType.UNINSTALLED -> "Uninstalled"
                ChangeType.UPDATED -> "Updated ${e.fromVersion ?: "?"} → ${e.toVersion ?: "?"}"
                ChangeType.PERMISSION_ADDED -> "Now asks for ${names()}"
                ChangeType.PERMISSION_REMOVED -> "No longer asks for ${names()}"
                ChangeType.ACCESS_ON -> "Switched on: ${names()}"
                ChangeType.ACCESS_OFF -> "Switched off: ${names()}"
                ChangeType.SIGNER_CHANGED -> "Signed with a different key. A genuine update never does this"
                ChangeType.TRACKER_ADDED -> "New tracker code: " + e.items.joinToString(", ") { uk.jj.auditly.data.TrackerCatalog.byId[it]?.name ?: it }
                ChangeType.TRACKER_REMOVED -> "Tracker code removed: " + e.items.joinToString(", ") { uk.jj.auditly.data.TrackerCatalog.byId[it]?.name ?: it }
            }
        }
    }
}
