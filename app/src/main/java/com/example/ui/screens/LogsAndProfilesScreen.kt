package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssetProfile
import com.example.model.AuditRow
import com.example.model.AuditStatus
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.ui.components.MonoTag
import com.example.ui.theme.MonoBodyStyle
import com.example.ui.theme.MonoChipStyle
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalError
import com.example.ui.theme.TerminalHeaderBg
import com.example.ui.theme.TerminalInfo
import com.example.ui.theme.TerminalMuted
import com.example.ui.theme.TerminalOk
import com.example.ui.theme.TerminalText
import com.example.ui.theme.TerminalWarn

private enum class LogsSubTab(val label: String) {
    LOGS("Log & Audit"),
    PROFILES("Profil Aset"),
}

@Composable
fun LogsAndProfilesScreen(
    logs: List<LogEntry>,
    auditRows: List<AuditRow>,
    profiles: Map<String, AssetProfile>,
    onClearLogs: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onAddProfile: () -> Unit,
    onEditProfile: (AssetProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onResetProfiles: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var subTab by remember { mutableStateOf(LogsSubTab.LOGS) }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            LogsSubTab.entries.forEachIndexed { idx, tab ->
                SegmentedButton(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(idx, LogsSubTab.entries.size),
                    modifier = Modifier.testTag("subtab_${tab.name.lowercase()}"),
                ) {
                    Text(tab.label, maxLines = 1)
                }
            }
        }

        when (subTab) {
            LogsSubTab.LOGS -> LogsAndAuditPane(
                logs = logs,
                auditRows = auditRows,
                onClearLogs = onClearLogs,
                onShowMessage = onShowMessage,
            )
            LogsSubTab.PROFILES -> ProfilesPane(
                profiles = profiles,
                onImportJson = onImportJson,
                onExportJson = onExportJson,
                onAddProfile = onAddProfile,
                onEditProfile = onEditProfile,
                onDeleteProfile = onDeleteProfile,
                onResetProfiles = onResetProfiles,
            )
        }
    }
}

@Composable
private fun LogsAndAuditPane(
    logs: List<LogEntry>,
    auditRows: List<AuditRow>,
    onClearLogs: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val logListState = rememberLazyListState()
    var auditFilter by remember { mutableStateOf<AuditStatus?>(null) }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            logListState.animateScrollToItem(logs.lastIndex)
        }
    }

    val filteredAudit = remember(auditRows, auditFilter) {
        if (auditFilter == null) auditRows else auditRows.filter { it.status == auditFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Midnight Slate Terminal Console
        item {
            Surface(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = TerminalBg,
                border = BorderStroke(1.dp, TerminalHeaderBg),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TerminalHeaderBg)
                            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "LOG & VERIFIKASI RUMUS",
                            style = MonoChipStyle,
                            color = TerminalInfo,
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    val txt = logs.joinToString("\n") { "[${it.timestamp}] ${it.message}" }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Foto Tiang Log", txt))
                                    onShowMessage("Log disalin ke clipboard")
                                },
                                modifier = Modifier.testTag("copy_log_button"),
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_log),
                                    tint = TerminalText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = onClearLogs,
                                modifier = Modifier.testTag("clear_log_button"),
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_clear_log),
                                    tint = TerminalText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (logs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.empty_logs_desc),
                                style = MonoBodyStyle,
                                color = TerminalMuted,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = logListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 280.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            items(logs) { entry ->
                                val msgColor = when (entry.level) {
                                    LogLevel.OK -> TerminalOk
                                    LogLevel.WARN -> TerminalWarn
                                    LogLevel.ERROR -> TerminalError
                                    LogLevel.HEADER -> TerminalInfo
                                    LogLevel.INFO -> TerminalText
                                }
                                Row(verticalAlignment = Alignment.Top) {
                                    Text(
                                        text = entry.timestamp,
                                        style = MonoBodyStyle,
                                        color = TerminalMuted,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = entry.message,
                                        style = MonoBodyStyle,
                                        color = msgColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Audit Rows Section
        if (auditRows.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = "Audit Baris (${auditRows.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = auditFilter == null,
                            onClick = { auditFilter = null },
                            label = { Text("Semua") },
                        )
                        AuditStatus.entries.forEach { st ->
                            FilterChip(
                                selected = auditFilter == st,
                                onClick = { auditFilter = st },
                                label = { Text("${st.name} (${auditRows.count { it.status == st }})") },
                            )
                        }
                    }
                }
            }

            items(filteredAudit.take(120)) { row ->
                Card(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${row.code}  •  ${row.portOrCategory}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${row.sheet} • R${row.row}:${row.column}" +
                                    if (row.detail.isNotEmpty()) " • ${row.detail}" else "",
                                style = MonoChipStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val (bg, fg) = when (row.status) {
                            AuditStatus.OK -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            AuditStatus.MISSING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                            AuditStatus.ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        }
                        MonoTag(text = row.status.name, containerColor = bg, contentColor = fg)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfilesPane(
    profiles: Map<String, AssetProfile>,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onAddProfile: () -> Unit,
    onEditProfile: (AssetProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onResetProfiles: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Muat JSON", maxLines = 1)
                    }
                    OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan JSON", maxLines = 1)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${profiles.size} profil aset (kompatibel v3.4 JSON)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        TextButton(onClick = onResetProfiles) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                        TextButton(onClick = onAddProfile, modifier = Modifier.testTag("add_profile_button")) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.cd_add_profile), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tambah")
                        }
                    }
                }
            }
        }

        items(profiles.values.toList(), key = { it.name }) { profile ->
            Card(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "Sheet default: ${profile.defaultSheet}",
                                style = MonoChipStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEditProfile(profile) }) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.cd_edit_profile),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = { onDeleteProfile(profile.name) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_profile),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (profile.defaultCols.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            profile.defaultCols.forEach { (cat, col) ->
                                MonoTag(
                                    text = "$cat:$col",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(
                        text = "Kategori kata kunci: ${profile.keywords.keys.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
