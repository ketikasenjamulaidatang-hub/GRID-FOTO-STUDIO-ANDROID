package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HomeRepairService
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.HomeRepairService
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AssetProfile
import com.example.model.SheetConfig
import com.example.ui.components.EditProfileDialog
import com.example.ui.components.EditSheetMappingDialog
import com.example.ui.components.FormulaShieldBadge
import com.example.ui.components.GitHubRepoDialog
import com.example.ui.components.PreviewDialog
import com.example.ui.components.ResultSummaryDialog
import com.example.ui.screens.LogsAndProfilesScreen
import com.example.ui.screens.SheetsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.FotoTiangTheme
import com.example.viewmodel.StudioTab
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FotoTiangTheme {
                FotoTiangStudioApp(viewModel)
            }
        }
    }
}

private data class NavDestination(
    val tab: StudioTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val DESTINATIONS = listOf(
    NavDestination(
        tab = StudioTab.STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.HomeRepairService,
        unselectedIcon = Icons.Outlined.HomeRepairService,
        testTag = "nav_studio",
    ),
    NavDestination(
        tab = StudioTab.SHEETS,
        labelRes = R.string.nav_sheets,
        selectedIcon = Icons.Filled.TableChart,
        unselectedIcon = Icons.Outlined.TableChart,
        testTag = "nav_sheets",
    ),
    NavDestination(
        tab = StudioTab.LOGS,
        labelRes = R.string.nav_logs,
        selectedIcon = Icons.Filled.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_logs",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FotoTiangStudioApp(viewModel: StudioViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var editingSheet by remember { mutableStateOf<SheetConfig?>(null) }
    var editingProfile by remember { mutableStateOf<AssetProfile?>(null) }
    var showAddProfileDialog by remember { mutableStateOf(false) }

    // Zero-permission Storage Access Framework launchers
    val pickExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.onExcelPicked(it) } }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.onFolderPicked(it) } }

    val pickDriveOrDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.data?.let { viewModel.onExcelPicked(it) }
        }
    }

    val pickPhotoZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.data?.let { viewModel.onPhotoZipPicked(it) }
        }
    }

    val launchDrivePicker: (Array<String>, Boolean) -> Unit = { mimeTypes, isZip ->
        val driveIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (isZip) "application/zip" else "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage("com.google.android.apps.docs")
        }
        val fallbackIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            if (isZip) pickPhotoZipLauncher.launch(driveIntent)
            else pickDriveOrDocLauncher.launch(driveIntent)
        } catch (_: Exception) {
            if (isZip) pickPhotoZipLauncher.launch(fallbackIntent)
            else pickDriveOrDocLauncher.launch(fallbackIntent)
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.importProfilesJson(it) } }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { viewModel.exportProfilesJson(it) } }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri -> uri?.let { viewModel.exportExcelToUri(it) } }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> uri?.let { viewModel.exportCsvToUri(it) } }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissSnackbar()
        }
    }

    // Back gesture from secondary tabs returns to Studio
    if (state.activeTab != StudioTab.STUDIO) {
        BackHandler { viewModel.selectTab(StudioTab.STUDIO) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (state.activeTab) {
                                StudioTab.STUDIO -> stringResource(R.string.app_name)
                                StudioTab.SHEETS -> "Sheet & Pemetaan"
                                StudioTab.LOGS -> "Log & Profil Aset"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (state.totalFormulas > 0) {
                            FormulaShieldBadge(
                                formulaCount = state.totalFormulas,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                        IconButton(
                            onClick = viewModel::openGitHubDialog,
                            modifier = Modifier.testTag("github_update_button"),
                        ) {
                            if (state.latestRelease?.isNewer == true) {
                                BadgedBox(
                                    badge = { Badge(containerColor = MaterialTheme.colorScheme.tertiary) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SystemUpdate,
                                        contentDescription = "Cek rilis terbaru GitHub",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.SystemUpdate,
                                    contentDescription = "Pengaturan update GitHub",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        DESTINATIONS.forEach { dest ->
                            val selected = state.activeTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    NavIconWithBadge(dest, selected, state.activeSheetCount)
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        DESTINATIONS.forEach { dest ->
                            val selected = state.activeTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    NavIconWithBadge(dest, selected, state.activeSheetCount)
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(targetState = state.activeTab, label = "tab_crossfade") { tab ->
                        when (tab) {
                            StudioTab.STUDIO -> StudioScreen(
                                state = state,
                                onPickExcel = {
                                    pickExcelLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/octet-stream",
                                        ),
                                    )
                                },
                                onPickExcelFromDrive = {
                                    launchDrivePicker(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/vnd.ms-excel",
                                            "application/octet-stream",
                                        ),
                                        false,
                                    )
                                },
                                onPickFolder = { pickFolderLauncher.launch(null) },
                                onPickPhotoZip = {
                                    launchDrivePicker(
                                        arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
                                        true,
                                    )
                                },
                                onImportJson = {
                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                                onExportJson = { exportJsonLauncher.launch("profil_aset.json") },
                                onOpenSheetsTab = { viewModel.selectTab(StudioTab.SHEETS) },
                                onMatchModeChange = viewModel::updateMatchMode,
                                onIdModeChange = viewModel::updateIdMode,
                                onFitModeChange = viewModel::updateFitMode,
                                onQualityChange = viewModel::updateQuality,
                                onMaxKbChange = viewModel::updateMaxKb,
                                onPadPxChange = viewModel::updatePadPx,
                                onDpiScaleChange = viewModel::updateDpiScale,
                                onAutoRotateChange = viewModel::updateAutoRotate,
                                onExportCsvChange = viewModel::updateExportCsv,
                                onManualIdsChange = viewModel::updateManualIds,
                                onPreview = viewModel::runPreview,
                                onStartProcess = viewModel::startProcessing,
                                onSaveLastExcel = {
                                    val name = state.lastResult?.outputExcelName ?: "output_v3.xlsx"
                                    saveExcelLauncher.launch(name)
                                },
                                onShareLastExcel = { viewModel.shareOutputFile(isCsv = false) },
                                onOpenReleaseUrl = viewModel::openReleaseUrl,
                                onOpenGitHubSettings = viewModel::openGitHubDialog,
                            )
                            StudioTab.SHEETS -> SheetsScreen(
                                sheets = state.sheetConfigs,
                                onPickExcel = {
                                    pickExcelLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/octet-stream",
                                        ),
                                    )
                                },
                                onToggleSheet = viewModel::toggleSheetEnabled,
                                onEditSheet = { editingSheet = it },
                            )
                            StudioTab.LOGS -> LogsAndProfilesScreen(
                                logs = state.logs,
                                auditRows = state.lastResult?.auditRows.orEmpty(),
                                profiles = state.profiles,
                                onClearLogs = viewModel::clearLogs,
                                onImportJson = {
                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                                onExportJson = { exportJsonLauncher.launch("profil_aset.json") },
                                onAddProfile = { showAddProfileDialog = true },
                                onEditProfile = { editingProfile = it },
                                onDeleteProfile = viewModel::deleteProfile,
                                onResetProfiles = viewModel::resetProfilesToDefault,
                                onShowMessage = { msg -> viewModel.showMessage(msg) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    editingSheet?.let { sheet ->
        EditSheetMappingDialog(
            sheet = sheet,
            profileNames = state.profiles.keys.toList(),
            onDismiss = { editingSheet = null },
            onSave = { prof, startRow, idCol, portCol, cols ->
                viewModel.updateSheetMapping(sheet.name, prof, startRow, idCol, portCol, cols)
                editingSheet = null
            },
        )
    }

    if (showAddProfileDialog || editingProfile != null) {
        EditProfileDialog(
            initial = editingProfile,
            onDismiss = {
                showAddProfileDialog = false
                editingProfile = null
            },
            onSave = { saved ->
                viewModel.saveProfile(saved)
                showAddProfileDialog = false
                editingProfile = null
            },
        )
    }

    if (state.showPreviewDialog && state.previewResult != null) {
        PreviewDialog(
            preview = state.previewResult!!,
            onDismiss = viewModel::dismissPreviewDialog,
            onProceed = viewModel::proceedFromPreviewToProcess,
            onOpenSheetsTab = { viewModel.selectTab(StudioTab.SHEETS) },
        )
    }

    if (state.showResultDialog && state.lastResult != null) {
        val res = state.lastResult!!
        ResultSummaryDialog(
            result = res,
            onDismiss = viewModel::dismissResultDialog,
            onSaveExcel = { saveExcelLauncher.launch(res.outputExcelName) },
            onSaveCsv = { saveCsvLauncher.launch(res.outputCsvName ?: "audit_v3.csv") },
            onShareExcel = { viewModel.shareOutputFile(isCsv = false) },
            onViewLogs = { viewModel.selectTab(StudioTab.LOGS) },
        )
    }

    if (state.showGitHubDialog) {
        GitHubRepoDialog(
            currentRepo = state.githubRepo,
            latestRelease = state.latestRelease,
            isChecking = state.isCheckingRelease,
            errorMsg = state.releaseCheckError,
            onDismiss = viewModel::dismissGitHubDialog,
            onSave = viewModel::saveGitHubRepo,
            onCheckNow = { viewModel.checkLatestRelease(silent = false) },
            onOpenRelease = viewModel::openReleaseUrl,
        )
    }
}

@Composable
private fun NavIconWithBadge(dest: NavDestination, selected: Boolean, activeSheetCount: Int) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest.tab == StudioTab.SHEETS && activeSheetCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.secondary) {
                    Text(activeSheetCount.toString())
                }
            },
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        }
    } else {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
    }
}
