package com.example.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.vk.VkScheduleFetcher
import com.example.ui.MainViewModel
import com.example.ui.screens.AdhkarScreen
import com.example.ui.screens.Compass3DScreen
import com.example.ui.screens.DayEditDialog
import com.example.ui.screens.ImportPreviewDialog
import com.example.ui.screens.MonthScreen
import com.example.ui.screens.PhotoExtractionProgressDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.VkFoundSchedulesDialog
import com.example.ui.screens.VkSyncDialog
import com.example.ui.screens.VkSyncProgressDialog
import com.example.ui.screens.VkWebBrowserDialog
import com.example.ui.theme.MihrabTheme
import java.io.File
import java.util.Locale

const val ROUTE_TODAY = "today"
const val ROUTE_MONTH = "month"
const val ROUTE_ADHKAR = "adhkar"
const val ROUTE_COMPASS = "compass"
const val ROUTE_SETTINGS = "settings"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val appTabs = listOf(
    NavTab(
        route = ROUTE_ADHKAR,
        label = "Азкары",
        selectedIcon = Icons.Filled.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories,
        testTag = "nav_tab_adhkar"
    ),
    NavTab(
        route = ROUTE_MONTH,
        label = "Месяц",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_tab_month"
    ),
    NavTab(
        route = ROUTE_TODAY,
        label = "Сегодня",
        selectedIcon = Icons.Filled.Schedule,
        unselectedIcon = Icons.Outlined.Schedule,
        testTag = "nav_tab_today"
    ),
    NavTab(
        route = ROUTE_COMPASS,
        label = "Компас",
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_tab_compass"
    ),
    NavTab(
        route = ROUTE_SETTINGS,
        label = "Опции",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MihrabApp(
    viewModel: MainViewModel,
    requestedRoute: String? = null,
    onRequestedRouteHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TODAY
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDraftExportMeta by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var showVkSyncDialog by remember { mutableStateOf(false) }
    var vkInAppBrowserUrl by remember { mutableStateOf<String?>(null) }

    fun openUrlInBrowser(rawUrl: String) {
        val normalized = VkScheduleFetcher.normalizeVkUrl(rawUrl)
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
        }.onFailure {
            viewModel.emitMessage("Не удалось открыть браузер")
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(requestedRoute) {
        if (!requestedRoute.isNullOrBlank()) {
            val target = when (requestedRoute) {
                ROUTE_MONTH, ROUTE_ADHKAR, ROUTE_COMPASS, ROUTE_SETTINGS, ROUTE_TODAY -> requestedRoute
                else -> ROUTE_TODAY
            }
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onRequestedRouteHandled()
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importFromUri(it) }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importFromPhotoUri(it) }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.importFromPhotoUri(uri)
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportMonthToUri(it, asJson = false) }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportMonthToUri(it, asJson = true) }
    }

    val exportDraftCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val meta = pendingDraftExportMeta
        pendingDraftExportMeta = null
        if (uri != null && meta != null) {
            viewModel.exportPendingDraftToUri(uri, asJson = false, meta.first, meta.second, meta.third)
        }
    }

    val exportDraftJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val meta = pendingDraftExportMeta
        pendingDraftExportMeta = null
        if (uri != null && meta != null) {
            viewModel.exportPendingDraftToUri(uri, asJson = true, meta.first, meta.second, meta.third)
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    MihrabTheme(themeMode = state.settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                topBar = {
                    val titleText = when (currentRoute) {
                        ROUTE_MONTH -> "Расписание на месяц"
                        ROUTE_ADHKAR -> "Утренние и вечерние азкары"
                        ROUTE_COMPASS -> "Компас Киблы 3D"
                        ROUTE_SETTINGS -> "Настройки"
                        else -> "SAFA"
                    }
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = titleText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = if (currentRoute == ROUTE_TODAY) {
                                    MaterialTheme.typography.headlineLarge
                                } else {
                                    MaterialTheme.typography.titleLarge
                                }
                            )
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            appTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val isCenterToday = tab.route == ROUTE_TODAY
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        if (isCenterToday) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                                },
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label,
                                                        tint = if (selected) {
                                                            MaterialTheme.colorScheme.onPrimary
                                                        } else {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        },
                                                        modifier = Modifier.size(25.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = if (isCenterToday) 12.sp else 11.sp,
                                            fontWeight = if (isCenterToday || selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                },
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            appTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val isCenterToday = tab.route == ROUTE_TODAY
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        if (isCenterToday) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label,
                                                        tint = if (selected) {
                                                            MaterialTheme.colorScheme.onPrimary
                                                        } else {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        },
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontWeight = if (isCenterToday || selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_TODAY
                        ) {
                            composable(ROUTE_TODAY) {
                                TodayScreen(
                                    state = state
                                )
                            }
                            composable(ROUTE_MONTH) {
                                MonthScreen(
                                    state = state,
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                    onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                                    onOpenVkSync = { showVkSyncDialog = true },
                                    onOpenVkInBrowser = { url -> vkInAppBrowserUrl = url },
                                    onPickPhoto = {
                                        pickPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onTakePhoto = {
                                        val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
                                        val file = File(dir, "schedule_${System.currentTimeMillis()}.jpg")
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        pendingCameraUri = uri
                                        takePhotoLauncher.launch(uri)
                                    },
                                    onDismissPhotoError = viewModel::dismissPhotoError,
                                    onPickFile = {
                                        openFileLauncher.launch(
                                            arrayOf(
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "application/json",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    onImportPastedText = viewModel::importFromPastedText,
                                    onCreateFromCalc = viewModel::createEditableMonthFromCalculation,
                                    onExportCsv = {
                                        val fileName = String.format(
                                            Locale.US,
                                            "namaz_%04d_%02d.csv",
                                            state.month.year,
                                            state.month.month
                                        )
                                        exportCsvLauncher.launch(fileName)
                                    },
                                    onExportJson = {
                                        val fileName = String.format(
                                            Locale.US,
                                            "namaz_%04d_%02d.json",
                                            state.month.year,
                                            state.month.month
                                        )
                                        exportJsonLauncher.launch(fileName)
                                    },
                                    onDeactivateCustom = viewModel::deactivateCurrentMonthSchedule,
                                    onActivateSchedule = viewModel::activateSchedule,
                                    onRenameSchedule = viewModel::renameSchedule,
                                    onDeleteSchedule = viewModel::deleteSchedule,
                                    onEditDay = viewModel::startEditingDay,
                                    sampleCsvProvider = viewModel::buildSampleCsvForCurrentMonth
                                )
                            }
                            composable(ROUTE_ADHKAR) {
                                AdhkarScreen(
                                    state = state,
                                    onToggleDisplay = viewModel::updateAdhkarDisplay,
                                    onIncrementDhikr = viewModel::incrementDhikrCount,
                                    onResetDhikr = viewModel::resetDhikrCount,
                                    onResetPeriod = viewModel::resetAllAdhkarForPeriod
                                )
                            }
                            composable(ROUTE_COMPASS) {
                                Compass3DScreen(
                                    state = state
                                )
                            }
                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    state = state,
                                    onDetectLocation = viewModel::detectCoarseLocation,
                                    onSelectCity = viewModel::selectCityPreset,
                                    onUpdateManualLocation = viewModel::updateManualLocation,
                                    onUpdateMethod = viewModel::updateCalculationMethod,
                                    onUpdateCustomAngles = viewModel::updateCustomAngles,
                                    onUpdateAsrMethod = viewModel::updateAsrMethod,
                                    onUpdateHighLatRule = viewModel::updateHighLatitudeRule,
                                    onUpdateOffset = viewModel::updateOffset,
                                    onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                                    onSetNotificationLeadMinutes = viewModel::setNotificationLeadMinutes,
                                    onSetNotificationSoundMode = viewModel::setNotificationSoundMode,
                                    onImportCustomNotificationSound = viewModel::importCustomNotificationSound,
                                    onPreviewNotificationSound = viewModel::previewNotificationSound,
                                    onTogglePrayerNotification = viewModel::togglePrayerNotification,
                                    onSendTestNotification = viewModel::sendTestNotification,
                                    onUpdateTheme = viewModel::updateThemeMode,
                                    onSetWidgetScalePercent = viewModel::updateWidgetScalePercent,
                                    onSetWidgetShowPrayerStrip = viewModel::updateWidgetShowPrayerStrip,
                                    onToggleComparison = viewModel::togglePreferCalculatedPreview,
                                    onNavigateToMonth = { navigateToTab(ROUTE_MONTH) },
                                    onShowMessage = viewModel::emitMessage
                                )
                            }
                        }
                    }
                }
            }

            if (state.isExtractingPhoto) {
                PhotoExtractionProgressDialog()
            }

            state.vkSyncProgressMessage?.let { progressMsg ->
                VkSyncProgressDialog(message = progressMsg)
            }

            if (showVkSyncDialog) {
                VkSyncDialog(
                    initialUrl = state.vkTargetUrl,
                    onDismiss = { showVkSyncDialog = false },
                    onStartSync = { url ->
                        showVkSyncDialog = false
                        viewModel.syncFromVkCommunity(url)
                    },
                    onOpenInAppBrowser = { url ->
                        showVkSyncDialog = false
                        vkInAppBrowserUrl = url
                    },
                    onOpenInBrowser = { url ->
                        openUrlInBrowser(url)
                    }
                )
            }

            vkInAppBrowserUrl?.let { targetUrl ->
                VkWebBrowserDialog(
                    initialUrl = targetUrl,
                    onDismiss = { vkInAppBrowserUrl = null },
                    onScanPagePhotos = { candidates, currentUrl ->
                        vkInAppBrowserUrl = null
                        viewModel.syncFromVkCandidates(candidates, currentUrl)
                    }
                )
            }

            if (state.vkFoundSchedules.isNotEmpty()) {
                VkFoundSchedulesDialog(
                    items = state.vkFoundSchedules,
                    onSelect = viewModel::selectVkSchedule,
                    onDismiss = viewModel::dismissVkFoundSchedules
                )
            }

            state.pendingImportDraft?.let { draft ->
                ImportPreviewDialog(
                    draft = draft,
                    onDismiss = viewModel::dismissImportDraft,
                    onConfirm = viewModel::confirmImportDraft,
                    onExportDraftCsv = { name, year, month ->
                        pendingDraftExportMeta = Triple(name, year, month)
                        val fileName = String.format(Locale.US, "namaz_%04d_%02d.csv", year, month)
                        exportDraftCsvLauncher.launch(fileName)
                    },
                    onExportDraftJson = { name, year, month ->
                        pendingDraftExportMeta = Triple(name, year, month)
                        val fileName = String.format(Locale.US, "namaz_%04d_%02d.json", year, month)
                        exportDraftJsonLauncher.launch(fileName)
                    }
                )
            }

            state.editingDay?.let { dayToEdit ->
                DayEditDialog(
                    day = dayToEdit,
                    onDismiss = viewModel::dismissDayEditor,
                    onSave = viewModel::saveEditedDay
                )
            }
        }
    }
}
