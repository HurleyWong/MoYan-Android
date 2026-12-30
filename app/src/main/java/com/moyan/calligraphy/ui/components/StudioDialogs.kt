package com.moyan.calligraphy.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moyan.calligraphy.data.AppUpdateManager
import com.moyan.calligraphy.data.UpdateMirrorRoute
import com.moyan.calligraphy.data.UpdateStatus
import com.moyan.calligraphy.data.UpdateUiState
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.model.AppThemeMode
import com.moyan.calligraphy.model.ArtworkDocument
import com.moyan.calligraphy.model.BrushTipPreset
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.CalligraphyFontStyle
import com.moyan.calligraphy.model.CopybookCategory
import com.moyan.calligraphy.model.CopybookLibrary
import com.moyan.calligraphy.model.CopybookTemplate
import com.moyan.calligraphy.model.CopybookTintMode
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperFormat
import com.moyan.calligraphy.model.PaperType
import com.moyan.calligraphy.render.CopybookRasterizer
import com.moyan.calligraphy.render.DisplayRefreshController
import com.moyan.calligraphy.ui.DeskUiConfig
import com.moyan.calligraphy.ui.theme.Open
import com.moyan.calligraphy.ui.theme.OpenMedium
import com.moyan.calligraphy.ui.theme.OpenNormal
import com.moyan.calligraphy.ui.theme.OpenSemiBold
import com.moyan.calligraphy.ui.theme.PillShape
import com.moyan.calligraphy.ui.theme.RadiusCard
import com.moyan.calligraphy.ui.theme.RadiusDialog
import com.moyan.calligraphy.ui.theme.RadiusLg
import com.moyan.calligraphy.ui.theme.RadiusMd
import com.moyan.calligraphy.ui.theme.TnumStyle
import com.moyan.calligraphy.ui.theme.openCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
private fun adaptiveDialogWidthFraction(): Float {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp < 600 -> 0.94f
        widthDp < 860 -> 0.78f
        else -> 0.56f
    }
}

@Composable
private fun adaptiveDialogMaxHeightDp(): Int {
    val heightDp = LocalConfiguration.current.screenHeightDp
    return (heightDp * 0.86f).roundToInt().coerceIn(320, 680)
}

