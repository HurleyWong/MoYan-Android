package com.moyan.calligraphy.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyan.calligraphy.model.CalligraphyFontStyle
import com.moyan.calligraphy.render.CopybookRasterizer
import com.moyan.calligraphy.ui.theme.MoYanColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Museum-grade 3D top-down oblique Huizhou Pine-Soot Inkstick (徽墨 · 八角委角古松烟墨锭).
 * Features:
 * - Authentic chamfered octagonal-corner inkstick silhouette with 3D extruded bevel walls
 * - Satin lacquer-black soot gradient, molded double-line raised cartouche, and antique gilded corner frets
 * - Embossed gilded vertical calligraphy inscription ("松烟") using the bundled brush font
 * - Wet glossy ground foot & live directional contact shadow
 * - Tracks the user's actual finger / OPPO Pencil coordinates across the Duan stone 砚堂 while grinding!
 */
@Composable
fun SculptedInkstickOverlay(
    grindTravelAccum: Float,
    isActivelyGrinding: Boolean,
    touchUvX: Float,
    touchUvY: Float,
    hasLiveTouch: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val brushTypeface = remember {
        CopybookRasterizer.getTypeface(context, CalligraphyFontStyle.MA_SHAN_ZHENG_KAI)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val theta = (grindTravelAccum * 0.020f).toDouble()

        // Follow live user touch directly on the inkstone when grinding, or poise gracefully on lower 砚堂
        val cx: Float
        val cy: Float
        val tiltDeg: Float
        if (hasLiveTouch && isActivelyGrinding) {
            cx = (touchUvX * w).coerceIn(w * 0.22f, w * 0.78f)
            // GL UV is bottom-up; Canvas Y is top-down
            cy = ((1f - touchUvY) * h).coerceIn(h * 0.42f, h * 0.84f)
            tiltDeg = -20f + sin(theta * 1.4).toFloat() * 7f
        } else {
            cx = w * 0.50f + cos(theta).toFloat() * w * 0.13f
            cy = h * 0.67f + sin(theta * 1.5).toFloat() * h * 0.055f
            tiltDeg = -22f + sin(theta).toFloat() * 5f
        }

        val stickW = (w * 0.24f).coerceIn(22f, 52f)
        val stickH = (h * 0.42f).coerceIn(44f, 96f)
        val cut = stickW * 0.18f // Chamfered Huizhou octagonal corner bevel
        val depthX = stickW * 0.17f
        val depthY = stickW * 0.15f

        // 1. Wet glistening dark ink-film contact ring directly under the grinding foot
        if (isActivelyGrinding) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x8808080A), Color(0x28101014), Color.Transparent),
                    center = Offset(cx, cy + stickH * 0.28f),
                    radius = stickW * 0.92f
                ),
                radius = stickW * 0.92f,
                center = Offset(cx, cy + stickH * 0.28f)
            )
        }

        rotate(degrees = tiltDeg, pivot = Offset(cx, cy)) {
            val left = cx - stickW * 0.5f
            val top = cy - stickH * 0.5f
            val right = cx + stickW * 0.5f
            val bottom = cy + stickH * 0.5f

            // 2. Grounded soft ambient + directional cast shadow (tightens when pressing down!)
            val shadowSpread = if (isActivelyGrinding) 1.0f else 1.25f
            val shadowPath = buildOctagonPath(
                left + depthX * 1.1f * shadowSpread,
                top + depthY * 1.1f * shadowSpread,
                right + depthX * 1.55f * shadowSpread,
                bottom + depthY * 1.55f * shadowSpread,
                cut
            )
            drawPath(path = shadowPath, color = Color(0x78000000))

            // 3. 3D Extruded Side Thickness Walls (bottom & right beveled charcoal-lacquer facets)
            val sideRightPath = Path().apply {
                moveTo(right, top + cut)
                lineTo(right + depthX, top + cut + depthY)
                lineTo(right + depthX, bottom - cut + depthY)
                lineTo(right - cut + depthX, bottom + depthY)
                lineTo(left + cut + depthX, bottom + depthY)
                lineTo(left + cut, bottom)
                lineTo(right - cut, bottom)
                lineTo(right, bottom - cut)
                close()
            }
            drawPath(
                path = sideRightPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF2F2D30), Color(0xFF141315), Color(0xFF0A090A)),
                    start = Offset(right, top),
                    end = Offset(right + depthX, bottom + depthY)
                )
            )

            // 4. Main Top Chamfered Huizhou Inkstick Face (古松烟漆黑微润质感)
            val topFacePath = buildOctagonPath(left, top, right, bottom, cut)
            drawPath(
                path = topFacePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF39363A), Color(0xFF1E1C1F), Color(0xFF100F11)),
                    start = Offset(left, top),
                    end = Offset(right, bottom)
                )
            )

            // Subtle top-left satin lacquer bevel rim glint
            drawPath(
                path = topFacePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0x55E2D4B5), Color(0x18FFFFFF), Color(0x40000000)),
                    start = Offset(left, top),
                    end = Offset(right, bottom)
                ),
                style = Stroke(width = 1.4f)
            )

            // 5. Recessed Molded Double Cartouche Frame (徽墨阳文起边双框)
            val padOuter = stickW * 0.14f
            val padInner = stickW * 0.21f
            val goldBrush = Brush.linearGradient(
                colors = listOf(Color(0xFFF6DF96), Color(0xFFCBA044), Color(0xFF8C6520)),
                start = Offset(left, top),
                end = Offset(right, bottom)
            )
            drawRoundRect(
                color = Color(0x55000000),
                topLeft = Offset(left + padOuter, top + padOuter),
                size = Size(stickW - padOuter * 2f, stickH - padOuter * 2f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawRoundRect(
                brush = goldBrush,
                topLeft = Offset(left + padOuter, top + padOuter),
                size = Size(stickW - padOuter * 2f, stickH - padOuter * 2f),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = 1.25f)
            )
            drawRoundRect(
                color = Color(0x88D8B568),
                topLeft = Offset(left + padInner, top + padInner),
                size = Size(stickW - padInner * 2f, stickH - padInner * 2f),
                cornerRadius = CornerRadius(2f, 2f),
                style = Stroke(width = 0.7f)
            )

            // 6. Antique Gilded Corner Fret Accents (描金四角回纹饰)
            val fretLen = stickW * 0.14f
            val fx1 = left + padOuter + 2.5f
            val fx2 = right - padOuter - 2.5f
            val fy1 = top + padOuter + 2.5f
            val fy2 = bottom - padOuter - 2.5f
            drawCornerFret(Offset(fx1, fy1), +fretLen, +fretLen)
            drawCornerFret(Offset(fx2, fy1), -fretLen, +fretLen)
            drawCornerFret(Offset(fx1, fy2), +fretLen, -fretLen)
            drawCornerFret(Offset(fx2, fy2), -fretLen, -fretLen)

            // 7. Gilded Embossed Calligraphic Inscription (鎏金阳文「松烟」铭文)
            val glyphSize = (stickW * 0.44f).coerceIn(9f, 22f)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = brushTypeface
                textSize = glyphSize
                textAlign = Paint.Align.CENTER
                color = android.graphics.Color.argb(190, 0, 0, 0)
            }
            val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = brushTypeface
                textSize = glyphSize
                textAlign = Paint.Align.CENTER
                color = android.graphics.Color.rgb(232, 198, 114)
            }
            val y1 = cy - glyphSize * 0.36f
            val y2 = cy + glyphSize * 0.68f
            drawContext.canvas.nativeCanvas.apply {
                drawText("松", cx + 0.9f, y1 + 1.0f, shadowPaint)
                drawText("烟", cx + 0.9f, y2 + 1.0f, shadowPaint)
                drawText("松", cx, y1, goldPaint)
                drawText("烟", cx, y2, goldPaint)
            }

            // 8. Glossy Wet Ground Foot Sheen (底端磨墨湿润反光)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color(0x55C8D2DE), Color.Transparent),
                    startX = left + cut,
                    endX = right - cut
                ),
                start = Offset(left + cut, bottom - 1.5f),
                end = Offset(right - cut, bottom - 1.5f),
                strokeWidth = 2.2f
            )
        }
    }
}

