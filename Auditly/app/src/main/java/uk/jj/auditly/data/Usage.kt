// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** When each app was last opened, from Android's usage records. Needs "Usage access", which the person grants in Settings. */
interface UsageSource {
    fun hasAccess(): Boolean
    suspend fun lastUsed(): Map<String, Long>
}

class DeviceUsage(context: Context) : UsageSource {
    private val ctx = context.applicationContext

    override fun hasAccess(): Boolean = runCatching {
        ctx.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    override suspend fun lastUsed(): Map<String, Long> = withContext(Dispatchers.IO) {
        if (!hasAccess()) return@withContext emptyMap()
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        runCatching {
            usm.queryAndAggregateUsageStats(now - 2 * 365L * 86_400_000L, now).mapValues { it.value.lastTimeUsed }.filterValues { it > 0 }
        }.getOrDefault(emptyMap())
    }
}

class NoUsage(private val data: Map<String, Long>? = null) : UsageSource {
    override fun hasAccess() = data != null
    override suspend fun lastUsed() = data ?: emptyMap()
}
