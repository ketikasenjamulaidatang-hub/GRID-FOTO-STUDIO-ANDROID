package com.example.engine

import android.util.Xml
import com.example.model.AssetProfile
import com.example.model.ColumnGroup
import com.example.model.HeaderCodeSlot
import com.example.model.MergedBoxPx
import com.example.model.SheetConfig
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MergeRange(val minRow: Int, val maxRow: Int, val minCol: Int, val maxCol: Int) {
    fun contains(row: Int, col: Int): Boolean = row in minRow..maxRow && col in minCol..maxCol
}

data class ColWidthRange(val minCol: Int, val maxCol: Int, val width: Double)

data class ParsedCell(
    val displayValue: String,
    val isFormula: Boolean,
)

class ParsedWorksheet(
    val sheetName: String,
    val zipPath: String,
    val cells: Map<Long, ParsedCell>,
    val mergedCells: List<MergeRange>,
    val colWidths: List<ColWidthRange>,
    val rowHeights: Map<Int, Double>,
    val defaultColWidth: Double,
    val defaultRowHeight: Double,
    val maxRow: Int,
    val maxCol: Int,
    val formulaCount: Int,
    val drawingRelId: String?,
) {
    fun getCell(row: Int, col: Int): ParsedCell? = cells[packKey(row, col)]

    fun getDisplayValue(row: Int, col: Int): String = getCell(row, col)?.displayValue.orEmpty()

    fun isFormulaCell(row: Int, col: Int): Boolean = getCell(row, col)?.isFormula == true

    fun findMerge(row: Int, col: Int): MergeRange? = mergedCells.firstOrNull { it.contains(row, col) }

    fun resolveMergedOrFilledId(row: Int, col: Int): String {
        val m = findMerge(row, col)
        return if (m != null) getDisplayValue(m.minRow, m.minCol) else getDisplayValue(row, col)
    }

    fun getColWidthChars(colIdx1: Int): Double {
        colWidths.firstOrNull { colIdx1 in it.minCol..it.maxCol && it.width > 0.0 }?.let { return it.width }
        return defaultColWidth
    }

    fun getRowHeightPt(rowIdx1: Int): Double = rowHeights[rowIdx1]?.takeIf { it > 0.0 } ?: defaultRowHeight

    fun getMergedBoxPx(row1: Int, colLetter: String, padPx: Int, dpiScale: Float): MergedBoxPx {
        val colIdx = MatchingEngine.columnLetterToIndex(colLetter)
        val merge = findMerge(row1, colIdx)
        val rStart = merge?.minRow ?: row1
        val rEnd = merge?.maxRow ?: row1
        val cStart = merge?.minCol ?: colIdx
        val cEnd = merge?.maxCol ?: colIdx
        val colWidthsPx = (cStart..cEnd).map { c ->
            max(1.0, MatchingEngine.excelColWidthCharsToPx(getColWidthChars(c)))
        }
        val rowHeightsPx = (rStart..rEnd).map { r ->
            max(1.0, getRowHeightPt(r) * (96.0 / 72.0))
        }
        val totalW = colWidthsPx.sum()
        val totalH = rowHeightsPx.sum()
        val safePad = max(0, padPx)
        val scale = dpiScale.coerceIn(0.5f, 2.0f).toDouble()
        return MergedBoxPx(
            anchorRow0 = max(0, rStart - 1),
            anchorCol0 = max(0, cStart - 1),
            startRow1 = rStart,
            endRow1 = rEnd,
            startCol1 = cStart,
            endCol1 = cEnd,
            colWidthsPx = colWidthsPx,
            rowHeightsPx = rowHeightsPx,
            boxW = max(1, (max(1.0, totalW - safePad * 2) * scale).roundToInt()),
            boxH = max(1, (max(1.0, totalH - safePad * 2) * scale).roundToInt()),
            totalW = totalW,
            totalH = totalH,
        )
    }

    companion object {
        fun packKey(row: Int, col: Int): Long = (row.toLong() shl 20) or (col.toLong() and 0xFFFFFL)
    }
}

data class SheetEntry(val name: String, val relId: String, val zipPath: String)

