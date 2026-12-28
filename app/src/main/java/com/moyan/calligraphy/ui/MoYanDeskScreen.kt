package com.moyan.calligraphy.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.moyan.calligraphy.engine.InkPhase
import com.moyan.calligraphy.engine.InkStudioState
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.render.DynamicVesselView
import com.moyan.calligraphy.render.PaperSurfaceView
import com.moyan.calligraphy.render.VesselMode
import com.moyan.calligraphy.ui.components.BrushRackPanel
import com.moyan.calligraphy.ui.components.ExportAndGalleryDialog
import com.moyan.calligraphy.ui.components.OppoTuningDialog
import com.moyan.calligraphy.ui.components.ReplayControlBar
import com.moyan.calligraphy.ui.components.StudioSettingsDialog
import com.moyan.calligraphy.ui.theme.MoYanColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Top-down ceremonial calligraphy desk (俯视拟真书桌 — 墨研 MoYan)
 * engineered for OPPO Pad 2's 7:5 landscape canvas (2800x2000 @ 144Hz).
 */
@Composable
fun MoYanDeskScreen(viewModel: StudioViewModel) {
    val inkState by viewModel.inkState.collectAsState()
    val deskConfig by viewModel.deskConfig.collectAsState()
    val replayState by viewModel.replayState.collectAsState()

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showOppoDialog by remember { mutableStateOf(false) }
    var showDryBrushHint by remember { mutableStateOf(false) }

    // References to Android views for viewport reset & fluid wave triggers
    var paperViewRef by remember { mutableStateOf<PaperSurfaceView?>(null) }
    var inkstoneViewRef by remember { mutableStateOf<DynamicVesselView?>(null) }
    var basinViewRef by remember { mutableStateOf<DynamicVesselView?>(null) }

    // Dry-brush gentle calligraphy prompt
    LaunchedEffect(inkState.dryWarningEventId) {
        if (inkState.dryWarningEventId != 0L) {
            showDryBrushHint = true
            delay(2400L)
            showDryBrushHint = false
        }
    }

    // Auto-dismiss transient status toast
    LaunchedEffect(deskConfig.statusToast) {
        if (deskConfig.statusToast != null) {
            delay(2600L)
            viewModel.clearToast()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Procedural top-down wooden/stone desk surface
        DeskBackdropCanvas(material = deskConfig.deskMaterial)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 2. Minimal serene top toolbar
            TopStudioBar(
                inkState = inkState,
                config = deskConfig,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onNewSheet = viewModel::newPaperSheet,
                onReplay = viewModel::replayCurrentOrDemo,
                onOpenExport = { showExportDialog = true },
                onOpenSettings = { showSettingsDialog = true },
                onOpenOppoInfo = { showOppoDialog = true },
                onResetZoom = { paperViewRef?.resetViewport() }
            )

            // 3. Main 7:5 Top-Down Desk Row: Xuan Paper Canvas + Interactive 文房四宝 Tray
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val traySection: @Composable () -> Unit = {
                    StudioVesselsColumn(
                        inkState = inkState,
                        grindToolSelected = deskConfig.grindToolSelected,
                        onInkstoneViewReady = { inkstoneViewRef = it },
                        onBasinViewReady = { basinViewRef = it },
                        onToggleGrindTool = viewModel::toggleGrindTool,
                        onAddInkstoneWater = {
                            viewModel.inkStateMachine.onAddWaterToInkstone()
                            inkstoneViewRef?.triggerAddWaterDropRipple()
                            viewModel.showToast("已向砚池注清水一滴，可再研墨调浓")
                        },
                        onRefreshBasinWater = {
                            viewModel.inkStateMachine.refreshBasinWater()
                            basinViewRef?.triggerWaterRefreshWave()
                            viewModel.showToast("已换一盂新清水")
                        },
                        onSelectBrush = viewModel::selectBrush,
                        viewModel = viewModel,
                        modifier = Modifier
                            .weight(0.27f)
                            .fillMaxHeight()
                    )
                }

                val paperSection: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .weight(0.73f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        // Exact 7:5 Xuan paper frame with realistic drop shadow & brass paperweights
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 2.dp)
                                .shadow(16.dp, RoundedCornerShape(4.dp))
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF211A14))
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PaperSurfaceView(ctx, viewModel.paperRenderer, viewModel.sampler).apply {
                                        strokeCallback = viewModel
                                        targetRefreshHz = deskConfig.displayInfo.activeHz
                                        paperViewRef = this
                                    }
                                },
                                update = { view ->
                                    view.targetRefreshHz = deskConfig.displayInfo.activeHz
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            // Sculpted brass paperweights (铜镇纸) resting at upper corners of the Xuan paper
                            BrassPaperweightBar(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 26.dp, top = 10.dp)
                            )
                            BrassPaperweightBar(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 26.dp, top = 10.dp)
                            )

                            // Dry-brush calligraphic reminder toast (non-blocking)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showDryBrushHint,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 18.dp)
                            ) {
                                Text(
                                    text = "笔锋已干 · 请先至砚台墨池蘸墨，轻刮砚沿逼墨后落纸",
                                    color = MoYanColors.XuanIvory,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color(0xDD2A1E17))
                                        .border(1.dp, MoYanColors.BrassGold.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                                        .padding(horizontal = 18.dp, vertical = 8.dp)
                                )
                            }

                            // Replay overlay bar during playback
                            if (replayState.isReplaying) {
                                ReplayControlBar(
                                    state = replayState,
                                    onTogglePause = viewModel.replayController::togglePause,
                                    onSelectSpeed = viewModel.replayController::setSpeed,
                                    onStop = viewModel.replayController::stopReplay,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 16.dp)
                                )
                            }
                        }
                    }
                }

                if (deskConfig.leftHandedDesk) {
                    traySection()
                    paperSection()
                } else {
                    paperSection()
                    traySection()
                }
            }
        }

        // Subtle global toast pill
        AnimatedVisibility(
            visible = deskConfig.statusToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 60.dp)
        ) {
            deskConfig.statusToast?.let { msg ->
                Text(
                    text = msg,
                    color = MoYanColors.XuanIvory,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xDD1A1512))
                        .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Modals
        if (showSettingsDialog) {
            StudioSettingsDialog(
                config = deskConfig,
                activeInkColor = inkState.activeColor,
                onSelectPaper = viewModel::selectPaper,
                onSelectGrid = viewModel::selectGrid,
                onSelectInkColor = viewModel::selectInkColor,
                onSelectDeskMaterial = viewModel::selectDeskMaterial,
                onToggleStylusOnly = viewModel::setStylusOnlyMode,
                onTogglePrediction = viewModel::setMotionPrediction,
                onToggleLeftHanded = viewModel::setLeftHandedDesk,
                onDismiss = { showSettingsDialog = false }
            )
        }

        if (showExportDialog) {
            ExportAndGalleryDialog(
                savedArtworks = deskConfig.savedArtworks,
                strokeCount = deskConfig.strokeCount,
                onExportPaperPng = { includeGrid ->
                    viewModel.exportPng(transparentInkOnly = false, includeGrid = includeGrid) {}
                },
                onExportTransparentPng = {
                    viewModel.exportPng(transparentInkOnly = true, includeGrid = false) {}
                },
                onSaveArchive = viewModel::saveCurrentArtwork,
                onLoadArtwork = viewModel::loadArtworkDocument,
                onDeleteArtwork = viewModel::deleteArtworkDocument,
                onDismiss = { showExportDialog = false }
            )
        }

        if (showOppoDialog) {
            OppoTuningDialog(
                config = deskConfig,
                onDismiss = { showOppoDialog = false }
            )
        }
    }
}

