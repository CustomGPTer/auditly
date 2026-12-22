// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import uk.jj.auditly.data.*

/** Realistic test data for screenshots. App names are invented or Jon's own apps. */
object FakeData {
    private const val P = "android.permission."
    private val dangerous = listOf(
        "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "CAMERA", "RECORD_AUDIO", "READ_CONTACTS",
        "WRITE_CONTACTS", "GET_ACCOUNTS", "READ_PHONE_STATE", "CALL_PHONE", "READ_CALL_LOG", "READ_SMS", "SEND_SMS", "RECEIVE_SMS",
        "READ_CALENDAR", "WRITE_CALENDAR", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_EXTERNAL_STORAGE",
        "BODY_SENSORS", "ACTIVITY_RECOGNITION", "BLUETOOTH_SCAN", "BLUETOOTH_CONNECT", "NEARBY_WIFI_DEVICES", "POST_NOTIFICATIONS"
    ).map { P + it }.toSet()
    private val specialPerms = listOf(
        "SYSTEM_ALERT_WINDOW", "PACKAGE_USAGE_STATS", "REQUEST_INSTALL_PACKAGES", "MANAGE_EXTERNAL_STORAGE", "SCHEDULE_EXACT_ALARM",
        "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "WRITE_SETTINGS"
    ).map { P + it }.toSet()
    private val labels = mapOf(
        "ACCESS_FINE_LOCATION" to "Access precise location", "ACCESS_COARSE_LOCATION" to "Access approximate location",
        "ACCESS_BACKGROUND_LOCATION" to "Access location in the background", "CAMERA" to "Take pictures and videos",
        "RECORD_AUDIO" to "Record audio", "READ_CONTACTS" to "Read your contacts", "WRITE_CONTACTS" to "Modify your contacts",
        "GET_ACCOUNTS" to "Find accounts on the device", "READ_PHONE_STATE" to "Read phone status and identity",
        "CALL_PHONE" to "Directly call phone numbers", "READ_CALL_LOG" to "Read call log", "READ_SMS" to "Read your text messages (SMS or MMS)",
        "SEND_SMS" to "Send and view SMS messages", "RECEIVE_SMS" to "Receive text messages (SMS)", "READ_CALENDAR" to "Read calendar events and details",
        "WRITE_CALENDAR" to "Add or modify calendar events", "READ_MEDIA_IMAGES" to "Read image files from shared storage",
        "READ_MEDIA_VIDEO" to "Read video files from shared storage", "READ_MEDIA_AUDIO" to "Read audio files from shared storage",
        "READ_EXTERNAL_STORAGE" to "Read the contents of your shared storage", "BODY_SENSORS" to "Access body sensors (like heart rate monitors)",
        "ACTIVITY_RECOGNITION" to "Recognise physical activity", "BLUETOOTH_SCAN" to "Discover and pair nearby Bluetooth devices",
        "BLUETOOTH_CONNECT" to "Connect to paired Bluetooth devices", "NEARBY_WIFI_DEVICES" to "Find, connect to and work out the position of nearby Wi-Fi devices",
        "POST_NOTIFICATIONS" to "Show notifications", "SYSTEM_ALERT_WINDOW" to "Display over other apps", "PACKAGE_USAGE_STATS" to "Usage data access",
        "REQUEST_INSTALL_PACKAGES" to "Request install packages", "MANAGE_EXTERNAL_STORAGE" to "All files access",
        "SCHEDULE_EXACT_ALARM" to "Alarms & reminders", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" to "Ask to ignore battery optimisations",
        "WRITE_SETTINGS" to "Modify system settings", "INTERNET" to "Have full network access", "ACCESS_NETWORK_STATE" to "View network connections",
        "WAKE_LOCK" to "Prevent phone from sleeping", "RECEIVE_BOOT_COMPLETED" to "Run at start-up", "VIBRATE" to "Control vibration",
        "FOREGROUND_SERVICE" to "Run foreground service", "ACCESS_WIFI_STATE" to "View Wi-Fi connections", "USE_BIOMETRIC" to "Use biometric hardware",
    )

