package com.example.imagex.data.vault

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vault_items",
    indices = [Index("folderName")]
)
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalUri: String,
    val storedPath: String,
    val displayName: String?,
    val folderName: String,
    val dateAdded: Long
)
