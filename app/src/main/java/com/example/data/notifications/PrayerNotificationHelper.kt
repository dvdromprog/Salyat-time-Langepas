package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.R
import com.example.domain.NotificationSoundMode
import com.example.domain.PrayerType
import java.io.File

object PrayerNotificationHelper {

    private const val CHANNEL_NAME_PREFIX = "Время молитвы"
    private const val CHANNEL_DESC = "Звуковые напоминания о наступлении времени каждого намаза и восхода"
    private const val LEGACY_ADHAN_CHANNEL_V2 = "prayer_times_adhan_v2"
    private const val LEGACY_ADHAN_CHANNEL_V3 = "prayer_times_adhan_v3"
    private const val LEGACY_ALARM_CHANNEL_ID = "prayer_times_alarm_v2"
    private const val CUSTOM_CHANNEL_PREFIX = "prayer_times_custom_"

    @Volatile
    private var activePreviewPlayer: MediaPlayer? = null

    fun effectiveChannelId(
        soundMode: NotificationSoundMode,
        customSoundPath: String = ""
    ): String {
        return if (soundMode == NotificationSoundMode.CUSTOM_FILE && customSoundPath.isNotBlank()) {
            "$CUSTOM_CHANNEL_PREFIX${customSoundPath.hashCode().toUInt()}"
        } else {
            soundMode.channelId
        }
    }

    fun resolveSoundUri(
        context: Context,
        mode: NotificationSoundMode,
        customSoundPath: String = ""
    ): Uri? = when (mode) {
        NotificationSoundMode.SYSTEM_DEFAULT ->
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        NotificationSoundMode.CUSTOM_FILE -> {
            val file = customSoundPath.takeIf { it.isNotBlank() }?.let(::File)
            if (file != null && file.exists() && file.length() > 0L) {
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }.getOrNull()
            } else {
                null
            }
        }
        NotificationSoundMode.SILENT -> null
    }

    fun ensureChannel(
        context: Context,
        soundMode: NotificationSoundMode = NotificationSoundMode.SYSTEM_DEFAULT,
        customSoundPath: String = ""
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val channelId = effectiveChannelId(soundMode, customSoundPath)

            // Clean up legacy or stale custom channels so changed custom files take effect cleanly
            runCatching {
                manager.notificationChannels
                    ?.map { it.id }
                    ?.forEach { existingId ->
                        val isLegacy = existingId == LEGACY_ADHAN_CHANNEL_V2 ||
                            existingId == LEGACY_ADHAN_CHANNEL_V3 ||
                            existingId == LEGACY_ALARM_CHANNEL_ID
                        val isStaleCustom = existingId.startsWith(CUSTOM_CHANNEL_PREFIX) && existingId != channelId
                        if (isLegacy || isStaleCustom) {
                            manager.deleteNotificationChannel(existingId)
                        }
                    }
            }

            if (manager.getNotificationChannel(channelId) == null) {
                val resolvedUri = resolveSoundUri(context, soundMode, customSoundPath)
                val channelSoundUri = if (soundMode == NotificationSoundMode.CUSTOM_FILE && resolvedUri == null) {
                    resolveSoundUri(context, NotificationSoundMode.SYSTEM_DEFAULT)
                } else {
                    resolvedUri
                }

                if (channelSoundUri != null && channelSoundUri.scheme == ContentResolver.SCHEME_CONTENT) {
                    runCatching {
                        context.grantUriPermission(
                            "com.android.systemui",
                            channelSoundUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }

                val audioAttrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .build()

                val channel = NotificationChannel(
                    channelId,
                    "$CHANNEL_NAME_PREFIX (${soundMode.displayName})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                    if (channelSoundUri != null) {
                        setSound(channelSoundUri, audioAttrs)
                    } else {
                        setSound(null, null)
                    }
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showPrayerNotification(
        context: Context,
        prayerType: PrayerType,
        formattedTime: String,
        locationName: String,
        leadMinutes: Int,
        sourceLabel: String,
        soundMode: NotificationSoundMode = NotificationSoundMode.SYSTEM_DEFAULT,
        customSoundPath: String = ""
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context, soundMode, customSoundPath)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, "today")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            prayerType.ordinal,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (leadMinutes > 0) {
            "Через $leadMinutes мин: ${prayerType.russianName} ($formattedTime)"
        } else {
            "${prayerType.russianName} — $formattedTime"
        }

        val body = if (prayerType == PrayerType.SUNRISE) {
            "Время восхода солнца • $locationName ($sourceLabel)"
        } else {
            "Наступило время молитвы ${prayerType.russianName} (${prayerType.arabicName}) • $locationName ($sourceLabel)"
        }

        val resolvedSoundUri = resolveSoundUri(context, soundMode, customSoundPath)
        val soundUri = if (soundMode == NotificationSoundMode.CUSTOM_FILE && resolvedSoundUri == null) {
            resolveSoundUri(context, NotificationSoundMode.SYSTEM_DEFAULT)
        } else {
            resolvedSoundUri
        }
        val channelId = effectiveChannelId(soundMode, customSoundPath)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        if (soundUri != null) {
            builder.setSound(soundUri)
            builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
        } else {
            builder.setSilent(true)
            builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(2000 + prayerType.ordinal, builder.build())
        }
    }

    fun playSoundPreview(
        context: Context,
        soundMode: NotificationSoundMode,
        customSoundPath: String = ""
    ): Boolean {
        stopSoundPreview()
        val uri = resolveSoundUri(context, soundMode, customSoundPath) ?: return false
        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                setOnCompletionListener { mp ->
                    mp.release()
                    if (activePreviewPlayer === mp) activePreviewPlayer = null
                }
                setOnErrorListener { mp, _, _ ->
                    mp.release()
                    if (activePreviewPlayer === mp) activePreviewPlayer = null
                    true
                }
                prepare()
                start()
            }
            activePreviewPlayer = player
            true
        }.getOrDefault(false)
    }

    fun stopSoundPreview() {
        runCatching {
            activePreviewPlayer?.stop()
            activePreviewPlayer?.release()
        }
        activePreviewPlayer = null
    }
}
