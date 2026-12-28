package com.moyan.calligraphy.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moyan.calligraphy.data.ArtworkExporter
import com.moyan.calligraphy.data.ExportResult
import com.moyan.calligraphy.engine.BrushInkLoad
import com.moyan.calligraphy.engine.BrushMeshBuilder
import com.moyan.calligraphy.engine.GestureAction
import com.moyan.calligraphy.engine.InkStateMachine
import com.moyan.calligraphy.engine.InkStudioState
import com.moyan.calligraphy.engine.ReplayUiState
import com.moyan.calligraphy.engine.StrokeReplayController
import com.moyan.calligraphy.engine.StylusInputSampler
import com.moyan.calligraphy.engine.StylusSample
import com.moyan.calligraphy.model.ArtworkDocument
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperType
import com.moyan.calligraphy.model.RecordedSample
import com.moyan.calligraphy.model.StrokeRecord
import com.moyan.calligraphy.render.DisplayRefreshInfo
import com.moyan.calligraphy.render.PaperGLRenderer
import com.moyan.calligraphy.render.PaperSurfaceView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class DeskUiConfig(
    val paperType: PaperType = PaperType.RAW_XUAN,
    val gridStyle: GridStyle = GridStyle.MI_ZI,
    val gridColumns: Int = 6,
    val gridRows: Int = 4,
    val showGrid: Boolean = true,
    val deskMaterial: DeskMaterial = DeskMaterial.WALNUT,
    val stylusOnlyMode: Boolean = false,
    val motionPredictionEnabled: Boolean = true,
    val leftHandedDesk: Boolean = false,
    val grindToolSelected: Boolean = false,
    val currentZoom: Float = 1f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val strokeCount: Int = 0,
    val measuredFps: Float = 144f,
    val displayInfo: DisplayRefreshInfo = DisplayRefreshInfo(144f, 144f, 2800, 2000, true),
    val statusToast: String? = null,
    val savedArtworks: List<ArtworkDocument> = emptyList()
)

class StudioViewModel(application: Application) : AndroidViewModel(application), PaperSurfaceView.StrokeCallback {

    val inkStateMachine = InkStateMachine()
    val sampler = StylusInputSampler()
    val paperRenderer = PaperGLRenderer(application.applicationContext)
    val replayController = StrokeReplayController(paperRenderer, viewModelScope)
    private val exporter = ArtworkExporter(application.applicationContext)
    private val meshBuilder = BrushMeshBuilder()

    val inkState: StateFlow<InkStudioState> = inkStateMachine.state
    val replayState: StateFlow<ReplayUiState> = replayController.replayState

    private val _deskConfig = MutableStateFlow(DeskUiConfig())
    val deskConfig: StateFlow<DeskUiConfig> = _deskConfig.asStateFlow()

    // Stroke history stacks (up to 200 undo steps)
    private val committedStrokes = ArrayList<StrokeRecord>()
    private val redoStack = ArrayList<StrokeRecord>()

    // Active stroke recording state
    private var recordingSamples = ArrayList<RecordedSample>()
    private var activeStrokeStartLoad: BrushInkLoad = BrushInkLoad()
    private var activeStrokeBrush: BrushType = BrushType.JIAN_HAO
    private var activeStrokeColor: InkColorPreset = InkColorPreset.OIL_SOOT
    private var lastSampleTimeMs: Long = 0L
    private var strokeMarkedPaper: Boolean = false

    init {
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

    // --- PaperSurfaceView.StrokeCallback ---

    override fun onCanvasStrokeBegin(sample: StylusSample) {
        if (replayState.value.isReplaying) {
            replayController.stopReplay()
        }
        val studio = inkStateMachine.snapshot()
        val paper = _deskConfig.value.paperType

        activeStrokeBrush = studio.activeBrush
        activeStrokeColor = studio.activeColor
        activeStrokeStartLoad = studio.currentBrushLoad
        recordingSamples = ArrayList(128)
        lastSampleTimeMs = sample.timestampMs
        strokeMarkedPaper = false

        paperRenderer.setInkColor(activeStrokeColor)
        val step = meshBuilder.beginStroke(sample, activeStrokeBrush, paper, inkStateMachine)
        if (step.stamps.isNotEmpty()) {
            strokeMarkedPaper = true
            recordingSamples.add(
                RecordedSample(sample.x, sample.y, sample.pressure, sample.tilt, sample.orientation, 0)
            )
            paperRenderer.enqueueStamps(step.stamps)
            paperRenderer.appendLiveRibbon(step.ribbonVertices)
        }
    }

    override fun onCanvasStrokeSamples(samples: List<StylusSample>, predicted: StylusSample?) {
        val paper = _deskConfig.value.paperType
        for (sample in samples) {
            val dtMs = (sample.timestampMs - lastSampleTimeMs).coerceIn(1L, 120L).toInt()
            lastSampleTimeMs = sample.timestampMs

            val step = meshBuilder.appendSample(sample, activeStrokeBrush, paper, inkStateMachine)
            if (step.stamps.isNotEmpty()) {
                strokeMarkedPaper = true
                recordingSamples.add(
                    RecordedSample(sample.x, sample.y, sample.pressure, sample.tilt, sample.orientation, dtMs)
                )
                paperRenderer.enqueueStamps(step.stamps)
                if (step.ribbonVertices.isNotEmpty()) {
                    paperRenderer.appendLiveRibbon(step.ribbonVertices)
                }
            }
        }
        if (strokeMarkedPaper && predicted != null) {
            val predVerts = meshBuilder.buildPredictedTail(predicted, activeStrokeBrush)
            paperRenderer.updatePredictedTail(predVerts)
        } else {
            paperRenderer.updatePredictedTail(FloatArray(0))
        }
    }

    override fun onCanvasStrokeEnd(sample: StylusSample) {
        val paper = _deskConfig.value.paperType
        val tail = meshBuilder.endStroke(sample, activeStrokeBrush, paper, inkStateMachine)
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
                samples = recordingSamples.toList()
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

    fun selectDeskMaterial(material: DeskMaterial) {
        _deskConfig.value = _deskConfig.value.copy(deskMaterial = material)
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
        val list = if (committedStrokes.isNotEmpty()) {
            committedStrokes.toList()
        } else {
            val demo = StrokeReplayController.buildDemoYongStrokes(
                paperRenderer.canvasWidth,
                paperRenderer.canvasHeight
            )
            committedStrokes.clear()
            committedStrokes.addAll(demo)
            syncHistoryFlags()
            showToast("正在示范回放《永》字八法")
            demo
        }
        replayController.startReplay(list, _deskConfig.value.paperType)
    }

    fun exportPng(
        transparentInkOnly: Boolean,
        includeGrid: Boolean,
        onResult: (ExportResult) -> Unit
    ) {
        paperRenderer.exportBitmap(transparentInkOnly, includeGrid) { bitmap: Bitmap ->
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
