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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.moyan.calligraphy.data.UpdateStatus
import com.moyan.calligraphy.engine.InkPhase
import com.moyan.calligraphy.engine.InkStudioState
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.render.DynamicVesselView
import com.moyan.calligraphy.render.PaperSurfaceView
import com.moyan.calligraphy.render.VesselMode
import com.moyan.calligraphy.ui.components.AppUpdateDialog
import com.moyan.calligraphy.ui.components.BrushRackPanel
import com.moyan.calligraphy.ui.components.CompactBrushDock
import com.moyan.calligraphy.ui.components.CopybookPickerDialog
import com.moyan.calligraphy.ui.components.ExportAndGalleryDialog
import com.moyan.calligraphy.ui.components.OppoTuningDialog
import com.moyan.calligraphy.ui.components.ReplayControlBar
import com.moyan.calligraphy.ui.components.StudioSettingsDialog
import com.moyan.calligraphy.ui.theme.MoYanColors
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Adaptive top-down ceremonial calligraphy desk (墨研 MoYan) supporting:
 * - Regular Android phones & OPPO Find N5 folded cover screen (Portrait bottom dock & compact landscape)
 * - OPPO Find N5 unfolded near-square display (Flat 1:1 studio, Tabletop FlexForm, Book split-hinge)
 * - Wide tablets like OPPO Pad 2 (7:5 landscape full desk)
 */