    private fun def(name: String): PermDef {
        val prot = when (name) { in dangerous -> Protection.DANGEROUS; in specialPerms -> Protection.SPECIAL; else -> Protection.NORMAL }
        val label = labels[name.removePrefix(P)] ?: PermissionCatalog.prettify(name)
        return PermDef(name, label, "Allows the app to ${label.lowercase()}.", prot, PermissionCatalog.displayGroup(name, prot), "android")
    }

    private const val DAY = 86_400_000L
    private const val NOW = 1_795_500_000_000L // 24 Nov 2026

    private fun app(
        label: String, pkg: String, on: String = "", off: String = "", normal: String = "INTERNET ACCESS_NETWORK_STATE WAKE_LOCK",
        system: Boolean = false, source: InstallSource = if (system) InstallSource.PREINSTALLED else InstallSource.PLAY,
        target: Int = 35, age: Int = 200, upd: Int = 3, size: Long = 48L shl 20, cleartext: Boolean = false, debuggable: Boolean = false,
        launcher: Boolean? = null, signer: String? = null,
    ): AppEntry {
        val req = on.split(' ').filter { it.isNotBlank() }.map { PermUse(P + it, true) } +
            off.split(' ').filter { it.isNotBlank() }.map { PermUse(P + it, false) } +
            normal.split(' ').filter { it.isNotBlank() }.map { PermUse(P + it, true) }
        return AppEntry(
            packageName = pkg, label = label, versionName = "4.${pkg.length % 9}.${label.length}", versionCode = 4000L + label.length,
            isSystem = system, isUpdatedSystem = false, enabled = true, source = source,
            installerPackage = when (source) { InstallSource.PLAY -> "com.android.vending"; InstallSource.SIDELOADED -> "com.google.android.packageinstaller"; else -> null },
            firstInstall = NOW - age * DAY, lastUpdate = NOW - upd * DAY, targetSdk = target, minSdk = 26, sizeBytes = size, uid = 10_000 + pkg.length * 7,
            requested = req.distinctBy { it.name }, declared = emptyList(), debuggable = debuggable, allowBackup = !system, cleartextAllowed = cleartext,
            hasLauncher = launcher ?: (!system || label in setOf("Phone", "Camera", "Messages", "Settings")), sourceDir = null, splitCount = if (system) 0 else 2,
            signer = signer ?: pkg.hashCode().toString(16),
        )
    }

