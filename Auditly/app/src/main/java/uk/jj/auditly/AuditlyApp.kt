// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import uk.jj.auditly.data.AuditlyModel
import uk.jj.auditly.data.DataStoreSettings
import uk.jj.auditly.data.DeviceDetails
import uk.jj.auditly.data.DeviceIcons
import uk.jj.auditly.data.DeviceScanner
import uk.jj.auditly.data.DeviceSpecialSource
import uk.jj.auditly.data.DexTrackerScanner
import uk.jj.auditly.data.KeystoreBlobStore
import uk.jj.auditly.data.Vault
import uk.jj.auditly.data.ShizukuPower
import uk.jj.auditly.data.DeviceUsage

class AuditlyApp : Application() {
    lateinit var model: AuditlyModel
        private set
    val lock = LockKeeper()

    override fun onCreate() {
        super.onCreate()
        model = AuditlyModel(
            source = DeviceScanner(this),
            details = DeviceDetails(this),
            settingsStore = DataStoreSettings(this),
            icons = DeviceIcons(this),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            trackerSource = DexTrackerScanner(),
            specialSource = DeviceSpecialSource(this),
            vault = Vault(KeystoreBlobStore(this)),
            patchAgeDays = ::patchAge,
            watch = WatchScheduler(this),
            notifier = AlertNotifier(this),
            power = ShizukuPower(this),
            usage = DeviceUsage(this),
            onSummary = { score, grade, risky, at -> ScoreWidget.save(this, score, grade, risky, at) },
        )
    }
}

/** Days since the phone's last security patch, or null if Android doesn't say. */
private fun patchAge(): Int? = runCatching {
    val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK).parse(android.os.Build.VERSION.SECURITY_PATCH) ?: return null
    ((System.currentTimeMillis() - d.time) / 86_400_000L).toInt()
}.getOrNull()
