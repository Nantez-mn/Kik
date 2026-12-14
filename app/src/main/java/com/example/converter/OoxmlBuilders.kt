package com.example.converter

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

data class DocxRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val isCode: Boolean = false
)

sealed interface DocxBlock {
    data class Heading(val level: Int, val text: String) : DocxBlock
    data class Paragraph(val runs: List<DocxRun>, val isBullet: Boolean = false) : DocxBlock
    data class Table(val rows: List<List<String>>) : DocxBlock
    data class EmbeddedImage(val bytes: ByteArray, val widthPx: Int = 520, val heightPx: Int = 720) : DocxBlock
    data object PageBreak : DocxBlock
}

object OoxmlBuilders {

    fun writeDocx(blocks: List<DocxBlock>, outputFile: File) {
        val mediaEntries = mutableListOf<Pair<String, ByteArray>>()
        val relEntries = StringBuilder()
        val bodyXml = StringBuilder()
        var relCounter = 2 // rId1 reserved for styles.xml

        for (block in blocks) {
            when (block) {
                is DocxBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> "Heading1"
                        2 -> "Heading2"
                        else -> "Heading3"
                    }
                    bodyXml.append(
                        "<w:p><w:pPr><w:pStyle w:val=\"$style\"/></w:pPr>" +
                            "<w:r><w:t xml:space=\"preserve\">${escapeXml(block.text)}</w:t></w:r></w:p>"
                    )
                }
                is DocxBlock.Paragraph -> {
                    bodyXml.append("<w:p>")
                    if (block.isBullet) {
                        bodyXml.append("<w:pPr><w:ind w:left=\"420\" w:hanging=\"220\"/></w:pPr>")
                        bodyXml.append("<w:r><w:t xml:space=\"preserve\">• </w:t></w:r>")
                    }
                    for (run in block.runs) {
                        bodyXml.append("<w:r>")
                        if (run.bold || run.italic || run.underline || run.isCode) {
                            bodyXml.append("<w:rPr>")
                            if (run.bold) bodyXml.append("<w:b/>")
                            if (run.italic) bodyXml.append("<w:i/>")
                            if (run.underline) bodyXml.append("<w:u w:val=\"single\"/>")
                            if (run.isCode) {
                                bodyXml.append("<w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/>")
                            }
                            bodyXml.append("</w:rPr>")
                        }
                        bodyXml.append("<w:t xml:space=\"preserve\">${escapeXml(run.text)}</w:t></w:r>")
                    }
                    bodyXml.append("</w:p>")
                }
                is DocxBlock.Table -> {
                    if (block.rows.isNotEmpty()) {
                        bodyXml.append("<w:tbl><w:tblPr>")
                        bodyXml.append("<w:tblW w:w=\"9000\" w:type=\"dxa\"/>")
                        bodyXml.append(
                            "<w:tblBorders>" +
                                "<w:top w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"7C4DFF\"/>" +
                                "<w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"7C4DFF\"/>" +
                                "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"D6CCF0\"/>" +
                                "<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"D6CCF0\"/>" +
                                "<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"D6CCF0\"/>" +
                                "<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"D6CCF0\"/>" +
                                "</w:tblBorders>"
                        )
                        bodyXml.append("</w:tblPr>")
                        block.rows.forEachIndexed { rowIdx, row ->
                            bodyXml.append("<w:tr>")
                            row.forEach { cell ->
                                bodyXml.append("<w:tc>")
                                if (rowIdx == 0) {
                                    bodyXml.append("<w:tcPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"EDE7FF\"/></w:tcPr>")
                                }
                                bodyXml.append("<w:p><w:r>")
                                if (rowIdx == 0) bodyXml.append("<w:rPr><w:b/></w:rPr>")
                                bodyXml.append("<w:t xml:space=\"preserve\">${escapeXml(cell)}</w:t></w:r></w:p></w:tc>")
                            }
                            bodyXml.append("</w:tr>")
                        }
                        bodyXml.append("</w:tbl>")
                    }
                }
                is DocxBlock.EmbeddedImage -> {
                    val imgIndex = mediaEntries.size + 1
                    val mediaName = "image_$imgIndex.png"
                    val rId = "rId$relCounter"
                    relCounter++
                    mediaEntries.add("word/media/$mediaName" to block.bytes)
                    relEntries.append(
                        "<Relationship Id=\"$rId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/$mediaName\"/>"
                    )
                    // Fit within standard printable width (~6 inches = 5,486,400 EMU)
                    val maxEmuW = 5486400L
                    val aspect = if (block.widthPx > 0) block.heightPx.toDouble() / block.widthPx.toDouble() else 1.414
                    val emuW = maxEmuW
                    val emuH = (emuW * aspect).toLong().coerceAtMost(7500000L)
                    bodyXml.append(
                        """
                        <w:p><w:r><w:drawing>
                          <wp:inline distT="0" distB="0" distL="0" distR="0"
                            xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">
                            <wp:extent cx="$emuW" cy="$emuH"/>
                            <wp:docPr id="$imgIndex" name="PageImage$imgIndex"/>
                            <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                              <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                                <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                                  <pic:nvPicPr><pic:cNvPr id="$imgIndex" name="$mediaName"/><pic:cNvPicPr/></pic:nvPicPr>
                                  <pic:blipFill><a:blip r:embed="$rId" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"/>
                                    <a:stretch><a:fillRect/></a:stretch>
                                  </pic:blipFill>
                                  <pic:spPr>
                                    <a:xfrm><a:off x="0" y="0"/><a:ext cx="$emuW" cy="$emuH"/></a:xfrm>
                                    <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                                  </pic:spPr>
                                </pic:pic>
                              </a:graphicData>
                            </a:graphic>
                          </wp:inline>
                        </w:drawing></w:r></w:p>
                        """.trimIndent()
                    )
                }
                DocxBlock.PageBreak -> {
                    bodyXml.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
                }
            }
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="png" ContentType="image/png"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val docRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  $relEntries
</Relationships>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/><w:sz w:val="22"/></w:rPr>
    <w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:spacing w:before="240" w:after="100"/></w:pPr>
    <w:rPr><w:b/><w:color w:val="4F2B9E"/><w:sz w:val="36"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:spacing w:before="180" w:after="80"/></w:pPr>
    <w:rPr><w:b/><w:color w:val="6535CA"/><w:sz w:val="28"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading3">
    <w:name w:val="heading 3"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:spacing w:before="140" w:after="60"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="24"/></w:rPr>
  </w:style>
</w:styles>"""

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <w:body>
    $bodyXml
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/>
    </w:sectPr>
  </w:body>
</w:document>"""

