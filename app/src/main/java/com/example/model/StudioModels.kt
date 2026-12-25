package com.example.model

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class AssetProfile(
    val name: String,
    val defaultSheet: String,
    val keywords: Map<String, List<String>>,
    val defaultCols: Map<String, String>,
)

data class ColumnGroup(
    val idCol: String,
    val portCol: String? = null,
    val headerAssetId: String? = null,
    val headerAssetIdRef: String? = null,
    val startRow: Int? = null,
    val endRow: Int? = null,
    val columns: Map<String, String>,
)

data class SheetConfig(
    val name: String,
    val enabled: Boolean,
    val profile: String,
    val startRow: Int,
    val headerOffset: Int = 1,
    val formulaCount: Int = 0,
    val isTestcom: Boolean = false,
    val isOpm: Boolean = false,
    val groups: List<ColumnGroup>,
)

enum class MatchMode(val label: String, val shortDesc: String) {
    HEADER_CODE("1 Foto / Kode Header", "Cocok untuk ODC, ODP, Port & blok grid"),
    CATEGORY("Multi-Kategori Kolom", "Aksesoris, Label, Pondasi, Full, dll."),
}

enum class IdMode(val label: String) {
    BATCH("Batch (Excel)"),
    MANUAL("Manual ID"),
}

enum class FitMode(val label: String, val shortDesc: String) {
    STRETCH("Pas Sel", "Isi penuh batas sel"),
    FIT("Fit Utuh", "Proporsional di tengah sel"),
    FILL("Fill / Crop", "Penuh tanpa distorsi"),
}

data class ProcessingConfig(
    val matchMode: MatchMode = MatchMode.HEADER_CODE,
    val idMode: IdMode = IdMode.BATCH,
    val fitMode: FitMode = FitMode.STRETCH,
    val quality: Int = 72,
    val maxKb: Int = 90,
    val padPx: Int = 2,
    val dpiScale: Float = 1.0f,
    val autoRotateExif: Boolean = true,
    val exportCsv: Boolean = false,
    val manualIdsRaw: String = "",
)

enum class AuditStatus { OK, MISSING, ERROR }

data class AuditRow(
    val sheet: String,
    val row: Int,
    val code: String,
    val portOrCategory: String,
    val column: String,
    val status: AuditStatus,
    val detail: String,
)

enum class LogLevel { INFO, OK, WARN, ERROR, HEADER }

data class LogEntry(
    val timestamp: String,
    val level: LogLevel,
    val message: String,
)

data class IndexedPhoto(
    val uri: Uri,
    val name: String,
    val stem: String,
    val stemLower: String,
    val parentRel: String,
    val parentLower: String,
    val parentSegsLower: List<String>,
    val parentSegsNorm: List<String>,
    val lastModified: Long,
    val uniqueKey: String,
)

data class HeaderCodeSlot(
    val headerRef: String,
    val code: String,
    val photoRow: Int,
    val photoColLetter: String,
)

data class MergedBoxPx(
    val anchorRow0: Int,
    val anchorCol0: Int,
    val startRow1: Int,
    val endRow1: Int,
    val startCol1: Int,
    val endCol1: Int,
    val colWidthsPx: List<Double>,
    val rowHeightsPx: List<Double>,
    val boxW: Int,
    val boxH: Int,
    val totalW: Double,
    val totalH: Double,
)

data class AnchorMarkerData(
    val col: Int,
    val colOff: Long,
    val row: Int,
    val rowOff: Long,
)

data class TwoCellAnchorData(
    val from: AnchorMarkerData,
    val to: AnchorMarkerData,
)

data class ProcessingResult(
    val outputExcelPath: String,
    val outputExcelName: String,
    val outputCsvPath: String?,
    val outputCsvName: String?,
    val insertedCount: Int,
    val missingCount: Int,
    val errorCount: Int,
    val formulasBefore: Int,
    val formulasAfter: Int,
    val auditRows: List<AuditRow>,
) {
    val formulasIntact: Boolean get() = formulasBefore == formulasAfter
}

data class PreviewItem(
    val sheet: String,
    val row: Int,
    val col: String,
    val code: String,
    val portOrCategory: String,
    val status: AuditStatus,
    val matchedPath: String?,
    val matchedUri: Uri?,
)

data class PreviewResult(
    val totalPhotos: Int,
    val totalTargets: Int,
    val okCount: Int,
    val missingCount: Int,
    val formulasCount: Int,
    val items: List<PreviewItem>,
    val sampleExcelTargets: List<String>,
    val samplePhotoPaths: List<String>,
    val warnings: List<String>,
)

