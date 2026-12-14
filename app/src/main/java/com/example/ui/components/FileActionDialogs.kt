package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ManagedFile
import com.example.util.FileUtils

private val EDITABLE_DOCUMENT_EXTENSIONS = setOf(
    "pdf", "docx", "xlsx", "pptx", "csv", "tsv", "txt", "md", "markdown", "html", "htm", "json", "xml", "log"
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ManagedFileRow(
    file: ManagedFile,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPreview: () -> Unit,
    onEdit: () -> Unit = {},
    onConvert: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: () -> Unit,
    onMoveSafe: () -> Unit,
    onExportDownloads: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        tonalElevation = if (isSelected) 4.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelected) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                FileTypeBadgeIcon(file = file, size = 44.dp)
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = FileUtils.formatFileSize(file.sizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = file.parentFolder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!inSelectionMode) {
                IconButton(onClick = onConvert) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Convert ${file.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More actions for ${file.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FileOverflowMenu(
                        file = file,
                        expanded = menuExpanded,
                        onDismiss = { menuExpanded = false },
                        onPreview = onPreview,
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
            }
        }
    }
}

@Composable
fun FileOverflowMenu(
    file: ManagedFile,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onPreview: () -> Unit,
    onEdit: () -> Unit = {},
    onConvert: () -> Unit,
    onToggleStar: () -> Unit,
    onRename: () -> Unit,
    onMoveSafe: () -> Unit,
    onExportDownloads: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onDelete: () -> Unit
) {
    val isEditableDoc = file.extension.lowercase() in EDITABLE_DOCUMENT_EXTENSIONS
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Preview inside app") },
            leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
            onClick = { onDismiss(); onPreview() }
        )
        if (isEditableDoc) {
            DropdownMenuItem(
                text = { Text("Edit in document editor") },
                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { onDismiss(); onEdit() }
            )
        }
        DropdownMenuItem(
            text = { Text("Convert format…") },
            leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null, tint = MaterialTheme.colorScheme.primary) },
            onClick = { onDismiss(); onConvert() }
        )
        DropdownMenuItem(
            text = { Text("Open with external app") },
            leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) },
            onClick = { onDismiss(); onOpenExternal() }
        )
        DropdownMenuItem(
            text = { Text(if (file.isStarred) "Remove from Starred" else "Add to Starred") },
            leadingIcon = {
                Icon(
                    if (file.isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                    null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            onClick = { onDismiss(); onToggleStar() }
        )
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
            onClick = { onDismiss(); onRename() }
        )
        DropdownMenuItem(
            text = { Text(if (file.isInSafeFolder) "Restore out of Safe folder" else "Move to Safe folder") },
            leadingIcon = { Icon(if (file.isInSafeFolder) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null) },
            onClick = { onDismiss(); onMoveSafe() }
        )
        DropdownMenuItem(
            text = { Text("Save to Downloads") },
            leadingIcon = { Icon(Icons.Rounded.Download, null) },
            onClick = { onDismiss(); onExportDownloads() }
        )
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(Icons.Rounded.Share, null) },
            onClick = { onDismiss(); onShare() }
        )
        DropdownMenuItem(
            text = { Text("Delete (no rescan)", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete() }
        )
    }
}

@Composable
fun DeleteConfirmDialog(
    files: List<ManagedFile>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val label = if (files.size == 1) "\"${files.first().name}\"" else "${files.size} selected files"
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete $label?") },
        text = {
            Text(
                "Removes the file permanently and updates your view instantaneously without triggering a storage rescan.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Delete", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RenameFileDialog(
    file: ManagedFile,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(file.id) { mutableStateOf(file.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename file") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("File name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(name); onDismiss() }, enabled = name.isNotBlank()) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateDocumentDialog(
    onConfirm: (fileName: String, content: String) -> Unit,
    onDismiss: () -> Unit
) {
    var fileName by remember { mutableStateOf("notes.md") }
    var content by remember { mutableStateOf("# Project Notes\n\nWrite content here to view or convert to PDF / DOCX.") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create document") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    singleLine = true,
                    label = { Text("Filename (.txt, .md, .csv, .html, .json)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    minLines = 4,
                    maxLines = 8,
                    label = { Text("Document text") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(fileName.trim(), content); onDismiss() },
                enabled = fileName.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
