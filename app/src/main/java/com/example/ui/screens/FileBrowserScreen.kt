package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.FileCategory
import com.example.model.FileOrigin
import com.example.model.FolderItem
import com.example.model.ManagedFile
import com.example.model.SortOption
import com.example.ui.FilesUiState
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.ManagedFileRow
import com.example.ui.components.RenameFileDialog

sealed interface BrowserScope {
    data object RecentAll : BrowserScope
    data class Category(val category: FileCategory) : BrowserScope
    data object Starred : BrowserScope
    data object InternalStorage : BrowserScope
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    scope: BrowserScope,
    uiState: FilesUiState,
    listDirectories: (String) -> List<FolderItem>,
    onBack: () -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (List<ManagedFile>) -> Unit,
    onClearSelection: () -> Unit,
    onManualRescan: () -> Unit,
    onCreateFolder: (String, String, () -> Unit) -> Unit,
    onPreviewFile: (ManagedFile) -> Unit,
    onEditFile: (ManagedFile) -> Unit = {},
    onConvertFile: (ManagedFile) -> Unit,
    onBatchImagesToPdf: (List<ManagedFile>) -> Unit,
    onBatchZip: (List<ManagedFile>) -> Unit,
    onToggleStar: (ManagedFile) -> Unit,
    onRenameFile: (ManagedFile, String) -> Unit,
    onMoveSafe: (ManagedFile) -> Unit,
    onExportDownloads: (ManagedFile) -> Unit,
    onShareFile: (ManagedFile) -> Unit,
    onOpenExternal: (ManagedFile) -> Unit,
    onDeleteFiles: (List<ManagedFile>) -> Unit
) {
    var currentRelDir by remember(scope) { mutableStateOf("") }
    var dirRefreshTick by remember { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }
    var pendingDeleteList by remember { mutableStateOf<List<ManagedFile>?>(null) }
    var pendingRename by remember { mutableStateOf<ManagedFile?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.selectedIds.isNotEmpty() || (scope is BrowserScope.InternalStorage && currentRelDir.isNotEmpty())) {
        when {
            uiState.selectedIds.isNotEmpty() -> onClearSelection()
            scope is BrowserScope.InternalStorage && currentRelDir.isNotEmpty() -> {
                currentRelDir = currentRelDir.substringBeforeLast('/', "")
            }
        }
    }

    val displayedFiles = remember(scope, uiState.files, uiState.starredFiles, currentRelDir) {
        when (scope) {
            BrowserScope.RecentAll -> uiState.files.sortedByDescending { it.lastModified }
            is BrowserScope.Category -> {
                if (scope.category == FileCategory.DOWNLOADS) {
                    uiState.files.filter { it.isInDownloads || it.category == FileCategory.DOWNLOADS }
                } else {
                    uiState.files.filter { it.category == scope.category }
                }
            }
            BrowserScope.Starred -> uiState.starredFiles
            BrowserScope.InternalStorage -> {
                uiState.files.filter { file ->
                    if (file.origin == FileOrigin.SAFE_FOLDER) return@filter false
                    val parent = file.relativePath.substringBeforeLast('/', "")
                    parent == currentRelDir
                }
            }
        }
    }

    val subDirectories = remember(scope, currentRelDir, dirRefreshTick, uiState.hasAllFilesAccess) {
        if (scope is BrowserScope.InternalStorage) listDirectories(currentRelDir) else emptyList()
    }

    val title = when (scope) {
        BrowserScope.RecentAll -> "Recent files"
        is BrowserScope.Category -> scope.category.label
        BrowserScope.Starred -> "Starred"
        BrowserScope.InternalStorage -> if (currentRelDir.isEmpty()) "Internal storage" else currentRelDir.substringAfterLast('/')
    }

    val selectedFiles = remember(displayedFiles, uiState.selectedIds) {
        displayedFiles.filter { uiState.selectedIds.contains(it.id) }
    }
    val inSelectionMode = selectedFiles.isNotEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (inSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Rounded.Close, "Clear selection")
                        }
                    },
                    title = {
                        Text(
                            text = "${selectedFiles.size} selected",
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    actions = {
                        IconButton(onClick = { onSelectAll(displayedFiles) }) {
                            Icon(Icons.Rounded.SelectAll, "Select all")
                        }
                        if (selectedFiles.size == 1) {
                            IconButton(onClick = {
                                val target = selectedFiles.first()
                                onClearSelection()
                                onConvertFile(target)
                            }) {
                                Icon(Icons.Rounded.SwapHoriz, "Convert file")
                            }
                        } else if (selectedFiles.all { it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp") }) {
                            IconButton(onClick = {
                                val imgs = selectedFiles.toList()
                                onClearSelection()
                                onBatchImagesToPdf(imgs)
                            }) {
                                Icon(Icons.Rounded.PictureAsPdf, "Combine images to PDF")
                            }
                        }
                        IconButton(onClick = {
                            val items = selectedFiles.toList()
                            onClearSelection()
                            onBatchZip(items)
                        }) {
                            Icon(Icons.Rounded.FolderZip, "Compress to ZIP")
                        }
                        IconButton(
                            onClick = { pendingDeleteList = selectedFiles },
                            modifier = Modifier.testTag("batch_delete_button")
                        ) {
                            Icon(Icons.Rounded.Delete, "Delete selected", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = {
                            if (scope is BrowserScope.InternalStorage && currentRelDir.isNotEmpty()) {
                                currentRelDir = currentRelDir.substringBeforeLast('/', "")
                            } else {
                                onBack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${displayedFiles.size} file(s) · Live single-item sync",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        if (scope is BrowserScope.InternalStorage) {
                            IconButton(onClick = { showNewFolderDialog = true }) {
                                Icon(Icons.Rounded.CreateNewFolder, "New folder")
                            }
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, "Sort")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                SortOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                opt.label,
                                                fontWeight = if (opt == uiState.sortOption) FontWeight.Bold else FontWeight.Normal,
                                                color = if (opt == uiState.sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            showSortMenu = false
                                            onSortChange(opt)
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onManualRescan) {
                            Icon(Icons.Rounded.Refresh, "Refresh index")
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (scope is BrowserScope.InternalStorage) {
                item {
                    val parts = if (currentRelDir.isBlank()) emptyList() else currentRelDir.split("/")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            AssistChip(
                                onClick = { currentRelDir = "" },
                                label = { Text("Internal Storage") }
                            )
                        }
                        parts.forEachIndexed { idx, segment ->
                            item {
                                val targetPath = parts.take(idx + 1).joinToString("/")
                                AssistChip(
                                    onClick = { currentRelDir = targetPath },
                                    label = { Text(segment) }
                                )
                            }
                        }
                    }
                }
            }

            if (subDirectories.isNotEmpty()) {
                items(subDirectories, key = { "dir_${it.absolutePath}" }) { folder ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { currentRelDir = folder.relativePath },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${folder.childCount} item(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (displayedFiles.isEmpty() && subDirectories.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Nothing here yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Files added to this folder or category are detected automatically.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayedFiles, key = { it.id }) { file ->
                    val selected = uiState.selectedIds.contains(file.id)
                    ManagedFileRow(
                        file = file,
                        isSelected = selected,
                        inSelectionMode = inSelectionMode,
                        onClick = {
                            if (inSelectionMode) onToggleSelect(file.id) else onPreviewFile(file)
                        },
                        onLongClick = { onToggleSelect(file.id) },
                        onPreview = { onPreviewFile(file) },
                        onEdit = { onEditFile(file) },
                        onConvert = { onConvertFile(file) },
                        onToggleStar = { onToggleStar(file) },
                        onRename = { pendingRename = file },
                        onMoveSafe = { onMoveSafe(file) },
                        onExportDownloads = { onExportDownloads(file) },
                        onShare = { onShareFile(file) },
                        onOpenExternal = { onOpenExternal(file) },
                        onDelete = { pendingDeleteList = listOf(file) }
                    )
                }
            }
        }
    }

    pendingDeleteList?.let { targets ->
        DeleteConfirmDialog(
            files = targets,
            onConfirm = {
                onDeleteFiles(targets)
                pendingDeleteList = null
            },
            onDismiss = { pendingDeleteList = null }
        )
    }

    pendingRename?.let { target ->
        RenameFileDialog(
            file = target,
            onConfirm = { newName -> onRenameFile(target, newName) },
            onDismiss = { pendingRename = null }
        )
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    label = { Text("Folder name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(currentRelDir, folderName) { dirRefreshTick++ }
                        showNewFolderDialog = false
                    },
                    enabled = folderName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }
}
