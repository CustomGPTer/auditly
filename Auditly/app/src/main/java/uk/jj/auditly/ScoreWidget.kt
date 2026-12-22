// SPDX-License-Identifier: GPL-3.0-only
// Auditly – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.auditly

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Home-screen widget: privacy score ring, grade, and risky changes from the last day. */
class ScoreWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private const val PREFS = "auditly_widget"

        /** Only the score, grade, a count and a time are kept for the widget. No app names. */
        fun save(context: Context, score: Int, grade: String, risky: Int, at: Long) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("score", score).putString("grade", grade).putInt("risky", risky).putLong("at", at).apply()
            val m = AppWidgetManager.getInstance(context)
            val ids = runCatching { m.getAppWidgetIds(ComponentName(context, ScoreWidget::class.java)) }.getOrDefault(IntArray(0))
            if (ids.isNotEmpty()) ids.forEach { m.updateAppWidget(it, views(context)) }
        }

        fun clear(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            save(context, -1, "", 0, 0)
        }

        private fun views(context: Context): RemoteViews {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val score = p.getInt("score", -1)
            val grade = p.getString("grade", "") ?: ""
            val risky = p.getInt("risky", 0)
            val at = p.getLong("at", 0)
            val v = RemoteViews(context.packageName, R.layout.widget_score)
            v.setImageViewBitmap(R.id.widget_ring, ring(score))
            v.setTextViewText(R.id.widget_title, if (score < 0) "Open Auditly" else "Grade $grade")
            v.setTextViewText(R.id.widget_sub, when {
                score < 0 -> "to run your first audit"
                risky > 0 -> "$risky risky change${if (risky == 1) "" else "s"} today"
                else -> "Audited " + SimpleDateFormat("d MMM, HH:mm", Locale.UK).format(Date(at))
            })
            v.setTextColor(R.id.widget_sub, if (risky > 0) Color.rgb(255, 93, 108) else Color.rgb(147, 160, 184))
            val open = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, if (risky > 0) "timeline" else "home").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 7, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            return v
        }

        private fun gradeColor(score: Int) = when {
            score < 0 -> Color.rgb(147, 160, 184)
            score >= 90 -> Color.rgb(61, 220, 151)
            score >= 75 -> Color.rgb(46, 230, 197)
            score >= 60 -> Color.rgb(233, 194, 59)
            score >= 40 -> Color.rgb(255, 181, 71)
            else -> Color.rgb(255, 93, 108)
        }

        private fun ring(score: Int): Bitmap {
            val s = 240
            val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val st = 22f
            val r = RectF(st, st, s - st, s - st)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = st; strokeCap = Paint.Cap.ROUND; color = Color.argb(40, 255, 255, 255) }
            c.drawArc(r, 135f, 270f, false, p)
            if (score >= 0) { p.color = gradeColor(score); c.drawArc(r, 135f, 270f * score / 100f, false, p) }
            val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 84f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
            c.drawText(if (score < 0) "—" else score.toString(), s / 2f, s / 2f + 28f, t)
            return b
        }
    }
}
