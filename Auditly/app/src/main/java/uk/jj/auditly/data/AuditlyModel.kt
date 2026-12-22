// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class ScanState(
    val result: ScanResult? = null,
    val scanning: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val error: String? = null,
)

data class TrackerProgress(val done: Int, val total: Int)

/** Turns the background watcher on and off. */
interface WatchControl {
    fun enable() {}
    fun disable() {}
}

/** Shows alerts about changes. */
fun interface ChangeNotifier {
    fun notify(events: List<ChangeEvent>, mode: AlertMode, defOf: (String) -> PermDef)
}

/** App-wide state holder. One per process. */
class AuditlyModel(
    private val source: AppSource,
    val details: DetailSource,
    private val settingsStore: SettingsStore,
    val icons: IconProvider,
    private val scope: CoroutineScope,
    private val trackerSource: TrackerSource = TrackerSource { emptySet() },
    private val specialSource: SpecialSource = SpecialSource { SpecialReport() },
    val vault: Vault = Vault(MemoryBlobStore()),
    private val patchAgeDays: () -> Int? = { null },
    private val watch: WatchControl = object : WatchControl {},
    private val notifier: ChangeNotifier = ChangeNotifier { _, _, _ -> },
    val power: PowerControl = NoPower(),
    val usage: UsageSource = NoUsage(),
    /** Called with phone score, grade letter, risky changes in the last day and audit time, for the widget. */
    private val onSummary: (Int, String, Int, Long) -> Unit = { _, _, _, _ -> },
) {
    private val _scan = MutableStateFlow(ScanState())
    val scan: StateFlow<ScanState> = _scan.asStateFlow()
    val settings: StateFlow<UiSettings?> = settingsStore.flow.stateIn(scope, SharingStarted.Eagerly, null)

    private val _special = MutableStateFlow<SpecialReport?>(null)
    val special: StateFlow<SpecialReport?> = _special.asStateFlow()
    private val _trackers = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val trackers: StateFlow<Map<String, Set<String>>> = _trackers.asStateFlow()
    private val _trackerProgress = MutableStateFlow<TrackerProgress?>(null)
    val trackerProgress: StateFlow<TrackerProgress?> = _trackerProgress.asStateFlow()
    private val _audit = MutableStateFlow<AuditResult?>(null)
    val audit: StateFlow<AuditResult?> = _audit.asStateFlow()
    private val _events = MutableStateFlow<List<ChangeEvent>>(emptyList())
    val events: StateFlow<List<ChangeEvent>> = _events.asStateFlow()
    /** Changes found by the most recent in-app scan. */
    private val _fresh = MutableStateFlow<List<ChangeEvent>>(emptyList())
    val fresh: StateFlow<List<ChangeEvent>> = _fresh.asStateFlow()

    private var job: Job? = null
    private val vaultLock = Mutex()

    init {
        scope.launch { _events.value = withContext(Dispatchers.IO) { vault.events() } }
        scope.launch { power.refresh(settings.filterNotNull().first().powerOn) }
    }

    /** Something changed while a scan was still running, so go round once more. */
    @Volatile private var again = false
    private var finishedAt = 0L

    /** [keepFresh] keeps the "since last time" list, for scans Auditly starts by itself. */
    fun rescan(keepFresh: Boolean = false) {
        if (job?.isActive == true) { again = true; return }
        job = scope.launch {
            var keep = keepFresh
            do {
                again = false
                scanOnce(keep)
                keep = true
            } while (again)
            finishedAt = System.nanoTime()
        }
    }

    /** Back from Android's settings, an uninstall or another app: the lists may be out of date. */
    fun refreshOnReturn() {
        if (_scan.value.result == null) return
        if (job?.isActive != true && System.nanoTime() - finishedAt < 2_000_000_000L) return
        rescan(keepFresh = true)
    }

    /** An app was installed, updated, switched off or removed while Auditly is open. */
    fun appsChanged() { if (_scan.value.result != null) rescan(keepFresh = true) }

    private suspend fun scanOnce(keepFresh: Boolean) {
        _scan.update { it.copy(scanning = true, error = null) }
        val result = runCatching { source.scan { d, t -> _scan.update { s -> s.copy(done = d, total = t) } } }
            .onFailure { e -> _scan.update { it.copy(scanning = false, error = e.message ?: "Scan failed") } }
            .getOrNull() ?: return
        val special = runCatching { specialSource.report() }.getOrDefault(SpecialReport())
        _scan.update { it.copy(result = result, scanning = false) }
        _special.value = special
        val trackers = scanTrackers(result, special, live = true) ?: return
        val s = settings.filterNotNull().first()
        if (s.watcherOn) {
            val found = record(result, trackers, notify = false, keepMonths = s.keepMonths, mode = s.alertMode)
            _fresh.value = if (keepFresh) (found + _fresh.value).distinctBy { it.id } else found
        }
    }

    /** Tracker results from the cache, plus a fresh scan of anything new or updated. Null if it stopped early to start again. */
    private suspend fun scanTrackers(result: ScanResult, special: SpecialReport, live: Boolean): Map<String, Set<String>>? {
        val cache = withContext(Dispatchers.IO) { vault.trackerCache() }
        val found = ConcurrentHashMap<String, Set<String>>()
        val wanted = result.apps.filter { it.trackersWanted }
        val todo = ArrayList<AppEntry>()
        for (a in wanted) {
            val c = cache[a.packageName]
            if (c != null && c.first == Vault.versionKey(a)) found[a.packageName] = c.second else todo += a
        }
        if (live) { _trackers.value = HashMap(found); refreshAudit(result, special, complete = todo.isEmpty()) }
        if (todo.isNotEmpty()) {
            if (live) _trackerProgress.value = TrackerProgress(0, todo.size)
            val done = AtomicInteger(0)
            coroutineScope {
                todo.chunked(((todo.size + 1) / 2).coerceAtLeast(1)).map { chunk ->
                    async(Dispatchers.IO) {
                        for (a in chunk) {
                            if (live && again) break
                            // Code that couldn't be read is left out: "couldn't check" must never look like "none found".
                            runCatching { trackerSource.trackers(a) }.getOrNull()?.let { found[a.packageName] = it }
                            val n = done.incrementAndGet()
                            if (live) {
                                _trackerProgress.value = TrackerProgress(n, todo.size)
                                if (n % 10 == 0) { _trackers.value = HashMap(found); refreshAudit(result, special, complete = false) }
                            }
                        }
                    }
                }.awaitAll()
            }
            withContext(Dispatchers.IO) {
                vault.saveTrackerCache(wanted.filter { found.containsKey(it.packageName) }.associate { it.packageName to (Vault.versionKey(it) to found.getValue(it.packageName)) })
            }
        }
        if (live && again) return null
        if (live) {
            _trackerProgress.value = null
            _trackers.value = HashMap(found)
            refreshAudit(result, special, complete = true)
        }
        return found
    }

    private fun refreshAudit(r: ScanResult, special: SpecialReport, complete: Boolean) {
        val a = Auditor.audit(r, _trackers.value, complete, special, patchAgeDays())
        _audit.value = a
        if (complete) pushSummary(a.phone.score, a.phone.grade.name, r.scannedAt)
    }

    private fun pushSummary(score: Int, grade: String, at: Long) {
        val day = System.currentTimeMillis() - 86_400_000L
        runCatching { onSummary(score, grade, _events.value.count { it.risky && it.at >= day }, at) }
    }

    // ---------------------------------------------------------------- Stage 3

    /** Every issue worth fixing, worst first, minus ones the person chose to keep. */
    fun fixList(kept: Set<String>): List<FixItem> {
        val r = _scan.value.result ?: return emptyList()
        val a = _audit.value ?: return emptyList()
        return Auditor.fixes(r, a).filter { it.key !in kept }
    }

    fun keepIssue(key: String) = updateSettings { it.copy(keptIssues = it.keptIssues + key) }
    fun resetKept() = updateSettings { it.copy(keptIssues = emptySet()) }

    fun setPower(on: Boolean) {
        updateSettings { it.copy(powerOn = on) }
        power.refresh(on)
    }

    /** Compares with the last snapshot, saves the changes, and optionally alerts. */
    private suspend fun record(r: ScanResult, trackers: Map<String, Set<String>>, notify: Boolean, keepMonths: Int, mode: AlertMode): List<ChangeEvent> =
        vaultLock.withLock {
            withContext(Dispatchers.IO) {
                val old = vault.snapshot()
                // A newer check has already been saved: comparing backwards would undo its changes.
                if (old != null && old.takenAt > r.scannedAt) return@withContext emptyList()
                val snap = Snapshots.of(r, trackers, old)
                val ev = Snapshots.diff(old, snap) { r.permDef(it) }
                vault.saveSnapshot(snap)
                val cutoff = if (keepMonths <= 0) 0L else r.scannedAt - keepMonths * 30L * 86_400_000L
                val all = (ev + vault.events()).filter { it.at >= cutoff }.distinctBy { it.id }.sortedByDescending { it.at }.take(5000)
                vault.saveEvents(all)
                _events.value = all
                if (notify && ev.isNotEmpty()) notifier.notify(ev.filter { it.type != ChangeType.BASELINE }, mode) { r.permDef(it) }
                _audit.value?.let { pushSummary(it.phone.score, it.phone.grade.name, r.scannedAt) }
                ev
            }
        }

    /** Called by the background job: a full check that only re-reads trackers for changed apps. */
    suspend fun backgroundCheck() {
        val s = settingsStore.flow.first()
        if (!s.watcherOn) return
        val result = runCatching { source.scan { _, _ -> } }.getOrNull() ?: return
        val special = runCatching { specialSource.report() }.getOrDefault(SpecialReport())
        val trackers = scanTrackers(result, special, live = false) ?: return
        record(result, trackers, notify = true, keepMonths = s.keepMonths, mode = s.alertMode)
        val a = Auditor.audit(result, trackers, true, special, patchAgeDays())
        pushSummary(a.phone.score, a.phone.grade.name, result.scannedAt)
    }

    fun setWatcher(on: Boolean) {
        scope.launch {
            settingsStore.update { it.copy(watcherOn = on, watcherAsked = true) }
            if (on) {
                watch.enable()
                val r = _scan.value.result
                if (r != null) {
                    val s = settings.filterNotNull().first()
                    record(r, _trackers.value, notify = false, keepMonths = s.keepMonths, mode = s.alertMode)
                }
            } else watch.disable()
        }
    }

    fun dismissWatcherOffer() = updateSettings { it.copy(watcherAsked = true) }

    fun clearTimeline() {
        scope.launch { vaultLock.withLock { withContext(Dispatchers.IO) { vault.saveEvents(emptyList()) }; _events.value = emptyList(); _fresh.value = emptyList() } }
    }

    fun updateSettings(change: (UiSettings) -> UiSettings) { scope.launch { settingsStore.update(change) } }

    fun wipe() {
        scope.launch {
            watch.disable()
            withContext(Dispatchers.IO) { vault.wipe() }
            _events.value = emptyList(); _fresh.value = emptyList()
            settingsStore.wipe()
            power.refresh(false)
            runCatching { onSummary(-1, "", 0, 0) }
        }
    }
}

