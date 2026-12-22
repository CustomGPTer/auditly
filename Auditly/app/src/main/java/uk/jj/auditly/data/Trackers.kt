// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

enum class TrackerKind(val title: String, val blurb: String) {
    ADS("Advertising", "Shows adverts and builds an advertising profile of you."),
    ANALYTICS("Analytics", "Records how you use the app and sends it to a company."),
    ATTRIBUTION("Marketing attribution", "Tracks which advert led you to install or buy, often across apps."),
    PROFILING("Profiling", "Collects detailed behaviour, sessions or recordings of your screen."),
    CRASH("Crash reporting", "Sends error reports when the app breaks. Usually lower risk."),
    MESSAGING("Push & engagement", "Sends you marketing notifications and tracks if you open them."),
}

data class TrackerSig(val id: String, val name: String, val company: String, val kind: TrackerKind, val prefixes: List<String>)

/** Built-in, offline list of known tracking libraries, matched by code package names. */
object TrackerCatalog {
    private fun t(id: String, name: String, company: String, kind: TrackerKind, vararg p: String) = TrackerSig(id, name, company, kind, p.toList())

    val all: List<TrackerSig> = listOf(
        t("admob", "Google AdMob", "Google", TrackerKind.ADS, "com.google.android.gms.ads", "com.google.ads"),
        t("gads_ima", "Google IMA", "Google", TrackerKind.ADS, "com.google.ads.interactivemedia"),
        t("firebase_analytics", "Firebase Analytics", "Google", TrackerKind.ANALYTICS, "com.google.firebase.analytics", "com.google.android.gms.measurement"),
        t("google_analytics", "Google Analytics", "Google", TrackerKind.ANALYTICS, "com.google.android.gms.analytics", "com.google.analytics"),
        t("google_tagmanager", "Google Tag Manager", "Google", TrackerKind.ANALYTICS, "com.google.android.gms.tagmanager"),
        t("crashlytics", "Crashlytics", "Google", TrackerKind.CRASH, "com.google.firebase.crashlytics", "com.crashlytics"),
        t("fb_analytics", "Facebook Analytics", "Meta", TrackerKind.ANALYTICS, "com.facebook.appevents", "com.facebook.marketing"),
        t("fb_ads", "Facebook Audience Network", "Meta", TrackerKind.ADS, "com.facebook.ads"),
        t("fb_login", "Facebook Login & Share", "Meta", TrackerKind.PROFILING, "com.facebook.login", "com.facebook.share"),
        t("appsflyer", "AppsFlyer", "AppsFlyer", TrackerKind.ATTRIBUTION, "com.appsflyer"),
        t("adjust", "Adjust", "Adjust", TrackerKind.ATTRIBUTION, "com.adjust.sdk"),
        t("branch", "Branch", "Branch Metrics", TrackerKind.ATTRIBUTION, "io.branch"),
        t("kochava", "Kochava", "Kochava", TrackerKind.ATTRIBUTION, "com.kochava"),
        t("singular", "Singular", "Singular", TrackerKind.ATTRIBUTION, "com.singular.sdk"),
        t("tenjin", "Tenjin", "Tenjin", TrackerKind.ATTRIBUTION, "com.tenjin"),
        t("amplitude", "Amplitude", "Amplitude", TrackerKind.ANALYTICS, "com.amplitude"),
        t("mixpanel", "Mixpanel", "Mixpanel", TrackerKind.ANALYTICS, "com.mixpanel"),
        t("segment", "Segment", "Twilio", TrackerKind.ANALYTICS, "com.segment.analytics"),
        t("flurry", "Flurry", "Yahoo", TrackerKind.ANALYTICS, "com.flurry"),
        t("heap", "Heap", "Heap", TrackerKind.ANALYTICS, "com.heapanalytics", "io.heap"),
        t("countly", "Countly", "Countly", TrackerKind.ANALYTICS, "ly.count"),
        t("matomo", "Matomo", "Matomo", TrackerKind.ANALYTICS, "org.matomo"),
        t("snowplow", "Snowplow", "Snowplow", TrackerKind.ANALYTICS, "com.snowplowanalytics"),
        t("yandex_metrica", "AppMetrica", "Yandex", TrackerKind.ANALYTICS, "com.yandex.metrica", "io.appmetrica"),
        t("comscore", "Comscore", "Comscore", TrackerKind.ANALYTICS, "com.comscore"),
        t("nielsen", "Nielsen", "Nielsen", TrackerKind.ANALYTICS, "com.nielsen"),
        t("appcenter", "App Center", "Microsoft", TrackerKind.ANALYTICS, "com.microsoft.appcenter"),
        t("newrelic", "New Relic", "New Relic", TrackerKind.ANALYTICS, "com.newrelic"),
        t("datadog", "Datadog", "Datadog", TrackerKind.ANALYTICS, "com.datadog"),
        t("optimizely", "Optimizely", "Optimizely", TrackerKind.ANALYTICS, "com.optimizely"),
        t("sentry", "Sentry", "Sentry", TrackerKind.CRASH, "io.sentry"),
        t("bugsnag", "Bugsnag", "SmartBear", TrackerKind.CRASH, "com.bugsnag"),
        t("instabug", "Instabug", "Instabug", TrackerKind.CRASH, "com.instabug"),
        t("smartlook", "Smartlook", "Cisco", TrackerKind.PROFILING, "com.smartlook"),
        t("uxcam", "UXCam", "UXCam", TrackerKind.PROFILING, "com.uxcam"),
        t("hotjar", "Contentsquare / Hotjar", "Contentsquare", TrackerKind.PROFILING, "com.contentsquare", "com.hotjar"),
        t("fullstory", "FullStory", "FullStory", TrackerKind.PROFILING, "com.fullstory"),
        t("unity_ads", "Unity Ads", "Unity", TrackerKind.ADS, "com.unity3d.ads", "com.unity3d.services"),
        t("applovin", "AppLovin", "AppLovin", TrackerKind.ADS, "com.applovin"),
        t("ironsource", "ironSource", "Unity", TrackerKind.ADS, "com.ironsource"),
        t("vungle", "Vungle / Liftoff", "Liftoff", TrackerKind.ADS, "com.vungle"),
        t("chartboost", "Chartboost", "Chartboost", TrackerKind.ADS, "com.chartboost"),
        t("inmobi", "InMobi", "InMobi", TrackerKind.ADS, "com.inmobi"),
        t("mintegral", "Mintegral", "Mintegral", TrackerKind.ADS, "com.mbridge.msdk", "com.mintegral"),
        t("pangle", "Pangle", "ByteDance", TrackerKind.ADS, "com.bytedance.sdk.openadsdk", "com.bytedance.sdk"),
        t("tiktok", "TikTok Business SDK", "ByteDance", TrackerKind.ATTRIBUTION, "com.tiktok"),
        t("adcolony", "AdColony", "Digital Turbine", TrackerKind.ADS, "com.adcolony"),
        t("tapjoy", "Tapjoy", "Digital Turbine", TrackerKind.ADS, "com.tapjoy"),
        t("fyber", "Fyber", "Digital Turbine", TrackerKind.ADS, "com.fyber"),
        t("mopub", "MoPub", "AppLovin", TrackerKind.ADS, "com.mopub"),
        t("startapp", "Start.io", "Start.io", TrackerKind.ADS, "com.startapp"),
        t("criteo", "Criteo", "Criteo", TrackerKind.ADS, "com.criteo"),
        t("ogury", "Ogury", "Ogury", TrackerKind.ADS, "io.presage", "co.ogury"),
        t("smaato", "Smaato", "Smaato", TrackerKind.ADS, "com.smaato"),
        t("pubnative", "Verve / PubNative", "Verve", TrackerKind.ADS, "net.pubnative"),
        t("bidmachine", "BidMachine", "BidMachine", TrackerKind.ADS, "io.bidmachine"),
        t("huawei_ads", "Huawei Ads", "Huawei", TrackerKind.ADS, "com.huawei.hms.ads"),
        t("huawei_analytics", "Huawei Analytics", "Huawei", TrackerKind.ANALYTICS, "com.huawei.hms.analytics"),
        t("mytarget", "myTarget", "VK", TrackerKind.ADS, "com.my.target"),
        t("moat", "Moat", "Oracle", TrackerKind.ADS, "com.moat"),
        t("ias", "Integral Ad Science", "IAS", TrackerKind.ADS, "com.integralads"),
        t("onesignal", "OneSignal", "OneSignal", TrackerKind.MESSAGING, "com.onesignal"),
        t("braze", "Braze", "Braze", TrackerKind.MESSAGING, "com.braze", "com.appboy"),
        t("clevertap", "CleverTap", "CleverTap", TrackerKind.MESSAGING, "com.clevertap"),
        t("airship", "Airship", "Airship", TrackerKind.MESSAGING, "com.urbanairship"),
        t("leanplum", "Leanplum", "CleverTap", TrackerKind.MESSAGING, "com.leanplum"),
        t("batch", "Batch", "Batch", TrackerKind.MESSAGING, "com.batch.android"),
        t("pushwoosh", "Pushwoosh", "Pushwoosh", TrackerKind.MESSAGING, "com.pushwoosh"),
        t("localytics", "Localytics", "Upland", TrackerKind.ANALYTICS, "com.localytics"),
    )
    val byId: Map<String, TrackerSig> = all.associateBy { it.id }

