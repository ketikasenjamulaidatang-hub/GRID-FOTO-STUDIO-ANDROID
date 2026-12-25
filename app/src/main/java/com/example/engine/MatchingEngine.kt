package com.example.engine

import com.example.model.AnchorMarkerData
import com.example.model.AssetProfile
import com.example.model.FitMode
import com.example.model.IndexedPhoto
import com.example.model.MergedBoxPx
import com.example.model.TwoCellAnchorData
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.truncate

/**
 * Port Kotlin setia dari algoritma pencocokan kode/ID/port aman-batas,
 * deteksi header Excel, dan kalkulasi TwoCellAnchor OOXML dari Foto Tiang Studio v3.4.
 */
object MatchingEngine {

    private const val EMU_PER_PX = 9525.0

    val ID_HEADER_KEYS = setOf(
        "idtiang", "kodetiang", "notiang", "nomortiang",
        "idpole", "poleid", "kodepole",
        "idodc", "kodeodc", "odcid", "namaodc", "noodc",
        "idodp", "kodeodp", "odpid", "namaodp", "noodp",
        "siteid", "idaset", "idasset", "kodeaset", "kodeasset",
        "id", "kode", "code",
    )

    val PORT_HEADER_KEYS = setOf(
        "port", "namaport", "portname", "noport", "nomorport", "kodeport",
        "ketport", "keteranganport", "portodc", "portodp",
        "portsplitter", "splitter", "core", "nocore", "channel", "slot",
    )

    val PREFERRED_CAT_ORDER = listOf(
        "foto1550", "input", "port1", "port2", "port3", "port4", "port5", "port6", "port7", "port8",
        "aksesoris", "terbuka", "tertutup", "label", "pondasi", "full", "foto",
    )

