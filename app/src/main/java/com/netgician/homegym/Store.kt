package com.netgician.homegym

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * Everything lives in one small JSON file in the app's private storage.
 * No internet: the app never leaves the phone. Android's own backup
 * copies the file to the phone's Google backup like any app's data.
 */
object Store {
    private const val FILE_NAME = "gym.json"
    private val lock = Any()
    private var appContext: Context? = null

    private val _state = MutableStateFlow(GymState.fresh(LocalDate.now()))
    val state: StateFlow<GymState> = _state

    fun init(context: Context) {
        synchronized(lock) {
            if (appContext != null) return
            appContext = context.applicationContext
            val loaded = load()
            if (loaded != null) {
                _state.value = loaded
            } else {
                save(_state.value)
            }
        }
    }

    fun update(transform: (GymState) -> GymState) {
        synchronized(lock) {
            val next = transform(_state.value)
            save(next)
            _state.value = next
        }
    }

    private fun file(): File = File(requireNotNull(appContext).filesDir, FILE_NAME)

    private fun load(): GymState? {
        val f = file()
        if (!f.exists()) return null
        return try {
            readState(JSONObject(f.readText()))
        } catch (e: Exception) {
            // Never throw workouts away: if an update can't read the file,
            // keep a copy of it before starting fresh so it can be recovered.
            runCatching { f.copyTo(File(f.parentFile, "gym-unreadable-${System.currentTimeMillis()}.json")) }
            null
        }
    }