/** Supplies app icons for display. */
interface IconProvider {
    suspend fun icon(pkg: String, sizePx: Int): ImageBitmap?
    fun cached(pkg: String, sizePx: Int): ImageBitmap?
}

class DeviceIcons(context: Context) : IconProvider {
    private val pm = context.applicationContext.packageManager
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    override fun cached(pkg: String, sizePx: Int): ImageBitmap? = cache.get("$pkg@$sizePx")
    override suspend fun icon(pkg: String, sizePx: Int): ImageBitmap? {
        cached(pkg, sizePx)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(pkg).toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap() }
                .getOrNull()?.also { cache.put("$pkg@$sizePx", it) }
        }
    }
}

/** Drawn icons for previews and tests: a rounded tile with the app's first letter. */
class LetterIcons : IconProvider {
    private val cache = HashMap<String, ImageBitmap>()
    private val palette = intArrayOf(0xFF2BD4BD.toInt(), 0xFF5B8CFF.toInt(), 0xFFFFB547.toInt(), 0xFFFF6B8A.toInt(), 0xFF8B7CFF.toInt(), 0xFF3DDC97.toInt(), 0xFF38BDF8.toInt(), 0xFFFF8A4C.toInt())
    override fun cached(pkg: String, sizePx: Int): ImageBitmap? = cache["$pkg@$sizePx"]
    override suspend fun icon(pkg: String, sizePx: Int): ImageBitmap = cache.getOrPut("$pkg@$sizePx") {
        val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val h = pkg.hashCode().let { if (it < 0) -it else it }
        val c1 = palette[h % palette.size]; val c2 = palette[(h / 7) % palette.size]
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), c1, c2, Shader.TileMode.CLAMP) }
        c.drawRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), sizePx * 0.28f, sizePx * 0.28f, p)
        val letter = pkg.substringAfterLast('.').firstOrNull()?.uppercase() ?: "A"
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = sizePx * 0.5f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(letter, sizePx / 2f, sizePx / 2f - (t.descent() + t.ascent()) / 2, t)
        b.asImageBitmap()
    }
}
