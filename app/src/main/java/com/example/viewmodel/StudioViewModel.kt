package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.engine.GitHubReleaseChecker
import com.example.engine.GitHubReleaseInfo
import com.example.engine.MatchingEngine
import com.example.engine.OoxmlWorkbookReader
import com.example.engine.StudioProcessingRunner
import com.example.model.AssetProfile
import com.example.model.ColumnGroup
import com.example.model.DefaultAssetProfiles
import com.example.model.FitMode
import com.example.model.IdMode
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MatchMode
import com.example.model.PreviewResult
import com.example.model.ProcessingConfig
import com.example.model.ProcessingResult
import com.example.model.SheetConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StudioTab { STUDIO, SHEETS, LOGS }

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.STUDIO,
    val excelDisplayName: String? = null,
    val excelTempPath: String? = null,
    val fotoTreeUri: Uri? = null,
    val fotoZipPath: String? = null,
    val fotoFolderName: String? = null,
    val fotoSourceIsZip: Boolean = false,
    val sheetConfigs: List<SheetConfig> = emptyList(),
    val totalFormulas: Int = 0,
    val profiles: LinkedHashMap<String, AssetProfile> = DefaultAssetProfiles.defaults(),
    val config: ProcessingConfig = ProcessingConfig(),
    val isLoadingWorkbook: Boolean = false,
    val isLoadingZip: Boolean = false,
    val isRunning: Boolean = false,
    val isPreviewing: Boolean = false,
    val previewResult: PreviewResult? = null,
    val showPreviewDialog: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "Siap — rumus Excel (=...) tetap utuh & aman.",
    val logs: List<LogEntry> = listOf(
        LogEntry(
            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
            level = LogLevel.INFO,
            message = "Siap! Mode default: 1 Foto / Kode Header (ODC/ODP/Port). Seluruh rumus Excel tetap utuh.",
        ),
    ),
    val lastResult: ProcessingResult? = null,
    val showResultDialog: Boolean = false,
    val snackbarMessage: String? = null,
    val githubRepo: String = "",
    val latestRelease: GitHubReleaseInfo? = null,
    val isCheckingRelease: Boolean = false,
    val releaseCheckError: String? = null,
    val showGitHubDialog: Boolean = false,
) {
    val activeSheetCount: Int get() = sheetConfigs.count { it.enabled }
    val testcomCount: Int get() = sheetConfigs.count { it.isTestcom }
    val hasPhotoSource: Boolean get() = fotoTreeUri != null || fotoZipPath != null
    val canStart: Boolean
        get() = !isRunning && !isPreviewing && !isLoadingWorkbook && !isLoadingZip &&
            excelTempPath != null &&
            hasPhotoSource &&
            activeSheetCount > 0
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val prefs = app.getSharedPreferences("studio_prefs", Context.MODE_PRIVATE)
    private val profilesFile = File(app.filesDir, "profil_aset.json")
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(
        StudioUiState(
            profiles = loadSavedProfiles(),
            githubRepo = prefs.getString("github_repo", "").orEmpty(),
        ),
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        val savedRepo = _uiState.value.githubRepo
        if (savedRepo.isNotBlank() && GitHubReleaseChecker.isValidRepoSlug(savedRepo)) {
            checkLatestRelease(silent = true)
        }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun dismissSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun dismissResultDialog() {
        _uiState.update { it.copy(showResultDialog = false) }
    }

    fun dismissPreviewDialog() {
        _uiState.update { it.copy(showPreviewDialog = false) }
    }

    fun proceedFromPreviewToProcess() {
        _uiState.update { it.copy(showPreviewDialog = false) }
        startProcessing()
    }

    fun onExcelPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingWorkbook = true, statusText = "Membaca struktur & rumus Excel…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = queryDisplayName(uri) ?: "template.xlsx"
                    val workDir = File(app.cacheDir, "templates").apply { mkdirs() }
                    val tempFile = File(workDir, "active_template.xlsx")
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        tempFile.outputStream().use { out -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Tidak dapat membuka file Excel.")
                    val (sheets, formulaTotal) = OoxmlWorkbookReader.inspectWorkbook(tempFile, _uiState.value.profiles)
                    Triple(displayName, tempFile.absolutePath, sheets to formulaTotal)
                }
            }
            result.onSuccess { (name, path, pair) ->
                val (sheets, totalFormulas) = pair
                val activeCnt = sheets.count { it.enabled }
                val tcCnt = sheets.count { it.isTestcom }
                val tcNote = if (tcCnt > 0) " | $tcCnt sheet testcom dilewati" else ""
                appendLog(
                    LogLevel.INFO,
                    "[INFO] Template dimuat: $name | $activeCnt/${sheets.size} sheet aktif$tcNote | $totalFormulas rumus Excel aman",
                )
                _uiState.update {
                    it.copy(
                        isLoadingWorkbook = false,
                        excelDisplayName = name,
                        excelTempPath = path,
                        sheetConfigs = sheets,
                        totalFormulas = totalFormulas,
                        statusText = "$activeCnt/${sheets.size} sheet aktif • $totalFormulas rumus aman",
                        snackbarMessage = "Template dimuat: $activeCnt sheet aktif",
                    )
                }
            }.onFailure { exc ->
                appendLog(LogLevel.ERROR, "[GAGAL] Baca Excel: ${exc.message}")
                _uiState.update {
                    it.copy(
                        isLoadingWorkbook = false,
                        statusText = "Gagal membaca file Excel.",
                        snackbarMessage = "Gagal membaca Excel: ${exc.message}",
                    )
                }
            }
        }
    }

    fun onFolderPicked(uri: Uri) {
        try {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: Exception) {
            // Best-effort persistable permission
        }
        val label = extractFolderDisplayName(uri)
        appendLog(LogLevel.INFO, "[INFO] Folder induk foto dipilih: $label")
        _uiState.update {
            it.copy(
                fotoTreeUri = uri,
                fotoZipPath = null,
                fotoFolderName = label,
                fotoSourceIsZip = false,
                snackbarMessage = "Folder foto dipilih: $label",
            )
        }
    }

    fun onPhotoZipPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingZip = true, statusText = "Menyiapkan arsip foto ZIP…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = queryDisplayName(uri) ?: "foto.zip"
                    val workDir = File(app.cacheDir, "templates").apply { mkdirs() }
                    val tempZip = File(workDir, "active_photos.zip")
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        tempZip.outputStream().use { out -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Tidak dapat membaca file ZIP.")
                    displayName to tempZip.absolutePath
                }
            }
            result.onSuccess { (name, path) ->
                appendLog(LogLevel.INFO, "[INFO] Arsip foto ZIP dipilih: $name")
                _uiState.update {
                    it.copy(
                        isLoadingZip = false,
                        fotoTreeUri = null,
                        fotoZipPath = path,
                        fotoFolderName = name,
                        fotoSourceIsZip = true,
                        statusText = "Arsip ZIP siap diproses: $name",
                        snackbarMessage = "ZIP foto dipilih: $name",
                    )
                }
            }.onFailure { exc ->
                appendLog(LogLevel.ERROR, "[GAGAL] Baca ZIP foto: ${exc.message}")
                _uiState.update {
                    it.copy(
                        isLoadingZip = false,
                        snackbarMessage = "Gagal membaca ZIP: ${exc.message}",
                    )
                }
            }
        }
    }

    fun openGitHubDialog() {
        _uiState.update { it.copy(showGitHubDialog = true, releaseCheckError = null) }
    }

    fun dismissGitHubDialog() {
        _uiState.update { it.copy(showGitHubDialog = false) }
    }

    fun saveGitHubRepo(rawRepo: String) {
        val clean = GitHubReleaseChecker.normalizeRepo(rawRepo)
        prefs.edit().putString("github_repo", clean).apply()
        _uiState.update {
            it.copy(
                githubRepo = clean,
                latestRelease = null,
                releaseCheckError = null,
                showGitHubDialog = false,
            )
        }
        if (clean.isNotBlank() && GitHubReleaseChecker.isValidRepoSlug(clean)) {
            checkLatestRelease(silent = false)
        }
    }

    fun checkLatestRelease(silent: Boolean = false) {
        val repo = _uiState.value.githubRepo
        if (repo.isBlank() || !GitHubReleaseChecker.isValidRepoSlug(repo)) {
            if (!silent) {
                _uiState.update { it.copy(snackbarMessage = "Isi repo GitHub dengan format owner/repo terlebih dahulu.") }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingRelease = true, releaseCheckError = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { GitHubReleaseChecker.fetchLatestRelease(repo, BuildConfig.VERSION_NAME) }
            }
            result.onSuccess { info ->
                if (info.isNewer) {
                    appendLog(LogLevel.INFO, "[UPDATE] Rilis terbaru tersedia di GitHub: ${info.tagName}")
                } else if (!silent) {
                    appendLog(LogLevel.OK, "[OK] Aplikasi sudah versi terbaru (${info.tagName})")
                }
                _uiState.update {
                    it.copy(
                        isCheckingRelease = false,
                        latestRelease = info,
                        snackbarMessage = if (!silent) {
                            if (info.isNewer) "Update tersedia: ${info.tagName}" else "Sudah versi terbaru (${info.tagName})"
                        } else it.snackbarMessage,
                    )
                }
            }.onFailure { exc ->
                _uiState.update {
                    it.copy(
                        isCheckingRelease = false,
                        releaseCheckError = exc.message,
                        snackbarMessage = if (!silent) "Gagal cek rilis: ${exc.message}" else it.snackbarMessage,
                    )
                }
            }
        }
    }

    fun openReleaseUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }.onFailure {
            _uiState.update { it.copy(snackbarMessage = "Tidak dapat membuka browser untuk tautan rilis.") }
        }
    }

    fun toggleSheetEnabled(sheetName: String) {
        _uiState.update { state ->
            val updated = state.sheetConfigs.map {
                if (it.name == sheetName) it.copy(enabled = !it.enabled) else it
            }
            state.copy(sheetConfigs = updated)
        }
    }

    fun updateSheetMapping(
        sheetName: String,
        profile: String,
        startRow: Int,
        idCol: String,
        portCol: String?,
        columns: Map<String, String>,
    ) {
        val safeRow = startRow.coerceAtLeast(1)
        val safeId = idCol.trim().uppercase(Locale.ROOT).ifEmpty { "A" }
        val safePort = portCol?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val orderedCols = MatchingEngine.orderedCategoryMap(columns)
        _uiState.update { state ->
            val updated = state.sheetConfigs.map { cfg ->
                if (cfg.name != sheetName) return@map cfg
                val newFirst = ColumnGroup(
                    idCol = safeId,
                    portCol = safePort,
                    headerAssetId = null,
                    headerAssetIdRef = null,
                    startRow = safeRow,
                    endRow = null,
                    columns = orderedCols,
                )
                val newGroups = if (cfg.groups.size <= 1) {
                    listOf(newFirst)
                } else {
                    listOf(newFirst) + cfg.groups.drop(1)
                }
                cfg.copy(profile = profile, startRow = safeRow, groups = newGroups)
            }
            state.copy(
                sheetConfigs = updated,
                snackbarMessage = "Pemetaan '$sheetName' diperbarui",
            )
        }
        appendLog(LogLevel.INFO, "[INFO] Pemetaan sheet '$sheetName' diperbarui (profil: $profile, baris: $safeRow)")
    }

    fun updateMatchMode(mode: MatchMode) = _uiState.update { it.copy(config = it.config.copy(matchMode = mode)) }
    fun updateIdMode(mode: IdMode) = _uiState.update { it.copy(config = it.config.copy(idMode = mode)) }
    fun updateFitMode(mode: FitMode) = _uiState.update { it.copy(config = it.config.copy(fitMode = mode)) }
    fun updateQuality(q: Int) = _uiState.update { it.copy(config = it.config.copy(quality = q.coerceIn(40, 95))) }
    fun updateMaxKb(kb: Int) = _uiState.update { it.copy(config = it.config.copy(maxKb = kb.coerceIn(15, 1024))) }
    fun updatePadPx(px: Int) = _uiState.update { it.copy(config = it.config.copy(padPx = px.coerceIn(0, 24))) }
    fun updateDpiScale(scale: Float) = _uiState.update { it.copy(config = it.config.copy(dpiScale = scale.coerceIn(0.5f, 2.0f))) }
    fun updateAutoRotate(enabled: Boolean) = _uiState.update { it.copy(config = it.config.copy(autoRotateExif = enabled)) }
    fun updateExportCsv(enabled: Boolean) = _uiState.update { it.copy(config = it.config.copy(exportCsv = enabled)) }
    fun updateManualIds(raw: String) = _uiState.update { it.copy(config = it.config.copy(manualIdsRaw = raw)) }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun runPreview() {
        val state = _uiState.value
        if (state.isRunning || state.isPreviewing) return
        val excelPath = state.excelTempPath
        val treeUri = state.fotoTreeUri
        val zipPath = state.fotoZipPath
        if (excelPath == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih file template Excel (.xlsx) terlebih dahulu.") }
            return
        }
        if (treeUri == null && zipPath == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih folder induk foto atau ZIP foto terlebih dahulu.") }
            return
        }
        if (state.activeSheetCount == 0) {
            _uiState.update { it.copy(snackbarMessage = "Aktifkan minimal 1 sheet untuk dipratinjau.") }
            return
        }
        if (state.config.idMode == IdMode.MANUAL && MatchingEngine.parseManualIds(state.config.manualIdsRaw).isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Masukkan minimal 1 ID untuk mode Manual.") }
            return
        }

        _uiState.update { it.copy(isPreviewing = true, statusText = "Menyiapkan pratinjau pencocokan foto…") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    StudioProcessingRunner.preview(
                        context = app,
                        excelTempFile = File(excelPath),
                        fotoTreeUri = treeUri,
                        fotoZipFile = zipPath?.let { File(it) },
                        fotoRootLabel = state.fotoFolderName ?: "root",
                        sheetConfigs = state.sheetConfigs,
                        profiles = state.profiles,
                        config = state.config,
                        onLog = { level, msg -> appendLog(level, msg) },
                    )
                }
            }
            result.onSuccess { preview ->
                _uiState.update {
                    it.copy(
                        isPreviewing = false,
                        previewResult = preview,
                        showPreviewDialog = true,
                        statusText = "Pratinjau: ${preview.okCount} siap masuk • ${preview.missingCount} missing • ${preview.totalPhotos} foto indeks",
                    )
                }
            }.onFailure { exc ->
                appendLog(LogLevel.ERROR, "[GAGAL PREVIEW] ${exc.message ?: exc.javaClass.simpleName}")
                _uiState.update {
                    it.copy(
                        isPreviewing = false,
                        statusText = "Gagal pratinjau: ${exc.message}",
                        snackbarMessage = "Gagal pratinjau: ${exc.message}",
                    )
                }
            }
        }
    }

    fun startProcessing() {
        val state = _uiState.value
        if (state.isRunning || state.isPreviewing) return
        val excelPath = state.excelTempPath
        val excelName = state.excelDisplayName
        val treeUri = state.fotoTreeUri
        val zipPath = state.fotoZipPath
        if (excelPath == null || excelName == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih file template Excel (.xlsx) terlebih dahulu.") }
            return
        }
        if (treeUri == null && zipPath == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih folder induk foto atau ZIP foto terlebih dahulu.") }
            return
        }
        if (state.activeSheetCount == 0) {
            _uiState.update { it.copy(snackbarMessage = "Aktifkan minimal 1 sheet untuk diproses.") }
            return
        }
        if (state.config.idMode == IdMode.MANUAL && MatchingEngine.parseManualIds(state.config.manualIdsRaw).isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Masukkan minimal 1 ID untuk mode Manual.") }
            return
        }

        _uiState.update { it.copy(isRunning = true, progress = 0.02f, statusText = "Mempersiapkan proses…") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    StudioProcessingRunner.run(
                        context = app,
                        excelTempFile = File(excelPath),
                        excelDisplayName = excelName,
                        fotoTreeUri = treeUri,
                        fotoZipFile = zipPath?.let { File(it) },
                        fotoRootLabel = state.fotoFolderName ?: "root",
                        sheetConfigs = state.sheetConfigs,
                        profiles = state.profiles,
                        config = state.config,
                        onProgress = { pct, txt ->
                            _uiState.update { it.copy(progress = pct, statusText = txt) }
                        },
                        onLog = { level, msg -> appendLog(level, msg) },
                    )
                }
            }
            result.onSuccess { procResult ->
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progress = 1f,
                        lastResult = procResult,
                        showResultDialog = true,
                    )
                }
            }.onFailure { exc ->
                appendLog(LogLevel.ERROR, "[GAGAL] ${exc.message ?: exc.javaClass.simpleName}")
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progress = 0f,
                        statusText = "Gagal: ${exc.message}",
                        snackbarMessage = "Proses gagal: ${exc.message}",
                    )
                }
            }
        }
    }

    fun exportExcelToUri(targetUri: Uri) {
        val path = _uiState.value.lastResult?.outputExcelPath ?: return
        copyFileToUri(File(path), targetUri, "Excel tersimpan ke lokasi pilihan")
    }

    fun exportCsvToUri(targetUri: Uri) {
        val path = _uiState.value.lastResult?.outputCsvPath ?: return
        copyFileToUri(File(path), targetUri, "Audit CSV tersimpan ke lokasi pilihan")
    }

    fun shareOutputFile(isCsv: Boolean = false) {
        val res = _uiState.value.lastResult ?: return
        val path = if (isCsv) res.outputCsvPath else res.outputExcelPath
        if (path == null) return
        val file = File(path)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val mime = if (isCsv) {
            "text/csv"
        } else {
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Bagikan ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(chooser)
    }

    fun importProfilesJson(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("Tidak dapat membaca file JSON.")
                    val parsed = DefaultAssetProfiles.fromJson(raw)
                    if (parsed.isEmpty()) throw IllegalArgumentException("File JSON tidak berisi profil aset yang valid.")
                    persistProfiles(parsed)
                    parsed
                }
            }
            result.onSuccess { loaded ->
                appendLog(LogLevel.INFO, "[INFO] ${loaded.size} profil aset dimuat dari JSON")
                _uiState.update {
                    it.copy(
                        profiles = loaded,
                        snackbarMessage = "${loaded.size} profil berhasil dimuat",
                    )
                }
            }.onFailure { exc ->
                _uiState.update { it.copy(snackbarMessage = "Gagal memuat JSON: ${exc.message}") }
            }
        }
    }

    fun exportProfilesJson(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = DefaultAssetProfiles.toJson(_uiState.value.profiles)
                    app.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(json) }
                        ?: throw IllegalStateException("Tidak dapat menulis file JSON.")
                }
            }
            result.onSuccess {
                appendLog(LogLevel.INFO, "[INFO] Profil aset JSON diekspor")
                _uiState.update { it.copy(snackbarMessage = "Profil JSON tersimpan") }
            }.onFailure { exc ->
                _uiState.update { it.copy(snackbarMessage = "Gagal menyimpan JSON: ${exc.message}") }
            }
        }
    }

    fun saveProfile(profile: AssetProfile) {
        val next = LinkedHashMap(_uiState.value.profiles)
        next[profile.name.trim()] = profile.copy(name = profile.name.trim())
        persistProfiles(next)
        _uiState.update { it.copy(profiles = next, snackbarMessage = "Profil '${profile.name}' disimpan") }
    }

    fun deleteProfile(name: String) {
        if (_uiState.value.profiles.size <= 1) {
            _uiState.update { it.copy(snackbarMessage = "Minimal harus tersisa 1 profil aset.") }
            return
        }
        val next = LinkedHashMap(_uiState.value.profiles)
        next.remove(name)
        persistProfiles(next)
        _uiState.update { it.copy(profiles = next, snackbarMessage = "Profil '$name' dihapus") }
    }

    fun resetProfilesToDefault() {
        val defaults = DefaultAssetProfiles.defaults()
        persistProfiles(defaults)
        _uiState.update { it.copy(profiles = defaults, snackbarMessage = "Profil dikembalikan ke bawaan v3.4") }
    }

    private fun copyFileToUri(source: File, targetUri: Uri, successMsg: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openOutputStream(targetUri)?.use { out ->
                        source.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Tidak dapat menulis file tujuan.")
                }
            }
            res.onSuccess {
                appendLog(LogLevel.OK, "[OK] $successMsg")
                _uiState.update { it.copy(snackbarMessage = successMsg) }
            }.onFailure { exc ->
                _uiState.update { it.copy(snackbarMessage = "Gagal menyimpan: ${exc.message}") }
            }
        }
    }

    private fun appendLog(level: LogLevel, message: String) {
        val entry = LogEntry(timeFmt.format(Date()), level, message)
        _uiState.update { it.copy(logs = (it.logs + entry).takeLast(400)) }
    }

    private fun loadSavedProfiles(): LinkedHashMap<String, AssetProfile> {
        return try {
            if (profilesFile.exists()) {
                val parsed = DefaultAssetProfiles.fromJson(profilesFile.readText(Charsets.UTF_8))
                if (parsed.isNotEmpty()) parsed else DefaultAssetProfiles.defaults()
            } else {
                DefaultAssetProfiles.defaults()
            }
        } catch (_: Exception) {
            DefaultAssetProfiles.defaults()
        }
    }

    private fun persistProfiles(profiles: Map<String, AssetProfile>) {
        try {
            profilesFile.writeText(DefaultAssetProfiles.toJson(profiles), Charsets.UTF_8)
        } catch (_: Exception) {
            // Non-fatal
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun extractFolderDisplayName(uri: Uri): String {
        val decoded = Uri.decode(uri.toString())
        val afterColon = decoded.substringAfterLast(':', decoded)
        return afterColon.substringAfterLast('/').ifBlank { "Folder Foto" }
    }
}
