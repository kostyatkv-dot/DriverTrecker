package ua.worktime.tracker.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Перетворення даних у JSON і назад: для сховища та резервних копій. */
object Codec {
    /** Резервна копія у читабельному вигляді; запущений таймер не зберігається. */
    fun backup(d: AppData): String = toJson(d.copy(timer = null)).toString(2)

    /** Читає резервну копію. Кидає виняток, якщо файл не є копією цього додатку. */
    fun restore(text: String): AppData {
        val o = JSONObject(text)
        require(o.has("rates") && o.has("shifts") && o.has("settings")) { "not a backup" }
        return parse(o)
    }

    fun toJson(d: AppData): JSONObject {
        val o = JSONObject()
        o.put("version", 1)
        o.put("rates", JSONArray().apply {
            d.rates.forEach { r ->
                put(JSONObject().put("id", r.id).put("name", r.name).put("hourly", r.hourly))
            }
        })
        o.put("shifts", JSONArray().apply {
            d.shifts.forEach { s ->
                put(
                    JSONObject()
                        .put("id", s.id)
                        .put("date", s.date.toString())
                        .put("start", s.start.toString())
                        .put("end", s.end.toString())
                        .put("break", s.breakMin)
                        .put("rate", s.rateId)
                        .put("note", s.note)
                )
            }
        })
        val st = d.settings
        o.put(
            "settings",
            JSONObject()
                .put("otThreshold", st.overtimeThresholdMin)
                .put("otPercent", st.overtimePercent)
                .put("defBreak", st.defaultBreakMin)
                .put("currency", st.currency)
                .put("defStart", st.defaultStart.toString())
                .put("defEnd", st.defaultEnd.toString())
                .put("satOt", st.saturdayOvertime)
                .put("sunOt", st.sundayOvertime)
                .put("lang", st.language)
                .put("theme", st.theme)
                .put("holidays", st.holidays)
        )
        d.timer?.let {
            val t = JSONObject().put("start", it.startMs).put("rate", it.rateId).put("paused", it.pausedMs)
            if (it.pauseStartMs != null) t.put("pauseStart", it.pauseStartMs)
            o.put("timer", t)
        }
        o.put("marks", JSONObject().apply { d.marks.forEach { (day, m) -> put(day.toString(), m.name) } })
        return o
    }

    private fun parseTime(s: String, def: LocalTime): LocalTime =
        try { if (s.isBlank()) def else LocalTime.parse(s) } catch (e: Exception) { def }

    fun parse(o: JSONObject): AppData {
        val rates = mutableListOf<Rate>()
        o.optJSONArray("rates")?.let { a ->
            for (i in 0 until a.length()) {
                val r = a.getJSONObject(i)
                rates += Rate(r.getString("id"), r.optString("name"), r.optDouble("hourly", 0.0))
            }
        }
        val shifts = mutableListOf<Shift>()
        o.optJSONArray("shifts")?.let { a ->
            for (i in 0 until a.length()) {
                val s = a.getJSONObject(i)
                shifts += Shift(
                    id = s.getString("id"),
                    date = LocalDate.parse(s.getString("date")),
                    start = LocalTime.parse(s.getString("start")),
                    end = LocalTime.parse(s.getString("end")),
                    breakMin = s.optInt("break", 0),
                    rateId = s.optString("rate", ""),
                    note = s.optString("note", ""),
                )
            }
        }
        val so = o.optJSONObject("settings")
        val def = AppSettings()
        val settings = if (so == null) def else AppSettings(
            overtimeThresholdMin = so.optInt("otThreshold", def.overtimeThresholdMin),
            overtimePercent = so.optDouble("otPercent", def.overtimePercent),
            defaultBreakMin = so.optInt("defBreak", def.defaultBreakMin),
            currency = so.optString("currency", def.currency),
            defaultStart = parseTime(so.optString("defStart", ""), def.defaultStart),
            defaultEnd = parseTime(so.optString("defEnd", ""), def.defaultEnd),
            saturdayOvertime = so.optBoolean("satOt", def.saturdayOvertime),
            sundayOvertime = so.optBoolean("sunOt", def.sundayOvertime),
            language = so.optString("lang", def.language),
            theme = so.optString("theme", def.theme),
            holidays = so.optBoolean("holidays", def.holidays),
        )
        val timer = o.optJSONObject("timer")?.let {
            ActiveTimer(
                startMs = it.getLong("start"),
                rateId = it.optString("rate", ""),
                pausedMs = it.optLong("paused", 0),
                pauseStartMs = if (it.has("pauseStart")) it.getLong("pauseStart") else null,
            )
        }
        val marks = mutableMapOf<LocalDate, DayMark>()
        o.optJSONObject("marks")?.let { m ->
            m.keys().forEach { k ->
                val mark = DayMark.entries.firstOrNull { it.name == m.optString(k) }
                if (mark != null) marks[LocalDate.parse(k)] = mark
            }
        }
        return AppData(rates, shifts, settings, timer, marks)
    }
}
