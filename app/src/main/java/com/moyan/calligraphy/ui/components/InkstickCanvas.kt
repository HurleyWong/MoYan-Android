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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.render.CopybookRasterizer
import com.moyan.calligraphy.ui.theme.Open
import com.moyan.calligraphy.ui.theme.OpenSemiBold
import com.moyan.calligraphy.ui.theme.PillShape
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class InkDabAnimationEvent(
    val id: Long,
    val fracX: Float,
    val fracY: Float,
    val isPoolDip: Boolean,
    val strength: Float,
    val startNanos: Long
)

/**
 * Synchronized 144Hz tactile animation overlay for 蘸墨 (pool dip) and 端砚周边轻点点墨 (rim dab):
 * - On rim dab: animates a slender pointed brush-tip kissing the stone rim, blooming a delicate
 *   glossy meniscus ring and studio skylight glint while the GPU shader deposits a 3D ink bead.
 * - On pool dip: animates concentric glossy ink-surface rings synchronized with shallow-water waves.
 */
@Composable
fun InkstoneDabAnimationOverlay(
    events: List<InkDabAnimationEvent>,
    inkColor: InkColorPreset,
    onPruneExpired: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (events.isEmpty()) return

    var nowNanos by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(events.size, events.lastOrNull()?.id) {
        val durationNs = 520_000_000L
        while (true) {
            withFrameNanos { frameNs ->
                nowNanos = frameNs
            }
            val latestStart = events.maxOfOrNull { it.startNanos } ?: break
            if (nowNanos - latestStart > durationNs) {
                onPruneExpired(nowNanos - durationNs)
                break
            }
        }
    }

    val inkBase = Color(inkColor.previewHex)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val baseUnit = min(w, h)

        for (ev in events) {
            val elapsedSec = ((nowNanos - ev.startNanos) / 1_000_000_000.0).toFloat()
            val durationSec = if (ev.isPoolDip) 0.46f else 0.48f
            if (elapsedSec < -0.05f || elapsedSec > durationSec) continue

            val t = (elapsedSec.coerceAtLeast(0f) / durationSec).coerceIn(0f, 1f)
            val easeOut = 1f - (1f - t) * (1f - t) * (1f - t)
            val cx = ev.fracX * w
            val cy = ev.fracY * h

            if (ev.isPoolDip) {
                // Concentric liquid ink-pool dipping sheen rings
                val r1 = baseUnit * (0.045f + 0.16f * easeOut)
                val r2 = baseUnit * (0.025f + 0.105f * easeOut)
                val alpha = (1f - t) * (1f - t) * 0.55f
                drawCircle(
                    color = Color(0xFFD8DEE8).copy(alpha = alpha),
                    radius = r1,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.4f)
                )
                drawCircle(
                    color = Color(0xFFEEF2F8).copy(alpha = alpha * 0.65f),
                    radius = r2,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.9f)
                )
            } else {
                // 端砚周边轻点点墨 (Rim Dab Animation):
                // 1. Expanding glossy ink-meniscus halo synced with GPU 3D droplet bloom
                val ringRadius = baseUnit * (0.032f + 0.125f * easeOut) * (0.85f + 0.25f * ev.strength)
                val ringAlpha = (1f - t) * (1f - t) * 0.62f
                drawCircle(
                    color = inkBase.copy(alpha = ringAlpha * 0.85f),
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.8f * (1f - t * 0.5f))
                )
                drawCircle(
                    color = Color(0xFFEAF0F8).copy(alpha = ringAlpha * 0.60f),
                    radius = ringRadius * 0.72f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.95f)
                )

                // 2. Glossy ink-kiss center flash & studio specular highlight on impact
                val kissAlpha = (1f - (t / 0.55f).coerceIn(0f, 1f)) * 0.75f
                if (kissAlpha > 0.01f) {
                    val dropR = baseUnit * (0.034f + 0.028f * easeOut) * (0.85f + 0.22f * ev.strength)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                inkBase.copy(alpha = kissAlpha * 0.82f),
                                inkBase.copy(alpha = kissAlpha * 0.25f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = dropR
                        ),
                        radius = dropR,
                        center = Offset(cx, cy)
                    )
                    // Specular overhead skylight pinpoint glint on fresh ink bead
                    drawCircle(
                        color = Color.White.copy(alpha = kissAlpha * 0.72f),
                        radius = (dropR * 0.22f).coerceIn(1.2f, 3.2f),
                        center = Offset(cx - dropR * 0.26f, cy - dropR * 0.28f)
                    )
                }

                // 3. Delicate tapered calligraphy brush-tip shadow dipping down & lifting smoothly
                val tipPhase = (t / 0.72f).coerceIn(0f, 1f)
                val tipAlpha = if (tipPhase < 0.25f) {
                    (tipPhase / 0.25f) * 0.72f
                } else {
                    (1f - (tipPhase - 0.25f) / 0.75f) * 0.72f
                }
                if (tipAlpha > 0.01f) {
                    // Dip down softly on contact, then gently lift away along upper-right pen angle
                    val liftDist = baseUnit * 0.11f * (1f - sin(tipPhase * Math.PI).toFloat().coerceIn(0f, 1f))
                    val tipX = cx + liftDist * 0.55f
                    val tipY = cy - liftDist * 0.85f
                    val tipLen = baseUnit * 0.135f
                    val tipHalfW = baseUnit * 0.032f

                    rotate(degrees = 32f, pivot = Offset(tipX, tipY)) {
                        val brushTip = Path().apply {
                            moveTo(tipX, tipY)
                            cubicTo(
                                tipX - tipHalfW, tipY - tipLen * 0.42f,
                                tipX - tipHalfW * 0.85f, tipY - tipLen * 0.86f,
                                tipX, tipY - tipLen
                            )
                            cubicTo(
                                tipX + tipHalfW * 0.85f, tipY - tipLen * 0.86f,
                                tipX + tipHalfW, tipY - tipLen * 0.42f,
                                tipX, tipY
                            )
                            close()
                        }
                        drawPath(
                            path = brushTip,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF4B423A).copy(alpha = tipAlpha * 0.45f),
                                    inkBase.copy(alpha = tipAlpha * 0.92f)
                                ),
                                startY = tipY - tipLen,
                                endY = tipY
                            )
                        )
                    }
                }
            }
        }
    }
}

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
 * OpenUI-styled pill toggle with a miniature gilded-ebony Huizhou Inkstick emblem:
 * flips to inverted `Open.ink` fill when grinding, crisp `Open.surface` hairline pill when idle.
 */
@Composable
fun InkstickTogglePill(
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = Open
    val bg = if (selected) t.ink else t.surface
    val fg = if (selected) t.onInk else t.ink
    val border = if (selected) t.ink else t.borderStrong

    Row(
        modifier = modifier
            .clip(PillShape)
            .background(bg, PillShape)
            .border(1.dp, border, PillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = if (compact) 4.dp else 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size(width = if (compact) 8.dp else 9.dp, height = if (compact) 12.dp else 14.dp)) {
            val w = size.width
            val h = size.height
            val c = w * 0.22f
            val path = buildOctagonPath(0f, 0f, w, h, c)
            drawPath(path, color = Color(0xFF171517))
            drawPath(path, color = Color(0xFFD7B56D), style = Stroke(width = 1.1f))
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
            color = fg,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = OpenSemiBold,
            letterSpacing = (-0.1).sp,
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
