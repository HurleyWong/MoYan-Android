package com.moyan.calligraphy.engine

import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Ceremonial calligraphy desk finite state machine:
 * DRY -> GRINDING -> DIPPING / WIPING -> LOADED -> WRITING -> RINSING -> DRY
 */
enum class InkPhase(val label: String, val hint: String) {
    DRY("干笔", "请先研墨或移至砚池蘸墨"),
    GRINDING("研墨", "顺势轻研，墨色渐浓"),
    DIPPING("蘸墨", "笔锋浸入墨池，饱蓄墨汁"),
    WIPING("点墨", "砚边轻点或轻刮逼墨，收拢余墨顺锋"),
    LOADED("蓄墨", "笔润墨饱，可落纸挥毫"),
    WRITING("落笔", "行笔提按，墨随锋转"),
    RINSING("洗笔", "水中涮动，涤净余墨")
}

/**
 * Two-compartment physical ink state held by an individual brush on the desk.
 * Separating tipInk, bellyInk, excessInk, and waterLoad naturally yields:
 * - 涨墨 (pooling bleed when excessInk > 0 before 逼墨)
 * - 浓淡渐变 (belly wicks pigment down into tip during sustained strokes)
 * - 枯笔 / 飞白 (dry bristle splitting when tipInk drops & speed rises)
 */
data class BrushInkLoad(
    val tipInk: Float = 0f,
    val bellyInk: Float = 0f,
    val excessInk: Float = 0f,
    val waterLoad: Float = 0.08f,
    val inkShade: Float = 0.85f
) {
    val totalInk: Float
        get() = (tipInk * 0.48f + bellyInk * 0.42f + excessInk * 0.10f).coerceIn(0f, 1f)

    val isDry: Boolean
        get() = tipInk < 0.035f && bellyInk < 0.035f && excessInk < 0.01f
}

/**
 * Snapshot of the entire desk studio state for UI rendering and lock-free GL reads.
 */
data class InkStudioState(
    val phase: InkPhase = InkPhase.DRY,
    val activeBrush: BrushType = BrushType.JIAN_HAO,
    val activeColor: InkColorPreset = InkColorPreset.OIL_SOOT,
    val brushLoads: Map<BrushType, BrushInkLoad> = BrushType.entries.associateWith { BrushInkLoad() },
    /** Ink concentration in the inkstone pool [0.05..1.0], built up by grinding */
    val inkstoneConcentration: Float = 0.58f,
    /** Usable ink pool liquid volume [0.0..1.0] */
    val inkstonePoolVolume: Float = 0.62f,
    /** Glossy ink film currently clinging to the inkstone rim wall after 逼墨 */
    val inkstoneRimFilm: Float = 0f,
    /** Cumulative grinding travel (used for visual inkstick rotation & haptics) */
    val grindTravelAccum: Float = 0f,
    /** Water basin turbidity [0.0 crystal clear .. 1.0 murky ink wash] */
    val waterTurbidity: Float = 0f,
    /** Timestamp of last attempt to write with a dry brush (drives gentle prompt) */
    val dryWarningEventId: Long = 0L
) {
    val currentBrushLoad: BrushInkLoad
        get() = brushLoads[activeBrush] ?: BrushInkLoad()
}

/**
 * Instantaneous ink output computed for a single brush stroke segment.
 */
data class StrokeInkOutput(
    val canMarkPaper: Boolean,
    /** Pigment optical absorbance deposited this step [0..1.5] */
    val pigmentDensity: Float,
    /** Free water deposited this step [0..1.5], drives capillary bloom & 涨墨 */
    val wetness: Float,
    /** 0 = saturated continuous edge, 1 = stark dry-brush flying-white (飞白) */
    val drySplitFactor: Float,
    /** Effective ink darkness shade [0.15..1.0] */
    val inkShade: Float
)

/**
 * Impulse returned when rinsing in the water basin to drive real-time fluid ink plumes.
 */
data class RinseFeedback(
    val releasedPigment: Float,
    val swirlStrength: Float,
    val remainingInk: Float,
    val newTurbidity: Float
)

/**
 * Impulse returned when wiping on the inkstone rim (逼墨) to drive glistening rim rivulets.
 */
