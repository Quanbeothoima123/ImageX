package com.example.imagex.ui.screens

import android.app.RecoverableSecurityException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import com.example.imagex.data.model.ImageItem
import com.example.imagex.data.vault.VaultPrefs
import com.example.imagex.ui.viewmodel.GalleryViewModel
import com.example.imagex.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderPhotosScreen(
    bucketId: Long,
    folderName: String,
    lastViewedIndex: Int,
    onBack: () -> Unit,
    onOpenViewer: (startIndex: Int) -> Unit
) {
    val galleryVm: GalleryViewModel = viewModel()
    val vaultVm: VaultViewModel = viewModel()

    val state by galleryVm.state.collectAsState()
    val vaultState by vaultVm.state.collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(bucketId) {
        galleryVm.loadImages(bucketId)
        vaultVm.refreshVault()
    }

    val photos = state.images

    // ✅ Grid state: keep scroll + restore last viewed index
    val gridState: LazyGridState = rememberSaveable(bucketId, folderName, saver = LazyGridState.Saver) {
        LazyGridState()
    }
    var appliedIndex by rememberSaveable(bucketId, folderName) { mutableStateOf(-2) }

    LaunchedEffect(lastViewedIndex, photos.size) {
        if (photos.isNotEmpty() && lastViewedIndex >= 0 && lastViewedIndex != appliedIndex) {
            val safe = lastViewedIndex.coerceIn(0, photos.lastIndex)
            val show = (safe - 3).coerceAtLeast(0)
            gridState.scrollToItem(show)
            appliedIndex = lastViewedIndex
        }
    }

    // ✅ Selection like Vault
    var selectionMode by remember { mutableStateOf(false) }
    val selectedIdx = remember { mutableStateListOf<Int>() }

    fun toggleSelect(i: Int) {
        if (selectedIdx.contains(i)) selectedIdx.remove(i) else selectedIdx.add(i)
    }

    fun selectedImages(): List<ImageItem> = selectedIdx.mapNotNull { idx -> photos.getOrNull(idx) }

    // ---------------- Delete flow (public) ----------------

    var showDeleteConfirm by remember { mutableStateOf(false) }

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) {
        // after system confirm finishes -> reload
        selectedIdx.clear()
        selectionMode = false
        scope.launch { galleryVm.loadImages(bucketId) }
    }

    suspend fun requestDeleteUris(ctx: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return

        val resolver = ctx.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(resolver, uris)
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            return
        }

        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            try {
                uris.forEach { resolver.delete(it, null, null) }
                selectedIdx.clear()
                selectionMode = false
                galleryVm.loadImages(bucketId)
            } catch (e: RecoverableSecurityException) {
                val intentSender = e.userAction.actionIntent.intentSender
                deleteLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            } catch (_: Throwable) {
                // best effort
                selectedIdx.clear()
                selectionMode = false
                galleryVm.loadImages(bucketId)
            }
            return
        }

        try { uris.forEach { resolver.delete(it, null, null) } } catch (_: Throwable) {}
        selectedIdx.clear()
        selectionMode = false
        galleryVm.loadImages(bucketId)
    }

    // ---------------- Lock-to-vault flow (public) ----------------

    var showSetupPass by remember { mutableStateOf(false) }
    var showEnterPass by remember { mutableStateOf(false) }
    var showPickFolder by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun startLockFlow() {
        errorMsg = null
        if (selectedIdx.isEmpty()) return
        if (!vaultState.isSetup) showSetupPass = true else showEnterPass = true
    }

    // after lock -> request delete originals (same as previous logic)
    suspend fun requestDeleteOriginals(ctx: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return

        val resolver = ctx.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(resolver, uris)
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            return
        }

        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            try {
                uris.forEach { resolver.delete(it, null, null) }
                selectedIdx.clear()
                selectionMode = false
                galleryVm.loadImages(bucketId)
            } catch (e: RecoverableSecurityException) {
                val intentSender = e.userAction.actionIntent.intentSender
                deleteLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            } catch (_: Throwable) {
                selectedIdx.clear()
                selectionMode = false
                galleryVm.loadImages(bucketId)
            }
            return
        }

        try { uris.forEach { resolver.delete(it, null, null) } } catch (_: Throwable) {}
        selectedIdx.clear()
        selectionMode = false
        galleryVm.loadImages(bucketId)
    }

    // ---------------- UI ----------------

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {

            // Top bar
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
                        selectedIdx.clear()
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
                            text = "${selectedIdx.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    } else if (photos.isNotEmpty()) {
                        Text(
                            text = "${photos.size} photos",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }

                if (selectionMode) {
                    IconButton(onClick = {
                        selectedIdx.clear()
                        selectedIdx.addAll(photos.indices)
                    }) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Select all", tint = MaterialTheme.colorScheme.onBackground)
                    }

                    IconButton(onClick = { showDeleteConfirm = true }, enabled = selectedIdx.isNotEmpty()) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onBackground)
                    }

                    IconButton(onClick = { startLockFlow() }, enabled = selectedIdx.isNotEmpty()) {
                        Icon(Icons.Filled.Lock, contentDescription = "Lock", tint = MaterialTheme.colorScheme.onBackground)
                    }

                    IconButton(onClick = {
                        selectionMode = false
                        selectedIdx.clear()
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Error: ${state.error}", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                }
                photos.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No images in this folder.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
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
                        itemsIndexed(photos) { index, item ->
                            val isSelected = selectedIdx.contains(index)

                            PublicPhotoTile(
                                item = item,
                                indexNumber = index + 1, // ✅ number badge
                                selected = isSelected,
                                onClick = {
                                    if (selectionMode) toggleSelect(index)
                                    else onOpenViewer(index)
                                },
                                onLongPress = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedIdx.clear()
                                        selectedIdx.add(index)
                                    } else toggleSelect(index)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // ---------------- Dialogs ----------------

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete photos?") },
            text = { Text("This will delete ${selectedIdx.size} photo(s) from your device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    val uris = selectedImages().map { it.uri }
                    scope.launch { requestDeleteUris(context, uris) }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showSetupPass) {
        SetupPasswordDialog(
            onDismiss = { showSetupPass = false },
            onConfirm = { pass ->
                scope.launch {
                    VaultPrefs.setupPassword(context, pass)
                    vaultVm.refreshVault()
                    showSetupPass = false
                    showPickFolder = true
                }
            }
        )
    }

    if (showEnterPass) {
        EnterPasswordDialog(
            onDismiss = { showEnterPass = false },
            onConfirm = { pass ->
                scope.launch {
                    val ok = VaultPrefs.verify(context, pass)
                    if (ok) {
                        showEnterPass = false
                        showPickFolder = true
                    } else errorMsg = "Wrong password"
                }
            }
        )
    }

    if (showPickFolder) {
        PickVaultFolderDialog(
            existing = vaultState.folders.map { it.name },
            onDismiss = { showPickFolder = false },
            onConfirm = { vaultFolder ->
                val chosen = selectedImages()
                vaultVm.lockSelected(
                    images = chosen,
                    folderName = vaultFolder,
                    onDone = {
                        showPickFolder = false
                        val uris = chosen.map { it.uri }
                        scope.launch { requestDeleteOriginals(context, uris) }
                    },
                    onError = { msg -> errorMsg = msg }
                )
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PublicPhotoTile(
    item: ImageItem,
    indexNumber: Int,
    selected: Boolean,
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
                model = item.uri,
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

// -------- Dialogs reused (copy from SelectionScreen) --------

@Composable
private fun SetupPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Setup Secure Space") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("New password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text("Confirm password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                err = null
                val p = pass.trim()
                val c = confirm.trim()
                if (p.length < 4) { err = "Password too short (min 4)"; return@TextButton }
                if (p != c) { err = "Passwords do not match"; return@TextButton }
                onConfirm(p)
            }) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EnterPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pass by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter password") },
        text = {
            OutlinedTextField(
                value = pass,
                onValueChange = { pass = it },
                label = { Text("Password") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(pass.trim()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PickVaultFolderDialog(
    existing: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vault folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name (new or existing)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing.isNotEmpty()) {
                    Text(
                        text = "Existing: ${existing.take(6).joinToString(", ")}",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val finalName = name.trim().ifEmpty { "Private" }
                onConfirm(finalName)
            }) { Text("Lock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
