package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CustomMonthWithDays
import com.example.data.vk.VkPostPhotoCandidate
import com.example.data.vk.VkScheduleFetcher
import com.example.domain.CustomDayEntry
import com.example.domain.DailyPrayerTimes
import com.example.domain.ParsedMonthDraft
import com.example.domain.PrayerType
import com.example.domain.formatMinutes
import com.example.domain.parseTimeToMinutes
import com.example.domain.russianMonthName
import com.example.ui.VkRecognizedSchedule
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadOptionsBottomSheet(
    year: Int,
    month: Int,
    onDismiss: () -> Unit,
    onSyncVk: () -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFile: () -> Unit,
    onPasteText: () -> Unit,
    onCreateFromCalc: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Загрузить вычисления на месяц",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "${russianMonthName(month)} $year — выберите способ добавления или подготовки CSV/JSON",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            ListItem(
                headlineContent = { Text("Со стены ВКонтакте (mechetlangepas)") },
                supportingContent = { Text("Подтянуть записи со стены мечети, выбрать только фото времени молитв и создать таблицу") },
                leadingContent = {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onSyncVk()
                    }
                    .testTag("sheet_option_vk_sync")
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Распознать по фото (галерея)") },
                supportingContent = { Text("Загрузить фото расписания и автоматически перевести в таблицу, CSV или JSON") },
                leadingContent = {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onPickPhoto()
                    }
                    .testTag("sheet_option_photo_gallery")
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Сфотографировать расписание") },
                supportingContent = { Text("Снять бумажную таблицу камерой и распознать времена молитв") },
                leadingContent = {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onTakePhoto()
                    }
                    .testTag("sheet_option_photo_camera")
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Выбрать файл (CSV или JSON)") },
                supportingContent = { Text("Импорт готовой таблицы из памяти телефона или Загрузок") },
                leadingContent = {
                    Icon(Icons.Filled.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onPickFile()
                    }
                    .testTag("sheet_option_pick_file")
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Вставить текст / таблицу") },
                supportingContent = { Text("Удобно, если расписание скопировано из мессенджера или сайта") },
                leadingContent = {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onPasteText()
                    }
                    .testTag("sheet_option_paste_text")
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Создать на основе астрорасчёта") },
                supportingContent = { Text("Скопировать расчётные значения месяца и поправить нужные дни вручную") },
                leadingContent = {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onCreateFromCalc()
                    }
                    .testTag("sheet_option_create_from_calc")
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Скачать шаблон / экспорт в CSV") },
                supportingContent = { Text("Сохранить таблицу на устройство для редактирования в Excel") },
                leadingContent = {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onExportCsv()
                    }
                    .testTag("sheet_option_export_csv")
            )

            ListItem(
                headlineContent = { Text("Экспортировать в JSON") },
                supportingContent = { Text("Сохранить расписание в структурированном формате JSON") },
                leadingContent = {
                    Icon(Icons.Filled.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onExportJson()
                    }
                    .testTag("sheet_option_export_json")
            )
        }
    }
}

