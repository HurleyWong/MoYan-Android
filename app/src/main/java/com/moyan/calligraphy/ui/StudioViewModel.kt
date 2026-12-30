package com.moyan.calligraphy.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moyan.calligraphy.data.AppUpdateManager
import com.moyan.calligraphy.data.ArtworkExporter
import com.moyan.calligraphy.data.ExportResult
import com.moyan.calligraphy.data.InstallLaunchOutcome
import com.moyan.calligraphy.data.UpdateMirrorRoute
import com.moyan.calligraphy.data.UpdateUiState
import com.moyan.calligraphy.engine.BrushInkLoad
import com.moyan.calligraphy.engine.BrushMeshBuilder
import com.moyan.calligraphy.engine.GestureAction
import com.moyan.calligraphy.engine.InkStateMachine
import com.moyan.calligraphy.engine.InkStudioState
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.engine.StrokeReplayController
import com.moyan.calligraphy.engine.StylusInputSampler
import com.moyan.calligraphy.engine.StylusSample
import com.moyan.calligraphy.model.AppThemeMode
import com.moyan.calligraphy.model.ArtworkDocument
import com.moyan.calligraphy.model.BrushTipPreset
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.CalligraphyFontStyle
import com.moyan.calligraphy.model.CopybookTemplate
import com.moyan.calligraphy.model.CopybookTintMode
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperFormat
import com.moyan.calligraphy.model.PaperType
import com.moyan.calligraphy.model.RecordedSample
import com.moyan.calligraphy.model.StrokeRecord
import com.moyan.calligraphy.render.DisplayRefreshInfo
import com.moyan.calligraphy.render.PaperGLRenderer
import com.moyan.calligraphy.render.PaperSurfaceView
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class DeskUiConfig(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val paperType: PaperType = PaperType.RAW_XUAN,
    val paperFormat: PaperFormat = PaperFormat.LANDSCAPE_7_5,
    val gridStyle: GridStyle = GridStyle.MI_ZI,
    val gridColumns: Int = 6,
    val gridRows: Int = 4,
    val showGrid: Boolean = true,
    val deskMaterial: DeskMaterial = DeskMaterial.OPENUI_STUDIO,
    val brushTipScale: Float = 1.0f,
    val stylusOnlyMode: Boolean = false,
    val motionPredictionEnabled: Boolean = true,
    val leftHandedDesk: Boolean = false,
    val grindToolSelected: Boolean = false,
    val currentZoom: Float = 1f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val strokeCount: Int = 0,
    val measuredFps: Float = 120f,
    val displayInfo: DisplayRefreshInfo = DisplayRefreshInfo(120f, 120f, 2800, 2000, true),
    val foldPosture: FoldPostureInfo = FoldPostureInfo(),
    val activeFormFactor: DeskFormFactor = DeskFormFactor.TABLET_WIDE,
    val activeCopybook: CopybookTemplate? = null,
    val copybookFontStyle: CalligraphyFontStyle = CalligraphyFontStyle.MA_SHAN_ZHENG_KAI,
    val copybookOpacity: Float = 0.30f,
    val copybookTintMode: CopybookTintMode = CopybookTintMode.FAINT_INK,
    val statusToast: String? = null,
    val savedArtworks: List<ArtworkDocument> = emptyList()
)

class StudioViewModel(application: Application) : AndroidViewModel(application), PaperSurfaceView.StrokeCallback {

    val inkStateMachine = InkStateMachine()
    val sampler = StylusInputSampler()
    val paperRenderer = PaperGLRenderer(application.applicationContext)
    val replayController = StrokeReplayController(paperRenderer, viewModelScope)
    val updateManager = AppUpdateManager(application.applicationContext)
    private val exporter = ArtworkExporter(application.applicationContext)
    private val meshBuilder = BrushMeshBuilder()

    val inkState: StateFlow<InkStudioState> = inkStateMachine.state
    val replayState: StateFlow<ReplayUiState> = replayController.replayState
    val updateState: StateFlow<UpdateUiState> = updateManager.uiState
    private var updateJob: Job? = null

