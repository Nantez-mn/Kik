package com.example.converter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Base64
import com.example.data.FileRepository
import com.example.model.ManagedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

data class ConversionResult(
    val outputFiles: List<File>,
    val summary: String
)

class UniversalConverterEngine(
    private val fileRepository: FileRepository
) {

    suspend fun convertSingleFile(
        source: ManagedFile,
        targetFormat: ConversionFormat,
        pdfToDocxMode: PdfToDocxMode = PdfToDocxMode.SMART_HYBRID,
        imageQuality: Int = 90,
        onProgress: (Float, String) -> Unit
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.08f, "Preparing ${source.name}…")
            val localSource = fileRepository.resolveLocalTempCopy(source)
            val baseName = source.name.substringBeforeLast('.', source.name)
            val srcExt = source.extension.lowercase()
            val outDir = fileRepository.convertedDir

            when (targetFormat) {
                ConversionFormat.UNZIP -> {
                    val destFolder = fileRepository.uniqueTargetFile(outDir, "${baseName}_extracted")
                    destFolder.mkdirs()
                    val extracted = unzipArchive(localSource, destFolder, onProgress)
                    ConversionResult(extracted, "Extracted ${extracted.size} file(s) into ${destFolder.name}")
                }
                ConversionFormat.ZIP -> {
                    val zipOut = fileRepository.uniqueTargetFile(outDir, "$baseName.zip")
                    onProgress(0.35f, "Compressing ${source.name}…")
                    zipFiles(listOf(localSource to source.name), zipOut)
                    onProgress(1f, "Done")
                    ConversionResult(listOf(zipOut), "Compressed into ${zipOut.name}")
                }
                ConversionFormat.BASE64 -> {
                    val txtOut = fileRepository.uniqueTargetFile(outDir, "${baseName}_base64.txt")
                    onProgress(0.4f, "Encoding Base64…")
                    val encoded = Base64.encodeToString(localSource.readBytes(), Base64.NO_WRAP)
                    txtOut.writeText(encoded)
                    onProgress(1f, "Done")
                    ConversionResult(listOf(txtOut), "Encoded ${source.name} as Base64 text")
                }
                ConversionFormat.DOCX -> convertToDocx(localSource, srcExt, baseName, outDir, pdfToDocxMode, onProgress)
                ConversionFormat.PDF -> convertToPdf(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.TXT -> convertToTxt(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.MD -> convertToMarkdown(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.HTML -> convertToHtml(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.CSV -> convertToCsv(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.XLSX -> convertToXlsx(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.JSON -> convertToJson(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.XML -> convertToXml(localSource, srcExt, baseName, outDir, onProgress)
                ConversionFormat.PNG, ConversionFormat.JPG, ConversionFormat.WEBP ->
                    convertToImage(localSource, srcExt, baseName, targetFormat, imageQuality, outDir, onProgress)
                ConversionFormat.M4A -> extractOrMuxAudio(localSource, baseName, outDir, onProgress)
            }
        }
    }

    suspend fun convertBatchImagesToPdf(
        sources: List<ManagedFile>,
        outputBaseName: String,
        onProgress: (Float, String) -> Unit
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.15f, "Loading ${sources.size} images…")
            val localFiles = sources.map { fileRepository.resolveLocalTempCopy(it) }
            val pdfOut = fileRepository.uniqueTargetFile(fileRepository.convertedDir, "$outputBaseName.pdf")
            onProgress(0.55f, "Rendering multi-page PDF…")
            PdfEngine.writeImagesToPdf(localFiles, pdfOut)
            onProgress(1f, "Done")
            ConversionResult(listOf(pdfOut), "Combined ${sources.size} image(s) into ${pdfOut.name}")
        }
    }

    suspend fun compressBatchToZip(
        sources: List<ManagedFile>,
        outputBaseName: String,
        onProgress: (Float, String) -> Unit
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.2f, "Gathering ${sources.size} files…")
            val pairs = sources.map { fileRepository.resolveLocalTempCopy(it) to it.name }
            val zipOut = fileRepository.uniqueTargetFile(fileRepository.convertedDir, "$outputBaseName.zip")
            onProgress(0.6f, "Compressing archive…")
            zipFiles(pairs, zipOut)
            onProgress(1f, "Done")
            ConversionResult(listOf(zipOut), "Archived ${sources.size} file(s) into ${zipOut.name}")
        }
    }

    private fun convertToDocx(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        mode: PdfToDocxMode,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.docx")
        if (srcExt == "pdf") {
            onProgress(0.2f, "Extracting PDF structure & pages…")
            val msg = PdfEngine.convertPdfToDocx(source, outFile, mode) { p ->
                onProgress(0.2f + p * 0.78f, "Converting PDF → DOCX…")
            }
            onProgress(1f, "Done")
            return ConversionResult(listOf(outFile), msg)
        }

        onProgress(0.35f, "Building Word document…")
        val blocks: List<DocxBlock> = when (srcExt) {
            in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif") -> {
                val bmp = BitmapFactory.decodeFile(source.absolutePath)
                    ?: error("Could not decode image")
                val baos = java.io.ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
                val w = bmp.width
                val h = bmp.height
                bmp.recycle()
                listOf(
                    DocxBlock.Heading(1, baseName),
                    DocxBlock.EmbeddedImage(baos.toByteArray(), w, h)
                )
            }
            "csv", "tsv" -> {
                val rows = parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ',')
                listOf(DocxBlock.Heading(1, baseName), DocxBlock.Table(rows))
            }
            "md", "markdown" -> markdownToBlocks(source.readText())
            "html", "htm" -> htmlToBlocks(source.readText(), baseName)
            "rtf" -> plainTextToBlocks(stripRtf(source.readText()), baseName)
            "json" -> plainTextToBlocks(prettyJson(source.readText()), baseName, isCode = true)
            else -> plainTextToBlocks(source.readText(), baseName)
        }

        OoxmlBuilders.writeDocx(blocks, outFile)
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to Word (.docx)")
    }

    private fun convertToPdf(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.pdf")
        onProgress(0.3f, "Laying out PDF pages…")
        when (srcExt) {
            "docx" -> {
                val blocks = OoxmlBuilders.readDocx(source)
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif") -> {
                PdfEngine.writeImagesToPdf(listOf(source), outFile)
            }
            "svg" -> {
                val bmp = rasterizeSimpleSvg(source.readText())
                val tmpPng = File.createTempFile("svg_render_", ".png")
                tmpPng.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
                PdfEngine.writeImagesToPdf(listOf(tmpPng), outFile)
                tmpPng.delete()
            }
            "xlsx" -> {
                val rows = OoxmlBuilders.readXlsx(source)
                val blocks = listOf(DocxBlock.Heading(1, baseName), DocxBlock.Table(rows))
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            "csv", "tsv" -> {
                val rows = parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ',')
                val blocks = listOf(DocxBlock.Heading(1, baseName), DocxBlock.Table(rows))
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            "md", "markdown" -> {
                val blocks = markdownToBlocks(source.readText())
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            "html", "htm" -> {
                val blocks = htmlToBlocks(source.readText(), baseName)
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            "rtf" -> {
                val blocks = plainTextToBlocks(stripRtf(source.readText()), baseName)
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            "json" -> {
                val blocks = plainTextToBlocks(prettyJson(source.readText()), baseName, isCode = true)
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
            else -> {
                val blocks = plainTextToBlocks(source.readText(), baseName)
                PdfEngine.writeBlocksToPdf(blocks, baseName, outFile)
            }
        }
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to PDF")
    }

    private fun convertToTxt(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.txt")
        onProgress(0.35f, "Extracting text…")
        val text = when (srcExt) {
            "pdf" -> PdfEngine.extractPdfText(source).joinToString("\n\n---\n\n")
                .ifBlank { "No selectable text stream found in ${source.name} (file may be image/scanned PDF)." }
            "docx" -> blocksToPlainText(OoxmlBuilders.readDocx(source))
            "xlsx" -> OoxmlBuilders.readXlsx(source).joinToString("\n") { it.joinToString("\t") }
            "html", "htm" -> stripHtmlTags(source.readText())
            "rtf" -> stripRtf(source.readText())
            "json" -> prettyJson(source.readText())
            "zip" -> listZipEntries(source)
            else -> source.readText()
        }
        outFile.writeText(text)
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Extracted text to ${outFile.name}")
    }

    private fun convertToMarkdown(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.md")
        onProgress(0.4f, "Formatting Markdown…")
        val md = when (srcExt) {
            "docx" -> blocksToMarkdown(OoxmlBuilders.readDocx(source))
            "html", "htm" -> htmlToMarkdown(source.readText())
            else -> "# $baseName\n\n${source.readText()}"
        }
        outFile.writeText(md)
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to Markdown")
    }

    private fun convertToHtml(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.html")
        onProgress(0.4f, "Generating HTML…")
        val blocks = when (srcExt) {
            "pdf" -> plainTextToBlocks(PdfEngine.extractPdfText(source).joinToString("\n\n"), baseName)
            "docx" -> OoxmlBuilders.readDocx(source)
            "xlsx" -> listOf(DocxBlock.Heading(1, baseName), DocxBlock.Table(OoxmlBuilders.readXlsx(source)))
            "csv", "tsv" -> listOf(DocxBlock.Heading(1, baseName), DocxBlock.Table(parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ',')))
            "md", "markdown" -> markdownToBlocks(source.readText())
            "rtf" -> plainTextToBlocks(stripRtf(source.readText()), baseName)
            else -> plainTextToBlocks(source.readText(), baseName, isCode = srcExt in setOf("json", "xml"))
        }
        outFile.writeText(blocksToHtml(blocks, baseName))
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to HTML")
    }

    private fun convertToCsv(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.csv")
        onProgress(0.4f, "Normalizing rows…")
        val rows: List<List<String>> = when (srcExt) {
            "xlsx" -> OoxmlBuilders.readXlsx(source)
            "json" -> jsonToRows(source.readText())
            else -> parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ',')
        }
        outFile.writeText(rowsToCsv(rows))
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Exported ${rows.size} row(s) to ${outFile.name}")
    }

    private fun convertToXlsx(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.xlsx")
        onProgress(0.4f, "Building Excel workbook…")
        val rows = when (srcExt) {
            "json" -> jsonToRows(source.readText())
            else -> parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ',')
        }
        OoxmlBuilders.writeXlsx(rows, outFile)
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Created Excel workbook (${rows.size} rows)")
    }

    private fun convertToJson(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.json")
        onProgress(0.4f, "Serializing JSON…")
        val jsonText = when (srcExt) {
            "csv", "tsv" -> rowsToJson(parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ','))
            "xlsx" -> rowsToJson(OoxmlBuilders.readXlsx(source))
            "xml" -> xmlToJson(source.readText())
            else -> JSONObject().put("filename", source.name).put("content", source.readText()).toString(2)
        }
        outFile.writeText(jsonText)
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to JSON")
    }

    private fun convertToXml(
        source: File,
        srcExt: String,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.xml")
        onProgress(0.4f, "Generating XML…")
        val xmlText = when (srcExt) {
            "csv", "tsv" -> rowsToXml(parseCsvRows(source.readText(), if (srcExt == "tsv") '\t' else ','))
            "json" -> jsonToXml(source.readText())
            else -> "<document name=\"${OoxmlBuilders.escapeXml(source.name)}\">${OoxmlBuilders.escapeXml(source.readText())}</document>"
        }
        outFile.writeText(xmlText)
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to XML")
    }

    private fun convertToImage(
        source: File,
        srcExt: String,
        baseName: String,
        target: ConversionFormat,
        quality: Int,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val compressFmt = when (target) {
            ConversionFormat.PNG -> Bitmap.CompressFormat.PNG
            ConversionFormat.JPG -> Bitmap.CompressFormat.JPEG
            ConversionFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.PNG
        }

        if (srcExt == "pdf") {
            onProgress(0.2f, "Rendering PDF pages…")
            val pages = PdfEngine.renderPdfToBitmaps(source)
            val outputs = mutableListOf<File>()
            pages.forEachIndexed { idx, bmp ->
                val outFile = fileRepository.uniqueTargetFile(outDir, "${baseName}_page_${idx + 1}.${target.ext}")
                outFile.outputStream().use { bmp.compress(compressFmt, quality.coerceIn(40, 100), it) }
                bmp.recycle()
                outputs.add(outFile)
                onProgress(0.25f + 0.7f * ((idx + 1).toFloat() / pages.size), "Saved page ${idx + 1} of ${pages.size}")
            }
            onProgress(1f, "Done")
            return ConversionResult(outputs, "Rendered ${outputs.size} ${target.ext.uppercase()} page image(s)")
        }

        onProgress(0.35f, "Decoding image…")
        val bmp = if (srcExt == "svg") {
            rasterizeSimpleSvg(source.readText())
        } else {
            BitmapFactory.decodeFile(source.absolutePath)
                ?: error("Unsupported or corrupted image file")
        }

        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.${target.ext}")
        onProgress(0.75f, "Encoding ${target.ext.uppercase()}…")
        outFile.outputStream().use { bmp.compress(compressFmt, quality.coerceIn(40, 100), it) }
        bmp.recycle()
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Converted ${source.name} to ${target.ext.uppercase()}")
    }

    private fun extractOrMuxAudio(
        source: File,
        baseName: String,
        outDir: File,
        onProgress: (Float, String) -> Unit
    ): ConversionResult {
        val outFile = fileRepository.uniqueTargetFile(outDir, "$baseName.m4a")
        onProgress(0.25f, "Reading media tracks…")
        val extractor = MediaExtractor()
        extractor.setDataSource(source.absolutePath)
        var audioTrackIdx = -1
        var audioFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                audioTrackIdx = i
                audioFormat = fmt
                break
            }
        }
        require(audioTrackIdx >= 0 && audioFormat != null) { "No audio track found in ${source.name}" }
        extractor.selectTrack(audioTrackIdx)

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val muxerTrack = muxer.addTrack(audioFormat)
        muxer.start()

        val bufferSize = 256 * 1024
        val buffer = ByteBuffer.allocate(bufferSize)
        val info = MediaCodec.BufferInfo()
        onProgress(0.6f, "Muxing audio stream…")
        while (true) {
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = extractor.sampleTime
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(muxerTrack, buffer, info)
            extractor.advance()
        }
        muxer.stop()
        muxer.release()
        extractor.release()
        onProgress(1f, "Done")
        return ConversionResult(listOf(outFile), "Extracted audio track to ${outFile.name}")
    }

    // --- Archive Helpers ---
    private fun zipFiles(entries: List<Pair<File, String>>, outZip: File) {
        ZipOutputStream(outZip.outputStream()).use { zos ->
            val usedNames = mutableSetOf<String>()
            for ((file, rawName) in entries) {
                var entryName = rawName
                var c = 1
                while (!usedNames.add(entryName)) {
                    val base = rawName.substringBeforeLast('.', rawName)
                    val ext = rawName.substringAfterLast('.', "")
                    entryName = if (ext.isNotEmpty() && rawName.contains('.')) "${base}_$c.$ext" else "${base}_$c"
                    c++
                }
                zos.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun unzipArchive(
        zipFile: File,
        destDir: File,
        onProgress: (Float, String) -> Unit
    ): List<File> {
        val outFiles = mutableListOf<File>()
        val canonicalRoot = destDir.canonicalPath
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val target = File(destDir, entry.name)
                // Zip-slip path traversal guard
                require(target.canonicalPath.startsWith(canonicalRoot)) { "Blocked unsafe zip path: ${entry.name}" }
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zis.copyTo(it) }
                    outFiles.add(target)
                    onProgress(0.5f, "Extracted ${target.name}")
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        onProgress(1f, "Done")
        return outFiles
    }

    private fun listZipEntries(zipFile: File): String {
        val sb = StringBuilder("Archive contents (${zipFile.name}):\n\n")
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                sb.append("• ${entry.name} (${entry.size.coerceAtLeast(0)} bytes)\n")
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return sb.toString()
    }

    // --- Document / Markup Helpers ---
    private fun plainTextToBlocks(text: String, title: String, isCode: Boolean = false): List<DocxBlock> {
        val blocks = mutableListOf<DocxBlock>(DocxBlock.Heading(1, title))
        text.split(Regex("\\r?\\n")).forEach { line ->
            if (line.isNotBlank()) {
                blocks.add(DocxBlock.Paragraph(listOf(DocxRun(line, isCode = isCode))))
            }
        }
        return blocks
    }

    private fun markdownToBlocks(md: String): List<DocxBlock> {
        val blocks = mutableListOf<DocxBlock>()
        md.lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.startsWith("### ") -> blocks.add(DocxBlock.Heading(3, line.removePrefix("### ").trim()))
                line.startsWith("## ") -> blocks.add(DocxBlock.Heading(2, line.removePrefix("## ").trim()))
                line.startsWith("# ") -> blocks.add(DocxBlock.Heading(1, line.removePrefix("# ").trim()))
                line.startsWith("- ") || line.startsWith("* ") -> {
                    blocks.add(DocxBlock.Paragraph(parseInlineMdRuns(line.drop(2).trim()), isBullet = true))
                }
                line.isNotBlank() -> {
                    blocks.add(DocxBlock.Paragraph(parseInlineMdRuns(line)))
                }
            }
        }
        return blocks
    }

    private fun parseInlineMdRuns(line: String): List<DocxRun> {
        val runs = mutableListOf<DocxRun>()
        val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\*[^*]+\\*)")
        var lastIdx = 0
        for (m in tokenRegex.findAll(line)) {
            if (m.range.first > lastIdx) {
                runs.add(DocxRun(line.substring(lastIdx, m.range.first)))
            }
            val token = m.value
            when {
                token.startsWith("**") -> runs.add(DocxRun(token.removeSurrounding("**"), bold = true))
                token.startsWith("`") -> runs.add(DocxRun(token.removeSurrounding("`"), isCode = true))
                token.startsWith("*") -> runs.add(DocxRun(token.removeSurrounding("*"), italic = true))
            }
            lastIdx = m.range.last + 1
        }
        if (lastIdx < line.length) {
            runs.add(DocxRun(line.substring(lastIdx)))
        }
        return if (runs.isEmpty()) listOf(DocxRun(line)) else runs
    }

    private fun htmlToBlocks(html: String, title: String): List<DocxBlock> {
        val text = stripHtmlTags(html)
        return plainTextToBlocks(text, title)
    }

    private fun stripHtmlTags(html: String): String {
        return html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .replace(Regex("<(br|p|div|h[1-6]|li|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun htmlToMarkdown(html: String): String {
        return html
            .replace(Regex("<h1[^>]*>(.*?)</h1>", RegexOption.IGNORE_CASE), "\n# $1\n")
            .replace(Regex("<h2[^>]*>(.*?)</h2>", RegexOption.IGNORE_CASE), "\n## $1\n")
            .replace(Regex("<h3[^>]*>(.*?)</h3>", RegexOption.IGNORE_CASE), "\n### $1\n")
            .replace(Regex("<strong[^>]*>(.*?)</strong>", RegexOption.IGNORE_CASE), "**$1**")
            .replace(Regex("<b[^>]*>(.*?)</b>", RegexOption.IGNORE_CASE), "**$1**")
            .replace(Regex("<em[^>]*>(.*?)</em>", RegexOption.IGNORE_CASE), "*$1*")
            .replace(Regex("<li[^>]*>(.*?)</li>", RegexOption.IGNORE_CASE), "\n- $1")
            .let { stripHtmlTags(it) }
    }

    private fun stripRtf(rtf: String): String {
        return rtf
            .replace(Regex("\\\\par[d]?\\b"), "\n")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace("{", "")
            .replace("}", "")
            .trim()
    }

    private fun blocksToPlainText(blocks: List<DocxBlock>): String {
        val sb = StringBuilder()
        for (b in blocks) {
            when (b) {
                is DocxBlock.Heading -> sb.append(b.text).append("\n\n")
                is DocxBlock.Paragraph -> {
                    if (b.isBullet) sb.append("• ")
                    sb.append(b.runs.joinToString("") { it.text }).append("\n")
                }
                is DocxBlock.Table -> {
                    b.rows.forEach { sb.append(it.joinToString(" | ")).append("\n") }
                    sb.append("\n")
                }
                is DocxBlock.EmbeddedImage -> sb.append("[Embedded Image]\n")
                DocxBlock.PageBreak -> sb.append("\n--- Page Break ---\n\n")
            }
        }
        return sb.toString().trim()
    }

    private fun blocksToMarkdown(blocks: List<DocxBlock>): String {
        val sb = StringBuilder()
        for (b in blocks) {
            when (b) {
                is DocxBlock.Heading -> sb.append("#".repeat(b.level)).append(" ").append(b.text).append("\n\n")
                is DocxBlock.Paragraph -> {
                    if (b.isBullet) sb.append("- ")
                    b.runs.forEach { r ->
                        when {
                            r.bold -> sb.append("**${r.text}**")
                            r.italic -> sb.append("*${r.text}*")
                            r.isCode -> sb.append("`${r.text}`")
                            else -> sb.append(r.text)
                        }
                    }
                    sb.append("\n\n")
                }
                is DocxBlock.Table -> {
                    b.rows.forEachIndexed { idx, row ->
                        sb.append("| ").append(row.joinToString(" | ")).append(" |\n")
                        if (idx == 0) {
                            sb.append("| ").append(row.joinToString(" | ") { "---" }).append(" |\n")
                        }
                    }
                    sb.append("\n")
                }
                is DocxBlock.EmbeddedImage -> sb.append("![Embedded Image]()\n\n")
                DocxBlock.PageBreak -> sb.append("\n---\n\n")
            }
        }
        return sb.toString().trim()
    }

    private fun blocksToHtml(blocks: List<DocxBlock>, title: String): String {
        val body = StringBuilder()
        for (b in blocks) {
            when (b) {
                is DocxBlock.Heading -> body.append("<h${b.level}>${OoxmlBuilders.escapeXml(b.text)}</h${b.level}>\n")
                is DocxBlock.Paragraph -> {
                    val tag = if (b.isBullet) "li" else "p"
                    body.append("<$tag>")
                    b.runs.forEach { r ->
                        var content = OoxmlBuilders.escapeXml(r.text)
                        if (r.bold) content = "<strong>$content</strong>"
                        if (r.italic) content = "<em>$content</em>"
                        if (r.isCode) content = "<code>$content</code>"
                        body.append(content)
                    }
                    body.append("</$tag>\n")
                }
                is DocxBlock.Table -> {
                    body.append("<table>\n")
                    b.rows.forEachIndexed { idx, row ->
                        body.append("<tr>")
                        val cellTag = if (idx == 0) "th" else "td"
                        row.forEach { c -> body.append("<$cellTag>${OoxmlBuilders.escapeXml(c)}</$cellTag>") }
                        body.append("</tr>\n")
                    }
                    body.append("</table>\n")
                }
                is DocxBlock.EmbeddedImage -> body.append("<p><em>[Embedded image]</em></p>\n")
                DocxBlock.PageBreak -> body.append("<hr/>\n")
            }
        }
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0"/>
<title>${OoxmlBuilders.escapeXml(title)}</title>
<style>
  body { font-family: system-ui, sans-serif; max-width: 820px; margin: 32px auto; padding: 0 20px; color: #1d192b; line-height: 1.6; }
  h1, h2 { color: #5b34b8; }
  table { border-collapse: collapse; width: 100%; margin: 16px 0; }
  th, td { border: 1px solid #d6ccf0; padding: 8px 12px; text-align: left; }
  th { background: #ede7ff; }
  code { background: #f3eefd; padding: 2px 6px; border-radius: 4px; }
</style>
</head>
<body>
$body
</body>
</html>"""
    }

    // --- Structured Data Helpers ---
    private fun parseCsvRows(csv: String, delimiter: Char = ','): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (line in csv.lines()) {
            if (line.isBlank()) continue
            val row = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == delimiter && !inQuotes -> {
                        row.add(current.toString().trim())
                        current.clear()
                    }
                    else -> current.append(ch)
                }
                i++
            }
            row.add(current.toString().trim())
            rows.add(row)
        }
        return rows
    }

    private fun rowsToCsv(rows: List<List<String>>): String {
        return rows.joinToString("\n") { row ->
            row.joinToString(",") { cell ->
                if (cell.contains(',') || cell.contains('"') || cell.contains('\n')) {
                    "\"${cell.replace("\"", "\"\"")}\""
                } else cell
            }
        }
    }

    private fun rowsToJson(rows: List<List<String>>): String {
        if (rows.isEmpty()) return "[]"
        val headers = rows.first()
        val array = JSONArray()
        for (r in 1 until rows.size) {
            val obj = JSONObject()
            headers.forEachIndexed { idx, h ->
                obj.put(h.ifBlank { "col_$idx" }, rows[r].getOrElse(idx) { "" })
            }
            array.put(obj)
        }
        if (rows.size == 1) {
            headers.forEach { array.put(it) }
        }
        return array.toString(2)
    }

    private fun jsonToRows(jsonStr: String): List<List<String>> {
        val trimmed = jsonStr.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            if (arr.length() == 0) return emptyList()
            val firstObj = arr.optJSONObject(0) ?: return listOf(listOf("value")) + (0 until arr.length()).map { listOf(arr.optString(it)) }
            val headers = firstObj.keys().asSequence().toList()
            val rows = mutableListOf(headers)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                rows.add(headers.map { obj.optString(it, "") })
            }
            return rows
        } else {
            val obj = JSONObject(trimmed)
            val rows = mutableListOf(listOf("Key", "Value"))
            obj.keys().forEach { k -> rows.add(listOf(k, obj.optString(k, ""))) }
            return rows
        }
    }

    private fun prettyJson(raw: String): String {
        return runCatching {
            val t = raw.trim()
            if (t.startsWith("[")) JSONArray(t).toString(2) else JSONObject(t).toString(2)
        }.getOrDefault(raw)
    }

    private fun rowsToXml(rows: List<List<String>>): String {
        val headers = rows.firstOrNull() ?: emptyList()
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<records>\n")
        for (i in 1 until rows.size) {
            sb.append("  <record>\n")
            rows[i].forEachIndexed { cIdx, v ->
                val tag = headers.getOrElse(cIdx) { "field_$cIdx" }
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .ifBlank { "field_$cIdx" }
                sb.append("    <$tag>${OoxmlBuilders.escapeXml(v)}</$tag>\n")
            }
            sb.append("  </record>\n")
        }
        sb.append("</records>")
        return sb.toString()
    }

    private fun jsonToXml(raw: String): String {
        val t = raw.trim()
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<root>\n")
        if (t.startsWith("[")) {
            val arr = JSONArray(t)
            for (i in 0 until arr.length()) {
                sb.append("  <item>\n")
                val obj = arr.optJSONObject(i)
                if (obj != null) {
                    obj.keys().forEach { k ->
                        val tag = k.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "key" }
                        sb.append("    <$tag>${OoxmlBuilders.escapeXml(obj.optString(k))}</$tag>\n")
                    }
                } else {
                    sb.append("    ${OoxmlBuilders.escapeXml(arr.optString(i))}\n")
                }
                sb.append("  </item>\n")
            }
        } else {
            val obj = JSONObject(t)
            obj.keys().forEach { k ->
                val tag = k.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "key" }
                sb.append("  <$tag>${OoxmlBuilders.escapeXml(obj.optString(k))}</$tag>\n")
            }
        }
        sb.append("</root>")
        return sb.toString()
    }

    private fun xmlToJson(xmlStr: String): String {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(xmlStr.toByteArray(Charsets.UTF_8)))
        val root = doc.documentElement
        val items = JSONArray()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            val obj = JSONObject()
            val fields = el.childNodes
            var hasNested = false
            for (j in 0 until fields.length) {
                val f = fields.item(j)
                if (f.nodeType == Node.ELEMENT_NODE) {
                    hasNested = true
                    obj.put((f as Element).tagName, f.textContent?.trim() ?: "")
                }
            }
            if (hasNested) {
                items.put(obj)
            } else {
                items.put(JSONObject().put(el.tagName, el.textContent?.trim() ?: ""))
            }
        }
        return items.toString(2)
    }

    private fun rasterizeSimpleSvg(svgSource: String): Bitmap {
        val bmp = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6535CA")
            style = Paint.Style.FILL
            textSize = 38f
        }
        val rectRegex = Regex("<rect[^>]*width=\"(\\d+)\"[^>]*height=\"(\\d+)\"")
        val circleRegex = Regex("<circle[^>]*cx=\"(\\d+)\"[^>]*cy=\"(\\d+)\"[^>]*r=\"(\\d+)\"")
        var drew = false
        circleRegex.findAll(svgSource).forEach { m ->
            val cx = m.groupValues[1].toFloatOrNull() ?: 512f
            val cy = m.groupValues[2].toFloatOrNull() ?: 512f
            val r = m.groupValues[3].toFloatOrNull() ?: 120f
            canvas.drawCircle(cx.coerceIn(40f, 960f), cy.coerceIn(40f, 960f), r.coerceIn(20f, 440f), paint)
            drew = true
        }
        rectRegex.findAll(svgSource).forEach { m ->
            val w = m.groupValues[1].toFloatOrNull() ?: 400f
            val h = m.groupValues[2].toFloatOrNull() ?: 400f
            canvas.drawRect(80f, 80f, (80f + w).coerceAtMost(960f), (80f + h).coerceAtMost(960f), paint)
            drew = true
        }
        if (!drew) {
            canvas.drawText("SVG Vector Export", 120f, 512f, paint)
        }
        return bmp
    }
}
