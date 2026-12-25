package com.scriptpad.app.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScriptElementEntity
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * 100% offline Android PdfDocument renderer for industry-standard screenplay PDFs.
 */
object ScreenplayPdfExporter {

    fun exportToStream(
        screenplay: ScreenplayEntity,
        elements: List<ScriptElementEntity>,
        outputStream: OutputStream,
        includeTitlePage: Boolean = true
    ): Int {
        val paginated = ScreenplayPaginator.paginate(
            screenplay = screenplay,
            elements = elements,
            includeTitlePage = includeTitlePage
        )

        val pdfDocument = PdfDocument()
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = ScreenplayPaginator.FONT_SIZE_PT
            color = Color.BLACK
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = ScreenplayPaginator.FONT_SIZE_PT
            color = Color.BLACK
        }

        var physicalPageNumber = 1

        // 1. Optional Title Page (unnumbered)
        paginated.titlePage?.let { titleData ->
            val pageInfo = PdfDocument.PageInfo.Builder(
                ScreenplayPaginator.PAGE_WIDTH_PT,
                ScreenplayPaginator.PAGE_HEIGHT_PT,
                physicalPageNumber++
            ).create()
            val page = pdfDocument.startPage(pageInfo)
            drawTitlePage(page.canvas, titleData, regularPaint, boldPaint)
            pdfDocument.finishPage(page)
        }

        // 2. Script Pages
        paginated.pages.forEach { scriptPage ->
            val pageInfo = PdfDocument.PageInfo.Builder(
                ScreenplayPaginator.PAGE_WIDTH_PT,
                ScreenplayPaginator.PAGE_HEIGHT_PT,
                physicalPageNumber++
            ).create()
            val page = pdfDocument.startPage(pageInfo)
            drawScriptPage(page.canvas, scriptPage, regularPaint, boldPaint)
            pdfDocument.finishPage(page)
        }

        try {
            pdfDocument.writeTo(outputStream)
        } finally {
            pdfDocument.close()
        }

        return paginated.pages.size
    }

    /**
     * Generates a PDF in app cache and returns a FileProvider Uri ready for Android Share Sheet / PDF viewers.
     */
    fun exportToShareableUri(
        context: Context,
        screenplay: ScreenplayEntity,
        elements: List<ScriptElementEntity>,
        includeTitlePage: Boolean = true
    ): Pair<Uri, Int> {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = sanitizeFilename(screenplay.title.ifBlank { "Screenplay" })
        val outFile = File(exportDir, "$safeName.pdf")
        val pageCount = FileOutputStream(outFile).use { fos ->
            exportToStream(screenplay, elements, fos, includeTitlePage)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        return uri to pageCount
    }

    fun sanitizeFilename(raw: String): String {
        return raw.trim()
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "")
            .replace(Regex("\\s+"), "_")
            .take(60)
            .ifBlank { "Screenplay" }
    }

    private fun drawTitlePage(
        canvas: Canvas,
        data: ScreenplayPaginator.TitlePageData,
        regularPaint: Paint,
        boldPaint: Paint
    ) {
        val centerX = ScreenplayPaginator.PAGE_WIDTH_PT / 2f
        val lineHeight = ScreenplayPaginator.LINE_HEIGHT_PT

        // Title block ~38% down the page
        var y = 300f
        boldPaint.textAlign = Paint.Align.CENTER
        regularPaint.textAlign = Paint.Align.CENTER

        val titleLines = ScreenplayPaginator.wrapText(data.title, 48)
        for (line in titleLines) {
            canvas.drawText(line, centerX, y, boldPaint)
            y += lineHeight * 1.2f
        }

        if (data.author.isNotBlank()) {
            y += lineHeight * 2f
            canvas.drawText(data.credit, centerX, y, regularPaint)
            y += lineHeight * 2f
            canvas.drawText(data.author, centerX, y, regularPaint)
        }

        // Reset alignment to LEFT for bottom metadata
        regularPaint.textAlign = Paint.Align.LEFT
        boldPaint.textAlign = Paint.Align.LEFT

        // Contact info at bottom-left (1.5" from left)
        if (data.contactInfo.isNotBlank()) {
            val contactLines = data.contactInfo.split('\n').flatMap {
                ScreenplayPaginator.wrapText(it, 36)
            }
            var contactY = ScreenplayPaginator.PAGE_HEIGHT_PT - ScreenplayPaginator.MARGIN_BOTTOM_PT -
                ((contactLines.size - 1) * lineHeight)
            for (line in contactLines) {
                canvas.drawText(line, ScreenplayPaginator.LEFT_ACTION_X, contactY, regularPaint)
                contactY += lineHeight
            }
        }

        // Draft date at bottom-right (aligned to 7.5")
        if (data.draftDate.isNotBlank()) {
            regularPaint.textAlign = Paint.Align.RIGHT
            val draftY = ScreenplayPaginator.PAGE_HEIGHT_PT - ScreenplayPaginator.MARGIN_BOTTOM_PT
            canvas.drawText(data.draftDate, ScreenplayPaginator.RIGHT_EDGE_X, draftY, regularPaint)
            regularPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawScriptPage(
        canvas: Canvas,
        page: ScreenplayPaginator.ScriptPage,
        regularPaint: Paint,
        boldPaint: Paint
    ) {
        // Industry standard: omit page number on page 1; display "2.", "3.", ... top-right at 0.5"
        if (page.pageNumber > 1) {
            regularPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(
                "${page.pageNumber}.",
                ScreenplayPaginator.PAGE_NUMBER_RIGHT_X,
                ScreenplayPaginator.PAGE_NUMBER_Y,
                regularPaint
            )
            regularPaint.textAlign = Paint.Align.LEFT
        }

        for (line in page.lines) {
            val paint = if (line.isBold) boldPaint else regularPaint
            paint.textAlign = when (line.alignment) {
                ScreenplayPaginator.LineAlignment.LEFT -> Paint.Align.LEFT
                ScreenplayPaginator.LineAlignment.RIGHT -> Paint.Align.RIGHT
                ScreenplayPaginator.LineAlignment.CENTER -> Paint.Align.CENTER
            }
            // Baseline y: top margin + (lineIndex + 1) * lineHeight
            val baselineY = ScreenplayPaginator.MARGIN_TOP_PT +
                ((line.lineIndex + 1) * ScreenplayPaginator.LINE_HEIGHT_PT)
            canvas.drawText(line.text, line.xPt, baselineY, paint)
        }

        regularPaint.textAlign = Paint.Align.LEFT
        boldPaint.textAlign = Paint.Align.LEFT
    }
}
