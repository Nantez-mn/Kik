package com.example.converter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater

object PdfEngine {

    private const val PAGE_WIDTH = 595   // A4 points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 44f
    private const val MARGIN_V = 48f

    data class ExtractedPdfPage(
        val pageNumber: Int,
        val paragraphs: List<String>
    )

    /**
     * Renders every PDF page via Android's native PdfRenderer to crisp Bitmaps.
     */
    fun renderPdfToBitmaps(pdfFile: File, scale: Float = 1.8f, maxPages: Int = 50): List<Bitmap> {
        val bitmaps = mutableListOf<Bitmap>()
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(maxPages)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val w = (page.width * scale).toInt().coerceIn(320, 1650)
                        val h = (page.height * scale).toInt().coerceIn(320, 2340)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
            }
        }
        return bitmaps
    }

    /**
     * Pure-Kotlin PDF content-stream text extractor supporting uncompressed & FlateDecode streams,
     * BT/ET blocks, Tj/TJ/'/" operators, octal escapes, and ToUnicode CMap decoding.
     */
    fun extractPdfText(pdfFile: File): List<String> {
        val rawBytes = pdfFile.readBytes()
        val latin = String(rawBytes, Charsets.ISO_8859_1)

        val streamRegex = Regex("stream\\r?\\n(.*?)\\r?\\n?endstream", RegexOption.DOT_MATCHES_ALL)
        val streams = streamRegex.findAll(latin).map { match ->
            val streamText = match.groupValues[1]
            val streamBytes = streamText.toByteArray(Charsets.ISO_8859_1)
            decompressIfDeflate(streamBytes) ?: streamText
        }.toList()

        // Extract any ToUnicode hex map entries
        val unicodeMap = mutableMapOf<String, String>()
        for (s in streams) {
            if (s.contains("beginbfchar") || s.contains("beginbfrange")) {
                parseToUnicodeMap(s, unicodeMap)
            }
        }

        val extractedPages = mutableListOf<String>()
        for (s in streams) {
            if (!s.contains("BT") && !s.contains("Tj") && !s.contains("TJ")) continue
            val text = parseContentStreamText(s, unicodeMap).trim()
            if (text.isNotBlank()) {
                extractedPages.add(text)
            }
        }
        return extractedPages
    }

    fun convertPdfToDocx(
        pdfFile: File,
        outputFile: File,
        mode: PdfToDocxMode,
        onProgress: (Float) -> Unit
    ): String {
        val blocks = mutableListOf<DocxBlock>()
        val extractedSections = if (mode != PdfToDocxMode.HIGH_FIDELITY_PAGES) {
            extractPdfText(pdfFile)
        } else emptyList()

        onProgress(0.25f)

        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        var pageCount = 0
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                pageCount = renderer.pageCount
                val limit = pageCount.coerceAtMost(40)
                val needImages = mode == PdfToDocxMode.HIGH_FIDELITY_PAGES ||
                    (mode == PdfToDocxMode.SMART_HYBRID && extractedSections.isEmpty())

                if (extractedSections.isNotEmpty() && mode != PdfToDocxMode.HIGH_FIDELITY_PAGES) {
                    blocks.add(DocxBlock.Heading(1, pdfFile.nameWithoutExtension))
                    extractedSections.forEachIndexed { idx, section ->
                        if (idx > 0 && mode == PdfToDocxMode.SMART_HYBRID) {
                            blocks.add(DocxBlock.Heading(3, "Section ${idx + 1}"))
                        }
                        section.split(Regex("\\n{2,}")).forEach { para ->
                            val clean = para.replace('\n', ' ').trim()
                            if (clean.isNotBlank()) {
                                blocks.add(DocxBlock.Paragraph(listOf(DocxRun(clean))))
                            }
                        }
                    }
                }

                if (needImages || (mode == PdfToDocxMode.SMART_HYBRID && extractedSections.isNotEmpty() && limit <= 12)) {
                    if (extractedSections.isNotEmpty() && mode == PdfToDocxMode.SMART_HYBRID) {
                        blocks.add(DocxBlock.PageBreak)
                        blocks.add(DocxBlock.Heading(2, "Visual Page Previews"))
                    }
                    for (i in 0 until limit) {
                        renderer.openPage(i).use { page ->
                            val scale = if (mode == PdfToDocxMode.HIGH_FIDELITY_PAGES) 1.7f else 1.3f
                            val w = (page.width * scale).toInt().coerceIn(480, 1400)
                            val h = (page.height * scale).toInt().coerceIn(640, 1980)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val baos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.PNG, 92, baos)
                            bmp.recycle()

                            blocks.add(DocxBlock.EmbeddedImage(baos.toByteArray(), w, h))
                            if (i < limit - 1) blocks.add(DocxBlock.PageBreak)
                        }
                        onProgress(0.3f + 0.6f * ((i + 1).toFloat() / limit))
                    }
                }
            }
        }

        if (blocks.isEmpty()) {
            blocks.add(DocxBlock.Heading(1, pdfFile.nameWithoutExtension))
            blocks.add(DocxBlock.Paragraph(listOf(DocxRun("Converted from ${pdfFile.name} ($pageCount pages)."))))
        }

        OoxmlBuilders.writeDocx(blocks, outputFile)
        onProgress(1f)
        return if (extractedSections.isNotEmpty()) {
            "Converted $pageCount PDF page(s) with editable text & layout to DOCX"
        } else {
            "Converted $pageCount PDF page(s) to DOCX"
        }
    }

    fun writeBlocksToPdf(blocks: List<DocxBlock>, title: String, outputFile: File) {
        val pdfDocument = PdfDocument()
        val contentWidth = (PAGE_WIDTH - MARGIN_H * 2).toInt()
        val maxY = PAGE_HEIGHT - MARGIN_V - 24f

        val h1Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3E1E8C")
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val h2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5B34B8")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val h3Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D192B")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E1B26")
            textSize = 11f
            typeface = Typeface.SANS_SERIF
        }
        val boldBodyPaint = TextPaint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2240")
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7A708F")
            textSize = 9f
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D6CCF0")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#EFE9FF")
            style = Paint.Style.FILL
        }

        var pageNum = 1
        var currentPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = currentPage.canvas
        var y = MARGIN_V

        fun startNewPage() {
            canvas.drawText("$title · Page $pageNum", MARGIN_H, PAGE_HEIGHT - 20f, footerPaint)
            pdfDocument.finishPage(currentPage)
            pageNum++
            currentPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = currentPage.canvas
            y = MARGIN_V
        }

        fun drawWrappedText(text: String, paint: TextPaint, indent: Float = 0f, spaceAfter: Float = 8f) {
            val width = (contentWidth - indent).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()

            if (y + layout.height > maxY && y > MARGIN_V + 10f) {
                startNewPage()
            }
            if (layout.height <= (maxY - MARGIN_V)) {
                canvas.save()
                canvas.translate(MARGIN_H + indent, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + spaceAfter
            } else {
                // Split multi-page long paragraphs line-by-line
                for (line in 0 until layout.lineCount) {
                    val lineText = text.substring(layout.getLineStart(line), layout.getLineEnd(line))
                    val lineH = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                    if (y + lineH > maxY) startNewPage()
                    canvas.drawText(lineText, MARGIN_H + indent, y + lineH - 3f, paint)
                    y += lineH + 2f
                }
                y += spaceAfter
            }
        }

        for (block in blocks) {
            when (block) {
                is DocxBlock.Heading -> {
                    val paint = when (block.level) {
                        1 -> h1Paint
                        2 -> h2Paint
                        else -> h3Paint
                    }
                    y += 4f
                    drawWrappedText(block.text, paint, spaceAfter = 10f)
                }
                is DocxBlock.Paragraph -> {
                    val joined = block.runs.joinToString("") { it.text }
                    if (joined.isNotBlank()) {
                        val allBold = block.runs.isNotEmpty() && block.runs.all { it.bold }
                        val allCode = block.runs.isNotEmpty() && block.runs.all { it.isCode }
                        val paint = when {
                            allCode -> codePaint
                            allBold -> boldBodyPaint
                            else -> bodyPaint
                        }
                        val prefix = if (block.isBullet) "•  " else ""
                        drawWrappedText(prefix + joined, paint, indent = if (block.isBullet) 12f else 0f)
                    }
                }
                is DocxBlock.Table -> {
                    if (block.rows.isNotEmpty()) {
                        val cols = block.rows.maxOf { it.size }.coerceAtLeast(1)
                        val colWidth = contentWidth.toFloat() / cols
                        block.rows.forEachIndexed { rowIdx, row ->
                            val rowH = 22f
                            if (y + rowH > maxY) startNewPage()
                            for (c in 0 until cols) {
                                val cellRect = RectF(
                                    MARGIN_H + c * colWidth,
                                    y,
                                    MARGIN_H + (c + 1) * colWidth,
                                    y + rowH
                                )
                                if (rowIdx == 0) {
                                    canvas.drawRect(cellRect, headerBgPaint)
                                }
                                canvas.drawRect(cellRect, borderPaint)
                                val valText = row.getOrNull(c) ?: ""
                                val clipped = if (valText.length > 26) valText.take(23) + "…" else valText
                                val p = if (rowIdx == 0) boldBodyPaint else bodyPaint
                                canvas.drawText(clipped, cellRect.left + 5f, cellRect.bottom - 7f, p)
                            }
                            y += rowH
                        }
                        y += 10f
                    }
                }
                is DocxBlock.EmbeddedImage -> {
                    val bmp = BitmapFactory.decodeByteArray(block.bytes, 0, block.bytes.size)
                    if (bmp != null) {
                        val maxW = contentWidth.toFloat()
                        val maxH = (maxY - MARGIN_V)
                        val ratio = minOf(maxW / bmp.width, maxH / bmp.height, 1f)
                        val drawW = bmp.width * ratio
                        val drawH = bmp.height * ratio
                        if (y + drawH > maxY) startNewPage()
                        val dest = RectF(MARGIN_H, y, MARGIN_H + drawW, y + drawH)
                        canvas.drawBitmap(bmp, null, dest, null)
                        y += drawH + 10f
                        bmp.recycle()
                    }
                }
                DocxBlock.PageBreak -> startNewPage()
            }
        }

        canvas.drawText("$title · Page $pageNum", MARGIN_H, PAGE_HEIGHT - 20f, footerPaint)
        pdfDocument.finishPage(currentPage)
        outputFile.outputStream().use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    fun writeImagesToPdf(imageFiles: List<File>, outputFile: File) {
        val pdfDocument = PdfDocument()
        imageFiles.forEachIndexed { index, imgFile ->
            val bmp = BitmapFactory.decodeFile(imgFile.absolutePath) ?: return@forEachIndexed
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val availW = PAGE_WIDTH - 48f
            val availH = PAGE_HEIGHT - 48f
            val ratio = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
            val drawW = bmp.width * ratio
            val drawH = bmp.height * ratio
            val left = (PAGE_WIDTH - drawW) / 2f
            val top = (PAGE_HEIGHT - drawH) / 2f
            canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), null)
            bmp.recycle()
            pdfDocument.finishPage(page)
        }
        outputFile.outputStream().use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    private fun decompressIfDeflate(bytes: ByteArray): String? {
        return try {
            val inflater = Inflater()
            inflater.setInput(bytes)
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buffer, 0, count)
                }
            }
            inflater.end()
            val result = out.toByteArray()
            if (result.isEmpty()) null else String(result, Charsets.ISO_8859_1)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseToUnicodeMap(cmap: String, out: MutableMap<String, String>) {
        val bfCharRegex = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
        bfCharRegex.findAll(cmap).forEach { match ->
            val src = match.groupValues[1].uppercase()
            val dstHex = match.groupValues[2]
            val decoded = decodeUtf16BeHex(dstHex)
            if (decoded.isNotEmpty()) out[src] = decoded
        }
    }

    private fun decodeUtf16BeHex(hex: String): String {
        val padded = if (hex.length % 4 == 0) hex else hex.padStart(((hex.length + 3) / 4) * 4, '0')
        val sb = StringBuilder()
        var i = 0
        while (i + 3 < padded.length) {
            val code = padded.substring(i, i + 4).toIntOrNull(16) ?: 0
            if (code in 0x20..0xFFFF) sb.append(code.toChar())
            i += 4
        }
        return sb.toString()
    }

    private fun parseContentStreamText(stream: String, unicodeMap: Map<String, String>): String {
        val sb = StringBuilder()
        var i = 0
        val len = stream.length
        while (i < len) {
            when (stream[i]) {
                '(' -> {
                    val end = findClosingParen(stream, i + 1)
                    val literal = decodePdfLiteral(stream.substring(i + 1, end))
                    val after = stream.substring(end + 1, minOf(len, end + 10)).trimStart()
                    if (after.startsWith("Tj") || after.startsWith("'") || after.startsWith("\"")) {
                        sb.append(literal)
                        if (after.startsWith("'")) sb.append("\n")
                    } else if (literal.any { it.isLetterOrDigit() }) {
                        sb.append(literal)
                    }
                    i = end + 1
                }
                '[' -> {
                    val closeBracket = stream.indexOf(']', i + 1)
                    if (closeBracket > i) {
                        val after = stream.substring(closeBracket + 1, minOf(len, closeBracket + 10)).trimStart()
                        if (after.startsWith("TJ")) {
                            val inside = stream.substring(i + 1, closeBracket)
                            sb.append(parseTjArray(inside, unicodeMap))
                        }
                        i = closeBracket + 1
                    } else {
                        i++
                    }
                }
                '<' -> {
                    if (i + 1 < len && stream[i + 1] != '<') {
                        val closeHex = stream.indexOf('>', i + 1)
                        if (closeHex > i) {
                            val after = stream.substring(closeHex + 1, minOf(len, closeHex + 10)).trimStart()
                            if (after.startsWith("Tj") || after.startsWith("'")) {
                                sb.append(decodePdfHexString(stream.substring(i + 1, closeHex), unicodeMap))
                            }
                            i = closeHex + 1
                        } else i++
                    } else {
                        i += 2
                    }
                }
                'T' -> {
                    if (i + 1 < len && (stream[i + 1] == '*' || stream[i + 1] == 'D' || stream[i + 1] == 'd')) {
                        if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                        i += 2
                    } else i++
                }
                'E' -> {
                    if (i + 1 < len && stream[i + 1] == 'T') {
                        if (sb.isNotEmpty() && !sb.endsWith("\n\n")) sb.append("\n")
                        i += 2
                    } else i++
                }
                else -> i++
            }
        }
        return sb.toString()
            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), "")
            .replace(Regex(" {2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
    }

    private fun parseTjArray(inside: String, unicodeMap: Map<String, String>): String {
        val sb = StringBuilder()
        var idx = 0
        while (idx < inside.length) {
            when (inside[idx]) {
                '(' -> {
                    val end = findClosingParen(inside, idx + 1)
                    sb.append(decodePdfLiteral(inside.substring(idx + 1, end)))
                    idx = end + 1
                }
                '<' -> {
                    val end = inside.indexOf('>', idx + 1)
                    if (end > idx) {
                        sb.append(decodePdfHexString(inside.substring(idx + 1, end), unicodeMap))
                        idx = end + 1
                    } else idx++
                }
                '-' -> {
                    // Negative kerning > 120 usually indicates a space
                    val numEnd = (idx + 1 until inside.length).takeWhile { inside[it].isDigit() || inside[it] == '.' }
                    if (numEnd.isNotEmpty()) {
                        val valNum = inside.substring(idx + 1, idx + 1 + numEnd.size).toDoubleOrNull() ?: 0.0
                        if (valNum >= 140.0 && sb.isNotEmpty() && !sb.endsWith(" ")) sb.append(" ")
                        idx += 1 + numEnd.size
                    } else idx++
                }
                else -> idx++
            }
        }
        return sb.toString()
    }

    private fun findClosingParen(s: String, start: Int): Int {
        var depth = 1
        var i = start
        while (i < s.length) {
            when (s[i]) {
                '\\' -> i += 2
                '(' -> { depth++; i++ }
                ')' -> {
                    depth--
                    if (depth == 0) return i
                    i++
                }
                else -> i++
            }
        }
        return s.length
    }

    private fun decodePdfLiteral(raw: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '(', ')', '\\' -> { sb.append(next); i += 2 }
                    in '0'..'7' -> {
                        val oct = raw.substring(i + 1, minOf(raw.length, i + 4)).takeWhile { it in '0'..'7' }
                        sb.append(oct.toInt(8).toChar())
                        i += 1 + oct.length
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(raw[i])
                i++
            }
        }
        return sb.toString()
    }

    private fun decodePdfHexString(hexRaw: String, unicodeMap: Map<String, String>): String {
        val clean = hexRaw.filter { !it.isWhitespace() }.uppercase()
        if (clean.isEmpty()) return ""
        if (unicodeMap.isNotEmpty()) {
            val sb = StringBuilder()
            var i = 0
            val step = if (unicodeMap.keys.any { it.length == 4 }) 4 else 2
            while (i + step <= clean.length) {
                val key = clean.substring(i, i + step)
                val mapped = unicodeMap[key]
                if (mapped != null) {
                    sb.append(mapped)
                } else {
                    val code = key.toIntOrNull(16) ?: 32
                    if (code in 32..126) sb.append(code.toChar())
                }
                i += step
            }
            if (sb.isNotEmpty()) return sb.toString()
        }
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < clean.length) {
            val code = clean.substring(i, i + 2).toIntOrNull(16) ?: 0
            if (code in 32..126) sb.append(code.toChar())
            i += 2
        }
        return sb.toString()
    }
}