    val apps: List<AppEntry> = listOf(
        app("Tracewire", "uk.jj.tracewire", on = "POST_NOTIFICATIONS PACKAGE_USAGE_STATS", source = InstallSource.SIDELOADED, normal = "INTERNET ACCESS_NETWORK_STATE FOREGROUND_SERVICE RECEIVE_BOOT_COMPLETED", upd = 0),
        app("Shiftwise", "uk.jj.shiftwise", on = "ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION POST_NOTIFICATIONS", source = InstallSource.SIDELOADED, upd = 0),
        app("Agenda", "uk.jj.agenda", on = "POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM", source = InstallSource.SIDELOADED, upd = 1, normal = "VIBRATE RECEIVE_BOOT_COMPLETED"),
        app("WiFi Scan", "uk.jj.wifiscan", on = "ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION NEARBY_WIFI_DEVICES", source = InstallSource.SIDELOADED, upd = 1, normal = "ACCESS_WIFI_STATE"),
        app("Deckhand", "uk.jj.deckhand", source = InstallSource.SIDELOADED, normal = "VIBRATE", upd = 1),
        app("BlueFind", "uk.jj.bluefind", on = "BLUETOOTH_SCAN BLUETOOTH_CONNECT", off = "ACCESS_FINE_LOCATION", source = InstallSource.SIDELOADED, upd = 1),
        app("Parkwise", "uk.jj.parkwise", on = "ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION CAMERA", source = InstallSource.SIDELOADED, upd = 1),
        app("Dosewise", "uk.jj.dosewise", on = "POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM", source = InstallSource.SIDELOADED, upd = 2),
        app("SpyFind", "uk.jj.spyfind", on = "CAMERA ACCESS_FINE_LOCATION BLUETOOTH_SCAN BLUETOOTH_CONNECT", source = InstallSource.SIDELOADED, upd = 1),
        app("PolyFox French", "uk.jj.polyfox.fr", on = "RECORD_AUDIO", source = InstallSource.SIDELOADED, upd = 1, normal = ""),
        app("Fairdraw", "uk.jj.fairdraw", source = InstallSource.SIDELOADED, normal = "VIBRATE", upd = 2),
        app("Chatterbox Messenger", "com.chatterbox.app", on = "READ_CONTACTS CAMERA RECORD_AUDIO READ_MEDIA_IMAGES READ_MEDIA_VIDEO POST_NOTIFICATIONS SYSTEM_ALERT_WINDOW", off = "ACCESS_FINE_LOCATION READ_PHONE_STATE", size = 312L shl 20),
        app("Snapframe Photo Studio", "com.snapframe.studio", on = "CAMERA READ_MEDIA_IMAGES", off = "ACCESS_FINE_LOCATION", size = 140L shl 20, signer = "snapframe-dev"),
        app("Ridely", "com.ridely.passenger", on = "ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION POST_NOTIFICATIONS", off = "READ_CONTACTS CALL_PHONE"),
        app("Feast Delivery", "com.feast.delivery", on = "ACCESS_COARSE_LOCATION POST_NOTIFICATIONS", off = "ACCESS_FINE_LOCATION CAMERA"),
        app("Weather Now", "com.weathernow.forecast", on = "ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION POST_NOTIFICATIONS", cleartext = true),
        app("Super Torch Light", "com.supertorch.flashlight", on = "CAMERA READ_CONTACTS READ_PHONE_STATE GET_ACCOUNTS", target = 22, source = InstallSource.UNKNOWN, cleartext = true, size = 9L shl 20),
        app("Pulse Social", "com.pulse.social", on = "CAMERA RECORD_AUDIO READ_CONTACTS ACCESS_FINE_LOCATION READ_MEDIA_IMAGES READ_MEDIA_VIDEO SYSTEM_ALERT_WINDOW POST_NOTIFICATIONS", off = "READ_CALENDAR", size = 420L shl 20),
        app("Northgate Bank", "com.northgate.banking", on = "CAMERA POST_NOTIFICATIONS", off = "READ_CONTACTS READ_PHONE_STATE ACCESS_FINE_LOCATION", normal = "INTERNET ACCESS_NETWORK_STATE USE_BIOMETRIC"),
        app("Stride Fitness", "com.stride.fitness", on = "ACTIVITY_RECOGNITION BODY_SENSORS ACCESS_FINE_LOCATION BLUETOOTH_CONNECT", off = "ACCESS_BACKGROUND_LOCATION"),
        app("FileDock", "com.filedock.manager", on = "MANAGE_EXTERNAL_STORAGE REQUEST_INSTALL_PACKAGES READ_MEDIA_IMAGES", source = InstallSource.OTHER_STORE),
        app("Cast Hub", "com.casthub.tv", on = "NEARBY_WIFI_DEVICES", off = "RECORD_AUDIO", source = InstallSource.OEM),
        app("Sync Services", "com.syncsvc.helper", on = "ACCESS_FINE_LOCATION ACCESS_BACKGROUND_LOCATION RECORD_AUDIO READ_SMS RECEIVE_SMS READ_CALL_LOG", source = InstallSource.SIDELOADED, launcher = false, upd = 9, size = 6L shl 20),
        app("Snapframe Editor Pro", "com.snapframe.editor", on = "READ_MEDIA_IMAGES", signer = "snapframe-dev"),
        app("Phone", "com.oem.dialer", on = "CALL_PHONE READ_CONTACTS WRITE_CONTACTS READ_CALL_LOG READ_PHONE_STATE RECORD_AUDIO", system = true),
        app("Messages", "com.oem.messaging", on = "READ_SMS SEND_SMS RECEIVE_SMS READ_CONTACTS READ_MEDIA_IMAGES", system = true),
        app("Camera", "com.oem.camera", on = "CAMERA RECORD_AUDIO ACCESS_FINE_LOCATION", system = true),
        app("Settings", "com.android.settings", on = "WRITE_SETTINGS", system = true),
        app("Device Health Services", "com.oem.devicehealth", on = "PACKAGE_USAGE_STATS ACTIVITY_RECOGNITION", system = true),
        app("Location Services", "com.oem.location", on = "ACCESS_FINE_LOCATION ACCESS_BACKGROUND_LOCATION", system = true),
        app("System UI", "com.android.systemui", on = "SYSTEM_ALERT_WINDOW", system = true),
        app("Calendar Storage", "com.android.providers.calendar", on = "READ_CALENDAR WRITE_CALENDAR", system = true),
    )

