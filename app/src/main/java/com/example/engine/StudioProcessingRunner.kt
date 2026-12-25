package com.example.engine

import android.content.Context
import android.net.Uri
import com.example.model.AssetProfile
import com.example.model.AuditRow
import com.example.model.AuditStatus
import com.example.model.IdMode
import com.example.model.IndexedPhoto
import com.example.model.LogLevel
import com.example.model.MatchMode
import com.example.model.ProcessingConfig
import com.example.model.ProcessingResult
import com.example.model.SheetConfig
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.max

/**
 * Orkestrator proses batch multi-sheet setara _run_worker() pada Foto Tiang Studio v3.4.
 */
object StudioProcessingRunner {

    private val PORT_CAT_RE = Regex("^port([1-8])$")

    fun run(
        context: Context,
        excelTempFile: File,
        excelDisplayName: String,
        fotoTreeUri: Uri?,
        fotoZipFile: File?,
        fotoRootLabel: String,
        sheetConfigs: List<SheetConfig>,
        profiles: Map<String, AssetProfile>,
        config: ProcessingConfig,
        onProgress: (Float, String) -> Unit,
        onLog: (LogLevel, String) -> Unit,
    ): ProcessingResult {
        val enabledSheets = sheetConfigs.filter { it.enabled }
        val manualIds = MatchingEngine.parseManualIds(config.manualIdsRaw)
        val maxBytes = max(15, config.maxKb) * 1024
        val quality = config.quality.coerceIn(40, 95)
        val padPx = max(0, config.padPx)
        val dpiScale = config.dpiScale.coerceIn(0.5f, 2.0f)

        onLog(
            LogLevel.HEADER,
            "=== Mulai ${config.matchMode.name} | ${enabledSheets.size} sheet | ${config.idMode.name} | ${config.fitMode.name} ===",
        )
        val photoIndex = when {
            fotoZipFile != null -> {
                onProgress(0.03f, "Mengekstrak & mengindeks arsip foto ZIP…")
                val extractDir = File(context.cacheDir, "zip_photos")
                PhotoProcessor.indexPhotosFromZip(fotoZipFile, extractDir, fotoRootLabel)
            }
            fotoTreeUri != null -> {
                onProgress(0.03f, "Mengindeks folder foto secara rekursif…")
                PhotoProcessor.indexPhotosFromTree(context, fotoTreeUri, fotoRootLabel)
            }
            else -> throw IllegalArgumentException("Sumber foto belum dipilih.")
        }
        onLog(LogLevel.INFO, "[INFO] Total foto terindeks: ${photoIndex.size} file")

        val indexBySeg = HashMap<String, MutableList<IndexedPhoto>>()
        for (p in photoIndex) {
            for (sn in p.parentSegsNorm.toSet()) {
                if (sn.isNotEmpty()) {
                    indexBySeg.getOrPut(sn) { mutableListOf() }.add(p)
                }
            }
        }

        val auditRows = mutableListOf<AuditRow>()
        val patches = mutableListOf<SheetPatch>()
        var totalInserted = 0
        var totalMissing = 0
        var totalErrors = 0
        var imgGlobalIdx = 0

        ZipFile(excelTempFile).use { zip ->
            val entries = OoxmlWorkbookReader.readSheetEntries(zip)
            val entryByName = entries.associateBy { it.name }
            val sharedStrings = OoxmlWorkbookReader.readSharedStrings(zip)
            val totalFormulas = entries.sumOf { OoxmlWorkbookReader.parseWorksheet(zip, it, sharedStrings).formulaCount }
            onLog(LogLevel.INFO, "[INFO] Perlindungan rumus aktif: $totalFormulas sel rumus (=...) akan dijaga utuh.")

            enabledSheets.forEachIndexed { sIdx, cfg ->
                val entry = entryByName[cfg.name] ?: return@forEachIndexed
                val ws = OoxmlWorkbookReader.parseWorksheet(zip, entry, sharedStrings)
                val profile = profiles[cfg.profile] ?: profiles.values.firstOrNull()
                val kwMap = profile?.keywords.orEmpty()
                val startRow = cfg.startRow
                val groups = cfg.groups
                val pendingInserts = mutableListOf<PendingImageInsert>()
                val manualCellInserts = mutableListOf<ManualCellInsert>()

                val hasOpmMapping = groups.any { !it.portCol.isNullOrBlank() || "foto1550" in it.columns }
                val headerSlots = if (config.matchMode == MatchMode.HEADER_CODE && config.idMode == IdMode.BATCH && !hasOpmMapping) {
                    OoxmlWorkbookReader.detectHeaderCodeSlots(ws, cfg.headerOffset)
                } else {
                    emptyList()
                }

                if (headerSlots.isNotEmpty()) {
                    onLog(LogLevel.HEADER, "--- Sheet '${cfg.name}' (Mode Blok Kode Header: ${headerSlots.size} slot) ---")
                    val usedKeys = HashSet<String>()
                    headerSlots.forEachIndexed { idx, slot ->
                        val pct = 0.05f + ((sIdx + idx.toFloat() / max(1, headerSlots.size)) / max(1, enabledSheets.size)) * 0.85f
                        if (idx == 0 || idx == headerSlots.lastIndex || idx % 4 == 0) {
                            onProgress(pct, "[${cfg.name}] ${slot.code} (${idx + 1}/${headerSlots.size})")
                        }
                        val cand = MatchingEngine.chooseBestPhotoByHeaderCode(photoIndex, slot.code, null, usedKeys)
                        if (cand == null) {
                            totalMissing++
                            auditRows.add(AuditRow(cfg.name, slot.photoRow, slot.code, "header_code", slot.photoColLetter, AuditStatus.MISSING, ""))
                            return@forEachIndexed
                        }
                        usedKeys.add(cand.uniqueKey)
                        val box = ws.getMergedBoxPx(slot.photoRow, slot.photoColLetter, padPx, dpiScale)
                        val compressed = try {
                            PhotoProcessor.compressToJpeg(
                                context, cand.uri, box.boxW, box.boxH,
                                config.fitMode, quality, maxBytes, config.autoRotateExif,
                            )
                        } catch (exc: Exception) {
                            totalErrors++
                            auditRows.add(AuditRow(cfg.name, slot.photoRow, slot.code, "header_code", slot.photoColLetter, AuditStatus.ERROR, exc.message.orEmpty()))
                            onLog(LogLevel.ERROR, "[ERR] ${slot.code}: ${exc.message}")
                            return@forEachIndexed
                        }
                        val anchor = MatchingEngine.buildTwoCellAnchor(box, compressed.displayW, compressed.displayH, padPx, dpiScale, config.fitMode)
                        val fileName = "ft_${MatchingEngine.sanitizeToken(cfg.name)}_${++imgGlobalIdx}.jpg"
                        pendingInserts.add(
                            PendingImageInsert(
                                mediaZipPath = "xl/media/$fileName",
                                jpegBytes = compressed.jpegBytes,
                                row0 = box.anchorRow0,
                                col0 = box.anchorCol0,
                                anchor = anchor,
                                imageName = "${slot.code}_header",
                            ),
                        )
                        totalInserted++
                        auditRows.add(AuditRow(cfg.name, slot.photoRow, slot.code, "header_code", slot.photoColLetter, AuditStatus.OK, "${cand.parentRel}/${cand.name}"))
                    }
                } else {
                    onLog(LogLevel.HEADER, "--- Sheet '${cfg.name}' (Mode Tabel ${config.matchMode.name}, Start row: $startRow) ---")
                    data class Target(val row: Int, val poleId: String, val portText: String?, val idCol: Int, val colMap: Map<String, String>)
                    val targets = mutableListOf<Target>()
                    val byNorm = HashMap<String, MutableList<Target>>()

                    for (g in groups) {
                        val idColIdx = MatchingEngine.columnLetterToIndex(g.idCol)
                        val portColIdx = g.portCol?.takeIf { it.isNotBlank() }?.let { MatchingEngine.columnLetterToIndex(it) }
                        val headerAssetId = g.headerAssetId?.takeIf { it.isNotBlank() }
                        val rStart = g.startRow ?: startRow
                        val rEnd = kotlin.math.min(ws.maxRow, g.endRow ?: ws.maxRow)
                        var lastSeenId = ""

                        for (r in rStart..rEnd) {
                            val portTxt = portColIdx?.let { ws.getDisplayValue(r, it).takeIf { s -> s.isNotEmpty() } }
                            if (headerAssetId != null) {
                                if (portColIdx != null && (portTxt == null || MatchingEngine.isPortColumnHeader(portTxt))) continue
                                val item = Target(r, headerAssetId, portTxt, idColIdx, g.columns)
                                byNorm.getOrPut(MatchingEngine.normId(headerAssetId)) { mutableListOf() }.add(item)
                                targets.add(item)
                                continue
                            }
                            var txt = ws.resolveMergedOrFilledId(r, idColIdx)
                            if (txt.isNotEmpty() && !MatchingEngine.isIdColumnHeader(txt)) {
                                lastSeenId = txt
                            } else if (txt.isEmpty() && portTxt != null && !MatchingEngine.isPortColumnHeader(portTxt) && lastSeenId.isNotEmpty()) {
                                txt = lastSeenId
                            }
                            if (txt.isEmpty() || MatchingEngine.isIdColumnHeader(txt)) continue
                            if (portColIdx != null && (portTxt == null || MatchingEngine.isPortColumnHeader(portTxt))) continue
                            val item = Target(r, txt, portTxt, idColIdx, g.columns)
                            byNorm.getOrPut(MatchingEngine.normId(txt)) { mutableListOf() }.add(item)
                            targets.add(item)
                        }
                    }

                    val activeTargets = if (config.idMode == IdMode.MANUAL && groups.isNotEmpty()) {
                        val firstG = groups.first()
                        val firstIdCol = MatchingEngine.columnLetterToIndex(firstG.idCol)
                        var nextRow = max(startRow, ws.maxRow + 1)
                        val manualTargets = mutableListOf<Target>()
                        for (mid in manualIds) {
                            val existing = byNorm[MatchingEngine.normId(mid)]
                            if (!existing.isNullOrEmpty()) {
                                manualTargets.add(existing.first())
                            } else {
                                if (!ws.isFormulaCell(nextRow, firstIdCol)) {
                                    manualCellInserts.add(ManualCellInsert(nextRow, firstIdCol, mid, 120.0))
                                }
                                manualTargets.add(Target(nextRow, mid, null, firstIdCol, firstG.columns))
                                nextRow++
                            }
                        }
                        manualTargets
                    } else {
                        targets
                    }

                    activeTargets.forEachIndexed { idx, target ->
                        val pct = 0.05f + ((sIdx + idx.toFloat() / max(1, activeTargets.size)) / max(1, enabledSheets.size)) * 0.85f
                        if (idx == 0 || idx == activeTargets.lastIndex || idx % 4 == 0) {
                            onProgress(pct, "[${cfg.name}] ${target.poleId} (${idx + 1}/${activeTargets.size})")
                        }
                        val bucket = indexBySeg[MatchingEngine.normId(target.poleId)]
                        val usedKeys = HashSet<String>()
                        for ((catKey, colLetter) in target.colMap) {
                            val slotTag = target.portText ?: when {
                                catKey == "input" -> "INPUT"
                                PORT_CAT_RE.matches(catKey) -> "PORT ${catKey.removePrefix("port")}"
                                else -> null
                            }
                            val cand = if (config.matchMode == MatchMode.HEADER_CODE) {
                                MatchingEngine.chooseBestPhotoByHeaderCode(photoIndex, target.poleId, slotTag, usedKeys)
                                    ?: bucket?.let { MatchingEngine.chooseBestPhotoByHeaderCode(it, target.poleId, slotTag, usedKeys) }
                            } else {
                                val kws = kwMap[catKey] ?: listOf(catKey)
                                bucket?.let { MatchingEngine.chooseBestIndexedPhoto(it, target.poleId, kws, usedKeys) }
                                    ?: MatchingEngine.chooseBestIndexedPhoto(photoIndex, target.poleId, kws, usedKeys)
                            }
                            if (cand == null) {
                                totalMissing++
                                auditRows.add(AuditRow(cfg.name, target.row, target.poleId, slotTag ?: catKey, colLetter, AuditStatus.MISSING, ""))
                                continue
                            }
                            usedKeys.add(cand.uniqueKey)
                            val box = if (target.row > ws.maxRow) {
                                // Newly appended manual row uses 120pt default height
                                val colIdx = MatchingEngine.columnLetterToIndex(colLetter)
                                val wPx = max(1.0, MatchingEngine.excelColWidthCharsToPx(ws.getColWidthChars(colIdx)))
                                val hPx = 120.0 * (96.0 / 72.0)
                                val safePad = max(0, padPx)
                                val sc = dpiScale.toDouble()
                                com.example.model.MergedBoxPx(
                                    anchorRow0 = target.row - 1,
                                    anchorCol0 = colIdx - 1,
                                    startRow1 = target.row,
                                    endRow1 = target.row,
                                    startCol1 = colIdx,
                                    endCol1 = colIdx,
                                    colWidthsPx = listOf(wPx),
                                    rowHeightsPx = listOf(hPx),
                                    boxW = max(1, (max(1.0, wPx - safePad * 2) * sc).toInt()),
                                    boxH = max(1, (max(1.0, hPx - safePad * 2) * sc).toInt()),
                                    totalW = wPx,
                                    totalH = hPx,
                                )
                            } else {
                                ws.getMergedBoxPx(target.row, colLetter, padPx, dpiScale)
                            }
                            val compressed = try {
                                PhotoProcessor.compressToJpeg(
                                    context, cand.uri, box.boxW, box.boxH,
                                    config.fitMode, quality, maxBytes, config.autoRotateExif,
                                )
                            } catch (exc: Exception) {
                                totalErrors++
                                auditRows.add(AuditRow(cfg.name, target.row, target.poleId, catKey, colLetter, AuditStatus.ERROR, exc.message.orEmpty()))
                                onLog(LogLevel.ERROR, "[ERR] ${target.poleId}/$catKey: ${exc.message}")
                                continue
                            }
                            val anchor = MatchingEngine.buildTwoCellAnchor(box, compressed.displayW, compressed.displayH, padPx, dpiScale, config.fitMode)
                            val fileName = "ft_${MatchingEngine.sanitizeToken(cfg.name)}_${++imgGlobalIdx}.jpg"
                            pendingInserts.add(
                                PendingImageInsert(
                                    mediaZipPath = "xl/media/$fileName",
                                    jpegBytes = compressed.jpegBytes,
                                    row0 = box.anchorRow0,
                                    col0 = box.anchorCol0,
                                    anchor = anchor,
                                    imageName = "${target.poleId}_$catKey",
                                ),
                            )
                            totalInserted++
                            auditRows.add(
                                AuditRow(
                                    cfg.name, target.row, target.poleId,
                                    target.portText ?: catKey, colLetter,
                                    AuditStatus.OK, "${cand.parentRel}/${cand.name}",
                                ),
                            )
                        }
                    }
                }
                patches.add(SheetPatch(entry, ws.drawingRelId, pendingInserts, manualCellInserts))
            }
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val baseStem = excelDisplayName.substringBeforeLast('.', excelDisplayName).ifBlank { "template" }
        val safeStem = MatchingEngine.sanitizeToken(baseStem)
        val outExcelName = "${safeStem}_output_v3.xlsx"
        val outExcelFile = File(exportDir, outExcelName)

        onProgress(0.93f, "Menyimpan Excel & memverifikasi keutuhan rumus…")
        val (formulasBefore, formulasAfter) = OoxmlPatcher.writePatchedWorkbook(excelTempFile, outExcelFile, patches)

        var outCsvPath: String? = null
        var outCsvName: String? = null
        if (config.exportCsv) {
            outCsvName = "${safeStem}_audit_v3.csv"
            val csvFile = File(exportDir, outCsvName)
            val sb = StringBuilder()
            sb.append('\uFEFF') // UTF-8 BOM for Excel compatibility
            sb.appendLine("Sheet,Row,Kode/ID,Port/Kategori,Kolom,Status,Path Foto")
            for (row in auditRows) {
                sb.append(csvEscape(row.sheet)).append(',')
                    .append(row.row).append(',')
                    .append(csvEscape(row.code)).append(',')
                    .append(csvEscape(row.portOrCategory)).append(',')
                    .append(csvEscape(row.column)).append(',')
                    .append(row.status.name).append(',')
                    .append(csvEscape(row.detail))
                    .appendLine()
            }
            csvFile.writeText(sb.toString(), Charsets.UTF_8)
            outCsvPath = csvFile.absolutePath
        }

        val statusSummary = "Selesai! $totalInserted masuk • $totalMissing missing • $formulasAfter rumus utuh"
        onProgress(1.0f, statusSummary)
        onLog(
            if (formulasBefore == formulasAfter) LogLevel.OK else LogLevel.WARN,
            "SELESAI -> $outExcelName | Masuk: $totalInserted | Missing: $totalMissing | Error: $totalErrors | Rumus utuh: $formulasAfter/$formulasBefore",
        )
        if (outCsvName != null) {
            onLog(LogLevel.INFO, "[INFO] Audit CSV dibuat: $outCsvName")
        }

        return ProcessingResult(
            outputExcelPath = outExcelFile.absolutePath,
            outputExcelName = outExcelName,
            outputCsvPath = outCsvPath,
            outputCsvName = outCsvName,
            insertedCount = totalInserted,
            missingCount = totalMissing,
            errorCount = totalErrors,
            formulasBefore = formulasBefore,
            formulasAfter = formulasAfter,
            auditRows = auditRows,
        )
    }

    private fun csvEscape(raw: String): String {
        val needsQuote = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        if (!needsQuote) return raw
        return "\"${raw.replace("\"", "\"\"")}\""
    }
}
