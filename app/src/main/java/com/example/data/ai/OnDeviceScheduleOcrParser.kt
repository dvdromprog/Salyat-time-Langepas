package com.example.data.ai

import android.graphics.Bitmap
import com.example.domain.CustomDayEntry
import com.example.domain.MonthlyScheduleParser
import com.example.domain.ParsedMonthDraft
import com.example.domain.russianMonthName
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

data class OcrToken(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

object OnDeviceScheduleOcrParser {

    suspend fun recognizeAndParse(
        bitmap: Bitmap,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String,
        requireStrictTimetable: Boolean = false
    ): ParsedMonthDraft = withContext(Dispatchers.Default) {
        val (rawText, tokens) = recognizeText(bitmap)
        if (tokens.isEmpty() && rawText.isBlank()) {
            return@withContext ParsedMonthDraft(
                suggestedName = defaultName,
                year = defaultYear,
                month = defaultMonth,
                sourceFormat = "OCR",
                days = emptyList(),
                errorMessage = "На изображении не распознан текст расписания."
            )
        }

        val draft = parseTokens(
            tokens = tokens,
            rawText = rawText,
            defaultYear = defaultYear,
            defaultMonth = defaultMonth,
            defaultName = defaultName
        )

        if (requireStrictTimetable && !isLikelyPrayerSchedule(draft, rawText)) {
            return@withContext draft.copy(
                days = emptyList(),
                errorMessage = "На изображении не найдена таблица времени молитв."
            )
        }

        draft
    }

    private suspend fun recognizeText(bitmap: Bitmap): Pair<String, List<OcrToken>> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val tokens = mutableListOf<OcrToken>()
                    for (block in result.textBlocks) {
                        for (line in block.lines) {
                            if (line.elements.isNotEmpty()) {
                                for (el in line.elements) {
                                    val box = el.boundingBox ?: line.boundingBox
                                    if (box != null && el.text.isNotBlank()) {
                                        tokens.add(
                                            OcrToken(
                                                text = el.text.trim(),
                                                left = box.left,
                                                top = box.top,
                                                right = box.right,
                                                bottom = box.bottom
                                            )
                                        )
                                    }
                                }
                            } else {
                                val box = line.boundingBox
                                if (box != null && line.text.isNotBlank()) {
                                    tokens.add(
                                        OcrToken(
                                            text = line.text.trim(),
                                            left = box.left,
                                            top = box.top,
                                            right = box.right,
                                            bottom = box.bottom
                                        )
                                    )
                                }
                            }
                        }
                    }
                    if (cont.isActive) {
                        cont.resume(result.text to tokens)
                    }
                    runCatching { recognizer.close() }
                }
                .addOnFailureListener {
                    if (cont.isActive) {
                        cont.resume("" to emptyList())
                    }
                    runCatching { recognizer.close() }
                }
        }
    }

    internal fun parseTokens(
        tokens: List<OcrToken>,
        rawText: String,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): ParsedMonthDraft {
        val (detectedYear, detectedMonth) = detectYearAndMonth(rawText, defaultYear, defaultMonth)
        val rows = clusterIntoRows(tokens)
        val extractedEntries = mutableListOf<CustomDayEntry>()
        val warnings = mutableListOf<String>()

        var nextFallbackDay = 1
        for (row in rows) {
            val rowEntries = parseRowSegments(row, defaultStartDay = nextFallbackDay)
            for (entry in rowEntries) {
                extractedEntries.add(entry)
                nextFallbackDay = (entry.dayOfMonth + 1).coerceAtMost(31)
            }
        }

        // Deduplicate by dayOfMonth keeping entries with fuller data, sorted by day
        val byDay = linkedMapOf<Int, CustomDayEntry>()
        for (entry in extractedEntries) {
            if (entry.dayOfMonth in 1..31 && isValidDayProgression(entry)) {
                byDay.putIfAbsent(entry.dayOfMonth, entry)
            }
        }

        val sortedDays = byDay.values.sortedBy { it.dayOfMonth }
        if (sortedDays.isEmpty()) {
            // Fallback: try standard line-based parser on normalized OCR text
            val fallbackDraft = MonthlyScheduleParser.parseText(
                rawContent = normalizeRawTextForFallback(rawText),
                defaultYear = detectedYear,
                defaultMonth = detectedMonth,
                defaultName = defaultName
            )
            if (fallbackDraft.errorMessage == null && fallbackDraft.days.isNotEmpty()) {
                return fallbackDraft.copy(
                    sourceFormat = "OCR",
                    warnings = fallbackDraft.warnings + "Распознано встроенным OCR на устройстве — проверьте времена перед сохранением."
                )
            }
            return ParsedMonthDraft(
                suggestedName = defaultName,
                year = detectedYear,
                month = detectedMonth,
                sourceFormat = "OCR",
                days = emptyList(),
                errorMessage = "Не удалось распознать строки таблицы молитв на фото. Попробуйте более чёткий снимок или файл CSV/JSON."
            )
        }

        warnings.add("Распознано встроенным OCR на устройстве — проверьте времена перед сохранением.")
        val suggested = if (detectedMonth != defaultMonth || detectedYear != defaultYear) {
            "По фото (${russianMonthName(detectedMonth)} $detectedYear)"
        } else {
            defaultName
        }

        return ParsedMonthDraft(
            suggestedName = suggested,
            year = detectedYear,
            month = detectedMonth,
            sourceFormat = "OCR",
            days = sortedDays,
            warnings = warnings
        )
    }

    internal fun isLikelyPrayerSchedule(draft: ParsedMonthDraft, rawText: String): Boolean {
        if (draft.days.size >= 3) return true
        val low = rawText.lowercase(Locale.ROOT)
        val hasKeywords = listOf(
            "fajr", "dhuhr", "asr", "maghrib", "isha", "sunrise", "shuruq",
            "фаджр", "зухр", "аср", "магриб", "иша", "восход", "намаз", "расписан"
        ).any { low.contains(it) }
        return hasKeywords && draft.days.isNotEmpty()
    }

    private fun clusterIntoRows(tokens: List<OcrToken>): List<List<OcrToken>> {
        if (tokens.isEmpty()) return emptyList()
        val sortedByY = tokens.sortedBy { it.centerY }
        val rows = mutableListOf<MutableList<OcrToken>>()
        val rowY = mutableListOf<Float>()
        val rowAvgH = mutableListOf<Float>()

        for (tok in sortedByY) {
            var bestIdx = -1
            var bestDist = Float.MAX_VALUE
            for (i in rows.indices) {
                val threshold = maxOf(10f, rowAvgH[i] * 0.65f, tok.height * 0.65f)
                val dist = abs(tok.centerY - rowY[i])
                if (dist <= threshold && dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                }
            }
            if (bestIdx >= 0) {
                val row = rows[bestIdx]
                row.add(tok)
                val n = row.size.toFloat()
                rowY[bestIdx] = row.map { it.centerY }.average().toFloat()
                rowAvgH[bestIdx] = row.map { it.height }.average().toFloat()
                    .also { _ -> n }
            } else {
                rows.add(mutableListOf(tok))
                rowY.add(tok.centerY)
                rowAvgH.add(tok.height.toFloat())
            }
        }

        return rows.map { it.sortedBy { tok -> tok.left } }
    }

    private fun parseRowSegments(
        row: List<OcrToken>,
        defaultStartDay: Int
    ): List<CustomDayEntry> {
        val mergedTokens = mergeSplitTimeTokens(row)
        val segments = mutableListOf<CustomDayEntry>()

        var currentDay: Int? = null
        val currentTimes = mutableListOf<Int>()

        fun flushSegment() {
            if (currentTimes.size >= 5) {
                val day = currentDay ?: (defaultStartDay + segments.size).coerceIn(1, 31)
                buildEntryFromTimes(day, currentTimes)?.let { entry ->
                    segments.add(entry)
                }
            }
            currentDay = null
            currentTimes.clear()
        }

        for (rawTok in mergedTokens) {
            val cleaned = cleanNumericToken(rawTok)
            val parsedTime = parseOcrTimeMinutes(cleaned)
            if (parsedTime != null) {
                if (currentTimes.size >= 6) {
                    flushSegment()
                }
                currentTimes.add(parsedTime)
                continue
            }

            val dayCandidate = parseDayInteger(cleaned)
            if (dayCandidate != null) {
                if (currentTimes.size >= 5) {
                    flushSegment()
                }
                if (currentTimes.isEmpty() && currentDay == null) {
                    currentDay = dayCandidate
                }
            }
        }
        flushSegment()
        return segments
    }

    private fun mergeSplitTimeTokens(row: List<OcrToken>): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < row.size) {
            val cur = row[i]
            val curClean = cleanNumericToken(cur.text)

            // Pattern: ["05", ":", "14"]
            if (i + 2 < row.size &&
                cleanNumericToken(row[i + 1].text) in setOf(":", ".", ";") &&
                curClean.matches(Regex("""\d{1,2}""")) &&
                cleanNumericToken(row[i + 2].text).matches(Regex("""\d{2}"""))
            ) {
                val gapTotal = row[i + 2].left - cur.right
                if (gapTotal <= cur.height * 2.5) {
                    out.add("$curClean:${cleanNumericToken(row[i + 2].text)}")
                    i += 3
                    continue
                }
            }

            // Pattern: ["05:", "14"] or ["05", ":14"] or ["05", "14"] with tight gap
            if (i + 1 < row.size) {
                val next = row[i + 1]
                val nextClean = cleanNumericToken(next.text)
                val gap = next.left - cur.right
                if (gap <= cur.height * 1.4) {
                    if (curClean.matches(Regex("""\d{1,2}[:.;]""")) &&
                        nextClean.matches(Regex("""\d{2}"""))
                    ) {
                        out.add("${curClean.dropLast(1)}:$nextClean")
                        i += 2
                        continue
                    }
                    if (curClean.matches(Regex("""\d{1,2}""")) &&
                        nextClean.matches(Regex("""[:.;]\d{2}"""))
                    ) {
                        out.add("$curClean:${nextClean.drop(1)}")
                        i += 2
                        continue
                    }
                }
            }

            out.add(cur.text)
            i++
        }
        return out
    }

    private fun cleanNumericToken(raw: String): String {
        val trimmed = raw.trim().trimEnd(',', '|', ')', ']')
            .trimStart('(', '[', '|')
        val looksNumeric = trimmed.count { it.isDigit() } >= 1 &&
            trimmed.all {
                it.isDigit() || it in setOf(
                    ':', '.', ';', '-', 'O', 'o', 'О', 'о',
                    'I', 'l', '|', 'З', 'з', 'Б', 'В', 'S', 's'
                )
            }
        if (!looksNumeric) return trimmed

        return buildString(trimmed.length) {
            for (ch in trimmed) {
                append(
                    when (ch) {
                        'O', 'o', 'О', 'о' -> '0'
                        'I', 'l', '|' -> '1'
                        'З', 'з' -> '3'
                        'S', 's' -> '5'
                        'Б' -> '6'
                        'В' -> '8'
                        ';', '.' -> ':'
                        else -> ch
                    }
                )
            }
        }
    }

    private fun parseOcrTimeMinutes(token: String): Int? {
        val match = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(token) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun parseDayInteger(token: String): Int? {
        val clean = token.trimEnd('.', ':')
        val num = clean.toIntOrNull() ?: return null
        return if (num in 1..31) num else null
    }

    private fun buildEntryFromTimes(day: Int, times: List<Int>): CustomDayEntry? {
        if (times.size < 5) return null
        val fajr: Int
        val sunrise: Int
        var dhuhr: Int
        var asr: Int
        var maghrib: Int
        var isha: Int

        if (times.size >= 6) {
            fajr = times[0]
            sunrise = times[1]
            dhuhr = times[2]
            asr = times[3]
            maghrib = times[4]
            isha = times[5]
        } else {
            fajr = times[0]
            dhuhr = times[1]
            asr = times[2]
            maghrib = times[3]
            isha = times[4]
            sunrise = (fajr + 95).coerceAtMost((to24h(dhuhr, 11) - 20).coerceAtLeast(fajr + 20))
        }

        dhuhr = to24h(dhuhr, minHour = 10)
        asr = to24h(asr, minHour = 12)
        maghrib = to24h(maghrib, minHour = 12)
        isha = to24h(isha, minHour = 12)

        return CustomDayEntry(
            dayOfMonth = day,
            fajrMin = fajr,
            sunriseMin = sunrise,
            dhuhrMin = dhuhr,
            asrMin = asr,
            maghribMin = maghrib,
            ishaMin = isha
        )
    }

    private fun to24h(minutes: Int, minHour: Int): Int {
        val h = minutes / 60
        return if (h in 1 until minHour && minutes + 12 * 60 <= 23 * 60 + 59) {
            minutes + 12 * 60
        } else {
            minutes
        }
    }

    private fun isValidDayProgression(e: CustomDayEntry): Boolean {
        return e.fajrMin in 60..600 &&
            e.fajrMin < e.sunriseMin &&
            e.sunriseMin < e.dhuhrMin &&
            e.dhuhrMin < e.asrMin &&
            e.asrMin < e.maghribMin &&
            e.maghribMin < e.ishaMin &&
            e.ishaMin <= 23 * 60 + 59
    }

    private fun detectYearAndMonth(
        rawText: String,
        defaultYear: Int,
        defaultMonth: Int
    ): Pair<Int, Int> {
        val low = rawText.lowercase(Locale.ROOT)
        val yearMatch = Regex("""\b(202[4-9]|203\d)\b""").find(low)
        val year = yearMatch?.groupValues?.get(1)?.toIntOrNull() ?: defaultYear

        val monthHints = listOf(
            1 to listOf("январ", "january", "jan"),
            2 to listOf("феврал", "february", "feb"),
            3 to listOf("март", "march", "mar"),
            4 to listOf("апрел", "april", "apr"),
            5 to listOf("май", "мая", "may"),
            6 to listOf("июн", "june", "jun"),
            7 to listOf("июл", "july", "jul"),
            8 to listOf("август", "august", "aug"),
            9 to listOf("сентябр", "september", "sep"),
            10 to listOf("октябр", "october", "oct"),
            11 to listOf("ноябр", "november", "nov"),
            12 to listOf("декабр", "december", "dec")
        )
        val detectedMonth = monthHints.firstOrNull { (_, keys) ->
            keys.any { k -> low.contains(k) }
        }?.first ?: defaultMonth

        return year to detectedMonth
    }

    private fun normalizeRawTextForFallback(raw: String): String {
        return raw.lines().joinToString("\n") { line ->
            line.trim().split(Regex("""\s+""")).joinToString(" ") { cleanNumericToken(it) }
        }
    }
}