@Composable
fun MoYanDeskScreen(viewModel: StudioViewModel) {
    val inkState by viewModel.inkState.collectAsState()
    val deskConfig by viewModel.deskConfig.collectAsState()
    val replayState by viewModel.replayState.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val density = LocalDensity.current

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showOppoDialog by remember { mutableStateOf(false) }
    var showCopybookDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showDryBrushHint by remember { mutableStateOf(false) }

    var paperViewRef by remember { mutableStateOf<PaperSurfaceView?>(null) }
    var inkstoneViewRef by remember { mutableStateOf<DynamicVesselView?>(null) }
    var basinViewRef by remember { mutableStateOf<DynamicVesselView?>(null) }

    LaunchedEffect(inkState.dryWarningEventId) {
        if (inkState.dryWarningEventId != 0L) {
            showDryBrushHint = true
            delay(2400L)
            showDryBrushHint = false
        }
    }

    LaunchedEffect(deskConfig.statusToast) {
        if (deskConfig.statusToast != null) {
            delay(2600L)
            viewModel.clearToast()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value.roundToInt()
        val heightDp = maxHeight.value.roundToInt()
        val adaptiveLayout = remember(widthDp, heightDp, deskConfig.foldPosture) {
            DevicePostureClassifier.classify(widthDp, heightDp, deskConfig.foldPosture)
        }

        LaunchedEffect(adaptiveLayout) {
            viewModel.onAdaptiveLayoutUpdated(adaptiveLayout, density.density)
        }

        // 1. Procedural top-down desk backdrop
        DeskBackdropCanvas(material = deskConfig.deskMaterial)

        val outerPadH = if (adaptiveLayout.isCompactPhone) 8.dp else 14.dp
        val outerPadV = if (adaptiveLayout.isCompactPhone) 6.dp else 10.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = outerPadH, vertical = outerPadV),
            verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompactPhone) 6.dp else 8.dp)
        ) {
            // 2. Responsive top studio bar (compact phone / foldable / full tablet)
            TopStudioBar(
                inkState = inkState,
                config = deskConfig,
                layout = adaptiveLayout,
                hasUpdateBadge = updateState.status == UpdateStatus.UPDATE_AVAILABLE ||
                    updateState.status == UpdateStatus.READY_TO_INSTALL,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onNewSheet = viewModel::newPaperSheet,
                onOpenCopybook = { showCopybookDialog = true },
                onReplay = viewModel::replayCurrentOrDemo,
                onOpenExport = { showExportDialog = true },
                onOpenSettings = { showSettingsDialog = true },
                onOpenUpdate = {
                    showUpdateDialog = true
                    if (updateState.status == UpdateStatus.IDLE) {
                        viewModel.checkForUpdates()
                    }
                },
                onOpenOppoInfo = { showOppoDialog = true },
                onResetZoom = { paperViewRef?.resetViewport() }
            )

            // Reusable Paper Canvas Pane
            val paperPane: @Composable (Modifier) -> Unit = { paneMod ->
                PaperCanvasContainer(
                    viewModel = viewModel,
                    deskConfig = deskConfig,
                    replayState = replayState,
                    showDryBrushHint = showDryBrushHint,
                    isCompactPhone = adaptiveLayout.isCompactPhone,
                    onPaperViewReady = { paperViewRef = it },
                    onOpenCopybook = { showCopybookDialog = true },
                    modifier = paneMod
                )
            }

            // Shared vessel callbacks
            val onAddInkstoneWater = {
                viewModel.inkStateMachine.onAddWaterToInkstone()
                inkstoneViewRef?.triggerAddWaterDropRipple()
                viewModel.showToast("已向砚池注清水一滴，可再研墨调浓")
            }
            val onRefreshBasinWater = {
                viewModel.inkStateMachine.refreshBasinWater()
                basinViewRef?.triggerWaterRefreshWave()
                viewModel.showToast("已换一盂新清水")
            }

            // 3. Adaptive Workspace Body across all 6 form factors & fold postures
            when (adaptiveLayout.formFactor) {
                // (A) Regular Phone Portrait & OPPO Find N5 Folded Cover Screen
                DeskFormFactor.PHONE_PORTRAIT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        paperPane(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        BottomPhoneStudioDock(
                            inkState = inkState,
                            grindToolSelected = deskConfig.grindToolSelected,
                            viewModel = viewModel,
                            onInkstoneViewReady = { inkstoneViewRef = it },
                            onBasinViewReady = { basinViewRef = it },
                            onToggleGrindTool = viewModel::toggleGrindTool,
                            onAddInkstoneWater = onAddInkstoneWater,
                            onRefreshBasinWater = onRefreshBasinWater,
                            onSelectBrush = viewModel::selectBrush,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(164.dp)
                        )
                    }
                }

                // (B) OPPO Find N5 Half-Opened Tabletop Posture (悬停台面：上纸下砚)
                DeskFormFactor.FOLDABLE_TABLETOP -> {
                    val hingeGapDp = with(density) {
                        max(12.dp.toPx(), adaptiveLayout.posture.hingeThicknessPx.toFloat()).toDp()
                    }
                    val topWeight = adaptiveLayout.posture.hingeCenterFraction.coerceIn(0.42f, 0.62f)
                    val bottomWeight = (1f - topWeight).coerceAtLeast(0.36f)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        paperPane(
                            Modifier
                                .fillMaxWidth()
                                .weight(topWeight)
                        )
                        // Dead-zone spacer respecting hardware horizontal crease
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(hingeGapDp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "悬停书案模式 · 上宣下砚",
                                color = MoYanColors.MutedText.copy(alpha = 0.55f),
                                fontSize = 9.sp
                            )
                        }
                        TabletopConsoleRow(
                            inkState = inkState,
                            grindToolSelected = deskConfig.grindToolSelected,
                            viewModel = viewModel,
                            onInkstoneViewReady = { inkstoneViewRef = it },
                            onBasinViewReady = { basinViewRef = it },
                            onToggleGrindTool = viewModel::toggleGrindTool,
                            onAddInkstoneWater = onAddInkstoneWater,
                            onRefreshBasinWater = onRefreshBasinWater,
                            onSelectBrush = viewModel::selectBrush,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(bottomWeight)
                        )
                    }
                }

                // (C) Regular Phone Landscape (short height < 500dp)
                DeskFormFactor.PHONE_LANDSCAPE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val compactTray: @Composable () -> Unit = {
                            CompactLandscapeVesselColumn(
                                inkState = inkState,
                                grindToolSelected = deskConfig.grindToolSelected,
                                viewModel = viewModel,
                                onInkstoneViewReady = { inkstoneViewRef = it },
                                onBasinViewReady = { basinViewRef = it },
                                onToggleGrindTool = viewModel::toggleGrindTool,
                                onAddInkstoneWater = onAddInkstoneWater,
                                onRefreshBasinWater = onRefreshBasinWater,
                                onSelectBrush = viewModel::selectBrush,
                                modifier = Modifier
                                    .weight(0.33f)
                                    .fillMaxHeight()
                            )
                        }
                        if (deskConfig.leftHandedDesk) {
                            compactTray()
                            paperPane(Modifier.weight(0.67f).fillMaxHeight())
                        } else {
                            paperPane(Modifier.weight(0.67f).fillMaxHeight())
                            compactTray()
                        }
                    }
                }

                // (D) OPPO Find N5 Half-Opened Book Posture (垂直折痕左右分屏)
                DeskFormFactor.FOLDABLE_BOOK -> {
                    val hingeGapDp = with(density) {
                        max(14.dp.toPx(), adaptiveLayout.posture.hingeThicknessPx.toFloat()).toDp()
                    }
                    val leftWeight = adaptiveLayout.posture.hingeCenterFraction.coerceIn(0.45f, 0.58f)
                    val rightWeight = (1f - leftWeight).coerceAtLeast(0.40f)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        paperPane(Modifier.weight(leftWeight).fillMaxHeight())
                        Spacer(Modifier.width(hingeGapDp))
                        StudioVesselsColumn(
                            inkState = inkState,
                            grindToolSelected = deskConfig.grindToolSelected,
                            onInkstoneViewReady = { inkstoneViewRef = it },
                            onBasinViewReady = { basinViewRef = it },
                            onToggleGrindTool = viewModel::toggleGrindTool,
                            onAddInkstoneWater = onAddInkstoneWater,
                            onRefreshBasinWater = onRefreshBasinWater,
                            onSelectBrush = viewModel::selectBrush,
                            viewModel = viewModel,
                            compactBrushRows = false,
                            modifier = Modifier
                                .weight(rightWeight)
                                .fillMaxHeight()
                        )
                    }
                }

                // (E) OPPO Find N5 Unfolded Inner Screen (~1:1 square) & (F) OPPO Pad 2 Wide Tablet
                DeskFormFactor.FOLDABLE_UNFOLDED,
                DeskFormFactor.TABLET_WIDE -> {
                    val isUnfoldedSquare = adaptiveLayout.formFactor == DeskFormFactor.FOLDABLE_UNFOLDED
                    val isUnfoldedUpright = isUnfoldedSquare && adaptiveLayout.heightDp >= adaptiveLayout.widthDp

                    if (isUnfoldedUpright) {
                        // OPPO Find N5 Unfolded Upright (~750x825dp):
                        // Wide uncluttered Xuan paper on top + spacious horizontal studio console below (zero squashed sidebars!)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            paperPane(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            TabletopConsoleRow(
                                inkState = inkState,
                                grindToolSelected = deskConfig.grindToolSelected,
                                viewModel = viewModel,
                                onInkstoneViewReady = { inkstoneViewRef = it },
                                onBasinViewReady = { basinViewRef = it },
                                onToggleGrindTool = viewModel::toggleGrindTool,
                                onAddInkstoneWater = onAddInkstoneWater,
                                onRefreshBasinWater = onRefreshBasinWater,
                                onSelectBrush = viewModel::selectBrush,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                            )
                        }
                    } else {
                        // Landscape unfolded foldable (~825x750dp) & OPPO Pad 2 wide tablet (~1050x750dp)
                        val paperWeight = if (isUnfoldedSquare) 0.63f else 0.72f
                        val trayWeight = 1f - paperWeight

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(if (isUnfoldedSquare) 10.dp else 12.dp)
                        ) {
                            val traySection: @Composable () -> Unit = {
                                StudioVesselsColumn(
                                    inkState = inkState,
                                    grindToolSelected = deskConfig.grindToolSelected,
                                    onInkstoneViewReady = { inkstoneViewRef = it },
                                    onBasinViewReady = { basinViewRef = it },
                                    onToggleGrindTool = viewModel::toggleGrindTool,
                                    onAddInkstoneWater = onAddInkstoneWater,
                                    onRefreshBasinWater = onRefreshBasinWater,
                                    onSelectBrush = viewModel::selectBrush,
                                    viewModel = viewModel,
                                    compactBrushRows = isUnfoldedSquare,
                                    modifier = Modifier
                                        .weight(trayWeight)
                                        .fillMaxHeight()
                                )
                            }

                            if (deskConfig.leftHandedDesk) {
                                traySection()
                                paperPane(Modifier.weight(paperWeight).fillMaxHeight())
                            } else {
                                paperPane(Modifier.weight(paperWeight).fillMaxHeight())
                                traySection()
                            }
                        }
                    }
                }
            }
        }

        // Global subtle toast pill
        AnimatedVisibility(
            visible = deskConfig.statusToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 56.dp)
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

        // Adaptive Dialogs
        if (showSettingsDialog) {
            StudioSettingsDialog(
                config = deskConfig,
                activeInkColor = inkState.activeColor,
                onSelectPaper = viewModel::selectPaper,
                onSelectPaperFormat = viewModel::selectPaperFormat,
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
                hasActiveCopybook = deskConfig.activeCopybook != null,
                onExportPaperPng = { includeGrid, includeCopybook ->
                    viewModel.exportPng(
                        transparentInkOnly = false,
                        includeGrid = includeGrid,
                        includeCopybook = includeCopybook
                    ) {}
                },
                onExportTransparentPng = {
                    viewModel.exportPng(transparentInkOnly = true, includeGrid = false, includeCopybook = false) {}
                },
                onSaveArchive = viewModel::saveCurrentArtwork,
                onLoadArtwork = viewModel::loadArtworkDocument,
                onDeleteArtwork = viewModel::deleteArtworkDocument,
                onDismiss = { showExportDialog = false }
            )
        }

        if (showCopybookDialog) {
            CopybookPickerDialog(
                activeCopybook = deskConfig.activeCopybook,
                copybookOpacity = deskConfig.copybookOpacity,
                copybookTintMode = deskConfig.copybookTintMode,
                onSelectTemplate = { template, matchPreset ->
                    viewModel.applyCopybook(template, matchPreset)
                },
                onOpacityChange = viewModel::setCopybookOpacity,
                onTintModeChange = viewModel::setCopybookTintMode,
                onPlayDemoYong = viewModel::replayCurrentOrDemo,
                onDismiss = { showCopybookDialog = false }
            )
        }

        if (showUpdateDialog) {
            AppUpdateDialog(
                state = updateState,
                onSelectRoute = viewModel::selectUpdateRoute,
                onCheckNow = viewModel::checkForUpdates,
                onDownload = viewModel::downloadUpdate,
                onCancelDownload = viewModel::cancelUpdateDownload,
                onInstall = viewModel::installDownloadedUpdate,
                onDismiss = { showUpdateDialog = false }
            )
        }

        if (showOppoDialog) {
            OppoTuningDialog(
                config = deskConfig,
                onOpenUpdater = {
                    showUpdateDialog = true
                    if (updateState.status == UpdateStatus.IDLE) {
                        viewModel.checkForUpdates()
                    }
                },
                onDismiss = { showOppoDialog = false }
            )
        }
    }
}