@Composable
private fun OpenDialogShell(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = Open
    val widthFrac = adaptiveDialogWidthFraction()
    val maxHeight = adaptiveDialogMaxHeightDp().dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(widthFrac)
                .heightIn(max = maxHeight),
            shape = RadiusDialog,
            color = t.page,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, t.borderStrong, RadiusDialog)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = t.ink,
                            fontSize = 18.sp,
                            fontWeight = OpenSemiBold,
                            letterSpacing = (-0.35).sp
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = t.muted,
                                fontSize = 12.sp,
                                fontWeight = OpenNormal,
                                style = TnumStyle
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = t.muted)
                    }
                }

                if (scrollable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        content()
                    }
                } else {
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushTipSizeControl(
    activeBrush: BrushType,
    activeInkColor: InkColorPreset,
    paperType: PaperType,
    brushTipScale: Float,
    onBrushTipScaleChange: (Float) -> Unit
) {
    val t = Open
    val clamped = brushTipScale.coerceIn(BrushTipPreset.MIN_SCALE, BrushTipPreset.MAX_SCALE)
    val finePx = activeBrush.minRadiusPx * (0.65f + 0.35f * clamped) * 2f
    val maxPx = activeBrush.maxRadiusPx * clamped * 2f
    val paperBg = Color(paperType.baseColorRgb[0], paperType.baseColorRgb[1], paperType.baseColorRgb[2])
    val inkCol = Color(activeInkColor.previewHex)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Live real-time calligraphic taper preview (细锋入笔 -> 饱满笔腹 -> 提笔出锋)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RadiusMd)
                .background(paperBg)
                .border(0.9.dp, t.borderStrong, RadiusMd)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h * 0.52f
                val startX = w * 0.10f
                val endX = w * 0.90f
                val steps = 88
                // Map canvas stroke radius proportionally so differences from 0.55x..1.85x are immediately clear
                val previewMaxR = (activeBrush.maxRadiusPx * clamped * 0.38f).coerceIn(2.2f, h * 0.39f)
                val previewMinR = (activeBrush.minRadiusPx * (0.65f + 0.35f * clamped) * 0.55f).coerceIn(0.8f, previewMaxR * 0.45f)

                for (i in 0..steps) {
                    val u = i.toFloat() / steps.toFloat()
                    val x = startX + (endX - startX) * u
                    val waveY = cy + sin(u * PI.toFloat() * 1.35f - 0.35f) * (h * 0.14f)
                    // Authentic calligraphy envelope: fine tip entry -> full belly press -> sharp tapered exit
                    val pressProfile = when {
                        u < 0.16f -> (u / 0.16f) * (u / 0.16f) * 0.72f
                        u < 0.68f -> 0.72f + 0.28f * sin(((u - 0.16f) / 0.52f) * PI.toFloat())
                        else -> {
                            val tail = (1f - u) / 0.32f
                            tail * tail * 0.72f
                        }
                    }.coerceIn(0f, 1f)
                    val r = previewMinR + (previewMaxR - previewMinR) * pressProfile
                    drawCircle(
                        color = inkCol.copy(alpha = 0.92f),
                        radius = r,
                        center = Offset(x, waveY)
                    )
                }
            }
            Text(
                text = "${activeBrush.displayName} · ${(clamped * 100).roundToInt()}%（锋 ${"%.1f".format(finePx)} → 腹 ${maxPx.roundToInt()}px）",
                color = if (paperType.hasGoldFlecks) Color(0xEEFFF5E2) else Color(0xAA2B241E),
                fontSize = 10.sp,
                fontWeight = OpenMedium,
                style = TnumStyle,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // 5 Quick Calligraphy Thickness Presets
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BrushTipPreset.entries.forEach { preset ->
                OpenSelectChip(
                    title = preset.displayName,
                    selected = abs(clamped - preset.scale) < 0.045f,
                    onClick = { onBrushTipScaleChange(preset.scale) }
                )
            }
        }

        // Continuous Fine-Tune Slider with +/- 5% steppers
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(PillShape)
                    .background(t.surface)
                    .border(0.9.dp, t.borderStrong, PillShape)
                    .clickable {
                        onBrushTipScaleChange((clamped - 0.05f).coerceAtLeast(BrushTipPreset.MIN_SCALE))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "调细笔锋", tint = t.ink, modifier = Modifier.size(15.dp))
            }

            Slider(
                value = clamped,
                onValueChange = onBrushTipScaleChange,
                valueRange = BrushTipPreset.MIN_SCALE..BrushTipPreset.MAX_SCALE,
                colors = SliderDefaults.colors(
                    thumbColor = t.ink,
                    activeTrackColor = t.ink,
                    inactiveTrackColor = t.surfaceStrong
                ),
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(PillShape)
                    .background(t.surface)
                    .border(0.9.dp, t.borderStrong, PillShape)
                    .clickable {
                        onBrushTipScaleChange((clamped + 0.05f).coerceAtMost(BrushTipPreset.MAX_SCALE))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "调粗笔锋", tint = t.ink, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushTipSizeDialog(
    activeBrush: BrushType,
    activeInkColor: InkColorPreset,
    paperType: PaperType,
    brushTipScale: Float,
    onSelectBrush: (BrushType) -> Unit,
    onBrushTipScaleChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    OpenDialogShell(
        title = "笔锋粗细调节",
        subtitle = "实时缩放当前毛笔的锋尖与笔腹粗细，自动记忆保存",
        onDismiss = onDismiss
    ) {
        OpenGroup("选择毛笔") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrushType.entries.forEach { brush ->
                    OpenSelectChip(
                        title = brush.displayName,
                        subtitle = brush.subtitle,
                        selected = brush == activeBrush,
                        onClick = { onSelectBrush(brush) }
                    )
                }
            }
        }

        OpenGroup("笔锋粗细预览与调节") {
            BrushTipSizeControl(
                activeBrush = activeBrush,
                activeInkColor = activeInkColor,
                paperType = paperType,
                brushTipScale = brushTipScale,
                onBrushTipScaleChange = onBrushTipScaleChange
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsDialog(
    config: DeskUiConfig,
    activeBrush: BrushType,
    activeInkColor: InkColorPreset,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onBrushTipScaleChange: (Float) -> Unit,
    onSelectPaper: (PaperType) -> Unit,
    onSelectPaperFormat: (PaperFormat) -> Unit,
    onSelectGrid: (GridStyle) -> Unit,
    onSelectInkColor: (InkColorPreset) -> Unit,
    onSelectDeskMaterial: (DeskMaterial) -> Unit,
    onToggleStylusOnly: (Boolean) -> Unit,
    onTogglePrediction: (Boolean) -> Unit,
    onToggleLeftHanded: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    OpenDialogShell(
        title = "纸墨案头设置",
        subtitle = "OpenUI 极简外观 · 笔锋粗细、宣纸物理与手写笔调校",
        onDismiss = onDismiss
    ) {
        OpenGroup("笔锋粗细") {
            BrushTipSizeControl(
                activeBrush = activeBrush,
                activeInkColor = activeInkColor,
                paperType = config.paperType,
                brushTipScale = config.brushTipScale,
                onBrushTipScaleChange = onBrushTipScaleChange
            )
        }

        OpenGroup("外观主题与案面") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppThemeMode.entries.forEach { mode ->
                    OpenSelectChip(
                        title = mode.displayName,
                        selected = mode == config.themeMode,
                        onClick = { onSelectThemeMode(mode) }
                    )
                }
            }
            OpenDivider()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskMaterial.entries.forEach { mat ->
                    OpenSelectChip(
                        title = mat.displayName,
                        selected = mat == config.deskMaterial,
                        swatch = if (mat.followsTheme) Open.page else Color(mat.primaryHex),
                        onClick = { onSelectDeskMaterial(mat) }
                    )
                }
            }
        }

        OpenGroup("宣纸画幅与纸性") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaperFormat.entries.forEach { fmt ->
                    OpenSelectChip(
                        title = fmt.displayName,
                        subtitle = fmt.subtitle,
                        selected = fmt == config.paperFormat,
                        onClick = { onSelectPaperFormat(fmt) }
                    )
                }
            }
            OpenDivider()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaperType.entries.forEach { paper ->
                    OpenSelectChip(
                        title = paper.displayName,
                        subtitle = paper.description,
                        selected = paper == config.paperType,
                        swatch = Color(paper.baseColorRgb[0], paper.baseColorRgb[1], paper.baseColorRgb[2]),
                        onClick = { onSelectPaper(paper) }
                    )
                }
            }
        }

        OpenGroup("辅助格线与墨色配方") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GridStyle.entries.forEach { grid ->
                    OpenSelectChip(
                        title = grid.displayName,
                        selected = grid == config.gridStyle,
                        onClick = { onSelectGrid(grid) }
                    )
                }
            }
            OpenDivider()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InkColorPreset.entries.forEach { color ->
                    OpenSelectChip(
                        title = color.displayName,
                        selected = color == activeInkColor,
                        swatch = Color(color.previewHex),
                        onClick = { onSelectInkColor(color) }
                    )
                }
            }
        }

        OpenGroup("手写笔与交互偏好") {
            OpenToggleRow(
                title = "仅手写笔落笔（OPPO Pen / Pencil 防误触）",
                subtitle = "开启后手指仅用于缩放与撤销；普通无笔手机请保持关闭",
                checked = config.stylusOnlyMode,
                onCheckedChange = onToggleStylusOnly
            )
            OpenDivider()
            OpenToggleRow(
                title = "高刷笔尖前瞻预测插值",
                subtitle = "前台低延迟预测 1 帧笔锋，120Hz/144Hz 跟手零拖影",
                checked = config.motionPredictionEnabled,
                onCheckedChange = onTogglePrediction
            )
            OpenDivider()
            OpenToggleRow(
                title = "左手习惯布局（横屏/展开态砚台置于左侧）",
                subtitle = "镜像切换文房器皿栏，适配左右手执笔习惯",
                checked = config.leftHandedDesk,
                onCheckedChange = onToggleLeftHanded
            )
        }
    }
}

