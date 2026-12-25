package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.BuildConfig
import com.example.engine.GitHubReleaseInfo
import com.example.model.AssetProfile
import com.example.model.ProcessingResult
import com.example.model.SheetConfig
import com.example.ui.theme.MonoChipStyle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate

@Composable
fun UpdateBannerCard(
    release: GitHubReleaseInfo,
    repoSlug: String,
    onDownload: () -> Unit,
    onOpenPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("github_update_banner"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rilis Terbaru Tersedia: ${release.tagName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$repoSlug • Versi saat ini v${BuildConfig.VERSION_NAME}",
                        style = MonoChipStyle,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (release.body.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = release.body.lines().firstOrNull { it.isNotBlank() }.orEmpty().take(120),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (release.apkDownloadUrl != null) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                        ),
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unduh APK", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onOpenPage,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buka Rilis", maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun GitHubRepoDialog(
    currentRepo: String,
    latestRelease: GitHubReleaseInfo?,
    isChecking: Boolean,
    errorMsg: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onCheckNow: () -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    var repoText by remember(currentRepo) { mutableStateOf(currentRepo) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("Update Rilis GitHub") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan repository GitHub Anda agar aplikasi otomatis mengecek & menampilkan rilis terbaru di halaman awal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = repoText,
                    onValueChange = { repoText = it },
                    label = { Text("Repository (owner/repo)") },
                    placeholder = { Text("contoh: username/foto-tiang-studio") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_input"),
                )
                Text(
                    text = "Versi terpasang: v${BuildConfig.VERSION_NAME}",
                    style = MonoChipStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (latestRelease != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (latestRelease.isNewer) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (latestRelease.isNewer) {
                                    "Baru: ${latestRelease.tagName}"
                                } else {
                                    "Terbaru: ${latestRelease.tagName}"
                                },
                                style = MonoChipStyle,
                                color = if (latestRelease.isNewer) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                            )
                            TextButton(onClick = { onOpenRelease(latestRelease.htmlUrl) }) {
                                Text("Buka")
                            }
                        }
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (currentRepo.isNotBlank()) {
                    OutlinedButton(
                        onClick = onCheckNow,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isChecking) "Memeriksa…" else "Cek Rilis Sekarang")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        confirmButton = {
            Button(
                onClick = { onSave(repoText) },
                modifier = Modifier.testTag("save_github_repo_button"),
            ) {
                Text("Simpan & Cek")
            }
        },
    )
}

@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailing()
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
fun FormulaShieldBadge(
    formulaCount: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = stringResource(R.string.cd_formula_shield),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$formulaCount rumus",
                style = MonoChipStyle,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MonoTag(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MonoChipStyle,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun HeroBannerCard(
    totalFormulas: Int,
    activeSheets: Int,
    totalSheets: Int,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_banner_1798185886040)
    } else {
        null
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp),
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = R.drawable.img_studio_banner_1798185886040,
                contentDescription = stringResource(R.string.cd_banner_art),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                                0.58f to MaterialTheme.colorScheme.primary.copy(alpha = 0.80f),
                                1.0f to MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.banner_badge),
                            style = MonoChipStyle,
                            color = MaterialTheme.colorScheme.onSecondary,
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.banner_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (totalSheets > 0) {
                            "$activeSheets/$totalSheets sheet aktif • $totalFormulas rumus terlindungi"
                        } else {
                            stringResource(R.string.banner_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun ResultSummaryDialog(
    result: ProcessingResult,
    onDismiss: () -> Unit,
    onSaveExcel: () -> Unit,
    onSaveCsv: () -> Unit,
    onShareExcel: () -> Unit,
    onViewLogs: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (result.formulasIntact && result.errorCount == 0) {
                    Icons.Outlined.CheckCircle
                } else {
                    Icons.Outlined.WarningAmber
                },
                contentDescription = null,
                tint = if (result.formulasIntact && result.errorCount == 0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = "Proses Selesai",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = result.outputExcelName,
                    style = MonoChipStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricBox(
                        label = "Masuk",
                        value = result.insertedCount.toString(),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBox(
                        label = "Missing",
                        value = result.missingCount.toString(),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBox(
                        label = "Error",
                        value = result.errorCount.toString(),
                        containerColor = if (result.errorCount > 0) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (result.errorCount > 0) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (result.formulasIntact) Icons.Rounded.VerifiedUser else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Rumus Excel utuh: ${result.formulasAfter} / ${result.formulasBefore}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSaveExcel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_excel_button"),
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan .xlsx", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShareExcel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_excel_button"),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan", maxLines = 1)
                    }
                }
                if (result.outputCsvPath != null) {
                    OutlinedButton(
                        onClick = onSaveCsv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_csv_button"),
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan Audit CSV (${result.outputCsvName})")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss(); onViewLogs() }) {
                Text("Lihat Audit")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        },
    )
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheetMappingDialog(
    sheet: SheetConfig,
    profileNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (profile: String, startRow: Int, idCol: String, portCol: String?, columns: Map<String, String>) -> Unit,
) {
    val firstGroup = sheet.groups.firstOrNull()
    var selectedProfile by remember(sheet.name) { mutableStateOf(sheet.profile) }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var startRowText by remember(sheet.name) { mutableStateOf(sheet.startRow.toString()) }
    var idColText by remember(sheet.name) { mutableStateOf(firstGroup?.idCol ?: "A") }
    var portColText by remember(sheet.name) { mutableStateOf(firstGroup?.portCol.orEmpty()) }
    var mappingText by remember(sheet.name) {
        mutableStateOf(
            firstGroup?.columns?.entries?.joinToString(", ") { "${it.key}:${it.value}" }.orEmpty(),
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Column {
                Text("Edit Pemetaan Sheet", style = MaterialTheme.typography.titleLarge)
                Text(sheet.name, style = MonoChipStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExposedDropdownMenuBox(
                    expanded = profileMenuExpanded,
                    onExpandedChange = { profileMenuExpanded = it },
                ) {
                    OutlinedTextField(
                        value = selectedProfile,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Profil Aset") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = profileMenuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = profileMenuExpanded,
                        onDismissRequest = { profileMenuExpanded = false },
                    ) {
                        profileNames.forEach { pName ->
                            DropdownMenuItem(
                                text = { Text(pName) },
                                onClick = {
                                    selectedProfile = pName
                                    profileMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startRowText,
                        onValueChange = { startRowText = it.filter(Char::isDigit) },
                        label = { Text("Baris Awal") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = idColText,
                        onValueChange = { idColText = it.uppercase().filter { ch -> ch in 'A'..'Z' }.take(3) },
                        label = { Text("Kolom ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = portColText,
                    onValueChange = { portColText = it.uppercase().filter { ch -> ch in 'A'..'Z' }.take(3) },
                    label = { Text("Kolom Port (opsional)") },
                    placeholder = { Text("Kosongkan jika tidak ada") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = mappingText,
                    onValueChange = { mappingText = it },
                    label = { Text("Mapping Kategori:Kolom") },
                    placeholder = { Text("foto1550:E atau aksesoris:B, label:C") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sr = startRowText.toIntOrNull()?.coerceAtLeast(1) ?: 2
                    val parsedCols = LinkedHashMap<String, String>()
                    mappingText.split(",").forEach { part ->
                        if (":" in part) {
                            val kv = part.split(":", limit = 2)
                            val k = kv[0].trim().lowercase()
                            val v = kv[1].trim().uppercase().filter { it in 'A'..'Z' }
                            if (k.isNotEmpty() && v.isNotEmpty()) parsedCols[k] = v
                        }
                    }
                    if (parsedCols.isEmpty()) {
                        errorMsg = "Isi minimal 1 pasangan kategori:kolom (misal: foto:E)."
                        return@Button
                    }
                    onSave(selectedProfile, sr, idColText.ifBlank { "A" }, portColText.ifBlank { null }, parsedCols)
                },
                modifier = Modifier.testTag("save_sheet_mapping_button"),
            ) {
                Text("Simpan")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileDialog(
    initial: AssetProfile?,
    onDismiss: () -> Unit,
    onSave: (AssetProfile) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var defaultSheet by remember(initial) { mutableStateOf(initial?.defaultSheet.orEmpty()) }
    var defaultColsText by remember(initial) {
        mutableStateOf(
            initial?.defaultCols?.entries?.joinToString(", ") { "${it.key}:${it.value}" } ?: "foto:E",
        )
    }
    var keywordsText by remember(initial) {
        mutableStateOf(
            initial?.keywords?.entries?.joinToString("\n") { "${it.key}=${it.value.joinToString(",")}" }
                ?: "foto=foto,dokumentasi",
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (initial == null) "Profil Aset Baru" else "Edit Profil Aset")
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Profil") },
                    placeholder = { Text("Misal: TIANG 12m") },
                    enabled = initial == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = defaultSheet,
                    onValueChange = { defaultSheet = it },
                    label = { Text("Nama Sheet Default") },
                    placeholder = { Text("Misal: FOTO TIANG 12m") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = defaultColsText,
                    onValueChange = { defaultColsText = it },
                    label = { Text("Kolom Default (kat:KOL)") },
                    placeholder = { Text("aksesoris:B, label:C") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = keywordsText,
                    onValueChange = { keywordsText = it },
                    label = { Text("Kata Kunci (1 kategori/baris)") },
                    placeholder = { Text("label=label,qr,barcode") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (initial != null && initial.keywords.isNotEmpty()) {
                    HorizontalDivider()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        initial.keywords.keys.take(8).forEach { key ->
                            MonoTag(key)
                        }
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        errorMsg = "Nama profil tidak boleh kosong."
                        return@Button
                    }
                    val cols = LinkedHashMap<String, String>()
                    defaultColsText.split(",").forEach { part ->
                        if (":" in part) {
                            val (k, v) = part.split(":", limit = 2)
                            val ck = k.trim().lowercase()
                            val cv = v.trim().uppercase().filter { it in 'A'..'Z' }
                            if (ck.isNotEmpty() && cv.isNotEmpty()) cols[ck] = cv
                        }
                    }
                    val kws = LinkedHashMap<String, List<String>>()
                    keywordsText.lines().forEach { line ->
                        if ("=" in line) {
                            val (k, v) = line.split("=", limit = 2)
                            val ck = k.trim().lowercase()
                            val vals = v.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            if (ck.isNotEmpty() && vals.isNotEmpty()) kws[ck] = vals
                        }
                    }
                    onSave(AssetProfile(cleanName, defaultSheet.ifBlank { cleanName }, kws, cols))
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text("Simpan")
            }
        },
    )
}
