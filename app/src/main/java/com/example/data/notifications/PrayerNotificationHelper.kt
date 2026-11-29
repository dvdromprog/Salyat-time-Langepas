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
import com.example.MainActivity
import com.example.R
import com.example.domain.NotificationSoundMode
import com.example.domain.PrayerType

object PrayerNotificationHelper {

    private const val CHANNEL_NAME_PREFIX = "Время молитвы"
    private const val CHANNEL_DESC = "Звуковые напоминания о наступлении времени каждого намаза и восхода"

    @Volatile
    private var activePreviewPlayer: MediaPlayer? = null

    fun resolveSoundUri(context: Context, mode: NotificationSoundMode): Uri? = when (mode) {
        NotificationSoundMode.ADHAN_CHIME -> Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.safa_adhan_chime}"
        )
        NotificationSoundMode.SYSTEM_DEFAULT ->
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        NotificationSoundMode.ALARM_TONE ->
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        NotificationSoundMode.SILENT -> null
    }

    fun ensureChannel(
        context: Context,
        soundMode: NotificationSoundMode = NotificationSoundMode.ADHAN_CHIME
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channelId = soundMode.channelId
            if (manager.getNotificationChannel(channelId) == null) {
                val soundUri = resolveSoundUri(context, soundMode)
                val audioAttrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(
                        if (soundMode == NotificationSoundMode.ALARM_TONE) {
                            AudioAttributes.USAGE_ALARM
                        } else {
                            AudioAttributes.USAGE_NOTIFICATION_EVENT
                        }
                    )
                    .build()

                val channel = NotificationChannel(
                    channelId,
                    "$CHANNEL_NAME_PREFIX (${soundMode.displayName})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                    if (soundUri != null) {
                        setSound(soundUri, audioAttrs)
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
        soundMode: NotificationSoundMode = NotificationSoundMode.ADHAN_CHIME
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context, soundMode)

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

        val soundUri = resolveSoundUri(context, soundMode)

        val builder = NotificationCompat.Builder(context, soundMode.channelId)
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

    fun playSoundPreview(context: Context, soundMode: NotificationSoundMode): Boolean {
        stopSoundPreview()
        val uri = resolveSoundUri(context, soundMode) ?: return false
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