@Composable
private fun PaperCanvasContainer(
    viewModel: StudioViewModel,
    deskConfig: DeskUiConfig,
    replayState: ReplayUiState,
    showDryBrushHint: Boolean,
    isCompactPhone: Boolean,
    onPaperViewReady: (PaperSurfaceView) -> Unit,
    onOpenCopybook: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(Color(deskConfig.deskMaterial.secondaryHex))
    ) {
        AndroidView(
            factory = { ctx ->
                PaperSurfaceView(ctx, viewModel.paperRenderer, viewModel.sampler).apply {
                    strokeCallback = viewModel
                    targetRefreshHz = deskConfig.displayInfo.activeHz
                    onPaperViewReady(this)
                }
            },
            update = { view ->
                view.targetRefreshHz = deskConfig.displayInfo.activeHz
            },
            modifier = Modifier.fillMaxSize()
        )

        // Brass paperweights scale down nicely on compact phones
        val barWidth = if (isCompactPhone) 68.dp else 112.dp
        BrassPaperweightBar(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isCompactPhone) 14.dp else 26.dp, top = 8.dp)
                .size(width = barWidth, height = if (isCompactPhone) 7.dp else 10.dp)
        )
        BrassPaperweightBar(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = if (isCompactPhone) 14.dp else 26.dp, top = 8.dp)
                .size(width = barWidth, height = if (isCompactPhone) 7.dp else 10.dp)
        )

        AnimatedVisibility(
            visible = showDryBrushHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp, start = 12.dp, end = 12.dp)
        ) {
            Text(
                text = "笔锋已干 · 请先至砚台墨池蘸墨，轻刮砚沿逼墨后落纸",
                color = MoYanColors.XuanIvory,
                fontSize = if (isCompactPhone) 11.sp else 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xDD2A1E17))
                    .border(1.dp, MoYanColors.BrassGold.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        if (replayState.isReplaying) {
            ReplayControlBar(
                state = replayState,
                onTogglePause = viewModel.replayController::togglePause,
                onSelectSpeed = viewModel.replayController::setSpeed,
                onStop = viewModel.replayController::stopReplay,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        } else if (deskConfig.activeCopybook != null) {
            // Subtle floating copybook badge (tap to tweak opacity/tracing color or switch template)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xC8221B15))
                    .border(1.dp, MoYanColors.BrassGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenCopybook)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MoYanColors.BrassGold, modifier = Modifier.size(13.dp))
                Text(
                    text = "临摹：${deskConfig.activeCopybook.title} · ${(deskConfig.copybookOpacity * 100).roundToInt()}%",
                    color = MoYanColors.XuanIvory,
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * Horizontal bottom tray for regular phones & OPPO Find N5 folded cover screen.
 * Keeps live fluid Inkstone + live plume Water Basin + live-stained 4-Brush Dock within thumb reach.
 */
@Composable
private fun BottomPhoneStudioDock(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    viewModel: StudioViewModel,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    onRefreshBasinWater: () -> Unit,
    onSelectBrush: (BrushType) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Compact Live Inkstone Card (shader uViewAspect maintains exact 4:5 Duan rectangle cleanly!)
        Column(
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x55140F0B))
                .border(
                    1.dp,
                    if (inkState.phase in listOf(InkPhase.GRINDING, InkPhase.DIPPING, InkPhase.WIPING)) {
                        MoYanColors.BrassGold.copy(alpha = 0.8f)
                    } else MoYanColors.PanelBorder,
                    RoundedCornerShape(12.dp)
                )
                .padding(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                InkstoneFluidBox(
                    inkState = inkState,
                    grindToolSelected = grindToolSelected,
                    viewModel = viewModel,
                    onReady = onInkstoneViewReady,
                    compactLabels = true
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MiniActionPill(
                    text = if (grindToolSelected) "研墨" else "墨条",
                    highlighted = grindToolSelected,
                    onClick = onToggleGrindTool,
                    modifier = Modifier.weight(1f)
                )
                MiniActionPill(
                    text = "注水",
                    highlighted = false,
                    accent = MoYanColors.CeladonJade,
                    onClick = onAddInkstoneWater,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. Compact Live Water Basin Card (shader uViewAspect maintains exact circle cleanly!)
        Column(
            modifier = Modifier
                .weight(0.32f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x55140F0B))
                .border(
                    1.dp,
                    if (inkState.phase == InkPhase.RINSING) MoYanColors.CeladonJade.copy(alpha = 0.85f)
                    else MoYanColors.PanelBorder,
                    RoundedCornerShape(12.dp)
                )
                .padding(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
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
            Spacer(Modifier.height(3.dp))
            MiniActionPill(
                text = "换清水",
                highlighted = false,
                accent = MoYanColors.CeladonJade,
                onClick = onRefreshBasinWater,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 3. Compact 4-Brush Vertical Dock
        CompactBrushDock(
            activeBrush = inkState.activeBrush,
            brushLoads = inkState.brushLoads,
            inkColor = inkState.activeColor,
            onSelectBrush = onSelectBrush,
            horizontalGrid = false,
            modifier = Modifier
                .weight(0.30f)
                .fillMaxHeight()
        )
    }
}

/**
 * Spacious lower-half studio console when OPPO Find N5 is half-opened in Tabletop FlexForm posture.
 */
@Composable
private fun TabletopConsoleRow(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    viewModel: StudioViewModel,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    onRefreshBasinWater: () -> Unit,
    onSelectBrush: (BrushType) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InkstonePanelCard(
            inkState = inkState,
            grindToolSelected = grindToolSelected,
            viewModel = viewModel,
            onInkstoneViewReady = onInkstoneViewReady,
            onToggleGrindTool = onToggleGrindTool,
            onAddInkstoneWater = onAddInkstoneWater,
            modifier = Modifier
                .weight(0.36f)
                .fillMaxHeight()
        )
        WaterBasinPanelCard(
            inkState = inkState,
            viewModel = viewModel,
            onBasinViewReady = onBasinViewReady,
            onRefreshBasinWater = onRefreshBasinWater,
            modifier = Modifier
                .weight(0.30f)
                .fillMaxHeight()
        )
        BrushRackPanel(
            activeBrush = inkState.activeBrush,
            brushLoads = inkState.brushLoads,
            inkColor = inkState.activeColor,
            onSelectBrush = onSelectBrush,
            compactRowHeight = true,
            modifier = Modifier
                .weight(0.34f)
                .fillMaxHeight()
        )
    }
}

/**
 * Compact side tray for short phone landscape screens (height < 500dp):
 * puts Inkstone + Water Basin side-by-side in the upper 62% and a horizontal 4-brush strip below.
 */
@Composable
private fun CompactLandscapeVesselColumn(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    viewModel: StudioViewModel,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    onRefreshBasinWater: () -> Unit,
    onSelectBrush: (BrushType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.64f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x55140F0B))
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    InkstoneFluidBox(inkState, grindToolSelected, viewModel, onInkstoneViewReady, compactLabels = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    MiniActionPill(if (grindToolSelected) "研" else "墨", grindToolSelected, onClick = onToggleGrindTool, modifier = Modifier.weight(1f))
                    MiniActionPill("水", false, MoYanColors.CeladonJade, onClick = onAddInkstoneWater, modifier = Modifier.weight(1f))
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x55140F0B))
                    .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(
                        factory = { ctx ->
                            DynamicVesselView(ctx, VesselMode.WATER_BASIN, viewModel.inkStateMachine).apply {
                                onBasinViewReady(this)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                MiniActionPill("换水", false, MoYanColors.CeladonJade, onClick = onRefreshBasinWater, modifier = Modifier.fillMaxWidth())
            }
        }

        CompactBrushDock(
            activeBrush = inkState.activeBrush,
            brushLoads = inkState.brushLoads,
            inkColor = inkState.activeColor,
            onSelectBrush = onSelectBrush,
            horizontalGrid = true,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.36f)
        )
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
    onSelectBrush: (BrushType) -> Unit,
    viewModel: StudioViewModel,
    compactBrushRows: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InkstonePanelCard(
            inkState = inkState,
            grindToolSelected = grindToolSelected,
            viewModel = viewModel,
            onInkstoneViewReady = onInkstoneViewReady,
            onToggleGrindTool = onToggleGrindTool,
            onAddInkstoneWater = onAddInkstoneWater,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.36f)
        )
        WaterBasinPanelCard(
            inkState = inkState,
            viewModel = viewModel,
            onBasinViewReady = onBasinViewReady,
            onRefreshBasinWater = onRefreshBasinWater,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.29f)
        )
        BrushRackPanel(
            activeBrush = inkState.activeBrush,
            brushLoads = inkState.brushLoads,
            inkColor = inkState.activeColor,
            onSelectBrush = onSelectBrush,
            compactRowHeight = compactBrushRows,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.35f)
        )
    }
}