    private val uiPrefs = application.getSharedPreferences("moyan_ui_prefs", Context.MODE_PRIVATE)
    private val _deskConfig = MutableStateFlow(
        DeskUiConfig(
            themeMode = runCatching {
                AppThemeMode.valueOf(uiPrefs.getString("theme_mode", AppThemeMode.SYSTEM.name) ?: "")
            }.getOrDefault(AppThemeMode.SYSTEM),
            brushTipScale = uiPrefs.getFloat("brush_tip_scale", 1.0f)
                .coerceIn(BrushTipPreset.MIN_SCALE, BrushTipPreset.MAX_SCALE)
        )
    )
    val deskConfig: StateFlow<DeskUiConfig> = _deskConfig.asStateFlow()

    // Stroke history stacks (up to 200 undo steps)
    private val committedStrokes = ArrayList<StrokeRecord>()
    private val redoStack = ArrayList<StrokeRecord>()

    // Active stroke recording state
    private var recordingSamples = ArrayList<RecordedSample>()
    private var activeStrokeStartLoad: BrushInkLoad = BrushInkLoad()
    private var activeStrokeBrush: BrushType = BrushType.JIAN_HAO
    private var activeStrokeColor: InkColorPreset = InkColorPreset.OIL_SOOT
    private var activeStrokeTipScale: Float = 1.0f
    private var lastSampleTimeMs: Long = 0L
    private var strokeMarkedPaper: Boolean = false
    private var hasUserCustomizedPaperFormat: Boolean = false

    init {
        sampler.screenDensity = application.resources.displayMetrics.density
        paperRenderer.start()
        paperRenderer.onFpsUpdate = { fps ->
            _deskConfig.value = _deskConfig.value.copy(measuredFps = fps)
        }
        refreshSavedArtworks()
    }

    override fun onCleared() {
        replayController.stopReplay()
        paperRenderer.release()
        super.onCleared()
    }

    fun updateDisplayRefreshInfo(info: DisplayRefreshInfo) {
        _deskConfig.value = _deskConfig.value.copy(displayInfo = info)
    }

    fun updateFoldPosture(posture: FoldPostureInfo) {
        _deskConfig.value = _deskConfig.value.copy(foldPosture = posture)
    }

    /**
     * Called when screen size or foldable posture updates (e.g. Find N5 fold/unfold).
     * Automatically adapts the initial blank paper format before the user writes, while
     * strictly preserving existing ink artwork if strokes already exist!
     */
    fun onAdaptiveLayoutUpdated(layout: AdaptiveDeskLayout, density: Float) {
        sampler.screenDensity = density
        val prev = _deskConfig.value
        val shouldAutoAdoptFormat = !hasUserCustomizedPaperFormat &&
            committedStrokes.isEmpty() &&
            !replayState.value.isReplaying &&
            !replayState.value.demoFinishedOnCanvas &&
            prev.paperFormat != layout.recommendedPaperFormat

        if (shouldAutoAdoptFormat) {
            val fmt = layout.recommendedPaperFormat
            paperRenderer.setPaperFormat(fmt)
            paperRenderer.setGrid(prev.gridStyle, fmt.defaultGridCols, fmt.defaultGridRows, prev.showGrid)
            _deskConfig.value = prev.copy(
                activeFormFactor = layout.formFactor,
                paperFormat = fmt,
                gridColumns = fmt.defaultGridCols,
                gridRows = fmt.defaultGridRows
            )
        } else if (prev.activeFormFactor != layout.formFactor) {
            _deskConfig.value = prev.copy(activeFormFactor = layout.formFactor)
        }
    }

    // --- PaperSurfaceView.StrokeCallback ---

    override fun onCanvasStrokeBegin(sample: StylusSample) {
        val rState = replayState.value
        if (rState.isReplaying || rState.demoFinishedOnCanvas) {
            stopReplay(showFeedbackToast = false)
        }
        val studio = inkStateMachine.snapshot()
        val paper = _deskConfig.value.paperType

        activeStrokeBrush = studio.activeBrush
        activeStrokeColor = studio.activeColor
        activeStrokeTipScale = _deskConfig.value.brushTipScale
        activeStrokeStartLoad = studio.currentBrushLoad
        recordingSamples = ArrayList(128)
        lastSampleTimeMs = sample.timestampMs
        strokeMarkedPaper = false

        paperRenderer.setInkColor(activeStrokeColor)
        val step = meshBuilder.beginStroke(sample, activeStrokeBrush, paper, inkStateMachine, activeStrokeTipScale)
        if (step.stamps.isNotEmpty()) {
            strokeMarkedPaper = true
            recordingSamples.add(
                RecordedSample(sample.x, sample.y, sample.pressure, sample.tilt, sample.orientation, 0)
            )
            // Single source of truth: stamps render directly into fixed+wet FBOs on the same VSYNC frame,
            // eliminating the liveRibbon overlay jump when lifting the stylus!
            paperRenderer.enqueueStamps(step.stamps)
        }
    }

