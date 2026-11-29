package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CustomMonthWithDays
import com.example.domain.DailyPrayerTimes
import com.example.domain.ScheduleSource
import com.example.domain.formatMinutes
import com.example.domain.russianMonthName
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Calendar

@Composable
fun MonthScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onOpenVkSync: () -> Unit,
    onOpenVkInBrowser: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onDismissPhotoError: () -> Unit,
    onPickFile: () -> Unit,
    onImportPastedText: (rawText: String, title: String) -> Unit,
    onCreateFromCalc: (title: String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onDeactivateCustom: () -> Unit,
    onActivateSchedule: (CustomMonthWithDays) -> Unit,
    onRenameSchedule: (Long, String) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    onEditDay: (DailyPrayerTimes) -> Unit,
    sampleCsvProvider: () -> String,
    modifier: Modifier = Modifier
) {
    val monthState = state.month
    var showUploadSheet by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var showCreateCopyDialog by remember { mutableStateOf(false) }
    var showSavedSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Month Navigator Header
            MonthHeaderBar(
                year = monthState.year,
                month = monthState.month,
                isCurrentMonth = monthState.currentDayOfMonth > 0,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onJumpToday = onJumpToCurrentMonth
            )

            // Active Source Banner
            ActiveMonthSourceCard(
                activeSchedule = monthState.activeSchedule,
                methodName = state.settings.calculationMethod.displayName,
                preferCalcPreview = state.settings.preferCalculatedPreview,
                onDeactivate = onDeactivateCustom,
                onOpenSaved = { showSavedSheet = true }
            )

            // Action Buttons Rows
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showUploadSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Загрузить месяц", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    FilledTonalButton(
                        onClick = { showSavedSheet = true },
                        modifier = Modifier.testTag("saved_schedules_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Мои (${monthState.allSavedSchedules.size})", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        enabled = !state.isExtractingPhoto && state.vkSyncProgressMessage == null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_photo_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("По фото", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = onOpenVkSync,
                        enabled = !state.isExtractingPhoto && state.vkSyncProgressMessage == null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_vk_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Из ВК (мечеть)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            state.photoExtractionError?.let { errorMsg ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_extraction_error_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (errorMsg.contains("vk", ignoreCase = true) ||
                                errorMsg.contains("ВКонтакте", ignoreCase = true)
                            ) {
                                TextButton(onClick = { onOpenVkInBrowser(state.vkTargetUrl) }) {
                                    Text("Открыть ВК")
                                }
                            }
                            TextButton(onClick = onDismissPhotoError) {
                                Text("Скрыть")
                            }
                        }
                    }
                }
            }

            // Monthly Timetable Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val tableWidth = maxOf(maxWidth, 390.dp)
                    val hScroll = rememberScrollState()

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(hScroll)
                    ) {
                        // Sticky Header
                        Row(
                            modifier = Modifier
                                .width(tableWidth)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeaderCell("День", Modifier.width(42.dp), TextAlign.Start)
                            HeaderCell("Фаджр", Modifier.weight(1f))
                            HeaderCell("Восх", Modifier.weight(1f))
                            HeaderCell("Зухр", Modifier.weight(1f))
                            HeaderCell("Аср", Modifier.weight(1f))
                            HeaderCell("Магр", Modifier.weight(1f))
                            HeaderCell("Иша", Modifier.weight(1f))
                        }
                        HorizontalDivider()

                        LazyColumn(
                            modifier = Modifier
                                .width(tableWidth)
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(
                                items = monthState.days,
                                key = { "${it.year}-${it.month}-${it.day}" }
                            ) { dayTimes ->
                                val isToday = dayTimes.day == monthState.currentDayOfMonth
                                val isFriday = isFridayDate(dayTimes.year, dayTimes.month, dayTimes.day)
                                MonthDayRow(
                                    dayTimes = dayTimes,
                                    isToday = isToday,
                                    isFriday = isFriday,
                                    onClick = { onEditDay(dayTimes) }
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Нажмите на любую строку дня, чтобы отредактировать время вручную",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
            )
        }
    }

    if (showUploadSheet) {
        UploadOptionsBottomSheet(
            year = monthState.year,
            month = monthState.month,
            onDismiss = { showUploadSheet = false },
            onSyncVk = onOpenVkSync,
            onPickPhoto = onPickPhoto,
            onTakePhoto = onTakePhoto,
            onPickFile = onPickFile,
            onPasteText = { showPasteDialog = true },
            onCreateFromCalc = { showCreateCopyDialog = true },
            onExportCsv = onExportCsv,
            onExportJson = onExportJson
        )
    }

    if (showPasteDialog) {
        PasteScheduleDialog(
            year = monthState.year,
            month = monthState.month,
            sampleCsvProvider = sampleCsvProvider,
            onDismiss = { showPasteDialog = false },
            onParse = { rawText, title ->
                showPasteDialog = false
                onImportPastedText(rawText, title)
            }
        )
    }

    if (showCreateCopyDialog) {
        CreateCopyDialog(
            year = monthState.year,
            month = monthState.month,
            onDismiss = { showCreateCopyDialog = false },
            onCreate = { title ->
                showCreateCopyDialog = false
                onCreateFromCalc(title)
            }
        )
    }

    if (showSavedSheet) {
        SavedSchedulesBottomSheet(
            schedules = monthState.allSavedSchedules,
            onDismiss = { showSavedSheet = false },
            onActivate = onActivateSchedule,
            onRename = onRenameSchedule,
            onDelete = onDeleteSchedule
        )
    }
}

