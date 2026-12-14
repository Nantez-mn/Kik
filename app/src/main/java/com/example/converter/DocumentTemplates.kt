package com.example.converter

import java.util.Locale

data class WpsTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val formatTag: String,
    val accentArgb: Long,
    val defaultFileName: String
)

object DocumentTemplates {

    val allTemplates: List<WpsTemplate> = listOf(
        WpsTemplate(
            id = "word_blank",
            title = "Blank Document",
            subtitle = "Clean Writer page",
            formatTag = "DOCX",
            accentArgb = 0xFF4F2B9E,
            defaultFileName = "Document.docx"
        ),
        WpsTemplate(
            id = "word_resume",
            title = "Modern Resume / CV",
            subtitle = "Skills, experience & education",
            formatTag = "DOCX",
            accentArgb = 0xFF5B35B5,
            defaultFileName = "My_Resume.docx"
        ),
        WpsTemplate(
            id = "word_invoice",
            title = "Business Invoice",
            subtitle = "Bill-to, itemized table & totals",
            formatTag = "DOCX",
            accentArgb = 0xFF7B1FA2,
            defaultFileName = "Invoice.docx"
        ),
        WpsTemplate(
            id = "word_meeting",
            title = "Meeting Minutes",
            subtitle = "Agenda, decisions & action items",
            formatTag = "DOCX",
            accentArgb = 0xFF3949AB,
            defaultFileName = "Meeting_Minutes.docx"
        ),
        WpsTemplate(
            id = "excel_budget",
            title = "Monthly Budget",
            subtitle = "Auto =SUM & remaining balance",
            formatTag = "XLSX",
            accentArgb = 0xFF2E7D32,
            defaultFileName = "Monthly_Budget.xlsx"
        ),
        WpsTemplate(
            id = "excel_tracker",
            title = "Sales & Expense Log",
            subtitle = "Formulas with =SUM & =AVERAGE",
            formatTag = "XLSX",
            accentArgb = 0xFF00796B,
            defaultFileName = "Expense_Log.xlsx"
        ),
        WpsTemplate(
            id = "pptx_pitch",
            title = "Project Pitch Deck",
            subtitle = "4-slide executive presentation",
            formatTag = "PPTX",
            accentArgb = 0xFFD84315,
            defaultFileName = "Pitch_Deck.pptx"
        ),
        WpsTemplate(
            id = "pdf_report",
            title = "Blank PDF Canvas",
            subtitle = "Draw ink, add notes & export PDF",
            formatTag = "PDF",
            accentArgb = 0xFFC62828,
            defaultFileName = "Document.pdf"
        )
    )

    fun wordBlocksForTemplate(templateId: String): List<EditableWordBlock> {
        return when (templateId) {
            "word_resume" -> listOf(
                EditableWordBlock.Heading(1L, 1, "ALEXANDER CHEN"),
                EditableWordBlock.Paragraph(2L, "Product Designer & Mobile Developer · alex@example.com · +1 (555) 234-8910", italic = true),
                EditableWordBlock.Heading(3L, 2, "Professional Summary"),
                EditableWordBlock.Paragraph(4L, "Results-driven specialist with 5+ years crafting intuitive Android apps, design systems, and automated workflows."),
                EditableWordBlock.Heading(5L, 2, "Experience"),
                EditableWordBlock.Paragraph(6L, "Senior Product Engineer · Nova Studio (2023 – Present)", bold = true),
                EditableWordBlock.Paragraph(7L, "Led mobile architecture and reduced conversion latency by 45%.", isBullet = true),
                EditableWordBlock.Paragraph(8L, "Delivered cross-team Material 3 UI component library.", isBullet = true),
                EditableWordBlock.Heading(9L, 2, "Education & Skills"),
                EditableWordBlock.Table(
                    10L,
                    listOf(
                        listOf("Category", "Highlights"),
                        listOf("Degree", "B.S. Computer Science"),
                        listOf("Core Skills", "Kotlin, Jetpack Compose, UI/UX, Product Strategy")
                    )
                )
            )
            "word_invoice" -> listOf(
                EditableWordBlock.Heading(1L, 1, "INVOICE #INV-2026-014"),
                EditableWordBlock.Paragraph(2L, "Issued by: Violet Studio LLC   |   Date: Dec 14, 2026", bold = true),
                EditableWordBlock.Paragraph(3L, "Bill To: Client Company Inc., 100 Market Street"),
                EditableWordBlock.Heading(4L, 2, "Line Items"),
                EditableWordBlock.Table(
                    5L,
                    listOf(
                        listOf("Service Description", "Qty", "Unit Price", "Total"),
                        listOf("UI/UX Design & Prototyping", "1", "$850.00", "$850.00"),
                        listOf("Android Feature Development", "12", "$100.00", "$1,200.00"),
                        listOf("Total Amount Due", "", "", "$2,050.00")
                    )
                ),
                EditableWordBlock.Paragraph(6L, "Payment Terms: Net 14 days via bank transfer. Thank you for your business!", italic = true)
            )
            "word_meeting" -> listOf(
                EditableWordBlock.Heading(1L, 1, "Weekly Sync — Meeting Minutes"),
                EditableWordBlock.Paragraph(2L, "Date: Dec 14, 2026  ·  Attendees: Product, Engineering, Design", italic = true),
                EditableWordBlock.Heading(3L, 2, "Key Decisions"),
                EditableWordBlock.Paragraph(4L, "Finalize Q1 product roadmap and release milestones.", isBullet = true),
                EditableWordBlock.Paragraph(5L, "Prioritize on-device document & media support.", isBullet = true),
                EditableWordBlock.Heading(6L, 2, "Action Items"),
                EditableWordBlock.Table(
                    7L,
                    listOf(
                        listOf("Owner", "Action Item", "Due Date"),
                        listOf("Jordan", "Complete UX review", "Friday"),
                        listOf("Sam", "Publish beta build", "Monday")
                    )
                )
            )
            else -> listOf(
                EditableWordBlock.Heading(1L, 1, "Untitled Document"),
                EditableWordBlock.Paragraph(2L, "Start typing your document here. Use the toolbar below to format headings, bold, italic, underline, lists, and tables.")
            )
        }
    }

