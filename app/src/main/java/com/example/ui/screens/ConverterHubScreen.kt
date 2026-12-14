package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.converter.ConversionCatalog
import com.example.converter.ConversionFormat
import com.example.converter.ConversionOption
import com.example.converter.PdfToDocxMode
import com.example.model.ManagedFile
import com.example.ui.ConversionUiState
import com.example.ui.FilesUiState
import com.example.ui.components.FileTypeBadgeIcon
import com.example.util.FileUtils
import kotlin.math.roundToInt

private enum class PickerMode {
    SINGLE_FILE,
    BATCH_IMAGES,
    BATCH_FILES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterHubScreen(
    filesUiState: FilesUiState,
    conversionState: ConversionUiState,
    onBack: () -> Unit,
    onSelectSource: (ManagedFile?) -> Unit,
    onSelectBatch: (List<ManagedFile>) -> Unit,
    onRunConversion: (ManagedFile, ConversionFormat, PdfToDocxMode, Int) -> Unit,
    onRunBatchImagesToPdf: (List<ManagedFile>, String) -> Unit,
    onRunBatchZip: (List<ManagedFile>, String) -> Unit,
    onPreviewOutput: (ManagedFile) -> Unit,
    onOpenExternal: (ManagedFile) -> Unit,
    onExportDownloads: (ManagedFile) -> Unit,
    onShareFile: (ManagedFile) -> Unit
) {
    var pickerMode by remember { mutableStateOf<PickerMode?>(null) }
    var pickerSearch by remember { mutableStateOf("") }
    var batchDraftIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pdfToDocxMode by remember { mutableStateOf(PdfToDocxMode.SMART_HYBRID) }
    var imageQuality by remember { mutableFloatStateOf(90f) }

    val selectedFile = conversionState.selectedSourceFile
    val batchFiles = conversionState.selectedBatchFiles
    val options: List<ConversionOption> = remember(selectedFile?.id) {
        selectedFile?.let { ConversionCatalog.availableTargetsFor(it.extension) } ?: emptyList()
    }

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
                title = {
                    Column {
                        Text("Universal File Converter", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "PDF ↔ DOCX · Office · Images · Data · ZIP · Media",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Source Selection Card (automatically indexed device files only — no manual Import!)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "1. Choose Device File(s)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (selectedFile != null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FileTypeBadgeIcon(file = selectedFile, size = 44.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedFile.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${selectedFile.extension.uppercase().ifBlank { "FILE" }} · ${FileUtils.formatFileSize(selectedFile.sizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    OutlinedButton(onClick = {
                                        pickerSearch = ""
                                        pickerMode = PickerMode.SINGLE_FILE
                                    }) {
                                        Text("Change")
                                    }
                                }
                            }
                        } else if (batchFiles.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${batchFiles.size} file(s) queued for batch conversion",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (batchFiles.all { it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp") }) {
                                            Button(onClick = {
                                                onRunBatchImagesToPdf(batchFiles, "Combined_${System.currentTimeMillis() / 1000}")
                                            }) {
                                                Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Merge to PDF")
                                            }
                                        }
                                        Button(onClick = {
                                            onRunBatchZip(batchFiles, "Archive_${System.currentTimeMillis() / 1000}")
                                        }) {
                                            Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Create ZIP")
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Select any indexed file from your device storage (Downloads, Documents, Media, or ZIPs) to convert.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                pickerSearch = ""
                                pickerMode = PickerMode.SINGLE_FILE
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_from_vault_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Select File from Device (${filesUiState.files.size})")
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                AssistChip(
                                    onClick = {
                                        pickerSearch = ""
                                        batchDraftIds = emptySet()
                                        pickerMode = PickerMode.BATCH_IMAGES
                                    },
                                    label = { Text("Multiple Images → PDF") },
                                    leadingIcon = { Icon(Icons.Rounded.Collections, null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = {
                                        pickerSearch = ""
                                        batchDraftIds = emptySet()
                                        pickerMode = PickerMode.BATCH_FILES
                                    },
                                    label = { Text("Multiple Files → ZIP") },
                                    leadingIcon = { Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Conversion Progress / Result Card
            if (conversionState.isConverting) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = conversionState.statusMessage.ifBlank { "Converting…" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            LinearProgressIndicator(
                                progress = { conversionState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (conversionState.errorMessage != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = conversionState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (conversionState.latestOutputs.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        tonalElevation = 3.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = conversionState.lastSummary ?: "Conversion Complete",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            conversionState.latestOutputs.forEach { outFile ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            FileTypeBadgeIcon(file = outFile, size = 40.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    outFile.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    FileUtils.formatFileSize(outFile.sizeBytes),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AssistChip(
                                                onClick = { onPreviewOutput(outFile) },
                                                label = { Text("Preview") },
                                                leadingIcon = { Icon(Icons.Rounded.Visibility, null, modifier = Modifier.size(16.dp)) }
                                            )
                                            AssistChip(
                                                onClick = { onExportDownloads(outFile) },
                                                label = { Text("Downloads") },
                                                leadingIcon = { Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp)) }
                                            )
                                            AssistChip(
                                                onClick = { onOpenExternal(outFile) },
                                                label = { Text("Open") },
                                                leadingIcon = { Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp)) }
                                            )
                                            IconButton(onClick = { onShareFile(outFile) }) {
                                                Icon(Icons.Rounded.Share, "Share")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Target Conversion Options
            if (selectedFile != null) {
                if (selectedFile.extension.equals("pdf", ignoreCase = true)) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "PDF → DOCX Conversion Mode",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(PdfToDocxMode.entries) { mode ->
                                        FilterChip(
                                            selected = pdfToDocxMode == mode,
                                            onClick = { pdfToDocxMode = mode },
                                            label = { Text(mode.label) }
                                        )
                                    }
                                }
                                Text(
                                    text = pdfToDocxMode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (selectedFile.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp", "bmp", "pdf")) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Image Output Quality", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "${imageQuality.roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = imageQuality,
                                    onValueChange = { imageQuality = it },
                                    valueRange = 45f..100f
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "2. Select Target Format",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                items(options.chunked(2)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { option ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(enabled = !conversionState.isConverting) {
                                        onRunConversion(
                                            selectedFile,
                                            option.target,
                                            pdfToDocxMode,
                                            imageQuality.roundToInt()
                                        )
                                    }
                                    .testTag("convert_target_${option.target.name.lowercase()}"),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 2.dp
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = option.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 4. Supported Converters Overview Matrix
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoFixHigh, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Supported On-Device Conversions", style = MaterialTheme.typography.titleSmall)
                        }
                        val matrix = listOf(
                            "Documents" to "PDF ↔ DOCX, PDF → TXT/HTML/PNG/JPG, DOCX ↔ MD/HTML/TXT, TXT/MD/HTML/RTF → PDF/DOCX",
                            "Data & Sheets" to "CSV ↔ XLSX, CSV ↔ JSON, JSON ↔ XML, XLSX/CSV/JSON → PDF/HTML",
                            "Images" to "PNG ↔ JPG ↔ WEBP, Single/Multi Image → PDF, Image → DOCX, Image → Base64, SVG → PNG/PDF",
                            "Archives & Media" to "Any File(s) → ZIP, Extract ZIP, Video/Audio → M4A Audio Track"
                        )
                        matrix.forEach { (group, desc) ->
                            Column(modifier = Modifier.padding(top = 4.dp)) {
                                Text(group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // 5. Recent Conversion History
            if (filesUiState.conversionHistory.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Recent Conversions", style = MaterialTheme.typography.titleMedium)
                    }
                }
                items(filesUiState.conversionHistory.take(15), key = { it.id }) { rec ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${rec.sourceFormat}→${rec.targetFormat}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.outputName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${FileUtils.formatFileSize(rec.outputSizeBytes)} · ${rec.notes}",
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
        }
    }

    pickerMode?.let { mode ->
        val candidates = remember(filesUiState.files, mode, pickerSearch) {
            val base = when (mode) {
                PickerMode.BATCH_IMAGES -> filesUiState.files.filter {
                    it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp", "bmp")
                }
                else -> filesUiState.files
            }
            if (pickerSearch.isBlank()) base else {
                val q = pickerSearch.trim().lowercase()
                base.filter { it.name.lowercase().contains(q) || it.extension.lowercase().contains(q) }
            }
        }

        ModalBottomSheet(onDismissRequest = { pickerMode = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val heading = when (mode) {
                    PickerMode.SINGLE_FILE -> "Choose a file from device"
                    PickerMode.BATCH_IMAGES -> "Select images for PDF"
                    PickerMode.BATCH_FILES -> "Select files for ZIP"
                }
                Text(heading, style = MaterialTheme.typography.titleLarge)

                OutlinedTextField(
                    value = pickerSearch,
                    onValueChange = { pickerSearch = it },
                    singleLine = true,
                    placeholder = { Text("Filter by name or extension…") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (candidates.isEmpty()) {
                    Text(
                        "No matching files found in indexed device storage.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(candidates, key = { it.id }) { file ->
                            val isChecked = batchDraftIds.contains(file.id)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (mode == PickerMode.SINGLE_FILE) {
                                            onSelectSource(file)
                                            pickerMode = null
                                        } else {
                                            batchDraftIds = if (isChecked) batchDraftIds - file.id else batchDraftIds + file.id
                                        }
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (mode != PickerMode.SINGLE_FILE) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                batchDraftIds = if (checked) batchDraftIds + file.id else batchDraftIds - file.id
                                            }
                                        )
                                    }
                                    FileTypeBadgeIcon(file = file, size = 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${FileUtils.formatFileSize(file.sizeBytes)} · ${file.parentFolder}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (mode != PickerMode.SINGLE_FILE) {
                    Button(
                        onClick = {
                            val chosen = candidates.filter { batchDraftIds.contains(it.id) }
                            onSelectBatch(chosen)
                            pickerMode = null
                        },
                        enabled = batchDraftIds.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use ${batchDraftIds.size} selected file(s)")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
