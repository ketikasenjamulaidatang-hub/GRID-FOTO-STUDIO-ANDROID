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
}
