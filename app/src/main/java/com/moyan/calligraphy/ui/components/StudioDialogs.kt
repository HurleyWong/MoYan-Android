package com.moyan.calligraphy.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moyan.calligraphy.data.AppUpdateManager
import com.moyan.calligraphy.data.UpdateMirrorRoute
import com.moyan.calligraphy.data.UpdateStatus
import com.moyan.calligraphy.data.UpdateUiState
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.model.ArtworkDocument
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
import com.moyan.calligraphy.ui.theme.MoYanColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun adaptiveDialogWidthFraction(): Float {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp < 600 -> 0.94f
        widthDp < 860 -> 0.78f
        else -> 0.58f
    }
}

@Composable
private fun adaptiveDialogMaxHeightDp(): Int {
    val heightDp = LocalConfiguration.current.screenHeightDp
    return (heightDp * 0.86f).roundToInt().coerceIn(320, 660)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsDialog(
    config: DeskUiConfig,
    activeInkColor: InkColorPreset,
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
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "纸墨案头设置",
                        color = MoYanColors.XuanIvory,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // 1. Paper Format (Adapts across Phone / Find N5 Fold / Tablet!)
                SectionTitle("宣纸画幅（折叠/旋转时自动保持比例，切换画幅将铺新纸）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaperFormat.entries.forEach { fmt ->
                        SelectChip(
                            title = fmt.displayName,
                            subtitle = fmt.subtitle,
                            selected = fmt == config.paperFormat,
                            swatch = null,
                            onClick = { onSelectPaperFormat(fmt) }
                        )
                    }
                }

                // 2. Paper stock selector
                SectionTitle("宣纸纸性（影响洇墨速度与飞白肌理）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaperType.entries.forEach { paper ->
                        SelectChip(
                            title = paper.displayName,
                            subtitle = paper.description,
                            selected = paper == config.paperType,
                            swatch = Color(paper.baseColorRgb[0], paper.baseColorRgb[1], paper.baseColorRgb[2]),
                            onClick = { onSelectPaper(paper) }
                        )
                    }
                }

                // 3. Grid lines
                SectionTitle("辅助格线（墨迹覆盖格线之上）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GridStyle.entries.forEach { grid ->
                        SelectChip(
                            title = grid.displayName,
                            subtitle = null,
                            selected = grid == config.gridStyle,
                            swatch = null,
                            onClick = { onSelectGrid(grid) }
                        )
                    }
                }

                // 4. Ink color
                SectionTitle("墨色配方")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkColorPreset.entries.forEach { color ->
                        SelectChip(
                            title = color.displayName,
                            subtitle = null,
                            selected = color == activeInkColor,
                            swatch = Color(color.previewHex),
                            onClick = { onSelectInkColor(color) }
                        )
                    }
                }

                // 5. Desk surface
                SectionTitle("书桌案面")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeskMaterial.entries.forEach { mat ->
                        SelectChip(
                            title = mat.displayName,
                            subtitle = null,
                            selected = mat == config.deskMaterial,
                            swatch = Color(mat.primaryHex),
                            onClick = { onSelectDeskMaterial(mat) }
                        )
                    }
                }

                HorizontalDivider(color = MoYanColors.PanelBorder)

                // 6. Stylus & ergonomics toggles
                ToggleRow(
                    title = "仅手写笔落笔（OPPO Pen / Pencil 防误触）",
                    subtitle = "开启后手指仅用于双指缩放与轻点撤销；无手写笔的手机请保持关闭",
                    checked = config.stylusOnlyMode,
                    onCheckedChange = onToggleStylusOnly
                )
                ToggleRow(
                    title = "高刷笔尖前瞻预测插值",
                    subtitle = "前台低延迟预测 1 帧笔锋，120Hz/144Hz 跟手零拖影",
                    checked = config.motionPredictionEnabled,
                    onCheckedChange = onTogglePrediction
                )
                ToggleRow(
                    title = "左手习惯布局（横屏/展开态砚台置于左侧）",
                    subtitle = "镜像切换文房器皿栏，适配左右手执笔习惯",
                    checked = config.leftHandedDesk,
                    onCheckedChange = onToggleLeftHanded
                )
            }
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
    var includeGrid by remember { mutableStateOf(false) }
    var includeCopybook by remember { mutableStateOf(false) }
    var titleInput by remember { mutableStateOf("墨研习作") }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val widthFrac = adaptiveDialogWidthFraction()
    val maxHeight = adaptiveDialogMaxHeightDp().dp
    val isCompact = LocalConfiguration.current.screenWidthDp < 600

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(widthFrac)
                .heightIn(max = maxHeight),
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "成作导出与作品集（$strokeCount 笔）",
                        color = MoYanColors.XuanIvory,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // Stack export buttons vertically on narrow phone screens
                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onExportPaperPng(includeGrid, includeCopybook) },
                            colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.BrassGold),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("导出宣纸高清 PNG", color = MoYanColors.InkBlack, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onExportTransparentPng,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("导出透明墨迹层 PNG（去底）", color = MoYanColors.XuanIvory)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onExportPaperPng(includeGrid, includeCopybook) },
                            colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.BrassGold),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("导出宣纸高清 PNG", color = MoYanColors.InkBlack, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onExportTransparentPng,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("导出透明墨迹层 PNG（去底）", color = MoYanColors.XuanIvory)
                        }
                    }
                }

                ToggleRow(
                    title = "宣纸 PNG 保留辅助格线",
                    subtitle = "关闭可获得纯粹无格的宣纸装裱成图",
                    checked = includeGrid,
                    onCheckedChange = { includeGrid = it }
                )
                if (hasActiveCopybook) {
                    ToggleRow(
                        title = "宣纸 PNG 保留临摹底帖",
                        subtitle = "默认关闭，仅导出您亲手书写的纯净墨迹",
                        checked = includeCopybook,
                        onCheckedChange = { includeCopybook = it }
                    )
                }

                HorizontalDivider(color = MoYanColors.PanelBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("作品题名", color = MoYanColors.MutedText) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSaveArchive(titleInput.ifBlank { "墨研习作" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.VermilionSeal)
                    ) {
                        Text("存盘", color = MoYanColors.XuanIvory)
                    }
                }

                SectionTitle("已存笔画档案（支持动态回放）")
                if (savedArtworks.isEmpty()) {
                    Text(
                        text = "暂无已存作品。书写后点击「存盘」，或点击「回放」观看《永》字八法示范。",
                        color = MoYanColors.MutedText,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedArtworks, key = { it.id }) { doc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22FFFFFF))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doc.title,
                                        color = MoYanColors.XuanIvory,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${doc.paperType.displayName} · ${doc.strokes.size} 笔 · ${dateFmt.format(Date(doc.updatedAtMs))}",
                                        color = MoYanColors.MutedText,
                                        fontSize = 11.sp
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(onClick = {
                                        onLoadArtwork(doc, false)
                                        onDismiss()
                                    }) {
                                        Text("打开", fontSize = 11.sp, color = MoYanColors.XuanIvory)
                                    }
                                    Button(
                                        onClick = {
                                            onLoadArtwork(doc, true)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.CeladonJade)
                                    ) {
                                        Text("回放", fontSize = 11.sp, color = MoYanColors.InkBlack)
                                    }
                                    IconButton(onClick = { onDeleteArtwork(doc.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "删除", tint = MoYanColors.MutedText)
                                    }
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
    val context = LocalContext.current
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
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "多形态适配与高刷调优",
                        color = MoYanColors.XuanIvory,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // Live multi-device telemetry box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x288AA89C))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("当前形态 · ${config.displayInfo.deviceModel}", color = MoYanColors.MutedText, fontSize = 11.sp)
                            Text(
                                config.activeFormFactor.label,
                                color = MoYanColors.BrassGold,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("实时 GL 帧率", color = MoYanColors.MutedText, fontSize = 11.sp)
                            Text(
                                "${config.measuredFps.roundToInt()} FPS",
                                color = MoYanColors.XuanIvory,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = "屏幕模式：${DisplayRefreshController.formatRefreshBadge(config.displayInfo)} · 画幅 ${config.paperFormat.displayName}",
                        color = MoYanColors.WarmParchment.copy(alpha = 0.88f),
                        fontSize = 11.sp
                    )
                }

                ChecklistItem(
                    "1. OPPO Find N5 折叠屏与悬停适配",
                    "已接入 Jetpack WindowManager 实时感知折痕与开合状态：外屏折叠自动切换竖屏底部托盘（默认竖幅 5:7）；内屏展开自动切换方形书桌（推荐斗方 1:1）；半折悬停自动将宣纸置于上半屏、端砚/清水盂/笔搁置于下半屏避开折痕。折叠切换全程保留 GPU 湿墨与干墨不丢稿。建议在 ColorOS「大屏专区 → 应用显示比例」设为全屏显示。"
                )
                ChecklistItem(
                    "2. 普通手机与手指运笔优化",
                    "竖屏手机自动启用紧凑顶栏与底部拇指可达的动态端砚/清水盂/四毫笔搁；无手写笔时自动启用停顿按压、加速提笔出锋的拟真压感算法，并支持双指缩放局部细写与双指轻点撤销。"
                )
                ChecklistItem(
                    "3. OPPO Pad 2 (144Hz) / Find N5 (120Hz) 高刷与省电调优",
                    "应用已自动锁定当前屏幕最高刷新率并启用 requestUnbufferedDispatch 无缓冲触控。若 ColorOS 仍锁 60Hz，请在「应用专属刷新率」手动指定 120Hz/144Hz，并将「墨研」加入电池不优化白名单。"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("显示与高刷", color = MoYanColors.XuanIvory, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("电池白名单", color = MoYanColors.XuanIvory, fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenUpdater()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.BrassGold),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("检查更新", color = MoYanColors.InkBlack, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * Curated classical poetry & famous calligraphy stele copybook picker (名家碑帖与经典诗词临摹库).
 */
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
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(CopybookCategory.ALL) }
    var matchRecommended by remember { mutableStateOf(true) }
    val widthFrac = adaptiveDialogWidthFraction()
    val maxHeight = adaptiveDialogMaxHeightDp().dp

    // Genuine bundled Chinese brush calligraphy FontFamilies for live card preview
    val fontFamilies = remember {
        CalligraphyFontStyle.entries.associateWith { style ->
            FontFamily(CopybookRasterizer.getTypeface(context, style))
        }
    }

    val filtered = remember(selectedCategory) {
        if (selectedCategory == CopybookCategory.ALL) CopybookLibrary.allTemplates
        else CopybookLibrary.allTemplates.filter { it.category == selectedCategory }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(widthFrac)
                .heightIn(max = maxHeight),
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("名家碑帖与诗词临摹库", color = MoYanColors.XuanIvory, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("字帖铺于宣纸与墨迹之间，导出成图默认隐藏底帖", color = MoYanColors.MutedText, fontSize = 11.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // Active copybook live controls (opacity + 淡墨/朱红描红 + clear)
                if (activeCopybook != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x28C8A662))
                            .border(1.dp, MoYanColors.BrassGold.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "当前临摹：${activeCopybook.title}",
                                color = MoYanColors.XuanIvory,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "收起字帖",
                                color = MoYanColors.VermilionSeal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x28B83B2A))
                                    .clickable { onSelectTemplate(null, false) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("深浅 ${(copybookOpacity * 100).roundToInt()}%", color = MoYanColors.WarmParchment, fontSize = 11.sp)
                            Slider(
                                value = copybookOpacity,
                                onValueChange = onOpacityChange,
                                valueRange = 0.10f..0.78f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MoYanColors.BrassGold,
                                    activeTrackColor = MoYanColors.BrassGold
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CopybookTintMode.entries.forEach { mode ->
                                SelectChip(
                                    title = mode.displayName,
                                    subtitle = null,
                                    selected = mode == copybookTintMode,
                                    swatch = Color(mode.tintRgb[0], mode.tintRgb[1], mode.tintRgb[2]),
                                    onClick = { onTintModeChange(mode) }
                                )
                            }
                        }
                        // Allow overriding the bundled brush calligraphy font style on the fly
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CalligraphyFontStyle.entries.forEach { style ->
                                SelectChip(
                                    title = style.shortName,
                                    subtitle = null,
                                    selected = style == activeFontStyle,
                                    swatch = null,
                                    onClick = { onFontStyleChange(style) }
                                )
                            }
                        }
                    }
                }

                // Category tabs
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CopybookCategory.entries.forEach { cat ->
                        SelectChip(
                            title = cat.displayName,
                            subtitle = null,
                            selected = cat == selectedCategory,
                            swatch = null,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }

                ToggleRow(
                    title = "选帖时自动匹配推荐宣纸与格线",
                    subtitle = "例如《千字文》自动配米字格，「福」字自动配洒金红宣",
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) Color(0x30C8A662) else Color(0x1CFFFFFF))
                                .border(
                                    1.dp,
                                    if (isSelected) MoYanColors.BrassGold else MoYanColors.PanelBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, color = MoYanColors.XuanIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("${item.source} · ${item.styleLabel}", color = MoYanColors.BrassGold, fontSize = 11.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (item.hasDemoReplay) {
                                        OutlinedButton(onClick = {
                                            onSelectTemplate(item, matchRecommended)
                                            onDismiss()
                                            onPlayDemoYong()
                                        }) {
                                            Text("示范", color = MoYanColors.CeladonJade, fontSize = 11.sp)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            onSelectTemplate(item, matchRecommended)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.BrassGold)
                                    ) {
                                        Text(
                                            if (isSelected) "已选" else "临摹",
                                            color = MoYanColors.InkBlack,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Text(
                                text = item.lines.joinToString("  "),
                                color = MoYanColors.WarmParchment,
                                fontFamily = fontFamilies[item.defaultFontStyle],
                                fontSize = 20.sp,
                                lineHeight = 28.sp
                            )
                            Text(
                                text = "${item.tipNote}（推荐：${item.recommendedPaper.displayName} · ${item.recommendedFormat.displayName}）",
                                color = MoYanColors.MutedText,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * In-app GitHub Release update dialog supporting direct & China mirror download routes,
 * SHA-256 verification, and one-tap Android system package installer launch.
 */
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
    val context = LocalContext.current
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
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("检查更新 · 墨研 MoYan", color = MoYanColors.XuanIvory, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("当前已安装版本：v${state.currentVersion}", color = MoYanColors.MutedText, fontSize = 11.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // Download route switcher (Direct + China GitHub Mirrors)
                SectionTitle("下载与检查线路（国内推荐使用加速镜像）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UpdateMirrorRoute.entries.forEach { route ->
                        SelectChip(
                            title = route.displayName,
                            subtitle = route.subtitle,
                            selected = route == state.selectedRoute,
                            swatch = null,
                            onClick = { onSelectRoute(route) }
                        )
                    }
                }

                // Status card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x20FFFFFF))
                        .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (state.status) {
                        UpdateStatus.IDLE -> {
                            Text("点击下方「检查最新版本」从 GitHub 获取最新正式安装包。", color = MoYanColors.WarmParchment, fontSize = 12.sp)
                        }
                        UpdateStatus.CHECKING -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(color = MoYanColors.BrassGold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Text(state.message ?: "正在检查更新…", color = MoYanColors.XuanIvory, fontSize = 12.sp)
                            }
                        }
                        UpdateStatus.UP_TO_DATE -> {
                            Text(state.message ?: "当前已是最新版本", color = MoYanColors.CeladonJade, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            state.release?.let { rel ->
                                Text("远端最新版本：${rel.tagName}（发布于 ${rel.publishedAt}）", color = MoYanColors.MutedText, fontSize = 11.sp)
                            }
                        }
                        UpdateStatus.UPDATE_AVAILABLE,
                        UpdateStatus.DOWNLOADING,
                        UpdateStatus.VERIFYING,
                        UpdateStatus.READY_TO_INSTALL -> {
                            state.release?.let { rel ->
                                val sizeMb = rel.apkSizeBytes / (1024f * 1024f)
                                Text(
                                    text = "${rel.displayTitle}（${rel.tagName} · ${"%.2f".format(sizeMb)} MiB）",
                                    color = MoYanColors.BrassGold,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (rel.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = rel.releaseNotes.take(460),
                                        color = MoYanColors.WarmParchment.copy(alpha = 0.9f),
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                            if (state.status == UpdateStatus.DOWNLOADING) {
                                val doneMb = state.downloadedBytes / (1024f * 1024f)
                                val totalMb = (state.totalBytes.coerceAtLeast(1L)) / (1024f * 1024f)
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    color = MoYanColors.BrassGold,
                                    trackColor = Color(0x33FFFFFF),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "已下载 ${"%.2f".format(doneMb)} / ${"%.2f".format(totalMb)} MiB · ${(state.progress * 100).roundToInt()}% · ${state.speedKbPerSec.roundToInt()} KB/s",
                                    color = MoYanColors.XuanIvory,
                                    fontSize = 11.sp
                                )
                            } else if (state.status == UpdateStatus.VERIFYING) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(color = MoYanColors.CeladonJade, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Text(state.message ?: "正在校验安装包…", color = MoYanColors.CeladonJade, fontSize = 12.sp)
                                }
                            } else if (state.status == UpdateStatus.READY_TO_INSTALL) {
                                Text(
                                    text = state.message ?: "安装包校验通过，点击下方按钮即可调起安装器",
                                    color = MoYanColors.CeladonJade,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        UpdateStatus.ERROR -> {
                            Text(state.message ?: "检查更新失败", color = MoYanColors.VermilionSeal, fontSize = 12.sp)
                        }
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (state.status) {
                        UpdateStatus.DOWNLOADING -> {
                            OutlinedButton(onClick = onCancelDownload, modifier = Modifier.weight(1f)) {
                                Text("取消下载", color = MoYanColors.VermilionSeal)
                            }
                        }
                        UpdateStatus.READY_TO_INSTALL -> {
                            Button(
                                onClick = onInstall,
                                colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.CeladonJade),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("调起安装器安装", color = MoYanColors.InkBlack, fontWeight = FontWeight.Bold)
                            }
                        }
                        UpdateStatus.UPDATE_AVAILABLE -> {
                            Button(
                                onClick = onDownload,
                                colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.BrassGold),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("下载最新安装包", color = MoYanColors.InkBlack, fontWeight = FontWeight.Bold)
                            }
                        }
                        else -> {
                            Button(
                                onClick = onCheckNow,
                                enabled = state.status != UpdateStatus.CHECKING && state.status != UpdateStatus.VERIFYING,
                                colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.BrassGold),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("检查最新版本", color = MoYanColors.InkBlack, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val target = state.release?.htmlUrl ?: AppUpdateManager.RELEASES_PAGE_URL
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                            }
                        }
                    ) {
                        Text("GitHub 发布页", color = MoYanColors.XuanIvory, fontSize = 12.sp)
                    }
                }
            }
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
    val isCompact = LocalConfiguration.current.screenWidthDp < 520

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MoYanColors.PanelDark)
            .border(1.dp, MoYanColors.BrassGold.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(horizontal = if (isCompact) 10.dp else 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp)
    ) {
        IconButton(onClick = onTogglePause, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = "暂停/继续",
                tint = MoYanColors.BrassGold
            )
        }
        Column(modifier = Modifier.width(if (isCompact) 92.dp else 144.dp)) {
            Text(
                text = "回放 ${state.currentStrokeIndex}/${state.totalStrokes}",
                color = MoYanColors.XuanIvory,
                fontSize = 10.sp
            )
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                color = MoYanColors.BrassGold,
                trackColor = Color(0x33FFFFFF),
                modifier = Modifier.fillMaxWidth()
            )
        }
        val speeds = if (isCompact) listOf(1f, 2f, 4f) else listOf(1f, 2f, 4f, 8f)
        speeds.forEach { spd ->
            val active = state.speedMultiplier == spd
            Text(
                text = "${spd.toInt()}x",
                color = if (active) MoYanColors.InkBlack else MoYanColors.WarmParchment,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) MoYanColors.BrassGold else Color(0x22FFFFFF))
                    .clickable { onSelectSpeed(spd) }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }
        IconButton(onClick = onStop, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.Stop, contentDescription = "结束回放", tint = MoYanColors.VermilionSeal)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = MoYanColors.BrassGold,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun SelectChip(
    title: String,
    subtitle: String?,
    selected: Boolean,
    swatch: Color?,
    onClick: () -> Unit
) {
    val bg = if (selected) MoYanColors.BrassGold.copy(alpha = 0.24f) else Color(0x1EFFFFFF)
    val border = if (selected) MoYanColors.BrassGold else MoYanColors.PanelBorder
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (swatch != null) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(1.dp, Color(0x55FFFFFF), CircleShape)
            )
        }
        Column {
            Text(
                text = title,
                color = MoYanColors.XuanIvory,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
            if (subtitle != null) {
                Text(text = subtitle, color = MoYanColors.MutedText, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = MoYanColors.XuanIvory, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MoYanColors.MutedText, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MoYanColors.InkBlack,
                checkedTrackColor = MoYanColors.BrassGold
            )
        )
    }
}

@Composable
private fun ChecklistItem(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x18FFFFFF))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = MoYanColors.BrassGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(body, color = MoYanColors.WarmParchment.copy(alpha = 0.9f), fontSize = 11.sp, lineHeight = 16.sp)
    }
}
