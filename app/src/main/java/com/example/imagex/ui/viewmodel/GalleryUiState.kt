package com.example.imagex.ui.viewmodel

import com.example.imagex.data.model.FolderItem
import com.example.imagex.data.model.ImageItem

data class GalleryUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val folders: List<FolderItem> = emptyList(),
    val images: List<ImageItem> = emptyList()
)
