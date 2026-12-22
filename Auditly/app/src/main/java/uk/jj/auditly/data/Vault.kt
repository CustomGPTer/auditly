// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Somewhere to keep Auditly's own records. */
interface BlobStore {
    fun read(name: String): ByteArray?
    fun write(name: String, data: ByteArray)
    fun clear()
}

/** Files encrypted with an AES-256-GCM key that lives in the phone's secure hardware and can't be copied off. */
class KeystoreBlobStore(context: Context) : BlobStore {
    private val dir = File(context.applicationContext.noBackupFilesDir, "vault").apply { mkdirs() }
    private val alias = "auditly_vault_v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return gen.generateKey()
    }

    @Synchronized override fun read(name: String): ByteArray? = runCatching {
        val f = File(dir, name)
        if (!f.exists()) return null
        val all = f.readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12)))
        c.doFinal(all, 12, all.size - 12)
    }.getOrNull()

    /** If the phone's key store or storage is having trouble, the old file stays; the next check tries again. */
    @Synchronized override fun write(name: String, data: ByteArray) {
        runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            val out = c.iv + c.doFinal(data)
            val tmp = File(dir, "$name.tmp")
            tmp.writeBytes(out)
            tmp.renameTo(File(dir, name))
        }
    }

    @Synchronized override fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) }
    }
}

class MemoryBlobStore : BlobStore {
    private val m = HashMap<String, ByteArray>()
    @Synchronized override fun read(name: String) = m[name]
    @Synchronized override fun write(name: String, data: ByteArray) { m[name] = data }
    @Synchronized override fun clear() = m.clear()
}

// ---------------------------------------------------------------- snapshots and changes

data class AppSnap(
    val label: String, val version: String, val code: Long, val updated: Long, val signer: String?,
    val requested: Set<String>, val granted: Set<String>, val trackers: Set<String>?, val launcher: Boolean, val source: InstallSource,
)

data class Snapshot(
    val takenAt: Long, val apps: Map<String, AppSnap>,
    /** Which version of the tracker list was used. Results from different lists can't be compared. */
    val trackerRules: Int = TrackerCatalog.RULES,
)

enum class ChangeType(val title: String) {
    BASELINE("Started watching"),
    INSTALLED("Installed"),
    UNINSTALLED("Uninstalled"),
    UPDATED("Updated"),
    PERMISSION_ADDED("Asks for new permissions"),
    PERMISSION_REMOVED("Dropped permissions"),
    ACCESS_ON("Access switched on"),
    ACCESS_OFF("Access switched off"),
    SIGNER_CHANGED("Signing key changed"),
    TRACKER_ADDED("New tracker code"),
    TRACKER_REMOVED("Tracker code removed"),
}

data class ChangeEvent(
    val at: Long,
    val type: ChangeType,
    val pkg: String,
    val label: String,
    val items: List<String> = emptyList(),
    val fromVersion: String? = null,
    val toVersion: String? = null,
    val risky: Boolean = false,
) {
    val id: String get() = "$at:$pkg:${type.name}"
}

object Snapshots {
    fun of(r: ScanResult, trackers: Map<String, Set<String>>, before: Snapshot? = null): Snapshot = Snapshot(
        r.scannedAt,
        r.apps.associate { a ->
            // If the code can't be read this time, keep what was found last time rather than losing it.
            val found = trackers[a.packageName] ?: before?.takeIf { it.trackerRules == TrackerCatalog.RULES }?.apps?.get(a.packageName)?.trackers
            a.packageName to AppSnap(a.label, a.versionName, a.versionCode, a.lastUpdate, a.signer, a.requestedNames, a.grantedNames, found, a.hasLauncher, a.source)
        }
    )

    /** Everything that changed between two snapshots, newest scan time stamped on each event. */
    fun diff(old: Snapshot?, new: Snapshot, defOf: (String) -> PermDef): List<ChangeEvent> {
        val now = new.takenAt
        if (old == null) return listOf(ChangeEvent(now, ChangeType.BASELINE, "", "${new.apps.size} apps", items = listOf(new.apps.size.toString())))
        fun sensitive(p: String) = defOf(p).protection.userControlled && p != "android.permission.POST_NOTIFICATIONS"
        val out = ArrayList<ChangeEvent>()
        for ((pkg, n) in new.apps) {
            val o = old.apps[pkg]
            if (o == null) {
                val special = n.requested.any { defOf(it).protection == Protection.SPECIAL }
                out += ChangeEvent(now, ChangeType.INSTALLED, pkg, n.label, items = n.granted.filter(::sensitive).sorted(), toVersion = n.version,
                    risky = !n.launcher || (n.source != InstallSource.PLAY && special))
                continue
            }
            if (n.code != o.code || n.version != o.version) out += ChangeEvent(now, ChangeType.UPDATED, pkg, n.label, fromVersion = o.version, toVersion = n.version)
            if (o.signer != null && n.signer != null && o.signer != n.signer) out += ChangeEvent(now, ChangeType.SIGNER_CHANGED, pkg, n.label, risky = true)
            val added = (n.requested - o.requested).sorted()
            if (added.isNotEmpty()) out += ChangeEvent(now, ChangeType.PERMISSION_ADDED, pkg, n.label, added, o.version, n.version, risky = added.any(::sensitive))
            val removed = (o.requested - n.requested).sorted()
            if (removed.isNotEmpty()) out += ChangeEvent(now, ChangeType.PERMISSION_REMOVED, pkg, n.label, removed, o.version, n.version)
            val on = (n.granted - o.granted).filter { it in o.requested }.sorted()
            if (on.isNotEmpty()) out += ChangeEvent(now, ChangeType.ACCESS_ON, pkg, n.label, on, risky = on.any(::sensitive))
            val off = (o.granted - n.granted).filter { it in n.requested }.filter(::sensitive).sorted()
            if (off.isNotEmpty()) out += ChangeEvent(now, ChangeType.ACCESS_OFF, pkg, n.label, off)
            // Code only changes with an update; anything else is a difference in the check, not in the app.
            val updated = n.code != o.code || n.updated != o.updated || n.version != o.version
            if (updated && old.trackerRules == new.trackerRules && o.trackers != null && n.trackers != null) {
                val ta = (n.trackers - o.trackers).sorted()
                if (ta.isNotEmpty()) out += ChangeEvent(now, ChangeType.TRACKER_ADDED, pkg, n.label, ta, o.version, n.version)
                val tr = (o.trackers - n.trackers).sorted()
                if (tr.isNotEmpty()) out += ChangeEvent(now, ChangeType.TRACKER_REMOVED, pkg, n.label, tr, o.version, n.version)
            }
        }
        for ((pkg, o) in old.apps) if (pkg !in new.apps) out += ChangeEvent(now, ChangeType.UNINSTALLED, pkg, o.label, fromVersion = o.version)
        return out
    }