    override fun onCanvasStrokeSamples(samples: List<StylusSample>, predicted: StylusSample?) {
        val paper = _deskConfig.value.paperType
        for (sample in samples) {
            val dtMs = (sample.timestampMs - lastSampleTimeMs).coerceIn(1L, 120L).toInt()
            lastSampleTimeMs = sample.timestampMs

            val step = meshBuilder.appendSample(sample, activeStrokeBrush, paper, inkStateMachine, activeStrokeTipScale)
            if (step.stamps.isNotEmpty()) {
                strokeMarkedPaper = true
                recordingSamples.add(
                    RecordedSample(sample.x, sample.y, sample.pressure, sample.tilt, sample.orientation, dtMs)
                )
                paperRenderer.enqueueStamps(step.stamps)
            }
        }
        if (strokeMarkedPaper && predicted != null) {
            val predVerts = meshBuilder.buildPredictedTail(predicted, activeStrokeBrush, activeStrokeTipScale)
            paperRenderer.updatePredictedTail(predVerts)
        } else {
            paperRenderer.updatePredictedTail(FloatArray(0))
        }
    }

    override fun onCanvasStrokeEnd(sample: StylusSample) {
        val paper = _deskConfig.value.paperType
        val tail = meshBuilder.endStroke(sample, activeStrokeBrush, paper, inkStateMachine, activeStrokeTipScale)
        if (tail.stamps.isNotEmpty()) {
            strokeMarkedPaper = true
            paperRenderer.enqueueStamps(tail.stamps)
        }
        paperRenderer.commitLiveStroke()

        if (strokeMarkedPaper && recordingSamples.isNotEmpty()) {
            val record = StrokeRecord(
                id = System.nanoTime(),
                brushType = activeStrokeBrush,
                inkColor = activeStrokeColor,
                initialTipInk = activeStrokeStartLoad.tipInk,
                initialBellyInk = activeStrokeStartLoad.bellyInk,
                initialExcessInk = activeStrokeStartLoad.excessInk,
                initialWaterLoad = activeStrokeStartLoad.waterLoad,
                initialInkShade = activeStrokeStartLoad.inkShade,
                samples = recordingSamples.toList(),
                tipScale = activeStrokeTipScale
            )
            committedStrokes.add(record)
            if (committedStrokes.size > 200) {
                committedStrokes.removeAt(0)
            }
            redoStack.clear()
            syncHistoryFlags()
        }
    }

    override fun onCanvasViewportChange(zoom: Float, panX: Float, panY: Float) {
        _deskConfig.value = _deskConfig.value.copy(currentZoom = zoom)
    }

    override fun onCanvasGestureAction(action: GestureAction) {
        when (action) {
            GestureAction.UNDO -> undo()
            GestureAction.REDO -> redo()
            GestureAction.CYCLE_BRUSH -> {
                val next = inkStateMachine.cycleNextBrush()
                showToast("已切换至 ${next.activeBrush.displayName}（${next.activeBrush.subtitle}）")
            }
            GestureAction.TOGGLE_ERASER -> {
                // Stylus secondary button toggles inkstick grinding shortcut on OPPO Pencil
                toggleGrindTool()
            }
        }
    }

    // --- Desk Actions ---

    fun selectBrush(brush: BrushType) {
        inkStateMachine.selectBrush(brush)
        _deskConfig.value = _deskConfig.value.copy(grindToolSelected = false)
    }