    fun sheetRowsForTemplate(templateId: String): List<List<String>> {
        return when (templateId) {
            "excel_budget" -> listOf(
                listOf("Category", "Planned", "Actual", "Remaining"),
                listOf("Housing", "1400", "1400", "=B2-C2"),
                listOf("Groceries", "450", "390", "=B3-C3"),
                listOf("Utilities", "180", "165", "=B4-C4"),
                listOf("Transport", "200", "150", "=B5-C5"),
                listOf("TOTAL", "=SUM(B2:B5)", "=SUM(C2:C5)", "=SUM(D2:D5)")
            )
            "excel_tracker" -> listOf(
                listOf("Item", "Units", "Unit Price", "Revenue"),
                listOf("Starter Plan", "18", "19", "=B2*C2"),
                listOf("Pro Suite", "24", "49", "=B3*C3"),
                listOf("Team License", "6", "129", "=B4*C4"),
                listOf("Total / Avg", "=SUM(B2:B4)", "=AVERAGE(C2:C4)", "=SUM(D2:D4)")
            )
            else -> listOf(
                listOf("Column A", "Column B", "Column C", "Column D"),
                listOf("Item 1", "100", "25", "=B2+C2"),
                listOf("Item 2", "250", "50", "=B3+C3"),
                listOf("Total", "=SUM(B2:B3)", "=SUM(C2:C3)", "=SUM(D2:D3)")
            )
        }
    }

    fun slidesForTemplate(templateId: String): List<OoxmlBuilders.PptxSlide> {
        return when (templateId) {
            "pptx_pitch" -> listOf(
                OoxmlBuilders.PptxSlide(
                    title = "Project Vision 2026",
                    subtitle = "Executive Overview & Strategy",
                    bullets = listOf(
                        "Fast mobile-first productivity suite",
                        "Seamless offline editing and instant file conversion",
                        "Designed for teams on the move"
                    ),
                    accentHex = "6535CA"
                ),
                OoxmlBuilders.PptxSlide(
                    title = "Market Opportunity",
                    subtitle = "Why Now?",
                    bullets = listOf(
                        "78% of professionals review documents on mobile",
                        "Unified viewer, editor & media workflow eliminates app switching",
                        "Instant local indexing keeps sensitive files private"
                    ),
                    accentHex = "4F2B9E"
                ),
                OoxmlBuilders.PptxSlide(
                    title = "Key Milestones",
                    subtitle = "Q1 – Q3 Execution Roadmap",
                    bullets = listOf(
                        "Q1: Launch core Writer, Sheets & PDF Studio",
                        "Q2: Add multi-format batch conversion & templates",
                        "Q3: Team collaboration & cloud export presets"
                    ),
                    accentHex = "00695C"
                ),
                OoxmlBuilders.PptxSlide(
                    title = "Thank You",
                    subtitle = "Questions & Next Steps",
                    bullets = listOf(
                        "Contact: team@violetfiles.app",
                        "Export this deck anytime as PPTX or PDF"
                    ),
                    accentHex = "6535CA"
                )
            )
            else -> listOf(
                OoxmlBuilders.PptxSlide(
                    title = "Presentation Title",
                    subtitle = "Subtitle or presenter name",
                    bullets = listOf("Key point one", "Key point two", "Key point three"),
                    accentHex = "6535CA"
                ),
                OoxmlBuilders.PptxSlide(
                    title = "Details & Insights",
                    subtitle = "Supporting section",
                    bullets = listOf("Add your data highlights here", "Export as PPTX or PDF"),
                    accentHex = "4F2B9E"
                )
            )
        }
    }
}

