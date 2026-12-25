package com.example.engine

import com.example.model.TwoCellAnchorData
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class PendingImageInsert(
    val mediaZipPath: String,
    val jpegBytes: ByteArray,
    val row0: Int,
    val col0: Int,
    val anchor: TwoCellAnchorData,
    val imageName: String,
)

data class ManualCellInsert(
    val row1: Int,
    val col1: Int,
    val value: String,
    val defaultRowHeightPt: Double = 120.0,
)

data class SheetPatch(
    val sheetEntry: SheetEntry,
    val existingDrawingRelId: String?,
    val inserts: List<PendingImageInsert>,
    val manualCells: List<ManualCellInsert>,
)

/**
 * Surgical OOXML ZIP patcher.
 * - Menyalin SELURUH entry ZIP asli & SELURUH rumus (<f>...</f>) tanpa modifikasi byte-per-byte.
 * - Hanya menambahkan media JPEG baru, anchor TwoCellAnchor di drawing XML, rels, dan [Content_Types].xml.
 * - Tidak pernah menulis teks ke sel yang memiliki tag rumus <f>.
 */
object OoxmlPatcher {

    private const val DRAWING_REL_TYPE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing"
    private const val IMAGE_REL_TYPE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"
    private const val DRAWING_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.drawing+xml"