    fun toggleGrindTool() {
        val next = !_deskConfig.value.grindToolSelected
        _deskConfig.value = _deskConfig.value.copy(grindToolSelected = next)
        showToast(if (next) "已执墨条：在砚台轻划研墨" else "已执毛笔：砚池蘸墨、砚沿逼墨")
    }

    fun selectPaper(paper: PaperType) {
        _deskConfig.value = _deskConfig.value.copy(paperType = paper)
        paperRenderer.setPaperType(paper)
    }

    fun selectPaperFormat(format: PaperFormat) {
        hasUserCustomizedPaperFormat = true
        replayController.stopReplay()
        val cur = _deskConfig.value
        if (cur.paperFormat == format) return
        committedStrokes.clear()
        redoStack.clear()
        paperRenderer.setPaperFormat(format)
        paperRenderer.setGrid(cur.gridStyle, format.defaultGridCols, format.defaultGridRows, cur.showGrid)
        _deskConfig.value = cur.copy(
            paperFormat = format,
            gridColumns = format.defaultGridCols,
            gridRows = format.defaultGridRows,
            canUndo = false,
            canRedo = false,
            strokeCount = 0
        )
        showToast("已切换画幅为 ${format.displayName}（${format.widthPx}×${format.heightPx}）")
    }

    fun selectGrid(style: GridStyle, cols: Int = _deskConfig.value.gridColumns, rows: Int = _deskConfig.value.gridRows) {
        val visible = style != GridStyle.NONE
        _deskConfig.value = _deskConfig.value.copy(
            gridStyle = style,
            gridColumns = cols,
            gridRows = rows,
            showGrid = visible
        )
        paperRenderer.setGrid(style, cols, rows, visible)
    }

    fun selectInkColor(preset: InkColorPreset) {
        inkStateMachine.selectInkColor(preset)
        paperRenderer.setInkColor(preset)
    }

    fun selectThemeMode(mode: AppThemeMode) {
        uiPrefs.edit().putString("theme_mode", mode.name).apply()
        _deskConfig.value = _deskConfig.value.copy(themeMode = mode)
    }

    fun setBrushTipScale(scale: Float) {
        val clamped = scale.coerceIn(BrushTipPreset.MIN_SCALE, BrushTipPreset.MAX_SCALE)
        uiPrefs.edit().putFloat("brush_tip_scale", clamped).apply()
        _deskConfig.value = _deskConfig.value.copy(brushTipScale = clamped)
    }

    fun selectDeskMaterial(material: DeskMaterial) {
        _deskConfig.value = _deskConfig.value.copy(deskMaterial = material)
        paperRenderer.setDeskMaterial(material)
    }

    fun setStylusOnlyMode(enabled: Boolean) {
        sampler.stylusOnlyMode = enabled
        _deskConfig.value = _deskConfig.value.copy(stylusOnlyMode = enabled)
    }

    fun setMotionPrediction(enabled: Boolean) {
        sampler.enableMotionPrediction = enabled
        _deskConfig.value = _deskConfig.value.copy(motionPredictionEnabled = enabled)
    }

    fun setLeftHandedDesk(enabled: Boolean) {
        _deskConfig.value = _deskConfig.value.copy(leftHandedDesk = enabled)
    }

    fun newPaperSheet() {
        replayController.stopReplay()
        committedStrokes.clear()
        redoStack.clear()
        paperRenderer.clearPaper()
        syncHistoryFlags()
        showToast("已铺新宣纸")
    }

    fun undo() {
        val rState = replayState.value
        if (rState.isDemoMode || rState.demoFinishedOnCanvas) {
            stopReplay()
            return
        }
        if (committedStrokes.isEmpty()) return
        replayController.stopReplay()
        val removed = committedStrokes.removeAt(committedStrokes.lastIndex)
        redoStack.add(removed)
        replayController.rasterizeImmediately(committedStrokes.toList(), _deskConfig.value.paperType)
        syncHistoryFlags()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        replayController.stopReplay()
        val restored = redoStack.removeAt(redoStack.lastIndex)
        committedStrokes.add(restored)
        replayController.rasterizeImmediately(committedStrokes.toList(), _deskConfig.value.paperType)
        syncHistoryFlags()
    }

