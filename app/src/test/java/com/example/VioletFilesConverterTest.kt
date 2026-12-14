package com.example

import com.example.converter.ConversionCatalog
import com.example.converter.ConversionFormat
import com.example.converter.DocumentEditorEngine
import com.example.converter.DocumentTemplates
import com.example.converter.DocxBlock
import com.example.converter.DocxRun
import com.example.converter.EditableWordBlock
import com.example.converter.OoxmlBuilders
import com.example.converter.SpreadsheetFormulaEngine
import com.example.model.FileCategory
import com.example.util.FileUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class VioletFilesConverterTest {

    @Test
    fun `docx write and read roundtrip preserves headings paragraphs and tables`() {
        val dir = createTempDirectory("violet_test").toFile()
        val outFile = File(dir, "roundtrip_test.docx")
        val blocks = listOf(
            DocxBlock.Heading(1, "Quarterly Invoice"),
            DocxBlock.Paragraph(listOf(DocxRun("Total due: ", bold = true), DocxRun("$420.00"))),
            DocxBlock.Table(listOf(listOf("Item", "Qty"), listOf("Design", "2")))
        )

        OoxmlBuilders.writeDocx(blocks, outFile)
        assertTrue(outFile.exists() && outFile.length() > 500)

        val parsed = OoxmlBuilders.readDocx(outFile)
        assertTrue(parsed.any { it is DocxBlock.Heading && it.text == "Quarterly Invoice" })
        assertTrue(parsed.any { it is DocxBlock.Paragraph && it.runs.joinToString("") { r -> r.text }.contains("$420.00") })
        assertTrue(parsed.any { it is DocxBlock.Table && it.rows.size == 2 })
        dir.deleteRecursively()
    }

    @Test
    fun `xlsx write and read roundtrip preserves spreadsheet rows and formulas`() {
        val dir = createTempDirectory("violet_xlsx").toFile()
        val outFile = File(dir, "sheet_test.xlsx")
        val rows = listOf(
            listOf("Name", "Amount"),
            listOf("Server", "125.5"),
            listOf("Storage", "40"),
            listOf("Total", "=SUM(B2:B3)")
        )

        OoxmlBuilders.writeXlsx(rows, outFile)
        assertTrue(outFile.exists() && outFile.length() > 500)

        val parsed = OoxmlBuilders.readXlsx(outFile)
        assertEquals(4, parsed.size)
        assertEquals("Name", parsed[0][0])
        assertEquals("125.5", parsed[1][1])
        assertEquals("=SUM(B2:B3)", parsed[3][1])
        dir.deleteRecursively()
    }

    @Test
    fun `pptx write and read roundtrip preserves slides titles subtitles and bullets`() {
        val dir = createTempDirectory("violet_pptx").toFile()
        val outFile = File(dir, "deck_test.pptx")
        val slides = listOf(
            OoxmlBuilders.PptxSlide(
                title = "Launch Plan",
                subtitle = "2026 Roadmap",
                bullets = listOf("Build Writer & Sheets", "Support MP3 & MP4 playback"),
                accentHex = "6535CA"
            ),
            OoxmlBuilders.PptxSlide(
                title = "Summary",
                subtitle = "Next Steps",
                bullets = listOf("Ship beta"),
                accentHex = "00695C"
            )
        )

        OoxmlBuilders.writePptx(slides, outFile)
        assertTrue(outFile.exists() && outFile.length() > 800)

        val parsed = OoxmlBuilders.readPptx(outFile)
        assertEquals(2, parsed.size)
        assertEquals("Launch Plan", parsed[0].title)
        assertEquals("2026 Roadmap", parsed[0].subtitle)
        assertEquals(2, parsed[0].bullets.size)
        assertEquals("Summary", parsed[1].title)
        dir.deleteRecursively()
    }

    @Test
    fun `spreadsheet formula engine evaluates SUM AVERAGE arithmetic MIN MAX and COUNT`() {
        val rows = DocumentTemplates.sheetRowsForTemplate("excel_budget")
        assertEquals("0", SpreadsheetFormulaEngine.evaluateDisplay("=B2-C2", rows))
        assertEquals("60", SpreadsheetFormulaEngine.evaluateDisplay("=B3-C3", rows))
        assertEquals("2230", SpreadsheetFormulaEngine.evaluateDisplay("=SUM(B2:B5)", rows))
        assertEquals("2105", SpreadsheetFormulaEngine.evaluateDisplay("=SUM(C2:C5)", rows))
        assertEquals("125", SpreadsheetFormulaEngine.evaluateDisplay("=SUM(D2:D5)", rows))
        assertEquals("557.50", SpreadsheetFormulaEngine.evaluateDisplay("=AVERAGE(B2:B5)", rows))
        assertEquals("180", SpreadsheetFormulaEngine.evaluateDisplay("=MIN(B2:B5)", rows))
        assertEquals("1400", SpreadsheetFormulaEngine.evaluateDisplay("=MAX(B2:B5)", rows))
        assertEquals("4", SpreadsheetFormulaEngine.evaluateDisplay("=COUNT(B2:B5)", rows))
    }

    @Test
    fun `wps templates generate populated word excel and presentation structures`() {
        val resumeBlocks = DocumentTemplates.wordBlocksForTemplate("word_resume")
        assertTrue(resumeBlocks.any { it is EditableWordBlock.Heading })
        assertTrue(resumeBlocks.any { it is EditableWordBlock.Table })

        val invoiceBlocks = DocumentTemplates.wordBlocksForTemplate("word_invoice")
        assertTrue(invoiceBlocks.any { it is EditableWordBlock.Table && it.rows.size >= 3 })

        val pitchSlides = DocumentTemplates.slidesForTemplate("pptx_pitch")
        assertEquals(4, pitchSlides.size)
    }

    @Test
    fun `document editor engine saves edited word docx and spreadsheet xlsx and csv`() {
        val dir = createTempDirectory("violet_editor").toFile()
        val docxFile = File(dir, "edited_report.docx")
        val blocks = listOf(
            EditableWordBlock.Heading(1L, 1, "Edited Title"),
            EditableWordBlock.Paragraph(2L, "Updated paragraph body", bold = true),
            EditableWordBlock.Paragraph(3L, "Bullet point", isBullet = true),
            EditableWordBlock.Table(4L, listOf(listOf("Task", "Status"), listOf("Review", "Done")))
        )

        DocumentEditorEngine.saveWordDocx(blocks, docxFile)
        val reloaded = DocumentEditorEngine.fromDocxBlocks(OoxmlBuilders.readDocx(docxFile))
        assertEquals(4, reloaded.size)
        assertEquals("Edited Title", (reloaded[0] as EditableWordBlock.Heading).text)
        assertTrue((reloaded[1] as EditableWordBlock.Paragraph).bold)
        assertTrue((reloaded[2] as EditableWordBlock.Paragraph).isBullet)
        assertEquals("Done", (reloaded[3] as EditableWordBlock.Table).rows[1][1])

        val xlsxFile = File(dir, "edited_sheet.xlsx")
        val sheetRows = listOf(listOf("Product", "Price"), listOf("Pro Plan", "29.99"))
        DocumentEditorEngine.saveSpreadsheet(sheetRows, xlsxFile)
        val reloadedSheet = OoxmlBuilders.readXlsx(xlsxFile)
        assertEquals("Pro Plan", reloadedSheet[1][0])
        assertEquals("29.99", reloadedSheet[1][1])

        val csvFile = File(dir, "edited_sheet.csv")
        DocumentEditorEngine.saveSpreadsheet(listOf(listOf("City, State", "Pop"), listOf("Austin", "980000")), csvFile)
        val csvText = csvFile.readText()
        assertTrue(csvText.contains("\"City, State\",Pop"))

        dir.deleteRecursively()
    }

    @Test
    fun `conversion catalog supports pdf to docx and docx to pdf and all major formats`() {
        val pdfTargets = ConversionCatalog.availableTargetsFor("pdf").map { it.target }
        assertTrue(pdfTargets.contains(ConversionFormat.DOCX))
        assertTrue(pdfTargets.contains(ConversionFormat.TXT))
        assertTrue(pdfTargets.contains(ConversionFormat.PNG))

        val docxTargets = ConversionCatalog.availableTargetsFor("docx").map { it.target }
        assertTrue(docxTargets.contains(ConversionFormat.PDF))
        assertTrue(docxTargets.contains(ConversionFormat.MD))
        assertTrue(docxTargets.contains(ConversionFormat.HTML))

        val csvTargets = ConversionCatalog.availableTargetsFor("csv").map { it.target }
        assertTrue(csvTargets.contains(ConversionFormat.XLSX))
        assertTrue(csvTargets.contains(ConversionFormat.JSON))

        val mp4Targets = ConversionCatalog.availableTargetsFor("mp4").map { it.target }
        assertTrue(mp4Targets.contains(ConversionFormat.M4A))
        assertTrue(mp4Targets.contains(ConversionFormat.ZIP))
    }

    @Test
    fun `file utils formats sizes infers mime types and classifies extended media formats`() {
        assertEquals("1.5 KB", FileUtils.formatFileSize(1536L))
        assertEquals("application/pdf", FileUtils.inferMimeType("report.pdf"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            FileUtils.inferMimeType("contract.docx")
        )
        assertEquals("audio/wav", FileUtils.inferMimeType("voice.wav"))
        assertEquals("audio/flac", FileUtils.inferMimeType("studio.flac"))
        assertEquals("video/x-matroska", FileUtils.inferMimeType("clip.mkv"))
        assertEquals(FileCategory.AUDIO, FileUtils.classifyCategory("opus", "audio/opus", "Music"))
        assertEquals(FileCategory.VIDEOS, FileUtils.classifyCategory("webm", "video/webm", "Movies"))
        assertEquals(FileCategory.DOCUMENTS, FileUtils.classifyCategory("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "Documents"))
    }
}
