package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.converter.EditableWordBlock
import com.example.converter.OoxmlBuilders
import com.example.converter.SpreadsheetFormulaEngine
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun WordBlockEditorBody(
    blocks: MutableList<EditableWordBlock>,
    onAddHeading: () -> Unit,
    onAddParagraph: () -> Unit,
    onAddBullet: () -> Unit,
    onAddTable: () -> Unit
) {
    var activeUid by remember(blocks.size) { mutableStateOf(blocks.firstOrNull()?.uid) }
    var paperMode by remember { mutableStateOf(true) }

    val activeIdx = blocks.indexOfFirst { it.uid == activeUid }.takeIf { it >= 0 } ?: 0
    val activeBlock = blocks.getOrNull(activeIdx)

    val paperBg = if (paperMode) Color(0xFFFDFBFF) else MaterialTheme.colorScheme.surfaceContainerLow
    val paperInk = if (paperMode) Color(0xFF1B1528) else MaterialTheme.colorScheme.onSurface
    val paperMuted = if (paperMode) Color(0xFF6B6280) else MaterialTheme.colorScheme.onSurfaceVariant

    val wordCount = blocks.sumOf { b ->
        when (b) {
            is EditableWordBlock.Heading -> b.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            is EditableWordBlock.Paragraph -> b.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            is EditableWordBlock.Table -> b.rows.flatten().sumOf { c -> c.trim().split(Regex("\\s+")).count { it.isNotEmpty() } }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // WPS-style compact formatting ribbon
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val isBold = (activeBlock as? EditableWordBlock.Paragraph)?.bold == true
                    FilterChip(
                        selected = isBold,
                        enabled = activeBlock is EditableWordBlock.Paragraph,
                        onClick = {
                            if (activeBlock is EditableWordBlock.Paragraph) {
                                blocks[activeIdx] = activeBlock.copy(bold = !activeBlock.bold)
                            }
                        },
                        label = { Text("B", fontWeight = FontWeight.ExtraBold) }
                    )
                }
                item {
                    val isItalic = (activeBlock as? EditableWordBlock.Paragraph)?.italic == true
                    FilterChip(
                        selected = isItalic,
                        enabled = activeBlock is EditableWordBlock.Paragraph,
                        onClick = {
                            if (activeBlock is EditableWordBlock.Paragraph) {
                                blocks[activeIdx] = activeBlock.copy(italic = !activeBlock.italic)
                            }
                        },
                        label = { Text("I", fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold) }
                    )
                }
                item {
                    val isUnder = (activeBlock as? EditableWordBlock.Paragraph)?.underline == true
                    FilterChip(
                        selected = isUnder,
                        enabled = activeBlock is EditableWordBlock.Paragraph,
                        onClick = {
                            if (activeBlock is EditableWordBlock.Paragraph) {
                                blocks[activeIdx] = activeBlock.copy(underline = !activeBlock.underline)
                            }
                        },
                        label = { Text("U", textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold) }
                    )
                }
                item {
                    val isBullet = (activeBlock as? EditableWordBlock.Paragraph)?.isBullet == true
                    FilterChip(
                        selected = isBullet,
                        enabled = activeBlock is EditableWordBlock.Paragraph,
                        onClick = {
                            if (activeBlock is EditableWordBlock.Paragraph) {
                                blocks[activeIdx] = activeBlock.copy(isBullet = !activeBlock.isBullet)
                            }
                        },
                        label = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, "Toggle bullet", modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onAddHeading,
                        label = { Text("+ H1/H2") },
                        leadingIcon = { Icon(Icons.Rounded.Title, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onAddParagraph,
                        label = { Text("+ Text") },
                        leadingIcon = { Icon(Icons.Rounded.TextFields, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onAddBullet,
                        label = { Text("+ Bullet") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    AssistChip(
                        onClick = onAddTable,
                        label = { Text("+ Table") },
                        leadingIcon = { Icon(Icons.Rounded.TableChart, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                item {
                    FilterChip(
                        selected = paperMode,
                        onClick = { paperMode = !paperMode },
                        label = { Text("Paper") },
                        leadingIcon = { Icon(Icons.Rounded.LightMode, null, modifier = Modifier.size(15.dp)) }
                    )
                }
            }
        }

        // Paper Sheet Container
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(14.dp),
                color = paperBg,
                tonalElevation = 3.dp,
                shadowElevation = 4.dp
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(blocks, key = { _, b -> b.uid }) { idx, block ->
                        val isActive = block.uid == activeUid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isActive) Color(0xFF6535CA).copy(alpha = 0.06f) else Color.Transparent
                                )
                                .clickable { activeUid = block.uid }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(if (block is EditableWordBlock.Table) 56.dp else 26.dp)
                                    .background(
                                        if (isActive) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(Modifier.width(8.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                when (block) {
                                    is EditableWordBlock.Heading -> {
                                        BasicTextField(
                                            value = block.text,
                                            onValueChange = {
                                                activeUid = block.uid
                                                blocks[idx] = block.copy(text = it)
                                            },
                                            textStyle = TextStyle(
                                                color = Color(0xFF4F2B9E),
                                                fontSize = if (block.level == 1) 21.sp else 17.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth(),
                                            decorationBox = { inner ->
                                                if (block.text.isEmpty()) {
                                                    Text("Heading…", color = paperMuted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                                }
                                                inner()
                                            }
                                        )
                                    }
                                    is EditableWordBlock.Paragraph -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            if (block.isBullet) {
                                                Text(
                                                    text = "•  ",
                                                    color = Color(0xFF6535CA),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp
                                                )
                                            }
                                            BasicTextField(
                                                value = block.text,
                                                onValueChange = {
                                                    activeUid = block.uid
                                                    blocks[idx] = block.copy(text = it)
                                                },
                                                textStyle = TextStyle(
                                                    color = paperInk,
                                                    fontSize = 15.sp,
                                                    lineHeight = 22.sp,
                                                    fontWeight = if (block.bold) FontWeight.Bold else FontWeight.Normal,
                                                    fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal,
                                                    textDecoration = if (block.underline) TextDecoration.Underline else TextDecoration.None
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier.weight(1f),
                                                decorationBox = { inner ->
                                                    if (block.text.isEmpty()) {
                                                        Text("Type paragraph…", color = paperMuted, fontSize = 15.sp)
                                                    }
                                                    inner()
                                                }
                                            )
                                        }
                                    }
                                    is EditableWordBlock.Table -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, Color(0xFFD0C4EC), RoundedCornerShape(8.dp))
                                                .padding(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            block.rows.forEachIndexed { rIdx, row ->
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    row.forEachIndexed { cIdx, cellVal ->
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .border(0.6.dp, Color(0xFFD6CCF0))
                                                                .background(
                                                                    if (rIdx == 0) Color(0xFFEDE7FF) else Color.Transparent
                                                                )
                                                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                                        ) {
                                                            BasicTextField(
                                                                value = cellVal,
                                                                onValueChange = { newVal ->
                                                                    activeUid = block.uid
                                                                    val updatedRows = block.rows.mapIndexed { r, rr ->
                                                                        if (r == rIdx) rr.mapIndexed { c, cc -> if (c == cIdx) newVal else cc } else rr
                                                                    }
                                                                    blocks[idx] = block.copy(rows = updatedRows)
                                                                },
                                                                textStyle = TextStyle(
                                                                    color = paperInk,
                                                                    fontSize = 13.sp,
                                                                    fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal
                                                                ),
                                                                singleLine = true,
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TextButton(onClick = {
                                                    val cols = block.rows.firstOrNull()?.size ?: 2
                                                    blocks[idx] = block.copy(rows = block.rows + listOf(List(cols) { "" }))
                                                }) { Text("+ Row") }
                                                TextButton(onClick = {
                                                    blocks[idx] = block.copy(rows = block.rows.map { it + "" })
                                                }) { Text("+ Col") }
                                            }
                                        }
                                    }
                                }
                            }

                            if (isActive) {
                                Row {
                                    if (idx > 0) {
                                        IconButton(
                                            onClick = {
                                                val tmp = blocks[idx - 1]
                                                blocks[idx - 1] = blocks[idx]
                                                blocks[idx] = tmp
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Rounded.ArrowUpward, "Move up", tint = paperMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    if (idx < blocks.lastIndex) {
                                        IconButton(
                                            onClick = {
                                                val tmp = blocks[idx + 1]
                                                blocks[idx + 1] = blocks[idx]
                                                blocks[idx] = tmp
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Rounded.ArrowDownward, "Move down", tint = paperMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    if (blocks.size > 1) {
                                        IconButton(
                                            onClick = {
                                                blocks.removeAt(idx)
                                                activeUid = blocks.getOrNull((idx - 1).coerceAtLeast(0))?.uid
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, "Delete block", tint = Color(0xFFD32F2F), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom live Writer status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${blocks.size} blocks · $wordCount words",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "DOCX / PDF ready",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun ExcelGridEditorBody(rows: MutableList<MutableList<String>>) {
    var selectedCell by remember { mutableStateOf(0 to 0) }
    val selRow = selectedCell.first.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
    val selCol = selectedCell.second.coerceAtLeast(0)
    val rawSelectedValue = rows.getOrNull(selRow)?.getOrNull(selCol) ?: ""
    var formulaDraft by remember(selRow, selCol, rawSelectedValue) { mutableStateOf(rawSelectedValue) }
    val hScroll = rememberScrollState()

    fun commitFormula(newText: String) {
        if (rows.isEmpty()) return
        val r = selRow
        val targetRow = rows[r]
        while (targetRow.size <= selCol) targetRow.add("")
        targetRow[selCol] = newText
    }

    val maxCols = maxOf(rows.maxOfOrNull { it.size } ?: 0, 4)
    val cellLabel = "${columnLetters(selCol)}${selRow + 1}"

    Column(modifier = Modifier.fillMaxSize()) {
        // WPS Formula Bar (fx)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = cellLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Icon(Icons.Rounded.Functions, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                BasicTextField(
                    value = formulaDraft,
                    onValueChange = {
                        formulaDraft = it
                        commitFormula(it)
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (formulaDraft.isEmpty()) {
                            Text("Value or formula (e.g. =SUM(B2:B5))", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        inner()
                    }
                )
            }
        }

        // Row / Column / Formula Quick Controls
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                AssistChip(
                    onClick = {
                        val cols = maxCols
                        rows.add(MutableList(cols) { "" })
                    },
                    label = { Text("+ Row") }
                )
            }
            item {
                AssistChip(
                    onClick = {
                        rows.forEachIndexed { idx, r ->
                            while (r.size < maxCols) r.add("")
                            r.add(if (idx == 0) "Col ${r.size + 1}" else "")
                        }
                    },
                    label = { Text("+ Column") }
                )
            }
            item {
                AssistChip(
                    onClick = {
                        val colChar = columnLetters(selCol)
                        val endRow = selRow.coerceAtLeast(2)
                        val formula = "=SUM(${colChar}2:${colChar}$endRow)"
                        formulaDraft = formula
                        commitFormula(formula)
                    },
                    label = { Text("=SUM Col") },
                    leadingIcon = { Icon(Icons.Rounded.Functions, null, modifier = Modifier.size(16.dp)) }
                )
            }
            if (rows.size > 1) {
                item {
                    AssistChip(
                        onClick = { rows.removeAt(rows.lastIndex) },
                        label = { Text("- Last Row") }
                    )
                }
            }
        }

        // Spreadsheet Grid with Column Letters (A, B, C...) & Row Numbers (1, 2, 3...)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                Column(modifier = Modifier.horizontalScroll(hScroll)) {
                    // Column letter header bar
                    Row {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(34.dp)
                                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("#", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        for (cIdx in 0 until maxCols) {
                            Box(
                                modifier = Modifier
                                    .width(122.dp)
                                    .height(34.dp)
                                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
                                    .background(
                                        if (cIdx == selCol) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = columnLetters(cIdx),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cIdx == selCol) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Data rows
                    rows.forEachIndexed { rIdx, row ->
                        Row {
                            // Row number
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(44.dp)
                                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
                                    .background(
                                        if (rIdx == selRow) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${rIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (rIdx == selRow) FontWeight.Bold else FontWeight.Normal
                                )
                            }

                            for (cIdx in 0 until maxCols) {
                                val rawText = row.getOrNull(cIdx) ?: ""
                                val displayText = remember(rawText, rows.toList()) {
                                    SpreadsheetFormulaEngine.evaluateDisplay(rawText, rows)
                                }
                                val isHeader = rIdx == 0
                                val isSelected = rIdx == selRow && cIdx == selCol

                                Box(
                                    modifier = Modifier
                                        .width(122.dp)
                                        .height(44.dp)
                                        .border(
                                            width = if (isSelected) 2.dp else 0.6.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        )
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                                isHeader -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                                            }
                                        )
                                        .clickable { selectedCell = rIdx to cIdx }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = displayText.ifEmpty { " " },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isHeader || rawText.startsWith("=")) FontWeight.Bold else FontWeight.Normal,
                                        color = if (rawText.startsWith("=")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
    }
}

@Composable
fun PresentationEditorBody(slides: MutableList<OoxmlBuilders.PptxSlide>) {
    var activeSlideIdx by remember { mutableIntStateOf(0) }
    val safeIdx = activeSlideIdx.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val current = slides.getOrNull(safeIdx) ?: return

    val accentColor = remember(current.accentHex) {
        runCatching { Color(android.graphics.Color.parseColor("#${current.accentHex}")) }
            .getOrDefault(Color(0xFF6535CA))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Slide Strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(slides.size) { idx ->
                    FilterChip(
                        selected = idx == safeIdx,
                        onClick = { activeSlideIdx = idx },
                        label = { Text("Slide ${idx + 1}") }
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            slides.add(
                                OoxmlBuilders.PptxSlide(
                                    title = "Slide ${slides.size + 1}",
                                    subtitle = "Key Takeaway",
                                    bullets = listOf("Point 1", "Point 2"),
                                    accentHex = current.accentHex
                                )
                            )
                            activeSlideIdx = slides.lastIndex
                        },
                        label = { Text("+ Slide") },
                        leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                if (slides.size > 1) {
                    item {
                        AssistChip(
                            onClick = {
                                slides.removeAt(safeIdx)
                                activeSlideIdx = (safeIdx - 1).coerceAtLeast(0)
                            },
                            label = { Text("Delete Slide") }
                        )
                    }
                }
            }
        }

        // Live 16:9 Slide Canvas Preview
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .background(accentColor)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = current.title.ifBlank { "Untitled Slide" },
                            color = accentColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (current.subtitle.isNotBlank()) {
                            Text(
                                text = current.subtitle,
                                color = Color(0xFF5D5475),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        current.bullets.filter { it.isNotBlank() }.take(4).forEach { b ->
                            Text(
                                text = "•  $b",
                                color = Color(0xFF211C2E),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "Slide ${safeIdx + 1} / ${slides.size}",
                            fontSize = 10.sp,
                            color = Color(0xFF8A82A0)
                        )
                    }
                }
            }
        }

        // Accent color picker
        item {
            val themes = listOf("6535CA" to "Violet", "3949AB" to "Indigo", "00695C" to "Teal", "C62828" to "Crimson")
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Accent:", style = MaterialTheme.typography.labelLarge)
                themes.forEach { (hex, _) ->
                    val swatch = Color(android.graphics.Color.parseColor("#$hex"))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (current.accentHex.equals(hex, true)) 2.5.dp else 0.dp,
                                color = MaterialTheme.colorScheme.onBackground,
                                shape = CircleShape
                            )
                            .clickable { slides[safeIdx] = current.copy(accentHex = hex) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (current.accentHex.equals(hex, true)) {
                            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Slide text inputs
        item {
            OutlinedTextField(
                value = current.title,
                onValueChange = { slides[safeIdx] = current.copy(title = it) },
                label = { Text("Slide title") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = current.subtitle,
                onValueChange = { slides[safeIdx] = current.copy(subtitle = it) },
                label = { Text("Subtitle") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            var bulletsDraft by remember(safeIdx, current.bullets) {
                mutableStateOf(current.bullets.joinToString("\n"))
            }
            OutlinedTextField(
                value = bulletsDraft,
                onValueChange = { next ->
                    bulletsDraft = next
                    slides[safeIdx] = current.copy(bullets = next.lines())
                },
                minLines = 4,
                label = { Text("Bullet points (one per line)") },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun TextCodeEditorBody(
    text: String,
    fileName: String,
    onTextChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                AssistChip(onClick = { onTextChange("$text\n# Heading\n") }, label = { Text("# H1") })
            }
            item {
                AssistChip(onClick = { onTextChange("$text**bold** ") }, label = { Text("**Bold**") })
            }
            item {
                AssistChip(onClick = { onTextChange("$text\n- List item") }, label = { Text("• List") })
            }
            if (fileName.endsWith(".json", ignoreCase = true)) {
                item {
                    AssistChip(
                        onClick = {
                            val formatted = runCatching {
                                val t = text.trim()
                                if (t.startsWith("[")) JSONArray(t).toString(2) else JSONObject(t).toString(2)
                            }.getOrDefault(text)
                            onTextChange(formatted)
                        },
                        label = { Text("Format JSON") }
                    )
                }
            }
        }

        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )

        val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        Text(
            text = "${text.length} chars · $words words",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

private fun columnLetters(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
        sb.append(('A' + (n % 26)))
        n = n / 26 - 1
    }
    return sb.reverse().toString()
}
