// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * Turns the binary AndroidManifest.xml inside an APK back into readable XML.
 * Works entirely offline on the file Android already keeps on the phone.
 */
object ManifestDecoder {

    fun decodeApk(apkPath: String): String = ZipFile(apkPath).use { zip ->
        val entry = zip.getEntry("AndroidManifest.xml") ?: error("No manifest in this package")
        require(entry.size in 1..8_000_000) { "Manifest is too large to show" }
        decode(zip.getInputStream(entry).use { it.readBytes() })
    }

    fun decode(bytes: ByteArray): String {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.short.toInt() and 0xffff == 0x0003) { "Not a binary XML file" }
        buf.short // header size
        val fileSize = buf.int.coerceAtMost(bytes.size)
        var strings: List<String> = emptyList()
        var resIds = IntArray(0)
        val nsPrefix = HashMap<String, String>()
        val pendingNs = ArrayList<Pair<String, String>>()
        val out = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        var depth = 0
        var openTag = false

        fun str(i: Int): String = if (i < 0 || i >= strings.size) "" else strings[i]
        fun qualified(ns: Int, name: String): String {
            if (ns < 0) return name
            val prefix = nsPrefix[str(ns)] ?: return name
            return "$prefix:$name"
        }

        var pos = 8
        while (pos + 8 <= fileSize) {
            buf.position(pos)
            val type = buf.short.toInt() and 0xffff
            val headerSize = buf.short.toInt() and 0xffff
            val size = buf.int
            if (size < 8 || pos + size > fileSize) break
            when (type) {
                0x0001 -> strings = readStringPool(buf, pos)
                0x0180 -> {
                    val n = (size - headerSize) / 4
                    buf.position(pos + headerSize)
                    resIds = IntArray(n) { buf.int }
                }
                0x0100 -> {
                    buf.position(pos + 16)
                    val prefix = str(buf.int); val uri = str(buf.int)
                    nsPrefix[uri] = prefix
                    pendingNs += prefix to uri
                }
                0x0102 -> {
                    if (openTag) { out.append(">\n"); openTag = false }
                    buf.position(pos + 16)
                    val ns = buf.int; val name = str(buf.int)
                    val attrStart = buf.short.toInt() and 0xffff
                    val attrSize = buf.short.toInt() and 0xffff
                    val attrCount = buf.short.toInt() and 0xffff
                    indent(out, depth)
                    out.append('<').append(qualified(ns, name))
                    for ((p, u) in pendingNs) out.append("\n").also { indent(out, depth + 1) }.append("xmlns:").append(p).append("=\"").append(escape(u)).append('"')
                    pendingNs.clear()
                    for (a in 0 until attrCount) {
                        val ap = pos + 16 + attrStart + a * attrSize
                        if (ap + 20 > pos + size) break
                        buf.position(ap)
                        val ans = buf.int; val anameIdx = buf.int; val raw = buf.int
                        buf.short; buf.get()
                        val dataType = buf.get().toInt() and 0xff
                        val data = buf.int
                        var aname = str(anameIdx)
                        if (aname.isEmpty() && anameIdx in resIds.indices) aname = attrNames[resIds[anameIdx]] ?: String.format("0x%08x", resIds[anameIdx])
                        val value = if (aname == "protectionLevel" && dataType in 0x10..0x11) protectionText(data) else valueOf(dataType, data, raw, ::str)
                        out.append('\n'); indent(out, depth + 1)
                        out.append(qualified(ans, aname)).append("=\"").append(escape(value)).append('"')
                    }
                    openTag = true
                    depth++
                }
                0x0103 -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    if (openTag) { out.append(" />\n"); openTag = false }
                    else {
                        buf.position(pos + 16)
                        val ns = buf.int; val name = str(buf.int)
                        indent(out, depth); out.append("</").append(qualified(ns, name)).append(">\n")
                    }
                }
                0x0104 -> {
                    if (openTag) { out.append(">\n"); openTag = false }
                    buf.position(pos + 16)
                    indent(out, depth); out.append(escape(str(buf.int))).append('\n')
                }
            }
            pos += size
        }
        return out.toString()
    }

    private fun indent(sb: StringBuilder, depth: Int) { repeat(depth) { sb.append("    ") } }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun valueOf(type: Int, data: Int, raw: Int, str: (Int) -> String): String = when (type) {
        0x03 -> str(if (raw >= 0) raw else data)
        0x01 -> if (data ushr 24 == 0x01) String.format("@android:0x%08x", data) else String.format("@0x%08x", data)
        0x02 -> String.format("?0x%08x", data)
        0x04 -> java.lang.Float.intBitsToFloat(data).toString()
        0x05 -> dimension(data)
        0x06 -> "${complex(data) * 100}%"
        0x10 -> data.toString()
        0x11 -> String.format("0x%08x", data)
        0x12 -> if (data != 0) "true" else "false"
        in 0x1c..0x1f -> String.format("#%08x", data)
        0x00 -> if (raw >= 0) str(raw) else ""
        else -> if (raw >= 0) str(raw) else String.format("0x%08x", data)
    }

    private fun protectionText(v: Int): String {
        val base = arrayOf("normal", "dangerous", "signature", "signatureOrSystem", "internal").getOrNull(v and 0xf) ?: "0x%x".format(v and 0xf)
        val flags = listOf(0x10 to "privileged", 0x20 to "development", 0x40 to "appop", 0x80 to "pre23", 0x100 to "installer",
            0x200 to "verifier", 0x400 to "preinstalled", 0x800 to "setup", 0x1000 to "instant", 0x2000 to "runtime", 0x4000 to "oem")
        val names = flags.filter { v and it.first != 0 }.map { it.second }
        val known = flags.filter { v and it.first != 0 }.sumOf { it.first } or (v and 0xf)
        val rest = v and known.inv()
        return (listOf(base) + names + if (rest != 0) listOf("0x%x".format(rest)) else emptyList()).joinToString("|")
    }

    private fun complex(data: Int): Float {
        val mantissa = (data and (0xffffff shl 8)).toFloat()
        val radix = (data shr 4) and 3
        val mult = floatArrayOf(1f / (1 shl 8), 1f / (1 shl 15), 1f / (1 shl 23), 1f / (1L shl 31))
        return mantissa * mult[radix]
    }

    private fun dimension(data: Int): String {
        val units = arrayOf("px", "dp", "sp", "pt", "in", "mm")
        val v = complex(data)
        val unit = units.getOrElse(data and 0xf) { "" }
        return (if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString()) + unit
    }

    private fun readStringPool(buf: ByteBuffer, start: Int): List<String> {
        val headerSize = buf.getShort(start + 2).toInt() and 0xffff
        buf.position(start + 8)
        val count = buf.int
        buf.int // style count
        val flags = buf.int
        val stringsStart = buf.int
        val utf8 = flags and 0x100 != 0
        buf.position(start + headerSize)
        val offsets = IntArray(count) { buf.int }
        val base = start + stringsStart
        return List(count) { i ->
            runCatching {
                var p = base + offsets[i]
                if (utf8) {
                    p += if (buf.get(p).toInt() and 0x80 != 0) 2 else 1 // char length
                    var len = buf.get(p).toInt() and 0xff
                    if (len and 0x80 != 0) { len = ((len and 0x7f) shl 8) or (buf.get(p + 1).toInt() and 0xff); p += 2 } else p += 1
                    val arr = ByteArray(len) { buf.get(p + it) }
                    String(arr, Charsets.UTF_8)
                } else {
                    var len = buf.getShort(p).toInt() and 0xffff
                    if (len and 0x8000 != 0) { len = ((len and 0x7fff) shl 16) or (buf.getShort(p + 2).toInt() and 0xffff); p += 4 } else p += 2
                    val sb = StringBuilder(len)
                    for (c in 0 until len) sb.append(buf.getChar(p + c * 2))
                    sb.toString()
                }
            }.getOrDefault("")
        }
    }

    /** Common android: attribute names for manifests where the names were stripped. */
    private val attrNames = mapOf(
        0x01010000 to "theme", 0x01010001 to "label", 0x01010002 to "icon", 0x01010003 to "name",
        0x01010006 to "permission", 0x01010009 to "protectionLevel", 0x0101000e to "enabled", 0x01010010 to "exported",
        0x0101000f to "debuggable", 0x0101001e to "screenOrientation", 0x0101001d to "launchMode", 0x01010018 to "authorities",
        0x0101021b to "versionCode", 0x0101021c to "versionName", 0x0101020c to "minSdkVersion", 0x01010270 to "targetSdkVersion",
        0x01010280 to "allowBackup", 0x01010024 to "value", 0x01010025 to "resource"
    )
}
