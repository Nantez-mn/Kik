package com.example.converter

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File

data class PdfTextAnnotation(
    val id: Long,
    val text: String,
    val xFraction: Float,
    val yFraction: Float,
    val colorArgb: Int = Color.parseColor("#6535CA"),
    val fontSizeSp: Float = 15f
)

data class PdfInkStroke(
    val points: List<Pair<Float, Float>>,
    val colorArgb: Int = Color.parseColor("#6535CA"),
    val strokeWidth: Float = 4f
)

data class EditablePdfPage(
    val pageIndex: Int,
    val backgroundBitmap: Bitmap?,
    val rotationDegrees: Int = 0,
    val annotations: List<PdfTextAnnotation> = emptyList(),
    val strokes: List<PdfInkStroke> = emptyList()
)

sealed interface EditableWordBlock {
    val uid: Long

    data class Heading(
        override val uid: Long,
        val level: Int,
        val text: String
    ) : EditableWordBlock

    data class Paragraph(
        override val uid: Long,
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val isBullet: Boolean = false
    ) : EditableWordBlock

    data class Table(
        override val uid: Long,
        val rows: List<List<String>>
    ) : EditableWordBlock
}

object DocumentEditorEngine {

    fun toDocxBlocks(editable: List<EditableWordBlock>): List<DocxBlock> {
        return editable.map { b ->
            when (b) {
                is EditableWordBlock.Heading -> DocxBlock.Heading(b.level, b.text)
                is EditableWordBlock.Paragraph -> DocxBlock.Paragraph(
                    runs = listOf(DocxRun(b.text, bold = b.bold, italic = b.italic, underline = b.underline)),
                    isBullet = b.isBullet
                )
                is EditableWordBlock.Table -> DocxBlock.Table(b.rows)
            }
        }
    }

    fun fromDocxBlocks(blocks: List<DocxBlock>): List<EditableWordBlock> {
        var nextId = 1L
        val out = mutableListOf<EditableWordBlock>()
        for (b in blocks) {
            when (b) {
                is DocxBlock.Heading -> out.add(EditableWordBlock.Heading(nextId++, b.level, b.text))
                is DocxBlock.Paragraph -> {
                    val joined = b.runs.joinToString("") { it.text }
                    val allBold = b.runs.isNotEmpty() && b.runs.all { it.bold }
                    val allItalic = b.runs.isNotEmpty() && b.runs.all { it.italic }
                    val allUnderline = b.runs.isNotEmpty() && b.runs.all { it.underline }
                    out.add(
                        EditableWordBlock.Paragraph(
                            uid = nextId++,
                            text = joined,
                            bold = allBold,
                            italic = allItalic,
                            underline = allUnderline,
                            isBullet = b.isBullet
                        )
                    )
                }
                is DocxBlock.Table -> out.add(EditableWordBlock.Table(nextId++, b.rows))
                is DocxBlock.EmbeddedImage, DocxBlock.PageBreak -> Unit
            }
        }
        return out
    }

    fun saveWordDocx(blocks: List<EditableWordBlock>, outputFile: File) {
        OoxmlBuilders.writeDocx(toDocxBlocks(blocks), outputFile)
    }

    fun saveWordAsPdf(blocks: List<EditableWordBlock>, title: String, outputFile: File) {
        PdfEngine.writeBlocksToPdf(toDocxBlocks(blocks), title, outputFile)
    }

    fun savePresentationPptx(slides: List<OoxmlBuilders.PptxSlide>, outputFile: File) {
        OoxmlBuilders.writePptx(slides, outputFile)
    }

