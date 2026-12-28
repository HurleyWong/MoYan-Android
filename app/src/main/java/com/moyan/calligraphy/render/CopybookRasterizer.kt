package com.moyan.calligraphy.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.moyan.calligraphy.model.CopybookLayoutMode
import com.moyan.calligraphy.model.CopybookTemplate
import java.io.File
import kotlin.math.min

/**
 * Renders classical poetry & stele copybooks onto an alpha-mask Bitmap uploaded to GPU
 * as `uCopybookTex`. In `paper_composite_frag.glsl`, the copybook sits seamlessly BETWEEN
 * the Xuan paper fibers and the Beer–Lambert ink layer, supports real-time opacity &
 * 淡墨/朱红描红 recoloring, and can be hidden automatically during PNG export.
 */
object CopybookRasterizer {

    private val calligraphicTypeface: Typeface by lazy {
        val preferredFontPaths = listOf(
            "/system/fonts/NotoSerifCJK-Bold.ttc",
            "/system/fonts/NotoSerifCJK-Regular.ttc",
            "/system/fonts/Songti.ttf",
            "/system/fonts/SourceHanSerifCN-Bold.otf",
            "/system/fonts/OPPO-Sans-Medium.ttf"
        )
        for (path in preferredFontPaths) {
            val f = File(path)
            if (f.exists() && f.canRead()) {
                val tf = runCatching { Typeface.createFromFile(f) }.getOrNull()
                if (tf != null) return@lazy tf
            }
        }
        Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }

    fun renderTemplateMask(
        template: CopybookTemplate,
        width: Int,
        height: Int
    ): Bitmap {
        val safeW = width.coerceAtLeast(256)
        val safeH = height.coerceAtLeast(256)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = calligraphicTypeface
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
            isLinearText = true
        }

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = calligraphicTypeface
            color = Color.argb(180, 255, 255, 255)
            textAlign = Paint.Align.CENTER
        }

        val marginX = safeW * 0.055f
        val marginY = safeH * 0.075f
        val innerW = safeW - marginX * 2f
        val innerH = safeH - marginY * 2f

        when (template.layoutMode) {
            CopybookLayoutMode.HERO_SINGLE -> {
                val ch = template.lines.firstOrNull().orEmpty().ifEmpty { "永" }
                val textSize = min(innerW, innerH) * 0.72f
                paint.textSize = textSize
                drawCenteredText(canvas, ch, safeW * 0.50f, safeH * 0.50f, paint)

                // Delicate inscription along bottom margin
                if (template.inscription.isNotBlank()) {
                    subPaint.textSize = min(safeW, safeH) * 0.032f
                    drawCenteredText(canvas, template.inscription, safeW * 0.50f, safeH - marginY * 0.55f, subPaint)
                }
            }

            CopybookLayoutMode.PLAQUE_HORIZONTAL -> {
                val text = template.lines.joinToString("")
                val chars = text.map { it.toString() }
                if (chars.isNotEmpty()) {
                    val cellW = innerW / chars.size.toFloat()
                    val glyphSize = min(cellW * 0.76f, innerH * 0.62f)
                    paint.textSize = glyphSize
                    val cy = safeH * 0.50f
                    chars.forEachIndexed { idx, ch ->
                        val cx = marginX + cellW * (idx + 0.5f)
                        drawCenteredText(canvas, ch, cx, cy, paint)
                    }
                }
                if (template.inscription.isNotBlank()) {
                    subPaint.textSize = min(safeW, safeH) * 0.028f
                    drawCenteredText(canvas, template.inscription, safeW * 0.50f, safeH - marginY * 0.52f, subPaint)
                }
            }

            CopybookLayoutMode.GRID_ALIGNED -> {
                val rows = template.lines.size.coerceAtLeast(1)
                val cols = template.lines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
                val cellW = innerW / cols.toFloat()
                val cellH = innerH / rows.toFloat()
                paint.textSize = min(cellW, cellH) * 0.72f

                template.lines.forEachIndexed { r, line ->
                    line.forEachIndexed { c, ch ->
                        if (!ch.isWhitespace()) {
                            val cx = marginX + cellW * (c + 0.5f)
                            val cy = marginY + cellH * (r + 0.5f)
                            drawCenteredText(canvas, ch.toString(), cx, cy, paint)
                        }
                    }
                }
            }

            CopybookLayoutMode.VERTICAL_RTL -> {
                // Traditional vertical calligraphy scroll: columns ordered RIGHT to LEFT,
                // plus an authentic smaller left-side title/author colophon column (落款)!
                val cols = template.lines.size.coerceAtLeast(1)
                val maxCharsInCol = template.lines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
                val colophonReserveW = innerW * 0.14f
                val mainAreaW = innerW - colophonReserveW
                val colW = mainAreaW / cols.toFloat()
                val rowH = innerH / maxCharsInCol.toFloat()
                paint.textSize = min(colW * 0.74f, rowH * 0.78f)

                template.lines.forEachIndexed { colIdx, columnText ->
                    // Column 0 starts on the FAR RIGHT and steps leftward
                    val cx = safeW - marginX - colW * (colIdx + 0.5f)
                    val charCount = columnText.length
                    val colTopOffset = marginY + (innerH - charCount * rowH) * 0.18f
                    columnText.forEachIndexed { rowIdx, ch ->
                        if (!ch.isWhitespace()) {
                            val cy = colTopOffset + rowH * (rowIdx + 0.5f)
                            drawCenteredText(canvas, ch.toString(), cx, cy, paint)
                        }
                    }
                }

                // Vertical colophon inscription on far left (落款)
                if (template.inscription.isNotBlank()) {
                    val colophonX = marginX + colophonReserveW * 0.42f
                    val colophonChars = template.inscription.filterNot { it.isWhitespace() }
                    val cSize = min(colophonReserveW * 0.44f, (innerH * 0.55f) / colophonChars.length.coerceAtLeast(1))
                    subPaint.textSize = cSize.coerceIn(18f, 46f)
                    val startY = marginY + innerH * 0.34f
                    val stepY = subPaint.textSize * 1.18f
                    colophonChars.forEachIndexed { i, ch ->
                        drawCenteredText(canvas, ch.toString(), colophonX, startY + i * stepY, subPaint)
                    }
                }
            }
        }

        return bmp
    }

    private fun drawCenteredText(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        val baselineY = cy - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, cx, baselineY, paint)
    }
}
