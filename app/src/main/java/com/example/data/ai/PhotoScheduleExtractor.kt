package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.domain.MonthlyScheduleParser
import com.example.domain.ParsedMonthDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PhotoScheduleExtractor"
private const val MAX_IMAGE_DIMENSION_PX = 1800

sealed interface PhotoExtractionResult {
    data class Success(val draft: ParsedMonthDraft) : PhotoExtractionResult
    data class Error(val message: String) : PhotoExtractionResult
}

sealed interface VkPhotoInspectionResult {
    data class ScheduleFound(val draft: ParsedMonthDraft) : VkPhotoInspectionResult
    data class NotPrayerSchedule(val reason: String) : VkPhotoInspectionResult
    data class Error(val message: String) : VkPhotoInspectionResult
}

interface PhotoScheduleExtractor {
    suspend fun extractSchedule(
        imageUri: Uri,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): PhotoExtractionResult

    suspend fun inspectAndExtractVkPhoto(
        bitmap: Bitmap,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): VkPhotoInspectionResult
}

class FirebasePhotoScheduleExtractor(
    private val context: Context
) : PhotoScheduleExtractor {

    private val daySchema = Schema.obj(
        properties = mapOf(
            "day" to Schema.integer(description = "Day of month from 1 to 31"),
            "fajr" to Schema.string(description = "Fajr / Morning prayer time in 24h HH:mm format"),
            "sunrise" to Schema.string(description = "Sunrise / Shuruq time in 24h HH:mm format"),
            "dhuhr" to Schema.string(description = "Dhuhr / Zuhr noon prayer time in 24h HH:mm format"),
            "asr" to Schema.string(description = "Asr afternoon prayer time in 24h HH:mm format"),
            "maghrib" to Schema.string(description = "Maghrib sunset prayer time in 24h HH:mm format"),
            "isha" to Schema.string(description = "Isha night prayer time in 24h HH:mm format")
        )
    )

    private val scheduleSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(
                description = "Mosque, city, or timetable title if visible on the image",
                nullable = true
            ),
            "year" to Schema.integer(
                description = "4-digit Gregorian year shown on the timetable, or 0 if not visible",
                nullable = true
            ),
            "month" to Schema.integer(
                description = "Gregorian month number (1-12) shown on the timetable, or 0 if not visible",
                nullable = true
            ),
            "days" to Schema.array(
                items = daySchema,
                description = "Extracted daily prayer rows ordered by day of month"
            )
        ),
        optionalProperties = listOf("name", "year", "month")
    )

    private val vkScheduleSchema = Schema.obj(
        properties = mapOf(
            "isPrayerSchedule" to Schema.boolean(
                description = "true ONLY if this photo is a prayer times schedule/timetable showing Islamic prayer names and times; false for announcements, photos of buildings, sermons, or greetings"
            ),
            "rejectionReason" to Schema.string(
                description = "Short Russian note why the photo is not a prayer timetable when isPrayerSchedule is false",
                nullable = true
            ),
            "name" to Schema.string(
                description = "Mosque, city, or timetable title if visible on the image",
                nullable = true
            ),
            "year" to Schema.integer(
                description = "4-digit Gregorian year shown on the timetable, or 0 if not visible",
                nullable = true
            ),
            "month" to Schema.integer(
                description = "Gregorian month number (1-12) shown on the timetable, or 0 if not visible",
                nullable = true
            ),
            "days" to Schema.array(
                items = daySchema,
                description = "Extracted daily prayer rows when isPrayerSchedule is true, empty array otherwise"
            )
        ),
        optionalProperties = listOf("rejectionReason", "name", "year", "month")
    )

    private fun getOrInitScheduleModel(): GenerativeModel {
        val app = ensureFirebaseApp(context)
            ?: throw IllegalStateException("Firebase не настроен в этой сборке APK (отсутствует конфигурация google-services.json).")
        return Firebase.ai(app = app).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = scheduleSchema
            }
        )
    }

    private fun getOrInitVkModel(): GenerativeModel {
        val app = ensureFirebaseApp(context)
            ?: throw IllegalStateException("Firebase не настроен в этой сборке APK (отсутствует конфигурация google-services.json).")
        return Firebase.ai(app = app).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = vkScheduleSchema
            }
        )
    }

    override suspend fun extractSchedule(
        imageUri: Uri,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): PhotoExtractionResult {
        val bitmap = withContext(Dispatchers.IO) {
            decodeScaledBitmap(imageUri)
        } ?: return PhotoExtractionResult.Error(
            "Не удалось открыть выбранное изображение. Попробуйте другое фото."
        )

        return try {
            val promptText = """
                Ты извлекаешь таблицу расписания намаза (времени молитв) с фотографии или скриншота.
                Внимательно прочитай каждую строку таблицы (обычно 28-31 день, иногда несколько дней или недель).
                Сопоставь столбцы:
                - day: число месяца (1..31). Если указана дата вроде 01.11 или 2026-11-01, возьми только день месяца (1..31).
                - fajr: Фаджр / Имсак / Утр. / Бамдат / Сабах
                - sunrise: Восход / Шурук / Солнце / Восход солнца (если столбца Восход нет, оцени по соседнему или укажи пустую строку только если полностью отсутствует)
                - dhuhr: Зухр / Обед / Ойле / Полуденная
                - asr: Аср / Икенде / Послеполуденная
                - maghrib: Магриб / Веч. / Ахшам / Закат
                - isha: Иша / Ноч. / Ясту
                ВАЖНО:
                1. Переведи ВСЕ времена в строгий 24-часовой формат ЧЧ:ММ (например, если в таблице указано 1:15 для Зухра или 4:30 для Магриба без 24-часового формата, запиши 13:15 и 16:30).
                2. Для часов до 10 добавь ведущий ноль (например, 05:14).
                3. Если в шапке таблицы указаны год, месяц или название города/мечети, заполни year, month (1..12) и name.
                4. Верни только данные, видимые на изображении, без выдумывания отсутствующих дней.
            """.trimIndent()

            val activeModel = getOrInitScheduleModel()
            val response = withTimeout(60_000L) {
                activeModel.generateContent(
                    content {
                        image(bitmap)
                        text(promptText)
                    }
                )
            }

            val jsonText = response.text?.trim()
            if (jsonText.isNullOrBlank()) {
                PhotoExtractionResult.Error("Сервис распознавания вернул пустой ответ. Попробуйте более чёткое фото.")
            } else {
                val draft = MonthlyScheduleParser.parseStructuredVisionJson(
                    rawJson = jsonText,
                    defaultYear = defaultYear,
                    defaultMonth = defaultMonth,
                    defaultName = defaultName
                )
                if (draft.errorMessage != null) {
                    PhotoExtractionResult.Error(draft.errorMessage)
                } else {
                    PhotoExtractionResult.Success(draft)
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Photo schedule extraction timed out", e)
            PhotoExtractionResult.Error("Превышено время ожидания распознавания (60 сек). Проверьте интернет и повторите попытку.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Photo schedule extraction failed", e)
            PhotoExtractionResult.Error(
                formatAiError(e, "Ошибка распознавания расписания по фото.")
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    override suspend fun inspectAndExtractVkPhoto(
        bitmap: Bitmap,
        defaultYear: Int,
        defaultMonth: Int,
        defaultName: String
    ): VkPhotoInspectionResult {
        return try {
            val promptText = """
                Перед тобой изображение из записи на стене сообщества мечети ВКонтакте.
                СНАЧАЛА определи: это именно ФОТО / ТАБЛИЦА / КАРТИНКА С ВРЕМЕНЕМ МОЛИТВ (намазов)?
                - Установи isPrayerSchedule = true ТОЛЬКО если на картинке есть названия молитв (Фаджр/Иртә/Утр., Восход/Шурук, Зухр/Обед/Өйлә, Аср/Икенде, Магриб/Ахшам, Иша/Ястү) и таблица или список времени молитв по дням.
                - Если это обычное фото мечети, объявление о мероприятии/сборе/лекции, поздравление с праздником или аят без таблицы времени молитв — установи isPrayerSchedule = false, days = [] и кратко укажи причину в rejectionReason.
                - Если isPrayerSchedule = true, извлеки все видимые строки в days с временами в строгом 24-часовом формате ЧЧ:ММ (например 05:14, 13:15, 16:30), а также заполни year, month (1..12) и name при наличии.
            """.trimIndent()

            val activeVkModel = getOrInitVkModel()
            val response = withTimeout(45_000L) {
                activeVkModel.generateContent(
                    content {
                        image(bitmap)
                        text(promptText)
                    }
                )
            }

            val jsonText = response.text?.trim()
            if (jsonText.isNullOrBlank()) {
                return VkPhotoInspectionResult.NotPrayerSchedule("Пустой ответ при проверке фото")
            }

            val obj = JSONObject(jsonText)
            val isSchedule = obj.optBoolean("isPrayerSchedule", false)
            if (!isSchedule) {
                val reason = obj.optString("rejectionReason", "Фото не является расписанием молитв")
                    .ifBlank { "Фото не является расписанием молитв" }
                return VkPhotoInspectionResult.NotPrayerSchedule(reason)
            }

            val draft = MonthlyScheduleParser.parseStructuredVisionJson(
                rawJson = jsonText,
                defaultYear = defaultYear,
                defaultMonth = defaultMonth,
                defaultName = defaultName
            ).copy(sourceFormat = "VK_PHOTO")

            if (draft.errorMessage != null || draft.days.isEmpty()) {
                VkPhotoInspectionResult.NotPrayerSchedule("Не удалось извлечь строки таблицы молитв")
            } else {
                VkPhotoInspectionResult.ScheduleFound(draft)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "VK photo inspection timed out", e)
            VkPhotoInspectionResult.Error("Превышено время ожидания при разборе фото со стены ВК.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "VK photo inspection failed", e)
            VkPhotoInspectionResult.Error(
                formatAiError(e, "Ошибка анализа фото со стены ВК.")
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun formatAiError(e: Exception, fallback: String): String {
        val raw = e.localizedMessage?.trim().orEmpty()
        return when {
            raw.contains("403") || raw.contains("AppCheck", ignoreCase = true) || raw.contains("App Check", ignoreCase = true) ->
                "Сервис распознавания отклонил запрос проверки приложения (App Check): $raw"
            raw.contains("FirebaseApp", ignoreCase = true) ->
                "Не удалось инициализировать модуль распознавания Firebase: $raw"
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "Нет подключения к серверу распознавания. Проверьте интернет ($raw)."
            raw.isNotBlank() -> raw
            else -> fallback
        }
    }

    private fun decodeScaledBitmap(uri: Uri): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            val origWidth = boundsOptions.outWidth
            val origHeight = boundsOptions.outHeight
            if (origWidth <= 0 || origHeight <= 0) return null

            var sampleSize = 1
            while ((origWidth / sampleSize) > MAX_IMAGE_DIMENSION_PX ||
                (origHeight / sampleSize) > MAX_IMAGE_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val rotationDegrees = readExifRotation(uri)
            if (rotationDegrees == 0) {
                decoded
            } else {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    decoded,
                    0,
                    0,
                    decoded.width,
                    decoded.height,
                    matrix,
                    true
                )
                if (rotated !== decoded) {
                    decoded.recycle()
                }
                rotated
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode photo bitmap", e)
            null
        }
    }

    private fun readExifRotation(uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }
}
