package com.example.imagex.data.vault

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.imagex.data.model.ImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class LockResult(
    val originalUris: List<String>
)

class VaultRepository(
    private val context: Context
) {
    private val dao = VaultDatabase.get(context).vaultDao()
    private val resolver: ContentResolver = context.contentResolver

    fun getVaultRootDir(): File = File(context.filesDir, "vault")

    suspend fun getFolderNames(): List<String> = withContext(Dispatchers.IO) {
        dao.getFolderNames()
    }

    suspend fun getAllItems(): List<VaultItemEntity> = withContext(Dispatchers.IO) {
        dao.getAll()
    }

    suspend fun getItemsByFolder(folderName: String): List<VaultItemEntity> = withContext(Dispatchers.IO) {
        dao.getByFolder(folderName)
    }

    suspend fun lockImages(
        images: List<ImageItem>,
        vaultFolderName: String
    ): Result<LockResult> = withContext(Dispatchers.IO) {
        runCatching {
            val folderDir = File(getVaultRootDir(), vaultFolderName).apply { mkdirs() }

            val entities = images.map { img ->
                val ext = img.displayName
                    ?.substringAfterLast('.', "")
                    ?.takeIf { it.isNotBlank() }

                val fileName =
                    if (ext != null) "${UUID.randomUUID()}.$ext" else UUID.randomUUID().toString()

                val outFile = File(folderDir, fileName)

                resolver.openInputStream(img.uri).use { input ->
                    requireNotNull(input) { "Cannot open stream: ${img.uri}" }
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }

                VaultItemEntity(
                    originalUri = img.uri.toString(),
                    storedPath = outFile.absolutePath,
                    displayName = img.displayName,
                    folderName = vaultFolderName,
                    dateAdded = System.currentTimeMillis()
                )
            }

            dao.insertAll(entities)
            LockResult(originalUris = images.map { it.uri.toString() })
        }
    }

    // -------------------------------------------------------------------------
    // RESTORE
    // -------------------------------------------------------------------------

    suspend fun restoreToPickedFolder(
        items: List<VaultItemEntity>,
        treeUri: Uri,
        move: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Invalid destination folder")
            if (!tree.isDirectory) error("Destination is not a folder")

            val movedPaths = mutableListOf<String>()

            items.forEach { item ->
                val src = File(item.storedPath)
                if (!src.exists()) return@forEach

                val displayName = item.displayName?.takeIf { it.isNotBlank() } ?: src.name
                val mime = guessMimeType(displayName) ?: "image/*"
                val finalName = ensureUniqueName(tree, displayName)

                val destFile = tree.createFile(mime, finalName)
                    ?: error("Cannot create file in destination folder")

                resolver.openOutputStream(destFile.uri, "w").use { out ->
                    requireNotNull(out) { "Cannot open output stream" }
                    src.inputStream().use { input -> input.copyTo(out) }
                }

                movedPaths += item.storedPath
            }

            if (move && movedPaths.isNotEmpty()) {
                dao.deleteByStoredPaths(movedPaths)
                movedPaths.forEach { p -> runCatching { File(p).delete() } }
            }
        }
    }

    suspend fun restoreToMediaStore(
        items: List<VaultItemEntity>,
        relativePath: String,
        move: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val movedPaths = mutableListOf<String>()

            items.forEach { item ->
                val src = File(item.storedPath)
                if (!src.exists()) return@forEach

                val displayName = item.displayName?.takeIf { it.isNotBlank() } ?: src.name
                val mime = guessMimeType(displayName) ?: "image/*"

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                }

                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Insert MediaStore failed")

                resolver.openOutputStream(uri, "w").use { out ->
                    requireNotNull(out) { "Cannot open MediaStore output stream" }
                    src.inputStream().use { input -> input.copyTo(out) }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null
                    )
                }

                movedPaths += item.storedPath
            }

            if (move && movedPaths.isNotEmpty()) {
                dao.deleteByStoredPaths(movedPaths)
                movedPaths.forEach { p -> runCatching { File(p).delete() } }
            }
        }
    }

    // -------------------------------------------------------------------------
    // ✅ DELETE FROM VAULT (permanent)
    // -------------------------------------------------------------------------
    suspend fun deleteVaultItems(
        items: List<VaultItemEntity>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (items.isEmpty()) return@runCatching
            val paths = items.map { it.storedPath }
            dao.deleteByStoredPaths(paths)
            paths.forEach { p -> runCatching { File(p).delete() } }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun guessMimeType(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            else -> null
        }
    }

    private fun ensureUniqueName(folder: DocumentFile, desired: String): String {
        if (folder.findFile(desired) == null) return desired
        val base = desired.substringBeforeLast('.', desired)
        val ext = desired.substringAfterLast('.', "")
        var i = 1
        while (true) {
            val candidate = if (ext.isBlank()) "$base ($i)" else "$base ($i).$ext"
            if (folder.findFile(candidate) == null) return candidate
            i++
        }
    }
}
