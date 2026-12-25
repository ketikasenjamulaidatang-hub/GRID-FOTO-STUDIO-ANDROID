package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FolderZip
import com.example.R
import com.example.model.FitMode
import com.example.model.IdMode
import com.example.model.MatchMode
import com.example.ui.components.FormulaShieldBadge
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.MonoTag
import com.example.ui.components.SectionCard
import com.example.ui.components.UpdateBannerCard
import com.example.ui.theme.MonoChipStyle
import com.example.viewmodel.StudioUiState
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    onPickExcel: () -> Unit,
    onPickExcelFromDrive: () -> Unit,
    onPickFolder: () -> Unit,
    onPickPhotoZip: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onOpenSheetsTab: () -> Unit,
    onMatchModeChange: (MatchMode) -> Unit,
    onIdModeChange: (IdMode) -> Unit,
    onFitModeChange: (FitMode) -> Unit,
    onQualityChange: (Int) -> Unit,
    onMaxKbChange: (Int) -> Unit,
    onPadPxChange: (Int) -> Unit,
    onDpiScaleChange: (Float) -> Unit,
    onAutoRotateChange: (Boolean) -> Unit,
    onExportCsvChange: (Boolean) -> Unit,
    onManualIdsChange: (String) -> Unit,
    onPreview: () -> Unit,
    onStartProcess: () -> Unit,
    onSaveLastExcel: () -> Unit,
    onShareLastExcel: () -> Unit,
    onOpenReleaseUrl: (String) -> Unit,
    onOpenGitHubSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            BoxWidthWrap {
                HeroBannerCard(
                    totalFormulas = state.totalFormulas,
                    activeSheets = state.activeSheetCount,
                    totalSheets = state.sheetConfigs.size,
                )
            }
        }

        // Automatic latest-release update card on home screen
        state.latestRelease?.takeIf { it.isNewer }?.let { release ->
            item {
                BoxWidthWrap {
                    UpdateBannerCard(
                        release = release,
                        repoSlug = state.githubRepo,
                        onDownload = { onOpenReleaseUrl(release.apkDownloadUrl ?: release.htmlUrl) },
                        onOpenPage = { onOpenReleaseUrl(release.htmlUrl) },
                    )
                }
            }
        }

        // 1. File Template & Folder Foto
        item {
            BoxWidthWrap {
                SectionCard(
                    title = stringResource(R.string.section_files),
                    icon = Icons.Outlined.FolderOpen,
                ) {
                    PickerRow(
                        label = "Template Excel (.xlsx)",
                        value = state.excelDisplayName,
                        placeholder = "Belum dipilih — seluruh rumus akan dijaga utuh",
                        icon = Icons.Rounded.TableView,
                        isLoading = state.isLoadingWorkbook,
                        buttonLabel = if (state.excelDisplayName == null) "Pilih" else "Ganti",
                        testTag = "pick_excel_button",
                        onClick = onPickExcel,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onPickExcelFromDrive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_excel_gdrive_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Icon(Icons.Outlined.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ambil Template Excel dari Google Drive", maxLines = 1)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    PickerRow(
                        label = if (state.fotoSourceIsZip) "Arsip Foto (.zip / Google Drive)" else "Folder Induk Foto",
                        value = state.fotoFolderName,
                        placeholder = "Dipindai rekursif (JPG, PNG, WEBP, HEIC)",
                        icon = Icons.Rounded.PhotoLibrary,
                        isLoading = state.isLoadingZip,
                        buttonLabel = if (state.fotoFolderName == null) "Pilih" else "Ganti",
                        testTag = "pick_folder_button",
                        onClick = onPickFolder,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onPickPhotoZip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_photos_zip_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ambil Foto (.zip) dari Google Drive / Lokal", maxLines = 1)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onImportJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("load_json_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.load_json), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onExportJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_json_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.save_json), maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Ringkasan Sheet & Rumus
        item {
            BoxWidthWrap {
                SectionCard(
                    title = stringResource(R.string.section_sheets),
                    icon = Icons.Outlined.TableChart,
                    trailing = {
                        if (state.sheetConfigs.isNotEmpty()) {
                            FormulaShieldBadge(formulaCount = state.totalFormulas)
                        }
                    },
                ) {
                    if (state.sheetConfigs.isEmpty()) {
                        Text(
                            text = "Muat template Excel (.xlsx) untuk mendeteksi otomatis sheet OPM, Tiang, jumlah rumus, dan pemetaan kolom.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.sheetConfigs.take(8).forEach { sh ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        sh.isTestcom && !sh.enabled -> MaterialTheme.colorScheme.surfaceVariant
                                        sh.enabled -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = sh.name,
                                            style = MonoChipStyle,
                                            color = if (sh.enabled) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                        )
                                        if (sh.formulaCount > 0) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "• ${sh.formulaCount}f",
                                                style = MonoChipStyle,
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }
                            if (state.sheetConfigs.size > 8) {
                                MonoTag("+${state.sheetConfigs.size - 8} lainnya")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = buildString {
                                    append("${state.activeSheetCount}/${state.sheetConfigs.size} aktif")
                                    if (state.testcomCount > 0) append(" • ${state.testcomCount} testcom dilewati")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = onOpenSheetsTab,
                                modifier = Modifier.testTag("manage_sheets_button"),
                            ) {
                                Text("Atur Sheet")
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // 3. Mode Pencocokan & Kompresi
        item {
            BoxWidthWrap {
                SectionCard(
                    title = stringResource(R.string.section_config),
                    icon = Icons.Outlined.Tune,
                ) {
                    Text(
                        text = "Mode Pencocokan",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MatchMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.config.matchMode == mode,
                                onClick = { onMatchModeChange(mode) },
                                label = { Text(mode.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier.testTag("match_mode_${mode.name.lowercase()}"),
                            )
                        }
                    }
                    Text(
                        text = state.config.matchMode.shortDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Mode ID",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        IdMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.config.idMode == mode,
                                onClick = { onIdModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, IdMode.entries.size),
                                modifier = Modifier.testTag("id_mode_${mode.name.lowercase()}"),
                            ) {
                                Text(mode.label, maxLines = 1)
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.config.idMode == IdMode.MANUAL) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            OutlinedTextField(
                                value = state.config.manualIdsRaw,
                                onValueChange = onManualIdsChange,
                                label = { Text("Daftar ID Manual") },
                                placeholder = { Text("Pisahkan koma, spasi, atau baris baru…") },
                                leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual_ids_input"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Fit Foto di Sel Excel",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        FitMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.config.fitMode == mode,
                                onClick = { onFitModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, FitMode.entries.size),
                                modifier = Modifier.testTag("fit_mode_${mode.name.lowercase()}"),
                            ) {
                                Text(mode.label, maxLines = 1)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    SliderRow(
                        label = "Kualitas JPEG",
                        valueText = "${state.config.quality}%",
                        value = state.config.quality.toFloat(),
                        range = 40f..95f,
                        onValueChange = { onQualityChange(it.roundToInt()) },
                    )
                    SliderRow(
                        label = "Batas Ukuran Maks",
                        valueText = "${state.config.maxKb} KB",
                        value = state.config.maxKb.toFloat(),
                        range = 20f..300f,
                        onValueChange = { onMaxKbChange((it / 5f).roundToInt() * 5) },
                    )
                    SliderRow(
                        label = "Padding Sel",
                        valueText = "${state.config.padPx} px",
                        value = state.config.padPx.toFloat(),
                        range = 0f..16f,
                        onValueChange = { onPadPxChange(it.roundToInt()) },
                    )
                    SliderRow(
                        label = "DPI Scale",
                        valueText = String.format(Locale.US, "%.1fx", state.config.dpiScale),
                        value = state.config.dpiScale,
                        range = 0.5f..2.0f,
                        steps = 14,
                        onValueChange = { onDpiScaleChange(((it * 10f).roundToInt() / 10f)) },
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    SwitchRow(
                        title = "Auto-rotate EXIF",
                        subtitle = "Putar foto kamera otomatis sesuai metadata orientasi",
                        checked = state.config.autoRotateExif,
                        onCheckedChange = onAutoRotateChange,
                    )
                    SwitchRow(
                        title = "Buat Audit CSV",
                        subtitle = "Ekspor daftar OK / MISSING / ERROR per baris Excel",
                        checked = state.config.exportCsv,
                        onCheckedChange = onExportCsvChange,
                    )
                }
            }
        }

        // Action & Progress Panel
        item {
            BoxWidthWrap {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedButton(
                            onClick = onPreview,
                            enabled = state.canStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("preview_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (state.isPreviewing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Memindai & Mencocokkan…",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            } else {
                                Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Pratinjau / Preview Dulu",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onStartProcess,
                            enabled = state.canStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("process_start_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            if (state.isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.processing_label),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            } else {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.process_start),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = if (state.progress >= 1f) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Last Result Quick Actions
        state.lastResult?.let { last ->
            item {
                BoxWidthWrap {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Hasil Terakhir: ${last.outputExcelName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${last.insertedCount} masuk • ${last.missingCount} missing • ${last.formulasAfter}/${last.formulasBefore} rumus utuh",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onSaveLastExcel,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                ) {
                                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Simpan", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onShareLastExcel,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Bagikan", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun BoxWidthWrap(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
    ) {
        content()
    }
}

@Composable
private fun PickerRow(
    label: String,
    value: String?,
    placeholder: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isLoading: Boolean,
    buttonLabel: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            1.dp,
            if (value != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (value != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value ?: placeholder,
                    style = if (value != null) {
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            MonoTag(
                text = valueText,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