object OoxmlWorkbookReader {

    private val CELL_REF_RE = Regex("\\$?([A-Za-z]+)\\$?(\\d+)")

    fun readSheetEntries(zip: ZipFile): List<SheetEntry> {
        val workbookBytes = zip.getEntry("xl/workbook.xml")?.let { zip.getInputStream(it).readBytes() }
            ?: throw IllegalArgumentException("File bukan workbook .xlsx valid (xl/workbook.xml tidak ditemukan).")
        val relsBytes = zip.getEntry("xl/_rels/workbook.xml.rels")?.let { zip.getInputStream(it).readBytes() }
            ?: ByteArray(0)
        val relMap = parseRelationships(relsBytes)
        val entries = mutableListOf<SheetEntry>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(workbookBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "sheet") {
                val name = parser.getAttributeValue(null, "name") ?: ""
                val rId = parser.getAttributeValue(null, "r:id")
                    ?: parser.getAttributeValue(null, "id")
                    ?: ""
                val target = relMap[rId]
                if (name.isNotEmpty() && !target.isNullOrEmpty()) {
                    val path = resolveZipPath("xl", target)
                    if (zip.getEntry(path) != null) {
                        entries.add(SheetEntry(name, rId, path))
                    }
                }
            }
            event = parser.next()
        }
        return entries
    }

    fun readSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        zip.getInputStream(entry).use { stream ->
            parser.setInput(stream, "UTF-8")
            var event = parser.eventType
            var inSi = false
            var inRPh = false
            var inT = false
            val sb = StringBuilder()
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (localName(parser.name)) {
                        "si" -> {
                            inSi = true
                            inRPh = false
                            sb.setLength(0)
                        }
                        "rPh" -> if (inSi) inRPh = true
                        "t" -> if (inSi && !inRPh) inT = true
                    }
                    XmlPullParser.TEXT -> if (inSi && !inRPh && inT) sb.append(parser.text)
                    XmlPullParser.END_TAG -> when (localName(parser.name)) {
                        "t" -> inT = false
                        "rPh" -> inRPh = false
                        "si" -> {
                            inSi = false
                            inRPh = false
                            list.add(sb.toString())
                        }
                    }
                }
                event = parser.next()
            }
        }
        return list
    }

    fun parseWorksheet(
        zip: ZipFile,
        entry: SheetEntry,
        sharedStrings: List<String>,
    ): ParsedWorksheet {
        val cells = HashMap<Long, ParsedCell>()
        val merges = mutableListOf<MergeRange>()
        val colWidths = mutableListOf<ColWidthRange>()
        val rowHeights = HashMap<Int, Double>()
        var defaultColWidth = 8.43
        var defaultRowHeight = 15.0
        var maxRow = 1
        var maxCol = 1
        var formulaCount = 0
        var drawingRelId: String? = null

        val zipEntry = zip.getEntry(entry.zipPath)
            ?: return ParsedWorksheet(entry.name, entry.zipPath, emptyMap(), emptyList(), emptyList(), emptyMap(), 8.43, 15.0, 1, 1, 0, null)

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        zip.getInputStream(zipEntry).use { stream ->
            parser.setInput(stream, "UTF-8")
            var event = parser.eventType
            var curRow = 0
            var curCol = 0
            var curCellType = ""
            var curIsFormula = false
            var inCell = false
            var inV = false
            var inIsT = false
            val vBuf = StringBuilder()
            val isBuf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (localName(parser.name)) {
                        "sheetFormatPr" -> {
                            parser.getAttributeValue(null, "defaultColWidth")?.toDoubleOrNull()?.let {
                                if (it > 0) defaultColWidth = it
                            }
                            parser.getAttributeValue(null, "defaultRowHeight")?.toDoubleOrNull()?.let {
                                if (it > 0) defaultRowHeight = it
                            }
                        }
                        "col" -> {
                            val minC = parser.getAttributeValue(null, "min")?.toIntOrNull()
                            val maxC = parser.getAttributeValue(null, "max")?.toIntOrNull()
                            val width = parser.getAttributeValue(null, "width")?.toDoubleOrNull()
                            if (minC != null && maxC != null && width != null && width > 0) {
                                colWidths.add(ColWidthRange(minC, maxC, width))
                            }
                        }
                        "row" -> {
                            val r = parser.getAttributeValue(null, "r")?.toIntOrNull()
                            if (r != null) {
                                curRow = r
                                maxRow = max(maxRow, r)
                                parser.getAttributeValue(null, "ht")?.toDoubleOrNull()?.let { ht ->
                                    if (ht > 0) rowHeights[r] = ht
                                }
                            }
                        }
                        "c" -> {
                            inCell = true
                            curIsFormula = false
                            vBuf.setLength(0)
                            isBuf.setLength(0)
                            curCellType = parser.getAttributeValue(null, "t").orEmpty()
                            val ref = parser.getAttributeValue(null, "r")
                            if (!ref.isNullOrEmpty()) {
                                parseCellRef(ref)?.let { (r, c) ->
                                    curRow = r
                                    curCol = c
                                    maxRow = max(maxRow, r)
                                    maxCol = max(maxCol, c)
                                }
                            } else {
                                curCol++
                                maxCol = max(maxCol, curCol)
                            }
                        }
                        "f" -> if (inCell) {
                            curIsFormula = true
                            formulaCount++
                        }
                        "v" -> if (inCell) inV = true
                        "t" -> if (inCell && curCellType == "inlineStr") inIsT = true
                        "mergeCell" -> {
                            parser.getAttributeValue(null, "ref")?.let { ref ->
                                parseMergeRef(ref)?.let { merges.add(it) }
                            }
                        }
                        "drawing" -> {
                            if (drawingRelId == null) {
                                drawingRelId = parser.getAttributeValue(null, "r:id")
                                    ?: parser.getAttributeValue(null, "id")
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inV) vBuf.append(parser.text)
                        if (inIsT) isBuf.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> when (localName(parser.name)) {
                        "v" -> inV = false
                        "t" -> inIsT = false
                        "c" -> {
                            if (inCell && curRow > 0 && curCol > 0) {
                                val raw = vBuf.toString()
                                val display = when (curCellType) {
                                    "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                    "inlineStr" -> isBuf.toString()
                                    "str" -> raw
                                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                                    "e" -> ""
                                    else -> raw
                                }.replace('\u00A0', ' ').replace("\u200B", "").replace("\uFEFF", "").trim()
                                val cleanDisplay = if (display.startsWith("=")) "" else display
                                if (cleanDisplay.isNotEmpty() || curIsFormula) {
                                    cells[ParsedWorksheet.packKey(curRow, curCol)] =
                                        ParsedCell(cleanDisplay, curIsFormula)
                                }
                            }
                            inCell = false
                        }
                    }
                }
                event = parser.next()
            }
        }
        return ParsedWorksheet(
            sheetName = entry.name,
            zipPath = entry.zipPath,
            cells = cells,
            mergedCells = merges,
            colWidths = colWidths,
            rowHeights = rowHeights,
            defaultColWidth = defaultColWidth,
            defaultRowHeight = defaultRowHeight,
            maxRow = maxRow,
            maxCol = maxCol,
            formulaCount = formulaCount,
            drawingRelId = drawingRelId,
        )
    }

    fun inspectWorkbook(file: File, profiles: Map<String, AssetProfile>): Pair<List<SheetConfig>, Int> {
        ZipFile(file).use { zip ->
            val entries = readSheetEntries(zip)
            val sharedStrings = readSharedStrings(zip)
            val hasAnyOpm = entries.any { MatchingEngine.isOpmAssetSheetName(it.name) }
            var totalFormulas = 0
            val configs = entries.map { entry ->
                val ws = parseWorksheet(zip, entry, sharedStrings)
                totalFormulas += ws.formulaCount
                val isTc = MatchingEngine.isTestcomSheetName(entry.name)
                val isOpm = MatchingEngine.isOpmAssetSheetName(entry.name)
                val autoEnabled = when {
                    isTc -> false
                    hasAnyOpm -> isOpm
                    else -> true
                }
                val profKey = MatchingEngine.detectBestProfile(entry.name, profiles)
                val prof = profiles[profKey]
                val opmGroups = detectOpmHeaderGroups(ws)
                val groups: List<ColumnGroup>
                val startRow: Int
                if (opmGroups.isNotEmpty()) {
                    groups = opmGroups
                    startRow = opmGroups.first().startRow ?: 2
                } else {
                    val hdrRow = detectHeaderRowIndex(ws, prof?.keywords)
                    startRow = if (hdrRow > 0) max(2, hdrRow + 1) else 2
                    groups = detectColumnGroups(ws, startRow, prof?.defaultCols.orEmpty(), prof?.keywords)
                }
                SheetConfig(
                    name = entry.name,
                    enabled = autoEnabled,
                    profile = profKey,
                    startRow = startRow,
                    headerOffset = 1,
                    formulaCount = ws.formulaCount,
                    isTestcom = isTc,
                    isOpm = isOpm,
                    groups = groups,
                )
            }
            return configs to totalFormulas
        }
    }

    fun findHeaderAssetIdAboveColumn(
        ws: ParsedWorksheet,
        headerRow: Int,
        photoCol: Int,
        blockStartCol: Int,
        blockEndCol: Int,
    ): Pair<String?, String?> {
        val minR = max(1, headerRow - 10)
        // Pass 0: Explicit "ODP ID" / "ODC ID" label cell
        for (r in (headerRow - 1) downTo minR) {
            for (c in blockStartCol..blockEndCol) {
                val label = ws.resolveMergedOrFilledId(r, c)
                if (label.isEmpty() || !MatchingEngine.isAssetIdLabelCell(label)) continue
                for (vc in (c + 1)..blockEndCol) {
                    val rawVal = ws.resolveMergedOrFilledId(r, vc)
                    if (rawVal.isEmpty() || rawVal == ":" || rawVal == "=") continue
                    val stripped = rawVal.replace(Regex("^[:=\\s]+"), "").trim()
                    val cleaned = MatchingEngine.stripIdLabelPrefix(stripped)
                    if (cleaned.isNotEmpty() && MatchingEngine.isValidHeaderAssetId(cleaned)) {
                        val m = ws.findMerge(r, vc)
                        val srcR = m?.minRow ?: r
                        val srcC = m?.minCol ?: vc
                        return cleaned to "${MatchingEngine.indexToColumnLetter(srcC)}$srcR"
                    }
                }
            }
        }
        // Pass 1: Directly above photo column
        for (r in (headerRow - 1) downTo minR) {
            val raw = ws.resolveMergedOrFilledId(r, photoCol)
            if (raw.isNotEmpty() && MatchingEngine.isValidHeaderAssetId(raw)) {
                val m = ws.findMerge(r, photoCol)
                val srcR = m?.minRow ?: r
                val srcC = m?.minCol ?: photoCol
                return MatchingEngine.stripIdLabelPrefix(raw) to "${MatchingEngine.indexToColumnLetter(srcC)}$srcR"
            }
        }
        // Pass 2: Any column in block
        for (r in (headerRow - 1) downTo minR) {
            for (c in blockEndCol downTo blockStartCol) {
                if (c == photoCol) continue
                val raw = ws.resolveMergedOrFilledId(r, c)
                if (raw.isNotEmpty() && MatchingEngine.isValidHeaderAssetId(raw)) {
                    val m = ws.findMerge(r, c)
                    val srcR = m?.minRow ?: r
                    val srcC = m?.minCol ?: c
                    return MatchingEngine.stripIdLabelPrefix(raw) to "${MatchingEngine.indexToColumnLetter(srcC)}$srcR"
                }
            }
        }
        return null to null
    }

    fun detectOpmHeaderGroups(ws: ParsedWorksheet): List<ColumnGroup> {
        val maxRow = min(ws.maxRow, 1000)
        val maxCol = min(ws.maxCol, 250)
        data class Section(val hdrRow: Int, val fotoCols: List<Int>, val portCols: List<Int>, val idCols: List<Int>)
        val sections = mutableListOf<Section>()
        for (r in 1..maxRow) {
            val fotoCols = mutableListOf<Int>()
            val portCols = mutableListOf<Int>()
            val idCols = mutableListOf<Int>()
            for (c in 1..maxCol) {
                val cur = ws.resolveMergedOrFilledId(r, c)
                if (cur.isEmpty()) continue
                val prev = if (r > 1) ws.resolveMergedOrFilledId(r - 1, c) else ""
                val combined = if (prev.isNotEmpty() && prev != cur) "$prev $cur" else cur
                when {
                    MatchingEngine.isFoto1550Header(cur) || (prev.isNotEmpty() && prev != cur && MatchingEngine.isFoto1550Header(combined)) ->
                        fotoCols.add(c)
                    MatchingEngine.isPortColumnHeader(cur) -> portCols.add(c)
                    MatchingEngine.isIdColumnHeader(cur) && !MatchingEngine.isAssetIdLabelCell(cur) && MatchingEngine.normId(cur) != "no" ->
                        idCols.add(c)
                }
            }
            if (fotoCols.isNotEmpty()) sections.add(Section(r, fotoCols, portCols, idCols))
        }
        if (sections.isEmpty()) return emptyList()

        val groups = mutableListOf<ColumnGroup>()
        sections.forEachIndexed { sIdx, sec ->
            val hdrR = sec.hdrRow
            val nextHdrR = sections.getOrNull(sIdx + 1)?.hdrRow
            val secStart = hdrR + 1
            val secEnd = if (nextHdrR != null) max(secStart, nextHdrR - 4) else max(secStart, ws.maxRow)
            val portSet = sec.portCols.toMutableSet()
            val idSet = sec.idCols.toMutableSet()
            for (adjR in listOf(hdrR - 1, hdrR + 1)) {
                if (adjR in 1..maxRow) {
                    for (c in 1..maxCol) {
                        val txt = ws.resolveMergedOrFilledId(adjR, c)
                        if (txt.isEmpty()) continue
                        when {
                            MatchingEngine.isPortColumnHeader(txt) -> portSet.add(c)
                            MatchingEngine.isIdColumnHeader(txt) && !MatchingEngine.isAssetIdLabelCell(txt) && MatchingEngine.normId(txt) != "no" ->
                                idSet.add(c)
                        }
                    }
                }
            }
            val sortedPorts = portSet.sorted()
            val sortedIds = idSet.sorted()
            sec.fotoCols.forEachIndexed { idx, fotoCol ->
                val prevFoto = if (idx > 0) sec.fotoCols[idx - 1] else 0
                val localPorts = sortedPorts.filter { it in (prevFoto + 1) until fotoCol }
                val localPort = localPorts.lastOrNull() ?: sortedPorts.firstOrNull()
                val localIds = sortedIds.filter { it in (prevFoto + 1) until fotoCol }
                val localId = localIds.lastOrNull()
                val blockStart = localPorts.firstOrNull() ?: localIds.firstOrNull() ?: (prevFoto + 1)
                val (assetId, assetRef) = findHeaderAssetIdAboveColumn(ws, hdrR, fotoCol, blockStart, fotoCol)
                groups.add(
                    ColumnGroup(
                        idCol = MatchingEngine.indexToColumnLetter(localId ?: localPort ?: 1),
                        portCol = localPort?.let { MatchingEngine.indexToColumnLetter(it) },
                        headerAssetId = assetId,
                        headerAssetIdRef = assetRef,
                        startRow = secStart,
                        endRow = secEnd,
                        columns = linkedMapOf("foto1550" to MatchingEngine.indexToColumnLetter(fotoCol)),
                    ),
                )
            }
        }
        return groups
    }

    fun detectHeaderRowIndex(ws: ParsedWorksheet, customKeywords: Map<String, List<String>>?): Int {
        var lastHeaderRow = 0
        val upper = min(ws.maxRow, 20)
        val maxCol = min(ws.maxCol, 40)
        for (r in 1..upper) {
            var hit = false
            for (c in 1..maxCol) {
                val s = ws.getDisplayValue(r, c)
                if (s.isNotEmpty() && (
                        MatchingEngine.isIdColumnHeader(s) ||
                            MatchingEngine.isPortColumnHeader(s) ||
                            MatchingEngine.isGenericPhotoHeader(s) ||
                            MatchingEngine.categoryForHeader(s, customKeywords) != null
                        )
                ) {
                    hit = true
                }
            }
            if (hit) lastHeaderRow = r
        }
        return lastHeaderRow
    }

    fun detectColumnGroups(
        ws: ParsedWorksheet,
        startRow: Int,
        fallbackCols: Map<String, String>,
        customKeywords: Map<String, List<String>>?,
    ): List<ColumnGroup> {
        val maxRow = ws.maxRow
        val maxCol = min(ws.maxCol, 40)
        val searchRows = ((1..10) + (max(1, startRow - 4) until max(1, startRow))).toSortedSet().toList()

        data class Hdr(val r: Int, val c: Int, val text: String)
        fun collect(rows: List<Int>): List<Hdr> {
            val out = mutableListOf<Hdr>()
            for (r in rows) {
                if (r > maxRow) continue
                for (c in 1..maxCol) {
                    val s = ws.getDisplayValue(r, c).lowercase(Locale.ROOT)
                    if (s.isNotEmpty()) out.add(Hdr(r, c, s))
                }
            }
            return out
        }

        var headers = collect(searchRows)
        var idCols = headers.filter { MatchingEngine.isIdColumnHeader(it.text) }.map { it.c }.toSortedSet().toList()
        if (idCols.isEmpty()) {
            headers = collect((1..min(maxRow, max(15, startRow))).toList())
            idCols = headers.filter { MatchingEngine.isIdColumnHeader(it.text) }.map { it.c }.toSortedSet().toList()
        }
        if (idCols.isEmpty()) {
            val cols = LinkedHashMap<String, String>()
            for (h in headers) {
                val cat = MatchingEngine.categoryForHeader(h.text, customKeywords)
                if (cat != null && cat !in cols) {
                    cols[cat] = MatchingEngine.indexToColumnLetter(h.c)
                } else if (MatchingEngine.isGenericPhotoHeader(h.text) && "foto" !in cols) {
                    cols["foto"] = MatchingEngine.indexToColumnLetter(h.c)
                }
            }
            val finalCols = if (cols.isEmpty()) fallbackCols else cols
            return listOf(ColumnGroup("A", columns = MatchingEngine.orderedCategoryMap(finalCols)))
        }

        val groups = mutableListOf<ColumnGroup>()
        idCols.forEachIndexed { idx, idCol ->
            val endCol = if (idx + 1 < idCols.size) idCols[idx + 1] else (maxCol + 1)
            var portCol: String? = null
            val bestByCat = HashMap<String, Pair<Int, Int>>()
            var foto1550Col: Pair<Int, Int>? = null
            var genericPhoto: Pair<Int, Int>? = null
            for (h in headers) {
                if (h.c <= idCol || h.c >= endCol) continue
                if (MatchingEngine.isPortColumnHeader(h.text) && portCol == null) {
                    portCol = MatchingEngine.indexToColumnLetter(h.c)
                    continue
                }
                if (MatchingEngine.isFoto1550Header(h.text)) {
                    if (foto1550Col == null || h.r > foto1550Col.first) foto1550Col = h.r to h.c
                    continue
                }
                if (MatchingEngine.isGenericPhotoHeader(h.text)) {
                    if (genericPhoto == null || h.r > genericPhoto.first) genericPhoto = h.r to h.c
                }
                val cat = MatchingEngine.categoryForHeader(h.text, customKeywords) ?: continue
                val cur = bestByCat[cat]
                if (cur == null || h.r > cur.first) bestByCat[cat] = h.r to h.c
            }
            val mapped = if (foto1550Col != null) {
                linkedMapOf("foto1550" to MatchingEngine.indexToColumnLetter(foto1550Col.second))
            } else {
                val m = LinkedHashMap<String, String>()
                bestByCat.forEach { (cat, pair) -> m[cat] = MatchingEngine.indexToColumnLetter(pair.second) }
                if (m.isEmpty() && genericPhoto != null) m["foto"] = MatchingEngine.indexToColumnLetter(genericPhoto.second)
                m
            }
            if (mapped.isNotEmpty() || idCols.size == 1) {
                groups.add(
                    ColumnGroup(
                        idCol = MatchingEngine.indexToColumnLetter(idCol),
                        portCol = portCol,
                        columns = MatchingEngine.orderedCategoryMap(mapped.ifEmpty { fallbackCols }),
                    ),
                )
            }
        }
        return groups.ifEmpty {
            listOf(
                ColumnGroup(
                    idCol = MatchingEngine.indexToColumnLetter(idCols.first()),
                    columns = MatchingEngine.orderedCategoryMap(fallbackCols),
                ),
            )
        }
    }

    fun detectHeaderCodeSlots(ws: ParsedWorksheet, offsetRows: Int = 1): List<HeaderCodeSlot> {
        val slots = mutableListOf<HeaderCodeSlot>()
        val maxRow = ws.maxRow
        val maxCol = min(ws.maxCol, 40)
        val seenAnchors = HashSet<Long>()
        for (r in 1..maxRow) {
            for (c in 1..maxCol) {
                val mHere = ws.findMerge(r, c)
                if (mHere != null && (mHere.minRow != r || mHere.minCol != c)) continue
                val code = ws.getDisplayValue(r, c)
                if (!MatchingEngine.looksLikeAssetOrPortCode(code)) continue
                val targetR = (mHere?.maxRow ?: r) + max(1, offsetRows)
                if (targetR > maxRow) continue
                val mTarget = ws.findMerge(targetR, c)
                val ancR = mTarget?.minRow ?: targetR
                val ancC = mTarget?.minCol ?: c
                val key = ParsedWorksheet.packKey(ancR, ancC)
                if (key in seenAnchors) continue
                val targetVal = ws.getDisplayValue(ancR, ancC)
                if (targetVal.isNotEmpty() && targetVal != code) continue
                val rEnd = mTarget?.maxRow ?: ancR
                val totalH = (ancR..rEnd).sumOf { ws.getRowHeightPt(it) }
                if (mTarget == null && totalH < 28.0) continue
                seenAnchors.add(key)
                slots.add(
                    HeaderCodeSlot(
                        headerRef = "${MatchingEngine.indexToColumnLetter(c)}$r",
                        code = code,
                        photoRow = ancR,
                        photoColLetter = MatchingEngine.indexToColumnLetter(ancC),
                    ),
                )
            }
        }
        return slots
    }

    fun parseRelationships(bytes: ByteArray): Map<String, String> {
        if (bytes.isEmpty()) return emptyMap()
        val map = HashMap<String, String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrEmpty() && !target.isNullOrEmpty()) {
                    map[id] = target
                }
            }
            event = parser.next()
        }
        return map
    }

    fun resolveZipPath(baseDir: String, target: String): String {
        val raw = if (target.startsWith("/")) {
            target.removePrefix("/")
        } else {
            if (baseDir.isEmpty()) target else "$baseDir/$target"
        }
        val parts = ArrayDeque<String>()
        for (seg in raw.split("/")) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(seg)
            }
        }
        return parts.joinToString("/")
    }

    fun parseCellRef(ref: String): Pair<Int, Int>? {
        val m = CELL_REF_RE.matchEntire(ref.trim()) ?: return null
        val col = MatchingEngine.columnLetterToIndex(m.groupValues[1])
        val row = m.groupValues[2].toIntOrNull() ?: return null
        return row to col
    }

    fun parseMergeRef(ref: String): MergeRange? {
        val parts = ref.split(":")
        if (parts.size != 2) return null
        val a = parseCellRef(parts[0]) ?: return null
        val b = parseCellRef(parts[1]) ?: return null
        return MergeRange(min(a.first, b.first), max(a.first, b.first), min(a.second, b.second), max(a.second, b.second))
    }

    private fun localName(rawName: String?): String {
        val n = rawName.orEmpty()
        val idx = n.indexOf(':')
        return if (idx >= 0) n.substring(idx + 1) else n
    }
}