    fun writePatchedWorkbook(
        sourceFile: File,
        outputFile: File,
        patches: List<SheetPatch>,
    ): Pair<Int, Int> {
        val replacements = HashMap<String, ByteArray>()
        val newEntries = LinkedHashMap<String, ByteArray>()
        var formulasBefore = 0

        ZipFile(sourceFile).use { zip ->
            val allNames = zip.entries().toList().map { it.name }.toSet()
            val allEntries = OoxmlWorkbookReader.readSheetEntries(zip)
            val sharedStrings = OoxmlWorkbookReader.readSharedStrings(zip)
            for (se in allEntries) {
                formulasBefore += OoxmlWorkbookReader.parseWorksheet(zip, se, sharedStrings).formulaCount
            }

            var nextDrawingNum = findNextDrawingNumber(allNames)
            val addedDrawingOverrides = mutableListOf<String>()
            var needJpgDefault = true

            val ctBytes = zip.getEntry("[Content_Types].xml")?.let { zip.getInputStream(it).readBytes() }
            var ctXml = ctBytes?.toString(Charsets.UTF_8).orEmpty()
            if (ctXml.contains("Extension=\"jpg\"", ignoreCase = true) ||
                ctXml.contains("Extension='jpg'", ignoreCase = true)
            ) {
                needJpgDefault = false
            }

            for (patch in patches) {
                if (patch.inserts.isEmpty() && patch.manualCells.isEmpty()) continue
                val sheetPath = patch.sheetEntry.zipPath
                val sheetDir = sheetPath.substringBeforeLast("/", "")
                val sheetFileName = sheetPath.substringAfterLast("/")
                val sheetRelsPath = if (sheetDir.isEmpty()) "_rels/$sheetFileName.rels" else "$sheetDir/_rels/$sheetFileName.rels"

                val originalSheetXml = zip.getEntry(sheetPath)?.let { zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) }
                    ?: continue
                var sheetXml = originalSheetXml

                // 1) Insert manual ID cells ONLY into non-formula cells
                if (patch.manualCells.isNotEmpty()) {
                    sheetXml = insertManualCellsSafely(sheetXml, patch.manualCells)
                }

                // 2) Add TwoCellAnchor images
                if (patch.inserts.isNotEmpty()) {
                    val sheetRelsBytes = zip.getEntry(sheetRelsPath)?.let { zip.getInputStream(it).readBytes() }
                    var sheetRelsXml = sheetRelsBytes?.toString(Charsets.UTF_8) ?: emptyRelsXml()
                    val sheetRelsMap = if (sheetRelsBytes != null) {
                        OoxmlWorkbookReader.parseRelationships(sheetRelsBytes)
                    } else {
                        emptyMap()
                    }

                    val existingDrawingTarget = patch.existingDrawingRelId?.let { sheetRelsMap[it] }
                    val drawingZipPath: String
                    val isNewDrawing: Boolean
                    if (!existingDrawingTarget.isNullOrEmpty()) {
                        drawingZipPath = OoxmlWorkbookReader.resolveZipPath(sheetDir, existingDrawingTarget)
                        isNewDrawing = zip.getEntry(drawingZipPath) == null
                    } else {
                        while ("xl/drawings/drawing$nextDrawingNum.xml" in allNames ||
                            "xl/drawings/drawing$nextDrawingNum.xml" in newEntries
                        ) {
                            nextDrawingNum++
                        }
                        drawingZipPath = "xl/drawings/drawing$nextDrawingNum.xml"
                        nextDrawingNum++
                        isNewDrawing = true
                        val newRelId = nextRelId(sheetRelsXml)
                        val relTarget = "../drawings/${drawingZipPath.substringAfterLast("/")}"
                        sheetRelsXml = appendRelationship(sheetRelsXml, newRelId, DRAWING_REL_TYPE, relTarget)
                        if (sheetRelsBytes != null) {
                            replacements[sheetRelsPath] = sheetRelsXml.toByteArray(Charsets.UTF_8)
                        } else {
                            newEntries[sheetRelsPath] = sheetRelsXml.toByteArray(Charsets.UTF_8)
                        }
                        sheetXml = insertDrawingTag(sheetXml, newRelId)
                    }

                    val drawingDir = drawingZipPath.substringBeforeLast("/")
                    val drawingFile = drawingZipPath.substringAfterLast("/")
                    val drawingRelsPath = "$drawingDir/_rels/$drawingFile.rels"
                    val existingDrawingRelsBytes = zip.getEntry(drawingRelsPath)?.let { zip.getInputStream(it).readBytes() }
                    var drawingRelsXml = existingDrawingRelsBytes?.toString(Charsets.UTF_8) ?: emptyRelsXml()

                    val replacingCoords = patch.inserts.map { it.col0 to it.row0 }.toSet()
                    val existingDrawingXml = if (!isNewDrawing) {
                        zip.getEntry(drawingZipPath)?.let { zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) }
                    } else {
                        null
                    }
                    val preservedAnchors = if (!existingDrawingXml.isNullOrEmpty()) {
                        extractPreservedAnchors(existingDrawingXml, replacingCoords)
                    } else {
                        emptyList()
                    }

                    val newAnchorBlocks = mutableListOf<String>()
                    var picId = preservedAnchors.size + 1
                    for (ins in patch.inserts) {
                        newEntries[ins.mediaZipPath] = ins.jpegBytes
                        val rId = nextRelId(drawingRelsXml)
                        val relTarget = "../media/${ins.mediaZipPath.substringAfterLast("/")}"
                        drawingRelsXml = appendRelationship(drawingRelsXml, rId, IMAGE_REL_TYPE, relTarget)
                        newAnchorBlocks.add(buildTwoCellAnchorXml(ins.anchor, picId++, ins.imageName, rId))
                    }

                    val fullDrawingXml = buildDrawingDocument(preservedAnchors + newAnchorBlocks)
                    if (isNewDrawing) {
                        newEntries[drawingZipPath] = fullDrawingXml.toByteArray(Charsets.UTF_8)
                        addedDrawingOverrides.add("/$drawingZipPath")
                    } else {
                        replacements[drawingZipPath] = fullDrawingXml.toByteArray(Charsets.UTF_8)
                    }
                    if (existingDrawingRelsBytes != null) {
                        replacements[drawingRelsPath] = drawingRelsXml.toByteArray(Charsets.UTF_8)
                    } else {
                        newEntries[drawingRelsPath] = drawingRelsXml.toByteArray(Charsets.UTF_8)
                    }
                }

                if (sheetXml != originalSheetXml) {
                    replacements[sheetPath] = sheetXml.toByteArray(Charsets.UTF_8)
                }
            }