@Composable
fun PasteScheduleDialog(
    year: Int,
    month: Int,
    sampleCsvProvider: () -> String,
    onDismiss: () -> Unit,
    onParse: (rawText: String, title: String) -> Unit
) {
    var title by remember { mutableStateOf("Мечеть (${russianMonthName(month)} $year)") }
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Вставить расписание") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название расписания") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_title_input")
                )

                Text(
                    text = "Поддерживается CSV (разделители ; , или пробел) и JSON. Порядок: День, Фаджр, Восход, Зухр, Аср, Магриб, Иша.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = { text = sampleCsvProvider() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_fill_sample_button")
                ) {
                    Text("Заполнить примером на ${russianMonthName(month)}")
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Текст таблицы CSV или JSON") },
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_content_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onParse(text, title) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("paste_parse_button")
            ) {
                Text("Проверить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun ImportPreviewDialog(
    draft: ParsedMonthDraft,
    onDismiss: () -> Unit,
    onConfirm: (name: String, year: Int, month: Int) -> Unit,
    onExportDraftCsv: ((name: String, year: Int, month: Int) -> Unit)? = null,
    onExportDraftJson: ((name: String, year: Int, month: Int) -> Unit)? = null
) {
    var name by remember(draft) { mutableStateOf(draft.suggestedName) }
    var targetYear by remember(draft) { mutableIntStateOf(draft.year) }
    var targetMonth by remember(draft) { mutableIntStateOf(draft.month) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Проверка расписания (${draft.sourceFormat})") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_name_input")
                )

                // Month & Year picker row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${russianMonthName(targetMonth)} $targetYear",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row {
                        IconButton(onClick = {
                            if (targetMonth == 1) {
                                targetMonth = 12
                                targetYear -= 1
                            } else {
                                targetMonth -= 1
                            }
                        }) {
                            Icon(Icons.Filled.Remove, contentDescription = "Предыдущий месяц")
                        }
                        IconButton(onClick = {
                            if (targetMonth == 12) {
                                targetMonth = 1
                                targetYear += 1
                            } else {
                                targetMonth += 1
                            }
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = "Следующий месяц")
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Распознано дней: ${draft.days.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (draft.warnings.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = draft.warnings.take(3).joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(draft.days, key = { it.dayOfMonth }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${entry.dayOfMonth} число",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(64.dp)
                            )
                            Text(
                                text = "${formatMinutes(entry.fajrMin)}  ${formatMinutes(entry.dhuhrMin)}  ${formatMinutes(entry.asrMin)}  ${formatMinutes(entry.maghribMin)}  ${formatMinutes(entry.ishaMin)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }

                if (onExportDraftCsv != null || onExportDraftJson != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onExportDraftCsv != null) {
                            OutlinedButton(
                                onClick = { onExportDraftCsv(name, targetYear, targetMonth) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("draft_export_csv_button")
                            ) {
                                Text("В файл CSV", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (onExportDraftJson != null) {
                            OutlinedButton(
                                onClick = { onExportDraftJson(name, targetYear, targetMonth) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("draft_export_json_button")
                            ) {
                                Text("В файл JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, targetYear, targetMonth) },
                modifier = Modifier.testTag("confirm_import_button")
            ) {
                Text("Сохранить и применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun PhotoExtractionProgressDialog() {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Распознавание фото") },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
                Text(
                    text = "Считываем таблицу молитв и подготавливаем данные для расписания и CSV/JSON…",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
fun VkSyncDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onStartSync: (String) -> Unit,
    onOpenInAppBrowser: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit
) {
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Public, contentDescription = null) },
        title = { Text("Загрузка со стены ВКонтакте") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Приложение загрузит последние записи со стены сообщества, отберёт только фото с расписанием молитв и преобразует таблицу в расписание.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Ссылка на стену ВК") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vk_url_input")
                )
                OutlinedButton(
                    onClick = { onOpenInAppBrowser(url) },
                    enabled = url.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vk_open_in_app_browser_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Открыть стену в приложении")
                }
                TextButton(
                    onClick = { onOpenInBrowser(url) },
                    modifier = Modifier.testTag("vk_open_browser_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Открыть во внешнем браузере")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStartSync(url) },
                enabled = url.isNotBlank(),
                modifier = Modifier.testTag("vk_start_sync_button")
            ) {
                Text("Загрузить со стены")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VkWebBrowserDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onScanPagePhotos: (List<VkPostPhotoCandidate>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val startUrl = remember(initialUrl) { VkScheduleFetcher.normalizeVkUrl(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isScanning by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Стена ВКонтакте",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Обновить")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Закрыть")
                    }
                }

                HorizontalDivider()

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        factory = { ctx ->
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            WebView(ctx).apply {
                                cm.setAcceptThirdPartyCookies(this, true)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    loadsImagesAutomatically = true
                                    blockNetworkImage = false
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    userAgentString =
                                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                                }
                                webViewClient = WebViewClient()
                                loadUrl(startUrl)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Прокрутите ленту до нужного поста с расписанием (при необходимости войдите) и нажмите кнопку ниже.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val view = webViewRef ?: return@Button
                            if (isScanning) return@Button
                            isScanning = true
                            scope.launch {
                                val candidates = VkScheduleFetcher.extractCandidatesFromLiveWebView(view)
                                val currentUrl = view.url ?: startUrl
                                isScanning = false
                                onScanPagePhotos(candidates, currentUrl)
                            }
                        },
                        enabled = !isScanning && webViewRef != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vk_webview_scan_button")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ищем фото…")
                        } else {
                            Text("Считать фото со стены")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VkSyncProgressDialog(message: String) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Синхронизация с ВКонтакте") },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
fun VkFoundSchedulesDialog(
    items: List<VkRecognizedSchedule>,
    onSelect: (VkRecognizedSchedule) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Найдено расписаний: ${items.size}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Выбраны только фотографии со временем молитв. Нажмите на нужное расписание, чтобы открыть проверку или сохранить в CSV/JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.candidate.imageUrl }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item) }
                                .testTag("vk_found_schedule_${item.candidate.postId}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = item.draft.suggestedName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${russianMonthName(item.draft.month)} ${item.draft.year} • ${item.draft.days.size} дн." +
                                        if (item.candidate.postDate.isNotBlank()) " • ${item.candidate.postDate}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (item.candidate.postText.isNotBlank()) {
                                    Text(
                                        text = item.candidate.postText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
fun CreateCopyDialog(
    year: Int,
    month: Int,
    onDismiss: () -> Unit,
    onCreate: (title: String) -> Unit
) {
    var title by remember { mutableStateOf("Свой расчёт (${russianMonthName(month)} $year)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Создать редактируемый месяц") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Мы скопируем текущие расчётные времена на ${russianMonthName(month)} $year, чтобы вы могли изменить любой день вручную.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название расписания") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title) }) {
                Text("Создать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun DayEditDialog(
    day: DailyPrayerTimes,
    onDismiss: () -> Unit,
    onSave: (CustomDayEntry) -> Unit
) {
    var fajrStr by remember(day) { mutableStateOf(formatMinutes(day.fajrMin)) }
    var sunriseStr by remember(day) { mutableStateOf(formatMinutes(day.sunriseMin)) }
    var dhuhrStr by remember(day) { mutableStateOf(formatMinutes(day.dhuhrMin)) }
    var asrStr by remember(day) { mutableStateOf(formatMinutes(day.asrMin)) }
    var maghribStr by remember(day) { mutableStateOf(formatMinutes(day.maghribMin)) }
    var ishaStr by remember(day) { mutableStateOf(formatMinutes(day.ishaMin)) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Редактирование: ${day.day} ${russianMonthName(day.month).lowercase()} ${day.year}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeEditField(PrayerType.FAJR.russianName, fajrStr) { fajrStr = it }
                TimeEditField(PrayerType.SUNRISE.russianName, sunriseStr) { sunriseStr = it }
                TimeEditField(PrayerType.DHUHR.russianName, dhuhrStr) { dhuhrStr = it }
                TimeEditField(PrayerType.ASR.russianName, asrStr) { asrStr = it }
                TimeEditField(PrayerType.MAGHRIB.russianName, maghribStr) { maghribStr = it }
                TimeEditField(PrayerType.ISHA.russianName, ishaStr) { ishaStr = it }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val f = parseTimeToMinutes(fajrStr)
                    val s = parseTimeToMinutes(sunriseStr)
                    val d = parseTimeToMinutes(dhuhrStr)
                    val a = parseTimeToMinutes(asrStr)
                    val m = parseTimeToMinutes(maghribStr)
                    val i = parseTimeToMinutes(ishaStr)
                    if (f == null || s == null || d == null || a == null || m == null || i == null) {
                        validationError = "Введите время в формате ЧЧ:ММ (например, 05:14)"
                    } else {
                        onSave(CustomDayEntry(day.day, f, s, d, a, m, i))
                    }
                },
                modifier = Modifier.testTag("day_edit_save_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun TimeEditField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = {
            parseTimeToMinutes(value)?.let { min ->
                onValueChange(formatMinutes(min - 1))
            }
        }) {
            Icon(Icons.Filled.Remove, contentDescription = "-1 минута для $label")
        }
        IconButton(onClick = {
            parseTimeToMinutes(value)?.let { min ->
                onValueChange(formatMinutes(min + 1))
            }
        }) {
            Icon(Icons.Filled.Add, contentDescription = "+1 минута для $label")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedSchedulesBottomSheet(
    schedules: List<CustomMonthWithDays>,
    onDismiss: () -> Unit,
    onActivate: (CustomMonthWithDays) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit
) {
    var renamingTarget by remember { mutableStateOf<CustomMonthWithDays?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Загруженные расписания (${schedules.size})",
                style = MaterialTheme.typography.titleLarge
            )

            if (schedules.isEmpty()) {
                Text(
                    text = "Вы ещё не загрузили ни одного расписания на месяц. Нажмите «Загрузить месяц», чтобы добавить CSV/JSON файл или создать таблицу.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(schedules, key = { it.month.id }) { item ->
                        val active = item.month.isActive
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (active) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            ),
                            border = if (active) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (active) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Активно",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = item.month.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${russianMonthName(item.month.month)} ${item.month.year} • ${item.days.size} дн. • ${item.month.sourceFormat}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!active) {
                                        FilledTonalButton(
                                            onClick = {
                                                onActivate(item)
                                                onDismiss()
                                            }
                                        ) {
                                            Text("Выбрать")
                                        }
                                    }
                                    IconButton(onClick = { renamingTarget = item }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Переименовать")
                                    }
                                    IconButton(onClick = { onDelete(item.month.id) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Удалить",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.month.name) }
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            title = { Text("Переименовать") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRename(target.month.id, newName)
                    renamingTarget = null
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}