@Composable
private fun MonthHeaderBar(
    year: Int,
    month: Int,
    isCurrentMonth: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToday: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.testTag("month_prev_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Предыдущий месяц"
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${russianMonthName(month)} $year",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isCurrentMonth) {
                    IconButton(
                        onClick = onJumpToday,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Today,
                            contentDescription = "Вернуться к текущему месяцу",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("month_next_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Следующий месяц"
                )
            }
        }
    }
}

@Composable
private fun ActiveMonthSourceCard(
    activeSchedule: CustomMonthWithDays?,
    methodName: String,
    preferCalcPreview: Boolean,
    onDeactivate: () -> Unit,
    onOpenSaved: () -> Unit
) {
    val isCustomActive = activeSchedule != null && !preferCalcPreview
    Surface(
        color = if (isCustomActive) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = MaterialTheme.shapes.medium,
        border = if (isCustomActive) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
        } else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isCustomActive) Icons.Outlined.TableChart else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (isCustomActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = if (isCustomActive) {
                            activeSchedule!!.month.name
                        } else {
                            "Астрономический расчёт"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isCustomActive) {
                            "Загружено дней: ${activeSchedule!!.days.size} • Формат: ${activeSchedule.month.sourceFormat}"
                        } else {
                            "Метод: $methodName"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isCustomActive) {
                TextButton(
                    onClick = onDeactivate,
                    modifier = Modifier.testTag("deactivate_custom_month_button")
                ) {
                    Text("Сбросить")
                }
            } else {
                OutlinedButton(
                    onClick = onOpenSaved,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("Архив", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Center
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = modifier
    )
}

@Composable
private fun MonthDayRow(
    dayTimes: DailyPrayerTimes,
    isToday: Boolean,
    isFriday: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        isFriday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("month_day_row_${dayTimes.day}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.width(42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = dayTimes.day.toString(),
                fontFamily = JetBrainsMonoFamily,
                fontWeight = if (isToday || isFriday) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            if (dayTimes.source == ScheduleSource.CUSTOM_MONTHLY) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondary)
                )
            }
        }

        TimeCell(formatMinutes(dayTimes.fajrMin), isToday, Modifier.weight(1f))
        TimeCell(formatMinutes(dayTimes.sunriseMin), isToday, Modifier.weight(1f), muted = true)
        TimeCell(formatMinutes(dayTimes.dhuhrMin), isToday, Modifier.weight(1f))
        TimeCell(formatMinutes(dayTimes.asrMin), isToday, Modifier.weight(1f))
        TimeCell(formatMinutes(dayTimes.maghribMin), isToday, Modifier.weight(1f))
        TimeCell(formatMinutes(dayTimes.ishaMin), isToday, Modifier.weight(1f))
    }
}

@Composable
private fun TimeCell(
    text: String,
    isToday: Boolean,
    modifier: Modifier = Modifier,
    muted: Boolean = false
) {
    Text(
        text = text,
        fontFamily = JetBrainsMonoFamily,
        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        color = when {
            isToday -> MaterialTheme.colorScheme.onPrimaryContainer
            muted -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier
    )
}

private fun isFridayDate(year: Int, month: Int, day: Int): Boolean {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day)
    }
    return cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
}