            if (ctXml.isNotEmpty() && (needJpgDefault || addedDrawingOverrides.isNotEmpty())) {
                if (needJpgDefault && !ctXml.contains("Extension=\"jpg\"", ignoreCase = true)) {
                    ctXml = insertBeforeClosing(
                        ctXml,
                        "</Types>",
                        """<Default Extension="jpg" ContentType="image/jpeg"/>""",
                    )
                }
                for (partName in addedDrawingOverrides) {
                    if (!ctXml.contains("""PartName="$partName"""")) {
                        ctXml = insertBeforeClosing(
                            ctXml,
                            "</Types>",
                            """<Override PartName="$partName" ContentType="$DRAWING_CONTENT_TYPE"/>""",
                        )
                    }
                }
                replacements["[Content_Types].xml"] = ctXml.toByteArray(Charsets.UTF_8)
            }

            outputFile.parentFile?.mkdirs()
            ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
                val written = HashSet<String>()
                val enumEntries = zip.entries()
                while (enumEntries.hasMoreElements()) {
                    val entry = enumEntries.nextElement()
                    val name = entry.name
                    if (!written.add(name)) continue
                    val outEntry = ZipEntry(name)
                    zos.putNextEntry(outEntry)
                    val replaced = replacements[name]
                    if (replaced != null) {
                        zos.write(replaced)
                    } else {
                        zip.getInputStream(entry).use { it.copyTo(zos) }
                    }
                    zos.closeEntry()
                }
                for ((name, bytes) in newEntries) {
                    if (!written.add(name)) continue
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
        }

        // Strict post-save formula verification!
        var formulasAfter = 0
        ZipFile(outputFile).use { zip ->
            val allEntries = OoxmlWorkbookReader.readSheetEntries(zip)
            val sharedStrings = OoxmlWorkbookReader.readSharedStrings(zip)
            for (se in allEntries) {
                formulasAfter += OoxmlWorkbookReader.parseWorksheet(zip, se, sharedStrings).formulaCount
            }
        }
        return formulasBefore to formulasAfter
    }

    private fun findNextDrawingNumber(allNames: Set<String>): Int {
        var maxNum = 0
        val re = Regex("^xl/drawings/drawing(\\d+)\\.xml$")
        for (n in allNames) {
            re.matchEntire(n)?.groupValues?.get(1)?.toIntOrNull()?.let {
                if (it > maxNum) maxNum = it
            }
        }
        return maxNum + 1
    }

    private fun emptyRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"></Relationships>"""

    private fun nextRelId(relsXml: String): String {
        val re = Regex("""Id=["']rId(\d+)["']""")
        var maxId = 0
        re.findAll(relsXml).forEach { m ->
            m.groupValues[1].toIntOrNull()?.let { if (it > maxId) maxId = it }
        }
        return "rId${maxId + 1}"
    }

    private fun appendRelationship(relsXml: String, id: String, type: String, target: String): String {
        val tag = """<Relationship Id="$id" Type="$type" Target="${escapeXml(target)}"/>"""
        return insertBeforeClosing(relsXml, "</Relationships>", tag)
    }

    private fun insertDrawingTag(sheetXml: String, relId: String): String {
        if (sheetXml.contains("<drawing ") || sheetXml.contains("<drawing>")) return sheetXml
        var xml = sheetXml
        val wsIdx = xml.indexOf("<worksheet")
        if (wsIdx >= 0) {
            val wsEnd = xml.indexOf(">", wsIdx)
            if (wsEnd > wsIdx) {
                val openTag = xml.substring(wsIdx, wsEnd)
                if (!openTag.contains("xmlns:r=") && !openTag.endsWith("/")) {
                    xml = xml.substring(0, wsEnd) +
                        """ xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"""" +
                        xml.substring(wsEnd)
                }
            }
        }
        val tag = """<drawing r:id="$relId"/>"""
        val orderedAfter = listOf(
            "<legacyDrawing", "<legacyDrawingHF", "<drawingHF", "<picture",
            "<oleObjects", "<controls", "<webPublishItems", "<tableParts", "<extLst", "</worksheet>",
        )
        for (marker in orderedAfter) {
            val idx = xml.indexOf(marker)
            if (idx >= 0) {
                return xml.substring(0, idx) + tag + xml.substring(idx)
            }
        }
        return xml
    }

