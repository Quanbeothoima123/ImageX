package com.example.imagex.data.model

import android.net.Uri

data class ImageItem(
    val id: Long,
    val uri: Uri,
    val displayName: String?,
    val dateAdded: Long,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String? // NEW: e.g. "Download/Zalo/"
)