    private val CHILD_SUFFIX_RE = Regex("^l\\d+$", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_RE = Regex("[^A-Za-z0-9]")
    private val SEP_SPLIT_RE = Regex("[\\s,;]+")
    private val UNSAFE_TOKEN_RE = Regex("[^A-Za-z0-9_-]")
    private val TESTCOM_RE = Regex("\\btest\\s*[-_]?\\s*com", RegexOption.IGNORE_CASE)
    private val TCOM_RE = Regex("(?:^|[^a-z0-9])tcom(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
    private val OPM_ODC_RE = Regex("\\bopm\\b.*\\bodc\\b", RegexOption.IGNORE_CASE)
    private val OPM_ODP_RE = Regex("\\bopm\\b.*\\bodp\\b", RegexOption.IGNORE_CASE)
    private val DB_RE = Regex("\\bdb\\b", RegexOption.IGNORE_CASE)
    private val LABEL_PREFIX_RE = Regex(
        "^(?:(?:id|kode|nama|no\\.?)\\s*(?:odc|odp|aset|asset)?|(?:odc|odp)\\s*(?:id|kode|nama|no\\.?))\\s*[:=\\-–—]\\s*",
        RegexOption.IGNORE_CASE,
    )
    private val LABEL_SPACE_PREFIX_RE = Regex("^(?:id|kode|nama)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val WAVELENGTH_ONLY_RE = Regex("^(?:1310|1490|1550)\\s*(?:nm)?$", RegexOption.IGNORE_CASE)
    private val INPUT_ONLY_RE = Regex("^(?:input|incoming|in|feeder|distribusi)$", RegexOption.IGNORE_CASE)
    private val PORT_ONLY_RE = Regex("^(?:port|prt|p)\\s*[-_:#.]?\\s*\\d{1,3}$", RegexOption.IGNORE_CASE)
    private val NUMBER_ONLY_RE = Regex("^\\d+(?:[.,]\\d+)?$")
    private val ASSET_PREFIX_RE = Regex("(?:^|[^a-z0-9])(?:odc|odp|otb|hh|wi)(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
    private val CODE_PREFIX_RE = Regex("\\b(odc|odp|port|otb|hh|tiang|pole|splitter|core)\\b", RegexOption.IGNORE_CASE)
    private val SHORT_ALNUM_CODE_RE = Regex("^[a-z]{1,4}\\d+$", RegexOption.IGNORE_CASE)
    private val INPUT_TOKEN_RE = Regex("(?:^|[^a-z0-9])(?:input|incoming|feeder|distribusi|in)(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
    private val INPUT_SUFFIX_RE = Regex("(?:^|[\\s_\\-.])(?:input|incoming|in)(?:[\\s_\\-.]*(?:odc|odp))?$", RegexOption.IGNORE_CASE)
    private val PORT_EXTRACT_RE = Regex("(?:^|[^a-z0-9])(?:port|prt|p)\\s*[-_:#.]?\\s*0*(\\d{1,3})(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
    private val PURE_PORT_NUM_RE = Regex("^0*(\\d{1,3})$")
    private val PORT_1_8_RE = Regex("(?:^|[^a-z0-9])(?:port|prt|p)\\s*[-_:#.]?\\s*0*([1-8])(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
    private val PORT_TAG_TAIL_RE = Regex("(?:[-_\\s/]+)(?:(?:input|incoming|in)(?:\\s*(?:odc|odp))?|(?:port|prt|p)\\s*[-_:#.]?\\s*\\d{1,3})$", RegexOption.IGNORE_CASE)
    private val STEM_PORT_END_RE = Regex("(?:^|[\\s_\\-.])(?:port|prt|p)\\s*[-_:#.]?\\s*\\d{1,3}$", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_SPLIT_RE = Regex("[^a-z0-9]+")
    private val SPACE_SEP_RE = Regex("[\\s_\\-]+")
    private val UNDERSCORE_DASH_RE = Regex("[_\\-]+")
    private val METER_PROFILE_RE = Regex("(\\d+)m")
    private val DIGIT_RE = Regex("\\d")

    fun normId(text: String?): String = NON_ALNUM_RE.replace(text ?: "", "").lowercase(Locale.ROOT)

    fun isFormulaString(value: String?): Boolean = value?.trim()?.startsWith("=") == true

    fun parseManualIds(raw: String): List<String> {
        val result = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (part in SEP_SPLIT_RE.split(raw.trim())) {
            val v = part.trim()
            if (v.isNotEmpty() && seen.add(v)) result.add(v)
        }
        return result
    }

    fun sanitizeToken(raw: String?): String = UNSAFE_TOKEN_RE.replace(raw.orEmpty().ifEmpty { "img" }, "_")

    fun columnLetterToIndex(colLetter: String): Int {
        var idx = 0
        for (ch in colLetter.trim().uppercase(Locale.ROOT)) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            }
        }
        return max(1, idx)
    }

    fun indexToColumnLetter(colIdx1Based: Int): String {
        var n = max(1, colIdx1Based)
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    fun isIdColumnHeader(rawValue: String): Boolean {
        val n = normId(rawValue)
        if (n.isEmpty()) return false
        return n in ID_HEADER_KEYS ||
            n.startsWith("idtiang") || n.startsWith("idodc") || n.startsWith("idodp") ||
            n.startsWith("kodeodc") || n.startsWith("kodeodp") || n.startsWith("kodetiang") ||
            n.startsWith("idpole") || n.startsWith("kodeaset") || n.startsWith("idaset")
    }

    fun isPortColumnHeader(rawValue: String): Boolean {
        val n = normId(rawValue)
        if (n.isEmpty()) return false
        return n in PORT_HEADER_KEYS ||
            n.startsWith("namaport") || n.startsWith("noport") ||
            n.startsWith("portodc") || n.startsWith("portodp") || n.startsWith("kodeport")
    }

    fun isTestcomSheetName(sheetName: String): Boolean {
        val raw = sheetName.lowercase(Locale.ROOT)
        val n = normId(sheetName)
        if (n.isEmpty()) return false
        return "testcom" in n || "testcomm" in n || TESTCOM_RE.containsMatchIn(raw) || TCOM_RE.containsMatchIn(raw)
    }

    fun getOpmSheetAssetType(sheetName: String): String? {
        if (isTestcomSheetName(sheetName)) return null
        val raw = sheetName.lowercase(Locale.ROOT)
        val n = normId(sheetName)
        if (n.isEmpty()) return null
        if ("opmodc" in n || OPM_ODC_RE.containsMatchIn(raw)) return "ODC"
        if ("opmodp" in n || OPM_ODP_RE.containsMatchIn(raw)) return "ODP"
        return null
    }

    fun isOpmAssetSheetName(sheetName: String): Boolean = getOpmSheetAssetType(sheetName) != null

    fun isFoto1550Header(rawValue: String): Boolean {
        val raw = rawValue.lowercase(Locale.ROOT)
        val n = normId(rawValue)
        if (n.isEmpty() || "1550" !in n) return false
        val badTerms = listOf("dbm", "redaman", "loss", "power", "nilai", "hasil", "ukur", "opmtest", "test")
        if (badTerms.any { it in n } || DB_RE.containsMatchIn(raw)) return false
        val goodTerms = listOf("foto", "photo", "gambar", "img", "eviden", "dokumentasi")
        return n in setOf("foto1550", "photo1550", "foto1550nm", "photo1550nm") ||
            "foto1550" in n || "photo1550" in n || goodTerms.any { it in n }
    }

    fun isAssetIdLabelCell(rawValue: String): Boolean =
        normId(rawValue) in setOf("odpid", "idodp", "kodeodp", "namaodp", "odcid", "idodc", "kodeodc", "namaodc")

    fun isGenericPhotoHeader(rawValue: String): Boolean {
        if (isFoto1550Header(rawValue)) return true
        val n = normId(rawValue)
        return n in setOf("foto", "photo", "gambar", "image", "dokumentasi") ||
            n.startsWith("fotoodc") || n.startsWith("fotoodp") || n.startsWith("fotoport") ||
            n.startsWith("photoodc") || n.startsWith("photoodp") || n.startsWith("photoport")
    }

    fun stripIdLabelPrefix(rawValue: String): String {
        var v = rawValue.trim()
        if (v.isEmpty()) return ""
        v = LABEL_PREFIX_RE.replace(v, "")
        val m = LABEL_SPACE_PREFIX_RE.matchEntire(v)
        if (m != null && DIGIT_RE.containsMatchIn(m.groupValues[1])) {
            v = m.groupValues[1]
        }
        return v.trim()
    }

    fun isValidHeaderAssetId(rawValue: String): Boolean {
        val v = stripIdLabelPrefix(rawValue)
        if (v.length < 3 || v.length > 64 || v.startsWith("=")) return false
        val lower = v.lowercase(Locale.ROOT)
        if (normId(v).isEmpty()) return false
        if (isIdColumnHeader(rawValue) || isPortColumnHeader(rawValue) ||
            isFoto1550Header(rawValue) || isGenericPhotoHeader(rawValue) || isTestcomSheetName(rawValue)
        ) return false
        val skips = listOf("opm odc", "opm odp", "total port", "dokumentasi", "lampiran", "redaman", "dbm", "keterangan", "nama port", "rekap")
        if (skips.any { it in lower }) return false
        if (WAVELENGTH_ONLY_RE.matches(v) || INPUT_ONLY_RE.matches(v) || PORT_ONLY_RE.matches(v) || NUMBER_ONLY_RE.matches(v)) {
            return false
        }
        val hasDigit = DIGIT_RE.containsMatchIn(v)
        val hasPrefix = ASSET_PREFIX_RE.containsMatchIn(v)
        return hasDigit && (hasPrefix || v.any { it == '-' || it == '_' || it == '.' || it == '/' })
    }

    fun looksLikeAssetOrPortCode(rawValue: String): Boolean {
        val v = rawValue.trim()
        if (v.length < 2 || v.length > 64 || v.startsWith("=")) return false
        val lower = v.lowercase(Locale.ROOT)
        if (listOf("dokumentasi foto", "lampiran foto", "rekap").any { it in lower }) return false
        if (lower in setOf("no", "no.", "id", "kode", "nama", "keterangan", "catatan", "status", "tanggal")) return false
        val hasDigit = DIGIT_RE.containsMatchIn(v)
        val hasPrefix = CODE_PREFIX_RE.containsMatchIn(v)
        return hasDigit && (hasPrefix || v.any { it == '-' || it == '_' || it == '.' || it == '/' } || SHORT_ALNUM_CODE_RE.matches(v))
    }

    fun isInputToken(rawValue: String?): Boolean {
        val v = rawValue?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return v.isNotEmpty() && INPUT_TOKEN_RE.containsMatchIn(v)
    }

    fun matchesInputSuffix(stem: String): Boolean {
        val clean = stem.trim().lowercase(Locale.ROOT)
        return clean.isNotEmpty() && INPUT_SUFFIX_RE.containsMatchIn(clean)
    }

    fun extractPortNumber(rawValue: String?): String? {
        val v = rawValue?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (v.isEmpty()) return null
        PORT_EXTRACT_RE.find(v)?.let { return it.groupValues[1] }
        PURE_PORT_NUM_RE.matchEntire(v)?.let { return it.groupValues[1] }
        return null
    }

    fun matchesPortToken(rawText: String, portNum: String): Boolean {
        if (rawText.isEmpty() || portNum.isEmpty()) return false
        val esc = Regex.escape(portNum)
        val r1 = Regex("(?:^|[^a-z0-9])(?:port|prt|p)\\s*[-_:#.]?\\s*0*$esc(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
        if (r1.containsMatchIn(rawText)) return true
        val r2 = Regex("(?:^|[-_\\s/])0*$esc(?:$|[-_\\s/.])", RegexOption.IGNORE_CASE)
        return r2.containsMatchIn(rawText)
    }

    fun matchesPortSuffix(stem: String, portNum: String): Boolean {
        val clean = stem.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || portNum.isEmpty()) return false
        val esc = Regex.escape(portNum)
        val r = Regex("(?:^|[\\s_\\-.])(?:port|prt|p)?\\s*[-_:#.]?\\s*0*$esc$", RegexOption.IGNORE_CASE)
        return r.containsMatchIn(clean)
    }

    fun categoryForHeader(rawValue: String, customKeywords: Map<String, List<String>>? = null): String? {
        val value = rawValue.trim().lowercase(Locale.ROOT)
        if (value.isEmpty()) return null
        if (isFoto1550Header(rawValue)) return "foto1550"
        if (isPortColumnHeader(rawValue)) return null
        val tokens = NON_ALNUM_SPLIT_RE.split(value).filter { it.isNotEmpty() }
        PORT_1_8_RE.find(value)?.let { return "port${it.groupValues[1]}" }
        if ("input" in tokens || "in" in tokens || "incoming" in tokens || "input" in value) return "input"
        if (listOf("terbuka", "pintu buka", "door open", "buka", "open").any { it in value }) return "terbuka"
        if (listOf("tertutup", "pintu tutup", "door close", "tutup", "closed", "close").any { it in value }) return "tertutup"
        if (listOf("aksesoris", "asesoris", "accessories", "splitter", "panel", "dalam").any { it in value } || "acc" in tokens) return "aksesoris"
        if (listOf("pondasi", "fondasi", "foundation", "pedestal", "klem", "mounting").any { it in value }) return "pondasi"
        if (listOf("full", "keseluruhan", "overall", "luar", "lokasi").any { it in value }) return "full"
        if (listOf("label", "qr", "barcode").any { it in value }) return "label"
        customKeywords?.forEach { (cat, kws) ->
            if (cat !in PREFERRED_CAT_ORDER) {
                if (cat.lowercase(Locale.ROOT) in value || kws.any { it.isNotEmpty() && it.lowercase(Locale.ROOT) in value }) {
                    return cat
                }
            }
        }
        return null
    }

    fun scoreSheetNameForProfile(sheetName: String, profileKey: String): Int {
        if (isTestcomSheetName(sheetName)) return 0
        val sNorm = normId(sheetName)
        val pNorm = normId(profileKey)
        if (sNorm.isEmpty() || pNorm.isEmpty()) return 0
        val opmType = getOpmSheetAssetType(sheetName)
        if (opmType != null && normId(opmType) == pNorm) {
            return if (sNorm in setOf("opm$pNorm", "fotoopm$pNorm", "photoopm$pNorm")) 130 else 125
        }
        if (sNorm in setOf("opm$pNorm", "fotoopm$pNorm", "photoopm$pNorm")) return 120
        if (sNorm in setOf("foto$pNorm", "photo$pNorm")) return 100
        if (sNorm == pNorm) return 90
        if (pNorm in sNorm) return 75
        METER_PROFILE_RE.find(pNorm)?.let { m ->
            val digits = m.groupValues[1]
            val r = Regex("(?:^|[^0-9])${digits}m(?:$|[^a-z0-9])", RegexOption.IGNORE_CASE)
            if (r.containsMatchIn(sheetName.lowercase(Locale.ROOT))) return 65
        }
        return 0
    }

    fun detectBestProfile(sheetName: String, profiles: Map<String, AssetProfile>): String {
        if (profiles.isEmpty()) return "ODP"
        var bestKey = profiles.keys.first()
        var bestScore = -1
        for ((key, cfg) in profiles) {
            val defaultSheetBonus = if (!isTestcomSheetName(sheetName) && normId(sheetName) == normId(cfg.defaultSheet)) 110 else 0
            val score = max(scoreSheetNameForProfile(sheetName, key), defaultSheetBonus)
            if (score > bestScore) {
                bestScore = score
                bestKey = key
            }
        }
        return bestKey
    }

    fun orderedCategoryMap(raw: Map<String, String>): LinkedHashMap<String, String> {
        val ordered = LinkedHashMap<String, String>()
        for (cat in PREFERRED_CAT_ORDER) {
            raw[cat]?.let { ordered[cat] = it }
        }
        for ((cat, col) in raw) {
            ordered.putIfAbsent(cat, col)
        }
        return ordered
    }

    /** Pencocokan aman-batas: induk ODC tidak salah mengambil child -L1/-L2. */
    fun matchesIdBoundary(rawText: String, targetNorm: String): Boolean {
        if (rawText.isEmpty() || targetNorm.isEmpty()) return false
        val len = rawText.length
        val tLen = targetNorm.length
        var start = 0
        while (start < len) {
            val ch = rawText[start]
            if (!ch.isLetterOrDigit() || ch.lowercaseChar() != targetNorm[0]) {
                start++
                continue
            }
            if (start > 0 && rawText[start - 1].isLetterOrDigit()) {
                start++
                continue
            }
            var j = start
            var k = 0
            while (j < len && k < tLen) {
                val c = rawText[j]
                if (c.isLetterOrDigit()) {
                    if (c.lowercaseChar() != targetNorm[k]) break
                    k++
                    j++
                } else if (k > 0) {
                    j++
                } else {
                    break
                }
            }
            if (k == tLen) {
                if (j >= len) return true
                if (rawText[j].isLetterOrDigit()) {
                    start++
                    continue
                }
                var p = j
                while (p < len && !rawText[p].isLetterOrDigit()) p++
                if (p >= len) return true
                var end = p
                while (end < len && rawText[end].isLetterOrDigit()) end++
                if (CHILD_SUFFIX_RE.matches(rawText.substring(p, end))) {
                    start++
                    continue
                }
                return true
            }
            start++
        }
        return false
    }

    fun stripMatchedIdFromText(rawText: String, targetNorm: String): String {
        if (rawText.isEmpty() || targetNorm.isEmpty()) return rawText
        val len = rawText.length
        val tLen = targetNorm.length
        var start = 0
        while (start < len) {
            val ch = rawText[start]
            if (!ch.isLetterOrDigit() || ch.lowercaseChar() != targetNorm[0]) {
                start++
                continue
            }
            if (start > 0 && rawText[start - 1].isLetterOrDigit()) {
                start++
                continue
            }
            var j = start
            var k = 0
            while (j < len && k < tLen) {
                val c = rawText[j]
                if (c.isLetterOrDigit()) {
                    if (c.lowercaseChar() != targetNorm[k]) break
                    k++
                    j++
                } else if (k > 0) {
                    j++
                } else {
                    break
                }
            }
            if (k == tLen) {
                if (j < len && rawText[j].isLetterOrDigit()) {
                    start++
                    continue
                }
                return "${rawText.substring(0, start)} ${rawText.substring(j)}".trim()
            }
            start++
        }
        return rawText
    }

    fun keywordMatchesText(textLower: String, kw: String): Boolean {
        if (kw.isEmpty()) return false
        if (kw in textLower) return true
        if (kw.any { it == ' ' || it == '_' || it == '-' }) {
            val kwCompact = SPACE_SEP_RE.replace(kw, "")
            val textCompact = SPACE_SEP_RE.replace(textLower, "")
            if (kwCompact.length >= 4 && kwCompact in textCompact) return true
        }
        return false
    }

    fun scoreKeywordMatch(stemLower: String, parentLower: String, keywords: List<String>): Int {
        val tokens = NON_ALNUM_SPLIT_RE.split(stemLower).filter { it.isNotEmpty() }
        var best = 0
        val stemNorm = UNDERSCORE_DASH_RE.replace(stemLower, " ").trim()
        for (kw in keywords) {
            val kwNorm = UNDERSCORE_DASH_RE.replace(kw, " ").trim()
            best = when {
                stemLower == kw || stemNorm == kwNorm -> max(best, 4)
                kwNorm in tokens || kw in tokens -> max(best, 3)
                keywordMatchesText(stemLower, kw) -> max(best, 2)
                keywordMatchesText(parentLower, kw) -> max(best, 1)
                else -> best
            }
        }
        return best
    }

    fun chooseBestIndexedPhoto(
        photoIndex: List<IndexedPhoto>,
        targetId: String,
        keywords: List<String>,
        excludeKeys: Set<String>,
    ): IndexedPhoto? {
        val target = normId(targetId)
        if (target.isEmpty()) return null
        val normKws = keywords.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        if (normKws.isEmpty()) return null

        data class Scored(val idScore: Int, val kwScore: Int, val mtime: Long, val photo: IndexedPhoto)
        val candidates = mutableListOf<Scored>()
        for (photo in photoIndex) {
            if (photo.uniqueKey in excludeKeys) continue
            val exactSeg = target in photo.parentSegsNorm
            val parentMatch = matchesIdBoundary(photo.parentRel, target)
            val stemMatch = matchesIdBoundary(photo.stem, target)
            if (!exactSeg && !parentMatch && !stemMatch) continue
            val matchesKw = normKws.any { kw ->
                keywordMatchesText(photo.stemLower, kw) ||
                    photo.parentSegsLower.zip(photo.parentSegsNorm).any { (seg, segNorm) ->
                        seg.isNotEmpty() && segNorm != target && keywordMatchesText(seg, kw)
                    }
            }
            if (matchesKw) {
                val idScore = when {
                    exactSeg -> 3
                    parentMatch -> 2
                    else -> 1
                }
                val kwScore = scoreKeywordMatch(photo.stemLower, photo.parentLower, normKws)
                candidates.add(Scored(idScore, kwScore, photo.lastModified, photo))
            }
        }
        return candidates.maxWithOrNull(compareBy<Scored> { it.idScore }.thenBy { it.kwScore }.thenBy { it.mtime })?.photo
    }

    fun chooseBestPhotoByHeaderCode(
        photoIndex: List<IndexedPhoto>,
        headerCode: String,
        portText: String?,
        excludeKeys: Set<String>,
    ): IndexedPhoto? {
        val cleanCode = headerCode.trim()
        val target = normId(cleanCode)
        if (target.isEmpty()) return null
        val wantInput = if (!portText.isNullOrBlank()) isInputToken(portText) else isInputToken(cleanCode)
        val portNum = if (wantInput) null else if (!portText.isNullOrBlank()) extractPortNumber(portText) else extractPortNumber(cleanCode)
        val baseWoTag = PORT_TAG_TAIL_RE.replace(cleanCode, "").trim()
        val baseNorm = normId(baseWoTag)

        data class Scored(val idScore: Int, val tagScore: Int, val mtime: Long, val photo: IndexedPhoto)
        val candidates = mutableListOf<Scored>()
        for (photo in photoIndex) {
            if (photo.uniqueKey in excludeKeys) continue
            val fullPath = "${photo.parentRel}/${photo.stem}"
            val exactStem = normId(photo.stem) == target
            val exactSeg = target in photo.parentSegsNorm
            val parentMatch = matchesIdBoundary(photo.parentRel, target)
            val stemMatch = matchesIdBoundary(photo.stem, target)
            var idMatched = exactStem || exactSeg || parentMatch || stemMatch
            var idScore = when {
                exactStem -> 4
                exactSeg -> 3
                stemMatch -> 2
                else -> 1
            }
            var matchedNorm = target
            if (!idMatched && baseNorm.isNotEmpty() && baseNorm != target) {
                val baseSeg = baseNorm in photo.parentSegsNorm
                val baseParent = matchesIdBoundary(photo.parentRel, baseNorm)
                val baseStem = matchesIdBoundary(photo.stem, baseNorm)
                if (baseSeg || baseParent || baseStem) {
                    idMatched = true
                    matchedNorm = baseNorm
                    idScore = when {
                        baseSeg -> 3
                        baseStem -> 2
                        else -> 1
                    }
                }
            }
            if (!idMatched) continue

            val stemTail = stripMatchedIdFromText(photo.stem, matchedNorm).trim()
            val pathTail = stripMatchedIdFromText(fullPath, matchedNorm).trim()

            val tagScore = when {
                wantInput -> {
                    if (STEM_PORT_END_RE.containsMatchIn(stemTail)) continue
                    if (!isInputToken(pathTail)) continue
                    when {
                        matchesInputSuffix(stemTail) -> 5
                        isInputToken(stemTail) -> 4
                        else -> 2
                    }
                }
                portNum != null -> {
                    if (!matchesPortToken(stemTail, portNum) && !matchesPortToken(pathTail, portNum)) continue
                    when {
                        matchesPortSuffix(stemTail, portNum) -> 5
                        matchesPortToken(stemTail, portNum) -> 4
                        else -> 2
                    }
                }
                exactStem -> 4
                exactSeg -> 2
                else -> 1
            }
            candidates.add(Scored(idScore, tagScore, photo.lastModified, photo))
        }
        return candidates.maxWithOrNull(compareBy<Scored> { it.idScore }.thenBy { it.tagScore }.thenBy { it.mtime })?.photo
    }

    /** Konversi lebar kolom Excel (karakter) ke piksel sesuai rumus OOXML (Calibri 11pt MDW=7px). */
    fun excelColWidthCharsToPx(widthChars: Double): Double {
        val w = max(0.0, widthChars)
        if (w <= 0.0) return 0.0
        if (w < 1.0) return max(1.0, (w * 12.0).roundToInt().toDouble())
        return max(1.0, truncate(((256.0 * w + truncate(128.0 / 7.0)) / 256.0) * 7.0))
    }

    fun pxOffsetToAnchor(startIdx1: Int, endIdx1: Int, offsetPx: Double, sizesPx: List<Double>): Pair<Int, Long> {
        var remaining = max(0.0, offsetPx)
        for (i in sizesPx.indices) {
            val idx1 = startIdx1 + i
            val seg = max(1.0, sizesPx[i])
            if (remaining < seg) {
                return (idx1 - 1) to (remaining.roundToInt() * EMU_PER_PX).toLong()
            }
            remaining -= seg
        }
        return endIdx1 to 0L
    }

    fun computeCenteredOffsetPx(boxTotalPx: Double, displaySizePx: Int, padPx: Int): Int {
        val safePad = max(0, padPx)
        val centered = ((boxTotalPx - displaySizePx) / 2.0).roundToInt()
        val maxPad = max(0, (boxTotalPx - displaySizePx).roundToInt())
        return max(min(safePad, maxPad), centered)
    }

    fun buildTwoCellAnchor(
        box: MergedBoxPx,
        dispW: Int,
        dispH: Int,
        padPx: Int,
        dpiScale: Float,
        fitMode: FitMode,
    ): TwoCellAnchorData {
        val safePad = max(0, padPx)
        if ((fitMode == FitMode.STRETCH || fitMode == FitMode.FILL) && safePad == 0) {
            return TwoCellAnchorData(
                from = AnchorMarkerData(box.startCol1 - 1, 0L, box.startRow1 - 1, 0L),
                to = AnchorMarkerData(box.endCol1, 0L, box.endRow1, 0L),
            )
        }
        val scale = dpiScale.coerceIn(0.5f, 2.0f).toDouble()
        val totalW = box.totalW
        val totalH = box.totalH
        val leftPx: Double
        val rightPx: Double
        val topPx: Double
        val bottomPx: Double
        if (fitMode == FitMode.STRETCH || fitMode == FitMode.FILL) {
            leftPx = min(safePad.toDouble(), max(0.0, (totalW - 2.0) / 2.0))
            rightPx = max(leftPx + 1.0, totalW - leftPx)
            topPx = min(safePad.toDouble(), max(0.0, (totalH - 2.0) / 2.0))
            bottomPx = max(topPx + 1.0, totalH - topPx)
        } else {
            val drawW = min(totalW, (dispW / scale).roundToInt().toDouble())
            val drawH = min(totalH, (dispH / scale).roundToInt().toDouble())
            leftPx = computeCenteredOffsetPx(totalW, drawW.toInt(), safePad).toDouble()
            rightPx = min(totalW, leftPx + drawW)
            topPx = computeCenteredOffsetPx(totalH, drawH.toInt(), safePad).toDouble()
            bottomPx = min(totalH, topPx + drawH)
        }
        val (tlCol, tlColOff) = pxOffsetToAnchor(box.startCol1, box.endCol1, leftPx, box.colWidthsPx)
        val (brCol, brColOff) = pxOffsetToAnchor(box.startCol1, box.endCol1, rightPx, box.colWidthsPx)
        val (tlRow, tlRowOff) = pxOffsetToAnchor(box.startRow1, box.endRow1, topPx, box.rowHeightsPx)
        val (brRow, brRowOff) = pxOffsetToAnchor(box.startRow1, box.endRow1, bottomPx, box.rowHeightsPx)
        return TwoCellAnchorData(
            from = AnchorMarkerData(tlCol, tlColOff, tlRow, tlRowOff),
            to = AnchorMarkerData(brCol, brColOff, brRow, brRowOff),
        )
    }
}
