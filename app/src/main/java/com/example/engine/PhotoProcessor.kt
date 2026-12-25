package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import com.example.model.DefaultAssetProfiles
import com.example.model.FitMode
import com.example.model.IndexedPhoto
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CompressedImageResult(
    val jpegBytes: ByteArray,
    val displayW: Int,
    val displayH: Int,
)

/**
 * Pengindeks folder foto rekursif berbasis SAF (DocumentsContract — zero storage permission)
 * dan kompresor JPEG adaptif (EXIF auto-rotate, FIT/FILL/STRETCH, target Max KB).
 */
object PhotoProcessor {

    private val PROJECTION_FULL = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

    private val PROJECTION_MIN = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    )

    fun indexPhotosFromTree(
        context: Context,
        treeUri: Uri,
        rootLabel: String,
        onWarning: ((String) -> Unit)? = null,
    ): List<IndexedPhoto> {
        val photos = mutableListOf<IndexedPhoto>()
        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (exc: Exception) {
            onWarning?.invoke("[WARN] Gagal membaca ID folder SAF: ${exc.message}")
            return photos
        }
        val queue = ArrayDeque<Pair<String, String>>()
        queue.addLast(rootDocId to "")

        val visited = HashSet<String>()
        var queryErrors = 0
        while (queue.isNotEmpty()) {
            val (parentDocId, relPrefix) = queue.removeFirst()
            if (!visited.add(parentDocId)) continue
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val cursor = try {
                context.contentResolver.query(childrenUri, PROJECTION_FULL, null, null, null)
            } catch (_: Exception) {
                try {
                    context.contentResolver.query(childrenUri, PROJECTION_MIN, null, null, null)
                } catch (_: Exception) {
                    try {
                        context.contentResolver.query(childrenUri, null, null, null, null)
                    } catch (exc: Exception) {
                        queryErrors++
                        onWarning?.invoke("[WARN] Gagal baca subfolder '${relPrefix.ifEmpty { rootLabel }}': ${exc.message}")
                        null
                    }
                }
            }
            if (cursor == null) continue
            cursor.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (c.moveToNext()) {
                    val docId = if (idIdx >= 0 && !c.isNull(idIdx)) c.getString(idIdx) ?: continue else continue
                    val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) ?: continue else continue
                    val mime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx).orEmpty() else ""
                    val mtime = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L

                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR ||
                        mime.equals("vnd.android.document/directory", ignoreCase = true)
                    if (isDir) {
                        val nextRel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                        queue.addLast(docId to nextRel)
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val isImageByMime = mime.startsWith("image/", ignoreCase = true)
                        if (ext !in DefaultAssetProfiles.SUPPORTED_EXTENSIONS && !isImageByMime) continue
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val stem = name.substringBeforeLast('.', name)
                        val parentRel = if (relPrefix.isEmpty()) rootLabel.ifBlank { "root" } else relPrefix
                        val parentLower = parentRel.lowercase(Locale.ROOT)
                        val segs = parentRel.split("/").filter { it.isNotEmpty() }
                        photos.add(
                            IndexedPhoto(
                                uri = docUri,
                                name = name,
                                stem = stem,
                                stemLower = stem.lowercase(Locale.ROOT),
                                parentRel = parentRel,
                                parentLower = parentLower,
                                parentSegsLower = segs.map { it.lowercase(Locale.ROOT) },
                                parentSegsNorm = segs.map { MatchingEngine.normId(it) },
                                lastModified = mtime,
                                uniqueKey = docUri.toString(),
                            ),
                        )
                    }
                }
            }
        }
        if (photos.isEmpty() && queryErrors > 0) {
            onWarning?.invoke("[WARN] $queryErrors subfolder tidak dapat diakses. Coba kompres folder foto menjadi .zip lalu pilih lewat tombol ZIP.")
        }
        return photos
    }

    /**
     * Ekstrak & indeks foto dari arsip .zip (cocok untuk folder foto yang diunduh/dipilih langsung dari Google Drive).
     * Dilengkapi proteksi zip-slip agar entry tidak bisa keluar dari direktori cache.
     */
    fun indexPhotosFromZip(
        zipFile: java.io.File,
        extractDir: java.io.File,
        rootLabel: String,
    ): List<IndexedPhoto> {
        if (extractDir.exists()) extractDir.deleteRecursively()
        extractDir.mkdirs()
        val canonicalRoot = extractDir.canonicalPath + java.io.File.separator
        val photos = mutableListOf<IndexedPhoto>()

        java.util.zip.ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normName = entry.name.replace('\\', '/')
                    if (!normName.startsWith("__MACOSX/")) {
                        val fileName = normName.substringAfterLast('/')
                        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (ext in DefaultAssetProfiles.SUPPORTED_EXTENSIONS && fileName.isNotEmpty()) {
                            val outFile = java.io.File(extractDir, normName)
                            if (outFile.canonicalPath.startsWith(canonicalRoot)) {
                                outFile.parentFile?.mkdirs()
                                outFile.outputStream().use { out -> zis.copyTo(out) }
                                if (outFile.length() == 0L) {
                                    outFile.delete()
                                } else {
                                    val stem = fileName.substringBeforeLast('.', fileName)
                                val rawParent = normName.substringBeforeLast('/', "")
                                val parentRel = if (rawParent.isEmpty()) rootLabel.ifBlank { "zip" } else rawParent
                                val parentLower = parentRel.lowercase(Locale.ROOT)
                                val segs = parentRel.split("/").filter { it.isNotEmpty() }
                                photos.add(
                                    IndexedPhoto(
                                        uri = Uri.fromFile(outFile),
                                        name = fileName,
                                        stem = stem,
                                        stemLower = stem.lowercase(Locale.ROOT),
                                        parentRel = parentRel,
                                        parentLower = parentLower,
                                        parentSegsLower = segs.map { it.lowercase(Locale.ROOT) },
                                        parentSegsNorm = segs.map { MatchingEngine.normId(it) },
                                        lastModified = entry.time.coerceAtLeast(0L),
                                        uniqueKey = outFile.absolutePath,
                                    ),
                                    )
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return photos
    }

    fun compressToJpeg(
        context: Context,
        imageUri: Uri,
        boxW: Int,
        boxH: Int,
        fitMode: FitMode,
        quality: Int,
        maxBytes: Int,
        autoRotateExif: Boolean,
    ): CompressedImageResult {
        val imageBytes = readImageBytes(context, imageUri)
        if (imageBytes.isEmpty()) {
            throw IllegalStateException("File foto kosong atau tidak terbaca (${imageUri.lastPathSegment ?: imageUri.scheme}).")
        }

        val orientation = if (autoRotateExif) readExifOrientation(imageBytes) else ExifInterface.ORIENTATION_NORMAL
        val safeW = max(1, boxW)
        val safeH = max(1, boxH)

        // Read bounds first (NOTE: decodeByteArray returns null by contract when inJustDecodeBounds=true)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)

        val decoded: Bitmap
        var alreadyOriented = false
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val targetMaxDim = max(safeW, safeH) * 2
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, max(640, targetMaxDim))
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, decodeOpts)
                ?: decodeWithImageDecoder(imageBytes, max(640, targetMaxDim)).also { alreadyOriented = true }
                ?: throw IllegalStateException("Gagal mendekode gambar.")
        } else {
            // Fallback for formats BitmapFactory bounds cannot parse (e.g. HEIC/HEIF/AVIF on API 28+)
            decoded = decodeWithImageDecoder(imageBytes, max(640, max(safeW, safeH) * 2))?.also {
                alreadyOriented = true
            } ?: throw IllegalStateException("Format gambar tidak didukung oleh perangkat.")
        }

        val oriented = if (alreadyOriented) decoded else applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) decoded.recycle()

        val srcW = oriented.width
        val srcH = oriented.height

        var working: Bitmap
        val displayW: Int
        val displayH: Int
        when (fitMode) {
            FitMode.STRETCH -> {
                working = Bitmap.createScaledBitmap(oriented, safeW, safeH, true)
                displayW = safeW
                displayH = safeH
            }
            FitMode.FILL -> {
                working = centerCropScaled(oriented, safeW, safeH)
                displayW = safeW
                displayH = safeH
            }
            FitMode.FIT -> {
                val ratio = min(safeW.toDouble() / srcW.toDouble(), safeH.toDouble() / srcH.toDouble())
                displayW = max(1, (srcW * ratio).roundToInt())
                displayH = max(1, (srcH * ratio).roundToInt())
                working = Bitmap.createScaledBitmap(oriented, displayW, displayH, true)
            }
        }
        if (working !== oriented) oriented.recycle()

        val startQ = quality.coerceIn(40, 95)
        val minQ = 45
        val targetMax = max(15_000, maxBytes)
        var q = startQ
        val bos = ByteArrayOutputStream()
        var data: ByteArray
        while (true) {
            bos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, q, bos)
            data = bos.toByteArray()
            if (data.size <= targetMax) break
            if (q > minQ) {
                q = max(minQ, q - 6)
                continue
            }
            if (working.width <= 12 && working.height <= 12) break
            val scale = min(0.85, sqrt(targetMax.toDouble() / data.size.toDouble()) * 0.9)
            val nextW = max(12, (working.width * scale).toInt())
            val nextH = max(12, (working.height * scale).toInt())
            if (nextW == working.width && nextH == working.height) break
            val scaled = Bitmap.createScaledBitmap(working, nextW, nextH, true)
            if (scaled !== working) working.recycle()
            working = scaled
            q = startQ
        }
        working.recycle()
        return CompressedImageResult(data, displayW, displayH)
    }

    private fun computeInSampleSize(srcW: Int, srcH: Int, reqMax: Int): Int {
        var inSample = 1
        while ((srcW / inSample) > reqMax * 2 || (srcH / inSample) > reqMax * 2) {
            inSample *= 2
        }
        return inSample
    }

    private fun readImageBytes(context: Context, uri: Uri): ByteArray {
        if (uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrEmpty()) {
                val f = File(path)
                if (f.exists() && f.canRead()) {
                    return FileInputStream(f).use { it.readBytes() }
                }
            }
        }

        var lastError: Throwable? = null
        try {
            context.contentResolver.openInputStream(uri)?.use { return it.readBytes() }
        } catch (exc: Exception) {
            lastError = exc
        }
        try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.createInputStream().use { return it.readBytes() }
            }
        } catch (exc: Exception) {
            lastError = exc
        }
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { return it.readBytes() }
            }
        } catch (exc: Exception) {
            lastError = exc
        }

        val detail = lastError?.message?.let { ": $it" }.orEmpty()
        throw IllegalStateException("Tidak dapat membuka file foto (${uri.scheme ?: "unknown"})$detail")
    }

    private fun decodeWithImageDecoder(bytes: ByteArray, reqMaxDim: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val largest = max(w, h)
                if (largest > reqMaxDim * 2) {
                    val scale = (reqMaxDim * 2).toFloat() / largest.toFloat()
                    decoder.setTargetSize(max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()))
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readExifOrientation(bytes: ByteArray): Int = try {
        ByteArrayInputStream(bytes).use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f); m.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f); m.preScale(-1f, 1f)
            }
            else -> return src
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun centerCropScaled(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcRatio = src.width.toFloat() / src.height.toFloat()
        val dstRatio = targetW.toFloat() / targetH.toFloat()
        val cropX: Int
        val cropY: Int
        val cropW: Int
        val cropH: Int
        if (srcRatio > dstRatio) {
            cropH = src.height
            cropW = max(1, (src.height * dstRatio).roundToInt())
            cropX = max(0, (src.width - cropW) / 2)
            cropY = 0
        } else {
            cropW = src.width
            cropH = max(1, (src.width / dstRatio).roundToInt())
            cropX = 0
            cropY = max(0, (src.height - cropH) / 2)
        }
        val cropped = Bitmap.createBitmap(src, cropX, cropY, min(cropW, src.width - cropX), min(cropH, src.height - cropY))
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (cropped !== src && cropped !== scaled) cropped.recycle()
        return scaled
    }
}