    val result: ScanResult = ScanResult(
        apps = apps.sortedBy { it.label.lowercase() },
        perms = apps.flatMap { it.requested }.map { it.name }.distinct().associateWith { def(it) },
        otherProfileApps = 0,
        scannedAt = NOW,
        durationMs = 1240,
    )

    val source = AppSource { onProgress -> onProgress(apps.size, apps.size); result }

    private val withTrackers: Map<String, Set<String>> = mapOf(
        "com.chatterbox.app" to setOf("fb_analytics", "firebase_analytics", "appsflyer", "crashlytics"),
        "com.pulse.social" to setOf("fb_ads", "admob", "adjust", "smartlook", "firebase_analytics"),
        "com.supertorch.flashlight" to setOf("admob", "unity_ads", "startapp", "flurry"),
        "com.feast.delivery" to setOf("firebase_analytics", "branch", "braze"),
        "com.weathernow.forecast" to setOf("admob", "inmobi", "applovin"),
        "com.ridely.passenger" to setOf("firebase_analytics", "adjust", "crashlytics"),
        "com.filedock.manager" to setOf("admob"),
        "com.stride.fitness" to setOf("firebase_analytics", "amplitude"),
        "com.snapframe.studio" to setOf("admob", "firebase_analytics"),
        "com.snapframe.editor" to setOf("admob"),
        "com.northgate.banking" to setOf("crashlytics"),
    )
    /** Every one of the person's apps has been checked; most came back clean. */
    val trackers: Map<String, Set<String>> = apps.filter { it.isUser }.associate { it.packageName to withTrackers[it.packageName].orEmpty() }
    val trackerSource = TrackerSource { a -> trackers[a.packageName].orEmpty() }

    val special = SpecialReport(
        accessibilityOn = listOf("com.syncsvc.helper"), accessibilityCapable = listOf("com.syncsvc.helper", "com.filedock.manager"),
        deviceAdmins = listOf("com.syncsvc.helper"), notificationReadersOn = listOf("com.syncsvc.helper", "com.stride.fitness"),
        notificationReadersCapable = listOf("com.syncsvc.helper", "com.stride.fitness"), vpnCapable = listOf("uk.jj.tracewire"),
        keyboardsOn = listOf("com.oem.keyboard"), defaultKeyboard = "com.oem.keyboard", defaultSms = "com.oem.messaging", defaultDialer = "com.oem.dialer",
    )

    val audit: AuditResult = Auditor.audit(result, trackers, true, special, 40)

