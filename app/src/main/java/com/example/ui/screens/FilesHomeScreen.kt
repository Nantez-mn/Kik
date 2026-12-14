package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FileCategory
import com.example.model.ManagedFile
import com.example.ui.FilesUiState
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.FileOverflowMenu
import com.example.ui.components.ManagedFileRow
import com.example.ui.components.RecentCardPreview
import com.example.ui.components.RenameFileDialog
import com.example.ui.theme.AppThemeMode
import com.example.util.FileUtils

@Composable
fun FilesHomeScreen(
    uiState: FilesUiState,
    onOpenDrawer: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCycleTheme: () -> Unit,
    onManualRescan: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onOpenRecentAll: () -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
    onOpenStarred: () -> Unit,
    onOpenSafeFolder: () -> Unit,
    onOpenInternalStorage: () -> Unit,
    onOpenConverterHub: () -> Unit,
    onPreviewFile: (ManagedFile) -> Unit,
    onEditFile: (ManagedFile) -> Unit = {},
    onOpenCreateHub: () -> Unit = {},
    onConvertFile: (ManagedFile) -> Unit,
    onToggleStar: (ManagedFile) -> Unit,
    onRenameFile: (ManagedFile, String) -> Unit,
    onMoveSafe: (ManagedFile) -> Unit,
    onExportDownloads: (ManagedFile) -> Unit,
    onShareFile: (ManagedFile) -> Unit,
    onOpenExternal: (ManagedFile) -> Unit,
    onDeleteFile: (ManagedFile) -> Unit,
    onCreateQuickDoc: (String, String) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<ManagedFile?>(null) }
    var pendingRename by remember { mutableStateOf<ManagedFile?>(null) }
    var showCollectionsMenu by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenConverterHub,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .size(62.dp)
                    .testTag("converter_center_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = "Open File Converter Hub",
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            TopSearchPillBar(
                query = uiState.searchQuery,
                themeMode = uiState.themeMode,
                isScanning = uiState.isScanning,
                onOpenDrawer = onOpenDrawer,
                onQueryChange = onSearchQueryChange,
                onCycleTheme = onCycleTheme,
                onManualRescan = onManualRescan
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (!uiState.hasAllFilesAccess) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            tonalElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Security,
                                        null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "All Files Access Required",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = "Grant All Files Access so NANTEZFILES can automatically index your device Downloads, Documents, Media, and ZIPs in the background.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Button(
                                    onClick = onRequestAllFilesAccess,
                                    modifier = Modifier.testTag("grant_all_files_button")
                                ) {
                                    Text("Allow All Files Access")
                                }
                            }
                        }
                    }
                }

                if (uiState.searchQuery.isNotBlank()) {
                    item {
                        Text(
                            text = "${uiState.files.size} matching file(s)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (uiState.files.isEmpty()) {
                        item {
                            EmptyHintCard(
                                title = "No files match \"${uiState.searchQuery}\"",
                                subtitle = "Try another filename or extension (pdf, docx, jpg, mp3, mp4, zip).",
                                onCreateDoc = onOpenCreateHub,
                                onOpenConverter = onOpenConverterHub
                            )
                        }
                    } else {
                        items(uiState.files, key = { it.id }) { file ->
                            ManagedFileRow(
                                file = file,
                                isSelected = false,
                                inSelectionMode = false,
                                onClick = { onPreviewFile(file) },
                                onLongClick = { onConvertFile(file) },
                                onPreview = { onPreviewFile(file) },
                                onEdit = { onEditFile(file) },
                                onConvert = { onConvertFile(file) },
                                onToggleStar = { onToggleStar(file) },
                                onRename = { pendingRename = file },
                                onMoveSafe = { onMoveSafe(file) },
                                onExportDownloads = { onExportDownloads(file) },
                                onShare = { onShareFile(file) },
                                onOpenExternal = { onOpenExternal(file) },
                                onDelete = { pendingDelete = file }
                            )
                        }
                    }
                } else {
                    // Quick Action Chips (no Import / Link Folder)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = onOpenCreateHub,
                                label = { Text("New Doc") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.NoteAdd, null, modifier = Modifier.size(16.dp))
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    leadingIconContentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("home_new_doc_chip")
                            )
                            AssistChip(
                                onClick = onOpenConverterHub,
                                label = { Text("PDF ↔ DOCX") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                            AssistChip(
                                onClick = onOpenInternalStorage,
                                label = { Text("Browse Storage") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PhoneAndroid, null, modifier = Modifier.size(16.dp))
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    leadingIconContentColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }

                    // Recent Section
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                TextButton(
                                    onClick = onOpenRecentAll,
                                    modifier = Modifier.testTag("see_all_recent_button")
                                ) {
                                    Text(
                                        text = "See all",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (uiState.recentFiles.isEmpty()) {
                                EmptyHintCard(
                                    title = if (uiState.isScanning) "Scanning device storage…" else "No files found yet",
                                    subtitle = if (uiState.hasAllFilesAccess) {
                                        "Files added to Downloads, Documents, or Media appear here automatically via live watchers."
                                    } else {
                                        "Allow All Files Access above to automatically index your device storage."
                                    },
                                    onCreateDoc = onOpenCreateHub,
                                    onOpenConverter = onOpenConverterHub
                                )
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(uiState.recentFiles, key = { it.id }) { file ->
                                        RecentFileCard(
                                            file = file,
                                            onClick = { onPreviewFile(file) },
                                            onEdit = { onEditFile(file) },
                                            onConvert = { onConvertFile(file) },
                                            onToggleStar = { onToggleStar(file) },
                                            onRename = { pendingRename = file },
                                            onMoveSafe = { onMoveSafe(file) },
                                            onExportDownloads = { onExportDownloads(file) },
                                            onShare = { onShareFile(file) },
                                            onOpenExternal = { onOpenExternal(file) },
                                            onDelete = { pendingDelete = file }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Categories 2-Column Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Categories",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val catItems = listOf(
                                Triple(FileCategory.DOWNLOADS, Icons.Rounded.Download, "Downloads"),
                                Triple(FileCategory.IMAGES, Icons.Rounded.Image, "Images"),
                                Triple(FileCategory.VIDEOS, Icons.Rounded.VideoLibrary, "Videos"),
                                Triple(FileCategory.AUDIO, Icons.Rounded.AudioFile, "Audio"),
                                Triple(FileCategory.DOCUMENTS, Icons.Rounded.Description, "Documents"),
                                Triple(FileCategory.ARCHIVES, Icons.Rounded.FolderZip, "Converted & ZIPs")
                            )
                            catItems.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { (category, icon, title) ->
                                        val summary = uiState.categorySummaries[category]
                                        val subtitle = if ((summary?.count ?: 0) > 0) {
                                            FileUtils.formatCompactStorage(summary?.totalBytes ?: 0L)
                                        } else {
                                            "0 items"
                                        }
                                        DashboardTileCard(
                                            icon = icon,
                                            title = title,
                                            subtitle = subtitle,
                                            onClick = { onOpenCategory(category) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("category_${category.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Collections 2-Column Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Collections",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Box {
                                    IconButton(onClick = { showCollectionsMenu = true }) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Collections options",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showCollectionsMenu,
                                        onDismissRequest = { showCollectionsMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Open Starred") },
                                            onClick = { showCollectionsMenu = false; onOpenStarred() }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Open Safe folder") },
                                            onClick = { showCollectionsMenu = false; onOpenSafeFolder() }
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DashboardTileCard(
                                    icon = Icons.Rounded.StarOutline,
                                    title = "Starred",
                                    subtitle = if (uiState.starredFiles.isNotEmpty()) "${uiState.starredFiles.size} files" else null,
                                    onClick = onOpenStarred,
                                    modifier = Modifier.weight(1f).testTag("collection_starred")
                                )
                                DashboardTileCard(
                                    icon = Icons.Rounded.Lock,
                                    title = "Safe folder",
                                    subtitle = if (uiState.safeFiles.isNotEmpty()) "${uiState.safeFiles.size} protected" else null,
                                    onClick = onOpenSafeFolder,
                                    modifier = Modifier.weight(1f).testTag("collection_safe_folder")
                                )
                            }
                        }
                    }

                    // All storage 2-Column Grid (Internal Storage + Converted Files — zero manual Link Folder!)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "All storage",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val convertedCount = uiState.categorySummaries[FileCategory.ARCHIVES]?.count ?: 0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DashboardTileCard(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    title = "Internal storage",
                                    subtitle = "${FileUtils.formatCompactStorage(uiState.storageStats.freeBytes)} free",
                                    onClick = onOpenInternalStorage,
                                    modifier = Modifier.weight(1f).testTag("storage_internal")
                                )
                                DashboardTileCard(
                                    icon = Icons.Rounded.SwapHoriz,
                                    title = "Converted files",
                                    subtitle = if (convertedCount > 0) "$convertedCount item(s)" else "Converter hub",
                                    onClick = onOpenConverterHub,
                                    modifier = Modifier.weight(1f).testTag("storage_converted")
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Live FileObserver & MediaStore sync · No rescan on delete",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        DeleteConfirmDialog(
            files = listOf(target),
            onConfirm = {
                onDeleteFile(target)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }

    pendingRename?.let { target ->
        RenameFileDialog(
            file = target,
            onConfirm = { newName -> onRenameFile(target, newName) },
            onDismiss = { pendingRename = null }
        )
    }
}

@Composable
private fun TopSearchPillBar(
    query: String,
    themeMode: AppThemeMode,
    isScanning: Boolean,
    onOpenDrawer: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCycleTheme: () -> Unit,
    onManualRescan: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(54.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open menu",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search 'invoice'",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_input")
                )
            }

            AnimatedVisibility(visible = query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onCycleTheme,
                modifier = Modifier.testTag("theme_cycle_button")
            ) {
                Icon(
                    imageVector = when (themeMode) {
                        AppThemeMode.DARK -> Icons.Rounded.DarkMode
                        AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                        AppThemeMode.SYSTEM -> Icons.Rounded.AutoFixHigh
                    },
                    contentDescription = "Switch theme (${themeMode.label})",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onManualRescan,
                modifier = Modifier.testTag("manual_rescan_button")
            ) {
                Icon(
                    imageVector = if (query.isEmpty()) Icons.Rounded.Refresh else Icons.Rounded.Search,
                    contentDescription = "Refresh storage index",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (isScanning) Modifier.rotate(rotation) else Modifier
                )
            }
        }
    }
}

@Composable
private fun RecentFileCard(
    file: ManagedFile,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onConvert: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: () -> Unit,
    onMoveSafe: () -> Unit,
    onExportDownloads: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .width(154.dp)
            .height(188.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            RecentCardPreview(file = file, modifier = Modifier.fillMaxSize())

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xD9120D1F))
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x99161124),
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { menuExpanded = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "File options",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                FileOverflowMenu(
                    file = file,
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onPreview = onClick,
                    onEdit = onEdit,
                    onConvert = onConvert,
                    onToggleStar = onToggleStar,
                    onRename = onRename,
                    onMoveSafe = onMoveSafe,
                    onExportDownloads = onExportDownloads,
                    onShare = onShare,
                    onOpenExternal = onOpenExternal,
                    onDelete = onDelete
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = file.sourceTag.ifBlank { file.parentFolder },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFDCD2F2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DashboardTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHintCard(
    title: String,
    subtitle: String,
    onCreateDoc: () -> Unit,
    onOpenConverter: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = onCreateDoc,
                    label = { Text("New doc") },
                    leadingIcon = { Icon(Icons.Rounded.NoteAdd, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = onOpenConverter,
                    label = { Text("Converter") },
                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(16.dp)) }
                )
            }
        }
    }
}
