package com.moyan.calligraphy

import com.moyan.calligraphy.engine.BrushMeshBuilder
import com.moyan.calligraphy.engine.InkPhase
import com.moyan.calligraphy.engine.InkStateMachine
import com.moyan.calligraphy.engine.StrokeReplayController
import com.moyan.calligraphy.engine.StylusInputSampler
import com.moyan.calligraphy.engine.StylusSample
import com.moyan.calligraphy.model.ArtworkDocument
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.PaperType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoYanCoreEngineTest {

    @Test
    fun inkStateMachine_followsFullCeremonialClosedLoop() {
        val fsm = InkStateMachine(initialConcentration = 0.40f, initialPoolVolume = 0.50f)

        // 1. Starts DRY
        assertEquals(InkPhase.DRY, fsm.snapshot().phase)
        assertTrue(fsm.snapshot().currentBrushLoad.isDry)

        // Attempting to write while DRY refuses ink deposition and emits dry warning
        val dryOut = fsm.onStrokeStep(40f, 20f, 0.7f, 300f, PaperType.RAW_XUAN)
        assertFalse(dryOut.canMarkPaper)
        assertTrue(fsm.snapshot().dryWarningEventId != 0L)

        // 2. GRINDING (研墨) thickens inkstone concentration and builds pool volume
        val beforeConc = fsm.snapshot().inkstoneConcentration
        repeat(8) { fsm.onGrindInk(distancePx = 90f, pressure = 0.8f, dtSec = 0.05f) }
        assertEquals(InkPhase.GRINDING, fsm.snapshot().phase)
        assertTrue(fsm.snapshot().inkstoneConcentration > beforeConc + 0.15f)

        // 3. DIPPING (蘸墨) saturates tip, belly, and builds excessInk
        repeat(6) { fsm.onDipBrush(distancePx = 50f, pressure = 0.75f, dtSec = 0.08f) }
        assertEquals(InkPhase.DIPPING, fsm.snapshot().phase)
        val afterDip = fsm.snapshot().currentBrushLoad
        assertTrue(afterDip.tipInk > 0.65f)
        assertTrue(afterDip.bellyInk > 0.50f)
        assertTrue(afterDip.excessInk > 0.25f)

        // 4. WIPING (逼墨) removes excess ink and coats rim film
        val wipe = fsm.onWipeOnRim(distancePx = 120f, pressure = 0.7f, dtSec = 0.06f)
        assertEquals(InkPhase.WIPING, fsm.snapshot().phase)
        assertTrue(wipe.depositedRimInk > 0.05f)
        assertTrue(fsm.snapshot().currentBrushLoad.excessInk < afterDip.excessInk)
        assertTrue(fsm.snapshot().inkstoneRimFilm > 0.04f)

        // Release settles to LOADED
        fsm.onInteractionEnd()
        assertEquals(InkPhase.LOADED, fsm.snapshot().phase)

        // 5. WRITING drains ink gradually and triggers higher drySplitFactor on fast low-ink strokes
        val initialStroke = fsm.onStrokeStep(30f, 28f, 0.7f, 220f, PaperType.RAW_XUAN)
        assertTrue(initialStroke.canMarkPaper)
        assertEquals(InkPhase.WRITING, fsm.snapshot().phase)
        assertTrue(initialStroke.pigmentDensity > 0.35f)

        var lastOut = initialStroke
        repeat(160) {
            val step = fsm.onStrokeStep(80f, 38f, 0.8f, 1400f, PaperType.RAW_XUAN)
            if (step.canMarkPaper) lastOut = step
        }
        assertTrue(
            "Fast depleting strokes should increase dry-brush flying-white split",
            lastOut.drySplitFactor > initialStroke.drySplitFactor
        )

        // 6. RINSING (洗笔) washes remaining pigment into water basin and raises turbidity
        fsm.onDipBrush(80f, 0.8f, 0.2f)
        val rinse = fsm.onRinseBrush(distancePx = 220f, speedPxPerSec = 1100f, pressure = 0.8f, dtSec = 0.12f)
        assertEquals(InkPhase.RINSING, fsm.snapshot().phase)
        assertTrue(rinse.releasedPigment > 0f)
        assertTrue(fsm.snapshot().waterTurbidity > 0f)

        // Refreshing basin water resets turbidity to zero
        fsm.refreshBasinWater()
        assertEquals(0f, fsm.snapshot().waterTurbidity, 1e-5f)
    }

    @Test
    fun brushMeshBuilder_generatesDraggedFootprintsAndExitTaper() {
        val fsm = InkStateMachine(initialConcentration = 0.9f, initialPoolVolume = 0.8f)
        repeat(4) { fsm.onDipBrush(60f, 0.8f, 0.1f) }
        fsm.onInteractionEnd()

        val builder = BrushMeshBuilder()
        val s0 = StylusSample(300f, 300f, 0.55f, 0.25f, 0.4f, 1000L, 0f, true)
        val s1 = StylusSample(380f, 315f, 0.82f, 0.45f, 0.4f, 1014L, 620f, true)
        val s2 = StylusSample(460f, 390f, 0.60f, 0.30f, 1.1f, 1028L, 840f, true)
        val sEnd = StylusSample(485f, 415f, 0.12f, 0.20f, 1.1f, 1038L, 950f, true)

        val g0 = builder.beginStroke(s0, BrushType.JIAN_HAO, PaperType.RAW_XUAN, fsm)
        val g1 = builder.appendSample(s1, BrushType.JIAN_HAO, PaperType.RAW_XUAN, fsm)
        val g2 = builder.appendSample(s2, BrushType.JIAN_HAO, PaperType.RAW_XUAN, fsm)
        val gEnd = builder.endStroke(sEnd, BrushType.JIAN_HAO, PaperType.RAW_XUAN, fsm)

        assertTrue(g0.stamps.isNotEmpty())
        assertTrue(g1.stamps.size >= 3)
        assertTrue(g1.ribbonVertices.size >= BrushMeshBuilder.FLOATS_PER_VERTEX * 4)
        assertTrue(g2.stamps.isNotEmpty())
        assertTrue(gEnd.stamps.size >= 3)
        // Calligraphic exit taper shrinks footprint radius toward a fine point
        assertTrue(gEnd.stamps.last().radiusMajor < gEnd.stamps.first().radiusMajor)
    }

    @Test
    fun stylusPressureCurve_isMonotonicAndRespectsDeadzone() {
        val sampler = StylusInputSampler()
        val p0 = sampler.normalizeStylusPressure(0.005f)
        val pLow = sampler.normalizeStylusPressure(0.15f)
        val pMid = sampler.normalizeStylusPressure(0.50f)
        val pHigh = sampler.normalizeStylusPressure(0.95f)

        assertTrue(p0 <= 0.05f)
        assertTrue(pLow > p0)
        assertTrue(pMid > pLow)
        assertTrue(pHigh > pMid)
        assertTrue(pHigh <= 1.0f)
    }

    @Test
    fun artworkDocument_serializesAndDeserializesLosslessly() {
        val strokes = StrokeReplayController.buildDemoYongStrokes(1960, 1400)
        val original = ArtworkDocument(
            id = "yong-demo",
            title = "永字八法",
            createdAtMs = 1700000000000L,
            updatedAtMs = 1700000005000L,
            canvasWidth = 1960,
            canvasHeight = 1400,
            paperType = PaperType.RAW_XUAN,
            gridStyle = GridStyle.MI_ZI,
            gridColumns = 6,
            gridRows = 4,
            strokes = strokes
        )

        val json = original.toJsonString()
        val restored = ArtworkDocument.fromJsonString(json)

        assertEquals(original.id, restored.id)
        assertEquals(original.title, restored.title)
        assertEquals(original.paperType, restored.paperType)
        assertEquals(original.gridStyle, restored.gridStyle)
        assertEquals(original.strokes.size, restored.strokes.size)
        assertEquals(original.strokes.first().samples.size, restored.strokes.first().samples.size)
    }
}