data class WipeFeedback(
    val depositedRimInk: Float,
    val remainingExcess: Float
)

/**
 * Thread-safe Ink State Machine modeling the full closed-loop calligraphy ritual:
 * DRY -> GRINDING -> DIPPING -> WIPING (逼墨) -> LOADED -> WRITING -> RINSING -> DRY.
 */
class InkStateMachine(
    initialConcentration: Float = 0.58f,
    initialPoolVolume: Float = 0.62f
) {
    private val lock = Any()

    private val _state = MutableStateFlow(
        InkStudioState(
            phase = InkPhase.DRY,
            inkstoneConcentration = initialConcentration.coerceIn(0.05f, 1f),
            inkstonePoolVolume = initialPoolVolume.coerceIn(0.05f, 1f)
        )
    )
    val state: StateFlow<InkStudioState> = _state.asStateFlow()

    @Volatile
    private var fastSnapshot: InkStudioState = _state.value

    fun snapshot(): InkStudioState = fastSnapshot

    private fun commit(transform: (InkStudioState) -> InkStudioState): InkStudioState {
        synchronized(lock) {
            val next = transform(fastSnapshot)
            fastSnapshot = next
            _state.value = next
            return next
        }
    }

    fun selectBrush(brush: BrushType): InkStudioState = commit { cur ->
        val targetLoad = cur.brushLoads[brush] ?: BrushInkLoad()
        val nextPhase = if (targetLoad.isDry) InkPhase.DRY else InkPhase.LOADED
        cur.copy(activeBrush = brush, phase = nextPhase)
    }

    fun cycleNextBrush(): InkStudioState {
        val all = BrushType.entries
        val nextIdx = (all.indexOf(fastSnapshot.activeBrush) + 1) % all.size
        return selectBrush(all[nextIdx])
    }

    fun selectInkColor(preset: InkColorPreset): InkStudioState = commit { cur ->
        cur.copy(activeColor = preset)
    }

    /**
     * Step 1 (研墨): Rubbing the inkstick on the inkstone grinding slab dissolves solid
     * pigment into the pool, deepening concentration toward 1.0 and replenishing pool volume.
     */
    fun onGrindInk(distancePx: Float, pressure: Float, dtSec: Float): Float {
        if (distancePx <= 0.1f && dtSec <= 0f) return 0f
        val effectivePressure = pressure.coerceIn(0.15f, 1f)
        val grindWork = (distancePx / 420f) * (0.45f + 0.85f * effectivePressure)
        var newConc = 0f
        commit { cur ->
            // Diminishing returns approaching jet-black saturated ink (1.0)
            val headroom = (1.0f - cur.inkstoneConcentration).coerceAtLeast(0f)
            val concDelta = grindWork * (0.18f + 0.32f * headroom)
            val volDelta = grindWork * 0.09f
            newConc = (cur.inkstoneConcentration + concDelta).coerceIn(0.08f, 1f)
            val newVol = (cur.inkstonePoolVolume + volDelta).coerceIn(0.10f, 1f)
            cur.copy(
                phase = InkPhase.GRINDING,
                inkstoneConcentration = newConc,
                inkstonePoolVolume = newVol,
                grindTravelAccum = cur.grindTravelAccum + distancePx
            )
        }
        return newConc
    }

    /**
     * Adds a drop of fresh water to the inkstone slab (注水研墨): raises pool volume while
     * slightly diluting concentration so the user can grind fresh ink or paint lighter washes.
     */
    fun onAddWaterToInkstone(): InkStudioState = commit { cur ->
        cur.copy(
            inkstonePoolVolume = (cur.inkstonePoolVolume + 0.24f).coerceAtMost(1f),
            inkstoneConcentration = (cur.inkstoneConcentration * 0.78f).coerceAtLeast(0.12f)
        )
    }

    /**
     * Step 2 (蘸墨): Dipping and swirling the brush inside the ink pool fills tipInk, bellyInk,
     * waterLoad, and builds excessInk (which encourages the authentic 逼墨 rim-wiping step).
     * Calibrated to real capillary wicking: even a quick dip loads enough ink for several characters.
     */
    fun onDipBrush(distancePx: Float, pressure: Float, dtSec: Float): BrushInkLoad {
        var updatedLoad = BrushInkLoad()
        commit { cur ->
            val brush = cur.activeBrush
            val load = cur.currentBrushLoad
            val poolAvail = cur.inkstonePoolVolume
            if (poolAvail <= 0.02f) {
                updatedLoad = load
                return@commit cur
            }
            val dwellFactor = (dtSec * 2.8f + distancePx / 135f + 0.10f).coerceIn(0.10f, 0.50f)
            val pressFactor = 0.72f + 0.55f * pressure.coerceIn(0.1f, 1f)
            val absorbSpeed = (dwellFactor * pressFactor) / (0.75f + 0.25f * brush.inkCapacity)

            val nextTip = (load.tipInk + (1f - load.tipInk) * min(0.88f, absorbSpeed * 2.2f))
                .coerceIn(0f, 1f)
            val nextBelly = (load.bellyInk + (1f - load.bellyInk) * min(0.82f, absorbSpeed * 1.65f))
                .coerceIn(0f, 1f)
            // Once tip & belly are saturated, gentle surface excess accumulates (triggers 涨墨 unless wiped)
            val excessGain = if (nextTip > 0.74f) absorbSpeed * 0.65f else absorbSpeed * 0.12f
            val nextExcess = (load.excessInk + excessGain).coerceIn(0f, 1f)
            val nextWater = (load.waterLoad + (0.95f - load.waterLoad) * min(0.90f, absorbSpeed * 2.2f))
                .coerceIn(0.18f, 1f)

            // Blend brush ink shade smoothly toward current inkstone concentration
            val shadeMix = min(0.70f, absorbSpeed * 2.2f)
            val nextShade = (load.inkShade * (1f - shadeMix) + cur.inkstoneConcentration * shadeMix)
                .coerceIn(0.24f, 1f)

            updatedLoad = BrushInkLoad(
                tipInk = nextTip,
                bellyInk = nextBelly,
                excessInk = nextExcess,
                waterLoad = nextWater,
                inkShade = nextShade
            )
            // Real inkstone holds enough ink for dozens of dips
            val poolDrain = (absorbSpeed * 0.008f * brush.inkCapacity).coerceAtMost(poolAvail * 0.25f)
            val nextMap = cur.brushLoads.toMutableMap().apply { put(brush, updatedLoad) }
            cur.copy(
                phase = InkPhase.DIPPING,
                brushLoads = nextMap,
                inkstonePoolVolume = (poolAvail - poolDrain).coerceAtLeast(0.08f)
            )
        }
        return updatedLoad
    }

    /**
     * Step 3a (砚边轻点 / 掭笔点墨): Gently tapping the dipped brush anywhere around the
     * Duan inkstone perimeter or bevel lip releases a glossy droplet of excess ink and
     * gathers the bristles into a fine tapered tip without starving the ink reservoir.
     */
    fun onDabOnRim(pressure: Float): WipeFeedback {
        var feedback = WipeFeedback(0f, 0f)
        commit { cur ->
            val brush = cur.activeBrush
            val load = cur.currentBrushLoad
            if (load.isDry) {
                feedback = WipeFeedback(0f, 0f)
                return@commit cur
            }
            val pFactor = 0.65f + 0.55f * pressure.coerceIn(0.1f, 1f)
            val strippedExcess = (load.excessInk * min(0.55f, 0.42f * pFactor))
            // Keep tipInk rich (>= 0.84) while letting each rim dab leave a realistic glossy ink drop
            val strippedTip = if (load.tipInk > 0.85f) (load.tipInk - 0.85f) * 0.35f * pFactor else 0f
            val strippedWater = load.waterLoad * min(0.10f, 0.07f * pFactor)

            val updated = load.copy(
                tipInk = (load.tipInk - strippedTip).coerceIn(0f, 1f),
                excessInk = (load.excessInk - strippedExcess).coerceIn(0f, 1f),
                waterLoad = (load.waterLoad - strippedWater).coerceIn(0.32f, 1f)
            )
            // Always produce a visible glossy ink bead whenever the brush carries usable ink
            val droplet = (0.32f + strippedExcess * 1.15f + load.tipInk * 0.28f).coerceIn(0.28f, 1f)
            feedback = WipeFeedback(
                depositedRimInk = droplet,
                remainingExcess = updated.excessInk
            )
            val nextMap = cur.brushLoads.toMutableMap().apply { put(brush, updated) }
            cur.copy(
                phase = InkPhase.WIPING,
                brushLoads = nextMap,
                inkstoneRimFilm = (cur.inkstoneRimFilm + droplet * 0.65f).coerceIn(0f, 1f),
                inkstonePoolVolume = (cur.inkstonePoolVolume + strippedExcess * 0.012f).coerceAtMost(1f)
            )
        }
        return feedback
    }

    /**
     * Step 3b (逼墨): Scraping the brush against the sloped inkstone rim removes excess surface
     * ink and shapes a crisp tapered point WITHOUT emptying the internal tip/belly reservoir.
     */
    fun onWipeOnRim(distancePx: Float, pressure: Float, dtSec: Float): WipeFeedback {
        var feedback = WipeFeedback(0f, 0f)
        commit { cur ->
            val brush = cur.activeBrush
            val load = cur.currentBrushLoad
            val wipeAmount = ((distancePx / 170f) + dtSec * 0.75f) * (0.5f + 0.65f * pressure.coerceIn(0.1f, 1f))
            val strippedExcess = (load.excessInk * min(0.95f, wipeAmount * 2.6f))
            // Keep tipInk rich (>= 0.88) so wiping never starves the brush
            val strippedTip = if (load.tipInk > 0.90f) (load.tipInk - 0.90f) * min(0.45f, wipeAmount) else 0f
            val strippedWater = load.waterLoad * min(0.16f, wipeAmount * 0.22f)

            val updated = load.copy(
                tipInk = (load.tipInk - strippedTip).coerceIn(0f, 1f),
                excessInk = (load.excessInk - strippedExcess).coerceIn(0f, 1f),
                waterLoad = (load.waterLoad - strippedWater).coerceIn(0.32f, 1f)
            )
            val depositedRim = (strippedExcess * 0.95f + strippedTip * 0.6f).coerceIn(0f, 1f)
            feedback = WipeFeedback(
                depositedRimInk = depositedRim,
                remainingExcess = updated.excessInk
            )
            val nextMap = cur.brushLoads.toMutableMap().apply { put(brush, updated) }
            cur.copy(
                phase = InkPhase.WIPING,
                brushLoads = nextMap,
                inkstoneRimFilm = (cur.inkstoneRimFilm + depositedRim * 0.85f).coerceIn(0f, 1f),
                inkstonePoolVolume = (cur.inkstonePoolVolume + depositedRim * 0.015f).coerceAtMost(1f)
            )
        }
        return feedback
    }

    /**
     * Called each animation frame to decay rim ink film as gravity rivulets drain back into pool.
     */
    fun tickStudioFluid(dtSec: Float) {
        val cur = fastSnapshot
        if (cur.inkstoneRimFilm <= 0.001f) return
        commit { s ->
            val drain = s.inkstoneRimFilm * min(1f, dtSec * 0.36f)
            s.copy(
                inkstoneRimFilm = (s.inkstoneRimFilm - drain).coerceAtLeast(0f),
                inkstonePoolVolume = (s.inkstonePoolVolume + drain * 0.008f).coerceAtMost(1f)
            )
        }
    }

    /**
     * Settle phase after releasing stylus from inkstone / basin / paper.
     */
    fun onInteractionEnd(): InkStudioState = commit { cur ->
        val load = cur.currentBrushLoad
        val settledPhase = if (load.isDry) InkPhase.DRY else InkPhase.LOADED
        cur.copy(phase = settledPhase)
    }

    /**
     * Step 4 (落笔书写): Evaluates pigment & water deposited per stroke step and consumes ink
     * from tip -> belly via capillary wicking.
     */
    fun onStrokeStep(
        distancePx: Float,
        strokeWidthPx: Float,
        pressure: Float,
        speedPxPerSec: Float,
        paper: PaperType,
        overrideLoad: BrushInkLoad? = null
    ): StrokeInkOutput {
        var result = StrokeInkOutput(false, 0f, 0f, 1f, 0f)
        commit { cur ->
            val brush = cur.activeBrush
            val load = overrideLoad ?: cur.currentBrushLoad

            if (load.isDry) {
                val warnId = if (cur.phase != InkPhase.WRITING) {
                    System.nanoTime()
                } else {
                    cur.dryWarningEventId
                }
                result = StrokeInkOutput(
                    canMarkPaper = false,
                    pigmentDensity = 0f,
                    wetness = 0f,
                    drySplitFactor = 1f,
                    inkShade = load.inkShade
                )
                return@commit cur.copy(phase = InkPhase.DRY, dryWarningEventId = warnId)
            }

            // Realistic calligraphy ink budget calibrated for refined fine-tip brush radii:
            // One full dip writes ~2.5-3.5 Chinese characters (~13-18 strokes on raw Xuan,
            // ~3.5-5 characters on semi/sized Xuan), progressing naturally from lush wet ink
            // -> balanced dark -> expressive dry-brush 飞白 -> DRY.
            val effectiveWidthPx = 10f + max(2f, strokeWidthPx) * 0.85f
            val sweptAreaNorm = (distancePx * effectiveWidthPx) / (52_000f * brush.inkCapacity)
            val consumption = sweptAreaNorm * paper.absorbency * (0.68f + 0.48f * pressure)

            // Speed reduces transfer time per millimeter -> encourages crisp 飞白 when ink gets low
            val speedNorm = (speedPxPerSec / 2100f).coerceIn(0f, 1.5f)
            val excessBoost = load.excessInk * 0.52f
            val baseTransfer = (load.tipInk * 0.84f + load.bellyInk * 0.28f + excessBoost).coerceIn(0f, 1.35f)
            val speedAttenuation = exp(-speedNorm * (0.28f + (1f - load.tipInk) * 0.62f))
            val pigmentDensity = (baseTransfer * load.inkShade * speedAttenuation).coerceIn(0.06f, 1.45f)

            // Wetness drives GPU capillary bleed & coffee-ring edge darkening (涨墨)
            val wetness = ((load.waterLoad * 0.72f + load.excessInk * 0.68f) *
                (0.55f + 0.55f * pressure) * (1f - 0.25f * min(1f, speedNorm)))
                .coerceIn(0.02f, 1.35f)

            // Flying-white (飞白) stays subtle while well-inked, then blooms naturally once tipInk < 0.55
            val lowInkDrive = ((0.58f - (load.tipInk + load.excessInk * 0.6f)) / 0.58f).coerceIn(0f, 1f)
            val fastSweepBonus = if (load.tipInk < 0.72f) speedNorm * (0.14f + 0.52f * lowInkDrive) else speedNorm * 0.05f
            val drySplitFactor = (
                lowInkDrive * 0.76f +
                    fastSweepBonus +
                    (1f - load.waterLoad) * 0.20f
                ).coerceIn(0f, 1f)

            // Mass-conserving drain: excess ink first, then tipInk, while belly wicks 1:1 into tip
            val excessUsed = min(load.excessInk, consumption * 1.85f)
            val remainder = (consumption - excessUsed * 0.50f).coerceAtLeast(0f)
            val tipAfterDrain = (load.tipInk - remainder * 0.90f).coerceAtLeast(0f)
            val capillaryWick = min(
                load.bellyInk,
                max(0f, (load.bellyInk - tipAfterDrain)) * (0.20f + 0.22f * load.waterLoad) *
                    min(1f, distancePx / 24f + 0.12f)
            )
            val nextTip = (tipAfterDrain + capillaryWick).coerceIn(0f, 1f)
            val nextBelly = (load.bellyInk - capillaryWick - remainder * 0.12f).coerceIn(0f, 1f)
            val nextWater = (load.waterLoad - remainder * 0.45f - excessUsed * 0.25f).coerceIn(0.08f, 1f)

            val updatedLoad = load.copy(
                tipInk = nextTip,
                bellyInk = nextBelly,
                excessInk = (load.excessInk - excessUsed).coerceIn(0f, 1f),
                waterLoad = nextWater
            )

            result = StrokeInkOutput(
                canMarkPaper = true,
                pigmentDensity = pigmentDensity,
                wetness = wetness,
                drySplitFactor = drySplitFactor,
                inkShade = load.inkShade
            )

            if (overrideLoad != null) {
                return@commit cur
            }
            val nextMap = cur.brushLoads.toMutableMap().apply { put(brush, updatedLoad) }
            cur.copy(
                phase = if (updatedLoad.isDry) InkPhase.DRY else InkPhase.WRITING,
                brushLoads = nextMap
            )
        }
        return result
    }

    /**
     * Step 5 (洗笔): Swirling the brush in the celadon water basin washes pigment from both
     * tip and belly proportionally to swirl speed, releasing smoky ink plumes into the basin
     * and progressively raising water turbidity.
     */
    fun onRinseBrush(
        distancePx: Float,
        speedPxPerSec: Float,
        pressure: Float,
        dtSec: Float
    ): RinseFeedback {
        var feedback = RinseFeedback(0f, 0f, 0f, fastSnapshot.waterTurbidity)
        commit { cur ->
            val brush = cur.activeBrush
            val load = cur.currentBrushLoad
            val speedNorm = (speedPxPerSec / 900f).coerceIn(0.08f, 2.2f)
            val washPower = ((distancePx / 170f) + dtSec * 0.55f) *
                (0.45f + speedNorm * 0.95f) *
                (0.65f + 0.55f * pressure.coerceIn(0.1f, 1f))
            // Murkier water rinses slightly less thoroughly until changed
            val cleanWaterEfficiency = (1f - cur.waterTurbidity * 0.42f).coerceAtLeast(0.45f)
            val decay = min(0.92f, washPower * cleanWaterEfficiency)

            val prevTotal = load.totalInk
            val nextExcess = (load.excessInk * (1f - min(0.98f, decay * 2.5f))).coerceAtLeast(0f)
            val nextTip = (load.tipInk * (1f - min(0.95f, decay * 1.45f))).coerceAtLeast(0f)
            val nextBelly = (load.bellyInk * (1f - min(0.90f, decay * 1.15f))).coerceAtLeast(0f)
            // Residual turbidity can softly tint clean bristles if water is very murky
            val minResidual = cur.waterTurbidity * 0.025f
            val finalTip = if (nextTip < 0.015f) 0f else nextTip
            val finalBelly = if (nextBelly < 0.015f) 0f else nextBelly

            val updated = load.copy(
                tipInk = max(finalTip, minResidual).let { if (it < 0.018f) 0f else it },
                bellyInk = max(finalBelly, minResidual).let { if (it < 0.018f) 0f else it },
                excessInk = if (nextExcess < 0.01f) 0f else nextExcess,
                waterLoad = (load.waterLoad + (0.96f - load.waterLoad) * min(0.8f, washPower * 1.5f))
                    .coerceIn(0.2f, 1f),
                inkShade = (load.inkShade * (1f - decay * 0.45f)).coerceAtLeast(0.22f)
            )
            val released = (prevTotal - updated.totalInk).coerceAtLeast(0f)
            val turbidityGain = released * 0.24f * brush.inkCapacity
            val nextTurbidity = (cur.waterTurbidity + turbidityGain).coerceIn(0f, 0.94f)

            feedback = RinseFeedback(
                releasedPigment = released,
                swirlStrength = speedNorm,
                remainingInk = updated.totalInk,
                newTurbidity = nextTurbidity
            )

            val nextMap = cur.brushLoads.toMutableMap().apply { put(brush, updated) }
            cur.copy(
                phase = InkPhase.RINSING,
                brushLoads = nextMap,
                waterTurbidity = nextTurbidity
            )
        }
        return feedback
    }

    /**
     * Replaces murky basin water with fresh crystal-clear water (换清水).
     */
    fun refreshBasinWater(): InkStudioState = commit { cur ->
        cur.copy(waterTurbidity = 0f)
    }

    /**
     * Restores a specific brush's ink snapshot (used for deterministic stroke replay).
     */
    fun setBrushLoadForReplay(brush: BrushType, load: BrushInkLoad, color: InkColorPreset) {
        commit { cur ->
            val nextMap = cur.brushLoads.toMutableMap().apply { put(brush, load) }
            cur.copy(
                activeBrush = brush,
                activeColor = color,
                brushLoads = nextMap,
                phase = if (load.isDry) InkPhase.DRY else InkPhase.LOADED
            )
        }
    }
}
