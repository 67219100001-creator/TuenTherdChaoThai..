package com.opensource.tuentherd

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** Schedules Android alarms from the alarm list saved by the HTML application. */
object AlarmScheduler {
    private const val IDS_FILE_NAME = "scheduled_alarm_ids.json"

    fun replaceAll(context: Context, alarmsJson: String) {
        val alarms = JSONArray(alarmsJson)
        cancelPreviouslyScheduled(context)
        val ids = JSONArray()
        for (index in 0 until alarms.length()) {
            val alarm = alarms.optJSONObject(index) ?: continue
            if (!alarm.optBoolean("enabled", false)) continue
            if (scheduleOne(context, alarm)) {
                ids.put(requestCode(alarm.optLong("id", -1L)))
            }
        }
        File(context.filesDir, IDS_FILE_NAME).writeText(ids.toString(), Charsets.UTF_8)
    }

    fun scheduleAllFromSavedState(context: Context) {
        runCatching {
            val file = File(context.filesDir, MainActivity.DATA_FILE_NAME)
            if (!file.exists()) return
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val alarms = root.optJSONArray("alarms") ?: JSONArray()
            replaceAll(context, alarms.toString())
        }
    }

    /** Re-arm a repeating alarm after it fires so weekly/daily alarms continue. */
    fun scheduleNextFromSavedState(context: Context, firedId: Int) {
        runCatching {
            val file = File(context.filesDir, MainActivity.DATA_FILE_NAME)
            if (!file.exists()) return
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val alarms = root.optJSONArray("alarms") ?: return
            for (i in 0 until alarms.length()) {
                val alarm = alarms.optJSONObject(i) ?: continue
                if (requestCode(alarm.optLong("id", -1L)) == firedId && alarm.optBoolean("enabled", false)) {
                    scheduleOne(context, alarm)
                    break
                }
            }
        }
    }

    private fun cancelPreviouslyScheduled(context: Context) {
        val file = File(context.filesDir, IDS_FILE_NAME)
        if (!file.exists()) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            val oldIds = JSONArray(file.readText(Charsets.UTF_8))
            for (i in 0 until oldIds.length()) {
                val code = oldIds.getInt(i)
                val intent = Intent(context, AlarmReceiver::class.java)
                val pending = PendingIntent.getBroadcast(
                    context, code, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                manager.cancel(pending)
                pending.cancel()
            }
        }
    }

    private fun scheduleOne(context: Context, alarm: JSONObject): Boolean {
        val originalId = alarm.optLong("id", -1L)
        if (originalId < 0L) return false
        val hour = alarm.optInt("hour", -1)
        val minute = alarm.optInt("minute", -1)
        if (hour !in 0..23 || minute !in 0..59) return false

        val alarmId = requestCode(originalId)
        val days = alarm.optJSONArray("days") ?: JSONArray()
        val triggerAt = calculateNextTriggerTime(hour, minute, days)
        val label = alarm.optString("label", "ตื่นเถิดชาวไทย")

        val alarmIntent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(MainActivity.EXTRA_TRIGGER_ALARM_ID, alarmId)
            putExtra("ALARM_LABEL", label)
        }
        val alarmPendingIntent = PendingIntent.getBroadcast(
            context, alarmId, alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_TRIGGER_ALARM_ID, alarmId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val showPendingIntent = PendingIntent.getActivity(
            context, alarmId, showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showPendingIntent), alarmPendingIntent)
        return true
    }

    private fun requestCode(id: Long): Int = Math.floorMod(id, Int.MAX_VALUE.toLong()).toInt()

    /** days uses JavaScript Date.getDay(): Sunday=0 through Saturday=6. */
    private fun calculateNextTriggerTime(hour: Int, minute: Int, days: JSONArray): Long {
        val now = Calendar.getInstance()
        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (days.length() == 0) {
            if (candidate.timeInMillis <= now.timeInMillis + 1000L) candidate.add(Calendar.DAY_OF_YEAR, 1)
            return candidate.timeInMillis
        }

        val allowedCalendarDays = mutableSetOf<Int>()
        for (i in 0 until days.length()) {
            val jsDay = days.optInt(i, -1)
            if (jsDay in 0..6) allowedCalendarDays.add(jsDay + 1)
        }

        for (offset in 0..7) {
            val check = (candidate.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            if (allowedCalendarDays.contains(check.get(Calendar.DAY_OF_WEEK)) &&
                check.timeInMillis > now.timeInMillis + 1000L
            ) {
                return check.timeInMillis
            }
        }

        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }
}