@Composable
private fun InkstonePanelCard(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    viewModel: StudioViewModel,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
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
            Box(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                InkstoneFluidBox(
                    inkState = inkState,
                    grindToolSelected = grindToolSelected,
                    viewModel = viewModel,
                    onReady = onInkstoneViewReady,
                    compactLabels = false
                )
            }

            Column(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("端砚", color = MoYanColors.XuanIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Text("浓 ${(inkState.inkstoneConcentration * 100).roundToInt()}%", color = MoYanColors.BrassGold, fontSize = 11.sp, maxLines = 1, softWrap = false)
                    Text("池 ${(inkState.inkstonePoolVolume * 100).roundToInt()}%", color = MoYanColors.MutedText, fontSize = 10.sp, maxLines = 1, softWrap = false)
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (grindToolSelected) MoYanColors.BrassGold else Color(0x33FFFFFF))
                            .clickable(onClick = onToggleGrindTool)
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (grindToolSelected) "研墨中" else "执墨条",
                            color = if (grindToolSelected) MoYanColors.InkBlack else MoYanColors.XuanIvory,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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
                        Icon(Icons.Default.WaterDrop, contentDescription = null, tint = MoYanColors.CeladonJade, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("注水", color = MoYanColors.CeladonJade, fontSize = 10.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun InkstoneFluidBox(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    viewModel: StudioViewModel,
    onReady: (DynamicVesselView) -> Unit,
    compactLabels: Boolean
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                DynamicVesselView(ctx, VesselMode.INKSTONE, viewModel.inkStateMachine).apply {
                    this.grindToolSelected = grindToolSelected
                    onReady(this)
                }
            },
            update = { view ->
                view.grindToolSelected = grindToolSelected
            },
            modifier = Modifier.fillMaxSize()
        )
        Text(
            text = "墨池·蘸",
            color = MoYanColors.WarmParchment.copy(alpha = 0.45f),
            fontSize = if (compactLabels) 7.sp else 8.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (compactLabels) 9.dp else 15.dp)
        )
        if (grindToolSelected || inkState.phase == InkPhase.GRINDING) {
            val theta = (inkState.grindTravelAccum * 0.018f).toDouble()
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stickW = size.width * 0.17f
                val stickH = size.height * 0.24f
                // Orbit smoothly across the lower smooth carved 砚堂 (grinding flat)
                val cx = size.width * 0.50f + cos(theta).toFloat() * size.width * 0.14f
                val cy = size.height * 0.68f + sin(theta * 1.5).toFloat() * size.height * 0.06f
                drawRoundRect(
                    color = Color(0x66000000),
                    topLeft = Offset(cx - stickW * 0.45f, cy - stickH * 0.45f),
                    size = Size(stickW * 1.1f, stickH * 1.05f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(colors = listOf(Color(0xFF282625), Color(0xFF100F0F))),
                    topLeft = Offset(cx - stickW * 0.5f, cy - stickH * 0.5f),
                    size = Size(stickW, stickH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = MoYanColors.BrassGold.copy(alpha = 0.72f),
                    topLeft = Offset(cx - stickW * 0.34f, cy - stickH * 0.36f),
                    size = Size(stickW * 0.68f, stickH * 0.72f),
                    cornerRadius = CornerRadius(2f, 2f),
                    style = Stroke(width = 1.2f)
                )
            }
        }
        Text(
            text = if (grindToolSelected) "砚堂·研墨" else "砚堂·研/逼",
            color = MoYanColors.WarmParchment.copy(alpha = 0.44f),
            fontSize = if (compactLabels) 7.sp else 8.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (compactLabels) 7.dp else 13.dp)
        )
    }
}

