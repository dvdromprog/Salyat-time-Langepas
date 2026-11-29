package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.notifications.PrayerNotificationHelper
import com.example.domain.AsrJuristicMethod
import com.example.domain.CalculationMethod
import com.example.domain.CityPreset
import com.example.domain.CityPresets
import com.example.domain.HighLatitudeRule
import com.example.domain.NotificationSoundMode
import com.example.domain.PrayerType
import com.example.domain.ThemeMode
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.widget.PinWidgetResult
import com.example.widget.PrayerWidgetUpdater
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onDetectLocation: () -> Unit,
    onSelectCity: (CityPreset) -> Unit,
    onUpdateManualLocation: (String, Double, Double, String) -> Unit,
    onUpdateMethod: (CalculationMethod) -> Unit,
    onUpdateCustomAngles: (Double, Double) -> Unit,
    onUpdateAsrMethod: (AsrJuristicMethod) -> Unit,
    onUpdateHighLatRule: (HighLatitudeRule) -> Unit,
    onUpdateOffset: (PrayerType, Int) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetNotificationLeadMinutes: (Int) -> Unit,
    onSetNotificationSoundMode: (NotificationSoundMode) -> Unit,
    onImportCustomNotificationSound: (Uri) -> Unit,
    onPreviewNotificationSound: () -> Unit,
    onTogglePrayerNotification: (PrayerType, Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onUpdateTheme: (ThemeMode) -> Unit,
    onSetWidgetScalePercent: (Int) -> Unit,
    onSetWidgetShowPrayerStrip: (Boolean) -> Unit,
    onToggleComparison: (Boolean) -> Unit,
    onNavigateToMonth: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = state.settings
    val notif = settings.notifications

    var showCityPicker by remember { mutableStateOf(false) }
    var showManualCoords by remember { mutableStateOf(false) }
    var showMethodDialog by remember { mutableStateOf(false) }
    var showHighLatDialog by remember { mutableStateOf(false) }
    var showCustomAnglesDialog by remember { mutableStateOf(false) }
    var showFormatGuide by remember { mutableStateOf(false) }
    var showWidgetManualHint by remember { mutableStateOf<String?>(null) }
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var notifDeniedNote by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = false
            onDetectLocation()
        } else {
            permissionDeniedNote = true
            onShowMessage("Доступ к геолокации отклонён. Выберите город из списка или введите координаты.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingNotificationAction
        pendingNotificationAction = null
        if (granted) {
            notifDeniedNote = false
            if (action != null) {
                action()
            } else {
                onSetNotificationsEnabled(true)
            }
        } else {
            notifDeniedNote = true
            onShowMessage("Разрешение на уведомления отклонено. Включите его в системных настройках.")
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onImportCustomNotificationSound)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Location Section
            item(key = "location_section") {
                SettingsSectionCard(
                    title = "Местоположение",
                    icon = Icons.Filled.LocationCity
                ) {
                    Text(
                        text = settings.locationName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.4f°, %.4f° • %s",
                            settings.latitude,
                            settings.longitude,
                            settings.timeZoneId
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (permissionDeniedNote) {
                        Text(
                            text = "Геолокация запрещена в настройках системы — используйте выбор города ниже.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    onDetectLocation()
                                } else {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            },
                            enabled = !state.isDetectingLocation,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_detect_location_button")
                        ) {
                            if (state.isDetectingLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Авто")
                        }

                        OutlinedButton(
                            onClick = { showCityPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_pick_city_button")
                        ) {
                            Text("Город")
                        }

                        IconButton(
                            onClick = { showManualCoords = true },
                            modifier = Modifier.testTag("settings_manual_coords_button")
                        ) {
                            Icon(Icons.Filled.EditLocationAlt, contentDescription = "Ввести координаты")
                        }
                    }
                }
            }

            // 2. Notifications Section
            item(key = "notifications_section") {
                SettingsSectionCard(
                    title = "Уведомления о времени молитв",
                    icon = Icons.Filled.NotificationsActive
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Напоминания для каждого времени",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Учитывает активное своё расписание на месяц и астрорасчёт",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = notif.enabled,
                            onCheckedChange = { checked ->
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !PrayerNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    pendingNotificationAction = { onSetNotificationsEnabled(true) }
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notifDeniedNote = false
                                    onSetNotificationsEnabled(checked)
                                }
                            },
                            modifier = Modifier.testTag("settings_notifications_master_switch")
                        )
                    }

                    if (notifDeniedNote) {
                        Text(
                            text = "Разрешение на уведомления не выдано в системе.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    HorizontalDivider()

                    Text(
                        text = "Когда напоминать",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val leadOptions = listOf(0 to "Вовремя", 5 to "За 5 мин", 10 to "За 10 мин", 15 to "За 15 мин")
                        leadOptions.forEach { (minutes, label) ->
                            FilterChip(
                                selected = notif.leadMinutes == minutes,
                                onClick = { onSetNotificationLeadMinutes(minutes) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("notif_lead_$minutes")
                            )
                        }
                    }

                    HorizontalDivider()

                    Text(
                        text = "Уведомления по временам",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PrayerType.entries.forEachIndexed { index, type ->
                            val enabled = notif.isPrayerEnabled(type)
                            val toggleAction: (Boolean) -> Unit = { newChecked ->
                                if (newChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !PrayerNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    pendingNotificationAction = { onTogglePrayerNotification(type, true) }
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notifDeniedNote = false
                                    onTogglePrayerNotification(type, newChecked)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { toggleAction(!enabled) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = type.russianName,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = when {
                                            !enabled -> "Выключено"
                                            !notif.enabled -> "Включено (общие уведомления на паузе)"
                                            else -> "Включено"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = toggleAction,
                                    modifier = Modifier.testTag("notif_switch_${type.name.lowercase()}")
                                )
                            }
                            if (index < PrayerType.entries.lastIndex) {
                                HorizontalDivider(thickness = 0.5.dp)
                            }
                        }
                    }

                    Text(
                        text = "Звуковое сопровождение",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        NotificationSoundMode.entries.forEach { mode ->
                            FilterChip(
                                selected = notif.soundMode == mode,
                                onClick = {
                                    if (mode == NotificationSoundMode.CUSTOM_FILE && notif.customSoundPath.isBlank()) {
                                        audioPickerLauncher.launch(arrayOf("audio/*"))
                                    } else {
                                        onSetNotificationSoundMode(mode)
                                    }
                                },
                                label = { Text(mode.displayName) },
                                leadingIcon = if (notif.soundMode == mode) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("notif_sound_${mode.name.lowercase()}")
                            )
                        }
                    }

                    if (notif.soundMode == NotificationSoundMode.CUSTOM_FILE || notif.customSoundName.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AudioFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = "Свой звуковой файл",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = notif.customSoundName.ifBlank { "Аудиофайл не выбран" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                    modifier = Modifier.testTag("settings_pick_custom_sound_button")
                                ) {
                                    Text(if (notif.customSoundPath.isBlank()) "Выбрать" else "Заменить")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPreviewNotificationSound,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_preview_sound_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Звук")
                        }

                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !PrayerNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSendTestNotification()
                                }
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("settings_test_notification_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Тест уведомления")
                        }
                    }
                }
            }

            // 2b. Home Screen Widgets Section
            item(key = "widgets_section") {
                SettingsSectionCard(
                    title = "Виджеты на рабочий стол",
                    icon = Icons.Filled.Widgets
                ) {
                    Text(
                        text = "Компактный виджет времени намаза и два варианта виджета Киблы: полный компас или мини-стрелка (1×1).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            val res = PrayerWidgetUpdater.requestPinNextPrayerWidget(context)
                            if (res == PinWidgetResult.LAUNCHED) {
                                onShowMessage("Запрос на добавление виджета времени отправлен")
                            } else {
                                showWidgetManualHint = "Время намаза (SAFA)"
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_next_prayer_widget_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Виджет времени молитвы")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val res = PrayerWidgetUpdater.requestPinCompassWidget(context)
                                if (res == PinWidgetResult.LAUNCHED) {
                                    onShowMessage("Запрос на добавление виджета компаса отправлен")
                                } else {
                                    showWidgetManualHint = "Компас Киблы (SAFA)"
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pin_compass_widget_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Explore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Компас (полный)")
                        }

                        OutlinedButton(
                            onClick = {
                                val res = PrayerWidgetUpdater.requestPinMiniArrowWidget(context)
                                if (res == PinWidgetResult.LAUNCHED) {
                                    onShowMessage("Запрос на добавление мини-стрелки Киблы отправлен")
                                } else {
                                    showWidgetManualHint = "Стрелка Киблы (мини)"
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pin_mini_arrow_widget_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Explore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Стрелка (мини)")
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Размер основного виджета",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${settings.widgetScalePercent}%",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.widgetScalePercent.toFloat(),
                            onValueChange = { value ->
                                val stepped = ((value / 5f).toInt() * 5).coerceIn(70, 135)
                                onSetWidgetScalePercent(stepped)
                            },
                            valueRange = 70f..135f,
                            steps = 12,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("widget_size_slider")
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                75 to "Мини 75%",
                                85 to "Компакт 85%",
                                100 to "Средний 100%",
                                120 to "Крупный 120%"
                            ).forEach { (pct, label) ->
                                FilterChip(
                                    selected = settings.widgetScalePercent == pct,
                                    onClick = { onSetWidgetScalePercent(pct) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("widget_size_preset_$pct")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onSetWidgetShowPrayerStrip(!settings.widgetShowPrayerStrip) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Полоса всех молитв в виджете",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Показывать нижнюю строку при достаточной высоте виджета",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.widgetShowPrayerStrip,
                                onCheckedChange = onSetWidgetShowPrayerStrip,
                                modifier = Modifier.testTag("widget_show_strip_switch")
                            )
                        }
                    }
                }
            }

            // 3. Calculation Method Section
            item(key = "calc_section") {
                SettingsSectionCard(
                    title = "Параметры расчёта",
                    icon = Icons.Filled.Tune
                ) {
                    ListItem(
                        headlineContent = { Text("Метод расчёта") },
                        supportingContent = {
                            Text(
                                if (settings.calculationMethod == CalculationMethod.CUSTOM) {
                                    "Свои углы: Фаджр ${settings.customFajrAngle}°, Иша ${settings.customIshaAngle}°"
                                } else {
                                    settings.calculationMethod.displayName
                                }
                            )
                        },
                        modifier = Modifier
                            .clickable { showMethodDialog = true }
                            .testTag("settings_calc_method_item")
                    )

                    if (settings.calculationMethod == CalculationMethod.CUSTOM) {
                        OutlinedButton(
                            onClick = { showCustomAnglesDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Изменить углы Фаджра и Иша")
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Мазхаб для Аср",
                            style = MaterialTheme.typography.labelLarge
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            AsrJuristicMethod.entries.forEachIndexed { idx, method ->
                                SegmentedButton(
                                    selected = settings.asrMethod == method,
                                    onClick = { onUpdateAsrMethod(method) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = AsrJuristicMethod.entries.size
                                    ),
                                    modifier = Modifier.testTag("asr_method_${method.name.lowercase()}")
                                ) {
                                    Text(
                                        text = if (method == AsrJuristicMethod.SHAFI) "Шафии (1x)" else "Ханафи (2x)"
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    ListItem(
                        headlineContent = { Text("Коррекция высоких широт") },
                        supportingContent = { Text(settings.highLatitudeRule.displayName) },
                        modifier = Modifier
                            .clickable { showHighLatDialog = true }
                            .testTag("settings_high_lat_item")
                    )

                    if (state.today.hasCustomForCurrentMonth) {
                        HorizontalDivider()
                        Text(
                            text = "Источник расписания на сегодня",
                            style = MaterialTheme.typography.labelLarge
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !settings.preferCalculatedPreview,
                                onClick = { onToggleComparison(false) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier.testTag("settings_source_custom")
                            ) {
                                Text("Своё расписание")
                            }
                            SegmentedButton(
                                selected = settings.preferCalculatedPreview,
                                onClick = { onToggleComparison(true) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("settings_source_calculated")
                            ) {
                                Text("Авто-расчёт")
                            }
                        }
                    }

                    HorizontalDivider()

                    OutlinedButton(
                        onClick = onNavigateToMonth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_monthly_schedule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TableChart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Свои вычисления на месяц")
                    }
                }
            }

            // 3. Manual Minute Offsets
            item(key = "offsets_section") {
                SettingsSectionCard(
                    title = "Поправки астрорасчёта (мин)",
                    icon = Icons.Filled.Tune
                ) {
                    PrayerType.entries.forEach { type ->
                        val value = settings.offsets.get(type)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = type.russianName,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { onUpdateOffset(type, value - 1) },
                                    modifier = Modifier.testTag("offset_minus_${type.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Уменьшить ${type.russianName}")
                                }
                                Text(
                                    text = if (value > 0) "+$value" else "$value",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.widthIn(min = 36.dp)
                                )
                                IconButton(
                                    onClick = { onUpdateOffset(type, value + 1) },
                                    modifier = Modifier.testTag("offset_plus_${type.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Увеличить ${type.russianName}")
                                }
                            }
                        }
                    }
                }
            }

            // 4. Theme & Format Guide
            item(key = "theme_and_guide") {
                SettingsSectionCard(
                    title = "Оформление и формат файлов",
                    icon = Icons.Filled.Palette
                ) {
                    Text("Тема оформления", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateTheme(mode) },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider()

                    OutlinedButton(
                        onClick = { showFormatGuide = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_format_guide_button")
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Справка: формат CSV и JSON на месяц")
                    }
                }
            }

            item(key = "app_version_footer") {
                Text(
                    text = "SAFA • ver. ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            item(key = "settings_bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showCityPicker) {
        CityPickerDialog(
            currentCity = settings.locationName,
            onDismiss = { showCityPicker = false },
            onSelect = { city ->
                showCityPicker = false
                onSelectCity(city)
            }
        )
    }

    if (showManualCoords) {
        ManualCoordinatesDialog(
            initialName = settings.locationName,
            initialLat = settings.latitude,
            initialLon = settings.longitude,
            initialTz = settings.timeZoneId,
            onDismiss = { showManualCoords = false },
            onSave = { name, lat, lon, tz ->
                showManualCoords = false
                onUpdateManualLocation(name, lat, lon, tz)
            }
        )
    }

    if (showMethodDialog) {
        AlertDialog(
            onDismissRequest = { showMethodDialog = false },
            title = { Text("Метод расчёта") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CalculationMethod.entries.forEach { method ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateMethod(method)
                                    showMethodDialog = false
                                    if (method == CalculationMethod.CUSTOM) {
                                        showCustomAnglesDialog = true
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.calculationMethod == method,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(method.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    method.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMethodDialog = false }) { Text("Закрыть") }
            }
        )
    }

    if (showCustomAnglesDialog) {
        CustomAnglesDialog(
            initialFajr = settings.customFajrAngle,
            initialIsha = settings.customIshaAngle,
            onDismiss = { showCustomAnglesDialog = false },
            onSave = { f, i ->
                showCustomAnglesDialog = false
                onUpdateCustomAngles(f, i)
            }
        )
    }

    if (showHighLatDialog) {
        AlertDialog(
            onDismissRequest = { showHighLatDialog = false },
            title = { Text("Высокие широты") },
            text = {
                Column {
                    HighLatitudeRule.entries.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateHighLatRule(rule)
                                    showHighLatDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.highLatitudeRule == rule,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(rule.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    rule.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHighLatDialog = false }) { Text("Закрыть") }
            }
        )
    }

    if (showFormatGuide) {
        val sampleCsv = """
            День;Фаджр;Восход;Зухр;Аср;Магриб;Иша
            1;05:45;07:35;12:18;14:25;16:08;17:52
            2;05:47;07:37;12:18;14:25;16:07;17:51
            3;05:49;07:39;12:19;14:24;16:06;17:50
        """.trimIndent()

        AlertDialog(
            onDismissRequest = { showFormatGuide = false },
            title = { Text("Формат файлов расписания") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Вы можете загружать месячные вычисления в CSV или JSON через вкладку «Месяц».",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Пример CSV (разделители ; , или табуляция):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = sampleCsv,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Text(
                        text = "Также поддерживаются даты (2026-11-01 или 01.11.2026) и JSON-массивы с полями day, fajr, sunrise, dhuhr, asr, maghrib, isha.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Пример CSV", sampleCsv))
                    onShowMessage("Пример CSV скопирован в буфер обмена")
                    showFormatGuide = false
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Копировать CSV")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFormatGuide = false }) { Text("Закрыть") }
            }
        )
    }

    showWidgetManualHint?.let { widgetName ->
        AlertDialog(
            onDismissRequest = { showWidgetManualHint = null },
            icon = { Icon(Icons.Filled.AddToHomeScreen, contentDescription = null) },
            title = { Text("Добавление виджета") },
            text = {
                Text(
                    "Ваш лаунчер не поддерживает автоматическое закрепление виджета «$widgetName».\n\n" +
                        "Чтобы добавить его вручную:\n" +
                        "1. Нажмите и удерживайте пустое место на рабочем столе.\n" +
                        "2. Откройте раздел «Виджеты».\n" +
                        "3. Найдите SAFA и перетащите виджет «$widgetName» на экран."
                )
            },
            confirmButton = {
                Button(onClick = { showWidgetManualHint = null }) {
                    Text("Понятно")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun CityPickerDialog(
    currentCity: String,
    onDismiss: () -> Unit,
    onSelect: (CityPreset) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) CityPresets.all
        else CityPresets.all.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.country.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите город") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск города") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    items(filtered, key = { it.name }) { city ->
                        ListItem(
                            headlineContent = { Text(city.name) },
                            supportingContent = { Text("${city.country} • ${city.timeZoneId}") },
                            trailingContent = {
                                if (city.name == currentCity) {
                                    Icon(Icons.Filled.Check, contentDescription = "Выбрано", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            modifier = Modifier
                                .clickable { onSelect(city) }
                                .testTag("city_item_${city.name}")
                        )
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun ManualCoordinatesDialog(
    initialName: String,
    initialLat: Double,
    initialLon: Double,
    initialTz: String,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var latStr by remember { mutableStateOf(initialLat.toString()) }
    var lonStr by remember { mutableStateOf(initialLon.toString()) }
    var tzId by remember { mutableStateOf(initialTz) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Координаты вручную") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название места") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = latStr,
                    onValueChange = { latStr = it },
                    label = { Text("Широта (напр. 55.7558)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lonStr,
                    onValueChange = { lonStr = it },
                    label = { Text("Долгота (напр. 37.6173)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tzId,
                    onValueChange = { tzId = it },
                    label = { Text("Часовой пояс (IANA)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val lat = latStr.replace(',', '.').toDoubleOrNull()
                val lon = lonStr.replace(',', '.').toDoubleOrNull()
                if (lat == null || lon == null || lat !in -89.9..89.9 || lon !in -180.0..180.0) {
                    error = "Проверьте широту (-89..89) и долготу (-180..180)"
                } else {
                    val safeTz = if (TimeZone.getAvailableIDs().contains(tzId.trim())) tzId.trim() else TimeZone.getDefault().id
                    onSave(name.trim(), lat, lon, safeTz)
                }
            }) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun CustomAnglesDialog(
    initialFajr: Double,
    initialIsha: Double,
    onDismiss: () -> Unit,
    onSave: (Double, Double) -> Unit
) {
    var fajrStr by remember { mutableStateOf(initialFajr.toString()) }
    var ishaStr by remember { mutableStateOf(initialIsha.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Пользовательские углы") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fajrStr,
                    onValueChange = { fajrStr = it },
                    label = { Text("Угол Фаджра (градусы)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ishaStr,
                    onValueChange = { ishaStr = it },
                    label = { Text("Угол Иша (градусы)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val f = fajrStr.replace(',', '.').toDoubleOrNull()
                val i = ishaStr.replace(',', '.').toDoubleOrNull()
                if (f == null || i == null || f !in 10.0..24.0 || i !in 10.0..24.0) {
                    error = "Введите углы от 10.0 до 24.0 градусов"
                } else {
                    onSave(f, i)
                }
            }) {
                Text("Применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
