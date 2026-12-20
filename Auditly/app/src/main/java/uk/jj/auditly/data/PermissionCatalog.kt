// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

/** The groups Auditly sorts permissions into. Order is the display order. */
enum class PermGroup(val title: String, val blurb: String, val sensitive: Boolean) {
    SPECIAL("Special access", "Powerful access you switch on in Settings, not through a pop-up.", true),
    LOCATION("Location", "Where your phone is, now and in the background.", true),
    CAMERA("Camera", "Taking photos and video.", true),
    MICROPHONE("Microphone", "Recording sound.", true),
    CONTACTS("Contacts & accounts", "Your contacts and the accounts on the phone.", true),
    CALLS("Calls & phone", "Making calls, call history and phone identity.", true),
    MESSAGING("Messages", "Reading and sending SMS and MMS.", true),
    CALENDAR("Calendar", "Your events and appointments.", true),
    FILES("Files & media", "Photos, videos, music and other files.", true),
    SENSORS("Body & activity", "Heart rate, movement and physical activity.", true),
    HEALTH("Health data", "Health Connect records such as steps, sleep and weight.", true),
    NEARBY("Nearby devices", "Bluetooth, Wi-Fi, NFC and devices around you.", true),
    NOTIFICATIONS("Notifications", "Posting notifications to you.", false),
    NETWORK("Internet & network", "Going online and seeing network details.", false),
    SYSTEM("System", "Phone behaviour such as start-up, alarms, vibration and battery.", false),
    OTHER("Other", "Permissions defined by apps or the phone maker.", false);
}

/** Plain-English facts about a permission. risk: 0 low, 1 moderate, 2 high, 3 very high. */
data class Insight(val what: String, val misuse: String, val normal: String, val risk: Int)

/** A special-access permission and the Android app-op that really controls it. */
data class SpecialAccess(val permission: String, val appOp: String?, val title: String)

object PermissionCatalog {

    val specialAccess: List<SpecialAccess> = listOf(
        SpecialAccess("android.permission.SYSTEM_ALERT_WINDOW", "android:system_alert_window", "Appear on top"),
        SpecialAccess("android.permission.WRITE_SETTINGS", "android:write_settings", "Modify system settings"),
        SpecialAccess("android.permission.PACKAGE_USAGE_STATS", "android:get_usage_stats", "Usage access"),
        SpecialAccess("android.permission.REQUEST_INSTALL_PACKAGES", "android:request_install_packages", "Install unknown apps"),
        SpecialAccess("android.permission.MANAGE_EXTERNAL_STORAGE", "android:manage_external_storage", "All files access"),
        SpecialAccess("android.permission.USE_FULL_SCREEN_INTENT", "android:use_full_screen_intent", "Full-screen notifications"),
        SpecialAccess("android.permission.SCHEDULE_EXACT_ALARM", "android:schedule_exact_alarm", "Alarms & reminders"),
        SpecialAccess("android.permission.MANAGE_MEDIA", "android:manage_media", "Media management"),
        SpecialAccess("android.permission.INTERACT_ACROSS_PROFILES", "android:interact_across_profiles", "Connected work & personal apps"),
        SpecialAccess("android.permission.TURN_SCREEN_ON", "android:turn_screen_on", "Turn screen on"),
        SpecialAccess("android.permission.LOADER_USAGE_STATS", "android:loader_usage_stats", "Loader usage stats"),
        SpecialAccess("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", null, "Ignore battery optimisation"),
        SpecialAccess("android.permission.ACCESS_NOTIFICATION_POLICY", null, "Do Not Disturb access"),
    )
    val specialByName: Map<String, SpecialAccess> = specialAccess.associateBy { it.permission }

