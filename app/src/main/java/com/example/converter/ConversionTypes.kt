package com.example.converter

import java.util.Locale

enum class ConversionFormat(
    val ext: String,
    val label: String,
    val group: String
) {
    PDF("pdf", "PDF Document", "Documents"),
    DOCX("docx", "Word Document (.docx)", "Documents"),
    TXT("txt", "Plain Text (.txt)", "Documents"),
    MD("md", "Markdown (.md)", "Documents"),
    HTML("html", "Web Page (.html)", "Documents"),
    CSV("csv", "CSV Spreadsheet (.csv)", "Data & Sheets"),
    XLSX("xlsx", "Excel Workbook (.xlsx)", "Data & Sheets"),
    JSON("json", "JSON Data (.json)", "Data & Sheets"),
    XML("xml", "XML Data (.xml)", "Data & Sheets"),
    PNG("png", "PNG Image (.png)", "Images"),
    JPG("jpg", "JPEG Image (.jpg)", "Images"),
    WEBP("webp", "WebP Image (.webp)", "Images"),
    BASE64("b64.txt", "Base64 Text (.txt)", "Utilities"),
    ZIP("zip", "ZIP Archive (.zip)", "Archives"),
    UNZIP("folder", "Extract ZIP Contents", "Archives"),
    M4A("m4a", "M4A Audio Track (.m4a)", "Media")
}

enum class PdfToDocxMode(val label: String, val description: String) {
    SMART_HYBRID("Smart Hybrid", "Extracts editable text & embeds page visuals for scanned/complex pages"),
    TEXT_ONLY("Editable Text", "Clean editable Word paragraphs only"),
    HIGH_FIDELITY_PAGES("Visual Pages", "Preserves exact page layout as high-res Word pages")
}

data class ConversionOption(
    val target: ConversionFormat,
    val title: String,
    val subtitle: String
)

object ConversionCatalog {

