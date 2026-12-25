package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.SheetConfig
import com.example.ui.components.FormulaShieldBadge
import com.example.ui.components.MonoTag
import com.example.ui.theme.MonoChipStyle

private enum class SheetFilter(val label: String) {
    ALL("Semua"),
    ACTIVE("Aktif"),
    OPM("OPM"),
    SKIPPED("Dilewati"),
}

@Composable
fun SheetsScreen(
    sheets: List<SheetConfig>,
    onPickExcel: () -> Unit,
    onToggleSheet: (String) -> Unit,
    onEditSheet: (SheetConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sheets.isEmpty()) {
        EmptySheetsState(onPickExcel = onPickExcel, modifier = modifier)
        return
    }

    var filter by remember { mutableStateOf(SheetFilter.ALL) }
    val filtered = remember(sheets, filter) {
        when (filter) {
            SheetFilter.ALL -> sheets
            SheetFilter.ACTIVE -> sheets.filter { it.enabled }
            SheetFilter.OPM -> sheets.filter { it.isOpm }
            SheetFilter.SKIPPED -> sheets.filter { !it.enabled || it.isTestcom }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SheetFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label, maxLines = 1) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Ketuk kartu sheet untuk mengubah profil aset, baris mulai, kolom ID, port, atau kategori.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(filtered, key = { it.name }) { sheet ->
            SheetCard(
                sheet = sheet,
                onToggle = { onToggleSheet(sheet.name) },
                onEdit = { onEditSheet(sheet) },
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetCard(
    sheet: SheetConfig,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .clickable(onClick = onEdit)
            .testTag("sheet_card_${sheet.name}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (sheet.enabled) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            },
        ),
        border = BorderStroke(
            1.dp,
            if (sheet.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = sheet.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (sheet.isTestcom) {
                            Spacer(modifier = Modifier.width(6.dp))
                            MonoTag(
                                text = "TESTCOM",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        } else if (sheet.isOpm) {
                            Spacer(modifier = Modifier.width(6.dp))
                            MonoTag(
                                text = "OPM",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MonoTag(text = sheet.profile)
                        MonoTag(text = "Baris ${sheet.startRow}")
                        if (sheet.formulaCount > 0) {
                            FormulaShieldBadge(formulaCount = sheet.formulaCount)
                        }
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_sheet_${sheet.name}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.cd_edit_sheet),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Switch(
                    checked = sheet.enabled,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.testTag("toggle_sheet_${sheet.name}"),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                sheet.groups.take(4).forEach { g ->
                    val prefix = when {
                        !g.headerAssetId.isNullOrBlank() -> "Hdr ${g.headerAssetIdRef ?: "?"}:${g.headerAssetId}"
                        else -> "ID ${g.idCol}"
                    }
                    val portPart = if (!g.portCol.isNullOrBlank()) " + Port ${g.portCol}" else ""
                    val colPart = g.columns.entries.joinToString(", ") { "${it.key}:${it.value}" }
                    Text(
                        text = "$prefix$portPart  →  $colPart",
                        style = MonoChipStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (sheet.groups.size > 4) {
                    Text(
                        text = "+${sheet.groups.size - 4} grup blok kolom lainnya",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptySheetsState(
    onPickExcel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_excel_1798185886231)
    } else {
        null
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_excel_1798185886231,
            contentDescription = stringResource(R.string.cd_empty_excel),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp)),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.empty_sheets_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_sheets_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onPickExcel,
            modifier = Modifier.testTag("empty_pick_excel_button"),
        ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.pick_excel))
        }
    }
}
