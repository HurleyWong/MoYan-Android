package com.moyan.calligraphy.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.moyan.calligraphy.model.CalligraphyFontStyle
import com.moyan.calligraphy.model.CopybookLayoutMode
import com.moyan.calligraphy.model.CopybookTemplate
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders classical poetry & stele copybooks using genuine bundled Chinese brush calligraphy
 * TTF fonts inside `assets/fonts/` (SIL OFL 1.1) onto a GPU alpha-mask texture.
 *
 * Includes authentic calligraphic vertical scroll spacing (行气错落), right-to-left column
 * progression, colophon inscription (落款), and a delicate traditional square seal outline.
 */
object CopybookRasterizer {

    private val typefaceCache = ConcurrentHashMap<CalligraphyFontStyle, Typeface>()

    fun getTypeface(context: Context, style: CalligraphyFontStyle): Typeface {
        return typefaceCache.getOrPut(style) {
            runCatching { Typeface.createFromAsset(context.assets, style.assetPath) }
                .getOrElse { Typeface.create(Typeface.SERIF, Typeface.BOLD) }
        }
    }

    fun renderTemplateMask(
        context: Context,
        template: CopybookTemplate,
        fontStyle: CalligraphyFontStyle,
        width: Int,
        height: Int
    ): Bitmap {
        val safeW = width.coerceAtLeast(256)
        val safeH = height.coerceAtLeast(256)
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val brushTypeface = getTypeface(context, fontStyle)
        val colophonTypeface = getTypeface(context, CalligraphyFontStyle.LONG_CANG_XING)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brushTypeface
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
            isLinearText = true
        }

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = colophonTypeface
            color = Color.argb(190, 255, 255, 255)
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
        }

        val sealBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = min(safeW, safeH) * 0.0028f
        }

        val marginX = safeW * 0.055f
        val marginY = safeH * 0.075f
        val innerW = safeW - marginX * 2f
        val innerH = safeH - marginY * 2f

        when (template.layoutMode) {
            CopybookLayoutMode.HERO_SINGLE -> {
                val ch = template.lines.firstOrNull().orEmpty().ifEmpty { "永" }
                paint.textSize = min(innerW, innerH) * 0.78f
                drawCenteredText(canvas, ch, safeW * 0.50f, safeH * 0.49f, paint)

                if (template.inscription.isNotBlank()) {
                    subPaint.textSize = min(safeW, safeH) * 0.036f
                    drawCenteredText(canvas, template.inscription, safeW * 0.50f, safeH - marginY * 0.52f, subPaint)
                }
            }

            CopybookLayoutMode.PLAQUE_HORIZONTAL -> {
                val text = template.lines.joinToString("")
                val chars = text.map { it.toString() }
                if (chars.isNotEmpty()) {
                    val cellW = innerW / chars.size.toFloat()
                    val glyphSize = min(cellW * 0.82f, innerH * 0.66f)
                    paint.textSize = glyphSize
                    val cy = safeH * 0.49f
                    chars.forEachIndexed { idx, ch ->
                        val cx = marginX + cellW * (idx + 0.5f)
                        drawCenteredText(canvas, ch, cx, cy, paint)
                    }
                }
                if (template.inscription.isNotBlank()) {
                    subPaint.textSize = min(safeW, safeH) * 0.032f
                    drawCenteredText(canvas, template.inscription, safeW * 0.50f, safeH - marginY * 0.50f, subPaint)
                }
            }

            CopybookLayoutMode.GRID_ALIGNED -> {
                val rows = template.lines.size.coerceAtLeast(1)
                val cols = template.lines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
                val cellW = innerW / cols.toFloat()
                val cellH = innerH / rows.toFloat()
                paint.textSize = min(cellW, cellH) * 0.78f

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
                // Traditional vertical calligraphy scroll: right-to-left columns with organic brush rhythm (行气)
                val cols = template.lines.size.coerceAtLeast(1)
                val maxCharsInCol = template.lines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
                val colophonReserveW = innerW * 0.145f
                val mainAreaW = innerW - colophonReserveW
                val colW = mainAreaW / cols.toFloat()
                val rowH = innerH / maxCharsInCol.toFloat()
                val baseGlyphSize = min(colW * 0.80f, rowH * 0.84f)
                val isExpressive = fontStyle != CalligraphyFontStyle.MA_SHAN_ZHENG_KAI

                template.lines.forEachIndexed { colIdx, columnText ->
                    val baseCx = safeW - marginX - colW * (colIdx + 0.5f)
                    val charCount = columnText.length
                    val colTopOffset = marginY + (innerH - charCount * rowH) * 0.16f

                    columnText.forEachIndexed { rowIdx, ch ->
                        if (!ch.isWhitespace()) {
                            val seed = (colIdx * 13 + rowIdx * 7 + ch.code) * 0.618f
                            // Subtle natural scale & horizontal cadence makes running/cursive script breathe
                            val scaleMod = if (isExpressive) 1.0f + 0.065f * sin(seed) else 1.0f
                            val swayX = if (isExpressive) colW * 0.035f * sin(seed * 1.7f) else 0f
                            paint.textSize = baseGlyphSize * scaleMod
                            val cy = colTopOffset + rowH * (rowIdx + 0.5f)
                            drawCenteredText(canvas, ch.toString(), baseCx + swayX, cy, paint)
                        }
                    }
                }

                // Vertical colophon inscription on far left (落款) + delicate traditional seal stamp box
                if (template.inscription.isNotBlank()) {
                    val colophonX = marginX + colophonReserveW * 0.44f
                    val colophonChars = template.inscription.filterNot { it.isWhitespace() }
                    val cSize = min(
                        colophonReserveW * 0.52f,
                        (innerH * 0.50f) / colophonChars.length.coerceAtLeast(1)
                    ).coerceIn(20f, 52f)
                    subPaint.textSize = cSize
                    val startY = marginY + innerH * 0.28f
                    val stepY = cSize * 1.15f
                    colophonChars.forEachIndexed { i, ch ->
                        drawCenteredText(canvas, ch.toString(), colophonX, startY + i * stepY, subPaint)
                    }

                    // Traditional carved seal chop below colophon
                    if (template.sealText.isNotBlank()) {
                        val sealSize = cSize * 1.24f
                        val sealTop = startY + colophonChars.length * stepY + cSize * 0.45f
                        val sealRect = RectF(
                            colophonX - sealSize * 0.5f,
                            sealTop,
                            colophonX + sealSize * 0.5f,
                            sealTop + sealSize
                        )
                        canvas.drawRoundRect(sealRect, 4f, 4f, sealBorderPaint)
                        val sealPaint = Paint(subPaint).apply {
                            typeface = getTypeface(context, CalligraphyFontStyle.MA_SHAN_ZHENG_KAI)
                            textSize = sealSize * 0.42f
                        }
                        val sealChars = template.sealText.take(2)
                        if (sealChars.length == 2) {
                            drawCenteredText(canvas, sealChars[0].toString(), colophonX, sealTop + sealSize * 0.30f, sealPaint)
                            drawCenteredText(canvas, sealChars[1].toString(), colophonX, sealTop + sealSize * 0.72f, sealPaint)
                        } else {
                            drawCenteredText(canvas, sealChars, colophonX, sealTop + sealSize * 0.52f, sealPaint)
                        }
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
