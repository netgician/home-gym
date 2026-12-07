package com.netgician.homegym

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Runs the one countdown timer (rest, a timed hold, intervals or a warm-up) and the circuit
 * stopwatch. An alarm wakes the app at the end of every phase, so timers buzz with the phone
 * locked; while the app is open the screen moves them along too. Both go through [catchUp],
 * which only acts on phases that are really over, so nothing happens twice.
 */
object Timers {
    private const val PREFS = "timers"
    private const val ALARM_REQUEST = 7
    private const val MAX_AGE_MS = 3 * 3600 * 1000L
    private val lock = Any()
    private var prefs: SharedPreferences? = null

    private val _running = MutableStateFlow<RunningTimer?>(null)
    val running: StateFlow<RunningTimer?> = _running

    data class Stopwatch(val day: Int, val exerciseId: String, val startedAt: Long)

    private val _stopwatch = MutableStateFlow<Stopwatch?>(null)
    val stopwatch: StateFlow<Stopwatch?> = _stopwatch

    fun now(): Long = SystemClock.elapsedRealtime()

    fun init(context: Context) {
        synchronized(lock) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            val t = SystemClock.elapsedRealtime()
            // A timer left from before a restart of the phone (uptime starts over) is dropped.
            _running.value = runCatching { p.getString("running", null)?.let { readTimer(JSONObject(it)) } }.getOrNull()
                ?.takeIf { kotlin.math.abs(it.phaseEndsAt - t) < MAX_AGE_MS }
            _stopwatch.value = runCatching { p.getString("stopwatch", null)?.let { readStopwatch(JSONObject(it)) } }.getOrNull()
                ?.takeIf { it.startedAt <= t && t - it.startedAt < MAX_AGE_MS }
        }
    }

    // ---- Countdown ------------------------------------------------------------------------------

    fun start(context: Context, spec: TimerSpec) {
        synchronized(lock) {
            setRunning(context, TimerPlans.start(spec, now()))
        }
    }

    fun startRest(context: Context, seconds: Int) {
        if (seconds > 0) start(context, TimerPlans.rest(seconds))
    }

    /** After logging a set: start rest, unless a hold or intervals are running. */
    fun startRestIfIdle(context: Context, seconds: Int) {
        val cur = _running.value
        if (cur == null || cur.spec.kind == TimerKind.REST) startRest(context, seconds)
    }

    fun addTime(context: Context, seconds: Int) {
        synchronized(lock) {
            val cur = _running.value ?: return
            setRunning(context, cur.copy(phaseEndsAt = cur.phaseEndsAt + seconds * 1000L))
        }
    }

    fun skip(context: Context) {
        synchronized(lock) {
            val cur = _running.value ?: return
            applyAdvance(context, TimerPlans.skip(cur, now()), alert = false)
        }
    }

    fun stop(context: Context) {
        synchronized(lock) {
            setRunning(context, null)
        }
    }

    fun isRunningFor(exerciseId: String): Boolean = _running.value?.spec?.exerciseId == exerciseId

    /** Moves past any phase that has ended: ticks off sets, alerts, schedules the next alarm. */
    fun catchUp(context: Context, now: Long = SystemClock.elapsedRealtime()) {
        synchronized(lock) {
            val cur = _running.value ?: return
            if (now < cur.phaseEndsAt) return
            applyAdvance(context, TimerPlans.advance(cur, now), alert = true)
        }
    }

    private fun applyAdvance(context: Context, adv: Advance, alert: Boolean) {
        if (adv.marks.isNotEmpty()) {
            Store.update { s -> adv.marks.fold(s) { acc, m -> Engine.markDone(acc, m.day, m.exerciseId, m.index) } }
        }
        setRunning(context, adv.running)
        if (alert) adv.ended.lastOrNull()?.let { TimerAlerts.alert(context, it, final = adv.running == null) }
    }

    private fun setRunning(context: Context, rt: RunningTimer?) {
        _running.value = rt
        prefs?.edit()?.apply {
            if (rt == null) remove("running") else putString("running", writeTimer(rt).toString())
        }?.apply()
        if (rt == null) {
            cancelAlarm(context)
            TimerAlerts.clearRunning(context)
        } else {
            scheduleAlarm(context, rt.phaseEndsAt)
            TimerAlerts.showRunning(context, rt)
        }
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_REQUEST, Intent(context, TimerReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * An alarm-clock alarm, the kind the Clock app uses: Android fires it on time with the
     * screen off, the phone idle or the app asleep, and never batches or delays it.
     * (Android shows the alarm icon in the status bar while a timer runs.)
     */
    private fun scheduleAlarm(context: Context, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(context)
        val wallClock = System.currentTimeMillis() + (at - SystemClock.elapsedRealtime())
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(wallClock, TimerAlerts.openApp(context)), pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }

    // ---- Stopwatch ------------------------------------------------------------------------------

    fun startStopwatch(day: Int, exerciseId: String) {
        synchronized(lock) {
            val sw = Stopwatch(day, exerciseId, now())
            _stopwatch.value = sw
            prefs?.edit()?.putString("stopwatch", writeStopwatch(sw).toString())?.apply()
        }
    }

    /** Stops the stopwatch and writes its time into that day's workout. */
    fun stopStopwatch() {
        synchronized(lock) {
            val sw = _stopwatch.value ?: return
            val sec = ((now() - sw.startedAt) / 1000).toInt()
            Store.update { s ->
                val entry = s.drafts[sw.day]?.get(sw.exerciseId) ?: Entry()
                Engine.withEntry(s, sw.day, sw.exerciseId, entry.copy(timeSec = sec))
            }
            _stopwatch.value = null
            prefs?.edit()?.remove("stopwatch")?.apply()
        }
    }

    // ---- Saving across app restarts -------------------------------------------------------------

    private fun writeTimer(rt: RunningTimer): JSONObject = JSONObject().apply {
        val sp = rt.spec
        put("kind", sp.kind.name)
        put("title", sp.title)
        sp.day?.let { put("day", it) }
        sp.exerciseId?.let { put("exerciseId", it) }
        put("restAfterSec", sp.restAfterSec)
        put("phases", JSONArray().apply {
            sp.phases.forEach { ph ->
                put(JSONObject().apply {
                    put("label", ph.label)
                    put("seconds", ph.seconds)
                    ph.marks?.let { put("marks", it) }
                })
            }
        })
        put("phaseIndex", rt.phaseIndex)
        put("phaseEndsAt", rt.phaseEndsAt)
    }

    private fun readTimer(o: JSONObject): RunningTimer {
        val arr = o.getJSONArray("phases")
        val phases = (0 until arr.length()).map { i ->
            val ph = arr.getJSONObject(i)
            TimerStep(ph.getString("label"), ph.getInt("seconds"), if (ph.has("marks")) ph.getInt("marks") else null)
        }
        val spec = TimerSpec(
            kind = TimerKind.valueOf(o.getString("kind")),
            title = o.getString("title"),
            phases = phases,
            day = if (o.has("day")) o.getInt("day") else null,
            exerciseId = if (o.has("exerciseId")) o.getString("exerciseId") else null,
            restAfterSec = o.optInt("restAfterSec", 0),
        )
        return RunningTimer(spec, o.getInt("phaseIndex").coerceIn(0, phases.size - 1), o.getLong("phaseEndsAt"))
    }

    private fun writeStopwatch(sw: Stopwatch) =
        JSONObject().put("day", sw.day).put("exerciseId", sw.exerciseId).put("startedAt", sw.startedAt)

    private fun readStopwatch(o: JSONObject) =
        Stopwatch(o.getInt("day"), o.getString("exerciseId"), o.getLong("startedAt"))
}

/** Woken by the alarm at the end of each phase. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Timers.catchUp(context)
    }
}

/** The countdown on the lock screen, and the buzz when a phase ends. */
object TimerAlerts {
    // A new id: channel sound and vibration can't be changed once a channel exists.
    private const val OLD_ALERTS = "timer_alerts"
    private const val ALERTS = "timer_alerts_2"
    private const val RUNNING = "timer_running"
    private const val RUNNING_ID = 41
    private const val ALERT_ID = 42
    private val PATTERN = longArrayOf(0, 400, 200, 400, 200, 400)
    private val SHORT_PATTERN = longArrayOf(0, 300, 150, 300)

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.deleteNotificationChannel(OLD_ALERTS)
        // The buzz comes from the app itself (see vibrate), so this channel only shows the
        // message and plays the notification sound when the ringer is on.
        val alerts = NotificationChannel(ALERTS, "Timer alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shows when rest is up or a timed exercise moves on."
            enableVibration(false)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        val running = NotificationChannel(RUNNING, "Timer countdown", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows the time left on the lock screen."
            setShowBadge(false)
        }
        nm.createNotificationChannels(listOf(alerts, running))
    }

    fun permissionGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun canPost(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return permissionGranted(context) && nm.areNotificationsEnabled()
    }

    fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun showRunning(context: Context, rt: RunningTimer) {
        if (!canPost(context)) return
        val endsAtClock = System.currentTimeMillis() + rt.remainingMs(SystemClock.elapsedRealtime())
        val n = NotificationCompat.Builder(context, RUNNING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(rt.spec.title)
            .setContentText(rt.phase.label)
            .setWhen(endsAtClock)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context))
            .build()
        notify(context, RUNNING_ID, n)
    }

    fun clearRunning(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(RUNNING_ID)
    }

    fun alert(context: Context, ended: Ended, final: Boolean) {
        val (title, text) = TimerPlans.alertText(ended)
        // Always buzz directly, marked as an alarm: Android lets alarm vibrations through with
        // the screen off and the app in the background, and doesn't soften them the way it
        // can quiet a run of notifications from one app.
        vibrate(context, if (final) PATTERN else SHORT_PATTERN)
        if (canPost(context)) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.cancel(ALERT_ID)
            val n = NotificationCompat.Builder(context, ALERTS)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle(title)
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setTimeoutAfter(20_000)
                .setContentIntent(openApp(context))
                .build()
            notify(context, ALERT_ID, n)
        }
    }

    private fun notify(context: Context, id: Int, n: android.app.Notification) {
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(id, n)
        } catch (e: SecurityException) {
            // Notifications were turned off; the in-app timer still shows.
        }
    }

    private fun vibrate(context: Context, pattern: LongArray) {
        val effect = VibrationEffect.createWaveform(pattern, -1)
        if (Build.VERSION.SDK_INT >= 33) {
            val v = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }
}
