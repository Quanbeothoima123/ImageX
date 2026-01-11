package com.example.imagex.data.vault

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface VaultDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<VaultItemEntity>)

    @Query("SELECT * FROM vault_items ORDER BY dateAdded DESC")
    suspend fun getAll(): List<VaultItemEntity>

    @Query("SELECT * FROM vault_items WHERE folderName = :folder ORDER BY dateAdded DESC")
    suspend fun getByFolder(folder: String): List<VaultItemEntity>

    @Query("SELECT DISTINCT folderName FROM vault_items ORDER BY folderName ASC")
    suspend fun getFolderNames(): List<String>

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM vault_items WHERE storedPath IN (:paths)")
    suspend fun deleteByStoredPaths(paths: List<String>)

    // ✅ NEW: delete multiple by ids
    @Query("DELETE FROM vault_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}
