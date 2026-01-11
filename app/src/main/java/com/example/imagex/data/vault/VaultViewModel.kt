package com.example.imagex.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.imagex.data.model.ImageItem
import com.example.imagex.data.vault.VaultItemEntity
import com.example.imagex.data.vault.VaultPrefs
import com.example.imagex.data.vault.VaultRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class VaultFolderUiState(
    val name: String,
    val count: Int,
    val coverPath: String?
)

data class VaultState(
    val isSetup: Boolean = false,
    val unlocked: Boolean = false,
    val folders: List<VaultFolderUiState> = emptyList(),
    val error: String? = null
)

class VaultViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = VaultRepository(app.applicationContext)

    private val _state = MutableStateFlow(VaultState())
    val state: StateFlow<VaultState> = _state

    fun lockSession() {
        _state.value = _state.value.copy(unlocked = false)
    }

    fun ensureUnlocked(onLocked: () -> Unit, onUnlocked: () -> Unit) {
        if (_state.value.unlocked) onUnlocked() else onLocked()
    }

    fun refreshVault() {
        viewModelScope.launch {
            val ctx = getApplication<Application>().applicationContext
            val setup = VaultPrefs.isSetup(ctx)
            val items = repo.getAllItems()

            val folders = items
                .groupBy { it.folderName }
                .map { (name, list) ->
                    val cover = list.maxByOrNull { it.dateAdded }?.storedPath
                    VaultFolderUiState(name = name, count = list.size, coverPath = cover)
                }
                .sortedByDescending { it.count }

            _state.value = _state.value.copy(
                isSetup = setup,
                folders = folders,
                error = null
            )
        }
    }

    fun setupPassword(pass: String, onDone: () -> Unit) {
        viewModelScope.launch {
            val ctx = getApplication<Application>().applicationContext
            VaultPrefs.setupPassword(ctx, pass)
            _state.value = _state.value.copy(isSetup = true, unlocked = true, error = null)
            onDone()
        }
    }

    fun verifyPassword(pass: String, onOk: () -> Unit, onFail: () -> Unit) {
        viewModelScope.launch {
            val ctx = getApplication<Application>().applicationContext
            val ok = VaultPrefs.verify(ctx, pass)
            if (ok) {
                _state.value = _state.value.copy(unlocked = true, error = null)
                onOk()
            } else {
                onFail()
            }
        }
    }

    fun lockSelected(
        images: List<ImageItem>,
        folderName: String,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.lockImages(images, folderName)
            if (res.isSuccess) {
                refreshVault()
                onDone()
            } else {
                onError(res.exceptionOrNull()?.message ?: "Lock failed")
            }
        }
    }

    suspend fun getVaultItemsForFolder(folderName: String): List<VaultItemEntity> {
        return repo.getItemsByFolder(folderName)
    }

    fun restoreFromVaultToPickedFolder(
        items: List<VaultItemEntity>,
        treeUri: Uri,
        move: Boolean,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.restoreToPickedFolder(items, treeUri, move)
            if (res.isSuccess) {
                refreshVault()
                onDone()
            } else {
                onError(res.exceptionOrNull()?.message ?: "Restore failed")
            }
        }
    }

    fun restoreFromVaultToMediaStore(
        items: List<VaultItemEntity>,
        relativePath: String,
        move: Boolean,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.restoreToMediaStore(items, relativePath, move)
            if (res.isSuccess) {
                refreshVault()
                onDone()
            } else {
                onError(res.exceptionOrNull()?.message ?: "Restore failed")
            }
        }
    }

    // ✅ NEW: delete items permanently from Vault
    fun deleteFromVault(
        items: List<VaultItemEntity>,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.deleteVaultItems(items)
            if (res.isSuccess) {
                refreshVault()
                onDone()
            } else {
                onError(res.exceptionOrNull()?.message ?: "Delete failed")
            }
        }
    }
}