    // JSON ----------------------------------------------------------------------------------
    fun toJson(s: Snapshot): ByteArray {
        val apps = JSONObject()
        for ((k, v) in s.apps) apps.put(k, JSONObject().apply {
            put("l", v.label); put("v", v.version); put("c", v.code); put("u", v.updated); v.signer?.let { put("s", it) }
            put("r", JSONArray(v.requested.toList())); put("g", JSONArray(v.granted.toList()))
            v.trackers?.let { put("t", JSONArray(it.toList())) }
            put("h", v.launcher); put("o", v.source.name)
        })
        return JSONObject().put("at", s.takenAt).put("tr", s.trackerRules).put("apps", apps).toString().toByteArray()
    }

    fun fromJson(b: ByteArray): Snapshot? = runCatching {
        val j = JSONObject(String(b))
        val apps = j.getJSONObject("apps")
        Snapshot(j.getLong("at"), apps.keys().asSequence().associateWith { k ->
            val o = apps.getJSONObject(k)
            AppSnap(o.getString("l"), o.optString("v"), o.optLong("c"), o.optLong("u"), o.optString("s").ifBlank { null },
                o.getJSONArray("r").strings().toSet(), o.getJSONArray("g").strings().toSet(),
                o.optJSONArray("t")?.strings()?.toSet(), o.optBoolean("h", true),
                runCatching { InstallSource.valueOf(o.optString("o")) }.getOrDefault(InstallSource.UNKNOWN))
        }, j.optInt("tr", 1))
    }.getOrNull()

    fun eventsToJson(list: List<ChangeEvent>): ByteArray = JSONArray().apply {
        list.forEach { e ->
            put(JSONObject().apply {
                put("a", e.at); put("t", e.type.name); put("p", e.pkg); put("l", e.label); put("i", JSONArray(e.items))
                e.fromVersion?.let { put("f", it) }; e.toVersion?.let { put("v", it) }; put("r", e.risky)
            })
        }
    }.toString().toByteArray()

    fun eventsFromJson(b: ByteArray): List<ChangeEvent> = runCatching {
        val a = JSONArray(String(b))
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            runCatching {
                ChangeEvent(o.getLong("a"), ChangeType.valueOf(o.getString("t")), o.getString("p"), o.getString("l"), o.getJSONArray("i").strings(),
                    o.optString("f").ifBlank { null }, o.optString("v").ifBlank { null }, o.optBoolean("r"))
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun trackersToJson(m: Map<String, Pair<Long, Set<String>>>): ByteArray = JSONObject().apply {
        for ((k, v) in m) put(k, JSONObject().put("k", v.first).put("t", JSONArray(v.second.toList())))
    }.toString().toByteArray()

    fun trackersFromJson(b: ByteArray): Map<String, Pair<Long, Set<String>>> = runCatching {
        val j = JSONObject(String(b))
        j.keys().asSequence().associateWith { k -> val o = j.getJSONObject(k); o.getLong("k") to o.getJSONArray("t").strings().toSet() }
    }.getOrDefault(emptyMap())

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}

/** Auditly's private records: last snapshot, change timeline and tracker results. All encrypted. */
class Vault(private val store: BlobStore) {
    @Synchronized fun snapshot(): Snapshot? = store.read("snapshot")?.let { Snapshots.fromJson(it) }
    @Synchronized fun saveSnapshot(s: Snapshot) = store.write("snapshot", Snapshots.toJson(s))
    @Synchronized fun events(): List<ChangeEvent> = store.read("timeline")?.let { Snapshots.eventsFromJson(it) } ?: emptyList()
    @Synchronized fun saveEvents(list: List<ChangeEvent>) = store.write("timeline", Snapshots.eventsToJson(list))
    /** Tracker results keyed by package, remembered with the app's version + update time so they're only redone after an update. */
    @Synchronized fun trackerCache(): Map<String, Pair<Long, Set<String>>> = store.read("trackers")?.let { Snapshots.trackersFromJson(it) } ?: emptyMap()
    @Synchronized fun saveTrackerCache(m: Map<String, Pair<Long, Set<String>>>) = store.write("trackers", Snapshots.trackersToJson(m))
    @Synchronized fun wipe() = store.clear()

    companion object {
        fun versionKey(a: AppEntry): Long = a.versionCode * 31 + a.lastUpdate + TrackerCatalog.RULES * 1_000_003L
    }
}
