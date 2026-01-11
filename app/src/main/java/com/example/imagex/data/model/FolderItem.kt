package com.example.imagex.data.model

import android.net.Uri

data class FolderItem(
    val bucketId: Long,
    val bucketName: String,
    val displayPath: String,   // NEW: e.g. "Download/Zalo"
    val count: Int,
    val coverUri: Uri?         // NEW: thumbnail representative
)
