package com.moyan.calligraphy

import com.moyan.calligraphy.data.UpdateMirrorRoute
import com.moyan.calligraphy.data.VersionComparator
import com.moyan.calligraphy.engine.BrushMeshBuilder
import com.moyan.calligraphy.engine.InkPhase
import com.moyan.calligraphy.engine.InkStateMachine
import com.moyan.calligraphy.engine.StrokeReplayController
import com.moyan.calligraphy.engine.StylusInputSampler
import com.moyan.calligraphy.engine.StylusSample
import com.moyan.calligraphy.model.ArtworkDocument
import com.moyan.calligraphy.model.BrushTipPreset
import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.CalligraphyFontStyle
import com.moyan.calligraphy.model.CopybookCategory
import com.moyan.calligraphy.model.CopybookLibrary
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.PaperFormat
import com.moyan.calligraphy.model.PaperType
import com.moyan.calligraphy.render.PaperViewportMath
import com.moyan.calligraphy.ui.DeskFormFactor
import com.moyan.calligraphy.ui.DevicePostureClassifier
import com.moyan.calligraphy.ui.FoldPostureInfo
import com.moyan.calligraphy.ui.components.MarkdownBlock
import com.moyan.calligraphy.ui.components.SimpleMarkdownParser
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

        // 4. RIM DAB (轻点点墨) & WIPING (逼墨) remove excess ink and coat rim film
        val dab = fsm.onDabOnRim(pressure = 0.65f)
        assertEquals(InkPhase.WIPING, fsm.snapshot().phase)
        assertTrue(dab.depositedRimInk >= 0.28f)
        assertTrue(fsm.snapshot().currentBrushLoad.excessInk < afterDip.excessInk)
        assertTrue(fsm.snapshot().inkstoneRimFilm > 0.15f)

        val beforeWipeExcess = fsm.snapshot().currentBrushLoad.excessInk
        val wipe = fsm.onWipeOnRim(distancePx = 120f, pressure = 0.7f, dtSec = 0.06f)
        assertEquals(InkPhase.WIPING, fsm.snapshot().phase)
        assertTrue(wipe.depositedRimInk > 0.02f)
        assertTrue(fsm.snapshot().currentBrushLoad.excessInk < beforeWipeExcess)

        // Release settles to LOADED
        fsm.onInteractionEnd()
        assertEquals(InkPhase.LOADED, fsm.snapshot().phase)

        // 5. WRITING: realistic calligraphy longevity with balanced brush widths —
        // 1 full dip writes ~2-3.5 characters (~12-18 strokes on raw Xuan) before running dry
        val initialStroke = fsm.onStrokeStep(30f, 24f, 0.7f, 220f, PaperType.RAW_XUAN)
        assertTrue(initialStroke.canMarkPaper)
        assertEquals(InkPhase.WRITING, fsm.snapshot().phase)
        assertTrue(initialStroke.pigmentDensity > 0.35f)

        // Simulate 10 normal 180px strokes (~1,800px = ~2 full grid characters): MUST still have ink!
        repeat(10) {
            val midOut = fsm.onStrokeStep(180f, 30f, 0.58f, 450f, PaperType.RAW_XUAN)
            assertTrue("Brush should NOT run out of ink after only 1-2 characters", midOut.canMarkPaper)
        }
        assertFalse("Brush should remain loaded after ~2 characters", fsm.snapshot().currentBrushLoad.isDry)

        // Continuing another ~14 strokes MUST naturally build 飞白 and genuinely run dry
        var lastOut = initialStroke
        var ranDryStep = -1
        for (i in 1..20) {
            val step = fsm.onStrokeStep(180f, 32f, 0.68f, 1400f, PaperType.RAW_XUAN)
            if (step.canMarkPaper) {
                lastOut = step
            } else if (ranDryStep == -1) {
                ranDryStep = i
            }
        }
        assertTrue(
            "Depleting strokes should increase dry-brush flying-white split",
            lastOut.drySplitFactor > initialStroke.drySplitFactor
        )
        assertTrue(
            "One dip should realistically run dry within ~3-4 characters instead of lasting forever",
            ranDryStep in 1..18 && fsm.snapshot().currentBrushLoad.isDry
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

        // User-selectable brush tip scale monotonically scales radius across presets
        val rFine = builder.computeRadius(0.55f, 300f, BrushType.JIAN_HAO, BrushTipPreset.ULTRA_FINE.scale)
        val rMid = builder.computeRadius(0.55f, 300f, BrushType.JIAN_HAO, BrushTipPreset.BALANCED.scale)
        val rBold = builder.computeRadius(0.55f, 300f, BrushType.JIAN_HAO, BrushTipPreset.BOLD.scale)
        assertTrue("Fine preset should be noticeably slimmer than balanced", rFine < rMid * 0.80f)
        assertTrue("Bold preset should be noticeably fuller than balanced", rBold > rMid * 1.35f)
        assertEquals("适中", BrushTipPreset.nearestLabel(1.00f))
        assertEquals("极细", BrushTipPreset.nearestLabel(0.65f))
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
            .mapIndexed { idx, s -> if (idx == 0) s.copy(tipScale = 1.35f) else s }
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
        assertEquals(1.35f, restored.strokes.first().tipScale, 0.01f)
        assertEquals(1.0f, restored.strokes.last().tipScale, 0.01f)
    }

    @Test
    fun devicePostureClassifier_adaptsPhoneFindN5AndTabletAccurately() {
        // 1. Standard bar phone / OPPO Find N5 folded cover screen (~390x880dp)
        val phonePortrait = DevicePostureClassifier.classify(widthDp = 390, heightDp = 880)
        assertEquals(DeskFormFactor.PHONE_PORTRAIT, phonePortrait.formFactor)
        assertEquals(PaperFormat.PORTRAIT_5_7, phonePortrait.recommendedPaperFormat)
        assertTrue(phonePortrait.usesBottomDock)

        // 2. Standard phone rotated to landscape (~880x390dp)
        val phoneLand = DevicePostureClassifier.classify(widthDp = 880, heightDp = 390)
        assertEquals(DeskFormFactor.PHONE_LANDSCAPE, phoneLand.formFactor)
        assertEquals(PaperFormat.LANDSCAPE_7_5, phoneLand.recommendedPaperFormat)

        // 3. OPPO Find N5 unfolded inner screen FLAT (~750x825dp near-square)
        val findN5Unfolded = DevicePostureClassifier.classify(
            widthDp = 750,
            heightDp = 825,
            posture = FoldPostureInfo(hasFoldingFeature = true, isHalfOpened = false)
        )
        assertEquals(DeskFormFactor.FOLDABLE_UNFOLDED, findN5Unfolded.formFactor)
        assertEquals(PaperFormat.SQUARE_DOUFANG, findN5Unfolded.recommendedPaperFormat)

        // 4. OPPO Find N5 half-opened Tabletop posture (horizontal hinge)
        val findN5Tabletop = DevicePostureClassifier.classify(
            widthDp = 825,
            heightDp = 750,
            posture = FoldPostureInfo(hasFoldingFeature = true, isHalfOpened = true, isHorizontalHinge = true)
        )
        assertEquals(DeskFormFactor.FOLDABLE_TABLETOP, findN5Tabletop.formFactor)
        assertTrue(findN5Tabletop.usesBottomDock)

        // 5. OPPO Find N5 half-opened Book posture (vertical hinge)
        val findN5Book = DevicePostureClassifier.classify(
            widthDp = 750,
            heightDp = 825,
            posture = FoldPostureInfo(hasFoldingFeature = true, isHalfOpened = true, isHorizontalHinge = false)
        )
        assertEquals(DeskFormFactor.FOLDABLE_BOOK, findN5Book.formFactor)

        // 6. OPPO Pad 2 wide landscape tablet (~1050x750dp)
        val pad2 = DevicePostureClassifier.classify(widthDp = 1050, heightDp = 750)
        assertEquals(DeskFormFactor.TABLET_WIDE, pad2.formFactor)
        assertEquals(PaperFormat.LANDSCAPE_7_5, pad2.recommendedPaperFormat)

        // 7. Regression guard: stale FoldingFeature on narrow folded cover screen MUST stay PHONE_PORTRAIT
        val staleCoverFold = DevicePostureClassifier.classify(
            widthDp = 390,
            heightDp = 880,
            posture = FoldPostureInfo(hasFoldingFeature = true, isHalfOpened = true, isHorizontalHinge = true)
        )
        assertEquals(DeskFormFactor.PHONE_PORTRAIT, staleCoverFold.formFactor)
        assertFalse(staleCoverFold.posture.hasFoldingFeature)
    }

    @Test
    fun paperViewportMath_preservesIsotropicAspectAcrossNarrowPhoneAndSquareFoldable() {
        // Center of view always maps cleanly to center of paper regardless of screen shape
        val (cx1, cy1) = PaperViewportMath.viewToCanvas(
            viewX = 540f, viewY = 1000f,
            viewWidth = 1080, viewHeight = 2000,
            canvasWidth = 1400, canvasHeight = 1960,
            zoom = 1f, panX = 0f, panY = 0f
        )
        assertEquals(700f, cx1, 0.5f)
        assertEquals(980f, cy1, 0.5f)

        // Moving 100px horizontally vs 100px vertically in view space must map to IDENTICAL
        // canvas pixel delta (zero stretching even when a 7:5 paper is shown on a 1:1 foldable!)
        val (x0, y0) = PaperViewportMath.viewToCanvas(
            viewX = 500f, viewY = 500f,
            viewWidth = 1000, viewHeight = 1000,
            canvasWidth = 1960, canvasHeight = 1400,
            zoom = 1f, panX = 0f, panY = 0f
        )
        val (x1, _) = PaperViewportMath.viewToCanvas(
            viewX = 600f, viewY = 500f,
            viewWidth = 1000, viewHeight = 1000,
            canvasWidth = 1960, canvasHeight = 1400,
            zoom = 1f, panX = 0f, panY = 0f
        )
        val (_, y1) = PaperViewportMath.viewToCanvas(
            viewX = 500f, viewY = 600f,
            viewWidth = 1000, viewHeight = 1000,
            canvasWidth = 1960, canvasHeight = 1400,
            zoom = 1f, panX = 0f, panY = 0f
        )
        assertEquals(x1 - x0, y1 - y0, 0.5f)
    }

    @Test
    fun versionComparator_andMirrorRoutes_handleTagsAndUrlsCorrectly() {
        assertTrue(VersionComparator.isNewer("v0.2.0", "0.1.0"))
        assertTrue(VersionComparator.isNewer("0.2.1", "0.2.0"))
        assertTrue(VersionComparator.isNewer("v1.0.0", "0.9.9"))
        assertFalse(VersionComparator.isNewer("v0.2.0", "0.2.0"))
        assertFalse(VersionComparator.isNewer("v0.1.9", "0.2.0"))

        val rawUrl = "https://github.com/HurleyWong/MoYan-Android/releases/download/v0.2.0/MoYan-Android-0.2.0.apk"
        assertEquals(rawUrl, UpdateMirrorRoute.DIRECT.rewriteUrl(rawUrl))
        val mirrored = UpdateMirrorRoute.GH_PROXY_COM.rewriteUrl(rawUrl)
        assertEquals("https://gh-proxy.com/$rawUrl", mirrored)
        // Must not double-prefix if already rewritten
        assertEquals(mirrored, UpdateMirrorRoute.GH_PROXY_COM.rewriteUrl(mirrored))
    }

    @Test
    fun copybookLibrary_containsFamousStelesAndPoetryWithValidLayouts() {
        assertTrue(CopybookLibrary.allTemplates.size >= 9)
        assertTrue(CopybookLibrary.allTemplates.any { it.category == CopybookCategory.STELE })
        assertTrue(CopybookLibrary.allTemplates.any { it.category == CopybookCategory.POETRY })
        CopybookLibrary.allTemplates.forEach { t ->
            assertTrue("Template ${t.id} must contain text lines", t.lines.isNotEmpty())
            assertTrue("Template ${t.id} must have bundled brush font asset path", t.defaultFontStyle.assetPath.endsWith(".ttf"))
            assertEquals(t, CopybookLibrary.findById(t.id))
        }
        // Ensure all 3 genuine brush calligraphy fonts are mapped cleanly
        assertEquals(3, CalligraphyFontStyle.entries.size)
    }

    @Test
    fun simpleMarkdownParser_parsesReleaseNotesCleanly() {
        val md = """
            ## 墨研 MoYan v0.3.2
            ### 更新内容
            1. **渲染一致**：修复落笔与提笔后的字迹差异。
               - 使用 `fixedInkFbo` 锁定清晰笔锋
            - 查看 [GitHub 发布页](https://github.com/HurleyWong/MoYan-Android)
            ---
            > 提示：支持应用内镜像覆盖升级
        """.trimIndent()

        val blocks = SimpleMarkdownParser.parseBlocks(md)
        assertEquals(7, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading && (blocks[0] as MarkdownBlock.Heading).level == 2)
        assertTrue(blocks[1] is MarkdownBlock.Heading && (blocks[1] as MarkdownBlock.Heading).level == 3)
        assertTrue(blocks[2] is MarkdownBlock.OrderedItem)
        assertTrue(blocks[3] is MarkdownBlock.BulletItem && (blocks[3] as MarkdownBlock.BulletItem).indentLevel == 1)
        assertTrue(blocks[4] is MarkdownBlock.BulletItem)
        assertTrue(blocks[5] is MarkdownBlock.Divider)
        assertTrue(blocks[6] is MarkdownBlock.Quote)

        assertEquals(
            "渲染一致：修复落笔与提笔后的字迹差异。",
            SimpleMarkdownParser.stripInlineSyntax((blocks[2] as MarkdownBlock.OrderedItem).text)
        )
        assertEquals(
            "使用 fixedInkFbo 锁定清晰笔锋",
            SimpleMarkdownParser.stripInlineSyntax((blocks[3] as MarkdownBlock.BulletItem).text)
        )
        assertEquals(
            "查看 GitHub 发布页",
            SimpleMarkdownParser.stripInlineSyntax((blocks[4] as MarkdownBlock.BulletItem).text)
        )
    }
}
