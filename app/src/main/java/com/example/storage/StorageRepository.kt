package com.example.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.domain.model.FileCategory
import com.example.domain.model.FileSelectionItem
import com.example.security.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.UUID

interface StorageRepository {
    suspend fun resolveFilesFromUris(uris: List<Uri>): List<FileSelectionItem>
    suspend fun resolveFilesFromTreeUri(treeUri: Uri): List<FileSelectionItem>
    suspend fun computeFileSha256(uri: Uri): String
    fun getStagingFile(transferId: String, sanitizedName: String, sha256Prefix: String): File
    fun getExistingStagingBytes(transferId: String, sanitizedName: String, sha256Prefix: String): Long
    suspend fun verifyStagingFileSha256(stagingFile: File, expectedSha256: String): Pair<Boolean, String>
    suspend fun commitStagingFile(
        stagingFile: File,
        sanitizedName: String,
        mimeType: String,
        destinationTreeUri: String?
    ): String
    fun deleteStagingFile(stagingFile: File)
    fun openInputStream(uri: Uri): InputStream?
    fun persistTreePermission(treeUri: Uri)
    fun getFolderDisplayName(treeUri: Uri): String
    fun getPrivateVaultFiles(): List<File>
}

class AndroidStorageRepository(
    private val context: Context,
    private val securityManager: SecurityManager
) : StorageRepository {

    private val stagingDir: File
        get() = File(context.filesDir, "aurevia_staging").apply { if (!exists()) mkdirs() }

    private val privateVaultDir: File
        get() = File(context.filesDir, "aurevia_vault").apply { if (!exists()) mkdirs() }

    override suspend fun resolveFilesFromUris(uris: List<Uri>): List<FileSelectionItem> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> querySingleUri(uri) }
        }

    override suspend fun resolveFilesFromTreeUri(treeUri: Uri): List<FileSelectionItem> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<FileSelectionItem>()
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            enumerateTreeRecursive(treeUri, rootDocId, result, maxItems = 250)
            result
        }

    private fun enumerateTreeRecursive(
        treeUri: Uri,
        parentDocId: String,
        out: MutableList<FileSelectionItem>,
        maxItems: Int
    ) {
        if (out.size >= maxItems) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext() && out.size < maxItems) {
                    val docId = cursor.getString(idCol)
                    val name = cursor.getString(nameCol) ?: "file"
                    val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
                    val size = cursor.getLong(sizeCol)

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        enumerateTreeRecursive(treeUri, docId, out, maxItems)
                    } else if (size >= 0L) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        out.add(
                            FileSelectionItem(
                                id = UUID.randomUUID().toString(),
                                uri = docUri,
                                displayName = name,
                                sizeBytes = size,
                                mimeType = mime,
                                category = classifyFile(name, mime)
                            )
                        )
                    }
                }
            }
        }
    }

    private fun querySingleUri(uri: Uri): FileSelectionItem? {
        var displayName = "file_${System.currentTimeMillis()}"
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        if (sizeBytes <= 0L) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            }
        }
        val mimeType = context.contentResolver.getType(uri) ?: guessMimeFromName(displayName)
        return FileSelectionItem(
            id = UUID.randomUUID().toString(),
            uri = uri,
            displayName = displayName,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            mimeType = mimeType,
            category = classifyFile(displayName, mimeType)
        )
    }

    override suspend fun computeFileSha256(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            securityManager.computeSha256(stream)
        } ?: throw IllegalStateException("Cannot open input stream for $uri")
    }

    override fun getStagingFile(
        transferId: String,
        sanitizedName: String,
        sha256Prefix: String
    ): File {
        val key = sha256Prefix.take(12).ifBlank { transferId.take(12) }
        val safeKey = key.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(stagingDir, "${safeKey}_${sanitizedName}.part")
    }

    override fun getExistingStagingBytes(
        transferId: String,
        sanitizedName: String,
        sha256Prefix: String
    ): Long {
        val file = getStagingFile(transferId, sanitizedName, sha256Prefix)
        return if (file.exists()) file.length() else 0L
    }

    override suspend fun verifyStagingFileSha256(
        stagingFile: File,
        expectedSha256: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!stagingFile.exists()) return@withContext false to ""
        val computed = FileInputStream(stagingFile).use { securityManager.computeSha256(it) }
        val matches = expectedSha256.isBlank() || computed.equals(expectedSha256, ignoreCase = true)
        matches to computed
    }

    override suspend fun commitStagingFile(
        stagingFile: File,
        sanitizedName: String,
        mimeType: String,
        destinationTreeUri: String?
    ): String = withContext(Dispatchers.IO) {
        if (!destinationTreeUri.isNullOrBlank()) {
            val treeUri = Uri.parse(destinationTreeUri)
            val savedSafUri = writeToSafTree(stagingFile, treeUri, sanitizedName, mimeType)
            if (savedSafUri != null) {
                stagingFile.delete()
                return@withContext savedSafUri.toString()
            }
        }

        // Default: secure app-private vault (never exposed publicly)
        val target = resolveUniquePrivateTarget(sanitizedName)
        if (!stagingFile.renameTo(target)) {
            stagingFile.inputStream().use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            stagingFile.delete()
        }
        target.absolutePath
    }

    private fun writeToSafTree(
        stagingFile: File,
        treeUri: Uri,
        sanitizedName: String,
        mimeType: String
    ): Uri? = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val createdUri = DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            mimeType.ifBlank { "application/octet-stream" },
            sanitizedName
        ) ?: return null

        context.contentResolver.openOutputStream(createdUri)?.use { out ->
            stagingFile.inputStream().use { input ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        }
        createdUri
    }.getOrNull()

    private fun resolveUniquePrivateTarget(sanitizedName: String): File {
        var candidate = File(privateVaultDir, sanitizedName)
        if (!candidate.exists()) return candidate
        val dotIdx = sanitizedName.lastIndexOf('.')
        val stem = if (dotIdx > 0) sanitizedName.substring(0, dotIdx) else sanitizedName
        val ext = if (dotIdx > 0) sanitizedName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(privateVaultDir, "${stem}_($counter)$ext")
            counter++
        }
        return candidate
    }

    override fun deleteStagingFile(stagingFile: File) {
        if (stagingFile.exists()) {
            stagingFile.delete()
        }
    }

    override fun openInputStream(uri: Uri): InputStream? =
        context.contentResolver.openInputStream(uri)

    override fun persistTreePermission(treeUri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    override fun getFolderDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return docId?.substringAfterLast(':')?.ifBlank { "Selected Folder" } ?: "Selected Folder"
    }

    override fun getPrivateVaultFiles(): List<File> {
        return privateVaultDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    companion object {
        fun classifyFile(name: String, mimeType: String): FileCategory {
            val lowerName = name.lowercase()
            val lowerMime = mimeType.lowercase()
            return when {
                lowerMime.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                    lowerName.endsWith(".png") || lowerName.endsWith(".webp") || lowerName.endsWith(".heic") ->
                    FileCategory.IMAGE
                lowerMime.startsWith("video/") || lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") ||
                    lowerName.endsWith(".mov") || lowerName.endsWith(".webm") ->
                    FileCategory.VIDEO
                lowerMime.startsWith("audio/") || lowerName.endsWith(".mp3") || lowerName.endsWith(".wav") ||
                    lowerName.endsWith(".flac") || lowerName.endsWith(".m4a") || lowerName.endsWith(".ogg") ->
                    FileCategory.AUDIO
                lowerMime == "application/vnd.android.package-archive" || lowerName.endsWith(".apk") ->
                    FileCategory.APK
                lowerMime.startsWith("text/") || lowerMime.contains("pdf") || lowerMime.contains("document") ||
                    lowerMime.contains("spreadsheet") || lowerMime.contains("presentation") ||
                    lowerName.endsWith(".pdf") || lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ||
                    lowerName.endsWith(".txt") || lowerName.endsWith(".csv") || lowerName.endsWith(".zip") ->
                    FileCategory.DOCUMENT
                else -> FileCategory.OTHER
            }
        }

        private fun guessMimeFromName(name: String): String {
            return when (name.substringAfterLast('.', "").lowercase()) {
                "apk" -> "application/vnd.android.package-archive"
                "pdf" -> "application/pdf"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "mp4" -> "video/mp4"
                "mp3" -> "audio/mpeg"
                "txt" -> "text/plain"
                "zip" -> "application/zip"
                else -> "application/octet-stream"
            }
        }
    }
}