    fun savePresentationAsPdf(slides: List<OoxmlBuilders.PptxSlide>, outputFile: File) {
        val pdfDocument = PdfDocument()
        val slideW = 842
        val slideH = 474 // 16:9 landscape slide
        slides.forEachIndexed { idx, slide ->
            val pageInfo = PdfDocument.PageInfo.Builder(slideW, slideH, idx + 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val accent = runCatching { Color.parseColor("#${slide.accentHex}") }.getOrDefault(0xFF6535CA.toInt())
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            canvas.drawRect(0f, 0f, slideW.toFloat(), 16f, barPaint)
            canvas.drawRect(0f, slideH - 8f, slideW.toFloat(), slideH.toFloat(), barPaint)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = 28f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(slide.title, 0, slide.title.length, titlePaint, slideW - 96)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            canvas.save()
            canvas.translate(48f, 46f)
            titleLayout.draw(canvas)
            canvas.restore()

            var yCursor = 56f + titleLayout.height
            if (slide.subtitle.isNotBlank()) {
                val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF5D5475.toInt()
                    textSize = 16f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val subLayout = StaticLayout.Builder.obtain(slide.subtitle, 0, slide.subtitle.length, subPaint, slideW - 96).build()
                canvas.save()
                canvas.translate(48f, yCursor)
                subLayout.draw(canvas)
                canvas.restore()
                yCursor += subLayout.height + 20f
            }

            val bulletPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF211C2E.toInt()
                textSize = 15f
            }
            slide.bullets.filter { it.isNotBlank() }.forEach { bullet ->
                val txt = "•  $bullet"
                val bLayout = StaticLayout.Builder.obtain(txt, 0, txt.length, bulletPaint, slideW - 112).build()
                canvas.save()
                canvas.translate(56f, yCursor)
                bLayout.draw(canvas)
                canvas.restore()
                yCursor += bLayout.height + 14f
            }

            val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF8880A0.toInt()
                textSize = 11f
            }
            canvas.drawText("Slide ${idx + 1} / ${slides.size}", slideW - 104f, slideH - 22f, numPaint)
            pdfDocument.finishPage(page)
        }
        outputFile.outputStream().use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    fun saveEditedPdfPages(pages: List<EditablePdfPage>, outputFile: File) {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        pages.forEachIndexed { idx, editablePage ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // 1. Draw original page bitmap (with optional rotation)
            editablePage.backgroundBitmap?.let { bmp ->
                val drawBmp = if (editablePage.rotationDegrees % 360 != 0) {
                    val matrix = Matrix().apply { postRotate(editablePage.rotationDegrees.toFloat()) }
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                } else bmp

                val scale = minOf(
                    pageWidth.toFloat() / drawBmp.width.toFloat(),
                    pageHeight.toFloat() / drawBmp.height.toFloat()
                )
                val destW = drawBmp.width * scale
                val destH = drawBmp.height * scale
                val left = (pageWidth - destW) / 2f
                val top = (pageHeight - destH) / 2f
                canvas.drawBitmap(drawBmp, null, RectF(left, top, left + destW, top + destH), null)
                if (drawBmp !== bmp) drawBmp.recycle()
            }

            // 2. Draw ink strokes
            editablePage.strokes.forEach { stroke ->
                if (stroke.points.size >= 2) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb
                        style = Paint.Style.STROKE
                        strokeWidth = stroke.strokeWidth
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    val path = Path()
                    val first = stroke.points.first()
                    path.moveTo(first.first * pageWidth, first.second * pageHeight)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        path.lineTo(pt.first * pageWidth, pt.second * pageHeight)
                    }
                    canvas.drawPath(path, paint)
                }
            }

            // 3. Draw text annotations
            editablePage.annotations.forEach { note ->
                val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = note.colorArgb
                    textSize = note.fontSizeSp
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val x = (note.xFraction * pageWidth).coerceIn(16f, pageWidth - 120f)
                val y = (note.yFraction * pageHeight).coerceIn(16f, pageHeight - 40f)
                val maxW = (pageWidth - x - 16f).toInt().coerceAtLeast(80)
                val layout = StaticLayout.Builder.obtain(note.text, 0, note.text.length, textPaint, maxW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()
                canvas.save()
                canvas.translate(x, y)
                layout.draw(canvas)
                canvas.restore()
            }

            pdfDocument.finishPage(page)
        }

        outputFile.outputStream().use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    fun saveSpreadsheet(rows: List<List<String>>, outputFile: File) {
        val ext = outputFile.extension.lowercase()
        when (ext) {
            "xlsx" -> OoxmlBuilders.writeXlsx(rows, outputFile)
            "tsv" -> outputFile.writeText(rows.joinToString("\n") { it.joinToString("\t") })
            else -> {
                val csv = rows.joinToString("\n") { row ->
                    row.joinToString(",") { cell ->
                        if (cell.contains(',') || cell.contains('"') || cell.contains('\n')) {
                            "\"${cell.replace("\"", "\"\"")}\""
                        } else cell
                    }
                }
                outputFile.writeText(csv)
            }
        }
    }
}