        ZipOutputStream(outputFile.outputStream()).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypes.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "_rels/.rels", rootRels.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "word/_rels/document.xml.rels", docRels.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "word/styles.xml", stylesXml.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "word/document.xml", documentXml.toByteArray(Charsets.UTF_8))
            for ((path, bytes) in mediaEntries) {
                writeZipEntry(zos, path, bytes)
            }
        }
    }

    fun readDocx(docxFile: File): List<DocxBlock> {
        val blocks = mutableListOf<DocxBlock>()
        ZipFile(docxFile).use { zip ->
            val docEntry = zip.getEntry("word/document.xml")
                ?: error("Invalid DOCX file: word/document.xml not found")

            val relMap = mutableMapOf<String, String>()
            zip.getEntry("word/_rels/document.xml.rels")?.let { relsEntry ->
                zip.getInputStream(relsEntry).use { parseRelationships(it.readBytes(), relMap) }
            }

            val docBytes = zip.getInputStream(docEntry).use { it.readBytes() }
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
            val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(docBytes))
            val bodyList = document.getElementsByTagName("w:body")
            if (bodyList.length == 0) return blocks
            val bodyNode = bodyList.item(0)

            val children = bodyNode.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child.nodeType != Node.ELEMENT_NODE) continue
                val el = child as Element
                when (el.tagName) {
                    "w:p" -> parseDocxParagraph(el, zip, relMap, blocks)
                    "w:tbl" -> {
                        val rows = mutableListOf<List<String>>()
                        val trList = el.getElementsByTagName("w:tr")
                        for (r in 0 until trList.length) {
                            val tr = trList.item(r) as? Element ?: continue
                            val rowCells = mutableListOf<String>()
                            val tcList = tr.getElementsByTagName("w:tc")
                            for (c in 0 until tcList.length) {
                                val tc = tcList.item(c) as? Element ?: continue
                                val textBuilder = StringBuilder()
                                val tList = tc.getElementsByTagName("w:t")
                                for (t in 0 until tList.length) {
                                    textBuilder.append(tList.item(t).textContent ?: "")
                                }
                                rowCells.add(textBuilder.toString().trim())
                            }
                            if (rowCells.isNotEmpty()) rows.add(rowCells)
                        }
                        if (rows.isNotEmpty()) blocks.add(DocxBlock.Table(rows))
                    }
                }
            }
        }
        return blocks
    }

    private fun parseDocxParagraph(
        pElement: Element,
        zip: ZipFile,
        relMap: Map<String, String>,
        out: MutableList<DocxBlock>
    ) {
        var pStyle = ""
        var isBullet = false
        val pPrList = pElement.getElementsByTagName("w:pPr")
        if (pPrList.length > 0) {
            val pPr = pPrList.item(0) as Element
            val styleNodes = pPr.getElementsByTagName("w:pStyle")
            if (styleNodes.length > 0) {
                pStyle = (styleNodes.item(0) as Element).getAttribute("w:val")
            }
            if (pPr.getElementsByTagName("w:numPr").length > 0) {
                isBullet = true
            }
        }

        // Handle embedded images or page breaks inside runs
        val blips = pElement.getElementsByTagName("a:blip")
        for (b in 0 until blips.length) {
            val blip = blips.item(b) as Element
            val rId = blip.getAttribute("r:embed")
            val target = relMap[rId]
            if (!target.isNullOrBlank()) {
                val entryPath = if (target.startsWith("word/")) target else "word/$target"
                zip.getEntry(entryPath)?.let { imgEntry ->
                    val imgBytes = zip.getInputStream(imgEntry).use { it.readBytes() }
                    out.add(DocxBlock.EmbeddedImage(imgBytes))
                }
            }
        }

        val brs = pElement.getElementsByTagName("w:br")
        for (k in 0 until brs.length) {
            val br = brs.item(k) as Element
            if (br.getAttribute("w:type") == "page") {
                out.add(DocxBlock.PageBreak)
            }
        }

        val runs = mutableListOf<DocxRun>()
        val rNodes = pElement.getElementsByTagName("w:r")
        for (i in 0 until rNodes.length) {
            val rEl = rNodes.item(i) as? Element ?: continue
            var bold = false
            var italic = false
            var underline = false
            val rPrList = rEl.getElementsByTagName("w:rPr")
            if (rPrList.length > 0) {
                val rPr = rPrList.item(0) as Element
                bold = rPr.getElementsByTagName("w:b").length > 0
                italic = rPr.getElementsByTagName("w:i").length > 0
                underline = rPr.getElementsByTagName("w:u").length > 0
            }
            val sb = StringBuilder()
            val childNodes = rEl.childNodes
            for (c in 0 until childNodes.length) {
                val ch = childNodes.item(c)
                if (ch.nodeType == Node.ELEMENT_NODE) {
                    val ce = ch as Element
                    when (ce.tagName) {
                        "w:t" -> sb.append(ce.textContent ?: "")
                        "w:tab" -> sb.append("    ")
                    }
                }
            }
            if (sb.isNotEmpty()) {
                runs.add(DocxRun(sb.toString(), bold, italic, underline))
            }
        }

        if (runs.isNotEmpty() && runs[0].text.startsWith("• ")) {
            isBullet = true
            val trimmed = runs[0].text.removePrefix("• ")
            if (trimmed.isEmpty()) {
                runs.removeAt(0)
            } else {
                runs[0] = runs[0].copy(text = trimmed)
            }
        }

        val fullText = runs.joinToString("") { it.text }.trim()
        if (fullText.isNotEmpty()) {
            val level = when {
                pStyle.contains("Heading1", true) || pStyle.equals("Title", true) -> 1
                pStyle.contains("Heading2", true) -> 2
                pStyle.contains("Heading3", true) -> 3
                else -> 0
            }
            if (level > 0) {
                out.add(DocxBlock.Heading(level, fullText))
            } else {
                out.add(DocxBlock.Paragraph(runs, isBullet))
            }
        }
    }

    fun writeXlsx(rows: List<List<String>>, outputFile: File) {
        val sheetRowsXml = StringBuilder()
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            sheetRowsXml.append("<row r=\"$rowNum\">")
            row.forEachIndexed { cIdx, cellVal ->
                val colRef = columnLetter(cIdx) + rowNum
                val trimmed = cellVal.trim()
                val num = trimmed.toDoubleOrNull()
                when {
                    trimmed.startsWith("=") && trimmed.length > 1 -> {
                        sheetRowsXml.append(
                            "<c r=\"$colRef\"${if (rIdx == 0) " s=\"1\"" else ""}>" +
                                "<f>${escapeXml(trimmed.drop(1))}</f></c>"
                        )
                    }
                    (num != null && !trimmed.startsWith("0")) || trimmed == "0" -> {
                        sheetRowsXml.append("<c r=\"$colRef\"${if (rIdx == 0) " s=\"1\"" else ""}><v>${escapeXml(trimmed)}</v></c>")
                    }
                    else -> {
                        sheetRowsXml.append(
                            "<c r=\"$colRef\" t=\"inlineStr\"${if (rIdx == 0) " s=\"1\"" else ""}>" +
                                "<is><t>${escapeXml(cellVal)}</t></is></c>"
                        )
                    }
                }
            }
            sheetRowsXml.append("</row>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val wbRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF4F2B9E"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFEDE7FF"/></patternFill></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="1" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""

        val sheet = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$sheetRowsXml</sheetData>
</worksheet>"""

        ZipOutputStream(outputFile.outputStream()).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypes.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "_rels/.rels", rootRels.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", wbRels.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "xl/workbook.xml", workbook.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "xl/styles.xml", styles.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheet.toByteArray(Charsets.UTF_8))
        }
    }

    fun readXlsx(xlsxFile: File): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        val rows = mutableListOf<List<String>>()
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        ZipFile(xlsxFile).use { zip ->
            zip.getEntry("xl/sharedStrings.xml")?.let { ssEntry ->
                val bytes = zip.getInputStream(ssEntry).use { it.readBytes() }
                val ssDoc = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
                val siList = ssDoc.getElementsByTagName("si")
                for (i in 0 until siList.length) {
                    val si = siList.item(i) as? Element ?: continue
                    val sb = StringBuilder()
                    val tList = si.getElementsByTagName("t")
                    for (t in 0 until tList.length) {
                        sb.append(tList.item(t).textContent ?: "")
                    }
                    sharedStrings.add(sb.toString())
                }
            }

            val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
                ?: zip.entries().toList().firstOrNull { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                ?: error("No worksheet found in XLSX")

            val sheetBytes = zip.getInputStream(sheetEntry).use { it.readBytes() }
            val sheetDoc = factory.newDocumentBuilder().parse(ByteArrayInputStream(sheetBytes))
            val rowNodes = sheetDoc.getElementsByTagName("row")
            for (r in 0 until rowNodes.length) {
                val rowEl = rowNodes.item(r) as? Element ?: continue
                val currentRow = mutableListOf<String>()
                val cNodes = rowEl.getElementsByTagName("c")
                for (c in 0 until cNodes.length) {
                    val cEl = cNodes.item(c) as? Element ?: continue
                    val cellType = cEl.getAttribute("t")
                    val fNodes = cEl.getElementsByTagName("f")
                    val valText = when {
                        fNodes.length > 0 && !fNodes.item(0).textContent.isNullOrBlank() -> {
                            "=" + fNodes.item(0).textContent
                        }
                        cellType == "inlineStr" -> {
                            val tNodes = cEl.getElementsByTagName("t")
                            if (tNodes.length > 0) tNodes.item(0).textContent ?: "" else ""
                        }
                        cellType == "s" -> {
                            val vNodes = cEl.getElementsByTagName("v")
                            val idx = if (vNodes.length > 0) vNodes.item(0).textContent?.toIntOrNull() ?: -1 else -1
                            sharedStrings.getOrElse(idx) { "" }
                        }
                        else -> {
                            val vNodes = cEl.getElementsByTagName("v")
                            if (vNodes.length > 0) vNodes.item(0).textContent ?: "" else ""
                        }
                    }
                    currentRow.add(valText)
                }
                if (currentRow.isNotEmpty()) rows.add(currentRow)
            }
        }
        return rows
    }

    private fun parseRelationships(bytes: ByteArray, out: MutableMap<String, String>) {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val rels = doc.getElementsByTagName("Relationship")
        for (i in 0 until rels.length) {
            val rel = rels.item(i) as? Element ?: continue
            val id = rel.getAttribute("Id")
            val target = rel.getAttribute("Target")
            if (id.isNotBlank() && target.isNotBlank()) {
                out[id] = target
            }
        }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(data)
        zos.closeEntry()
    }

    private fun columnLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> {
                    // Filter out XML-illegal control characters
                    if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    data class PptxSlide(
        val title: String,
        val subtitle: String = "",
        val bullets: List<String> = emptyList(),
        val accentHex: String = "6535CA"
    )

    fun writePptx(slides: List<PptxSlide>, outputFile: File) {
        val safeSlides = slides.ifEmpty { listOf(PptxSlide("Presentation", "Created in NANTEZFILES")) }
        val slideOverrides = StringBuilder()
        val sldIdXml = StringBuilder()
        val presRels = StringBuilder()

        safeSlides.forEachIndexed { idx, _ ->
            val num = idx + 1
            val rId = "rId$num"
            val sldId = 256 + idx
            slideOverrides.append(
                "<Override PartName=\"/ppt/slides/slide$num.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>\n"
            )
            sldIdXml.append("<p:sldId id=\"$sldId\" r:id=\"$rId\"/>\n")
            presRels.append(
                "<Relationship Id=\"$rId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide$num.xml\"/>\n"
            )
        }

        val layoutRId = "rId${safeSlides.size + 1}"
        val masterRId = "rId${safeSlides.size + 2}"
        presRels.append(
            "<Relationship Id=\"$masterRId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>\n"
        )

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  $slideOverrides
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""

        val presentationXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="$masterRId"/></p:sldMasterIdLst>
  <p:sldIdLst>$sldIdXml</p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000" type="screen16x9"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""

        val presentationRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $presRels
</Relationships>"""

        val slideMasterXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
             xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
             xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""

        val slideMasterRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""

        val slideLayoutXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
             xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
             xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="title">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
</p:sldLayout>"""

        val slideLayoutRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="$layoutRId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""

        val slideRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""

        ZipOutputStream(outputFile.outputStream()).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypes.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "_rels/.rels", rootRels.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "ppt/presentation.xml", presentationXml.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "ppt/_rels/presentation.xml.rels", presentationRelsXml.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "ppt/slideMasters/slideMaster1.xml", slideMasterXml.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "ppt/slideMasters/_rels/slideMaster1.xml.rels", slideMasterRelsXml.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "ppt/slideLayouts/slideLayout1.xml", slideLayoutXml.toByteArray(Charsets.UTF_8))
            writeZipEntry(zos, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", slideLayoutRelsXml.toByteArray(Charsets.UTF_8))

            safeSlides.forEachIndexed { idx, slide ->
                val num = idx + 1
                val bodyParas = buildString {
                    if (slide.subtitle.isNotBlank()) {
                        append(
                            "<a:p><a:r><a:rPr sz=\"2200\" b=\"1\"><a:solidFill><a:srgbClr val=\"${slide.accentHex}\"/></a:solidFill></a:rPr>" +
                                "<a:t>${escapeXml(slide.subtitle)}</a:t></a:r></a:p>"
                        )
                    }
                    slide.bullets.filter { it.isNotBlank() }.forEach { bullet ->
                        append(
                            "<a:p><a:r><a:rPr sz=\"2000\"><a:solidFill><a:srgbClr val=\"2B2440\"/></a:solidFill></a:rPr>" +
                                "<a:t>• ${escapeXml(bullet)}</a:t></a:r></a:p>"
                        )
                    }
                }.ifBlank {
                    "<a:p><a:r><a:t></a:t></a:r></a:p>"
                }

                val slideXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
       xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
       xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="685800" y="457200"/><a:ext cx="10820400" cy="1143000"/></a:xfrm></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/>
          <a:p><a:r><a:rPr sz="3600" b="1"><a:solidFill><a:srgbClr val="${slide.accentHex}"/></a:solidFill></a:rPr><a:t>${escapeXml(slide.title)}</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr/><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="685800" y="1828800"/><a:ext cx="10820400" cy="4343400"/></a:xfrm></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/>$bodyParas</p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
</p:sld>"""
                writeZipEntry(zos, "ppt/slides/slide$num.xml", slideXml.toByteArray(Charsets.UTF_8))
                writeZipEntry(zos, "ppt/slides/_rels/slide$num.xml.rels", slideRelsXml.toByteArray(Charsets.UTF_8))
            }
        }
    }

    fun readPptx(pptxFile: File): List<PptxSlide> {
        val slides = mutableListOf<PptxSlide>()
        ZipFile(pptxFile).use { zip ->
            val slideEntries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.startsWith("ppt/slides/slide") && it.name.endsWith(".xml") }
                .sortedBy { entry ->
                    entry.name.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 9999
                }
                .toList()

            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
            for (entry in slideEntries) {
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
                val spNodes = doc.getElementsByTagName("p:sp")
                val extractedLines = mutableListOf<String>()
                var titleText = ""
                for (i in 0 until spNodes.length) {
                    val sp = spNodes.item(i) as? Element ?: continue
                    val pNodes = sp.getElementsByTagName("a:p")
                    val lines = mutableListOf<String>()
                    for (p in 0 until pNodes.length) {
                        val pEl = pNodes.item(p) as? Element ?: continue
                        val tNodes = pEl.getElementsByTagName("a:t")
                        val sb = StringBuilder()
                        for (t in 0 until tNodes.length) {
                            sb.append(tNodes.item(t).textContent ?: "")
                        }
                        val line = sb.toString().trim()
                        if (line.isNotEmpty()) lines.add(line)
                    }
                    if (i == 0 && lines.isNotEmpty()) {
                        titleText = lines.first()
                        extractedLines.addAll(lines.drop(1))
                    } else {
                        extractedLines.addAll(lines)
                    }
                }
                val subtitle = extractedLines.firstOrNull { !it.startsWith("•") } ?: ""
                val bullets = extractedLines
                    .filter { it != subtitle }
                    .map { it.removePrefix("•").trim() }
                slides.add(
                    PptxSlide(
                        title = titleText.ifBlank { "Slide ${slides.size + 1}" },
                        subtitle = subtitle,
                        bullets = bullets
                    )
                )
            }
        }
        return slides
    }
}
