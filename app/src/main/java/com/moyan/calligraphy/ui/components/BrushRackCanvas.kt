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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyan.calligraphy.engine.BrushInkLoad
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.ui.theme.MoYanColors

/**
 * Top-down wooden calligraphy brush rack (笔搁) rendering all four brushes
 * (狼毫 / 兼毫 / 羊毫 / 斗笔) with REAL-TIME dynamic ink staining across each brush's
 * tapered bristles matching its individual [BrushInkLoad] (tipInk, bellyInk, waterLoad).
 */
@Composable
fun BrushRackPanel(
    activeBrush: BrushType,
    brushLoads: Map<BrushType, BrushInkLoad>,
    inkColor: InkColorPreset,
    onSelectBrush: (BrushType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x6616110D))
            .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "笔搁 · 四毫",
                color = MoYanColors.WarmParchment,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = activeBrush.hairType,
                color = MoYanColors.MutedText,
                fontSize = 10.sp
            )
        }

        BrushType.entries.forEach { brush ->
            val selected = brush == activeBrush
            val load = brushLoads[brush] ?: BrushInkLoad()
            BrushRackItem(
                brush = brush,
                load = load,
                inkColor = inkColor,
                selected = selected,
                onClick = { onSelectBrush(brush) }
            )
        }
    }
}

@Composable
private fun BrushRackItem(
    brush: BrushType,
    load: BrushInkLoad,
    inkColor: InkColorPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val liftShift by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(180),
        label = "brushSelectShift"
    )

    val rowBg = if (selected) Color(0x45C8A662) else Color(0x18000000)
    val rowBorder = if (selected) MoYanColors.BrassGold.copy(alpha = 0.75f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left label
        Column(modifier = Modifier.weight(0.32f)) {
            Text(
                text = brush.displayName,
                color = if (selected) MoYanColors.XuanIvory else MoYanColors.WarmParchment.copy(alpha = 0.86f),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
            Text(
                text = brush.subtitle,
                color = MoYanColors.MutedText,
                fontSize = 9.sp
            )
        }

        // Right realistic top-down brush illustration with live bristle ink staining!
        Box(
            modifier = Modifier
                .weight(0.68f)
                .fillMaxSize()
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h * 0.5f
                val shiftX = -liftShift * 6.dp.toPx()

                // Size proportions vary naturally across 狼毫 -> 斗笔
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

                val bristleHalfH = (h * 0.25f * scale).coerceIn(4f, h * 0.42f)
                val shaftHalfH = (h * 0.14f * scale).coerceIn(2.6f, h * 0.28f)

                // Soft drop shadow on wooden rack
                drawLine(
                    color = Color(0x55000000),
                    start = Offset(tipX + 4f, cy + bristleHalfH * 0.55f),
                    end = Offset(shaftEndX, cy + shaftHalfH * 0.9f),
                    strokeWidth = shaftHalfH * 1.4f
                )

                // Wooden/bamboo shaft with subtle cylindrical highlight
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

                // Horn / ebony ferrule (笔斗)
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

                // Natural hair base color: 狼毫 golden-amber, 兼毫 warm ivory, 羊毫 snow ivory
                val cleanHairColor = when (brush) {
                    BrushType.LANG_HAO -> Color(0xFFC89D6C)
                    BrushType.JIAN_HAO -> Color(0xFFDCD3C2)
                    BrushType.YANG_HAO -> Color(0xFFEFEAE0)
                    BrushType.DOU_BI -> Color(0xFFE4DAC8)
                }
                val wetCleanHair = lerp(cleanHairColor, Color(0xFF9C978D), load.waterLoad * 0.28f)
                val inkColorSolid = Color(inkColor.previewHex)

                // Tip ink and belly ink color gradient across tapered bristles!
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

                // Subtle wet gloss glint on tip when ink-loaded (especially before 逼墨!)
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
