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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.moyan.calligraphy.data.UpdateStatus
import com.moyan.calligraphy.engine.InkPhase
import com.moyan.calligraphy.engine.InkStudioState
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.model.BrushTipPreset
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.render.DynamicVesselView
import com.moyan.calligraphy.render.PaperSurfaceView
import com.moyan.calligraphy.render.VesselMode
import com.moyan.calligraphy.ui.components.AppUpdateDialog
import com.moyan.calligraphy.ui.components.BrushRackPanel
import com.moyan.calligraphy.ui.components.BrushTipSizeDialog
import com.moyan.calligraphy.ui.components.CompactBrushDock
import com.moyan.calligraphy.ui.components.CopybookPickerDialog
import com.moyan.calligraphy.ui.components.DemoCompletedBar
import com.moyan.calligraphy.ui.components.ExportAndGalleryDialog
import com.moyan.calligraphy.ui.components.InkDabAnimationEvent
import com.moyan.calligraphy.ui.components.InkstickTogglePill
import com.moyan.calligraphy.ui.components.InkstoneDabAnimationOverlay
import com.moyan.calligraphy.ui.components.OpenBadge
import com.moyan.calligraphy.ui.components.OpenBadgeTone
import com.moyan.calligraphy.ui.components.OpenToastPill
import com.moyan.calligraphy.ui.components.OppoTuningDialog
import com.moyan.calligraphy.ui.components.ReplayControlBar
import com.moyan.calligraphy.ui.components.SculptedInkstickOverlay
import com.moyan.calligraphy.ui.components.StudioSettingsDialog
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
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * OpenUI-styled adaptive top-down calligraphy desk (墨研 MoYan) supporting:
 * - Light & Dark neutral OpenUI canvas + hairline bordered cards
 * - Regular phones & OPPO Find N5 folded cover screen (bottom dock & compact landscape)
 * - OPPO Find N5 unfolded near-square display (upright horizontal console, landscape side tray,
 *   FlexForm Tabletop, Book vertical split)
 * - Wide tablets like OPPO Pad 2 (7:5 144Hz flagship desk)
 */