@Composable
fun ExportAndGalleryDialog(
    savedArtworks: List<ArtworkDocument>,
    strokeCount: Int,
    hasActiveCopybook: Boolean,
    onExportPaperPng: (includeGrid: Boolean, includeCopybook: Boolean) -> Unit,
    onExportTransparentPng: () -> Unit,
    onSaveArchive: (title: String) -> Unit,
    onLoadArtwork: (ArtworkDocument, Boolean) -> Unit,
    onDeleteArtwork: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val t = Open
    var includeGrid by remember { mutableStateOf(false) }
    var includeCopybook by remember { mutableStateOf(false) }
    var titleInput by remember { mutableStateOf("墨研习作") }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val isCompact = LocalConfiguration.current.screenWidthDp < 600

    OpenDialogShell(
        title = "成作导出与作品集",
        subtitle = "当前宣纸已书写 $strokeCount 笔 · 支持无损 PNG 与笔画回放存档",
        onDismiss = onDismiss,
        scrollable = false
    ) {
        OpenGroup("导出成图") {
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OpenPrimaryButton(
                        text = "导出宣纸高清 PNG",
                        onClick = { onExportPaperPng(includeGrid, includeCopybook) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OpenSecondaryButton(
                        text = "导出透明墨迹层 PNG（去底）",
                        onClick = onExportTransparentPng,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OpenPrimaryButton(
                        text = "导出宣纸高清 PNG",
                        onClick = { onExportPaperPng(includeGrid, includeCopybook) },
                        modifier = Modifier.weight(1f)
                    )
                    OpenSecondaryButton(
                        text = "导出透明墨迹层 PNG（去底）",
                        onClick = onExportTransparentPng,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            OpenDivider()
            OpenToggleRow(
                title = "宣纸 PNG 保留辅助格线",
                subtitle = "关闭可获得纯粹无格的装裱宣纸成图",
                checked = includeGrid,
                onCheckedChange = { includeGrid = it }
            )
            if (hasActiveCopybook) {
                OpenDivider()
                OpenToggleRow(
                    title = "宣纸 PNG 保留临摹底帖",
                    subtitle = "默认关闭，仅导出您亲手书写的纯净墨迹",
                    checked = includeCopybook,
                    onCheckedChange = { includeCopybook = it }
                )
            }
        }

        OpenGroup("保存与管理笔画档案") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("作品题名") },
                    singleLine = true,
                    shape = RadiusLg,
                    colors = openUIFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OpenPrimaryButton(
                    text = "存盘",
                    onClick = { onSaveArchive(titleInput.ifBlank { "墨研习作" }) }
                )
            }
            OpenDivider()
            if (savedArtworks.isEmpty()) {
                Text(
                    text = "暂无已存档案。挥毫后点击「存盘」，或点击主界面「回放」观看《永》字八法示范。",
                    color = t.muted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 185.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(savedArtworks, key = { it.id }) { doc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RadiusMd)
                                .background(t.surface)
                                .border(0.8.dp, t.border, RadiusMd)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, color = t.ink, fontSize = 13.sp, fontWeight = OpenSemiBold)
                                Text(
                                    text = "${doc.paperType.displayName} · ${doc.strokes.size} 笔 · ${dateFmt.format(Date(doc.updatedAtMs))}",
                                    color = t.muted,
                                    fontSize = 11.sp,
                                    style = TnumStyle
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OpenSecondaryButton("打开", onClick = {
                                    onLoadArtwork(doc, false)
                                    onDismiss()
                                })
                                OpenPrimaryButton("回放", onClick = {
                                    onLoadArtwork(doc, true)
                                    onDismiss()
                                })
                                IconButton(onClick = { onDeleteArtwork(doc.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = t.muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OppoTuningDialog(
    config: DeskUiConfig,
    onOpenUpdater: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = Open
    val context = LocalContext.current

    OpenDialogShell(
        title = "多形态适配与高刷调优",
        subtitle = "${config.displayInfo.deviceModel} · ${config.activeFormFactor.label}",
        onDismiss = onDismiss
    ) {
        // OpenUI Live Telemetry Stat Grid
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .openCard(RadiusCard)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("当前显示模式", color = t.muted, fontSize = 11.sp, fontWeight = OpenMedium)
                Text(
                    text = DisplayRefreshController.formatRefreshBadge(config.displayInfo),
                    color = t.ink,
                    fontSize = 14.sp,
                    fontWeight = OpenSemiBold,
                    style = TnumStyle
                )
                Text("当前画幅：${config.paperFormat.displayName}", color = t.muted, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OpenBadge(text = "${config.measuredFps.roundToInt()} FPS", tone = OpenBadgeTone.TEAL)
                OpenBadge(text = config.activeFormFactor.label, tone = OpenBadgeTone.NEUTRAL)
            }
        }

        OpenGroup("设备调优清单") {
            ChecklistItem(
                "1. OPPO Find N5 折叠屏与悬停适配",
                "已接入 Jetpack WindowManager 实时感知硬件折痕：外屏折叠自动切换竖屏底部托盘；内屏展开自动切换宽幅书案与斗方 1:1；半折悬停上宣下砚避开折痕。折叠切换全程 GPU 保活不丢墨迹。"
            )
            OpenDivider()
            ChecklistItem(
                "2. 普通手机与手指运笔优化",
                "竖屏手机自动启用紧凑 OpenUI 顶栏与底部拇指可达的端砚/清水盂/四毫笔搁；无手写笔时自动启用停顿按压、加速提笔出锋的拟真压感，支持双指缩放与轻点撤销。"
            )
            OpenDivider()
            ChecklistItem(
                "3. OPPO Pad 2 (144Hz) / Find N5 (120Hz) 高刷与省电",
                "应用已锁定当前屏幕最高刷新率并开启 requestUnbufferedDispatch 无缓冲触控。若 ColorOS 仍锁 60Hz，请在「应用专属刷新率」手动指定高刷，并关闭电池优化。"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OpenSecondaryButton(
                text = "显示与高刷",
                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } },
                modifier = Modifier.weight(1f)
            )
            OpenSecondaryButton(
                text = "电池白名单",
                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } },
                modifier = Modifier.weight(1f)
            )
            OpenPrimaryButton(
                text = "检查更新",
                onClick = {
                    onDismiss()
                    onOpenUpdater()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopybookPickerDialog(
    activeCopybook: CopybookTemplate?,
    activeFontStyle: CalligraphyFontStyle,
    copybookOpacity: Float,
    copybookTintMode: CopybookTintMode,
    onSelectTemplate: (CopybookTemplate?, matchRecommendedPreset: Boolean) -> Unit,
    onFontStyleChange: (CalligraphyFontStyle) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onTintModeChange: (CopybookTintMode) -> Unit,
    onPlayDemoYong: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = Open
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(CopybookCategory.ALL) }
    var matchRecommended by remember { mutableStateOf(true) }

    val fontFamilies = remember {
        CalligraphyFontStyle.entries.associateWith { style ->
            FontFamily(CopybookRasterizer.getTypeface(context, style))
        }
    }

    val filtered = remember(selectedCategory) {
        if (selectedCategory == CopybookCategory.ALL) CopybookLibrary.allTemplates
        else CopybookLibrary.allTemplates.filter { it.category == selectedCategory }
    }

    OpenDialogShell(
        title = "名家碑帖与诗词临摹库",
        subtitle = "内置三套真实毛笔书法字库 · 导出成图默认隐藏底帖",
        onDismiss = onDismiss,
        scrollable = false
    ) {
        if (activeCopybook != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .openCard(RadiusCard)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OpenBadge("临摹中", OpenBadgeTone.INFO)
                        Text(activeCopybook.title, color = t.ink, fontSize = 13.5.sp, fontWeight = OpenSemiBold)
                    }
                    OpenBadge(
                        text = "收起字帖",
                        tone = OpenBadgeTone.DANGER,
                        modifier = Modifier.clickable { onSelectTemplate(null, false) }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("深浅 ${(copybookOpacity * 100).roundToInt()}%", color = t.muted, fontSize = 11.5.sp, style = TnumStyle)
                    Slider(
                        value = copybookOpacity,
                        onValueChange = onOpacityChange,
                        valueRange = 0.10f..0.78f,
                        colors = SliderDefaults.colors(
                            thumbColor = t.ink,
                            activeTrackColor = t.ink,
                            inactiveTrackColor = t.surfaceStrong
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CopybookTintMode.entries.forEach { mode ->
                        OpenSelectChip(
                            title = mode.displayName,
                            selected = mode == copybookTintMode,
                            swatch = Color(mode.tintRgb[0], mode.tintRgb[1], mode.tintRgb[2]),
                            onClick = { onTintModeChange(mode) }
                        )
                    }
                    CalligraphyFontStyle.entries.forEach { style ->
                        OpenSelectChip(
                            title = style.shortName,
                            selected = style == activeFontStyle,
                            onClick = { onFontStyleChange(style) }
                        )
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CopybookCategory.entries.forEach { cat ->
                OpenSelectChip(
                    title = cat.displayName,
                    selected = cat == selectedCategory,
                    onClick = { selectedCategory = cat }
                )
            }
        }

        OpenToggleRow(
            title = "选帖时自动匹配推荐宣纸与格线",
            subtitle = "例如《千字文》配米字格，「福」字配洒金红宣",
            checked = matchRecommended,
            onCheckedChange = { matchRecommended = it }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { item ->
                val isSelected = activeCopybook?.id == item.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RadiusCard)
                        .background(t.canvas)
                        .border(if (isSelected) 1.4.dp else 1.dp, if (isSelected) t.ink else t.border, RadiusCard)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(item.title, color = t.ink, fontSize = 14.sp, fontWeight = OpenSemiBold, letterSpacing = (-0.2).sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                OpenBadge(item.source, OpenBadgeTone.NEUTRAL)
                                OpenBadge(item.defaultFontStyle.shortName, OpenBadgeTone.INFO)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (item.hasDemoReplay) {
                                OpenSecondaryButton("示范", onClick = {
                                    onSelectTemplate(item, matchRecommended)
                                    onDismiss()
                                    onPlayDemoYong()
                                })
                            }
                            OpenPrimaryButton(
                                text = if (isSelected) "已选" else "临摹",
                                onClick = {
                                    onSelectTemplate(item, matchRecommended)
                                    onDismiss()
                                }
                            )
                        }
                    }
                    Text(
                        text = item.lines.joinToString("  "),
                        color = t.ink.copy(alpha = 0.88f),
                        fontFamily = fontFamilies[item.defaultFontStyle],
                        fontSize = 21.sp,
                        lineHeight = 29.sp
                    )
                    Text(
                        text = "${item.tipNote}（推荐：${item.recommendedPaper.displayName} · ${item.recommendedFormat.displayName}）",
                        color = t.muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdateDialog(
    state: UpdateUiState,
    onSelectRoute: (UpdateMirrorRoute) -> Unit,
    onCheckNow: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = Open
    val context = LocalContext.current

    OpenDialogShell(
        title = "检查更新 · 墨研 MoYan",
        subtitle = "当前版本 v${state.currentVersion} · GitHub Release 直连与加速镜像",
        onDismiss = onDismiss
    ) {
        OpenGroup("下载与检查线路") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UpdateMirrorRoute.entries.forEach { route ->
                    OpenSelectChip(
                        title = route.displayName,
                        subtitle = route.subtitle,
                        selected = route == state.selectedRoute,
                        onClick = { onSelectRoute(route) }
                    )
                }
            }
        }

        OpenGroup("版本状态") {
            when (state.status) {
                UpdateStatus.IDLE -> {
                    Text("点击下方「检查最新版本」从 GitHub 获取最新正式安装包。", color = t.muted, fontSize = 12.5.sp)
                }
                UpdateStatus.CHECKING -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = t.ink, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(state.message ?: "正在检查更新…", color = t.ink, fontSize = 12.5.sp)
                    }
                }
                UpdateStatus.UP_TO_DATE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OpenBadge("已是最新版本", OpenBadgeTone.SUCCESS)
                        Text(state.message ?: "当前已是最新版本", color = t.ink, fontSize = 13.sp, fontWeight = OpenMedium)
                        state.release?.let { rel ->
                            Text("远端最新：${rel.tagName}（发布于 ${rel.publishedAt}）", color = t.muted, fontSize = 11.5.sp, style = TnumStyle)
                        }
                    }
                }
                UpdateStatus.UPDATE_AVAILABLE,
                UpdateStatus.DOWNLOADING,
                UpdateStatus.VERIFYING,
                UpdateStatus.READY_TO_INSTALL -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.release?.let { rel ->
                            val sizeMb = rel.apkSizeBytes / (1024f * 1024f)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OpenBadge(rel.tagName, OpenBadgeTone.INFO)
                                OpenBadge("${"%.2f".format(sizeMb)} MiB", OpenBadgeTone.NEUTRAL)
                            }
                            Text(rel.displayTitle, color = t.ink, fontSize = 14.sp, fontWeight = OpenSemiBold)
                            if (rel.releaseNotes.isNotBlank()) {
                                OpenMarkdownView(markdown = rel.releaseNotes)
                            }
                        }
                        if (state.status == UpdateStatus.DOWNLOADING) {
                            val doneMb = state.downloadedBytes / (1024f * 1024f)
                            val totalMb = (state.totalBytes.coerceAtLeast(1L)) / (1024f * 1024f)
                            LinearProgressIndicator(
                                progress = { state.progress },
                                color = t.ink,
                                trackColor = t.surfaceStrong,
                                modifier = Modifier.fillMaxWidth().clip(PillShape)
                            )
                            Text(
                                text = "已下载 ${"%.2f".format(doneMb)} / ${"%.2f".format(totalMb)} MiB · ${(state.progress * 100).roundToInt()}% · ${state.speedKbPerSec.roundToInt()} KB/s",
                                color = t.ink,
                                fontSize = 11.5.sp,
                                style = TnumStyle
                            )
                        } else if (state.status == UpdateStatus.VERIFYING) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = t.teal, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Text(state.message ?: "正在校验安装包…", color = t.teal, fontSize = 12.sp)
                            }
                        } else if (state.status == UpdateStatus.READY_TO_INSTALL) {
                            OpenBadge("SHA-256 与包名校验通过", OpenBadgeTone.SUCCESS)
                            Text(state.message ?: "校验通过，点击下方按钮即可安装", color = t.ink, fontSize = 12.sp)
                        }
                    }
                }
                UpdateStatus.ERROR -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OpenBadge("检查或下载失败", OpenBadgeTone.DANGER)
                        Text(state.message ?: "网络异常，请切换线路重试", color = t.danger, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state.status) {
                UpdateStatus.DOWNLOADING -> {
                    OpenPrimaryButton("取消下载", onClick = onCancelDownload, destructive = true, modifier = Modifier.weight(1f))
                }
                UpdateStatus.READY_TO_INSTALL -> {
                    OpenPrimaryButton("调起安装器安装", onClick = onInstall, modifier = Modifier.weight(1f))
                }
                UpdateStatus.UPDATE_AVAILABLE -> {
                    OpenPrimaryButton("下载最新安装包", onClick = onDownload, modifier = Modifier.weight(1f))
                }
                else -> {
                    OpenPrimaryButton(
                        text = "检查最新版本",
                        onClick = onCheckNow,
                        enabled = state.status != UpdateStatus.CHECKING && state.status != UpdateStatus.VERIFYING,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            OpenSecondaryButton(
                text = "GitHub 发布页",
                onClick = {
                    runCatching {
                        val target = state.release?.htmlUrl ?: AppUpdateManager.RELEASES_PAGE_URL
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                    }
                }
            )
        }
    }
}

@Composable
fun ReplayControlBar(
    state: ReplayUiState,
    onTogglePause: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = Open
    val isCompact = LocalConfiguration.current.screenWidthDp < 520

    Row(
        modifier = modifier
            .shadow(3.dp, PillShape, ambientColor = Color.Black.copy(0.08f))
            .clip(PillShape)
            .background(t.canvas)
            .border(1.dp, t.borderStrong, PillShape)
            .padding(horizontal = if (isCompact) 10.dp else 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp)
    ) {
        IconButton(onClick = onTogglePause, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = "暂停/继续",
                tint = t.ink
            )
        }
        Column(modifier = Modifier.width(if (isCompact) 90.dp else 140.dp)) {
            val titlePrefix = if (state.isDemoMode) "永字示范" else "笔画回放"
            Text(
                text = "$titlePrefix ${state.currentStrokeIndex}/${state.totalStrokes}",
                color = t.ink,
                fontSize = 10.5.sp,
                fontWeight = OpenMedium,
                style = TnumStyle
            )
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                color = t.ink,
                trackColor = t.surfaceStrong,
                modifier = Modifier.fillMaxWidth().clip(PillShape)
            )
        }
        val speeds = if (isCompact) listOf(1f, 2f, 4f) else listOf(1f, 2f, 4f, 8f)
        speeds.forEach { spd ->
            val active = state.speedMultiplier == spd
            Text(
                text = "${spd.toInt()}x",
                color = if (active) t.onInk else t.ink,
                fontSize = 10.5.sp,
                fontWeight = OpenSemiBold,
                style = TnumStyle,
                modifier = Modifier
                    .clip(PillShape)
                    .background(if (active) t.ink else t.surface)
                    .clickable { onSelectSpeed(spd) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Row(
            modifier = Modifier
                .clip(PillShape)
                .background(t.dangerSoft)
                .border(0.8.dp, t.danger.copy(alpha = 0.28f), PillShape)
                .clickable(onClick = onStop)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                Icons.Rounded.Stop,
                contentDescription = if (state.isDemoMode) "结束并清除示范" else "结束回放",
                tint = t.danger,
                modifier = Modifier.size(14.dp)
            )
            if (!isCompact) {
                Text(
                    text = if (state.isDemoMode) "结束清除" else "结束",
                    color = t.danger,
                    fontSize = 10.5.sp,
                    fontWeight = OpenSemiBold
                )
            }
        }
    }
}

@Composable
fun DemoCompletedBar(
    onReplay: () -> Unit,
    onClearDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = Open
    Row(
        modifier = modifier
            .shadow(3.dp, PillShape, ambientColor = Color.Black.copy(0.08f))
            .clip(PillShape)
            .background(t.canvas)
            .border(1.dp, t.borderStrong, PillShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "《永》字示范已播完",
            color = t.ink,
            fontSize = 11.5.sp,
            fontWeight = OpenMedium
        )
        Row(
            modifier = Modifier
                .clip(PillShape)
                .background(t.surface)
                .border(0.8.dp, t.border, PillShape)
                .clickable(onClick = onReplay)
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Rounded.Replay, contentDescription = "重播", tint = t.ink, modifier = Modifier.size(13.dp))
            Text("重播", color = t.ink, fontSize = 11.sp, fontWeight = OpenMedium)
        }
        Row(
            modifier = Modifier
                .clip(PillShape)
                .background(t.danger)
                .clickable(onClick = onClearDemo)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "清除永字", tint = Color.White, modifier = Modifier.size(13.dp))
            Text("清除永字", color = Color.White, fontSize = 11.sp, fontWeight = OpenSemiBold)
        }
    }
}

@Composable
private fun ChecklistItem(title: String, body: String) {
    val t = Open
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = t.ink, fontSize = 13.sp, fontWeight = OpenSemiBold, letterSpacing = (-0.15).sp)
        Text(body, color = t.muted, fontSize = 11.5.sp, lineHeight = 17.sp, fontWeight = OpenNormal)
    }
}