    private fun save(s: GymState) {
        val text = writeState(s).toString()
        val target = file()
        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    // ---- JSON -----------------------------------------------------------------------------------

    private fun writeState(s: GymState): JSONObject = JSONObject().apply {
        put("version", 1)
        put("startDate", s.startDate.toString())
        put("lifts", JSONObject().apply {
            s.lifts.forEach { (lift, ls) ->
                put(
                    lift.name,
                    JSONObject()
                        .put("phase", ls.phase.name)
                        .put("weight", ls.weight)
                        .put("targetReps", ls.targetReps)
                        .put("failStreak", ls.failStreak),
                )
            }
        })
        put("weights", JSONObject().apply { s.weights.forEach { (id, w) -> put(id, w) } })
        s.regularSince?.let { put("regularSince", it.toString()) }
        s.deloadWeekOf?.let { put("deloadWeekOf", it.toString()) }
        put("lastDay", s.lastDay)
        put("sessions", JSONArray().apply { s.sessions.forEach { put(writeSession(it)) } })
        put("drafts", JSONObject().apply {
            s.drafts.forEach { (day, entries) ->
                put(day.toString(), JSONObject().apply { entries.forEach { (id, e) -> put(id, writeEntry(e)) } })
            }
        })
        put("milestones", JSONArray().apply { s.milestones.forEach { put(it) } })
        s.latestRelease?.let { u ->
            put("latestRelease", JSONObject().put("tag", u.tag).put("versionCode", u.versionCode).put("url", u.url))
        }
        put("lastUpdateCheck", s.lastUpdateCheck)
        put("holds", JSONObject().apply { s.holds.forEach { (id, sec) -> put(id, sec) } })
        put("timerPromptDismissed", s.timerPromptDismissed)
    }

    private fun readState(o: JSONObject): GymState {
        val start = LocalDate.parse(o.getString("startDate"))
        val lifts = mutableMapOf<Lift, LiftState>()
        val lo = o.optJSONObject("lifts") ?: JSONObject()
        for (lift in Lift.entries) {
            val l = lo.optJSONObject(lift.name)
            lifts[lift] = if (l == null) {
                Engine.startState(lift)
            } else {
                LiftState(
                    phase = enumOr(l.optString("phase"), Phase.RAMP),
                    weight = l.optDouble("weight", Engine.floorFor(lift)),
                    targetReps = l.optInt("targetReps", 3),
                    failStreak = l.optInt("failStreak", 0),
                )
            }
        }
        val weights = mutableMapOf<String, Double>()
        o.optJSONObject("weights")?.let { w -> w.keys().forEach { k -> weights[k] = w.getDouble(k) } }
        val sessions = mutableListOf<Session>()
        o.optJSONArray("sessions")?.let { arr ->
            for (i in 0 until arr.length()) runCatching { sessions += readSession(arr.getJSONObject(i)) }
        }
        val drafts = mutableMapOf<Int, Map<String, Entry>>()
        o.optJSONObject("drafts")?.let { d ->
            d.keys().forEach { day ->
                val entries = mutableMapOf<String, Entry>()
                val eo = d.getJSONObject(day)
                eo.keys().forEach { id -> entries[id] = readEntry(eo.getJSONObject(id)) }
                day.toIntOrNull()?.let { drafts[it] = entries }
            }
        }
        val holds = mutableMapOf<String, Int>()
        o.optJSONObject("holds")?.let { h -> h.keys().forEach { k -> holds[k] = h.getInt(k) } }
        val milestones = mutableSetOf<Int>()
        o.optJSONArray("milestones")?.let { arr -> for (i in 0 until arr.length()) milestones += arr.getInt(i) }
        return GymState(
            startDate = start,
            lifts = lifts,
            weights = weights,
            regularSince = dateOrNull(o, "regularSince"),
            deloadWeekOf = dateOrNull(o, "deloadWeekOf"),
            lastDay = o.optInt("lastDay", 0),
            sessions = sessions,
            drafts = drafts,
            milestones = milestones,
            latestRelease = o.optJSONObject("latestRelease")?.let { u ->
                runCatching { UpdateInfo(u.getString("tag"), u.getInt("versionCode"), u.getString("url")) }.getOrNull()
            },
            lastUpdateCheck = o.optLong("lastUpdateCheck", 0L),
            holds = holds,
            timerPromptDismissed = o.optBoolean("timerPromptDismissed", false),
        )
    }

    private fun writeEntry(e: Entry): JSONObject = JSONObject().apply {
        e.weight?.let { put("weight", it) }
        put("reps", repsArray(e.reps))
        e.feel?.let { put("feel", it.name) }
        e.timeSec?.let { put("timeSec", it) }
    }

    private fun readEntry(o: JSONObject) = Entry(
        weight = doubleOrNull(o, "weight"),
        reps = readReps(o.optJSONArray("reps")),
        feel = if (o.has("feel")) runCatching { Feel.valueOf(o.getString("feel")) }.getOrNull() else null,
        timeSec = if (o.has("timeSec") && !o.isNull("timeSec")) o.getInt("timeSec") else null,
    )

    private fun writeSession(s: Session): JSONObject = JSONObject().apply {
        put("date", s.date.toString())
        put("day", s.day)
        put("deload", s.deload)
        put("entries", JSONArray().apply {
            s.entries.forEach { e ->
                put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("kind", e.kind.name)
                        e.weight?.let { put("weight", it) }
                        put("reps", repsArray(e.reps))
                        e.timeSec?.let { put("timeSec", it) }
                    },
                )
            }
        })
        put("notes", JSONArray().apply { s.notes.forEach { put(it) } })
    }

    private fun readSession(o: JSONObject): Session {
        val entries = mutableListOf<LoggedEntry>()
        val arr = o.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            entries += LoggedEntry(
                id = e.getString("id"),
                name = e.optString("name"),
                kind = enumOr(e.optString("kind"), Kind.CHECK),
                weight = doubleOrNull(e, "weight"),
                reps = readReps(e.optJSONArray("reps")),
                timeSec = if (e.has("timeSec") && !e.isNull("timeSec")) e.getInt("timeSec") else null,
            )
        }
        val notes = mutableListOf<String>()
        o.optJSONArray("notes")?.let { n -> for (i in 0 until n.length()) notes += n.getString(i) }
        return Session(
            date = LocalDate.parse(o.getString("date")),
            day = o.getInt("day"),
            deload = o.optBoolean("deload", false),
            entries = entries,
            notes = notes,
        )
    }

    private fun repsArray(reps: List<Int?>): JSONArray = JSONArray().apply {
        reps.forEach { r -> if (r == null) put(JSONObject.NULL) else put(r) }
    }

    private fun readReps(arr: JSONArray?): List<Int?> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i -> if (arr.isNull(i)) null else arr.getInt(i) }
    }

    private fun doubleOrNull(o: JSONObject, key: String): Double? =
        if (o.has(key) && !o.isNull(key)) o.getDouble(key) else null

    private fun dateOrNull(o: JSONObject, key: String): LocalDate? =
        if (o.has(key) && !o.isNull(key)) runCatching { LocalDate.parse(o.getString(key)) }.getOrNull() else null

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
}
