// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly.data

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Builds the privacy report as PDF, CSV or JSON. Written only where the person chooses to save or share it. */
object Reports {
    private val df = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.UK)

    private fun userApps(r: ScanResult) = r.apps.filter { it.isUser }.sortedBy { it.label.lowercase() }

    fun csv(r: ScanResult, a: AuditResult, out: OutputStream) {
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("App,Package,Grade,Score,Sensitive access on,Trackers,Tracker names,Source,Version,Built for API,Installed,Last updated,Built-in\n")
        for (app in r.apps.sortedBy { it.label.lowercase() }) {
            val au = a[app.packageName]
            val sens = app.requested.filter { it.granted && r.permDef(it.name).protection.userControlled }.joinToString("; ") { r.permDef(it.name).label }
            sb.append(listOf(
                q(app.label), q(app.packageName), au?.grade?.name ?: "", (au?.score ?: "").toString(), q(sens), (if (au?.trackersChecked == true) au.trackers.size.toString() else ""),
                q(if (au?.trackersChecked == true) au.trackers.joinToString("; ") { it.name } else "Not checked"), q(app.source.label), q(app.versionName), app.targetSdk.toString(),
                q(fmt(app.firstInstall)), q(fmt(app.lastUpdate)), if (app.isSystem) "yes" else "no"
            ).joinToString(",")).append('\n')
        }
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        out.write(sb.toString().toByteArray())
    }

    fun json(r: ScanResult, a: AuditResult, special: SpecialReport?, out: OutputStream) {
        val root = JSONObject()
        root.put("generated", fmt(System.currentTimeMillis()))
        root.put("phone", JSONObject().put("score", a.phone.score).put("grade", a.phone.grade.name).put("averageAppScore", a.phone.averageAppScore)
            .put("deviceIssues", JSONArray(a.phone.deviceReasons.map { JSONObject().put("title", it.title).put("detail", it.detail).put("points", it.points) })))
        root.put("apps", JSONArray(r.apps.sortedBy { it.label.lowercase() }.map { app ->
            val au = a[app.packageName]
            JSONObject().put("label", app.label).put("package", app.packageName).put("builtIn", app.isSystem).put("version", app.versionName)
                .put("source", app.source.name).put("targetSdk", app.targetSdk).put("grade", au?.grade?.name).put("score", au?.score)
                .put("permissions", JSONArray(app.requested.map { p -> JSONObject().put("name", p.name).put("granted", p.granted).put("protection", r.permDef(p.name).protection.name) }))
                .put("trackersChecked", au?.trackersChecked == true)
                .put("trackers", JSONArray(au?.trackers?.map { it.name } ?: emptyList<String>()))
                .put("reasons", JSONArray(au?.reasons?.map { JSONObject().put("title", it.title).put("points", it.points) } ?: emptyList<JSONObject>()))
        }))
        special?.let { s ->
            root.put("specialAccess", JSONObject().put("accessibility", JSONArray(s.accessibilityOn)).put("deviceAdmins", JSONArray(s.deviceAdmins))
                .put("notificationAccess", s.notificationReadersOn?.let { JSONArray(it) } ?: JSONObject.NULL).put("keyboards", JSONArray(s.keyboardsOn)))
        }
        out.write(root.toString(2).toByteArray())
    }

    /** An A4 report: summary page, top fixes, special access, then every one of your apps. */
    fun pdf(r: ScanResult, a: AuditResult, special: SpecialReport?, phoneName: String, out: OutputStream) {
        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 40f
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        val ink = Color.rgb(11, 18, 32); val muted = Color.rgb(90, 100, 120); val teal = Color.rgb(0, 146, 126); val line = Color.rgb(225, 231, 240)
        fun paint(size: Float, color: Int = ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        fun gradeColor(g: Grade) = when (g) { Grade.A -> Color.rgb(19, 138, 90); Grade.B -> teal; Grade.C -> Color.rgb(200, 160, 20); Grade.D -> Color.rgb(199, 119, 0); Grade.F -> Color.rgb(217, 45, 69) }
        fun finish() { page?.let { p ->
            p.canvas.drawText("Auditly privacy report · ${fmt(r.scannedAt)} · page $pageNo", m, h - 20f, paint(8f, muted))
            doc.finishPage(p) } }
        fun newPage() { finish(); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = m }
        fun ensure(space: Float) { if (page == null || y + space > h - 40f) newPage() }
        fun text(s: String, p: Paint, x: Float = m, maxW: Float = w - 2 * m, gap: Float = 4f) {
            val words = s.split(' '); var cur = ""
            for (wd in words) {
                val t = if (cur.isEmpty()) wd else "$cur $wd"
                if (p.measureText(t) > maxW && cur.isNotEmpty()) { ensure(p.textSize + gap); page!!.canvas.drawText(cur, x, y + p.textSize, p); y += p.textSize + gap; cur = wd } else cur = t
            }
            if (cur.isNotEmpty()) { ensure(p.textSize + gap); page!!.canvas.drawText(cur, x, y + p.textSize, p); y += p.textSize + gap }
        }
        fun heading(s: String) { ensure(40f); y += 14f; text(s, paint(15f, ink, true)); y += 4f; page!!.canvas.drawRect(m, y, w - m, y + 1f, paint(1f, line)); y += 8f }

        newPage()
        val c = page!!.canvas
        c.drawRect(0f, 0f, w.toFloat(), 150f, paint(1f, Color.rgb(8, 22, 38)))
        c.drawText("Auditly", m, 62f, paint(30f, Color.WHITE, true))
        c.drawText("Privacy report for $phoneName", m, 88f, paint(12f, Color.rgb(170, 190, 210)))
        c.drawText("Created ${fmt(r.scannedAt)} on the phone. Nothing was sent anywhere.", m, 108f, paint(9f, Color.rgb(150, 170, 190)))
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 9f; strokeCap = Paint.Cap.ROUND }
        val cx = w - 100f; val cy = 75f; val rr = 42f
        ring.color = Color.argb(40, 255, 255, 255); c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), 135f, 270f, false, ring)
        ring.color = gradeColor(a.phone.grade); c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), 135f, 270f * a.phone.score / 100f, false, ring)
        val big = paint(26f, Color.WHITE, true).apply { textAlign = Paint.Align.CENTER }
        c.drawText(a.phone.score.toString(), cx, cy + 9f, big)
        c.drawText("Grade ${a.phone.grade.name}", cx, cy + 30f, paint(9f, Color.WHITE).apply { textAlign = Paint.Align.CENTER })
        y = 175f

        val users = userApps(r)
        heading("Summary")
        text("${r.apps.size} apps audited: ${users.size} you installed and ${r.apps.size - users.size} that came with the phone. Phone privacy score ${a.phone.score} out of 100 (${a.phone.grade.label}).", paint(10.5f))
        text("Grades across your apps: " + Grade.entries.joinToString("   ") { "${it.name}: ${a.phone.gradeCounts[it] ?: 0}" }, paint(10.5f))
        val trackerApps = a.phone.trackerApps.values.flatten().toSet().size
        text("$trackerApps of your apps contain known tracker code, from ${a.phone.trackerApps.size} different trackers.", paint(10.5f))

        heading("Top things to fix")
        if (a.phone.topIssues.isEmpty()) text("Nothing stands out. Well done.", paint(10.5f))
        a.phone.topIssues.forEach { i -> text("• ${i.label}: ${i.reason.title} (−${i.reason.points})", paint(10.5f, ink, true)); text(i.reason.detail, paint(9.5f, muted), x = m + 10f, maxW = w - 2 * m - 10f) }

        special?.let { s ->
            heading("Special access")
            fun names(list: List<String>?) = list?.takeIf { it.isNotEmpty() }?.joinToString(", ") { r.byPackage[it]?.label ?: it } ?: "None"
            text("Accessibility services on: ${names(s.accessibilityOn)}", paint(10.5f))
            text("Device admins: ${names(s.deviceAdmins)}", paint(10.5f))
            text("Notification access: ${s.notificationReadersOn?.let { names(it) } ?: "Android did not say"}", paint(10.5f))
            text("Keyboards switched on: ${names(s.keyboardsOn)}", paint(10.5f))
        }

        heading("Your apps")
        for (app in users) {
            val au = a[app.packageName] ?: continue
            ensure(46f)
            val cv = page!!.canvas
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gradeColor(au.grade) }
            cv.drawRoundRect(RectF(m, y + 2f, m + 26f, y + 28f), 6f, 6f, gp)
            cv.drawText(au.grade.name, m + 13f, y + 21f, paint(14f, Color.WHITE, true).apply { textAlign = Paint.Align.CENTER })
            cv.drawText(app.label, m + 36f, y + 13f, paint(11f, ink, true))
            cv.drawText("${app.packageName} · score ${au.score} · ${app.source.label} · ${if (!au.trackersChecked) "trackers not checked" else "${au.trackers.size} tracker${if (au.trackers.size == 1) "" else "s"}"}", m + 36f, y + 26f, paint(8.5f, muted))
            y += 32f
            val top = au.reasons.take(4).joinToString(" · ") { "${it.title} (−${it.points})" }
            if (top.isNotEmpty()) text(top, paint(8.5f, ink), x = m + 36f, maxW = w - 2 * m - 36f, gap = 3f)
            y += 6f
        }
        finish()
        doc.writeTo(out)
        doc.close()
    }

    private fun fmt(ms: Long) = df.format(Date(ms))
}