    private fun insertManualCellsSafely(sheetXml: String, inserts: List<ManualCellInsert>): String {
        var xml = sheetXml
        val endSheetData = xml.indexOf("</sheetData>")
        if (endSheetData < 0) return xml
        val rowBlocks = StringBuilder()
        for (ins in inserts) {
            val ref = "${MatchingEngine.indexToColumnLetter(ins.col1)}${ins.row1}"
            // Never overwrite an existing cell ref (especially formula cells!)
            if (xml.contains("""r="$ref"""") || xml.contains("""r='$ref'""")) continue
            val rowHeader = """<row r="${ins.row1}" ht="${ins.defaultRowHeightPt}" customHeight="1">"""
            val cellXml = """<c r="$ref" t="inlineStr"><is><t>${escapeXml(ins.value)}</t></is></c>"""
            rowBlocks.append(rowHeader).append(cellXml).append("</row>")
        }
        if (rowBlocks.isEmpty()) return xml
        return xml.substring(0, endSheetData) + rowBlocks.toString() + xml.substring(endSheetData)
    }

    private fun extractPreservedAnchors(drawingXml: String, replacingCoords: Set<Pair<Int, Int>>): List<String> {
        val anchorRe = Regex("""<xdr:(?:twoCellAnchor|oneCellAnchor|absoluteAnchor)[\s\S]*?</xdr:(?:twoCellAnchor|oneCellAnchor|absoluteAnchor)>""")
        val colRe = Regex("""<xdr:from>[\s\S]*?<xdr:col>(\d+)</xdr:col>""")
        val rowRe = Regex("""<xdr:from>[\s\S]*?<xdr:row>(\d+)</xdr:row>""")
        val kept = mutableListOf<String>()
        anchorRe.findAll(drawingXml).forEach { match ->
            val block = match.value
            val col = colRe.find(block)?.groupValues?.get(1)?.toIntOrNull()
            val row = rowRe.find(block)?.groupValues?.get(1)?.toIntOrNull()
            if (col != null && row != null && (col to row) in replacingCoords) {
                return@forEach
            }
            kept.add(block)
        }
        return kept
    }

    private fun buildTwoCellAnchorXml(
        anchor: TwoCellAnchorData,
        picId: Int,
        imageName: String,
        relId: String,
    ): String {
        val safeName = escapeXml(imageName)
        return buildString {
            append("""<xdr:twoCellAnchor editAs="twoCell">""")
            append("""<xdr:from>""")
            append("""<xdr:col>${anchor.from.col}</xdr:col><xdr:colOff>${anchor.from.colOff}</xdr:colOff>""")
            append("""<xdr:row>${anchor.from.row}</xdr:row><xdr:rowOff>${anchor.from.rowOff}</xdr:rowOff>""")
            append("""</xdr:from>""")
            append("""<xdr:to>""")
            append("""<xdr:col>${anchor.to.col}</xdr:col><xdr:colOff>${anchor.to.colOff}</xdr:colOff>""")
            append("""<xdr:row>${anchor.to.row}</xdr:row><xdr:rowOff>${anchor.to.rowOff}</xdr:rowOff>""")
            append("""</xdr:to>""")
            append("""<xdr:pic>""")
            append("""<xdr:nvPicPr><xdr:cNvPr id="$picId" name="$safeName"/><xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr></xdr:nvPicPr>""")
            append("""<xdr:blipFill><a:blip r:embed="$relId"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>""")
            append("""<xdr:spPr><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></xdr:spPr>""")
            append("""</xdr:pic>""")
            append("""<xdr:clientData/>""")
            append("""</xdr:twoCellAnchor>""")
        }
    }

    private fun buildDrawingDocument(anchors: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" """)
        append("""xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """)
        append("""xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        anchors.forEach { append(it) }
        append("""</xdr:wsDr>""")
    }

    private fun insertBeforeClosing(xml: String, closingTag: String, insertion: String): String {
        val idx = xml.lastIndexOf(closingTag)
        return if (idx >= 0) {
            xml.substring(0, idx) + insertion + xml.substring(idx)
        } else {
            xml + insertion
        }
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
