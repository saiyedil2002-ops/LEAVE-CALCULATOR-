package com.example.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.R
import com.example.domain.LeaveCalculationResult
import com.example.domain.LeaveDate
import com.example.domain.LedgerDayCategory
import java.io.FileOutputStream
import java.io.OutputStream

object LeavePdfGenerator {
    private const val PAGE_WIDTH = 595  // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f

    private val NAVY = Color.parseColor("#0B1F3A")
    private val GOLD = Color.parseColor("#D4AF37")
    private val RED = Color.parseColor("#B91C1C")
    private val GREEN = Color.parseColor("#15803D")
    private val CREAM = Color.parseColor("#FAF4E4")
    private val TEXT_DARK = Color.parseColor("#0B1F3A")
    private val TEXT_MUTED = Color.parseColor("#475569")
    private val ROW_ALT = Color.parseColor("#F5EFE0")
    private val BORDER = Color.parseColor("#D6CCA8")

    fun writePdf(
        context: Context,
        result: LeaveCalculationResult,
        officialNote: String,
        outputStream: OutputStream
    ) {
        val document = PdfDocument()
        val logoBitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_bsf_crest)
        }.getOrNull()

        try {
            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawHeader(canvas, logoBitmap, result)

            y = drawSummaryGrid(canvas, y, result)
            val expResult = drawExplanationsPaginated(
                document = document,
                initialPage = page,
                initialCanvas = canvas,
                initialPageNum = pageNumber,
                startY = y,
                r = result,
                officialNote = officialNote
            )
            page = expResult.page
            canvas = expResult.canvas
            pageNumber = expResult.pageNumber
            y = expResult.y

            // Ledger Section Header
            if (y + 60f > PAGE_HEIGHT - 44f) {
                drawFooter(canvas, pageNumber, officialNote)
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = drawMiniHeader(canvas)
            }
            y = drawLedgerHeader(canvas, y)

            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 7.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 7.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            val colX = floatArrayOf(MARGIN, 92f, 126f, 198f, 360f, 476f, PAGE_WIDTH - MARGIN)
            val rowHeight = 19f

            result.ledger.forEachIndexed { idx, row ->
                if (y + rowHeight > PAGE_HEIGHT - 46f) {
                    drawFooter(canvas, pageNumber, officialNote)
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = drawMiniHeader(canvas)
                    y = drawLedgerHeader(canvas, y)
                }

                rowPaint.color = when (row.category) {
                    LedgerDayCategory.DEPARTURE, LedgerDayCategory.JOINING -> CREAM
                    LedgerDayCategory.GH_EXCLUDED -> Color.parseColor("#FEE2E2")
                    LedgerDayCategory.RH_USED -> Color.parseColor("#DCFCE7")
                    LedgerDayCategory.SUNDAY_EXCLUDED -> Color.parseColor("#FFF1F2")
                    else -> if (idx % 2 == 0) Color.WHITE else ROW_ALT
                }
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, rowPaint)

                val borderPaint = Paint().apply {
                    color = BORDER
                    style = Paint.Style.STROKE
                    strokeWidth = 0.5f
                }
                canvas.drawLine(MARGIN, y + rowHeight, PAGE_WIDTH - MARGIN, y + rowHeight, borderPaint)

                val textY = y + 12.8f
                textPaint.color = TEXT_DARK
                canvas.drawText(row.date.toDisplayString(), colX[0] + 4f, textY, boldPaint.apply { color = TEXT_DARK })
                canvas.drawText(row.dayShort, colX[1] + 4f, textY, textPaint)

                boldPaint.color = when {
                    row.holidayTypeLabel.contains("GH") -> RED
                    row.holidayTypeLabel.contains("RH") -> GREEN
                    else -> TEXT_MUTED
                }
                canvas.drawText(row.holidayTypeLabel, colX[2] + 4f, textY, boldPaint)

                val statusTrimmed = ellipsizeToWidth(row.status, textPaint, colX[4] - colX[3] - 8f)
                textPaint.color = TEXT_DARK
                canvas.drawText(statusTrimmed, colX[3] + 4f, textY, textPaint)

                boldPaint.color = if (row.leaveDeduction > 0) RED else GREEN
                canvas.drawText(
                    if (row.leaveDeduction > 0) "-${row.leaveDeduction}" else "0",
                    colX[4] + 24f,
                    textY,
                    boldPaint
                )

                textPaint.color = TEXT_DARK
                canvas.drawText("${row.runningBalance} left", colX[5] + 10f, textY, textPaint)

                y += rowHeight
            }

            drawFooter(canvas, pageNumber, officialNote)
            document.finishPage(page)
            document.writeTo(outputStream)
        } finally {
            logoBitmap?.recycle()
            document.close()
        }
    }

    fun printReport(
        context: Context,
        result: LeaveCalculationResult,
        officialNote: String
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "BSF_Leave_${result.leaveType.code}_${result.departureDate.toIsoString()}"

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        writePdf(context, result, officialNote, out)
                    }
                }.onSuccess {
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback.onWriteFailed(err.message ?: "Failed to render PDF report.")
                }
            }
        }

        printManager.print(
            jobName,
            adapter,
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
        )
    }

    private fun drawHeader(canvas: Canvas, logo: Bitmap?, result: LeaveCalculationResult): Float {
        val headerPaint = Paint().apply { color = NAVY }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, headerPaint)
        val goldBarPaint = Paint().apply { color = GOLD }
        canvas.drawRect(0f, 96f, PAGE_WIDTH.toFloat(), 100f, goldBarPaint)

        if (logo != null) {
            val dest = Rect(MARGIN.toInt(), 14, (MARGIN + 68).toInt(), 82)
            canvas.drawBitmap(logo, null, dest, null)
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("BSF LEAVE CALCULATOR APP", MARGIN + 82f, 40f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            "OFFICIAL ${result.leaveType.title.uppercase()} (${result.mode.label.uppercase()}) REPORT",
            MARGIN + 82f,
            58f,
            subPaint
        )

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CREAM
            textSize = 8.5f
        }
        canvas.drawText(
            "Generated: ${LeaveDate.today().toDisplayString()}   |   Created by CT/GD SAIYEDIL MOLLA",
            MARGIN + 82f,
            75f,
            metaPaint
        )
        return 116f
    }

    private fun drawMiniHeader(canvas: Canvas): Float {
        val paint = Paint().apply { color = NAVY }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 32f, paint)
        val goldPaint = Paint().apply { color = GOLD }
        canvas.drawRect(0f, 32f, PAGE_WIDTH.toFloat(), 35f, goldPaint)
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("BSF LEAVE CALCULATOR APP — Day-by-Day Ledger (Continued)", MARGIN, 20f, txt)
        return 48f
    }

    private fun drawSummaryGrid(canvas: Canvas, startY: Float, r: LeaveCalculationResult): Float {
        val labels = listOf(
            "Leave Type" to "${r.leaveType.code} (${r.mode.label})",
            "Departure Date" to r.departureDate.toDisplayString(),
            "Effective Start" to r.effectiveStartDate.toDisplayString(),
            "Leave End Date" to r.leaveEndDate.toDisplayString(),
            "Final Joining" to r.joiningDate.toDisplayString(),
            "Requested Days" to "${r.requestedDays} day(s)",
            "Actual Deducted" to "${r.actualDeductedDays} day(s)",
            "Total Calendar" to "${r.totalCalendarDays} day(s)",
            "Sundays in Leave" to "${r.sundayCount}",
            "GH in Leave" to "${r.ghCount}",
            "RH Used" to "${r.rhUsed} (prev: ${r.previouslyUsedRh})",
            "RH Remaining" to "${r.rhRemaining} / ${r.rhQuota}"
        )

        val cellW = (PAGE_WIDTH - MARGIN * 2f) / 3f
        val cellH = 38f
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        var y = startY
        for (rowIdx in 0 until 4) {
            for (colIdx in 0 until 3) {
                val (k, v) = labels[rowIdx * 3 + colIdx]
                val left = MARGIN + colIdx * cellW
                val rect = RectF(left, y, left + cellW, y + cellH)
                fillPaint.color = if (k == "Final Joining" || k == "Actual Deducted") CREAM else Color.WHITE
                canvas.drawRect(rect, fillPaint)
                canvas.drawRect(rect, strokePaint)
                canvas.drawText(k.uppercase(), left + 8f, y + 14f, keyPaint)
                valPaint.color = when (k) {
                    "GH in Leave" -> RED
                    "RH Used", "RH Remaining" -> GREEN
                    "Final Joining" -> NAVY
                    else -> TEXT_DARK
                }
                canvas.drawText(v, left + 8f, y + 29f, valPaint)
            }
            y += cellH
        }
        return y + 14f
    }

    private data class PageCursor(
        val page: PdfDocument.Page,
        val canvas: Canvas,
        val pageNumber: Int,
        val y: Float
    )

    private fun drawExplanationsPaginated(
        document: PdfDocument,
        initialPage: PdfDocument.Page,
        initialCanvas: Canvas,
        initialPageNum: Int,
        startY: Float,
        r: LeaveCalculationResult,
        officialNote: String
    ): PageCursor {
        var page = initialPage
        var canvas = initialCanvas
        var pageNum = initialPageNum
        var y = startY

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_DARK
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        if (y + 28f > PAGE_HEIGHT - 44f) {
            drawFooter(canvas, pageNum, officialNote)
            document.finishPage(page)
            pageNum++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = drawMiniHeader(canvas)
        }

        canvas.drawText("CALCULATION EXPLANATION", MARGIN, y, headerPaint)
        y += 12f
        for (exp in r.explanations) {
            val wrapped = wrapText("• $exp", linePaint, PAGE_WIDTH - MARGIN * 2f)
            for (ln in wrapped) {
                if (y + 11f > PAGE_HEIGHT - 44f) {
                    drawFooter(canvas, pageNum, officialNote)
                    document.finishPage(page)
                    pageNum++
                    page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = drawMiniHeader(canvas)
                }
                canvas.drawText(ln, MARGIN, y, linePaint)
                y += 10.5f
            }
        }
        return PageCursor(page, canvas, pageNum, y + 10f)
    }

    private fun drawLedgerHeader(canvas: Canvas, startY: Float): Float {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("DAY-BY-DAY LEAVE LEDGER", MARGIN, startY, labelPaint)

        val barY = startY + 7f
        val bgPaint = Paint().apply { color = NAVY }
        canvas.drawRect(MARGIN, barY, PAGE_WIDTH - MARGIN, barY + 20f, bgPaint)

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val textY = barY + 13f
        canvas.drawText("DATE", MARGIN + 4f, textY, headPaint)
        canvas.drawText("DAY", 96f, textY, headPaint)
        canvas.drawText("HOLIDAY", 130f, textY, headPaint)
        canvas.drawText("STATUS", 202f, textY, headPaint)
        canvas.drawText("DEDUCTION", 364f, textY, headPaint)
        canvas.drawText("BALANCE", 486f, textY, headPaint)
        return barY + 20f
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, officialNote: String) {
        val linePaint = Paint().apply {
            color = GOLD
            strokeWidth = 0.8f
        }
        canvas.drawLine(MARGIN, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 34f, linePaint)
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 6.8f
        }
        val trimmedNote = officialNote.take(92)
        canvas.drawText(trimmedNote, MARGIN, PAGE_HEIGHT - 22f, notePaint)
        val rightPaint = Paint(notePaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(
            "Page $pageNum  •  Created by CT/GD SAIYEDIL MOLLA",
            PAGE_WIDTH - MARGIN,
            PAGE_HEIGHT - 12f,
            rightPaint
        )
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end == 0) ellipsis else text.substring(0, end) + ellipsis
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }
}