@Composable
fun MoYanDeskScreen(viewModel: StudioViewModel) {
    val inkState by viewModel.inkState.collectAsState()
    val deskConfig by viewModel.deskConfig.collectAsState()
    val replayState by viewModel.replayState.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val density = LocalDensity.current
    val tokens = Open
    val isDark = IsOpenDark

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showBrushTipDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showOppoDialog by remember { mutableStateOf(false) }
    var showCopybookDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showDryBrushHint by remember { mutableStateOf(false) }

    var paperViewRef by remember { mutableStateOf<PaperSurfaceView?>(null) }
    var inkstoneViewRef by remember { mutableStateOf<DynamicVesselView?>(null) }
    var basinViewRef by remember { mutableStateOf<DynamicVesselView?>(null) }

    // Synchronize OpenGL paper surround background color cleanly with OpenUI Light/Dark page
    LaunchedEffect(isDark, deskConfig.deskMaterial) {
        if (deskConfig.deskMaterial.followsTheme) {
            val bg = tokens.page
            viewModel.paperRenderer.setDeskBackgroundRgb(bg.red, bg.green, bg.blue)
        }
    }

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

        // 1. OpenUI neutral page canvas or optional traditional wood/stone desk surface
        DeskBackdropCanvas(material = deskConfig.deskMaterial, openPageColor = tokens.page)

        val outerPadH = if (adaptiveLayout.isCompactPhone) 8.dp else 14.dp
        val outerPadV = if (adaptiveLayout.isCompactPhone) 6.dp else 10.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = outerPadH, vertical = outerPadV),
            verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompactPhone) 6.dp else 10.dp)
        ) {
            // 2. OpenUI Floating Top Studio Bar
            TopStudioBar(
                inkState = inkState,
                config = deskConfig,
                replayState = replayState,
                layout = adaptiveLayout,
                hasUpdateBadge = updateState.status == UpdateStatus.UPDATE_AVAILABLE ||
                    updateState.status == UpdateStatus.READY_TO_INSTALL,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onNewSheet = viewModel::newPaperSheet,
                onOpenBrushTip = { showBrushTipDialog = true },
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
                DeskFormFactor.PHONE_PORTRAIT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        paperPane(Modifier.fillMaxWidth().weight(1f))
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
                                .height(166.dp)
                        )
                    }
                }

                DeskFormFactor.FOLDABLE_TABLETOP -> {
                    val hingeGapDp = with(density) {
                        max(14.dp.toPx(), adaptiveLayout.posture.hingeThicknessPx.toFloat()).toDp()
                    }
                    val topWeight = adaptiveLayout.posture.hingeCenterFraction.coerceIn(0.42f, 0.62f)
                    val bottomWeight = (1f - topWeight).coerceAtLeast(0.36f)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        paperPane(Modifier.fillMaxWidth().weight(topWeight))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(hingeGapDp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "悬停书案 · 上宣下砚",
                                color = tokens.faint,
                                fontSize = 10.sp,
                                fontWeight = OpenMedium
                            )
                        }
                        TabletopConsoleRow(
                            inkState = inkState,
                            grindToolSelected = deskConfig.grindToolSelected,
                            brushTipScale = deskConfig.brushTipScale,
                            viewModel = viewModel,
                            onInkstoneViewReady = { inkstoneViewRef = it },
                            onBasinViewReady = { basinViewRef = it },
                            onToggleGrindTool = viewModel::toggleGrindTool,
                            onAddInkstoneWater = onAddInkstoneWater,
                            onRefreshBasinWater = onRefreshBasinWater,
                            onSelectBrush = viewModel::selectBrush,
                            onOpenBrushTip = { showBrushTipDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(bottomWeight)
                        )
                    }
                }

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
                            brushTipScale = deskConfig.brushTipScale,
                            onInkstoneViewReady = { inkstoneViewRef = it },
                            onBasinViewReady = { basinViewRef = it },
                            onToggleGrindTool = viewModel::toggleGrindTool,
                            onAddInkstoneWater = onAddInkstoneWater,
                            onRefreshBasinWater = onRefreshBasinWater,
                            onSelectBrush = viewModel::selectBrush,
                            onOpenBrushTip = { showBrushTipDialog = true },
                            viewModel = viewModel,
                            compactBrushRows = false,
                            modifier = Modifier
                                .weight(rightWeight)
                                .fillMaxHeight()
                        )
                    }
                }

                DeskFormFactor.FOLDABLE_UNFOLDED,
                DeskFormFactor.TABLET_WIDE -> {
                    val isUnfoldedSquare = adaptiveLayout.formFactor == DeskFormFactor.FOLDABLE_UNFOLDED
                    val isUnfoldedUpright = isUnfoldedSquare && adaptiveLayout.heightDp >= adaptiveLayout.widthDp

                    if (isUnfoldedUpright) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            paperPane(Modifier.fillMaxWidth().weight(1f))
                            TabletopConsoleRow(
                                inkState = inkState,
                                grindToolSelected = deskConfig.grindToolSelected,
                                brushTipScale = deskConfig.brushTipScale,
                                viewModel = viewModel,
                                onInkstoneViewReady = { inkstoneViewRef = it },
                                onBasinViewReady = { basinViewRef = it },
                                onToggleGrindTool = viewModel::toggleGrindTool,
                                onAddInkstoneWater = onAddInkstoneWater,
                                onRefreshBasinWater = onRefreshBasinWater,
                                onSelectBrush = viewModel::selectBrush,
                                onOpenBrushTip = { showBrushTipDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                            )
                        }
                    } else {
                        val paperWeight = if (isUnfoldedSquare) 0.63f else 0.72f
                        val trayWeight = 1f - paperWeight

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val traySection: @Composable () -> Unit = {
                                StudioVesselsColumn(
                                    inkState = inkState,
                                    grindToolSelected = deskConfig.grindToolSelected,
                                    brushTipScale = deskConfig.brushTipScale,
                                    onInkstoneViewReady = { inkstoneViewRef = it },
                                    onBasinViewReady = { basinViewRef = it },
                                    onToggleGrindTool = viewModel::toggleGrindTool,
                                    onAddInkstoneWater = onAddInkstoneWater,
                                    onRefreshBasinWater = onRefreshBasinWater,
                                    onSelectBrush = viewModel::selectBrush,
                                    onOpenBrushTip = { showBrushTipDialog = true },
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

        // OpenUI Floating Toast Pill
        AnimatedVisibility(
            visible = deskConfig.statusToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 58.dp)
        ) {
            deskConfig.statusToast?.let { msg ->
                OpenToastPill(text = msg)
            }
        }

        // OpenUI Dialogs
        if (showBrushTipDialog) {
            BrushTipSizeDialog(
                activeBrush = inkState.activeBrush,
                activeInkColor = inkState.activeColor,
                paperType = deskConfig.paperType,
                brushTipScale = deskConfig.brushTipScale,
                onSelectBrush = viewModel::selectBrush,
                onBrushTipScaleChange = viewModel::setBrushTipScale,
                onDismiss = { showBrushTipDialog = false }
            )
        }

        if (showSettingsDialog) {
            StudioSettingsDialog(
                config = deskConfig,
                activeBrush = inkState.activeBrush,
                activeInkColor = inkState.activeColor,
                onSelectThemeMode = viewModel::selectThemeMode,
                onBrushTipScaleChange = viewModel::setBrushTipScale,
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
                activeFontStyle = deskConfig.copybookFontStyle,
                copybookOpacity = deskConfig.copybookOpacity,
                copybookTintMode = deskConfig.copybookTintMode,
                onSelectTemplate = { template, matchPreset ->
                    viewModel.applyCopybook(template, matchPreset)
                },
                onFontStyleChange = viewModel::setCopybookFontStyle,
                onOpacityChange = viewModel::setCopybookOpacity,
                onTintModeChange = viewModel::setCopybookTintMode,
                onPlayDemoYong = viewModel::playDemoYong,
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
    val t = Open
    val frameBg = if (deskConfig.deskMaterial.followsTheme) t.page else Color(deskConfig.deskMaterial.secondaryHex)

    Box(
        modifier = modifier
            .clip(RadiusCard)
            .background(frameBg)
            .border(1.dp, t.border, RadiusCard)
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

        val barWidth = if (isCompactPhone) 64.dp else 106.dp
        BrassPaperweightBar(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isCompactPhone) 14.dp else 26.dp, top = 8.dp)
                .size(width = barWidth, height = if (isCompactPhone) 6.dp else 8.dp)
        )
        BrassPaperweightBar(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = if (isCompactPhone) 14.dp else 26.dp, top = 8.dp)
                .size(width = barWidth, height = if (isCompactPhone) 6.dp else 8.dp)
        )

        AnimatedVisibility(
            visible = showDryBrushHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp, start = 12.dp, end = 12.dp)
        ) {
            OpenToastPill(text = "笔锋已干 · 请先至端砚墨池蘸墨，轻刮池沿逼墨后落纸")
        }

        if (replayState.isReplaying) {
            ReplayControlBar(
                state = replayState,
                onTogglePause = viewModel.replayController::togglePause,
                onSelectSpeed = viewModel.replayController::setSpeed,
                onStop = { viewModel.stopReplay() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        } else if (replayState.demoFinishedOnCanvas) {
            DemoCompletedBar(
                onReplay = viewModel::playDemoYong,
                onClearDemo = { viewModel.stopReplay() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        } else if (deskConfig.activeCopybook != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 10.dp)
                    .clip(PillShape)
                    .background(t.glass)
                    .border(1.dp, t.borderStrong, PillShape)
                    .clickable(onClick = onOpenCopybook)
                    .padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = t.ink, modifier = Modifier.size(13.dp))
                Text(
                    text = "临摹 ${deskConfig.activeCopybook.title} · ${(deskConfig.copybookOpacity * 100).roundToInt()}%",
                    color = t.ink,
                    fontSize = 11.sp,
                    fontWeight = OpenMedium,
                    style = TnumStyle
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(t.surface)
                        .clickable { viewModel.applyCopybook(null, false) }
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "收起字帖", tint = t.muted, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}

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
    val t = Open
    val inkActive = inkState.phase in listOf(InkPhase.GRINDING, InkPhase.DIPPING, InkPhase.WIPING)
    val rinseActive = inkState.phase == InkPhase.RINSING

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. OpenUI Compact Live Inkstone Card
        Column(
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight()
                .clip(RadiusLg)
                .background(t.canvas)
                .border(if (inkActive) 1.3.dp else 1.dp, if (inkActive) t.ink else t.border, RadiusLg)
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
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                InkstickTogglePill(
                    selected = grindToolSelected,
                    compact = true,
                    onClick = onToggleGrindTool,
                    modifier = Modifier.weight(1.15f)
                )
                OpenMiniPillButton(
                    text = "注水",
                    accentColor = t.teal,
                    onClick = onAddInkstoneWater,
                    modifier = Modifier.weight(0.85f)
                )
            }
        }

        // 2. OpenUI Compact Live Water Basin Card
        Column(
            modifier = Modifier
                .weight(0.32f)
                .fillMaxHeight()
                .clip(RadiusLg)
                .background(t.canvas)
                .border(if (rinseActive) 1.3.dp else 1.dp, if (rinseActive) t.teal else t.border, RadiusLg)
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
            Spacer(Modifier.height(4.dp))
            OpenMiniPillButton(
                text = "换清水",
                accentColor = t.teal,
                onClick = onRefreshBasinWater,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 3. OpenUI Compact 4-Brush Dock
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

@Composable
private fun TabletopConsoleRow(
    inkState: InkStudioState,
    grindToolSelected: Boolean,
    brushTipScale: Float,
    viewModel: StudioViewModel,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    onRefreshBasinWater: () -> Unit,
    onSelectBrush: (BrushType) -> Unit,
    onOpenBrushTip: () -> Unit,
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
            brushTipScale = brushTipScale,
            onSelectBrush = onSelectBrush,
            onOpenTipSize = onOpenBrushTip,
            compactRowHeight = true,
            modifier = Modifier
                .weight(0.34f)
                .fillMaxHeight()
        )
    }
}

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
    val t = Open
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
                    .openCard(RadiusLg)
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    InkstoneFluidBox(inkState, grindToolSelected, viewModel, onInkstoneViewReady, compactLabels = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    InkstickTogglePill(grindToolSelected, compact = true, onClick = onToggleGrindTool, modifier = Modifier.weight(1.1f))
                    OpenMiniPillButton("水", t.teal, onClick = onAddInkstoneWater, modifier = Modifier.weight(0.8f))
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight()
                    .openCard(RadiusLg)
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
                OpenMiniPillButton("换水", t.teal, onClick = onRefreshBasinWater, modifier = Modifier.fillMaxWidth())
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
    brushTipScale: Float,
    onInkstoneViewReady: (DynamicVesselView) -> Unit,
    onBasinViewReady: (DynamicVesselView) -> Unit,
    onToggleGrindTool: () -> Unit,
    onAddInkstoneWater: () -> Unit,
    onRefreshBasinWater: () -> Unit,
    onSelectBrush: (BrushType) -> Unit,
    onOpenBrushTip: () -> Unit,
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
            brushTipScale = brushTipScale,
            onSelectBrush = onSelectBrush,
            onOpenTipSize = onOpenBrushTip,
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
    val t = Open
    val active = inkState.phase in listOf(InkPhase.GRINDING, InkPhase.DIPPING, InkPhase.WIPING)

    Box(
        modifier = modifier
            .clip(RadiusCard)
            .background(t.canvas)
            .border(if (active) 1.3.dp else 1.dp, if (active) t.ink else t.border, RadiusCard)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "端砚",
                        color = t.ink,
                        fontSize = 14.sp,
                        fontWeight = OpenSemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "浓 ${(inkState.inkstoneConcentration * 100).roundToInt()}%",
                        color = t.ink,
                        fontSize = 11.5.sp,
                        fontWeight = OpenMedium,
                        style = TnumStyle,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "池 ${(inkState.inkstonePoolVolume * 100).roundToInt()}%",
                        color = t.muted,
                        fontSize = 10.5.sp,
                        fontWeight = OpenNormal,
                        style = TnumStyle,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    InkstickTogglePill(
                        selected = grindToolSelected,
                        compact = false,
                        onClick = onToggleGrindTool,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PillShape)
                            .background(t.tealSoft)
                            .border(0.8.dp, t.teal.copy(alpha = 0.25f), PillShape)
                            .clickable(onClick = onAddInkstoneWater)
                            .padding(vertical = 4.5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = t.teal, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("注水", color = t.teal, fontSize = 10.5.sp, fontWeight = OpenMedium, maxLines = 1, softWrap = false)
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
    var liveTouchX by remember { mutableStateOf(0.50f) }
    var liveTouchY by remember { mutableStateOf(0.32f) }
    var hasLiveGrindTouch by remember { mutableStateOf(false) }
    var dabEvents by remember { mutableStateOf<List<InkDabAnimationEvent>>(emptyList()) }

    val handleDabEvent: (Float, Float, Boolean, Float) -> Unit = { fx, fy, isPoolDip, strength ->
        val now = System.nanoTime()
        val next = InkDabAnimationEvent(
            id = now,
            fracX = fx,
            fracY = fy,
            isPoolDip = isPoolDip,
            strength = strength,
            startNanos = now
        )
        dabEvents = (dabEvents.takeLast(5) + next)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                DynamicVesselView(ctx, VesselMode.INKSTONE, viewModel.inkStateMachine).apply {
                    this.grindToolSelected = grindToolSelected
                    this.onVesselTouchChanged = { u, v, active ->
                        liveTouchX = u
                        liveTouchY = v
                        hasLiveGrindTouch = active
                    }
                    this.onInkDabEvent = handleDabEvent
                    onReady(this)
                }
            },
            update = { view ->
                view.grindToolSelected = grindToolSelected
                view.onVesselTouchChanged = { u, v, active ->
                    liveTouchX = u
                    liveTouchY = v
                    hasLiveGrindTouch = active
                }
                view.onInkDabEvent = handleDabEvent
            },
            modifier = Modifier.fillMaxSize()
        )
        Text(
            text = "墨池·蘸",
            color = Color(0x8CF2EDE4),
            fontSize = if (compactLabels) 7.sp else 8.sp,
            fontWeight = OpenMedium,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (compactLabels) 9.dp else 15.dp)
        )
        if (grindToolSelected || inkState.phase == InkPhase.GRINDING) {
            SculptedInkstickOverlay(
                grindTravelAccum = inkState.grindTravelAccum,
                isActivelyGrinding = inkState.phase == InkPhase.GRINDING || hasLiveGrindTouch,
                touchUvX = liveTouchX,
                touchUvY = liveTouchY,
                hasLiveTouch = hasLiveGrindTouch,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            InkstoneDabAnimationOverlay(
                events = dabEvents,
                inkColor = inkState.activeColor,
                onPruneExpired = { cutoffNs ->
                    dabEvents = dabEvents.filter { it.startNanos >= cutoffNs }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        val bottomHint = when {
            grindToolSelected -> "砚堂·研墨"
            !inkState.currentBrushLoad.isDry -> "砚边·轻点/逼墨"
            else -> "砚堂·研/逼"
        }
        Text(
            text = bottomHint,
            color = Color(0x88F2EDE4),
            fontSize = if (compactLabels) 7.sp else 8.sp,
            fontWeight = OpenMedium,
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
    val t = Open
    val active = inkState.phase == InkPhase.RINSING

    Box(
        modifier = modifier
            .clip(RadiusCard)
            .background(t.canvas)
            .border(if (active) 1.3.dp else 1.dp, if (active) t.teal else t.border, RadiusCard)
            .padding(8.dp)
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "清水盂",
                        color = t.ink,
                        fontSize = 14.sp,
                        fontWeight = OpenSemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    val waterLabel = when {
                        inkState.waterTurbidity < 0.16f -> "水清如镜"
                        inkState.waterTurbidity < 0.48f -> "微带淡墨"
                        inkState.waterTurbidity < 0.78f -> "水色渐浊"
                        else -> "墨浑宜换"
                    }
                    Text(
                        text = waterLabel,
                        color = t.teal,
                        fontSize = 11.sp,
                        fontWeight = OpenMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "快涮更净",
                        color = t.muted,
                        fontSize = 9.5.sp,
                        fontWeight = OpenNormal,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(t.tealSoft)
                        .border(0.8.dp, t.teal.copy(alpha = 0.28f), PillShape)
                        .clickable(onClick = onRefreshBasinWater)
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("换清水", color = t.teal, fontSize = 11.sp, fontWeight = OpenSemiBold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun TopStudioBar(
    inkState: InkStudioState,
    config: DeskUiConfig,
    replayState: ReplayUiState,
    layout: AdaptiveDeskLayout,
    hasUpdateBadge: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onNewSheet: () -> Unit,
    onOpenBrushTip: () -> Unit,
    onOpenCopybook: () -> Unit,
    onReplay: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenOppoInfo: () -> Unit,
    onResetZoom: () -> Unit
) {
    val t = Open
    val isNarrowPhone = layout.widthDp < 600
    val isMediumWidth = layout.widthDp in 600..859
    var overflowExpanded by remember { mutableStateOf(false) }

    val phaseTone = when (inkState.phase) {
        InkPhase.DRY -> OpenBadgeTone.NEUTRAL
        InkPhase.GRINDING -> OpenBadgeTone.WARNING
        InkPhase.DIPPING, InkPhase.WIPING -> OpenBadgeTone.INFO
        InkPhase.LOADED, InkPhase.WRITING -> OpenBadgeTone.SUCCESS
        InkPhase.RINSING -> OpenBadgeTone.TEAL
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RadiusCard, ambientColor = Color.Black.copy(0.06f), spotColor = Color.Black.copy(0.08f))
            .clip(RadiusCard)
            .background(t.canvas)
            .border(1.dp, t.borderStrong, RadiusCard)
            .padding(horizontal = if (isNarrowPhone) 8.dp else 12.dp, vertical = if (isNarrowPhone) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Iconic Vermilion Seal + OpenUI Status Badge + Tabular Ink Gauges
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 6.dp else 10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(
                modifier = Modifier
                    .size(if (isNarrowPhone) 28.dp else 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(t.sealRed),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "墨研",
                    color = Color.White,
                    fontSize = if (isNarrowPhone) 10.sp else 11.sp,
                    fontWeight = OpenSemiBold
                )
            }

            val tipLabel = BrushTipPreset.nearestLabel(config.brushTipScale)
            if (isNarrowPhone) {
                OpenBadge(
                    text = "${inkState.activeBrush.displayName}·$tipLabel",
                    tone = phaseTone,
                    modifier = Modifier.clickable(onClick = onOpenBrushTip)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OpenBadge(text = inkState.phase.label, tone = phaseTone)
                        Text(
                            text = inkState.activeBrush.displayName,
                            color = t.ink,
                            fontSize = 13.5.sp,
                            fontWeight = OpenSemiBold,
                            letterSpacing = (-0.2).sp,
                            maxLines = 1
                        )
                        OpenBadge(
                            text = "笔锋 $tipLabel",
                            tone = OpenBadgeTone.NEUTRAL,
                            icon = Icons.Rounded.Brush,
                            modifier = Modifier.clickable(onClick = onOpenBrushTip)
                        )
                        OpenBadge(text = config.paperType.displayName, tone = OpenBadgeTone.NEUTRAL)
                    }
                    Text(
                        text = inkState.phase.hint,
                        color = t.muted,
                        fontSize = 10.5.sp,
                        fontWeight = OpenNormal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val load = inkState.currentBrushLoad
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RadiusMd)
                    .background(t.surface)
                    .border(0.8.dp, t.border, RadiusMd)
                    .padding(horizontal = if (isNarrowPhone) 6.dp else 9.dp, vertical = 3.dp)
            ) {
                InkMiniGauge("锋", load.tipInk, t.ink, compact = isNarrowPhone)
                InkMiniGauge("腹", load.bellyInk, t.muted, compact = isNarrowPhone)
                if (!isNarrowPhone) {
                    InkMiniGauge("余", load.excessInk, t.sealRed, compact = false)
                }
            }
        }

        // Right: OpenUI Rounded Icons & Pill Buttons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 2.dp else 4.dp)
        ) {
            if (config.currentZoom > 1.05f || config.currentZoom < 0.95f) {
                OpenBadge(
                    text = if (isNarrowPhone) "复位" else "${(config.currentZoom * 100).roundToInt()}% 复位",
                    tone = OpenBadgeTone.INFO,
                    modifier = Modifier.clickable(onClick = onResetZoom)
                )
            }

            val iconBtnSize = if (isNarrowPhone) 28.dp else 32.dp
            val undoAvailable = config.canUndo || replayState.isDemoMode || replayState.demoFinishedOnCanvas
            IconButton(onClick = onUndo, enabled = undoAvailable, modifier = Modifier.size(iconBtnSize)) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = if (replayState.demoFinishedOnCanvas) "清除示范" else "撤销",
                    tint = if (undoAvailable) t.ink else t.faint,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onRedo, enabled = config.canRedo, modifier = Modifier.size(iconBtnSize)) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "重做",
                    tint = if (config.canRedo) t.ink else t.faint,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (isNarrowPhone) {
                IconButton(onClick = onOpenCopybook, modifier = Modifier.size(iconBtnSize)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = "临摹字帖",
                        tint = if (config.activeCopybook != null) t.brand else t.ink,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(iconBtnSize)) {
                    Icon(Icons.Rounded.Tune, contentDescription = "纸砚设置", tint = t.ink, modifier = Modifier.size(18.dp))
                }
                Box {
                    IconButton(onClick = { overflowExpanded = true }, modifier = Modifier.size(iconBtnSize)) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = t.ink, modifier = Modifier.size(18.dp))
                            if (hasUpdateBadge) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(t.brand))
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        containerColor = t.canvas
                    ) {
                        DropdownMenuItem(
                            text = { Text("笔锋粗细调节（${BrushTipPreset.nearestLabel(config.brushTipScale)}）", color = t.ink, fontWeight = OpenMedium) },
                            leadingIcon = { Icon(Icons.Rounded.Brush, null, tint = t.ink) },
                            onClick = { overflowExpanded = false; onOpenBrushTip() }
                        )
                        DropdownMenuItem(
                            text = { Text("名家碑帖与诗词临摹", color = t.ink, fontWeight = OpenMedium) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = t.ink) },
                            onClick = { overflowExpanded = false; onOpenCopybook() }
                        )
                        DropdownMenuItem(
                            text = { Text("铺新宣纸", color = t.ink, fontWeight = OpenNormal) },
                            leadingIcon = { Icon(Icons.Rounded.AddCircleOutline, null, tint = t.muted) },
                            onClick = { overflowExpanded = false; onNewSheet() }
                        )
                        DropdownMenuItem(
                            text = { Text("笔画回放 / 永字示范", color = t.ink, fontWeight = OpenNormal) },
                            leadingIcon = { Icon(Icons.Rounded.PlayCircleOutline, null, tint = t.muted) },
                            onClick = { overflowExpanded = false; onReplay() }
                        )
                        DropdownMenuItem(
                            text = { Text("导出 PNG 与作品集", color = t.ink, fontWeight = OpenNormal) },
                            leadingIcon = { Icon(Icons.Rounded.SaveAlt, null, tint = t.muted) },
                            onClick = { overflowExpanded = false; onOpenExport() }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (hasUpdateBadge) "检查更新（发现新版）" else "检查更新（支持镜像）",
                                    color = if (hasUpdateBadge) t.brand else t.ink,
                                    fontWeight = OpenMedium
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null, tint = t.brand) },
                            onClick = { overflowExpanded = false; onOpenUpdate() }
                        )
                        DropdownMenuItem(
                            text = { Text("形态与高刷（${config.displayInfo.activeHz.roundToInt()}Hz）", color = t.teal, style = TnumStyle) },
                            leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = t.teal) },
                            onClick = { overflowExpanded = false; onOpenOppoInfo() }
                        )
                    }
                }
            } else {
                val compactLabels = isMediumWidth
                OpenTopPillButton("字帖", Icons.AutoMirrored.Rounded.MenuBook, compactLabels, highlighted = config.activeCopybook != null, onClick = onOpenCopybook)
                OpenTopPillButton("新纸", Icons.Rounded.AddCircleOutline, compactLabels, onClick = onNewSheet)
                OpenTopPillButton("回放", Icons.Rounded.PlayCircleOutline, compactLabels, onClick = onReplay)
                OpenTopPillButton("导出", Icons.Rounded.SaveAlt, compactLabels, onClick = onOpenExport)
                OpenTopPillButton("纸砚", Icons.Rounded.Tune, compactLabels, onClick = onOpenSettings)
                OpenTopPillButton(
                    if (hasUpdateBadge) "新版" else "更新",
                    Icons.Rounded.SystemUpdate,
                    compactLabels,
                    highlighted = hasUpdateBadge,
                    onClick = onOpenUpdate
                )
                OpenBadge(
                    text = "${config.displayInfo.activeHz.roundToInt()}Hz",
                    tone = OpenBadgeTone.TEAL,
                    icon = Icons.Rounded.Speed,
                    modifier = Modifier.clickable(onClick = onOpenOppoInfo)
                )
            }
        }
    }
}

@Composable
private fun OpenTopPillButton(
    label: String,
    icon: ImageVector,
    iconOnly: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val t = Open
    val bg = if (highlighted) t.ink else t.surface
    val fg = if (highlighted) t.onInk else t.ink
    val border = if (highlighted) t.ink else t.border

    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(bg)
            .border(0.9.dp, border, PillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (iconOnly) 7.dp else 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(15.dp))
        if (!iconOnly) {
            Text(
                text = label,
                color = fg,
                fontSize = 11.5.sp,
                fontWeight = OpenMedium,
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun OpenMiniPillButton(
    text: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(PillShape)
            .background(accentColor.copy(alpha = 0.14f))
            .border(0.8.dp, accentColor.copy(alpha = 0.25f), PillShape)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = accentColor,
            fontSize = 10.sp,
            fontWeight = OpenSemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun InkMiniGauge(label: String, value: Float, fillColor: Color, compact: Boolean) {
    val t = Open
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = t.muted, fontSize = if (compact) 8.sp else 9.sp, fontWeight = OpenMedium)
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(if (compact) 18.dp else 30.dp)
                .height(3.5.dp)
                .clip(PillShape)
                .background(t.surfaceStrong)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(value.coerceIn(0f, 1f))
                    .clip(PillShape)
                    .background(fillColor)
            )
        }
    }
}

@Composable
private fun BrassPaperweightBar(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = Color(0x2E000000),
            topLeft = Offset(1.5f, 2.5f),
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
private fun DeskBackdropCanvas(material: DeskMaterial, openPageColor: Color) {
    if (material.followsTheme) {
        Box(modifier = Modifier.fillMaxSize().background(openPageColor))
        return
    }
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