@Composable
private fun StudioVesselsColumn(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    onRefreshBasinWater: () -> Unit,
    onSelectBrush: (com.moyan.calligraphy.model.BrushType) -> Unit,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. 端砚 (Interactive Dynamic Fluid Inkstone: 研墨 + 蘸墨波纹 + 逼墨挂壁回流)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.36f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x55140F0B))
                .border(
                    width = 1.dp,
                    color = if (inkState.phase in listOf(InkPhase.GRINDING, InkPhase.DIPPING, InkPhase.WIPING)) {
                        MoYanColors.BrassGold.copy(alpha = 0.75f)
                    } else {
                        MoYanColors.PanelBorder
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Live GPU Fluid Inkstone TextureView
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1.06f),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            DynamicVesselView(ctx, VesselMode.INKSTONE, viewModel.inkStateMachine).apply {
                                this.grindToolSelected = grindToolSelected
                                onInkstoneViewReady(this)
                            }
                        },
                        update = { view ->
                            view.grindToolSelected = grindToolSelected
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Whisper-subtle zone hints on stone
                    Text(
                        text = if (grindToolSelected) "轻划研墨" else "砚堂",
                        color = MoYanColors.WarmParchment.copy(alpha = 0.48f),
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    )
                    // Visual ebony-gold inkstick (墨条) orbiting gently while grinding
                    if (grindToolSelected || inkState.phase == InkPhase.GRINDING) {
                        val theta = (inkState.grindTravelAccum * 0.018f).toDouble()
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width * 0.50f + kotlin.math.cos(theta).toFloat() * size.width * 0.14f
                            val cy = size.height * 0.30f + kotlin.math.sin(theta * 1.5).toFloat() * size.height * 0.06f
                            // Soft shadow under inkstick
                            drawRoundRect(
                                color = Color(0x66000000),
                                topLeft = Offset(cx - 12f, cy - 22f),
                                size = Size(28f, 44f),
                                cornerRadius = CornerRadius(5f, 5f)
                            )
                            // Pine-soot inkstick body
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color(0xFF282625), Color(0xFF100F0F))
                                ),
                                topLeft = Offset(cx - 14f, cy - 26f),
                                size = Size(24f, 42f),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                            // Gold inlaid border on inkstick top
                            drawRoundRect(
                                color = MoYanColors.BrassGold.copy(alpha = 0.72f),
                                topLeft = Offset(cx - 10f, cy - 21f),
                                size = Size(16f, 32f),
                                cornerRadius = CornerRadius(2f, 2f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f)
                            )
                        }
                    }
                    Text(
                        text = "沿·逼墨",
                        color = MoYanColors.WarmParchment.copy(alpha = 0.42f),
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                    )
                }

                // Inkstone side controls & live concentration meter
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "端砚",
                            color = MoYanColors.XuanIvory,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "浓 ${(inkState.inkstoneConcentration * 100).roundToInt()}%",
                            color = MoYanColors.BrassGold,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "池 ${(inkState.inkstonePoolVolume * 100).roundToInt()}%",
                            color = MoYanColors.MutedText,
                            fontSize = 10.sp
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        // Toggle Inkstick (执墨条研墨)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (grindToolSelected) MoYanColors.BrassGold else Color(0x33FFFFFF)
                                )
                                .clickable(onClick = onToggleGrindTool)
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (grindToolSelected) "正在研墨" else "执墨条",
                                color = if (grindToolSelected) MoYanColors.InkBlack else MoYanColors.XuanIvory,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        // Add drop of fresh water (注水)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x248AA89C))
                                .clickable(onClick = onAddInkstoneWater)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.WaterDrop,
                                contentDescription = null,
                                tint = MoYanColors.CeladonJade,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("注水", color = MoYanColors.CeladonJade, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // 2. 青瓷清水盂 (Interactive Dynamic Fluid Water Basin: 洗笔水墨扩散 + 浑浊度 + 换清水)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.29f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x55140F0B))
                .border(
                    width = 1.dp,
                    color = if (inkState.phase == InkPhase.RINSING) {
                        MoYanColors.CeladonJade.copy(alpha = 0.85f)
                    } else {
                        MoYanColors.PanelBorder
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live GPU Fluid Water Basin TextureView
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            DynamicVesselView(ctx, VesselMode.WATER_BASIN, viewModel.inkStateMachine).apply {
                                onBasinViewReady(this)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "清水盂",
                            color = MoYanColors.XuanIvory,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val waterLabel = when {
                            inkState.waterTurbidity < 0.16f -> "水清如镜"
                            inkState.waterTurbidity < 0.48f -> "微带淡墨"
                            inkState.waterTurbidity < 0.78f -> "水色渐浊"
                            else -> "墨浑宜换"
                        }
                        Text(
                            text = waterLabel,
                            color = MoYanColors.CeladonJade,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "涮动越快越净",
                            color = MoYanColors.MutedText,
                            fontSize = 9.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x338AA89C))
                            .border(1.dp, MoYanColors.CeladonJade.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onRefreshBasinWater)
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "换清水",
                            color = MoYanColors.XuanIvory,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 3. 四毫笔搁 (4 Traditional Brushes with Live Ink Staining)
        BrushRackPanel(
            activeBrush = inkState.activeBrush,
            brushLoads = inkState.brushLoads,
            inkColor = inkState.activeColor,
            onSelectBrush = onSelectBrush,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.35f)
        )
    }
}

