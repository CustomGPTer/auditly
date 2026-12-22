// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether Auditly is locked. It belongs to the app, not the screen, so turning or folding the phone
 * (which rebuilds the screen) doesn't ask for a fingerprint again.
 */
class LockKeeper(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    /** Null until the settings have been read. */
    var locked by mutableStateOf<Boolean?>(null); private set
    /** Android's fingerprint or screen lock prompt is up. */
    var asking = false
    private var leftAt = -1L

    /** Auditly has come to the front. [on] is false when the lock is off or the phone has no screen lock. */
    fun opened(on: Boolean, afterMinutes: Int) {
        val away = if (leftAt < 0) -1L else clock() - leftAt
        leftAt = -1L
        locked = when {
            !on -> false
            locked == null || locked == true -> true
            else -> !asking && away >= 0 && away >= afterMinutes * 60_000L
        }
    }

    /** Auditly has left the front. [turning] is true when the phone was only turned, folded or resized. */
    fun left(turning: Boolean) { if (!turning) leftAt = clock() }

    fun unlocked() { asking = false; leftAt = -1L; locked = false }
}
