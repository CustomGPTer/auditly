// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** The real app and its one screen: opening, turning the phone, leaving and coming back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = AuditlyApp::class)
class MainActivityTest {
    /** Moves the clock only when a test says so; otherwise the radar's endless animation never lets it settle. */
    @org.junit.Before fun slowClock() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)) }
    private val app get() = ApplicationProvider.getApplicationContext<AuditlyApp>()
    private fun settle(ok: () -> Boolean = { false }) { repeat(150) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(30)); if (ok()) return; Thread.sleep(10) } }

    @Test fun opensTurnsLeavesAndLocks() {
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle { app.model.scan.value.result != null && app.lock.locked != null }
        assertNotNull(app.model.scan.value.result)
        assertEquals(false, app.lock.locked)
        c.newIntent(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "timeline"))
        settle { false }
        c.pause().stop(); c.start().resume(); settle { app.lock.locked != null }
        assertEquals(false, app.lock.locked)
        // Built again from what was saved, as when the phone is turned.
        val saved = android.os.Bundle()
        c.pause().saveInstanceState(saved).stop().destroy()
        val again = Robolectric.buildActivity(MainActivity::class.java).create(saved).start().restoreInstanceState(saved).resume().visible()
        settle { app.lock.locked != null }

        // The phone running this test has no screen lock, so the lock is driven by hand.
        app.lock.opened(on = true, afterMinutes = 0); app.lock.left(false); app.lock.opened(on = true, afterMinutes = 0)
        assertEquals(true, app.lock.locked)
        settle()
        app.lock.unlocked()
        settle()
        assertEquals(false, app.lock.locked)
        again.pause().stop().destroy()
    }
}
