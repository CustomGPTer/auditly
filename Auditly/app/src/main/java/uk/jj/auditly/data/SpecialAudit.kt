// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The powerful access Android keeps out of the normal permission lists.
 * `enabled` lists are what is switched on now; `capable` lists are apps that could be given it.
 * A null list means Android would not tell us.
 */
data class SpecialReport(
    val accessibilityOn: List<String> = emptyList(),
    val accessibilityCapable: List<String> = emptyList(),
    val deviceAdmins: List<String> = emptyList(),
    val notificationReadersOn: List<String>? = null,
    val notificationReadersCapable: List<String> = emptyList(),
    val vpnCapable: List<String> = emptyList(),
    val keyboardsOn: List<String> = emptyList(),
    val defaultKeyboard: String? = null,
    val defaultSms: String? = null,
    val defaultDialer: String? = null,
    val defaultHome: String? = null,
    val defaultBrowser: String? = null,
) {
    /** Packages holding a "keys to the kingdom" style power right now. */
    fun powersOf(pkg: String): List<SpecialPower> = buildList {
        if (pkg in accessibilityOn) add(SpecialPower.ACCESSIBILITY)
        if (pkg in deviceAdmins) add(SpecialPower.DEVICE_ADMIN)
        if (notificationReadersOn?.contains(pkg) == true) add(SpecialPower.NOTIFICATIONS)
        if (pkg in keyboardsOn && defaultKeyboardPkg != null && pkg != defaultKeyboardPkg) add(SpecialPower.KEYBOARD)
        if (pkg == defaultKeyboardPkg) add(SpecialPower.DEFAULT_KEYBOARD)
        if (pkg == defaultSms) add(SpecialPower.DEFAULT_SMS)
        if (pkg == defaultDialer) add(SpecialPower.DEFAULT_DIALER)
        if (pkg == defaultHome) add(SpecialPower.DEFAULT_HOME)
    }

    val defaultKeyboardPkg: String? get() = defaultKeyboard
}

enum class SpecialPower(val title: String, val what: String, val risk: Int) {
    ACCESSIBILITY("Accessibility service", "Can read everything on your screen, see what you type and tap buttons for you.", 3),
    DEVICE_ADMIN("Device admin", "Can lock or wipe the phone, enforce password rules and resist being uninstalled.", 3),
    NOTIFICATIONS("Notification access", "Can read every notification, including messages and one-time codes.", 3),
    KEYBOARD("Extra keyboard", "Could see everything you type while it is in use.", 2),
    DEFAULT_KEYBOARD("Your keyboard", "Sees everything you type.", 1),
    DEFAULT_SMS("Default messaging app", "Reads and sends all your texts.", 0),
    DEFAULT_DIALER("Default phone app", "Handles all your calls and call history.", 0),
    DEFAULT_HOME("Your home screen", "Starts every app you open.", 0),
}

fun interface SpecialSource {
    suspend fun report(): SpecialReport
}

class DeviceSpecialSource(context: Context) : SpecialSource {
    private val ctx = context.applicationContext
    private val pm = ctx.packageManager

    @Suppress("DEPRECATION")
    override suspend fun report(): SpecialReport = withContext(Dispatchers.IO) {
        val am = ctx.getSystemService(AccessibilityManager::class.java)
        val accOn = runCatching { am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).map { it.resolveInfo.serviceInfo.packageName } }.getOrDefault(emptyList())
        val accCap = runCatching { am.installedAccessibilityServiceList.map { it.resolveInfo.serviceInfo.packageName } }.getOrDefault(emptyList())
        val admins = runCatching { ctx.getSystemService(DevicePolicyManager::class.java).activeAdmins?.map { it.packageName } }.getOrNull().orEmpty()
        val nlOn = runCatching {
            Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
                ?.split(':')?.filter { it.isNotBlank() }?.mapNotNull { it.substringBefore('/').takeIf { p -> p.isNotBlank() } }
        }.getOrNull()
        val nlCap = runCatching { pm.queryIntentServices(Intent("android.service.notification.NotificationListenerService"), PackageManager.GET_META_DATA).map { it.serviceInfo.packageName } }.getOrDefault(emptyList())
        val vpn = runCatching { pm.queryIntentServices(Intent(VpnService.SERVICE_INTERFACE), 0).map { it.serviceInfo.packageName } }.getOrDefault(emptyList())
        val imm = ctx.getSystemService(InputMethodManager::class.java)
        val kbOn = runCatching { imm.enabledInputMethodList.map { it.packageName } }.getOrDefault(emptyList())
        val kbDefault = runCatching { Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/') }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: runCatching { if (Build.VERSION.SDK_INT >= 34) imm.currentInputMethodInfo?.packageName else null }.getOrNull()
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()
        val dialer = runCatching { ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        val home = runCatching { pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
            ?.takeIf { it != "android" }
        val browser = runCatching { pm.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
            ?.takeIf { it != "android" }
        SpecialReport(
            accessibilityOn = accOn.distinct(), accessibilityCapable = accCap.distinct(), deviceAdmins = admins.distinct(),
            notificationReadersOn = nlOn?.distinct(), notificationReadersCapable = nlCap.distinct(), vpnCapable = vpn.distinct(),
            keyboardsOn = kbOn.distinct(), defaultKeyboard = kbDefault, defaultSms = sms, defaultDialer = dialer, defaultHome = home, defaultBrowser = browser,
        )
    }
}