@Composable
private fun WaterBasinPanelCard(
    inkState: InkStudioState,
    viewModel: StudioViewModel,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onRefreshBasinWater: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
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
            Box(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight(),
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
                    .weight(0.45f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("清水盂", color = MoYanColors.XuanIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    val waterLabel = when {
                        inkState.waterTurbidity < 0.16f -> "水清如镜"
                        inkState.waterTurbidity < 0.48f -> "微带淡墨"
                        inkState.waterTurbidity < 0.78f -> "水色渐浊"
                        else -> "墨浑宜换"
                    }
                    Text(waterLabel, color = MoYanColors.CeladonJade, fontSize = 11.sp, maxLines = 1, softWrap = false)
                    Text("快涮更净", color = MoYanColors.MutedText, fontSize = 9.sp, maxLines = 1, softWrap = false)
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
                    Text("换清水", color = MoYanColors.XuanIvory, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun TopStudioBar(
    inkState: InkStudioState,
    config: DeskUiConfig,
    layout: AdaptiveDeskLayout,
    hasUpdateBadge: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onNewSheet: () -> Unit,
    onOpenCopybook: () -> Unit,
    onReplay: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenOppoInfo: () -> Unit,
    onResetZoom: () -> Unit
) {
    val isNarrowPhone = layout.widthDp < 600
    val isMediumWidth = layout.widthDp in 600..859
    var overflowExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (isNarrowPhone) 12.dp else 14.dp))
            .background(MoYanColors.PanelDark)
            .border(1.dp, MoYanColors.PanelBorder, RoundedCornerShape(if (isNarrowPhone) 12.dp else 14.dp))
            .padding(horizontal = if (isNarrowPhone) 8.dp else 12.dp, vertical = if (isNarrowPhone) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Vermilion Seal "墨研" + State + Ink Gauges
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 6.dp else 10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(
                modifier = Modifier
                    .size(if (isNarrowPhone) 28.dp else 32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MoYanColors.VermilionSeal),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "墨研",
                    color = MoYanColors.XuanIvory,
                    fontSize = if (isNarrowPhone) 10.sp else 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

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
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(phaseColor))
                    Text(
                        text = "${inkState.phase.label}·${inkState.activeBrush.displayName}",
                        color = MoYanColors.XuanIvory,
                        fontSize = if (isNarrowPhone) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!isNarrowPhone) {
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
                }
                if (!isNarrowPhone) {
                    Text(
                        text = inkState.phase.hint,
                        color = MoYanColors.MutedText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Compact ink gauges (always visible so users feel 锋墨/腹墨/余墨 feedback even on phones!)
            val load = inkState.currentBrushLoad
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x20FFFFFF))
                    .padding(horizontal = if (isNarrowPhone) 6.dp else 10.dp, vertical = 3.dp)
            ) {
                InkMiniGauge("锋", load.tipInk, MoYanColors.XuanIvory, compact = isNarrowPhone)
                InkMiniGauge("腹", load.bellyInk, MoYanColors.BrassGold, compact = isNarrowPhone)
                if (!isNarrowPhone) {
                    InkMiniGauge("余", load.excessInk, MoYanColors.VermilionSeal, compact = false)
                }
            }
        }

        // Right: Responsive action cluster
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 2.dp else 4.dp)
        ) {
            if (config.currentZoom > 1.05f || config.currentZoom < 0.95f) {
                Text(
                    text = if (isNarrowPhone) "复位" else "${(config.currentZoom * 100).roundToInt()}% 复位",
                    color = MoYanColors.BrassGold,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x28C8A662))
                        .clickable(onClick = onResetZoom)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }

            val iconBtnSize = if (isNarrowPhone) 28.dp else 32.dp
            IconButton(onClick = onUndo, enabled = config.canUndo, modifier = Modifier.size(iconBtnSize)) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "撤销",
                    tint = if (config.canUndo) MoYanColors.XuanIvory else MoYanColors.MutedText.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onRedo, enabled = config.canRedo, modifier = Modifier.size(iconBtnSize)) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "重做",
                    tint = if (config.canRedo) MoYanColors.XuanIvory else MoYanColors.MutedText.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }

            if (isNarrowPhone) {
                // Phone portrait: quick Copybook + Settings icon + Overflow menu for New/Replay/Export/Update/Device
                IconButton(onClick = onOpenCopybook, modifier = Modifier.size(iconBtnSize)) {
                    Icon(
                        Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = "临摹字帖",
                        tint = if (config.activeCopybook != null) MoYanColors.BrassGold else MoYanColors.WarmParchment,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(iconBtnSize)) {
                    Icon(Icons.Default.Tune, contentDescription = "纸砚设置", tint = MoYanColors.WarmParchment, modifier = Modifier.size(18.dp))
                }
                Box {
                    IconButton(onClick = { overflowExpanded = true }, modifier = Modifier.size(iconBtnSize)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "更多", tint = MoYanColors.XuanIvory, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        containerColor = MoYanColors.PanelDark
                    ) {
                        DropdownMenuItem(
                            text = { Text("名家碑帖与诗词临摹", color = MoYanColors.BrassGold) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MoYanColors.BrassGold) },
                            onClick = { overflowExpanded = false; onOpenCopybook() }
                        )
                        DropdownMenuItem(
                            text = { Text("铺新宣纸", color = MoYanColors.XuanIvory) },
                            leadingIcon = { Icon(Icons.Default.AddCircleOutline, null, tint = MoYanColors.WarmParchment) },
                            onClick = { overflowExpanded = false; onNewSheet() }
                        )
                        DropdownMenuItem(
                            text = { Text("笔画回放 / 永字示范", color = MoYanColors.XuanIvory) },
                            leadingIcon = { Icon(Icons.Default.PlayCircleOutline, null, tint = MoYanColors.WarmParchment) },
                            onClick = { overflowExpanded = false; onReplay() }
                        )
                        DropdownMenuItem(
                            text = { Text("导出 PNG 与作品集", color = MoYanColors.XuanIvory) },
                            leadingIcon = { Icon(Icons.Default.SaveAlt, null, tint = MoYanColors.WarmParchment) },
                            onClick = { overflowExpanded = false; onOpenExport() }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (hasUpdateBadge) "检查更新（发现新版）" else "检查更新（支持镜像下载）",
                                    color = if (hasUpdateBadge) MoYanColors.BrassGold else MoYanColors.XuanIvory
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.SystemUpdate, null, tint = MoYanColors.CeladonJade) },
                            onClick = { overflowExpanded = false; onOpenUpdate() }
                        )
                        DropdownMenuItem(
                            text = { Text("形态与高刷状态（${config.displayInfo.activeHz.roundToInt()}Hz）", color = MoYanColors.CeladonJade) },
                            leadingIcon = { Icon(Icons.Default.Speed, null, tint = MoYanColors.CeladonJade) },
                            onClick = { overflowExpanded = false; onOpenOppoInfo() }
                        )
                    }
                }
            } else {
                // Unfolded foldable (medium) & wide tablet
                val compactLabels = isMediumWidth
                TopBarPillButton("字帖", Icons.AutoMirrored.Filled.MenuBook, compactLabels, onClick = onOpenCopybook)
                TopBarPillButton("新纸", Icons.Default.AddCircleOutline, compactLabels, onClick = onNewSheet)
                TopBarPillButton("回放", Icons.Default.PlayCircleOutline, compactLabels, onClick = onReplay)
                TopBarPillButton("导出", Icons.Default.SaveAlt, compactLabels, onClick = onOpenExport)
                TopBarPillButton("纸砚", Icons.Default.Tune, compactLabels, onClick = onOpenSettings)
                TopBarPillButton(
                    if (hasUpdateBadge) "新版" else "更新",
                    Icons.Default.SystemUpdate,
                    compactLabels,
                    onClick = onOpenUpdate
                )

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
                    Icon(Icons.Default.Speed, contentDescription = "高刷状态", tint = MoYanColors.CeladonJade, modifier = Modifier.size(14.dp))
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
}

@Composable
private fun TopBarPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconOnly: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x1EFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = if (iconOnly) 7.dp else 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = MoYanColors.WarmParchment, modifier = Modifier.size(15.dp))
        if (!iconOnly) {
            Text(label, color = MoYanColors.XuanIvory, fontSize = 12.sp)
        }
    }
}

@Composable
private fun MiniActionPill(
    text: String,
    highlighted: Boolean,
    accent: Color = MoYanColors.BrassGold,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (highlighted) accent else accent.copy(alpha = 0.22f))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (highlighted) MoYanColors.InkBlack else MoYanColors.XuanIvory,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun InkMiniGauge(label: String, value: Float, fillColor: Color, compact: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MoYanColors.MutedText, fontSize = if (compact) 8.sp else 9.sp)
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(if (compact) 18.dp else 32.dp)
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
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = Color(0x45000000),
            topLeft = Offset(2f, 3f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(4f, 4f)
        )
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