    private val explicit: Map<String, PermGroup> = buildMap {
        fun g(group: PermGroup, vararg names: String) = names.forEach { put("android.permission.$it", group) }
        g(PermGroup.LOCATION, "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "ACCESS_MEDIA_LOCATION", "ACCESS_LOCATION_EXTRA_COMMANDS")
        g(PermGroup.CAMERA, "CAMERA", "BACKGROUND_CAMERA")
        g(PermGroup.MICROPHONE, "RECORD_AUDIO", "RECORD_BACKGROUND_AUDIO", "CAPTURE_AUDIO_OUTPUT")
        g(PermGroup.CONTACTS, "READ_CONTACTS", "WRITE_CONTACTS", "GET_ACCOUNTS", "MANAGE_ACCOUNTS", "AUTHENTICATE_ACCOUNTS", "USE_CREDENTIALS", "READ_PROFILE", "WRITE_PROFILE")
        g(PermGroup.CALLS, "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE", "READ_CALL_LOG", "WRITE_CALL_LOG", "ADD_VOICEMAIL", "USE_SIP", "PROCESS_OUTGOING_CALLS", "ANSWER_PHONE_CALLS", "ACCEPT_HANDOVER", "MANAGE_OWN_CALLS", "CALL_PRIVILEGED", "MODIFY_PHONE_STATE", "READ_PRIVILEGED_PHONE_STATE")
        g(PermGroup.MESSAGING, "SEND_SMS", "RECEIVE_SMS", "READ_SMS", "RECEIVE_WAP_PUSH", "RECEIVE_MMS", "READ_CELL_BROADCASTS", "WRITE_SMS")
        g(PermGroup.CALENDAR, "READ_CALENDAR", "WRITE_CALENDAR")
        g(PermGroup.FILES, "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_MEDIA_VISUAL_USER_SELECTED", "MANAGE_EXTERNAL_STORAGE", "MANAGE_MEDIA", "MANAGE_DOCUMENTS", "WRITE_MEDIA_STORAGE")
        g(PermGroup.SENSORS, "BODY_SENSORS", "BODY_SENSORS_BACKGROUND", "ACTIVITY_RECOGNITION", "HIGH_SAMPLING_RATE_SENSORS", "USE_BIOMETRIC", "USE_FINGERPRINT")
        g(PermGroup.NEARBY, "BLUETOOTH", "BLUETOOTH_ADMIN", "BLUETOOTH_SCAN", "BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE", "BLUETOOTH_PRIVILEGED", "NEARBY_WIFI_DEVICES", "UWB_RANGING", "NFC", "NFC_TRANSACTION_EVENT", "NFC_PREFERRED_PAYMENT_INFO", "ACCESS_WIFI_STATE", "CHANGE_WIFI_STATE", "CHANGE_WIFI_MULTICAST_STATE", "TRANSMIT_IR", "RANGING")
        g(PermGroup.NOTIFICATIONS, "POST_NOTIFICATIONS", "USE_FULL_SCREEN_INTENT", "ACCESS_NOTIFICATION_POLICY", "BIND_NOTIFICATION_LISTENER_SERVICE", "STATUS_BAR")
        g(PermGroup.NETWORK, "INTERNET", "ACCESS_NETWORK_STATE", "CHANGE_NETWORK_STATE", "ACCESS_WIMAX_STATE", "CHANGE_WIMAX_STATE", "READ_BASIC_PHONE_STATE")
        g(PermGroup.SPECIAL, "SYSTEM_ALERT_WINDOW", "WRITE_SETTINGS", "PACKAGE_USAGE_STATS", "REQUEST_INSTALL_PACKAGES", "SCHEDULE_EXACT_ALARM", "INTERACT_ACROSS_PROFILES", "TURN_SCREEN_ON", "LOADER_USAGE_STATS", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "QUERY_ALL_PACKAGES", "REQUEST_DELETE_PACKAGES", "BIND_ACCESSIBILITY_SERVICE", "BIND_DEVICE_ADMIN", "BIND_VPN_SERVICE")
    }

    /** Which group a permission belongs to, by name alone. */
    fun groupOf(name: String): PermGroup {
        explicit[name]?.let { return it }
        // Special access overrides its natural group for the "special" tab, but storage/media stay in Files.
        val n = name.uppercase()
        return when {
            name.startsWith("android.permission.health.") -> PermGroup.HEALTH
            name.startsWith("com.android.voicemail.permission.") -> PermGroup.CALLS
            n.endsWith("ACTIVITY_RECOGNITION") -> PermGroup.SENSORS
            name.startsWith("android.permission.") -> when {
                "LOCATION" in n -> PermGroup.LOCATION
                "BLUETOOTH" in n || "WIFI" in n || "NFC" in n -> PermGroup.NEARBY
                "SMS" in n || "MMS" in n -> PermGroup.MESSAGING
                "CONTACTS" in n -> PermGroup.CONTACTS
                "AUDIO" in n && "RECORD" in n -> PermGroup.MICROPHONE
                "CAMERA" in n -> PermGroup.CAMERA
                "NETWORK" in n -> PermGroup.NETWORK
                "NOTIFICATION" in n -> PermGroup.NOTIFICATIONS
                else -> PermGroup.SYSTEM
            }
            name.startsWith("com.android.alarm.permission.") || name.startsWith("com.android.launcher.permission.") -> PermGroup.SYSTEM
            else -> PermGroup.OTHER
        }
    }

    /** The group shown in lists: special access always sits under Special access. */
    fun displayGroup(name: String, protection: Protection): PermGroup {
        val g = groupOf(name)
        return if (protection == Protection.SPECIAL && g != PermGroup.FILES) PermGroup.SPECIAL else g
    }

    fun fallbackDef(name: String): PermDef {
        val prot = if (name in specialByName) Protection.SPECIAL else Protection.UNKNOWN
        return PermDef(name, prettify(name), null, prot, displayGroup(name, prot), null)
    }

    /** "android.permission.READ_CONTACTS" -> "Read contacts". */
    fun prettify(name: String): String {
        val s = name.substringAfterLast('.').replace('_', ' ').lowercase()
        return s.replaceFirstChar { it.uppercase() }
    }

    fun insight(name: String): Insight? = insights[name]

    private val insights: Map<String, Insight> = buildMap {
        fun i(n: String, risk: Int, what: String, misuse: String, normal: String) = put("android.permission.$n", Insight(what, misuse, normal, risk))
        i("ACCESS_FINE_LOCATION", 3, "Lets the app see exactly where your phone is, down to a few metres, using GPS.",
            "Can build a record of your home, work and every place you visit, which is valuable to advertisers and data brokers.",
            "Maps, sat nav, taxi, delivery, fitness tracking and find-my-phone apps.")
        i("ACCESS_COARSE_LOCATION", 2, "Lets the app see roughly where you are, to around a street or town.",
            "Still enough to know which area you live and work in, and to target you with local adverts.",
            "Weather, local news and shopping apps.")
        i("ACCESS_BACKGROUND_LOCATION", 3, "Lets the app check your location at any time, even when you are not using it.",
            "Silent, round-the-clock tracking. This is the permission stalkerware and data-harvesting apps want most.",
            "Very few apps: family safety, find-my-phone, geofence reminders and some fitness apps.")
        i("ACCESS_MEDIA_LOCATION", 2, "Lets the app read the GPS position saved inside your photos.",
            "Your photos can reveal where you live and where you have been.",
            "Gallery and photo backup apps.")
        i("CAMERA", 3, "Lets the app take photos and record video while it is open.",
            "Could photograph you or your surroundings without you realising. Android shows a green dot when the camera is in use.",
            "Camera, video call, scanner and QR code apps.")
        i("RECORD_AUDIO", 3, "Lets the app record sound from the microphone.",
            "Could listen to conversations around the phone. Android shows a green dot when the microphone is in use.",
            "Voice notes, calls, video, dictation and music recognition apps.")
        i("READ_CONTACTS", 3, "Lets the app read every contact on your phone: names, numbers, emails and addresses.",
            "Your whole address book can be uploaded and used to profile you and the people you know, without their consent.",
            "Messaging, dialler, email and contact backup apps.")
        i("WRITE_CONTACTS", 2, "Lets the app add, change or delete your contacts.",
            "Could alter or wipe contact details.", "Contact managers, dialler and sync apps.")
        i("GET_ACCOUNTS", 2, "Lets the app see the list of accounts on the phone, such as your Google and email accounts.",
            "Reveals your email addresses, which can tie your activity together across apps.",
            "Email, sync and account-based apps.")
        i("READ_PHONE_STATE", 2, "Lets the app see your phone's status, network and whether you are on a call.",
            "Historically used to read unique phone identifiers for tracking.",
            "Dialler, call-recording and some banking or carrier apps.")
        i("READ_PHONE_NUMBERS", 2, "Lets the app read your phone number.", "Your number can be collected and linked to your identity.", "Messaging and carrier apps.")
        i("CALL_PHONE", 3, "Lets the app ring phone numbers without you pressing call.",
            "Could ring premium-rate numbers and cost you money.", "Dialler and contact apps.")
        i("READ_CALL_LOG", 3, "Lets the app read who you have called and who called you, and when.",
            "Shows your relationships and daily patterns.", "Dialler and call-blocking apps only.")
        i("WRITE_CALL_LOG", 2, "Lets the app change or delete your call history.", "Could hide calls from you.", "Dialler apps.")
        i("ANSWER_PHONE_CALLS", 2, "Lets the app answer incoming calls.", "Could answer calls without you knowing.", "Dialler, car and smartwatch apps.")
        i("PROCESS_OUTGOING_CALLS", 2, "Lets the app see the numbers you dial and redirect calls.", "Could reroute your calls.", "Call-management apps.")
        i("READ_SMS", 3, "Lets the app read all your text messages.",
            "Texts contain bank codes, one-time passwords and private conversations.", "Your default messaging app only.")
        i("SEND_SMS", 3, "Lets the app send text messages.", "Could send premium-rate texts that cost you money, or spam your contacts.", "Your default messaging app only.")
        i("RECEIVE_SMS", 3, "Lets the app see texts as they arrive.", "Could intercept one-time passcodes and bank codes.", "Your default messaging app and some carrier apps.")
        i("RECEIVE_MMS", 2, "Lets the app receive picture and group messages.", "Could read incoming MMS.", "Messaging apps.")
        i("READ_CALENDAR", 2, "Lets the app read your calendar events.", "Reveals where you will be, when, and who with.", "Calendar, email and scheduling apps.")
        i("WRITE_CALENDAR", 2, "Lets the app add or change calendar events.", "Could add spam events or delete appointments.", "Calendar and booking apps.")
        i("READ_EXTERNAL_STORAGE", 2, "Lets the app read files in shared storage, such as photos and downloads.",
            "Older Android versions gave broad access to all your media and documents.", "Gallery, file manager and media apps.")
        i("WRITE_EXTERNAL_STORAGE", 2, "Lets the app create and change files in shared storage.", "Could change or delete your files.", "File manager, camera and download apps.")
        i("READ_MEDIA_IMAGES", 2, "Lets the app see all photos on the phone.", "Your photos are very personal and can contain location data.", "Gallery, photo editing and social apps.")
        i("READ_MEDIA_VIDEO", 2, "Lets the app see all videos on the phone.", "Your videos are very personal.", "Gallery and video apps.")
        i("READ_MEDIA_AUDIO", 1, "Lets the app see music and audio files.", "Could see voice recordings you have saved.", "Music players and podcast apps.")
        i("READ_MEDIA_VISUAL_USER_SELECTED", 0, "Lets the app see only the photos and videos you pick.", "Low risk: you choose what it sees.", "Any app that lets you attach photos.")
        i("MANAGE_EXTERNAL_STORAGE", 3, "\"All files access\": lets the app read and change almost every file on your phone.",
            "Complete access to your documents, downloads and media.", "File managers, backup and antivirus apps only.")
        i("BODY_SENSORS", 2, "Lets the app read sensors such as heart rate.", "Health data is sensitive and valuable to insurers and advertisers.", "Fitness and smartwatch apps.")
        i("BODY_SENSORS_BACKGROUND", 3, "Lets the app read heart rate and similar sensors even when you are not using it.", "Continuous health monitoring in the background.", "Smartwatch companion apps.")
        i("ACTIVITY_RECOGNITION", 1, "Lets the app tell if you are walking, running, cycling or driving.", "Builds a picture of your daily routine.", "Step counters, fitness and driving apps.")
        i("BLUETOOTH_SCAN", 2, "Lets the app look for Bluetooth devices nearby.", "Nearby devices can be used to work out where you are.", "Headphone, smartwatch and device-finder apps.")
        i("BLUETOOTH_CONNECT", 1, "Lets the app connect to paired Bluetooth devices.", "Could talk to your headphones, watch or car.", "Headphone, smartwatch and car apps.")
        i("BLUETOOTH_ADVERTISE", 1, "Lets the app broadcast to Bluetooth devices nearby.", "Could make your phone discoverable to others.", "File sharing and device setup apps.")
        i("NEARBY_WIFI_DEVICES", 1, "Lets the app find and connect to Wi-Fi devices nearby.", "Nearby networks can reveal your location.", "Casting, printing and smart-home apps.")
        i("UWB_RANGING", 1, "Lets the app measure exact distance to nearby ultra-wideband devices.", "Precise indoor positioning.", "Digital car keys and item trackers.")
        i("NFC", 1, "Lets the app use NFC (tap to pay or read tags).", "Could read cards or tags held near the phone.", "Payment, transport and tag-reading apps.")
        i("POST_NOTIFICATIONS", 0, "Lets the app send you notifications.", "Can be used for spam and pushy adverts.", "Most apps.")
        i("INTERNET", 1, "Lets the app go online.",
            "Anything the app can see can be sent off the phone. An app without this permission cannot send your data anywhere.",
            "Almost every app. Offline tools such as calculators, torches and Auditly do not need it.")
        i("ACCESS_NETWORK_STATE", 0, "Lets the app see whether you are online and on Wi-Fi or mobile data.", "Very low risk.", "Most apps that go online.")
        i("ACCESS_WIFI_STATE", 1, "Lets the app see details of your Wi-Fi connection.", "Wi-Fi network names can reveal where you are.", "Network and casting apps.")
        i("SYSTEM_ALERT_WINDOW", 3, "\"Appear on top\": lets the app draw over other apps.",
            "Used by scam and banking-trojan apps to put fake login screens over real ones.", "Chat bubbles, screen filters, floating video and screenshot buttons.")
        i("WRITE_SETTINGS", 2, "Lets the app change system settings such as brightness, ringtone and screen timeout.", "Could change how your phone behaves.", "Brightness, ringtone and automation apps.")
        i("PACKAGE_USAGE_STATS", 2, "\"Usage access\": lets the app see which apps you use and for how long.", "Shows your habits in detail.", "Screen-time, battery and launcher apps.")
        i("REQUEST_INSTALL_PACKAGES", 3, "\"Install unknown apps\": lets the app install other apps.",
            "The main way malware gets onto Android phones from outside the Play Store.", "App stores, file managers and browsers you download APKs with.")
        i("SCHEDULE_EXACT_ALARM", 0, "Lets the app run at an exact time.", "Can drain battery if overused.", "Alarm, calendar and reminder apps.")
        i("USE_FULL_SCREEN_INTENT", 1, "Lets the app show full-screen alerts, even on the lock screen.", "Could be used for intrusive pop-ups.", "Alarm and calling apps.")
        i("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", 1, "Lets the app ask to keep running without battery limits.", "Lets an app stay active in the background.", "Messaging, alarms and fitness tracking.")
        i("QUERY_ALL_PACKAGES", 1, "Lets the app see the full list of apps you have installed.",
            "Your app list says a lot about you: your bank, health, religion and dating apps.", "Launchers, antivirus and auditing apps such as Auditly.")
        i("REQUEST_DELETE_PACKAGES", 0, "Lets the app ask to uninstall apps. Android always asks you first.", "Low risk: you confirm every uninstall.", "App managers and Auditly.")
        i("RECEIVE_BOOT_COMPLETED", 0, "Lets the app start when the phone switches on.", "Keeps the app running in the background.", "Alarms, messaging and anything with reminders.")
        i("WAKE_LOCK", 0, "Lets the app stop the phone going to sleep.", "Battery drain.", "Music, navigation and download apps.")
        i("FOREGROUND_SERVICE", 0, "Lets the app keep working with a visible notification.", "Keeps the app running.", "Music, navigation and fitness tracking.")
        i("VIBRATE", 0, "Lets the app vibrate the phone.", "Harmless.", "Most apps.")
        i("USE_BIOMETRIC", 0, "Lets the app ask for your fingerprint or face. It never sees the fingerprint itself.", "Low risk.", "Banking and password apps.")
        i("READ_CELL_BROADCASTS", 1, "Lets the app read emergency alert broadcasts.", "Low risk.", "Messaging and alert apps.")
    }
}