/**
 * Refined miniature gilded-ebony Huizhou Inkstick toggle pill replacing the plain text button.
 */
@Composable
fun InkstickTogglePill(
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) {
        Brush.horizontalGradient(listOf(Color(0xFFD7B56D), Color(0xFFB58C3C)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF2B2521), Color(0xFF1E1916)))
    }
    val border = if (selected) Color(0xFFF6DF96) else MoYanColors.BrassGold.copy(alpha = 0.45f)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 4.dp else 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Miniature sculpted ebony-and-gold inkstick icon
        Canvas(modifier = Modifier.size(width = if (compact) 8.dp else 10.dp, height = if (compact) 13.dp else 15.dp)) {
            val w = size.width
            val h = size.height
            val c = w * 0.22f
            val path = buildOctagonPath(0f, 0f, w, h, c)
            drawPath(path, color = Color(0xFF171517))
            drawPath(path, color = if (selected) Color(0xFF4A3614) else Color(0xFFD7B56D), style = Stroke(width = 1.1f))
            // Tiny gold center plaque line
            drawLine(
                color = Color(0xFFF2D68A),
                start = Offset(w * 0.5f, h * 0.24f),
                end = Offset(w * 0.5f, h * 0.76f),
                strokeWidth = 1.2f
            )
        }
        Spacer(Modifier.width(if (compact) 3.dp else 5.dp))
        Text(
            text = if (selected) (if (compact) "研墨" else "研墨中") else (if (compact) "墨条" else "执墨条"),
            color = if (selected) MoYanColors.InkBlack else MoYanColors.XuanIvory,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun buildOctagonPath(left: Float, top: Float, right: Float, bottom: Float, cut: Float): Path {
    return Path().apply {
        moveTo(left + cut, top)
        lineTo(right - cut, top)
        lineTo(right, top + cut)
        lineTo(right, bottom - cut)
        lineTo(right - cut, bottom)
        lineTo(left + cut, bottom)
        lineTo(left, bottom - cut)
        lineTo(left, top + cut)
        close()
    }
}

private fun DrawScope.drawCornerFret(corner: Offset, dx: Float, dy: Float) {
    val gold = Color(0xCCE5C26E)
    drawLine(gold, corner, Offset(corner.x + dx, corner.y), strokeWidth = 1.0f)
    drawLine(gold, corner, Offset(corner.x, corner.y + dy), strokeWidth = 1.0f)
}
