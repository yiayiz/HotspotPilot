package com.fang.hotspotpilot.data

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

class HolidayCalendar(
    private val holidays: Set<LocalDate>,
    private val workdays: Set<LocalDate>
) {
    fun isWorkday(date: LocalDate): Boolean = when {
        date in workdays -> true
        date in holidays -> false
        else -> date.dayOfWeek.value <= 5
    }

    fun isHoliday(date: LocalDate): Boolean = !isWorkday(date)

    fun isWeekend(date: LocalDate): Boolean = date.dayOfWeek.value >= 6

    companion object {
        fun load(context: Context): HolidayCalendar {
            val (baseHolidays, baseWorkdays) = loadBase(context)
            val holidays = baseHolidays.toMutableSet()
            val workdays = baseWorkdays.toMutableSet()
            for ((key, value) in Store.holidayOverrides) {
                val date = parse(key) ?: continue
                when (value) {
                    "holiday" -> {
                        holidays.add(date)
                        workdays.remove(date)
                    }
                    "workday" -> {
                        workdays.add(date)
                        holidays.remove(date)
                    }
                    "normal" -> {
                        holidays.remove(date)
                        workdays.remove(date)
                    }
                }
            }
            return HolidayCalendar(holidays, workdays)
        }

        fun loadBase(context: Context): Pair<Set<LocalDate>, Set<LocalDate>> {
            return try {
                val json = context.assets.open("holidays.json").bufferedReader().use { it.readText() }
                loadBaseFromJson(json)
            } catch (t: Throwable) {
                emptySet<LocalDate>() to emptySet()
            }
        }

        fun loadBaseFromJson(json: String): Pair<Set<LocalDate>, Set<LocalDate>> {
            val holidays = mutableSetOf<LocalDate>()
            val workdays = mutableSetOf<LocalDate>()
            try {
                val root = JSONObject(json)
                for (year in root.keys()) {
                    val obj = root.optJSONObject(year) ?: continue
                    obj.optJSONArray("holidays")?.let { arr ->
                        for (i in 0 until arr.length()) parse(arr.optString(i))?.let { holidays.add(it) }
                    }
                    obj.optJSONArray("workdays")?.let { arr ->
                        for (i in 0 until arr.length()) parse(arr.optString(i))?.let { workdays.add(it) }
                    }
                }
            } catch (t: Throwable) {
                // malformed json: fall back to weekday-only calendar
            }
            return holidays to workdays
        }

        fun parse(text: String): LocalDate? = try {
            LocalDate.parse(text.trim())
        } catch (t: Throwable) {
            null
        }
    }
}
