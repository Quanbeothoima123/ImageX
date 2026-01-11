package com.example.imagex.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.imagex.data.vault.VaultItemEntity
import com.example.imagex.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultFolderPhotosScreen(
    folderName: String,
    lastViewedIndex: Int, // ✅ NEW
    onBack: () -> Unit,
    onOpenViewer: (startIndex: Int) -> Unit
) {
    val vm: VaultViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    var items by remember { mutableStateOf<List<VaultItemEntity>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    // Selection state
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }

    val snackbarHostState = remember { SnackbarHostState() }

    var pendingRestoreItems by remember { mutableStateOf<List<VaultItemEntity>>(emptyList()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // ✅ Grid state to keep scroll + restore last viewed position
    val gridState: LazyGridState = rememberSaveable(folderName, saver = LazyGridState.Saver) {
        LazyGridState()
    }

    // ✅ apply scroll only once per returned index
    var appliedIndex by rememberSaveable(folderName) { mutableStateOf(-2) } // -2 means "never applied"

    fun reloadItems() {
        scope.launch {
            loading = true
            items = vm.getVaultItemsForFolder(folderName).sortedByDescending { it.dateAdded }
            loading = false
        }
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri == null) return@rememberLauncherForActivityResult

        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }

        val toRestore = pendingRestoreItems
        if (toRestore.isEmpty()) return@rememberLauncherForActivityResult

        vm.restoreFromVaultToPickedFolder(
            items = toRestore,
            treeUri = treeUri,
            move = true,
            onDone = {
                scope.launch { snackbarHostState.showSnackbar("Restored ${toRestore.size} photo(s).") }
                selectionMode = false
                selectedIds.clear()
                pendingRestoreItems = emptyList()
                reloadItems()
            },
            onError = { msg ->
                scope.launch { snackbarHostState.showSnackbar("Restore failed: $msg") }
            }
        )
    }

    LaunchedEffect(folderName) { reloadItems() }

    // ✅ Restore scroll position to last viewed item when coming back from viewer
    LaunchedEffect(lastViewedIndex, items.size) {
        if (items.isNotEmpty() && lastViewedIndex >= 0 && lastViewedIndex != appliedIndex) {
            val safe = lastViewedIndex.coerceIn(0, items.lastIndex)
            val show = (safe - 3).coerceAtLeast(0)
            gridState.scrollToItem(show)
            appliedIndex = lastViewedIndex
        }
    }

    fun toggleSelect(id: Long) {
        if (selectedIds.contains(id)) selectedIds.remove(id) else selectedIds.add(id)
    }

    fun startRestoreSelected() {
        val selected = items.filter { selectedIds.contains(it.id) }
        if (selected.isEmpty()) return
        pendingRestoreItems = selected
        pickFolderLauncher.launch(null)
    }

    fun startDeleteSelected() {
        if (selectedIds.isEmpty()) return
        showDeleteConfirm = true
    }

    fun doDeleteSelected() {
        val selected = items.filter { selectedIds.contains(it.id) }
        if (selected.isEmpty()) return

        vm.deleteFromVault(
            items = selected,
            onDone = {
                scope.launch { snackbarHostState.showSnackbar("Deleted ${selected.size} photo(s).") }
                selectionMode = false
                selectedIds.clear()
                reloadItems()
            },
            onError = { msg ->
                scope.launch { snackbarHostState.showSnackbar("Delete failed: $msg") }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (selectionMode) {
                        selectionMode = false
                        selectedIds.clear()
                    } else onBack()
                }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }

                Column(Modifier.weight(1f)) {
                    Text(
                        text = folderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    if (selectionMode) {
                        Text(
                            text = "${selectedIds.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }

                if (selectionMode) {
                    IconButton(onClick = {
                        selectedIds.clear()
                        selectedIds.addAll(items.map { it.id })
                    }) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Select all", tint = MaterialTheme.colorScheme.onBackground)
                    }

                    IconButton(onClick = { startRestoreSelected() }, enabled = selectedIds.isNotEmpty()) {
                        Icon(Icons.Filled.Unarchive, contentDescription = "Restore", tint = MaterialTheme.colorScheme.onBackground)
                    }

                    IconButton(onClick = { startDeleteSelected() }, enabled = selectedIds.isNotEmpty()) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onBackground)
                    }

                    IconButton(onClick = {
                        selectionMode = false
                        selectedIds.clear()
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No photos in this vault folder.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                }
                else -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        itemsIndexed(items) { index, entity ->
                            val file = File(entity.storedPath)
                            val selected = selectedIds.contains(entity.id)

                            VaultPhotoTile(
                                file = file,
                                selected = selected,
                                indexNumber = index + 1, // ✅ number badge
                                onClick = {
                                    if (selectionMode) toggleSelect(entity.id)
                                    else onOpenViewer(index)
                                },
                                onLongPress = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedIds.clear()
                                        selectedIds.add(entity.id)
                                    } else toggleSelect(entity.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete from Vault?") },
            text = { Text("This will permanently delete ${selectedIds.size} photo(s) from Secure Space.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    doDeleteSelected()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultPhotoTile(
    file: File,
    selected: Boolean,
    indexNumber: Int,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(shape)) {

            AsyncImage(
                model = file,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // ✅ number badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = indexNumber.toString(),
                    color = MaterialTheme.colorScheme.background,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
                )
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                )
            }
        }
    }
}
