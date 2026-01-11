package com.example.imagex.data.repo

import android.content.ContentResolver
import android.os.Build
import android.provider.MediaStore
import com.example.imagex.data.model.FolderItem
import com.example.imagex.data.model.ImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreRepositoryImpl(
    private val contentResolver: ContentResolver
) : MediaStoreRepository {

    override suspend fun loadFolders(): List<FolderItem> = withContext(Dispatchers.IO) {
        val images = queryAllImages()

        // Group by bucketId (bucketId already distinguishes folders even if names same)
        val grouped = images.groupBy { it.bucketId }

        grouped.entries.map { (bucketId, list) ->
            val newest = list.maxByOrNull { it.dateAdded }
            val bucketName = newest?.bucketName ?: "Unknown"

            val rel = newest?.relativePath
            val displayPath = buildDisplayPath(bucketName, rel)

            FolderItem(
                bucketId = bucketId,
                bucketName = bucketName,
                displayPath = displayPath,
                count = list.size,
                coverUri = newest?.uri
            )
        }.sortedByDescending { it.count }
    }

    override suspend fun loadImagesByBucket(bucketId: Long): List<ImageItem> =
        withContext(Dispatchers.IO) { queryImagesByBucket(bucketId) }

    private fun buildDisplayPath(bucketName: String, relativePath: String?): String {
        // relativePath like "Download/Zalo/" or "DCIM/Camera/"
        val trimmed = relativePath?.trim()?.trimEnd('/')
        return if (!trimmed.isNullOrBlank()) trimmed else bucketName
    }

    private fun queryAllImages(): List<ImageItem> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )

        // Android 10+ supports RELATIVE_PATH
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Images.Media.RELATIVE_PATH)
        }

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val result = mutableListOf<ImageItem>()
        contentResolver.query(
            collection,
            projection.toTypedArray(),
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

            val relCol =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)
                val dateAdded = cursor.getLong(dateCol)
                val bId = cursor.getLong(bucketIdCol)
                val bName = cursor.getString(bucketNameCol) ?: "Unknown"

                val relativePath =
                    if (relCol >= 0) cursor.getString(relCol) else null

                val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI.buildUpon()
                    .appendPath(id.toString())
                    .build()

                result.add(
                    ImageItem(
                        id = id,
                        uri = uri,
                        displayName = name,
                        dateAdded = dateAdded,
                        bucketId = bId,
                        bucketName = bName,
                        relativePath = relativePath
                    )
                )
            }
        }
        return result
    }

    private fun queryImagesByBucket(bucketId: Long): List<ImageItem> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Images.Media.RELATIVE_PATH)
        }

        val selection = "${MediaStore.Images.Media.BUCKET_ID}=?"
        val selectionArgs = arrayOf(bucketId.toString())
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val result = mutableListOf<ImageItem>()
        contentResolver.query(
            collection,
            projection.toTypedArray(),
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

            val relCol =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)
                val dateAdded = cursor.getLong(dateCol)
                val bId = cursor.getLong(bucketIdCol)
                val bName = cursor.getString(bucketNameCol) ?: "Unknown"
                val relativePath =
                    if (relCol >= 0) cursor.getString(relCol) else null

                val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI.buildUpon()
                    .appendPath(id.toString())
                    .build()

                result.add(
                    ImageItem(
                        id = id,
                        uri = uri,
                        displayName = name,
                        dateAdded = dateAdded,
                        bucketId = bId,
                        bucketName = bName,
                        relativePath = relativePath
                    )
                )
            }
        }
        return result
    }
}
