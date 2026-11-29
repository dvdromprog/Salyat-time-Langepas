package com.example.domain

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Parses and exports custom monthly prayer schedules in CSV and JSON formats.
 */
object MonthlyScheduleParser {

    fun parseText(
        rawContent: String,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String = "Моё расписание"
    ): ParsedMonthDraft {
        val trimmed = rawContent.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) {
            return ParsedMonthDraft(
                suggestedName = defaultName,
                year = defaultYear,
                month = defaultMonth,
                sourceFormat = "CSV",
                days = emptyList(),
                errorMessage = "Файл или текст пуст."
            )
        }

        return if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJson(trimmed, defaultYear, defaultMonth, defaultName)
        } else {
            parseCsv(trimmed, defaultYear, defaultMonth, defaultName)
        }
    }

    private fun parseJson(
        rawJson: String,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): ParsedMonthDraft {
        return try {
            var name = defaultName
            var year = defaultYear
            var month = defaultMonth
            val array: JSONArray

            if (rawJson.startsWith("{")) {
                val obj = JSONObject(rawJson)
                name = obj.optString("name", obj.optString("title", defaultName)).ifBlank { defaultName }
                val ym = obj.optString("yearMonth", obj.optString("month", ""))
                parseYearMonth(ym)?.let { (y, m) ->
                    year = y
                    month = m
                }
                if (obj.has("year")) year = obj.optInt("year", year)
                if (obj.has("month") && obj.optInt("month", 0) in 1..12) {
                    month = obj.optInt("month", month)
                }
                array = obj.optJSONArray("days")
                    ?: obj.optJSONArray("schedule")
                    ?: obj.optJSONArray("times")
                    ?: return ParsedMonthDraft(
                        suggestedName = name,
                        year = year,
                        month = month,
                        sourceFormat = "JSON",
                        days = emptyList(),
                        errorMessage = "В JSON не найден массив \"days\" с расписанием по дням."
                    )
            } else {
                array = JSONArray(rawJson)
            }

            val warnings = mutableListOf<String>()
            val parsedDays = mutableListOf<CustomDayEntry>()
            val seenDays = mutableSetOf<Int>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val dayRaw = item.optString("day", item.optString("date", (i + 1).toString()))
                val (parsedDay, ymHint) = extractDayAndOptionalYearMonth(dayRaw, i + 1)
                if (i == 0 && ymHint != null) {
                    year = ymHint.first
                    month = ymHint.second
                }
                if (parsedDay !in 1..31) {
                    warnings.add("Запись #${i + 1}: некорректный день \"$dayRaw\"")
                    continue
                }
                val fajr = parseAnyTime(item, "fajr", "фаджр")
                val sunrise = parseAnyTime(item, "sunrise", "shuruq", "восход", "шурук")
                val dhuhr = parseAnyTime(item, "dhuhr", "zuhr", "зухр")
                val asr = parseAnyTime(item, "asr", "аср")
                val maghrib = parseAnyTime(item, "maghrib", "магриб")
                val isha = parseAnyTime(item, "isha", "иша")

                if (fajr == null || sunrise == null || dhuhr == null || asr == null || maghrib == null || isha == null) {
                    warnings.add("День $parsedDay: пропущены или неверно указаны времена")
                    continue
                }
                if (seenDays.add(parsedDay)) {
                    parsedDays.add(
                        CustomDayEntry(
                            dayOfMonth = parsedDay,
                            fajrMin = fajr,
                            sunriseMin = sunrise,
                            dhuhrMin = dhuhr,
                            asrMin = asr,
                            maghribMin = maghrib,
                            ishaMin = isha
                        )
                    )
                }
            }

            if (parsedDays.isEmpty()) {
                ParsedMonthDraft(
                    suggestedName = name,
                    year = year,
                    month = month,
                    sourceFormat = "JSON",
                    days = emptyList(),
                    warnings = warnings,
                    errorMessage = "Не удалось распознать ни одного корректного дня в JSON."
                )
            } else {
                ParsedMonthDraft(
                    suggestedName = name,
                    year = year,
                    month = month,
                    sourceFormat = "JSON",
                    days = parsedDays.sortedBy { it.dayOfMonth },
                    warnings = warnings
                )
            }
        } catch (e: Exception) {
            ParsedMonthDraft(
                suggestedName = defaultName,
                year = defaultYear,
                month = defaultMonth,
                sourceFormat = "JSON",
                days = emptyList(),
                errorMessage = "Ошибка разбора JSON: ${e.localizedMessage ?: "неверный синтаксис"}"
            )
        }
    }

    private fun parseCsv(
        rawCsv: String,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): ParsedMonthDraft {
        val lines = rawCsv.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

        if (lines.isEmpty()) {
            return ParsedMonthDraft(
                suggestedName = defaultName,
                year = defaultYear,
                month = defaultMonth,
                sourceFormat = "CSV",
                days = emptyList(),
                errorMessage = "Таблица не содержит строк с данными."
            )
        }

        // Detect delimiter: semicolon, tab, or comma
        val sampleLine = lines.first()
        val delimiter = when {
            sampleLine.count { it == ';' } >= 5 -> ';'
            sampleLine.count { it == '\t' } >= 5 -> '\t'
            sampleLine.count { it == ',' } >= 5 -> ','
            else -> {
                // Fallback: maybe whitespace-separated pasted table!
                if (sampleLine.split(Regex("""\s+""")).size >= 7) ' ' else ','
            }
        }

        fun splitLine(line: String): List<String> = when (delimiter) {
            ' ' -> line.split(Regex("""\s+""")).map { it.trim() }
            else -> line.split(delimiter).map { it.trim().trim('"', '\'') }
        }

        val firstCols = splitLine(lines.first())
        val hasHeader = firstCols.any { col ->
            val low = col.lowercase(Locale.ROOT)
            low.contains("fajr") || low.contains("фаджр") ||
                low.contains("dhuhr") || low.contains("зухр") ||
                low.contains("day") || low.contains("день") || low.contains("дата")
        }

        // Default column order: Day, Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha
        var dayIdx = 0
        var fajrIdx = 1
        var sunriseIdx = 2
        var dhuhrIdx = 3
        var asrIdx = 4
        var maghribIdx = 5
        var ishaIdx = 6

        if (hasHeader) {
            firstCols.forEachIndexed { idx, col ->
                val low = col.lowercase(Locale.ROOT)
                when {
                    low.contains("day") || low.contains("date") || low.contains("день") || low.contains("дата") || low == "№" -> dayIdx = idx
                    low.contains("fajr") || low.contains("фаджр") || low.contains("утрен") -> fajrIdx = idx
                    low.contains("sun") || low.contains("shur") || low.contains("восх") || low.contains("шур") -> sunriseIdx = idx
                    low.contains("dhuhr") || low.contains("zuhr") || low.contains("зухр") || low.contains("обед") -> dhuhrIdx = idx
                    low.contains("asr") || low.contains("аср") -> asrIdx = idx
                    low.contains("magh") || low.contains("магр") -> maghribIdx = idx
                    low.contains("isha") || low.contains("иша") -> ishaIdx = idx
                }
            }
        }

        val startLine = if (hasHeader) 1 else 0
        var detectedYear = defaultYear
        var detectedMonth = defaultMonth
        val warnings = mutableListOf<String>()
        val entries = mutableListOf<CustomDayEntry>()
        val seenDays = mutableSetOf<Int>()

        for (i in startLine until lines.size) {
            val cols = splitLine(lines[i])
            val maxRequired = maxOf(dayIdx, fajrIdx, sunriseIdx, dhuhrIdx, asrIdx, maghribIdx, ishaIdx)
            if (cols.size <= maxRequired) {
                warnings.add("Строка ${i + 1}: недостаточно столбцов (${cols.size})")
                continue
            }

            val dayToken = cols[dayIdx]
            val (dayNum, ymHint) = extractDayAndOptionalYearMonth(dayToken, -1)
            if (entries.isEmpty() && ymHint != null) {
                detectedYear = ymHint.first
                detectedMonth = ymHint.second
            }
            if (dayNum !in 1..31) {
                warnings.add("Строка ${i + 1}: не распознан день \"$dayToken\"")
                continue
            }

            val fajr = parseTimeToMinutes(cols[fajrIdx])
            val sunrise = parseTimeToMinutes(cols[sunriseIdx])
            val dhuhr = parseTimeToMinutes(cols[dhuhrIdx])
            val asr = parseTimeToMinutes(cols[asrIdx])
            val maghrib = parseTimeToMinutes(cols[maghribIdx])
            val isha = parseTimeToMinutes(cols[ishaIdx])

            if (fajr == null || sunrise == null || dhuhr == null || asr == null || maghrib == null || isha == null) {
                warnings.add("День $dayNum (стр. ${i + 1}): неверный формат времени (ожидается ЧЧ:ММ)")
                continue
            }

            if (seenDays.add(dayNum)) {
                entries.add(
                    CustomDayEntry(
                        dayOfMonth = dayNum,
                        fajrMin = fajr,
                        sunriseMin = sunrise,
                        dhuhrMin = dhuhr,
                        asrMin = asr,
                        maghribMin = maghrib,
                        ishaMin = isha
                    )
                )
            }
        }

        return if (entries.isEmpty()) {
            ParsedMonthDraft(
                suggestedName = defaultName,
                year = detectedYear,
                month = detectedMonth,
                sourceFormat = "CSV",
                days = emptyList(),
                warnings = warnings,
                errorMessage = "Не удалось распознать строки расписания. Проверьте разделители (запятая или точка с запятой) и формат ЧЧ:ММ."
            )
        } else {
            ParsedMonthDraft(
                suggestedName = defaultName,
                year = detectedYear,
                month = detectedMonth,
                sourceFormat = "CSV",
                days = entries.sortedBy { it.dayOfMonth },
                warnings = warnings
            )
        }
    }

    private fun parseAnyTime(obj: JSONObject, vararg keys: String): Int? {
        for (key in keys) {
            if (obj.has(key)) {
                val v = obj.optString(key, "")
                parseTimeToMinutes(v)?.let { return it }
            }
            // case-insensitive fallback
            val iter = obj.keys()
            while (iter.hasNext()) {
                val actualKey = iter.next()
                if (actualKey.equals(key, ignoreCase = true)) {
                    parseTimeToMinutes(obj.optString(actualKey, ""))?.let { return it }
                }
            }
        }
        return null
    }

    private fun parseYearMonth(raw: String): Pair<Int, Int>? {
        val m = Regex("""(\d{4})[-/.](\d{1,2})""").find(raw) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        return if (y in 1900..2200 && mo in 1..12) y to mo else null
    }

    private fun extractDayAndOptionalYearMonth(raw: String, fallback: Int): Pair<Int, Pair<Int, Int>?> {
        val cleaned = raw.trim()
        // ISO date: YYYY-MM-DD
        Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$""").matchEntire(cleaned)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo in 1..12 && d in 1..31 && d != null && mo != null) {
                return d to (y to mo)
            }
        }
        // RU date: DD.MM.YYYY
        Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})$""").matchEntire(cleaned)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            if (y != null && mo in 1..12 && d in 1..31 && d != null && mo != null) {
                return d to (y to mo)
            }
        }
        // Plain integer day
        cleaned.toIntOrNull()?.let { d ->
            if (d in 1..31) return d to null
        }
        return fallback to null
    }

    fun parseStructuredVisionJson(
        rawJson: String,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): ParsedMonthDraft {
        val draft = parseJson(rawJson, defaultYear, defaultMonth, defaultName)
        return draft.copy(
            sourceFormat = "PHOTO",
            errorMessage = draft.errorMessage?.let {
                "Не удалось распознать таблицу на фото. Убедитесь, что столбцы времени хорошо видны."
            }
        )
    }

    fun exportToCsv(days: List<DailyPrayerTimes>): String {
        val sb = StringBuilder()
        sb.appendLine("День;Фаджр;Восход;Зухр;Аср;Магриб;Иша")
        days.sortedBy { it.day }.forEach { d ->
            sb.appendLine(
                "${d.day};${formatMinutes(d.fajrMin)};${formatMinutes(d.sunriseMin)};" +
                    "${formatMinutes(d.dhuhrMin)};${formatMinutes(d.asrMin)};" +
                    "${formatMinutes(d.maghribMin)};${formatMinutes(d.ishaMin)}"
            )
        }
        return sb.toString()
    }

    fun exportDraftToCsv(days: List<CustomDayEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("День;Фаджр;Восход;Зухр;Аср;Магриб;Иша")
        days.sortedBy { it.dayOfMonth }.forEach { d ->
            sb.appendLine(
                "${d.dayOfMonth};${formatMinutes(d.fajrMin)};${formatMinutes(d.sunriseMin)};" +
                    "${formatMinutes(d.dhuhrMin)};${formatMinutes(d.asrMin)};" +
                    "${formatMinutes(d.maghribMin)};${formatMinutes(d.ishaMin)}"
            )
        }
        return sb.toString()
    }

    fun exportToJson(name: String, year: Int, month: Int, days: List<DailyPrayerTimes>): String {
        val root = JSONObject().apply {
            put("name", name)
            put("yearMonth", String.format(Locale.US, "%04d-%02d", year, month))
            val arr = JSONArray()
            days.sortedBy { it.day }.forEach { d ->
                arr.put(
                    JSONObject().apply {
                        put("day", d.day)
                        put("fajr", formatMinutes(d.fajrMin))
                        put("sunrise", formatMinutes(d.sunriseMin))
                        put("dhuhr", formatMinutes(d.dhuhrMin))
                        put("asr", formatMinutes(d.asrMin))
                        put("maghrib", formatMinutes(d.maghribMin))
                        put("isha", formatMinutes(d.ishaMin))
                    }
                )
            }
            put("days", arr)
        }
        return root.toString(2)
    }

    fun exportDraftToJson(name: String, year: Int, month: Int, days: List<CustomDayEntry>): String {
        val root = JSONObject().apply {
            put("name", name)
            put("yearMonth", String.format(Locale.US, "%04d-%02d", year, month))
            val arr = JSONArray()
            days.sortedBy { it.dayOfMonth }.forEach { d ->
                arr.put(
                    JSONObject().apply {
                        put("day", d.dayOfMonth)
                        put("fajr", formatMinutes(d.fajrMin))
                        put("sunrise", formatMinutes(d.sunriseMin))
                        put("dhuhr", formatMinutes(d.dhuhrMin))
                        put("asr", formatMinutes(d.asrMin))
                        put("maghrib", formatMinutes(d.maghribMin))
                        put("isha", formatMinutes(d.ishaMin))
                    }
                )
            }
            put("days", arr)
        }
        return root.toString(2)
    }

    fun sampleCsvPreview(year: Int, month: Int, settings: PrayerSettings): String {
        val calculated = PrayerCalculator.calculateMonth(year, month, settings)
        return exportToCsv(calculated)
    }
}