object SpreadsheetFormulaEngine {

    fun evaluateDisplay(rawValue: String, rows: List<List<String>>, depth: Int = 0): String {
        val trimmed = rawValue.trim()
        if (!trimmed.startsWith("=") || depth > 5) return rawValue
        val expr = trimmed.drop(1).trim().uppercase(Locale.US)
        val numeric = evaluateNumeric(expr, rows, depth + 1) ?: return "#ERR"
        return if (numeric % 1.0 == 0.0) {
            numeric.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", numeric)
        }
    }

    private fun evaluateNumeric(expr: String, rows: List<List<String>>, depth: Int): Double? {
        if (depth > 6) return null
        val funcMatch = Regex("^(SUM|AVERAGE|AVG|COUNT|MIN|MAX)\\(([^)]+)\\)$").matchEntire(expr)
        if (funcMatch != null) {
            val fn = funcMatch.groupValues[1]
            val arg = funcMatch.groupValues[2].trim()
            val values = resolveRangeValues(arg, rows, depth)
            if (fn == "COUNT") return values.size.toDouble()
            if (values.isEmpty()) return 0.0
            return when (fn) {
                "SUM" -> values.sum()
                "AVERAGE", "AVG" -> values.average()
                "MIN" -> values.minOrNull() ?: 0.0
                "MAX" -> values.maxOrNull() ?: 0.0
                else -> null
            }
        }

        // Binary arithmetic (+, -, *, /) on cell refs or numbers
        for (op in listOf('+', '-', '*', '/')) {
            val idx = expr.indexOf(op)
            if (idx > 0 && idx < expr.lastIndex) {
                val left = resolveSingleToken(expr.substring(0, idx).trim(), rows, depth) ?: continue
                val right = resolveSingleToken(expr.substring(idx + 1).trim(), rows, depth) ?: continue
                return when (op) {
                    '+' -> left + right
                    '-' -> left - right
                    '*' -> left * right
                    '/' -> if (right == 0.0) null else left / right
                    else -> null
                }
            }
        }
        return resolveSingleToken(expr, rows, depth)
    }

    private fun resolveRangeValues(arg: String, rows: List<List<String>>, depth: Int): List<Double> {
        val out = mutableListOf<Double>()
        arg.split(',').map { it.trim() }.forEach { part ->
            if (part.contains(':')) {
                val bounds = part.split(':')
                if (bounds.size == 2) {
                    val start = parseCellRef(bounds[0].trim())
                    val end = parseCellRef(bounds[1].trim())
                    if (start != null && end != null) {
                        val rMin = minOf(start.first, end.first)
                        val rMax = maxOf(start.first, end.first)
                        val cMin = minOf(start.second, end.second)
                        val cMax = maxOf(start.second, end.second)
                        for (r in rMin..rMax) {
                            for (c in cMin..cMax) {
                                cellNumeric(r, c, rows, depth)?.let { out.add(it) }
                            }
                        }
                    }
                }
            } else {
                resolveSingleToken(part, rows, depth)?.let { out.add(it) }
            }
        }
        return out
    }

    private fun resolveSingleToken(token: String, rows: List<List<String>>, depth: Int): Double? {
        token.toDoubleOrNull()?.let { return it }
        val ref = parseCellRef(token) ?: return null
        return cellNumeric(ref.first, ref.second, rows, depth) ?: 0.0
    }

    private fun cellNumeric(row: Int, col: Int, rows: List<List<String>>, depth: Int): Double? {
        val raw = rows.getOrNull(row)?.getOrNull(col)?.trim() ?: return null
        if (raw.startsWith("=")) {
            return evaluateNumeric(raw.drop(1).trim().uppercase(Locale.US), rows, depth + 1)
        }
        val cleaned = raw.replace("$", "").replace(",", "")
        return cleaned.toDoubleOrNull()
    }

    fun parseCellRef(ref: String): Pair<Int, Int>? {
        val m = Regex("^([A-Z]+)([0-9]+)$").matchEntire(ref.trim().uppercase(Locale.US)) ?: return null
        val letters = m.groupValues[1]
        val rowNum = m.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        val colIdx = col - 1
        if (rowNum < 0 || colIdx < 0) return null
        return rowNum to colIdx
    }
}