@Composable
private fun TopStudioBar(
    inkState: InkStudioState,
    config: DeskUiConfig,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onNewSheet: () -> Unit,
    onReplay: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOppoInfo: () -> Unit,
    onResetZoom: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MoYanColors.PanelDark)
            .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Vermilion Seal "墨研" + Live State Machine Status + Dual Ink Gauges
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Traditional square vermilion seal emblem
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MoYanColors.VermilionSeal),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "墨研",
                    color = MoYanColors.XuanIvory,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // State machine live badge
            val phaseColor = when (inkState.phase) {
                InkPhase.DRY -> MoYanColors.MutedText
                InkPhase.GRINDING -> MoYanColors.BrassGold
                InkPhase.DIPPING, InkPhase.WIPING -> Color(0xFFD6A868)
                InkPhase.LOADED, InkPhase.WRITING -> MoYanColors.XuanIvory
                InkPhase.RINSING -> MoYanColors.CeladonJade
            }
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(phaseColor)
                    )
                    Text(
                        text = "${inkState.phase.label} · ${inkState.activeBrush.displayName}",
                        color = MoYanColors.XuanIvory,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = config.paperType.displayName,
                        color = MoYanColors.BrassGold,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x28C8A662))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = inkState.phase.hint,
                    color = MoYanColors.MutedText,
                    fontSize = 10.sp
                )
            }

            // Live brush ink distribution bars (锋墨 / 腹墨 / 余墨)
            val load = inkState.currentBrushLoad
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x20FFFFFF))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                InkMiniGauge("锋墨", load.tipInk, MoYanColors.XuanIvory)
                InkMiniGauge("腹墨", load.bellyInk, MoYanColors.BrassGold)
                InkMiniGauge("余墨", load.excessInk, MoYanColors.VermilionSeal)
            }
        }

        // Right: Essential calligraphic controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (config.currentZoom > 1.04f || config.currentZoom < 0.96f) {
                Text(
                    text = "${(config.currentZoom * 100).roundToInt()}% 复位",
                    color = MoYanColors.BrassGold,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x28C8A662))
                        .clickable(onClick = onResetZoom)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            IconButton(onClick = onUndo, enabled = config.canUndo, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "撤销",
                    tint = if (config.canUndo) MoYanColors.XuanIvory else MoYanColors.MutedText.copy(alpha = 0.35f)
                )
            }
            IconButton(onClick = onRedo, enabled = config.canRedo, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "重做",
                    tint = if (config.canRedo) MoYanColors.XuanIvory else MoYanColors.MutedText.copy(alpha = 0.35f)
                )
            }

            TopBarPillButton("新纸", Icons.Default.AddCircleOutline, onClick = onNewSheet)
            TopBarPillButton("回放", Icons.Default.PlayCircleOutline, onClick = onReplay)
            TopBarPillButton("导出", Icons.Default.SaveAlt, onClick = onOpenExport)
            TopBarPillButton("纸砚", Icons.Default.Tune, onClick = onOpenSettings)

            // Live 144Hz OPPO Pad 2 telemetry pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x288AA89C))
                    .border(1.dp, MoYanColors.CeladonJade.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenOppoInfo)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Default.Speed,
                    contentDescription = "高刷状态",
                    tint = MoYanColors.CeladonJade,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${config.displayInfo.activeHz.roundToInt()}Hz",
                    color = MoYanColors.CeladonJade,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TopBarPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x1EFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MoYanColors.WarmParchment, modifier = Modifier.size(15.dp))
        Text(label, color = MoYanColors.XuanIvory, fontSize = 12.sp)
    }
}