    /** Goes up whenever the list or the matching changes, so apps already checked are checked again. */
    const val RULES = 2

    /**
     * Small helper code that shares a tracker's package name but isn't the tracker: reading or clearing the
     * phone's advertising ID, and the switch Google's push messages use to look for Analytics.
     */
    private val notTrackers = listOf("com.google.android.gms.ads.identifier", "com.google.firebase.analytics.connector")

    /** Prefix (with trailing dot) → id, longest first so the most specific wins. No id means it isn't a tracker. */
    private val prefixes: List<Pair<String, String?>> =
        (all.flatMap { s -> s.prefixes.map { "$it." to s.id } } + notTrackers.map { "$it." to null }).sortedByDescending { it.first.length }

    /** Which trackers a set of dotted class names contains. */
    fun match(classNames: Sequence<String>): Set<String> {
        val found = HashSet<String>()
        for (c in classNames) {
            for ((p, id) in prefixes) if (c.startsWith(p)) { if (id != null) found += id; break }
        }
        return found
    }
}

/** Finds tracker code inside an app, offline. */
fun interface TrackerSource {
    /** The trackers found, or null when the app's code couldn't be read, which is not the same as finding none. */
    suspend fun trackers(app: AppEntry): Set<String>?
}

private val dexName = Regex("classes\\d*\\.dex")

