package com.example.imagex.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.imagex.data.repo.MediaStoreRepository
import com.example.imagex.data.repo.MediaStoreRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    private val repo: MediaStoreRepository =
        MediaStoreRepositoryImpl(app.contentResolver)

    private val _state = MutableStateFlow(GalleryUiState())
    val state: StateFlow<GalleryUiState> = _state

    fun loadFolders() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            runCatching { repo.loadFolders() }
                .onSuccess { folders ->
                    _state.update { it.copy(isLoading = false, folders = folders) }
                }
                .onFailure { e ->
                    _state.update { it.copy(isLoading = false, error = e.message ?: "Unknown error") }
                }
        }
    }

    fun loadImages(bucketId: Long) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, images = emptyList()) }
            runCatching { repo.loadImagesByBucket(bucketId) }
                .onSuccess { images ->
                    _state.update { it.copy(isLoading = false, images = images) }
                }
                .onFailure { e ->
                    _state.update { it.copy(isLoading = false, error = e.message ?: "Unknown error") }
                }
        }
    }
}