@Composable
private fun InkMiniGauge(label: String, value: Float, fillColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MoYanColors.MutedText, fontSize = 9.sp)
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0x33FFFFFF))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(value.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(fillColor)
            )
        }
    }
}

@Composable
private fun BrassPaperweightBar(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 118.dp, height = 10.dp)) {
        // Subtle drop shadow
        drawRoundRect(
            color = Color(0x45000000),
            topLeft = Offset(2f, 4f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(4f, 4f)
        )
        // Brushed antique brass bar (铜镇纸)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFD8BC7B), Color(0xFFA98845), Color(0xFF705828))
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(3.5f, 3.5f)
        )
    }
}

@Composable
private fun DeskBackdropCanvas(material: DeskMaterial) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val c1 = Color(material.primaryHex)
        val c2 = Color(material.secondaryHex)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c1, c2),
                center = Offset(size.width * 0.36f, size.height * 0.32f),
                radius = size.maxDimension * 0.9f
            )
        )
        // Subtle horizontal wood / linen fibers across the desk surface
        val lineCount = 46
        val step = size.height / lineCount
        for (i in 0..lineCount) {
            val y = i * step
            val alpha = material.grainAlpha * (0.35f + 0.65f * ((i * 37) % 11) / 11f)
            drawLine(
                color = Color.Black.copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(size.width, y + ((i % 3) - 1) * 3f),
                strokeWidth = 1.4f
            )
        }
    }
}
