package com.example.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.screens.Compass3DScreen
import com.example.ui.screens.DayEditDialog
import com.example.ui.screens.ImportPreviewDialog
import com.example.ui.screens.MonthScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.MihrabTheme
import java.util.Locale

const val ROUTE_TODAY = "today"
const val ROUTE_MONTH = "month"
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
        route = ROUTE_TODAY,
        label = "Сегодня",
        selectedIcon = Icons.Filled.Schedule,
        unselectedIcon = Icons.Outlined.Schedule,
        testTag = "nav_tab_today"
    ),
    NavTab(
        route = ROUTE_MONTH,
        label = "Месяц",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_tab_month"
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
        label = "Настройки",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MihrabApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TODAY

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importFromUri(it) }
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
                        ROUTE_COMPASS -> "Компас Киблы 3D"
                        ROUTE_SETTINGS -> "Настройки"
                        else -> "Safa+"
                    }
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = titleText,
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
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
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
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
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
                                    state = state,
                                    onToggleComparison = viewModel::togglePreferCalculatedPreview,
                                    onNavigateToMonth = { navigateToTab(ROUTE_MONTH) },
                                    onNavigateToSettings = { navigateToTab(ROUTE_SETTINGS) }
                                )
                            }
                            composable(ROUTE_MONTH) {
                                MonthScreen(
                                    state = state,
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                    onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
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
                            composable(ROUTE_COMPASS) {
                                Compass3DScreen(state = state)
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
                                    onUpdateTheme = viewModel::updateThemeMode,
                                    onShowMessage = viewModel::emitMessage
                                )
                            }
                        }
                    }
                }
            }

            state.pendingImportDraft?.let { draft ->
                ImportPreviewDialog(
                    draft = draft,
                    onDismiss = viewModel::dismissImportDraft,
                    onConfirm = viewModel::confirmImportDraft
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
