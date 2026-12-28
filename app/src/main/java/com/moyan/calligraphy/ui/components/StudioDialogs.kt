package com.moyan.calligraphy.ui.components

import android.content.Intent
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.model.ArtworkDocument
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperType
import com.moyan.calligraphy.render.DisplayRefreshController
import com.moyan.calligraphy.ui.DeskUiConfig
import com.moyan.calligraphy.ui.theme.MoYanColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsDialog(
    config: DeskUiConfig,
    activeInkColor: InkColorPreset,
    onSelectPaper: (PaperType) -> Unit,
    onSelectGrid: (GridStyle) -> Unit,
    onSelectInkColor: (InkColorPreset) -> Unit,
    onSelectDeskMaterial: (DeskMaterial) -> Unit,
    onToggleStylusOnly: (Boolean) -> Unit,
    onTogglePrediction: (Boolean) -> Unit,
    onToggleLeftHanded: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .heightIn(max = 580.dp),
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "纸墨案头设置",
                        color = MoYanColors.XuanIvory,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // 1. Paper stock selector
                SectionTitle("宣纸纸性（影响洇墨速度与飞白肌理）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaperType.entries.forEach { paper ->
                        val selected = paper == config.paperType
                        SelectChip(
                            title = paper.displayName,
                            subtitle = paper.description,
                            selected = selected,
                            swatch = Color(paper.baseColorRgb[0], paper.baseColorRgb[1], paper.baseColorRgb[2]),
                            onClick = { onSelectPaper(paper) }
                        )
                    }
                }

                // 2. Grid lines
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

                // 3. Ink color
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

                // 4. Desk surface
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

                // 5. OPPO Pencil & ergonomics toggles
                ToggleRow(
                    title = "仅 OPPO Pencil 落笔（严格手掌防误触）",
                    subtitle = "开启后手指仅用于双指缩放/轻点撤销，防止侧掌误触",
                    checked = config.stylusOnlyMode,
                    onCheckedChange = onToggleStylusOnly
                )
                ToggleRow(
                    title = "144Hz 笔尖前瞻预测插值",
                    subtitle = "前台低延迟预测 1 帧笔锋，落纸跟手零拖影",
                    checked = config.motionPredictionEnabled,
                    onCheckedChange = onTogglePrediction
                )
                ToggleRow(
                    title = "左手习惯布局（砚台清水盂置于左侧）",
                    subtitle = "镜像切换文房器皿区，适配左右手书写习惯",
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
    onExportPaperPng: (includeGrid: Boolean) -> Unit,
    onExportTransparentPng: () -> Unit,
    onSaveArchive: (title: String) -> Unit,
    onLoadArtwork: (ArtworkDocument, Boolean) -> Unit,
    onDeleteArtwork: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var includeGrid by remember { mutableStateOf(false) }
    var titleInput by remember { mutableStateOf("墨研习作") }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.60f)
                .heightIn(max = 580.dp),
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "成作导出与作品集（当前 $strokeCount 笔）",
                        color = MoYanColors.XuanIvory,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // Export PNG actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onExportPaperPng(includeGrid) },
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

                ToggleRow(
                    title = "宣纸 PNG 保留辅助格线",
                    subtitle = "关闭可获得纯粹无格的宣纸装裱成图",
                    checked = includeGrid,
                    onCheckedChange = { includeGrid = it }
                )

                HorizontalDivider(color = MoYanColors.PanelBorder)

                // Save stroke archive (.moyan.json)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        Text("保存笔画档案", color = MoYanColors.XuanIvory)
                    }
                }

                SectionTitle("已存笔画档案（支持笔画级动态回放）")
                if (savedArtworks.isEmpty()) {
                    Text(
                        text = "暂无已存作品。书写后点击「保存笔画档案」，或点击主界面「回放」观看《永》字示范。",
                        color = MoYanColors.MutedText,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedArtworks, key = { it.id }) { doc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22FFFFFF))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doc.title,
                                        color = MoYanColors.XuanIvory,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${doc.paperType.displayName} · ${doc.strokes.size} 笔 · ${dateFmt.format(Date(doc.updatedAtMs))}",
                                        color = MoYanColors.MutedText,
                                        fontSize = 11.sp
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = {
                                        onLoadArtwork(doc, false)
                                        onDismiss()
                                    }) {
                                        Text("打开", fontSize = 12.sp, color = MoYanColors.XuanIvory)
                                    }
                                    Button(
                                        onClick = {
                                            onLoadArtwork(doc, true)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MoYanColors.CeladonJade)
                                    ) {
                                        Text("回放", fontSize = 12.sp, color = MoYanColors.InkBlack)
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.56f)
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(20.dp),
            color = MoYanColors.PanelDark,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(20.dp))
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OPPO Pad 2 · 144Hz 与 ColorOS 调优状态",
                        color = MoYanColors.XuanIvory,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = MoYanColors.MutedText)
                    }
                }

                // Live telemetry box
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x288AA89C))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("当前显示模式", color = MoYanColors.MutedText, fontSize = 11.sp)
                        Text(
                            DisplayRefreshController.formatRefreshBadge(config.displayInfo),
                            color = MoYanColors.XuanIvory,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("实时 GL 渲染帧率", color = MoYanColors.MutedText, fontSize = 11.sp)
                        Text(
                            "${config.measuredFps.roundToInt()} FPS",
                            color = MoYanColors.BrassGold,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                ChecklistItem(
                    "1. 锁定 144Hz 高刷（ColorOS 应用专属刷新率）",
                    "应用已调用 preferredDisplayModeId + Surface.setFrameRate(144f, FIXED_SOURCE)。若 ColorOS 仍锁 60/90Hz，请在「设置 → 显示与亮度 → 屏幕刷新率 → 应用专属刷新率」为「墨研」单独设为 144Hz。"
                )
                ChecklistItem(
                    "2. 关闭省电冻结与后台限频",
                    "OPPO Pad 2（天玑 9000 / Mali-G710）在均衡或省电模式下会压低 GPU 频率导致湿墨毛细扩散掉帧。建议在电池管理中将「墨研」设为「完全允许后台行为 / 不优化电池」。"
                )
                ChecklistItem(
                    "3. OPPO Pencil 低延迟直通与侧键切笔",
                    "宣纸画布已开启 requestUnbufferedDispatch(event) 绕过系统帧批处理，提取 getHistorical* 全量 240Hz 采样并启用 1 帧预测。在系统「其他设置 → 手写笔」中开启双击切笔以联动四毫切换。"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                            }
                        }
                    ) {
                        Text("打开显示与高刷设置", color = MoYanColors.XuanIvory, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    ) {
                        Text("打开电池优化白名单", color = MoYanColors.XuanIvory, fontSize = 12.sp)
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
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MoYanColors.PanelDark)
            .border(1.dp, MoYanColors.BrassGold.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(onClick = onTogglePause, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = "暂停/继续",
                tint = MoYanColors.BrassGold
            )
        }
        Column(modifier = Modifier.width(150.dp)) {
            Text(
                text = "笔画回放 ${state.currentStrokeIndex}/${state.totalStrokes}",
                color = MoYanColors.XuanIvory,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                color = MoYanColors.BrassGold,
                trackColor = Color(0x33FFFFFF),
                modifier = Modifier.fillMaxWidth()
            )
        }
        listOf(1f, 2f, 4f, 8f).forEach { spd ->
            val active = state.speedMultiplier == spd
            Text(
                text = "${spd.toInt()}x",
                color = if (active) MoYanColors.InkBlack else MoYanColors.WarmParchment,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) MoYanColors.BrassGold else Color(0x22FFFFFF))
                    .clickable { onSelectSpeed(spd) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        IconButton(onClick = onStop, modifier = Modifier.size(32.dp)) {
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
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (swatch != null) {
            Box(
                modifier = Modifier
                    .size(14.dp)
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
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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
