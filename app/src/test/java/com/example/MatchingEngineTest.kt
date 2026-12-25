package com.example

import android.net.Uri
import com.example.engine.MatchingEngine
import com.example.model.DefaultAssetProfiles
import com.example.model.IndexedPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MatchingEngineTest {

    @Test
    fun matchesIdBoundary_blocksChildSuffix() {
        val target = MatchingEngine.normId("W1_BLA_001")
        assertTrue(MatchingEngine.matchesIdBoundary("W1_BLA_001_input.jpg", target))
        assertTrue(MatchingEngine.matchesIdBoundary("folder/W1-BLA-001/P1.jpg", target))
        assertFalse(MatchingEngine.matchesIdBoundary("W1_BLA_001_L1.jpg", target))
        assertFalse(MatchingEngine.matchesIdBoundary("W1_BLA_001-L2/input.jpg", target))
    }

    @Test
    fun matchesPortToken_blocksPrefixCollision() {
        assertTrue(MatchingEngine.matchesPortToken("P1", "1"))
        assertTrue(MatchingEngine.matchesPortToken("port-01", "1"))
        assertFalse(MatchingEngine.matchesPortToken("P10", "1"))
        assertFalse(MatchingEngine.matchesPortToken("P11", "1"))
    }

    @Test
    fun chooseBestPhotoByHeaderCode_selectsExactPortAndSkipsChild() {
        fun photo(parent: String, stem: String) = IndexedPhoto(
            uri = Uri.parse("content://test/$parent/$stem.jpg"),
            name = "$stem.jpg",
            stem = stem,
            stemLower = stem.lowercase(),
            parentRel = parent,
            parentLower = parent.lowercase(),
            parentSegsLower = parent.lowercase().split("/"),
            parentSegsNorm = parent.split("/").map { MatchingEngine.normId(it) },
            lastModified = 100L,
            uniqueKey = "$parent/$stem.jpg",
        )

        val index = listOf(
            photo("ODP_01", "ODP_01_P10"),
            photo("ODP_01_L1", "ODP_01_L1_P1"),
            photo("ODP_01", "ODP_01_P1"),
        )
        val picked = MatchingEngine.chooseBestPhotoByHeaderCode(index, "ODP_01", "PORT 1", emptySet())
        assertNotNull(picked)
        assertEquals("ODP_01_P1", picked?.stem)
    }

    @Test
    fun sheetClassification_handlesTestcomAndOpm() {
        assertTrue(MatchingEngine.isTestcomSheetName("TESTCOM ODP"))
        assertTrue(MatchingEngine.isTestcomSheetName("tcom_area1"))
        assertNull(MatchingEngine.getOpmSheetAssetType("TESTCOM ODP"))
        assertEquals("ODC", MatchingEngine.getOpmSheetAssetType("OPM ODC"))
        assertEquals("ODP", MatchingEngine.getOpmSheetAssetType("OPM ODP Area 2"))
    }

    @Test
    fun foto1550Header_excludesMeasurementColumns() {
        assertTrue(MatchingEngine.isFoto1550Header("FOTO 1550"))
        assertTrue(MatchingEngine.isFoto1550Header("Photo 1550nm"))
        assertFalse(MatchingEngine.isFoto1550Header("REDAMAN 1550 dBm"))
        assertFalse(MatchingEngine.isFoto1550Header("Nilai OPM 1550"))
    }

    @Test
    fun columnConversion_roundTrips() {
        assertEquals(1, MatchingEngine.columnLetterToIndex("A"))
        assertEquals(27, MatchingEngine.columnLetterToIndex("AA"))
        assertEquals("AA", MatchingEngine.indexToColumnLetter(27))
        assertEquals("E", MatchingEngine.indexToColumnLetter(5))
    }

    @Test
    fun excelColWidthCharsToPx_matchesOoxmlFormula() {
        val px = MatchingEngine.excelColWidthCharsToPx(10.0)
        assertTrue(px >= 70.0 && px <= 80.0)
    }

    @Test
    fun assetProfiles_jsonRoundTrip() {
        val defaults = DefaultAssetProfiles.defaults()
        val json = DefaultAssetProfiles.toJson(defaults)
        val restored = DefaultAssetProfiles.fromJson(json)
        assertEquals(defaults.size, restored.size)
        assertEquals(defaults["ODP"]?.defaultCols, restored["ODP"]?.defaultCols)
    }

    @Test
    fun githubReleaseChecker_normalizesAndComparesVersions() {
        assertEquals(
            "user/foto-tiang",
            com.example.engine.GitHubReleaseChecker.normalizeRepo("https://github.com/user/foto-tiang.git/"),
        )
        assertTrue(com.example.engine.GitHubReleaseChecker.isVersionNewer("v1.0.5", "1.0"))
        assertTrue(com.example.engine.GitHubReleaseChecker.isVersionNewer("v2.0", "1.9.9"))
        assertFalse(com.example.engine.GitHubReleaseChecker.isVersionNewer("v1.0.0", "1.0"))
        assertFalse(com.example.engine.GitHubReleaseChecker.isVersionNewer("v0.9.9", "1.0"))
    }

    @Test
    fun ooxmlReaderAndPatcher_cleansTextAddsXmlnsRAndPreservesFormulas() {
        val tmpDir = java.nio.file.Files.createTempDirectory("ft_test").toFile()
        try {
            val src = java.io.File(tmpDir, "src.xlsx")
            val out = java.io.File(tmpDir, "out.xlsx")
            java.util.zip.ZipOutputStream(java.io.FileOutputStream(src)).use { zos ->
                fun put(name: String, xml: String) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(xml.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "[Content_Types].xml",
                    """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/></Types>""",
                )
                put(
                    "xl/workbook.xml",
                    """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="OPM ODP" sheetId="1" r:id="rId1"/></sheets></workbook>""",
                )
                put(
                    "xl/_rels/workbook.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""",
                )
                put(
                    "xl/sharedStrings.xml",
                    """<?xml version="1.0" encoding="UTF-8"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>ODP_01</t><rPh><t>IGNORED</t></rPh></si></sst>""",
                )
                // Deliberately omit xmlns:r on <worksheet> and include NBSP/ZWSP in inlineStr + a formula cell
                put(
                    "xl/worksheets/sheet1.xml",
                    """<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="inlineStr"><is><t>&#x00A0;PORT&#x200B; 1&#xFEFF;</t></is></c><c r="C1"><f>SUM(1,2)</f><v>3</v></c></row></sheetData></worksheet>""",
                )
            }

            java.util.zip.ZipFile(src).use { zip ->
                val entries = com.example.engine.OoxmlWorkbookReader.readSheetEntries(zip)
                val sst = com.example.engine.OoxmlWorkbookReader.readSharedStrings(zip)
                assertEquals(listOf("ODP_01"), sst)
                val ws = com.example.engine.OoxmlWorkbookReader.parseWorksheet(zip, entries.first(), sst)
                assertEquals("ODP_01", ws.getDisplayValue(1, 1))
                assertEquals("PORT 1", ws.getDisplayValue(1, 2))
                assertEquals(1, ws.formulaCount)

                val anchor = com.example.model.TwoCellAnchorData(
                    from = com.example.model.AnchorMarkerData(0, 0L, 1, 0L),
                    to = com.example.model.AnchorMarkerData(1, 0L, 2, 0L),
                )
                val patch = com.example.engine.SheetPatch(
                    sheetEntry = entries.first(),
                    existingDrawingRelId = null,
                    inserts = listOf(
                        com.example.engine.PendingImageInsert(
                            mediaZipPath = "xl/media/test.jpg",
                            jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()),
                            row0 = 1,
                            col0 = 0,
                            anchor = anchor,
                            imageName = "ODP_01",
                        ),
                    ),
                    manualCells = emptyList(),
                )
                val (before, after) = com.example.engine.OoxmlPatcher.writePatchedWorkbook(src, out, listOf(patch))
                assertEquals(1, before)
                assertEquals(1, after)
            }

            java.util.zip.ZipFile(out).use { zip ->
                val patchedSheet = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).readBytes().toString(Charsets.UTF_8)
                assertTrue(patchedSheet.contains("""xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships""""))
                assertTrue(patchedSheet.contains("<drawing r:id="))
                assertTrue(patchedSheet.contains("<f>SUM(1,2)</f>"))
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun compressToJpeg_decodesValidImageWithoutThrowing() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val tmpDir = java.nio.file.Files.createTempDirectory("ft_img_test").toFile()
        try {
            val imgFile = java.io.File(tmpDir, "sample.jpg")
            val bmp = android.graphics.Bitmap.createBitmap(200, 120, android.graphics.Bitmap.Config.ARGB_8888)
            java.io.FileOutputStream(imgFile).use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
            }
            bmp.recycle()

            val res = com.example.engine.PhotoProcessor.compressToJpeg(
                context = context,
                imageUri = Uri.fromFile(imgFile),
                boxW = 100,
                boxH = 80,
                fitMode = com.example.model.FitMode.FIT,
                quality = 75,
                maxBytes = 90_000,
                autoRotateExif = true,
            )
            assertTrue(res.jpegBytes.isNotEmpty())
            assertTrue(res.displayW in 1..100)
            assertTrue(res.displayH in 1..80)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