    private const val H = 3_600_000L
    val events: List<ChangeEvent> = listOf(
        ChangeEvent(NOW - 1 * H, ChangeType.PERMISSION_ADDED, "com.pulse.social", "Pulse Social", listOf("android.permission.READ_CONTACTS", "android.permission.ACCESS_BACKGROUND_LOCATION"), "8.1.0", "8.2.0", risky = true),
        ChangeEvent(NOW - 1 * H, ChangeType.UPDATED, "com.pulse.social", "Pulse Social", fromVersion = "8.1.0", toVersion = "8.2.0"),
        ChangeEvent(NOW - 3 * H, ChangeType.ACCESS_ON, "com.chatterbox.app", "Chatterbox Messenger", listOf("android.permission.SYSTEM_ALERT_WINDOW"), risky = true),
        ChangeEvent(NOW - 5 * H, ChangeType.TRACKER_ADDED, "com.feast.delivery", "Feast Delivery", listOf("braze"), "3.0", "3.1"),
        ChangeEvent(NOW - 26 * H, ChangeType.INSTALLED, "com.syncsvc.helper", "Sync Services", listOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.RECORD_AUDIO"), toVersion = "1.0", risky = true),
        ChangeEvent(NOW - 27 * H, ChangeType.ACCESS_OFF, "com.ridely.passenger", "Ridely", listOf("android.permission.READ_CONTACTS")),
        ChangeEvent(NOW - 30 * H, ChangeType.UNINSTALLED, "com.oldgame.puzzle", "Puzzle Blast", fromVersion = "2.4"),
        ChangeEvent(NOW - 60 * H, ChangeType.BASELINE, "", "30 apps", listOf("30")),
    )
    const val NOW_MS = NOW
    val usage = NoUsage(apps.filter { it.isUser }.associate { a ->
        a.packageName to when (a.packageName) {
            "com.supertorch.flashlight" -> NOW - 210 * DAY
            "com.weathernow.forecast" -> NOW - 95 * DAY
            "com.filedock.manager" -> NOW - 130 * DAY
            "com.snapframe.editor" -> NOW - 75 * DAY
            else -> NOW - 2 * DAY
        }
    }.filterKeys { it != "com.cast.hub" })

    val details = object : DetailSource {
        override suspend fun certificates(pkg: String) = listOf(
            CertInfo("CN=Jonathan Jackson, O=Jonathan Jackson, L=Manchester, C=GB", "CN=Jonathan Jackson, O=Jonathan Jackson, L=Manchester, C=GB",
                "3A:9F:12:C4:7B:E0:55:91:2D:AA:04:6E:B8:31:FC:09:7D:62:E1:48:93:0B:C5:7A:2E:11:D9:84:6F:30:BB:52", "23 Nov 2026", "11 Apr 2054", "SHA384withRSA")
        )
        override suspend fun components(pkg: String) = listOf(
            ComponentRow(ComponentKind.ACTIVITY, "$pkg.MainActivity", true, null, true),
            ComponentRow(ComponentKind.ACTIVITY, "$pkg.ui.SettingsActivity", false, null, true),
            ComponentRow(ComponentKind.SERVICE, "$pkg.sync.SyncService", false, null, true),
            ComponentRow(ComponentKind.SERVICE, "$pkg.push.MessagingService", true, null, true),
            ComponentRow(ComponentKind.RECEIVER, "$pkg.BootReceiver", true, "android.permission.RECEIVE_BOOT_COMPLETED", true),
            ComponentRow(ComponentKind.PROVIDER, "$pkg.files.ShareProvider", false, null, true),
        )
        override suspend fun manifest(app: AppEntry): String = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest
                xmlns:android="http://schemas.android.com/apk/res/android"
                android:versionCode="4031"
                android:versionName="4.3.1"
                package="${app.packageName}">
                <uses-sdk
                    android:minSdkVersion="26"
                    android:targetSdkVersion="35" />
                <uses-permission
                    android:name="android.permission.CAMERA" />
                <uses-permission
                    android:name="android.permission.READ_CONTACTS" />
                <uses-permission
                    android:name="android.permission.INTERNET" />
                <application
                    android:label="@0x7f120031"
                    android:icon="@0x7f0e0000"
                    android:allowBackup="true"
                    android:usesCleartextTraffic="false">
                    <activity
                        android:name="${app.packageName}.MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action
                                android:name="android.intent.action.MAIN" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent()
    }

    fun model(settings: UiSettings, scope: kotlinx.coroutines.CoroutineScope): AuditlyModel =
        AuditlyModel(source, details, MemorySettings(settings), LetterIcons(), scope, trackerSource, { special }, Vault(MemoryBlobStore()), { 40 })
}
