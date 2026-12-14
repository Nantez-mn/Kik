package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.converter.DocumentEditorEngine
import com.example.converter.DocumentTemplates
import com.example.converter.DocxBlock
import com.example.converter.DocxRun
import com.example.converter.EditablePdfPage
import com.example.converter.EditableWordBlock
import com.example.converter.OoxmlBuilders
import com.example.converter.PdfEngine
import com.example.converter.PdfInkStroke
import com.example.converter.PdfTextAnnotation
import com.example.converter.WpsTemplate
import com.example.data.FileRepository
import com.example.model.ManagedFile
import com.example.ui.FilesUiState
import com.example.ui.components.FileTypeBadgeIcon
import com.example.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

enum class EditorKind(val defaultExt: String, val label: String) {
    WORD("docx", "WPS Writer (.docx)"),
    PDF("pdf", "PDF Studio (.pdf)"),
    EXCEL("xlsx", "Spreadsheets (.xlsx)"),
    SLIDES("pptx", "Presentation (.pptx)"),
    TEXT("md", "Notes & Code")
}

private enum class PdfToolMode {
    DRAW_INK,
    ADD_TEXT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentEditorScreen(
    uiState: FilesUiState,
    initialFile: ManagedFile?,
    initialNewKind: EditorKind?,
    initialTemplateId: String? = null,
    fileRepository: FileRepository,
    onBack: () -> Unit,
    onSelectFileToEdit: (ManagedFile) -> Unit,
    onStartNewDocument: (EditorKind, String?) -> Unit,
    onSwitchToHub: () -> Unit = {},
    onSavedFile: (File, String) -> Unit
) {
    val activeFile = initialFile
    val activeKind = when {
        activeFile != null -> when (activeFile.extension.lowercase()) {
            "pdf" -> EditorKind.PDF
            "docx", "doc" -> EditorKind.WORD
            "xlsx", "csv", "tsv" -> EditorKind.EXCEL
            "pptx", "ppt" -> EditorKind.SLIDES
            else -> EditorKind.TEXT
        }
        initialNewKind != null -> initialNewKind
        else -> null
    }

    if (activeKind == null) {
        EditorHubHome(
            uiState = uiState,
            onBack = onBack,
            onSelectFile = onSelectFileToEdit,
            onStartNew = onStartNewDocument
        )
        return
    }

    val scope = rememberCoroutineScope()
    var isLoading by remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    val matchedTemplate = remember(initialTemplateId) {
        DocumentTemplates.allTemplates.firstOrNull { it.id == initialTemplateId }
    }

    var fileName by remember(activeFile?.id, activeKind, initialTemplateId) {
        mutableStateOf(
            activeFile?.name ?: matchedTemplate?.defaultFileName ?: when (activeKind) {
                EditorKind.WORD -> "Document_${System.currentTimeMillis() / 1000}.docx"
                EditorKind.PDF -> "Document_${System.currentTimeMillis() / 1000}.pdf"
                EditorKind.EXCEL -> "Sheet_${System.currentTimeMillis() / 1000}.xlsx"
                EditorKind.SLIDES -> "Presentation_${System.currentTimeMillis() / 1000}.pptx"
                EditorKind.TEXT -> "Notes_${System.currentTimeMillis() / 1000}.md"
            }
        )
    }

    // Word state
    val wordBlocks = remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateListOf<EditableWordBlock>() }
    var nextBlockUid by remember { mutableStateOf(100L) }