    fun replayCurrentOrDemo() {
        if (committedStrokes.isNotEmpty()) {
            replayController.startReplay(
                strokes = committedStrokes.toList(),
                paper = _deskConfig.value.paperType,
                isDemoMode = false
            )
        } else {
            playDemoYong()
        }
    }

    /**
     * Plays the 《永》字八法 demonstration strictly as a non-destructive preview overlay
     * without polluting [committedStrokes]; stopping or dismissing restores the paper cleanly.
     */
    fun playDemoYong() {
        val demo = StrokeReplayController.buildDemoYongStrokes(
            paperRenderer.canvasWidth,
            paperRenderer.canvasHeight
        )
        showToast("正在示范回放《永》字八法（点击结束可随时清除）")
        replayController.startReplay(
            strokes = demo,
            paper = _deskConfig.value.paperType,
            isDemoMode = true
        )
    }

    /**
     * Ends active replay or clears a finished demo "永" from the paper,
     * restoring either a blank sheet or the user's original committed strokes.
     */
    fun stopReplay(showFeedbackToast: Boolean = true) {
        val rState = replayState.value
        val wasDemo = rState.isDemoMode || rState.demoFinishedOnCanvas
        val wasActive = rState.isReplaying || rState.demoFinishedOnCanvas
        replayController.stopReplay()
        if (!wasActive) return

        if (committedStrokes.isEmpty()) {
            paperRenderer.clearPaper()
            if (showFeedbackToast && wasDemo) {
                showToast("已结束示范并清除《永》字")
            }
        } else {
            replayController.rasterizeImmediately(committedStrokes.toList(), _deskConfig.value.paperType)
            if (showFeedbackToast && wasDemo) {
                showToast("已结束示范并恢复原习作")
            }
        }
        syncHistoryFlags()
    }

    fun exportPng(
        transparentInkOnly: Boolean,
        includeGrid: Boolean,
        includeCopybook: Boolean = false,
        onResult: (ExportResult) -> Unit
    ) {
        paperRenderer.exportBitmap(transparentInkOnly, includeGrid, includeCopybook) { bitmap: Bitmap ->
            viewModelScope.launch {
                val res = exporter.savePngToGallery(bitmap, "习作", transparentInkOnly)
                bitmap.recycle()
                showToast(
                    if (res.success) "已导出至 ${res.displayPath}"
                    else "导出失败：${res.errorMessage}"
                )
                onResult(res)
            }
        }
    }

    // --- Copybook Tracing Templates (诗词碑帖临摹) ---

    fun applyCopybook(template: CopybookTemplate?, matchRecommendedPreset: Boolean = true) {
        val cur = _deskConfig.value
        if (template == null) {
            paperRenderer.setCopybook(null, cur.copybookFontStyle, cur.copybookOpacity, cur.copybookTintMode)
            _deskConfig.value = cur.copy(activeCopybook = null)
            showToast("已收起临摹字帖")
            return
        }

        if (matchRecommendedPreset) {
            if (cur.paperFormat != template.recommendedFormat && committedStrokes.isEmpty()) {
                hasUserCustomizedPaperFormat = true
                paperRenderer.setPaperFormat(template.recommendedFormat)
                _deskConfig.value = _deskConfig.value.copy(paperFormat = template.recommendedFormat)
            }
            selectPaper(template.recommendedPaper)
            selectGrid(template.recommendedGrid, template.gridCols, template.gridRows)
        }

        val targetFont = template.defaultFontStyle
        val updated = _deskConfig.value.copy(
            activeCopybook = template,
            copybookFontStyle = targetFont
        )
        _deskConfig.value = updated
        paperRenderer.setCopybook(template, targetFont, updated.copybookOpacity, updated.copybookTintMode)
        showToast("已铺设书法临摹：${template.title}（${targetFont.shortName}）")
    }

    fun setCopybookFontStyle(fontStyle: CalligraphyFontStyle) {
        val cur = _deskConfig.value.copy(copybookFontStyle = fontStyle)
        _deskConfig.value = cur
        paperRenderer.setCopybook(cur.activeCopybook, fontStyle, cur.copybookOpacity, cur.copybookTintMode)
    }

