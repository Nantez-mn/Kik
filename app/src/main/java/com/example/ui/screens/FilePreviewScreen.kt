package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.converter.DocxBlock
import com.example.converter.OoxmlBuilders
import com.example.converter.PdfEngine
import com.example.data.FileRepository
import com.example.model.ManagedFile
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.FileTypeBadgeIcon
import com.example.ui.components.InAppMediaPlayer
import com.example.ui.components.MediaFormats
import com.example.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface PreviewContent {
    data object Loading : PreviewContent
    data object ImagePreview : PreviewContent
    data object AudioPlayer : PreviewContent
    data object VideoPlayer : PreviewContent
    data class PdfPages(val pages: List<Bitmap>) : PreviewContent
    data class DocxBlocks(val blocks: List<DocxBlock>) : PreviewContent
    data class PptxSlides(val slides: List<OoxmlBuilders.PptxSlide>) : PreviewContent
    data class SpreadsheetGrid(val rows: List<List<String>>) : PreviewContent
    data class TextPreview(val text: String) : PreviewContent
    data class InfoOnly(val message: String) : PreviewContent
}

private val EDITABLE_EXTS = setOf("pdf", "docx", "xlsx", "pptx", "csv", "tsv", "txt", "md", "markdown", "html", "htm", "json", "xml", "log")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePreviewScreen(
    file: ManagedFile,
    fileRepository: FileRepository,
    siblingPlaylist: List<ManagedFile> = emptyList(),
    onSelectSibling: (ManagedFile) -> Unit = {},
    onBack: () -> Unit,
    onEdit: (ManagedFile) -> Unit,
    onConvert: (ManagedFile) -> Unit,
    onToggleStar: (ManagedFile) -> Unit,
    onExportDownloads: (ManagedFile) -> Unit,
    onShare: (ManagedFile) -> Unit,
    onOpenExternal: (ManagedFile) -> Unit,
    onDeleteAndExit: (ManagedFile) -> Unit
) {
    var content by remember(file.id, file.lastModified) { mutableStateOf<PreviewContent>(PreviewContent.Loading) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val canEdit = file.extension.lowercase() in EDITABLE_EXTS

    LaunchedEffect(file.id, file.lastModified) {
        val ext = file.extension.lowercase()
        content = withContext(Dispatchers.IO) {
            runCatching {
                when {
                    ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif") -> PreviewContent.ImagePreview
                    MediaFormats.isVideo(file) -> PreviewContent.VideoPlayer
                    MediaFormats.isAudio(file) -> PreviewContent.AudioPlayer
                    ext == "pdf" -> {
                        val local = fileRepository.resolveLocalTempCopy(file)
                        val pages = PdfEngine.renderPdfToBitmaps(local, scale = 1.4f, maxPages = 30)
                        if (pages.isEmpty()) PreviewContent.InfoOnly("No renderable PDF pages found.")
                        else PreviewContent.PdfPages(pages)
                    }
                    ext == "docx" -> {
                        val local = fileRepository.resolveLocalTempCopy(file)
                        PreviewContent.DocxBlocks(OoxmlBuilders.readDocx(local))
                    }
                    ext == "pptx" -> {
                        val local = fileRepository.resolveLocalTempCopy(file)
                        PreviewContent.PptxSlides(OoxmlBuilders.readPptx(local))
                    }
                    ext == "xlsx" -> {
                        val local = fileRepository.resolveLocalTempCopy(file)
                        PreviewContent.SpreadsheetGrid(OoxmlBuilders.readXlsx(local))
                    }
                    ext == "csv" || ext == "tsv" -> {
                        val local = fileRepository.resolveLocalTempCopy(file)
                        val delim = if (ext == "tsv") '\t' else ','
                        val rows = local.readLines()
                            .filter { it.isNotBlank() }
                            .take(250)
                            .map { line -> line.split(delim).map { it.trim().removeSurrounding("\"") } }
                        PreviewContent.SpreadsheetGrid(rows)
                    }
                    ext in setOf("txt", "md", "markdown", "json", "xml", "html", "htm", "log", "svg", "rtf") -> {
                        val local = fileRepository.resolveLocalTempCopy(file)
                        val text = local.readText().take(32_000)
                        PreviewContent.TextPreview(text)
                    }
                    else -> PreviewContent.InfoOnly("Preview not available for .${ext.ifBlank { "binary" }} files. You can convert or open it with an external app.")
                }
            }.getOrElse { err ->
                PreviewContent.InfoOnly(err.message ?: "Unable to preview this file.")
            }
        }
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
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${FileUtils.formatFileSize(file.sizeBytes)} · ${FileUtils.formatDate(file.lastModified)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (canEdit) {
                        IconButton(onClick = { onEdit(file) }) {
                            Icon(Icons.Rounded.Edit, "Edit document", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton(onClick = { onConvert(file) }) {
                        Icon(Icons.Rounded.SwapHoriz, "Convert", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { onToggleStar(file) }) {
                        Icon(
                            if (file.isStarred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            "Star",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { onShare(file) }) {
                        Icon(Icons.Rounded.Share, "Share")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        }
    ) { innerPadding ->
        when (val state = content) {
            PreviewContent.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            PreviewContent.ImagePreview -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = Uri.parse(file.uriString),
                        contentDescription = file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                    )
                    PreviewActionBar(
                        canEdit = false,
                        onEdit = {},
                        onConvert = { onConvert(file) },
                        onExport = { onExportDownloads(file) },
                        onOpenExternal = { onOpenExternal(file) }
                    )
                }
            }
            PreviewContent.AudioPlayer, PreviewContent.VideoPlayer -> {
                val isVid = state is PreviewContent.VideoPlayer
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    InAppMediaPlayer(
                        file = file,
                        isVideo = isVid,
                        playlist = siblingPlaylist,
                        onSelectTrack = onSelectSibling,
                        onConvert = { onConvert(file) },
                        onOpenExternal = { onOpenExternal(file) },
                        modifier = Modifier.weight(1f)
                    )
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        PreviewActionBar(
                            canEdit = false,
                            onEdit = {},
                            onConvert = { onConvert(file) },
                            onExport = { onExportDownloads(file) },
                            onOpenExternal = { onOpenExternal(file) }
                        )
                    }
                }
            }
            is PreviewContent.PptxSlides -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        PreviewActionBar(
                            canEdit = true,
                            onEdit = { onEdit(file) },
                            onConvert = { onConvert(file) },
                            onExport = { onExportDownloads(file) },
                            onOpenExternal = { onOpenExternal(file) }
                        )
                    }
                    itemsIndexed(state.slides) { idx, slide ->
                        val accent = runCatching {
                            androidx.compose.ui.graphics.Color(
                                android.graphics.Color.parseColor("#${slide.accentHex}")
                            )
                        }.getOrDefault(MaterialTheme.colorScheme.primary)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f),
                            shape = RoundedCornerShape(16.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            shadowElevation = 3.dp
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .background(accent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = slide.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = accent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (slide.subtitle.isNotBlank()) {
                                        Text(
                                            text = slide.subtitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = androidx.compose.ui.graphics.Color(0xFF5D5475)
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    slide.bullets.forEach { bullet ->
                                        Text(
                                            text = "•  $bullet",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = androidx.compose.ui.graphics.Color(0xFF211C2E)
                                        )
                                    }
                                }
                                Text(
                                    text = "Slide ${idx + 1} / ${state.slides.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = androidx.compose.ui.graphics.Color(0xFF7D7496),
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
            is PreviewContent.PdfPages -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        PreviewActionBar(
                            canEdit = true,
                            onEdit = { onEdit(file) },
                            onConvert = { onConvert(file) },
                            onExport = { onExportDownloads(file) },
                            onOpenExternal = { onOpenExternal(file) }
                        )
                    }
                    itemsIndexed(state.pages) { idx, bmp ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 2.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Page ${idx + 1} of ${state.pages.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
            is PreviewContent.SpreadsheetGrid -> {
                val hScroll = rememberScrollState()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        PreviewActionBar(
                            canEdit = canEdit,
                            onEdit = { onEdit(file) },
                            onConvert = { onConvert(file) },
                            onExport = { onExportDownloads(file) },
                            onOpenExternal = { onOpenExternal(file) }
                        )
                    }
                    item {
                        val maxCols = state.rows.maxOfOrNull { it.size } ?: 0
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .horizontalScroll(hScroll)
                                    .padding(8.dp)
                            ) {
                                state.rows.forEachIndexed { rIdx, row ->
                                    Row {
                                        for (cIdx in 0 until maxCols) {
                                            val cellVal = row.getOrNull(cIdx) ?: ""
                                            val isHeader = rIdx == 0
                                            Box(
                                                modifier = Modifier
                                                    .width(128.dp)
                                                    .border(
                                                        0.5.dp,
                                                        MaterialTheme.colorScheme.outlineVariant
                                                    )
                                                    .background(
                                                        if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                        else if (rIdx % 2 == 0) MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.4f)
                                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = cellVal,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isHeader) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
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
            is PreviewContent.DocxBlocks -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        PreviewActionBar(
                            canEdit = true,
                            onEdit = { onEdit(file) },
                            onConvert = { onConvert(file) },
                            onExport = { onExportDownloads(file) },
                            onOpenExternal = { onOpenExternal(file) }
                        )
                    }
                    items(state.blocks) { block ->
                        when (block) {
                            is DocxBlock.Heading -> {
                                Text(
                                    text = block.text,
                                    style = when (block.level) {
                                        1 -> MaterialTheme.typography.headlineSmall
                                        2 -> MaterialTheme.typography.titleLarge
                                        else -> MaterialTheme.typography.titleMedium
                                    },
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            is DocxBlock.Paragraph -> {
                                val annotated = buildAnnotatedString {
                                    if (block.isBullet) append("•  ")
                                    block.runs.forEach { run ->
                                        withStyle(
                                            SpanStyle(
                                                fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
                                                fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
                                                textDecoration = if (run.underline) TextDecoration.Underline else TextDecoration.None,
                                                fontFamily = if (run.isCode) FontFamily.Monospace else null
                                            )
                                        ) {
                                            append(run.text)
                                        }
                                    }
                                }
                                Text(annotated, style = MaterialTheme.typography.bodyLarge)
                            }
                            is DocxBlock.Table -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        block.rows.forEachIndexed { rIdx, row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                row.forEach { cell ->
                                                    Text(
                                                        text = cell,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            if (rIdx < block.rows.lastIndex) HorizontalDivider()
                                        }
                                    }
                                }
                            }
                            is DocxBlock.EmbeddedImage -> {
                                val bmp = remember(block.bytes) {
                                    BitmapFactory.decodeByteArray(block.bytes, 0, block.bytes.size)
                                }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Embedded image",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                            }
                            DocxBlock.PageBreak -> HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                }
            }
            is PreviewContent.TextPreview -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        PreviewActionBar(
                            canEdit = canEdit,
                            onEdit = { onEdit(file) },
                            onConvert = { onConvert(file) },
                            onExport = { onExportDownloads(file) },
                            onOpenExternal = { onOpenExternal(file) }
                        )
                    }
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = state.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
            is PreviewContent.InfoOnly -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    FileTypeBadgeIcon(file = file, size = 76.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(file.name, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    PreviewActionBar(
                        canEdit = canEdit,
                        onEdit = { onEdit(file) },
                        onConvert = { onConvert(file) },
                        onExport = { onExportDownloads(file) },
                        onOpenExternal = { onOpenExternal(file) }
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        DeleteConfirmDialog(
            files = listOf(file),
            onConfirm = {
                showDeleteConfirm = false
                onDeleteAndExit(file)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun PreviewActionBar(
    canEdit: Boolean,
    onEdit: () -> Unit,
    onConvert: () -> Unit,
    onExport: () -> Unit,
    onOpenExternal: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (canEdit) {
            Button(onClick = onEdit, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Edit, null)
                Spacer(Modifier.width(4.dp))
                Text("Edit", maxLines = 1)
            }
        }
        OutlinedButton(onClick = onConvert, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.SwapHoriz, null)
            Spacer(Modifier.width(4.dp))
            Text("Convert", maxLines = 1)
        }
        OutlinedButton(onClick = onExport) {
            Icon(Icons.Rounded.Download, "Save to Downloads")
        }
        OutlinedButton(onClick = onOpenExternal) {
            Icon(Icons.Rounded.OpenInNew, "Open external")
        }
    }
}
