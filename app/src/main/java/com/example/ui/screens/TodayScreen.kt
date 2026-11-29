package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.notifications.PrayerNotificationHelper
import com.example.domain.DailyPrayerTimes
import com.example.domain.PrayerType
import com.example.domain.ScheduleSource
import com.example.domain.formatMinutes
import com.example.ui.MainUiState
import com.example.ui.theme.HeroOverlayBottom
import com.example.ui.theme.HeroOverlayTop
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WarmGoldAccent
import com.example.widget.PinWidgetResult
import com.example.widget.PrayerWidgetUpdater

@Composable
fun TodayScreen(
    state: MainUiState,
    onToggleComparison: (Boolean) -> Unit,
    onTogglePrayerNotification: (PrayerType, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onNavigateToMonth: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingNotificationPrayer by remember { mutableStateOf<PrayerType?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingNotificationPrayer
        pendingNotificationPrayer = null
        if (granted && target != null) {
            onTogglePrayerNotification(target, true)
        } else if (!granted) {
            onShowMessage("Разрешите уведомления в настройках системы, чтобы получать напоминания")
        }
    }

    val today = state.today
    val times = today.todayTimes
    val calculated = today.calculatedComparison
    val nextPrayer = today.nextPrayer

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_card") {
                TodayHeroCard(
                    locationName = state.settings.locationName,
                    gregorianDate = today.gregorianDateLabel,
                    hijriDate = today.hijriDateLabel,
                    methodName = state.settings.calculationMethod.displayName,
                    activeCustomName = if (times?.source == ScheduleSource.CUSTOM_MONTHLY) {
                        today.activeCustomScheduleName
                    } else null,
                    nextPrayer = nextPrayer,
                    onLocationClick = onNavigateToSettings,
                    onSourceClick = onNavigateToMonth
                )
            }

            if (today.hasCustomForCurrentMonth) {
                item(key = "source_switcher") {
                    CustomVsCalculatedBar(
                        customName = today.activeCustomScheduleName ?: "Своё расписание",
                        preferCalculated = state.settings.preferCalculatedPreview,
                        onSelectCustom = { onToggleComparison(false) },
                        onSelectCalculated = { onToggleComparison(true) }
                    )
                }
            }

            if (times != null) {
                items(
                    items = PrayerType.entries,
                    key = { it.name }
                ) { prayerType ->
                    val isNext = nextPrayer?.prayerType == prayerType && !nextPrayer.isTomorrow
                    val timeMin = times.minuteFor(prayerType)
                    val calcMin = calculated?.minuteFor(prayerType)
                    val deltaMin = if (
                        times.source == ScheduleSource.CUSTOM_MONTHLY &&
                        calcMin != null &&
                        calcMin != timeMin
                    ) {
                        timeMin - calcMin
                    } else {
                        null
                    }

                    val isNotificationActive = state.settings.notifications.enabled &&
                        state.settings.notifications.isPrayerEnabled(prayerType)

                    PrayerTimeRowCard(
                        prayerType = prayerType,
                        formattedTime = formatMinutes(timeMin),
                        isNextPrayer = isNext,
                        isCustomSource = times.source == ScheduleSource.CUSTOM_MONTHLY,
                        deltaMinutesVsCalc = deltaMin,
                        remainingLabel = if (isNext) "Через ${nextPrayer?.countdownText}" else null,
                        isNotificationEnabled = isNotificationActive,
                        onToggleNotification = {
                            if (isNotificationActive) {
                                onTogglePrayerNotification(prayerType, false)
                            } else {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !PrayerNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    pendingNotificationPrayer = prayerType
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onTogglePrayerNotification(prayerType, true)
                                }
                            }
                        }
                    )
                }
            }

            if (!today.hasCustomForCurrentMonth) {
                item(key = "upload_prompt") {
                    UploadMonthlyCalloutCard(onClick = onNavigateToMonth)
                }
            }

            item(key = "pin_prayer_widget") {
                OutlinedButton(
                    onClick = {
                        val res = PrayerWidgetUpdater.requestPinNextPrayerWidget(context)
                        if (res == PinWidgetResult.LAUNCHED) {
                            onShowMessage("Запрос на добавление виджета времени отправлен")
                        } else {
                            onShowMessage("Удерживайте пустое место на экране и выберите виджет Safa+")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("today_pin_widget_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Widgets,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Добавить виджет времени молитвы на экран")
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TodayHeroCard(
    locationName: String,
    gregorianDate: String,
    hijriDate: String,
    methodName: String,
    activeCustomName: String?,
    nextPrayer: com.example.ui.NextPrayerCountdown?,
    onLocationClick: () -> Unit,
    onSourceClick: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = nextPrayer?.progressFraction ?: 0f,
        animationSpec = spring(),
        label = "prayer_progress"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_sanctuary),
                contentDescription = "Иллюстрация арки михраба на закате",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                HeroOverlayTop.copy(alpha = 0.78f),
                                HeroOverlayBottom.copy(alpha = 0.88f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top row: Location pill & Source badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onLocationClick)
                            .testTag("today_location_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Местоположение",
                                tint = WarmGoldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = locationName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = if (activeCustomName != null) {
                            WarmGoldAccent.copy(alpha = 0.24f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (activeCustomName != null) WarmGoldAccent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onSourceClick)
                            .testTag("today_source_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (activeCustomName != null) Icons.Outlined.TableChart else Icons.Outlined.AutoAwesome,
                                contentDescription = "Источник расписания",
                                tint = if (activeCustomName != null) WarmGoldAccent else Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (activeCustomName != null) "Своё расписание" else "Авто-расчёт",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                // Dates
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = gregorianDate,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.95f)
                    )
                    Text(
                        text = hijriDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmGoldAccent.copy(alpha = 0.95f)
                    )
                }

                // Next prayer countdown
                if (nextPrayer != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (nextPrayer.isTomorrow) {
                                "Следующая молитва завтра • ${nextPrayer.prayerType.russianName} (${nextPrayer.formattedTargetTime})"
                            } else {
                                "До молитвы ${nextPrayer.prayerType.russianName} (${nextPrayer.formattedTargetTime})"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )

                        Text(
                            text = nextPrayer.countdownText,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 38.sp,
                            letterSpacing = 1.sp,
                            color = Color.White
                        )

                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            color = WarmGoldAccent,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                }

                // Active schedule / method caption
                Text(
                    text = if (activeCustomName != null) {
                        "Активна таблица: $activeCustomName"
                    } else {
                        "Метод: $methodName"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CustomVsCalculatedBar(
    customName: String,
    preferCalculated: Boolean,
    onSelectCustom: () -> Unit,
    onSelectCalculated: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !preferCalculated,
                onClick = onSelectCustom,
                label = {
                    Text(
                        text = customName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chip_use_custom_today")
            )
            FilterChip(
                selected = preferCalculated,
                onClick = onSelectCalculated,
                label = { Text("Расчёт") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("chip_use_calculated_today")
            )
        }
    }
}

@Composable
private fun PrayerTimeRowCard(
    prayerType: PrayerType,
    formattedTime: String,
    isNextPrayer: Boolean,
    isCustomSource: Boolean,
    deltaMinutesVsCalc: Int?,
    remainingLabel: String?,
    isNotificationEnabled: Boolean,
    onToggleNotification: () -> Unit
) {
    val containerColor = if (isNextPrayer) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val border = if (isNextPrayer) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prayer_card_${prayerType.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isNextPrayer) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = prayerIcon(prayerType),
                            contentDescription = prayerType.russianName,
                            tint = if (isNextPrayer) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = prayerType.russianName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isNextPrayer) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = prayerType.arabicName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = remainingLabel != null || deltaMinutesVsCalc != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (remainingLabel != null) {
                                Text(
                                    text = remainingLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (deltaMinutesVsCalc != null) {
                                val sign = if (deltaMinutesVsCalc > 0) "+" else ""
                                Text(
                                    text = "$sign$deltaMinutesVsCalc мин от расчёта",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formattedTime,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (isNextPrayer) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 21.sp,
                        color = if (isNextPrayer) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (isCustomSource) {
                        Text(
                            text = "своё",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                IconButton(
                    onClick = onToggleNotification,
                    modifier = Modifier.testTag("prayer_bell_${prayerType.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (isNotificationEnabled) {
                            Icons.Filled.NotificationsActive
                        } else {
                            Icons.Outlined.NotificationsOff
                        },
                        contentDescription = if (isNotificationEnabled) {
                            "Отключить уведомление для ${prayerType.russianName}"
                        } else {
                            "Включить уведомление для ${prayerType.russianName}"
                        },
                        tint = if (isNotificationEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UploadMonthlyCalloutCard(onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("today_upload_callout_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = "Загрузить расписание на месяц",
                        tint = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Свои вычисления на месяц",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Загрузите CSV/JSON таблицу вашей мечети или создайте расписание на месяц вручную.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Перейти к загрузке",
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

private fun prayerIcon(type: PrayerType): ImageVector = when (type) {
    PrayerType.FAJR -> Icons.Filled.WbTwilight
    PrayerType.SUNRISE -> Icons.Filled.BrightnessLow
    PrayerType.DHUHR -> Icons.Filled.BrightnessHigh
    PrayerType.ASR -> Icons.Filled.BrightnessMedium
    PrayerType.MAGHRIB -> Icons.Filled.Schedule
    PrayerType.ISHA -> Icons.Filled.NightsStay
}
