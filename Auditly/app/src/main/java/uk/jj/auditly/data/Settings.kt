// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Match phone") }

data class UiSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val dynamicColour: Boolean = false,
    val openingAnimation: Boolean = true,
    val onboarded: Boolean = false,
    val showSystemApps: Boolean = false,
    val watcherOn: Boolean = false,
    val watcherAsked: Boolean = false,
    val alertMode: AlertMode = AlertMode.RISKY,
    /** 0 means keep forever. */
    val keepMonths: Int = 12,
    /** Issues the person chose to keep in the Fix it wizard ("pkg|reason"). */
    val keptIssues: Set<String> = emptySet(),
    val lockOn: Boolean = false,
    /** Minutes in the background before asking again; 0 = every time. */
    val lockAfter: Int = 0,
    val hideInRecents: Boolean = false,
    val powerOn: Boolean = false,
)

enum class AlertMode(val label: String, val blurb: String) {
    RISKY("Risky changes only", "Alert when an app gains dangerous or special access. Everything else is logged quietly."),
    ALL("Every change", "Alert for every install, update and permission change."),
    NONE("No alerts", "Keep the timeline, but never notify."),
}

interface SettingsStore {
    val flow: Flow<UiSettings>
    suspend fun update(change: (UiSettings) -> UiSettings)
    suspend fun wipe()
}

private val Context.store by preferencesDataStore(name = "auditly_settings")

class DataStoreSettings(context: Context) : SettingsStore {
    private val ds = context.applicationContext.store
    private val kTheme = stringPreferencesKey("theme")
    private val kDynamic = booleanPreferencesKey("dynamic")
    private val kOpening = booleanPreferencesKey("opening")
    private val kOnboarded = booleanPreferencesKey("onboarded")
    private val kSystem = booleanPreferencesKey("show_system")
    private val kWatch = booleanPreferencesKey("watcher_on")
    private val kAsked = booleanPreferencesKey("watcher_asked")
    private val kAlert = stringPreferencesKey("alert_mode")
    private val kKeep = androidx.datastore.preferences.core.intPreferencesKey("keep_months")
    private val kKept = androidx.datastore.preferences.core.stringSetPreferencesKey("kept_issues")
    private val kLock = booleanPreferencesKey("lock_on")
    private val kLockAfter = androidx.datastore.preferences.core.intPreferencesKey("lock_after")
    private val kHide = booleanPreferencesKey("hide_recents")
    private val kPower = booleanPreferencesKey("power_on")

    private fun read(p: androidx.datastore.preferences.core.Preferences) = UiSettings(
        theme = p[kTheme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
        dynamicColour = p[kDynamic] ?: false,
        openingAnimation = p[kOpening] ?: true,
        onboarded = p[kOnboarded] ?: false,
        showSystemApps = p[kSystem] ?: false,
        watcherOn = p[kWatch] ?: false,
        watcherAsked = p[kAsked] ?: false,
        alertMode = p[kAlert]?.let { runCatching { AlertMode.valueOf(it) }.getOrNull() } ?: AlertMode.RISKY,
        keepMonths = p[kKeep] ?: 12,
        keptIssues = p[kKept] ?: emptySet(),
        lockOn = p[kLock] ?: false,
        lockAfter = p[kLockAfter] ?: 0,
        hideInRecents = p[kHide] ?: false,
        powerOn = p[kPower] ?: false,
    )

    override val flow: Flow<UiSettings> = ds.data.map { read(it) }

    override suspend fun update(change: (UiSettings) -> UiSettings) {
        ds.edit { p ->
            val n = change(read(p))
            p[kTheme] = n.theme.name; p[kDynamic] = n.dynamicColour; p[kOpening] = n.openingAnimation
            p[kOnboarded] = n.onboarded; p[kSystem] = n.showSystemApps
            p[kWatch] = n.watcherOn; p[kAsked] = n.watcherAsked; p[kAlert] = n.alertMode.name; p[kKeep] = n.keepMonths
            p[kKept] = n.keptIssues; p[kLock] = n.lockOn; p[kLockAfter] = n.lockAfter; p[kHide] = n.hideInRecents; p[kPower] = n.powerOn
        }
    }

    override suspend fun wipe() { ds.edit { it.clear() } }
}

class MemorySettings(initial: UiSettings = UiSettings()) : SettingsStore {
    private val state = MutableStateFlow(initial)
    override val flow: Flow<UiSettings> = state
    override suspend fun update(change: (UiSettings) -> UiSettings) { state.value = change(state.value) }
    override suspend fun wipe() { state.value = UiSettings() }
}