object DefaultAssetProfiles {
    val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "jfif", "bmp")
    const val DEFAULT_PAD_PX = 2

    private fun poleKeywords(): Map<String, List<String>> = linkedMapOf(
        "aksesoris" to listOf("aksesoris", "acc", "asesoris"),
        "label" to listOf("label", "label tiang", "label_tiang", "label-tiang"),
        "pondasi" to listOf("pondasi", "fondasi"),
        "full" to listOf("full", "keseluruhan", "full_keseluruhan", "full-keseluruhan"),
    )

    private fun poleDefaultCols(): Map<String, String> = linkedMapOf(
        "aksesoris" to "B",
        "label" to "C",
        "pondasi" to "D",
        "full" to "E",
    )

    fun defaults(): LinkedHashMap<String, AssetProfile> = linkedMapOf(
        "TIANG 6m" to AssetProfile("TIANG 6m", "PHOTO TIANG 6m", poleKeywords(), poleDefaultCols()),
        "TIANG 7m" to AssetProfile("TIANG 7m", "FOTO TIANG 7m", poleKeywords(), poleDefaultCols()),
        "TIANG 8m" to AssetProfile("TIANG 8m", "FOTO TIANG 8m", poleKeywords(), poleDefaultCols()),
        "TIANG 9m" to AssetProfile("TIANG 9m", "FOTO TIANG 9m", poleKeywords(), poleDefaultCols()),
        "ODC" to AssetProfile(
            name = "ODC",
            defaultSheet = "OPM ODC",
            keywords = linkedMapOf(
                "foto1550" to listOf("1550", "foto 1550", "photo 1550", "input", "port"),
                "input" to listOf("input", "input odc", "odc input", "feeder", "incoming", "in"),
                "port1" to listOf("port 1", "port1", "port_1", "port-1", "p1", "p01", "prt1"),
                "port2" to listOf("port 2", "port2", "port_2", "port-2", "p2", "p02", "prt2"),
                "port3" to listOf("port 3", "port3", "port_3", "port-3", "p3", "p03", "prt3"),
                "port4" to listOf("port 4", "port4", "port_4", "port-4", "p4", "p04", "prt4"),
                "terbuka" to listOf("terbuka", "buka", "open", "door open", "pintu buka", "odc terbuka", "dalam", "inner"),
                "tertutup" to listOf("tertutup", "tutup", "close", "closed", "door close", "pintu tutup", "odc tertutup", "luar", "outer"),
                "label" to listOf("label", "qr", "barcode", "id", "nama"),
                "full" to listOf("full", "luar", "keseluruhan", "site", "lokasi", "tertutup", "tutup", "close", "closed"),
            ),
            defaultCols = linkedMapOf("foto1550" to "E"),
        ),
        "ODP" to AssetProfile(
            name = "ODP",
            defaultSheet = "OPM ODP",
            keywords = linkedMapOf(
                "foto1550" to listOf("1550", "foto 1550", "photo 1550", "input", "port"),
                "input" to listOf("input", "input odp", "odp input", "distribusi", "incoming", "in"),
                "port1" to listOf("port 1", "port1", "port_1", "port-1", "p1", "p01", "prt1"),
                "port2" to listOf("port 2", "port2", "port_2", "port-2", "p2", "p02", "prt2"),
                "port3" to listOf("port 3", "port3", "port_3", "port-3", "p3", "p03", "prt3"),
                "port4" to listOf("port 4", "port4", "port_4", "port-4", "p4", "p04", "prt4"),
                "port5" to listOf("port 5", "port5", "port_5", "port-5", "p5", "p05", "prt5"),
                "port6" to listOf("port 6", "port6", "port_6", "port-6", "p6", "p06", "prt6"),
                "port7" to listOf("port 7", "port7", "port_7", "port-7", "p7", "p07", "prt7"),
                "port8" to listOf("port 8", "port8", "port_8", "port-8", "p8", "p08", "prt8"),
                "terbuka" to listOf("terbuka", "buka", "open", "door open", "pintu buka", "odp terbuka", "dalam", "inner"),
                "tertutup" to listOf("tertutup", "tutup", "close", "closed", "door close", "pintu tutup", "odp tertutup", "luar", "outer"),
                "label" to listOf("label", "qr", "barcode", "id", "nama"),
                "full" to listOf("full", "luar", "keseluruhan", "site", "lokasi", "tertutup", "tutup", "close", "closed"),
            ),
            defaultCols = linkedMapOf("foto1550" to "E"),
        ),
    )

    /** Serialisasi ke format JSON identik dengan profil_aset.json desktop Python v3.4. */
    fun toJson(profiles: Map<String, AssetProfile>): String {
        val root = JSONObject()
        profiles.forEach { (key, p) ->
            val obj = JSONObject()
            obj.put("default_sheet", p.defaultSheet)
            val kwObj = JSONObject()
            p.keywords.forEach { (cat, list) ->
                val arr = JSONArray()
                list.forEach { arr.put(it) }
                kwObj.put(cat, arr)
            }
            obj.put("keywords", kwObj)
            val colsObj = JSONObject()
            p.defaultCols.forEach { (cat, col) -> colsObj.put(cat, col) }
            obj.put("default_cols", colsObj)
            root.put(key, obj)
        }
        return root.toString(2)
    }

    /** Parse JSON kompatibel dengan format profil_aset.json dari versi desktop Python. */
    fun fromJson(rawJson: String): LinkedHashMap<String, AssetProfile> {
        val root = JSONObject(rawJson)
        val result = LinkedHashMap<String, AssetProfile>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val name = keys.next().trim()
            if (name.isEmpty()) continue
            val obj = root.optJSONObject(name) ?: continue
            val defaultSheet = obj.optString("default_sheet", name)
            val kwMap = LinkedHashMap<String, List<String>>()
            obj.optJSONObject("keywords")?.let { kwObj ->
                val kwKeys = kwObj.keys()
                while (kwKeys.hasNext()) {
                    val cat = kwKeys.next()
                    val arr = kwObj.optJSONArray(cat) ?: continue
                    val list = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotEmpty()) list.add(s)
                    }
                    kwMap[cat] = list
                }
            }
            val colsMap = LinkedHashMap<String, String>()
            obj.optJSONObject("default_cols")?.let { colsObj ->
                val cKeys = colsObj.keys()
                while (cKeys.hasNext()) {
                    val cat = cKeys.next()
                    val col = colsObj.optString(cat).trim().uppercase()
                    if (col.isNotEmpty()) colsMap[cat] = col
                }
            }
            result[name] = AssetProfile(name, defaultSheet, kwMap, colsMap)
        }
        return result
    }
}
