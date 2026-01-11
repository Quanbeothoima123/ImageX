package com.example.imagex.data.repo

import com.example.imagex.data.model.FolderItem
import com.example.imagex.data.model.ImageItem

interface MediaStoreRepository {
    suspend fun loadFolders(): List<FolderItem>
    suspend fun loadImagesByBucket(bucketId: Long): List<ImageItem>
}