    // PDF state
    val pdfPages = remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateListOf<EditablePdfPage>() }
    var currentPdfPageIdx by remember { mutableIntStateOf(0) }
    var pdfEditorSubTab by remember { mutableIntStateOf(0) }
    val pdfTextBlocks = remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateListOf<EditableWordBlock>() }

    // Excel state
    val sheetRows = remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateListOf<MutableList<String>>() }

    // Presentation slides state
    val slides = remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateListOf<OoxmlBuilders.PptxSlide>() }

    // Text state
    var rawTextContent by remember(activeFile?.id, activeKind, initialTemplateId) { mutableStateOf("") }

    LaunchedEffect(activeFile?.id, activeKind, initialTemplateId) {
        isLoading = true
        when (activeKind) {
            EditorKind.WORD -> {
                val loaded = withContext(Dispatchers.IO) {
                    if (activeFile != null) {
                        val local = fileRepository.resolveLocalTempCopy(activeFile)
                        runCatching { DocumentEditorEngine.fromDocxBlocks(OoxmlBuilders.readDocx(local)) }
                            .getOrDefault(emptyList())
                    } else if (initialTemplateId != null) {
                        DocumentTemplates.wordBlocksForTemplate(initialTemplateId)
                    } else {
                        DocumentTemplates.wordBlocksForTemplate("word_blank")
                    }
                }
                wordBlocks.clear()
                wordBlocks.addAll(loaded.ifEmpty { DocumentTemplates.wordBlocksForTemplate("word_blank") })
                nextBlockUid = (wordBlocks.maxOfOrNull { it.uid } ?: 1L) + 10L
            }
            EditorKind.PDF -> {
                val (loadedPages, loadedText) = withContext(Dispatchers.IO) {
                    if (activeFile != null) {
                        val local = fileRepository.resolveLocalTempCopy(activeFile)
                        val bitmaps = runCatching { PdfEngine.renderPdfToBitmaps(local, scale = 1.4f, maxPages = 20) }
                            .getOrDefault(emptyList())
                        val pages = bitmaps.mapIndexed { idx, bmp -> EditablePdfPage(idx, bmp) }
                        val extracted = runCatching { PdfEngine.extractPdfText(local) }.getOrDefault(emptyList())
                        val blocks = if (extracted.isNotEmpty()) {
                            buildList {
                                add(EditableWordBlock.Heading(1L, 1, activeFile.name.substringBeforeLast('.')))
                                extracted.forEachIndexed { idx, txt ->
                                    add(EditableWordBlock.Paragraph(10L + idx, txt))
                                }
                            }
                        } else emptyList()
                        pages to blocks
                    } else emptyList<EditablePdfPage>() to emptyList<EditableWordBlock>()
                }
                pdfPages.clear()
                pdfPages.addAll(loadedPages.ifEmpty { listOf(EditablePdfPage(0, null)) })
                pdfTextBlocks.clear()
                if (loadedText.isNotEmpty()) {
                    pdfTextBlocks.addAll(loadedText)
                    nextBlockUid = (loadedText.maxOfOrNull { it.uid } ?: 10L) + 10L
                } else {
                    pdfTextBlocks.add(EditableWordBlock.Heading(1L, 1, fileName.substringBeforeLast('.')))
                    pdfTextBlocks.add(EditableWordBlock.Paragraph(2L, "Write PDF body text here…"))
                }
            }
            EditorKind.EXCEL -> {
                val loaded = withContext(Dispatchers.IO) {
                    if (activeFile != null) {
                        val local = fileRepository.resolveLocalTempCopy(activeFile)
                        if (activeFile.extension.equals("xlsx", true)) {
                            runCatching { OoxmlBuilders.readXlsx(local) }.getOrDefault(emptyList())
                        } else {
                            val delim = if (activeFile.extension.equals("tsv", true)) '\t' else ','
                            runCatching {
                                local.readLines().filter { it.isNotBlank() }
                                    .map { line -> line.split(delim).map { it.trim().removeSurrounding("\"") } }
                            }.getOrDefault(emptyList())
                        }
                    } else {
                        DocumentTemplates.sheetRowsForTemplate(initialTemplateId ?: "excel_blank")
                    }
                }
                sheetRows.clear()
                val sourceRows = loaded.ifEmpty { DocumentTemplates.sheetRowsForTemplate("excel_blank") }
                sourceRows.forEach { sheetRows.add(it.toMutableList()) }
            }
            EditorKind.SLIDES -> {
                val loaded = withContext(Dispatchers.IO) {
                    if (activeFile != null) {
                        val local = fileRepository.resolveLocalTempCopy(activeFile)
                        runCatching { OoxmlBuilders.readPptx(local) }.getOrDefault(emptyList())
                    } else {
                        DocumentTemplates.slidesForTemplate(initialTemplateId ?: "pptx_pitch")
                    }
                }
                slides.clear()
                slides.addAll(loaded.ifEmpty { DocumentTemplates.slidesForTemplate("pptx_blank") })
            }
            EditorKind.TEXT -> {
                val loadedText = withContext(Dispatchers.IO) {
                    if (activeFile != null) {
                        runCatching { fileRepository.resolveLocalTempCopy(activeFile).readText() }.getOrDefault("")
                    } else {
                        "# ${fileName.substringBeforeLast('.')}\n\nStart writing…"
                    }
                }
                rawTextContent = loadedText
            }
        }
        isLoading = false
    }

    fun resolveTargetFile(desiredExt: String): File {
        val cleanName = fileName.trim().ifBlank { "Untitled.$desiredExt" }
        val finalName = if (cleanName.contains('.')) {
            cleanName.substringBeforeLast('.') + ".$desiredExt"
        } else {
            "$cleanName.$desiredExt"
        }
        return if (activeFile != null && !activeFile.id.startsWith("content://") && finalName == activeFile.name) {
            File(activeFile.id)
        } else {
            val destFolder = when (desiredExt) {
                "pdf", "docx", "xlsx", "pptx" -> fileRepository.convertedDir
                else -> File(fileRepository.getPrimaryStorageRoot(), "Documents").apply { mkdirs() }
            }
            fileRepository.uniqueTargetFile(destFolder, finalName)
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
                        Text(activeKind.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onSwitchToHub) {
                        Icon(Icons.Rounded.FolderOpen, "Templates & open documents")
                    }
                    if (activeKind != EditorKind.PDF) {
                        IconButton(
                            enabled = !isSaving && !isLoading,
                            onClick = {
                                scope.launch {
                                    isSaving = true
                                    val pdfOut = resolveTargetFile("pdf")
                                    withContext(Dispatchers.IO) {
                                        when (activeKind) {
                                            EditorKind.WORD -> DocumentEditorEngine.saveWordAsPdf(wordBlocks, fileName, pdfOut)
                                            EditorKind.EXCEL -> PdfEngine.writeBlocksToPdf(
                                                listOf(DocxBlock.Heading(1, fileName.substringBeforeLast('.')), DocxBlock.Table(sheetRows.map { it.toList() })),
                                                fileName,
                                                pdfOut
                                            )
                                            EditorKind.SLIDES -> DocumentEditorEngine.savePresentationAsPdf(slides.toList(), pdfOut)
                                            EditorKind.TEXT -> PdfEngine.writeBlocksToPdf(
                                                listOf(DocxBlock.Heading(1, fileName.substringBeforeLast('.')), DocxBlock.Paragraph(listOf(DocxRun(rawTextContent)))),
                                                fileName,
                                                pdfOut
                                            )
                                            EditorKind.PDF -> Unit
                                        }
                                    }
                                    isSaving = false
                                    onSavedFile(pdfOut, "Exported PDF: ${pdfOut.name}")
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, "Export as PDF", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Button(
                        enabled = !isSaving && !isLoading,
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val ext = when (activeKind) {
                                    EditorKind.WORD -> "docx"
                                    EditorKind.PDF -> "pdf"
                                    EditorKind.EXCEL -> if (fileName.endsWith(".csv", true)) "csv" else "xlsx"
                                    EditorKind.SLIDES -> "pptx"
                                    EditorKind.TEXT -> FileUtils.getExtension(fileName).ifBlank { "txt" }
                                }
                                val targetOut = resolveTargetFile(ext)
                                withContext(Dispatchers.IO) {
                                    when (activeKind) {
                                        EditorKind.WORD -> DocumentEditorEngine.saveWordDocx(wordBlocks, targetOut)
                                        EditorKind.PDF -> {
                                            if (pdfEditorSubTab == 0) {
                                                DocumentEditorEngine.saveEditedPdfPages(pdfPages, targetOut)
                                            } else {
                                                DocumentEditorEngine.saveWordAsPdf(pdfTextBlocks, fileName, targetOut)
                                            }
                                        }
                                        EditorKind.EXCEL -> DocumentEditorEngine.saveSpreadsheet(sheetRows.map { it.toList() }, targetOut)
                                        EditorKind.SLIDES -> DocumentEditorEngine.savePresentationPptx(slides.toList(), targetOut)
                                        EditorKind.TEXT -> targetOut.writeText(rawTextContent)
                                    }
                                }
                                isSaving = false
                                onSavedFile(targetOut, "Saved ${targetOut.name}")
                            }
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("editor_save_button")
                    ) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    singleLine = true,
                    label = { Text("Document name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )

                when (activeKind) {
                    EditorKind.WORD -> WordBlockEditorBody(
                        blocks = wordBlocks,
                        onAddHeading = {
                            wordBlocks.add(EditableWordBlock.Heading(nextBlockUid++, 2, "New Heading"))
                        },
                        onAddParagraph = {
                            wordBlocks.add(EditableWordBlock.Paragraph(nextBlockUid++, ""))
                        },
                        onAddBullet = {
                            wordBlocks.add(EditableWordBlock.Paragraph(nextBlockUid++, "", isBullet = true))
                        },
                        onAddTable = {
                            wordBlocks.add(
                                EditableWordBlock.Table(
                                    nextBlockUid++,
                                    listOf(listOf("Column 1", "Column 2"), listOf("Value 1", "Value 2"))
                                )
                            )
                        }
                    )
                    EditorKind.PDF -> PdfEditorBody(
                        subTab = pdfEditorSubTab,
                        onSubTabChange = { pdfEditorSubTab = it },
                        pages = pdfPages,
                        currentPageIndex = currentPdfPageIdx,
                        onPageIndexChange = { currentPdfPageIdx = it },
                        textBlocks = pdfTextBlocks,
                        onAddTextBlock = {
                            pdfTextBlocks.add(EditableWordBlock.Paragraph(nextBlockUid++, ""))
                        }
                    )
                    EditorKind.EXCEL -> ExcelGridEditorBody(rows = sheetRows)
                    EditorKind.SLIDES -> PresentationEditorBody(slides = slides)
                    EditorKind.TEXT -> TextCodeEditorBody(
                        text = rawTextContent,
                        fileName = fileName,
                        onTextChange = { rawTextContent = it }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorHubHome(
    uiState: FilesUiState,
    onBack: () -> Unit,
    onSelectFile: (ManagedFile) -> Unit,
    onStartNew: (EditorKind, String?) -> Unit
) {
    val editableFiles = remember(uiState.files) {
        uiState.files.filter {
            it.extension.lowercase() in setOf("pdf", "docx", "xlsx", "csv", "tsv", "pptx", "txt", "md", "html", "json", "xml")
        }.sortedByDescending { it.lastModified }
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
                        Text("Create & Edit Office Docs", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Writer, Spreadsheets, PDF Studio, Slides & Templates",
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Create New Document", style = MaterialTheme.typography.titleMedium)
            }
            item {
                val creators = listOf(
                    Triple(EditorKind.WORD, Icons.Rounded.Description, "Document (.docx)"),
                    Triple(EditorKind.EXCEL, Icons.Rounded.TableChart, "Spreadsheet (.xlsx)"),
                    Triple(EditorKind.PDF, Icons.Rounded.PictureAsPdf, "PDF Studio (.pdf)"),
                    Triple(EditorKind.SLIDES, Icons.Rounded.Slideshow, "Presentation (.pptx)"),
                    Triple(EditorKind.TEXT, Icons.Rounded.NoteAdd, "Rich Note (.md)")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(creators) { (kind, icon, label) ->
                        Surface(
                            modifier = Modifier
                                .width(154.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onStartNew(kind, null) }
                                .testTag("create_${kind.name.lowercase()}"),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            tonalElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Text("WPS-Style Templates", style = MaterialTheme.typography.titleMedium)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(DocumentTemplates.allTemplates, key = { it.id }) { tpl ->
                        TemplateCard(
                            template = tpl,
                            onClick = {
                                val kind = when (tpl.formatTag) {
                                    "DOCX" -> EditorKind.WORD
                                    "XLSX" -> EditorKind.EXCEL
                                    "PPTX" -> EditorKind.SLIDES
                                    "PDF" -> EditorKind.PDF
                                    else -> EditorKind.TEXT
                                }
                                onStartNew(kind, tpl.id)
                            }
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text("Edit Existing Documents (${editableFiles.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (editableFiles.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = "No editable documents found yet. Pick a format or template above to create one immediately.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(editableFiles, key = { it.id }) { file ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectFile(file) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FileTypeBadgeIcon(file = file, size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${file.extension.uppercase()} · ${FileUtils.formatFileSize(file.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Rounded.Edit, "Edit", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: WpsTemplate,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(178.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("template_${template.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(template.accentArgb).copy(alpha = 0.16f)
            ) {
                Text(
                    text = template.formatTag,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(template.accentArgb),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = template.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = template.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PdfEditorBody(
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    pages: MutableList<EditablePdfPage>,
    currentPageIndex: Int,
    onPageIndexChange: (Int) -> Unit,
    textBlocks: MutableList<EditableWordBlock>,
    onAddTextBlock: () -> Unit
) {
    var toolMode by remember { mutableStateOf(PdfToolMode.DRAW_INK) }
    var activeColorArgb by remember { mutableIntStateOf(AndroidColor.parseColor("#6535CA")) }
    var pendingTapFraction by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var activeStrokePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    val safeIndex = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subTab == 0,
                onClick = { onSubTabChange(0) },
                label = { Text("Visual Pages & Ink") }
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { onSubTabChange(1) },
                label = { Text("Edit Text Content") }
            )
        }

        if (subTab == 1) {
            WordBlockEditorBody(
                blocks = textBlocks,
                onAddHeading = {
                    val uid = (textBlocks.maxOfOrNull { it.uid } ?: 1L) + 1L
                    textBlocks.add(EditableWordBlock.Heading(uid, 2, "Section Heading"))
                },
                onAddParagraph = onAddTextBlock,
                onAddBullet = {
                    val uid = (textBlocks.maxOfOrNull { it.uid } ?: 1L) + 1L
                    textBlocks.add(EditableWordBlock.Paragraph(uid, "", isBullet = true))
                },
                onAddTable = {
                    val uid = (textBlocks.maxOfOrNull { it.uid } ?: 1L) + 1L
                    textBlocks.add(EditableWordBlock.Table(uid, listOf(listOf("Item", "Value"), listOf("Row 1", "100"))))
                }
            )
        } else if (pages.isNotEmpty()) {
            val page = pages[safeIndex]

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(pages.size) { idx ->
                    FilterChip(
                        selected = idx == safeIndex,
                        onClick = { onPageIndexChange(idx) },
                        label = { Text("Page ${idx + 1}") }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            pages.add(EditablePdfPage(pages.size, null))
                            onPageIndexChange(pages.lastIndex)
                        },
                        label = { Text("+ Page") },
                        leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = toolMode == PdfToolMode.DRAW_INK,
                        onClick = { toolMode = PdfToolMode.DRAW_INK },
                        label = { Text("Draw Ink") },
                        leadingIcon = { Icon(Icons.Rounded.Draw, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    FilterChip(
                        selected = toolMode == PdfToolMode.ADD_TEXT,
                        onClick = { toolMode = PdfToolMode.ADD_TEXT },
                        label = { Text("Tap to Add Text") },
                        leadingIcon = { Icon(Icons.Rounded.TextFields, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                val palette = listOf(
                    AndroidColor.parseColor("#6535CA"),
                    AndroidColor.parseColor("#E53935"),
                    AndroidColor.parseColor("#111111"),
                    AndroidColor.parseColor("#FBC02D")
                )
                items(palette) { argb ->
                    Surface(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (activeColorArgb == argb) 2.5.dp else 1.dp,
                                color = if (activeColorArgb == argb) MaterialTheme.colorScheme.primary else Color.Gray,
                                shape = CircleShape
                            )
                            .clickable { activeColorArgb = argb },
                        color = Color(argb)
                    ) {}
                }
                item {
                    IconButton(onClick = {
                        pages[safeIndex] = page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
                    }) {
                        Icon(Icons.Rounded.RotateRight, "Rotate page")
                    }
                }
                item {
                    IconButton(onClick = {
                        if (page.strokes.isNotEmpty()) {
                            pages[safeIndex] = page.copy(strokes = page.strokes.dropLast(1))
                        } else if (page.annotations.isNotEmpty()) {
                            pages[safeIndex] = page.copy(annotations = page.annotations.dropLast(1))
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, "Undo last")
                    }
                }
                if (pages.size > 1) {
                    item {
                        IconButton(onClick = {
                            pages.removeAt(safeIndex)
                            onPageIndexChange((safeIndex - 1).coerceAtLeast(0))
                        }) {
                            Icon(Icons.Rounded.Delete, "Delete page", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(595f / 842f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .pointerInput(safeIndex, toolMode, activeColorArgb) {
                            if (toolMode == PdfToolMode.ADD_TEXT) {
                                detectTapGestures { offset ->
                                    val xf = (offset.x / size.width.toFloat()).coerceIn(0.05f, 0.85f)
                                    val yf = (offset.y / size.height.toFloat()).coerceIn(0.05f, 0.90f)
                                    pendingTapFraction = xf to yf
                                }
                            } else {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val xf = (start.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val yf = (start.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        activeStrokePoints = listOf(xf to yf)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val xf = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val yf = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        activeStrokePoints = activeStrokePoints + (xf to yf)
                                    },
                                    onDragEnd = {
                                        if (activeStrokePoints.size >= 2) {
                                            val current = pages[safeIndex]
                                            pages[safeIndex] = current.copy(
                                                strokes = current.strokes + PdfInkStroke(
                                                    points = activeStrokePoints,
                                                    colorArgb = activeColorArgb,
                                                    strokeWidth = 4.5f
                                                )
                                            )
                                        }
                                        activeStrokePoints = emptyList()
                                    }
                                )
                            }
                        }
                ) {
                    page.backgroundBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF Page ${safeIndex + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val drawList = if (activeStrokePoints.size >= 2) {
                            page.strokes + PdfInkStroke(activeStrokePoints, activeColorArgb, 4.5f)
                        } else {
                            page.strokes
                        }
                        drawList.forEach { stroke ->
                            if (stroke.points.size >= 2) {
                                val path = Path()
                                val first = stroke.points.first()
                                path.moveTo(first.first * size.width, first.second * size.height)
                                for (i in 1 until stroke.points.size) {
                                    val pt = stroke.points[i]
                                    path.lineTo(pt.first * size.width, pt.second * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(stroke.colorArgb),
                                    style = Stroke(width = stroke.strokeWidth * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val wPx = constraints.maxWidth.toFloat()
                        val hPx = constraints.maxHeight.toFloat()
                        page.annotations.forEach { note ->
                            Text(
                                text = note.text,
                                color = Color(note.colorArgb),
                                fontWeight = FontWeight.Bold,
                                fontSize = (note.fontSizeSp * 0.85f).sp,
                                modifier = Modifier.offset {
                                    IntOffset((note.xFraction * wPx).roundToInt(), (note.yFraction * hPx).roundToInt())
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingTapFraction?.let { (xf, yf) ->
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingTapFraction = null },
            title = { Text("Add text to PDF page") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Annotation text") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteText.isNotBlank()) {
                            val current = pages[safeIndex]
                            pages[safeIndex] = current.copy(
                                annotations = current.annotations + PdfTextAnnotation(
                                    id = System.currentTimeMillis(),
                                    text = noteText,
                                    xFraction = xf,
                                    yFraction = yf,
                                    colorArgb = activeColorArgb
                                )
                            )
                        }
                        pendingTapFraction = null
                    }
                ) { Text("Place Text") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTapFraction = null }) { Text("Cancel") }
            }
        )
    }
}
