package com.example.imagex.ui.screens

import android.app.RecoverableSecurityException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelectAll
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

// ✅ MUST be top-level (NOT inside composable) to avoid "Enum entry is uninitialized here"
private enum class PendingAction {
    LOCK_DELETE_ORIGINALS,
    DELETE_ONLY
}

@Composable
fun SelectionScreen(
    bucketId: Long,
    folderName: String,
    startIndex: Int,
    onBack: () -> Unit,
    onLockDoneGoVault: () -> Unit
) {
    val galleryVm: GalleryViewModel = viewModel()
    val vaultVm: VaultViewModel = viewModel()

    val galleryState by galleryVm.state.collectAsState()
    val vaultState by vaultVm.state.collectAsState()

    LaunchedEffect(bucketId) {
        galleryVm.loadImages(bucketId)
        vaultVm.refreshVault()
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    val photos = galleryState.images
    val selected = remember { mutableStateListOf<Int>() }

    // ✅ keep scroll position even when dialogs show / recomposition
    val gridState: LazyGridState = rememberSaveable(saver = LazyGridState.Saver) {
        LazyGridState()
    }

    // ✅ scroll to where user long-pressed (only once when entering selection)
    var didInitialScroll by rememberSaveable(bucketId) { mutableStateOf(false) }
    LaunchedEffect(photos.size, startIndex) {
        if (!didInitialScroll && photos.isNotEmpty()) {
            val target = startIndex.coerceIn(0, photos.lastIndex)
            val show = (target - 3).coerceAtLeast(0)
            gridState.scrollToItem(show)
            didInitialScroll = true
        }
    }

    var showSetupPass by remember { mutableStateOf(false) }
    var showEnterPass by remember { mutableStateOf(false) }
    var showPickFolder by remember { mutableStateOf(false) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var pendingAction by remember { mutableStateOf(PendingAction.LOCK_DELETE_ORIGINALS) }

    fun chosenImages(): List<ImageItem> = selected.mapNotNull { idx -> photos.getOrNull(idx) }

    // Launcher for system delete confirmation (API 29/30+ flows)
    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { _ ->
        when (pendingAction) {
            PendingAction.LOCK_DELETE_ORIGINALS -> {
                selected.clear()
                onLockDoneGoVault()
            }
            PendingAction.DELETE_ONLY -> {
                selected.clear()
                // reload current folder so UI updates
                scope.launch { galleryVm.loadImages(bucketId) }
            }
        }
    }

    fun startLockFlow() {
        errorMsg = null
        if (selected.isEmpty()) return
        pendingAction = PendingAction.LOCK_DELETE_ORIGINALS
        if (!vaultState.isSetup) showSetupPass = true else showEnterPass = true
    }

    fun startDeleteFlow() {
        errorMsg = null
        if (selected.isEmpty()) return
        pendingAction = PendingAction.DELETE_ONLY
        showDeleteConfirm = true
    }

    suspend fun requestDeleteUris(ctx: Context, uris: List<Uri>) {
        if (uris.isEmpty()) {
            // nothing to delete
            when (pendingAction) {
                PendingAction.LOCK_DELETE_ORIGINALS -> {
                    selected.clear()
                    onLockDoneGoVault()
                }
                PendingAction.DELETE_ONLY -> {
                    selected.clear()
                    galleryVm.loadImages(bucketId)
                }
            }
            return
        }

        val resolver = ctx.contentResolver

        // Android 11+ (API 30+): always ask system confirm
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(resolver, uris)
            deleteLauncher.launch(
                IntentSenderRequest.Builder(pi.intentSender).build()
            )
            return
        }

        // Android 10 (API 29): try delete, if needs permission -> RecoverableSecurityException
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            try {
                uris.forEach { resolver.delete(it, null, null) }
                // success, act immediately (no launcher)
                when (pendingAction) {
                    PendingAction.LOCK_DELETE_ORIGINALS -> {
                        selected.clear()
                        onLockDoneGoVault()
                    }
                    PendingAction.DELETE_ONLY -> {
                        selected.clear()
                        galleryVm.loadImages(bucketId)
                    }
                }
            } catch (e: RecoverableSecurityException) {
                // Safe on API 29 devices
                val intentSender = e.userAction.actionIntent.intentSender
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(intentSender).build()
                )
            } catch (_: Throwable) {
                errorMsg = when (pendingAction) {
                    PendingAction.LOCK_DELETE_ORIGINALS -> "Copied to Secure Space, but cannot delete originals on this device."
                    PendingAction.DELETE_ONLY -> "Cannot delete on this device."
                }
                // still proceed with best UX:
                when (pendingAction) {
                    PendingAction.LOCK_DELETE_ORIGINALS -> {
                        selected.clear()
                        onLockDoneGoVault()
                    }
                    PendingAction.DELETE_ONLY -> {
                        selected.clear()
                        galleryVm.loadImages(bucketId)
                    }
                }
            }
            return
        }

        // Android 9 and below: best effort
        try {
            uris.forEach { resolver.delete(it, null, null) }
        } catch (_: Throwable) {
            // ignore
        }

        when (pendingAction) {
            PendingAction.LOCK_DELETE_ORIGINALS -> {
                selected.clear()
                onLockDoneGoVault()
            }
            PendingAction.DELETE_ONLY -> {
                selected.clear()
                galleryVm.loadImages(bucketId)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // Top selection bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                Text(
                    text = "${selected.size} selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )

                Spacer(Modifier.weight(1f))

                IconButton(onClick = {
                    selected.clear()
                    selected.addAll(photos.indices)
                }) {
                    Icon(
                        Icons.Filled.SelectAll,
                        contentDescription = "Select all",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                // ✅ NEW: DELETE (public only)
                IconButton(
                    onClick = { startDeleteFlow() },
                    enabled = selected.isNotEmpty()
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete",
                        tint = if (selected.isNotEmpty()) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
                    )
                }

                // Lock to vault
                IconButton(
                    onClick = { startLockFlow() },
                    enabled = selected.isNotEmpty()
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = "Lock",
                        tint = if (selected.isNotEmpty()) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
                    )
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
                galleryState.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                galleryState.error != null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Error: ${galleryState.error}",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }

                photos.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No images in this folder.",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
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
                            SelectablePhotoTile(
                                item = item,
                                selected = selected.contains(index),
                                onToggle = {
                                    if (selected.contains(index)) selected.remove(index) else selected.add(index)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // -------------------- Confirm Delete Dialog --------------------

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete photos?") },
            text = {
                Text("This will delete ${selected.size} photo(s) from your device gallery.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    val uris = chosenImages().map { it.uri }
                    scope.launch {
                        pendingAction = PendingAction.DELETE_ONLY
                        requestDeleteUris(context, uris)
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // -------------------- Dialogs flow (Lock to vault) --------------------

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
                    } else {
                        errorMsg = "Wrong password"
                    }
                }
            }
        )
    }

    if (showPickFolder) {
        PickVaultFolderDialog(
            existing = vaultState.folders.map { it.name },
            onDismiss = { showPickFolder = false },
            onConfirm = { vaultFolder ->
                val chosen = chosenImages()
                vaultVm.lockSelected(
                    images = chosen,
                    folderName = vaultFolder,
                    onDone = {
                        showPickFolder = false
                        val uris = chosen.map { it.uri }
                        scope.launch {
                            pendingAction = PendingAction.LOCK_DELETE_ORIGINALS
                            requestDeleteUris(context, uris)
                        }
                    },
                    onError = { msg -> errorMsg = msg }
                )
            }
        )
    }
}

@Composable
private fun SelectablePhotoTile(
    item: ImageItem,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clickable(onClick = onToggle),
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

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// -------------------- Dialog components (FULL) --------------------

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
