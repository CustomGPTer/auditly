// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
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
    private val app get() = application as AuditlyApp
    private val lock get() = app.lock
    private var prompt: BiometricPrompt? = null
    /** A page asked for by the widget or an alert, waiting to be shown. */
    private var openTab by mutableStateOf<Tab?>(null)

    /** Tells Auditly straight away when an app is installed, updated, frozen or removed while it's open. */
    private val appChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { app.model.appsChanged() }
    }

    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    private fun canLock() = BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Made here so a prompt that was up when the phone was turned still reports back.
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { lock.unlocked() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { lock.asking = false }
        })
        val model = app.model
        val open = intent?.getStringExtra(EXTRA_OPEN)
        if (savedInstanceState == null) openTab = tabFor(open)
        setContent {
            val s by model.settings.collectAsStateWithLifecycle()
            LaunchedEffect(s != null) { if (lock.locked == null) enter() }
            LaunchedEffect(s?.hideInRecents) {
                if (s?.hideInRecents == true) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            AuditlyRoot(model, skipIntro = open != null || lock.locked == true, locked = lock.locked, onUnlock = ::unlock, canLock = ::canLock,
                openTab = openTab, onOpened = { openTab = null })
        }
    }

    private fun tabFor(open: String?): Tab? = when (open) { "timeline" -> Tab.TIMELINE; "home" -> Tab.HOME; else -> null }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tabFor(intent.getStringExtra(EXTRA_OPEN))?.let { openTab = it }
    }

    override fun onStart() {
        super.onStart()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REPLACED); addAction(Intent.ACTION_PACKAGE_CHANGED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, appChanges, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        enter()
    }

    override fun onResume() { super.onResume(); app.model.refreshOnReturn() }

    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(appChanges) }
        lock.left(turning = isChangingConfigurations)
    }

    /** Locks if it's due, and asks for the fingerprint or screen lock. */
    private fun enter() {
        val s = app.model.settings.value ?: return
        lock.opened(s.lockOn && canLock(), s.lockAfter)
        if (lock.locked == true && !lock.asking) unlock()
    }

    private fun unlock() {
        if (lock.locked != true) return
        lock.asking = true
        runCatching {
            prompt?.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Auditly").setSubtitle("Your privacy audit stays private").setAllowedAuthenticators(authenticators).build())
        }.onFailure { lock.asking = false }
    }

    companion object { const val EXTRA_OPEN = "uk.jj.auditly.OPEN" }
}
