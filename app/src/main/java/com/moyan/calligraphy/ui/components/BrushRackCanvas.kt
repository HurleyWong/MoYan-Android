package com.moyan.calligraphy.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyan.calligraphy.engine.BrushInkLoad
import com.moyan.calligraphy.model.BrushTipPreset
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.ui.theme.IsOpenDark
import com.moyan.calligraphy.ui.theme.Open
import com.moyan.calligraphy.ui.theme.OpenMedium
import com.moyan.calligraphy.ui.theme.OpenNormal
import com.moyan.calligraphy.ui.theme.OpenSemiBold
import com.moyan.calligraphy.ui.theme.PillShape
import com.moyan.calligraphy.ui.theme.RadiusCard
import com.moyan.calligraphy.ui.theme.RadiusLg
import com.moyan.calligraphy.ui.theme.RadiusMd
import com.moyan.calligraphy.ui.theme.TnumStyle
import com.moyan.calligraphy.ui.theme.openCard

/**
 * OpenUI-styled calligraphy brush rack (笔搁 · 四毫) with crisp 1dp hairline card framing,
 * neutral light/dark surfaces, and real-time bristle ink staining for all 4 brushes.
 */
@Composable
fun BrushRackPanel(
    activeBrush: BrushType,
    brushLoads: Map<BrushType, BrushInkLoad>,
    inkColor: InkColorPreset,
    brushTipScale: Float,
    onSelectBrush: (BrushType) -> Unit,
    onOpenTipSize: () -> Unit,
    modifier: Modifier = Modifier,
    compactRowHeight: Boolean = false
) {
    val t = Open
    Column(
        modifier = modifier
            .openCard(RadiusCard)
            .padding(horizontal = 10.dp, vertical = if (compactRowHeight) 7.dp else 9.dp),
        verticalArrangement = Arrangement.spacedBy(if (compactRowHeight) 4.dp else 5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "笔搁 · 四毫",
                color = t.ink,
                fontSize = 12.sp,
                fontWeight = OpenSemiBold,
                letterSpacing = (-0.2).sp
            )
            Text(
                text = "笔锋 ${BrushTipPreset.nearestLabel(brushTipScale)}",
                color = t.ink,
                fontSize = 10.sp,
                fontWeight = OpenMedium,
                style = TnumStyle,
                modifier = Modifier
                    .clip(PillShape)
                    .background(t.surface)
                    .border(0.8.dp, t.borderStrong, PillShape)
                    .clickable(onClick = onOpenTipSize)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }

        BrushType.entries.forEach { brush ->
            val selected = brush == activeBrush
            val load = brushLoads[brush] ?: BrushInkLoad()
            BrushRackItem(
                brush = brush,
                load = load,
                inkColor = inkColor,
                tipScale = brushTipScale,
                selected = selected,
                compact = compactRowHeight,
                onClick = { onSelectBrush(brush) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

/**
 * Compact OpenUI 4-brush dock for regular phones & OPPO Find N5 folded cover screen.
 */
@Composable
fun CompactBrushDock(
    activeBrush: BrushType,
    brushLoads: Map<BrushType, BrushInkLoad>,
    inkColor: InkColorPreset,
    onSelectBrush: (BrushType) -> Unit,
    modifier: Modifier = Modifier,
    horizontalGrid: Boolean = false
) {
    val containerMod = modifier
        .openCard(RadiusLg)
        .padding(5.dp)

    if (horizontalGrid) {
        Row(
            modifier = containerMod,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrushType.entries.forEach { brush ->
                CompactBrushChip(
                    brush = brush,
                    load = brushLoads[brush] ?: BrushInkLoad(),
                    inkColor = inkColor,
                    selected = brush == activeBrush,
                    onClick = { onSelectBrush(brush) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Column(
            modifier = containerMod,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BrushType.entries.forEach { brush ->
                CompactBrushChip(
                    brush = brush,
                    load = brushLoads[brush] ?: BrushInkLoad(),
                    inkColor = inkColor,
                    selected = brush == activeBrush,
                    onClick = { onSelectBrush(brush) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CompactBrushChip(
    brush: BrushType,
    load: BrushInkLoad,
    inkColor: InkColorPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = Open
    val isDark = IsOpenDark
    val bg = if (selected) t.surfaceStrong else Color.Transparent
    val border = if (selected) t.ink else t.border

    Row(
        modifier = modifier
            .clip(RadiusMd)
            .background(bg)
            .border(if (selected) 1.1.dp else 0.7.dp, border, RadiusMd)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = brush.displayName,
            color = if (selected) t.ink else t.muted,
            fontSize = 10.sp,
            fontWeight = if (selected) OpenSemiBold else OpenMedium,
            maxLines = 1,
            softWrap = false
        )
        Canvas(modifier = Modifier.size(width = 26.dp, height = 13.dp)) {
            val w = size.width
            val h = size.height
            val cy = h * 0.5f
            val tipX = 1f
            val ferruleX = w * 0.62f
            val halfH = h * when (brush) {
                BrushType.LANG_HAO -> 0.28f
                BrushType.JIAN_HAO -> 0.34f
                BrushType.YANG_HAO -> 0.41f
                BrushType.DOU_BI -> 0.48f
            }

            drawRoundRect(
                color = Color(brush.shaftColorHex),
                topLeft = Offset(ferruleX, cy - halfH * 0.52f),
                size = Size(w - ferruleX, halfH * 1.04f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            val cleanHair = when (brush) {
                BrushType.LANG_HAO -> Color(0xFFC89D6C)
                BrushType.JIAN_HAO -> Color(0xFFD9CFBE)
                BrushType.YANG_HAO -> Color(0xFFE7E1D4)
                BrushType.DOU_BI -> Color(0xFFDFD4C0)
            }
            val inkSolid = Color(inkColor.previewHex)
            val tipCol = lerp(cleanHair, inkSolid, (load.tipInk * 1.15f).coerceIn(0f, 1f))
            val rootCol = lerp(cleanHair, inkSolid, (load.bellyInk * 0.65f).coerceIn(0f, 0.85f))

            val path = Path().apply {
                moveTo(tipX, cy)
                quadraticTo(w * 0.28f, cy - halfH * 1.1f, ferruleX + 1f, cy - halfH * 0.6f)
                lineTo(ferruleX + 1f, cy + halfH * 0.6f)
                quadraticTo(w * 0.28f, cy + halfH * 1.1f, tipX, cy)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(listOf(tipCol, rootCol), startX = tipX, endX = ferruleX)
            )
            if (!isDark) {
                drawPath(path = path, color = Color(0x330D0D0D), style = Stroke(width = 0.7f))
            }
        }
    }
}

@Composable
private fun BrushRackItem(
    brush: BrushType,
    load: BrushInkLoad,
    inkColor: InkColorPreset,
    tipScale: Float,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = Open
    val isDark = IsOpenDark
    val liftShift by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(180),
        label = "brushSelectShift"
    )

    val rowBg = if (selected) t.surfaceStrong else t.surface
    val rowBorder = if (selected) t.ink else t.border

    Row(
        modifier = modifier
            .clip(RadiusMd)
            .background(rowBg)
            .border(if (selected) 1.2.dp else 0.8.dp, rowBorder, RadiusMd)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.weight(0.36f)) {
            Text(
                text = brush.displayName,
                color = if (selected) t.ink else t.ink.copy(alpha = 0.78f),
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = if (selected) OpenSemiBold else OpenMedium,
                letterSpacing = (-0.15).sp,
                maxLines = 1,
                softWrap = false
            )
            if (!compact) {
                Text(
                    text = brush.subtitle,
                    color = t.muted,
                    fontSize = 9.sp,
                    fontWeight = OpenNormal,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(0.64f)
                .fillMaxSize()
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h * 0.5f
                val shiftX = -liftShift * 5.dp.toPx()

                val scale = when (brush) {
                    BrushType.LANG_HAO -> 0.68f
                    BrushType.JIAN_HAO -> 0.82f
                    BrushType.YANG_HAO -> 0.96f
                    BrushType.DOU_BI -> 1.12f
                }

                val tipX = (w * 0.08f + shiftX).coerceAtLeast(3f)
                val ferruleStartX = tipX + w * (0.24f + 0.04f * scale)
                val ferruleEndX = ferruleStartX + w * 0.11f
                val shaftEndX = (w * 0.97f + shiftX).coerceAtMost(w - 2f)

                val bristleVisualScale = (0.76f + 0.24f * tipScale).coerceIn(0.84f, 1.24f)
                val bristleHalfH = (h * 0.25f * scale * bristleVisualScale).coerceIn(4f, h * 0.44f)
                val shaftHalfH = (h * 0.14f * scale).coerceIn(2.6f, h * 0.28f)

                drawLine(
                    color = Color(if (isDark) 0x55000000 else 0x1E000000),
                    start = Offset(tipX + 4f, cy + bristleHalfH * 0.55f),
                    end = Offset(shaftEndX, cy + shaftHalfH * 0.9f),
                    strokeWidth = shaftHalfH * 1.4f
                )

                val shaftBase = Color(brush.shaftColorHex)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lerp(shaftBase, Color.White, 0.22f),
                            shaftBase,
                            lerp(shaftBase, Color.Black, 0.35f)
                        ),
                        startY = cy - shaftHalfH,
                        endY = cy + shaftHalfH
                    ),
                    topLeft = Offset(ferruleEndX - 2f, cy - shaftHalfH),
                    size = Size((shaftEndX - ferruleEndX).coerceAtLeast(6f), shaftHalfH * 2f),
                    cornerRadius = CornerRadius(shaftHalfH, shaftHalfH)
                )

                val ferruleBase = Color(brush.ferruleColorHex)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lerp(ferruleBase, Color.White, 0.18f),
                            ferruleBase,
                            Color.Black
                        ),
                        startY = cy - shaftHalfH * 1.25f,
                        endY = cy + shaftHalfH * 1.25f
                    ),
                    topLeft = Offset(ferruleStartX, cy - shaftHalfH * 1.25f),
                    size = Size((ferruleEndX - ferruleStartX).coerceAtLeast(4f), shaftHalfH * 2.5f),
                    cornerRadius = CornerRadius(3f, 3f)
                )

                val cleanHairColor = when (brush) {
                    BrushType.LANG_HAO -> Color(0xFFC89D6C)
                    BrushType.JIAN_HAO -> Color(0xFFD8CEBC)
                    BrushType.YANG_HAO -> Color(0xFFEAE3D5)
                    BrushType.DOU_BI -> Color(0xFFE0D5C1)
                }
                val wetCleanHair = lerp(cleanHairColor, Color(0xFF9C978D), load.waterLoad * 0.28f)
                val inkColorSolid = Color(inkColor.previewHex)

                val tipStained = lerp(wetCleanHair, inkColorSolid, (load.tipInk * 1.15f).coerceIn(0f, 1f))
                val midStained = lerp(wetCleanHair, inkColorSolid, (load.bellyInk * 0.95f).coerceIn(0f, 1f))
                val rootStained = lerp(wetCleanHair, inkColorSolid, (load.bellyInk * 0.35f).coerceIn(0f, 0.65f))

                val bristlePath = Path().apply {
                    moveTo(tipX, cy)
                    cubicTo(
                        tipX + (ferruleStartX - tipX) * 0.30f, cy - bristleHalfH * 1.05f,
                        tipX + (ferruleStartX - tipX) * 0.72f, cy - bristleHalfH * 0.92f,
                        ferruleStartX + 1f, cy - shaftHalfH * 1.15f
                    )
                    lineTo(ferruleStartX + 1f, cy + shaftHalfH * 1.15f)
                    cubicTo(
                        tipX + (ferruleStartX - tipX) * 0.72f, cy + bristleHalfH * 0.92f,
                        tipX + (ferruleStartX - tipX) * 0.30f, cy + bristleHalfH * 1.05f,
                        tipX, cy
                    )
                    close()
                }

                drawPath(
                    path = bristlePath,
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to tipStained,
                            0.45f to midStained,
                            1.0f to rootStained
                        ),
                        startX = tipX,
                        endX = ferruleStartX
                    )
                )
                // Crisp subtle contour keeps pale goat bristles defined on light OpenUI cards
                if (!isDark) {
                    drawPath(path = bristlePath, color = Color(0x2E0D0D0D), style = Stroke(width = 0.8f))
                }

                if (load.totalInk > 0.15f || load.excessInk > 0.1f) {
                    val glossAlpha = (0.18f + load.excessInk * 0.45f).coerceIn(0f, 0.65f)
                    drawLine(
                        color = Color.White.copy(alpha = glossAlpha),
                        start = Offset(tipX + (ferruleStartX - tipX) * 0.18f, cy - bristleHalfH * 0.35f),
                        end = Offset(tipX + (ferruleStartX - tipX) * 0.58f, cy - bristleHalfH * 0.25f),
                        strokeWidth = 1.6f
                    )
                }
            }
        }
    }
}