    fun setCopybookOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.08f, 0.82f)
        val cur = _deskConfig.value.copy(copybookOpacity = clamped)
        _deskConfig.value = cur
        paperRenderer.setCopybook(cur.activeCopybook, cur.copybookFontStyle, clamped, cur.copybookTintMode)
    }

    fun setCopybookTintMode(mode: CopybookTintMode) {
        val cur = _deskConfig.value.copy(copybookTintMode = mode)
        _deskConfig.value = cur
        paperRenderer.setCopybook(cur.activeCopybook, cur.copybookFontStyle, cur.copybookOpacity, mode)
    }

    // --- In-App GitHub Updater ---

    fun selectUpdateRoute(route: UpdateMirrorRoute) {
        updateManager.selectRoute(route)
    }

    fun checkForUpdates() {
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun downloadUpdate() {
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateManager.downloadSelectedRelease()
        }
    }

    fun cancelUpdateDownload() {
        updateJob?.cancel()
        updateJob = null
    }

    fun installDownloadedUpdate() {
        when (updateManager.launchSystemInstaller()) {
            InstallLaunchOutcome.LAUNCHED_INSTALLER -> {
                showToast("已调起系统安装器，请确认完成安装")
            }
            InstallLaunchOutcome.NEED_UNKNOWN_SOURCES_PERMISSION -> {
                showToast("请先开启「允许安装未知应用」权限，返回后再次点击立即安装")
            }
            InstallLaunchOutcome.FAILED -> {
                showToast("调起安装器失败，请尝试重新下载安装包")
            }
        }
    }

    fun saveCurrentArtwork(title: String = "墨研习作") {
        if (committedStrokes.isEmpty()) {
            showToast("宣纸尚空白，挥毫后再存盘")
            return
        }
        val cfg = _deskConfig.value
        val now = System.currentTimeMillis()
        val doc = ArtworkDocument(
            id = UUID.randomUUID().toString().take(8),
            title = title,
            createdAtMs = now,
            updatedAtMs = now,
            canvasWidth = paperRenderer.canvasWidth,
            canvasHeight = paperRenderer.canvasHeight,
            paperType = cfg.paperType,
            gridStyle = cfg.gridStyle,
            gridColumns = cfg.gridColumns,
            gridRows = cfg.gridRows,
            strokes = committedStrokes.toList()
        )
        viewModelScope.launch {
            exporter.saveDocument(doc)
            refreshSavedArtworks()
            showToast("已保存笔画档案「${doc.title}」（${doc.strokes.size} 笔）")
        }
    }

    fun loadArtworkDocument(doc: ArtworkDocument, startReplay: Boolean = false) {
        replayController.stopReplay()
        val matchedFormat = PaperFormat.entries.firstOrNull {
            it.widthPx == doc.canvasWidth && it.heightPx == doc.canvasHeight
        } ?: PaperFormat.LANDSCAPE_7_5
        hasUserCustomizedPaperFormat = true
        paperRenderer.setPaperFormat(matchedFormat)
        _deskConfig.value = _deskConfig.value.copy(paperFormat = matchedFormat)
        selectPaper(doc.paperType)
        selectGrid(doc.gridStyle, doc.gridColumns, doc.gridRows)
        committedStrokes.clear()
        committedStrokes.addAll(doc.strokes)
        redoStack.clear()
        syncHistoryFlags()
        if (startReplay) {
            replayController.startReplay(doc.strokes, doc.paperType)
        } else {
            replayController.rasterizeImmediately(doc.strokes, doc.paperType)
        }
        showToast("已载入「${doc.title}」")
    }

    fun deleteArtworkDocument(id: String) {
        viewModelScope.launch {
            exporter.deleteDocument(id)
            refreshSavedArtworks()
        }
    }

    fun clearToast() {
        _deskConfig.value = _deskConfig.value.copy(statusToast = null)
    }

    fun showToast(message: String) {
        _deskConfig.value = _deskConfig.value.copy(statusToast = message)
    }

    private fun refreshSavedArtworks() {
        viewModelScope.launch {
            val docs = exporter.listDocuments()
            _deskConfig.value = _deskConfig.value.copy(savedArtworks = docs)
        }
    }

    private fun syncHistoryFlags() {
        _deskConfig.value = _deskConfig.value.copy(
            canUndo = committedStrokes.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            strokeCount = committedStrokes.size
        )
    }
}