/** Reads the class names straight out of each classes*.dex inside the app's package files. */
class DexTrackerScanner : TrackerSource {
    override suspend fun trackers(app: AppEntry): Set<String>? = withContext(Dispatchers.IO) {
        val files = listOfNotNull(app.sourceDir) + app.splitDirs
        if (files.isEmpty()) return@withContext null
        val out = HashSet<String>()
        val allRead = files.all { f ->
            runCatching {
                ZipFile(f).use { zip ->
                    zip.entries().asSequence().filter { dexName.matches(it.name) }.forEach { e ->
                        require(e.size <= 120_000_000) { "Too large to read" }
                        val bytes = zip.getInputStream(e).use { it.readBytes() }
                        out += TrackerCatalog.match(DexReader.classNames(bytes))
                    }
                }
            }.isSuccess
        }
        if (allRead) out else null
    }
}

object DexReader {
    /** Every type in a DEX file as a dotted Java class name, e.g. "com.example.Foo". */
    fun classNames(dex: ByteArray): Sequence<String> = sequence {
        if (dex.size < 0x70 || dex[0] != 'd'.code.toByte() || dex[1] != 'e'.code.toByte() || dex[2] != 'x'.code.toByte()) return@sequence
        val b = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
        val stringIdsOff = b.getInt(0x3C)
        val typeIdsSize = b.getInt(0x40)
        val typeIdsOff = b.getInt(0x44)
        for (i in 0 until typeIdsSize) {
            val si = b.getInt(typeIdsOff + i * 4)
            var p = b.getInt(stringIdsOff + si * 4)
            // skip uleb128 length
            while (dex[p].toInt() and 0x80 != 0) p++
            p++
            if (dex[p] != 'L'.code.toByte()) continue
            val start = p + 1
            var end = start
            while (end < dex.size && dex[end] != ';'.code.toByte() && dex[end] != 0.toByte()) end++
            val chars = CharArray(end - start)
            for (k in chars.indices) { val c = dex[start + k].toInt().toChar(); chars[k] = if (c == '/') '.' else c }
            yield(String(chars))
        }
    }
}
