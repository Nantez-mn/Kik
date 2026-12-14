package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.ManagedFile
import com.example.ui.FilesUiState
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.ManagedFileRow
import com.example.ui.components.RenameFileDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeFolderScreen(
    uiState: FilesUiState,
    onBack: () -> Unit,
    onSetupPin: (String) -> Unit,
    onUnlockWithPin: suspend (String) -> Boolean,
    onLockNow: () -> Unit,
    onPreviewFile: (ManagedFile) -> Unit,
    onEditFile: (ManagedFile) -> Unit = {},
    onConvertFile: (ManagedFile) -> Unit,
    onToggleStar: (ManagedFile) -> Unit,
    onRenameFile: (ManagedFile, String) -> Unit,
    onRestoreFromSafe: (ManagedFile) -> Unit,
    onExportDownloads: (ManagedFile) -> Unit,
    onShareFile: (ManagedFile) -> Unit,
    onOpenExternal: (ManagedFile) -> Unit,
    onDeleteFile: (ManagedFile) -> Unit
) {
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<ManagedFile?>(null) }
    var pendingRename by remember { mutableStateOf<ManagedFile?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = { Text("Safe folder") },
                actions = {
                    if (uiState.isSafeUnlocked) {
                        IconButton(onClick = {
                            pinInput = ""
                            onLockNow()
                        }) {
                            Icon(Icons.Rounded.Lock, "Lock safe folder", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!uiState.isSafeUnlocked) {
            // PIN Setup or PIN Unlock keypad
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (uiState.hasSafePin) Icons.Rounded.Lock else Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                val heading = when {
                    !uiState.hasSafePin && firstSetupPin == null -> "Create 4-digit Safe PIN"
                    !uiState.hasSafePin -> "Confirm your 4-digit PIN"
                    else -> "Enter PIN to unlock"
                }
                Text(heading, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pinError ?: "Files inside Safe folder stay hidden in private app storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (pinError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                // 4 PIN Dots
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < pinInput.length
                        Surface(
                            modifier = Modifier.size(16.dp),
                            shape = CircleShape,
                            color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {}
                    }
                }

                Spacer(Modifier.height(28.dp))

                val keypadRows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("", "0", "DEL")
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    keypadRows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            row.forEach { key ->
                                when (key) {
                                    "" -> Spacer(Modifier.size(72.dp))
                                    "DEL" -> {
                                        Surface(
                                            modifier = Modifier.size(72.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            onClick = {
                                                if (pinInput.isNotEmpty()) {
                                                    pinInput = pinInput.dropLast(1)
                                                    pinError = null
                                                }
                                            }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace")
                                            }
                                        }
                                    }
                                    else -> {
                                        Surface(
                                            modifier = Modifier.size(72.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            onClick = {
                                                if (pinInput.length < 4) {
                                                    val nextPin = pinInput + key
                                                    pinInput = nextPin
                                                    pinError = null
                                                    if (nextPin.length == 4) {
                                                        if (!uiState.hasSafePin) {
                                                            if (firstSetupPin == null) {
                                                                firstSetupPin = nextPin
                                                                pinInput = ""
                                                            } else if (firstSetupPin == nextPin) {
                                                                onSetupPin(nextPin)
                                                                pinInput = ""
                                                                firstSetupPin = null
                                                            } else {
                                                                pinError = "PINs did not match. Try again."
                                                                firstSetupPin = null
                                                                pinInput = ""
                                                            }
                                                        } else {
                                                            scope.launch {
                                                                val ok = onUnlockWithPin(nextPin)
                                                                if (!ok) {
                                                                    pinError = "Incorrect PIN. Try again."
                                                                    pinInput = ""
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = key,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.safeFiles.isEmpty()) {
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
                                Icon(
                                    Icons.Rounded.LockOpen,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text("Safe folder is empty", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Use 'Move to Safe folder' from any file's menu to store sensitive files privately.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.safeFiles, key = { it.id }) { file ->
                        ManagedFileRow(
                            file = file,
                            isSelected = false,
                            inSelectionMode = false,
                            onClick = { onPreviewFile(file) },
                            onLongClick = {},
                            onPreview = { onPreviewFile(file) },
                            onEdit = { onEditFile(file) },
                            onConvert = { onConvertFile(file) },
                            onToggleStar = { onToggleStar(file) },
                            onRename = { pendingRename = file },
                            onMoveSafe = { onRestoreFromSafe(file) },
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
            onConfirm = { onRenameFile(target, it) },
            onDismiss = { pendingRename = null }
        )
    }
}
