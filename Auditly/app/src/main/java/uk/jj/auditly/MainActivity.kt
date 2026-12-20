// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uk.jj.auditly.ui.AuditlyRoot
import uk.jj.auditly.ui.Tab

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var lockChecked = false
    private var stoppedAt = 0L

    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    private fun canLock() = BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val model = (application as AuditlyApp).model
        val open = intent?.getStringExtra(EXTRA_OPEN)
        val openTimeline = open == "timeline"
        setContent {
            val s by model.settings.collectAsStateWithLifecycle()
            LaunchedEffect(s?.lockOn) {
                val st = s ?: return@LaunchedEffect
                if (!lockChecked) { lockChecked = true; if (st.lockOn && canLock()) { locked = true; unlock() } }
            }
            LaunchedEffect(s?.hideInRecents) {
                if (s?.hideInRecents == true) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            AuditlyRoot(model, startTab = if (openTimeline) Tab.TIMELINE else Tab.HOME, skipIntro = open != null || locked,
                locked = locked, onUnlock = ::unlock, canLock = ::canLock)
        }
    }

    override fun onStop() { super.onStop(); stoppedAt = SystemClock.elapsedRealtime() }

    override fun onStart() {
        super.onStart()
        val s = (application as AuditlyApp).model.settings.value ?: return
        if (stoppedAt > 0 && s.lockOn && canLock() && SystemClock.elapsedRealtime() - stoppedAt >= s.lockAfter * 60_000L) { locked = true; unlock() }
    }

    private fun unlock() {
        if (!locked) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked = false }
        })
        runCatching {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Auditly").setSubtitle("Your privacy audit stays private").setAllowedAuthenticators(authenticators).build())
        }
    }

    companion object { const val EXTRA_OPEN = "uk.jj.auditly.OPEN" }
}