    fun availableTargetsFor(extension: String): List<ConversionOption> {
        val ext = extension.lowercase(Locale.ROOT)
        return when (ext) {
            "pdf" -> listOf(
                ConversionOption(ConversionFormat.DOCX, "PDF → DOCX", "Editable Word document"),
                ConversionOption(ConversionFormat.TXT, "PDF → TXT", "Extract plain text"),
                ConversionOption(ConversionFormat.HTML, "PDF → HTML", "Structured web page"),
                ConversionOption(ConversionFormat.PNG, "PDF → PNG Images", "Render every page as PNG"),
                ConversionOption(ConversionFormat.JPG, "PDF → JPG Images", "Render every page as JPEG"),
                ConversionOption(ConversionFormat.ZIP, "PDF → ZIP", "Compress into ZIP archive")
            )
            "docx" -> listOf(
                ConversionOption(ConversionFormat.PDF, "DOCX → PDF", "Paginated printable PDF"),
                ConversionOption(ConversionFormat.TXT, "DOCX → TXT", "Strip formatting to text"),
                ConversionOption(ConversionFormat.MD, "DOCX → Markdown", "Clean .md headings & lists"),
                ConversionOption(ConversionFormat.HTML, "DOCX → HTML", "Styled HTML document"),
                ConversionOption(ConversionFormat.ZIP, "DOCX → ZIP", "Compress into ZIP archive")
            )
            "txt", "log" -> listOf(
                ConversionOption(ConversionFormat.PDF, "TXT → PDF", "Paginated PDF document"),
                ConversionOption(ConversionFormat.DOCX, "TXT → DOCX", "Word document"),
                ConversionOption(ConversionFormat.MD, "TXT → Markdown", "Convert to .md"),
                ConversionOption(ConversionFormat.HTML, "TXT → HTML", "Clean web page"),
                ConversionOption(ConversionFormat.ZIP, "TXT → ZIP", "Compress into ZIP archive")
            )
            "md", "markdown" -> listOf(
                ConversionOption(ConversionFormat.PDF, "Markdown → PDF", "Formatted PDF document"),
                ConversionOption(ConversionFormat.DOCX, "Markdown → DOCX", "Styled Word document"),
                ConversionOption(ConversionFormat.HTML, "Markdown → HTML", "Rendered HTML page"),
                ConversionOption(ConversionFormat.TXT, "Markdown → TXT", "Plain text"),
                ConversionOption(ConversionFormat.ZIP, "Markdown → ZIP", "Compress into ZIP")
            )
            "html", "htm" -> listOf(
                ConversionOption(ConversionFormat.PDF, "HTML → PDF", "Printable PDF"),
                ConversionOption(ConversionFormat.DOCX, "HTML → DOCX", "Word document"),
                ConversionOption(ConversionFormat.TXT, "HTML → TXT", "Extract readable text"),
                ConversionOption(ConversionFormat.MD, "HTML → Markdown", "Convert markup to .md"),
                ConversionOption(ConversionFormat.ZIP, "HTML → ZIP", "Compress into ZIP")
            )
            "rtf" -> listOf(
                ConversionOption(ConversionFormat.TXT, "RTF → TXT", "Extract plain text"),
                ConversionOption(ConversionFormat.PDF, "RTF → PDF", "Paginated PDF document"),
                ConversionOption(ConversionFormat.DOCX, "RTF → DOCX", "Word document"),
                ConversionOption(ConversionFormat.HTML, "RTF → HTML", "Web page")
            )
            "csv", "tsv" -> listOf(
                ConversionOption(ConversionFormat.XLSX, "CSV → XLSX", "Excel workbook (.xlsx)"),
                ConversionOption(ConversionFormat.JSON, "CSV → JSON", "Structured JSON array"),
                ConversionOption(ConversionFormat.XML, "CSV → XML", "Structured XML rows"),
                ConversionOption(ConversionFormat.HTML, "CSV → HTML Table", "Styled HTML table"),
                ConversionOption(ConversionFormat.PDF, "CSV → PDF", "Tabular PDF report"),
                ConversionOption(ConversionFormat.DOCX, "CSV → DOCX", "Word document with table")
            )
            "xlsx" -> listOf(
                ConversionOption(ConversionFormat.CSV, "XLSX → CSV", "Comma-separated values"),
                ConversionOption(ConversionFormat.JSON, "XLSX → JSON", "Structured JSON records"),
                ConversionOption(ConversionFormat.HTML, "XLSX → HTML", "Styled HTML table"),
                ConversionOption(ConversionFormat.PDF, "XLSX → PDF", "Printable PDF report"),
                ConversionOption(ConversionFormat.TXT, "XLSX → TXT", "Tab-delimited text")
            )
            "json" -> listOf(
                ConversionOption(ConversionFormat.XML, "JSON → XML", "Convert JSON to XML tree"),
                ConversionOption(ConversionFormat.CSV, "JSON → CSV", "Flatten JSON array to CSV"),
                ConversionOption(ConversionFormat.XLSX, "JSON → XLSX", "Excel workbook"),
                ConversionOption(ConversionFormat.PDF, "JSON → PDF", "Formatted PDF document"),
                ConversionOption(ConversionFormat.TXT, "JSON → TXT", "Pretty-printed text"),
                ConversionOption(ConversionFormat.HTML, "JSON → HTML", "Styled code view")
            )
            "xml" -> listOf(
                ConversionOption(ConversionFormat.JSON, "XML → JSON", "Convert XML tree to JSON"),
                ConversionOption(ConversionFormat.TXT, "XML → TXT", "Formatted text"),
                ConversionOption(ConversionFormat.PDF, "XML → PDF", "Printable PDF"),
                ConversionOption(ConversionFormat.HTML, "XML → HTML", "Styled web view")
            )
            "png", "jpg", "jpeg", "webp", "bmp", "gif" -> listOf(
                ConversionOption(ConversionFormat.PNG, "Image → PNG", "Lossless PNG format"),
                ConversionOption(ConversionFormat.JPG, "Image → JPG", "Compact JPEG format"),
                ConversionOption(ConversionFormat.WEBP, "Image → WEBP", "Modern WebP compression"),
                ConversionOption(ConversionFormat.PDF, "Image → PDF", "Create PDF from image"),
                ConversionOption(ConversionFormat.DOCX, "Image → DOCX", "Embed into Word doc"),
                ConversionOption(ConversionFormat.BASE64, "Image → Base64", "Encode as Base64 text"),
                ConversionOption(ConversionFormat.ZIP, "Image → ZIP", "Compress into ZIP")
            )
            "svg" -> listOf(
                ConversionOption(ConversionFormat.PNG, "SVG → PNG", "Rasterize vector paths"),
                ConversionOption(ConversionFormat.JPG, "SVG → JPG", "Rasterize to JPEG"),
                ConversionOption(ConversionFormat.PDF, "SVG → PDF", "Export vector as PDF"),
                ConversionOption(ConversionFormat.TXT, "SVG → TXT", "Inspect SVG XML source")
            )
            "mp4", "mkv", "mov", "webm", "3gp" -> listOf(
                ConversionOption(ConversionFormat.M4A, "Video → M4A Audio", "Extract audio track"),
                ConversionOption(ConversionFormat.ZIP, "Video → ZIP", "Compress into ZIP archive")
            )
            "mp3", "wav", "aac", "ogg", "flac", "m4a" -> listOf(
                ConversionOption(ConversionFormat.M4A, "Audio → M4A", "Mux/convert to .m4a"),
                ConversionOption(ConversionFormat.ZIP, "Audio → ZIP", "Compress into ZIP archive")
            )
            "zip" -> listOf(
                ConversionOption(ConversionFormat.UNZIP, "Extract ZIP", "Unpack files into VioletVault"),
                ConversionOption(ConversionFormat.TXT, "ZIP → File List", "Inspect archive contents")
            )
            else -> listOf(
                ConversionOption(ConversionFormat.ZIP, "Compress → ZIP", "Create ZIP archive"),
                ConversionOption(ConversionFormat.BASE64, "Encode → Base64", "Base64 text representation"),
                ConversionOption(ConversionFormat.TXT, "Inspect → TXT", "Export readable text dump")
            )
        }
    }
}
