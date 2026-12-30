package com.moyan.calligraphy.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Four traditional Chinese calligraphy brushes with distinct hair elasticity,
 * bristle length, stroke width envelope, and ink reservoir capacity.
 */
enum class BrushType(
    val displayName: String,
    val subtitle: String,
    val hairType: String,
    val minRadiusPx: Float,
    val maxRadiusPx: Float,
    /** 0 = very soft goat hair (high lag/bleed), 1 = stiff springy weasel hair */
    val stiffness: Float,
    /** Virtual bristle drag length at full press in canvas pixels */
    val bristleLengthPx: Float,
    /** Relative ink capacity multiplier (higher = longer continuous writing) */
    val inkCapacity: Float,
    /** Number of virtual hair strands contributing to flying-white (飞白) splitting */
    val strandDensity: Float,
    val shaftColorHex: Long,
    val ferruleColorHex: Long
) {
    LANG_HAO(
        displayName = "狼毫",
        subtitle = "小楷 · 劲健",
        hairType = "黄鼠狼尾毛",
        minRadiusPx = 1.0f,
        maxRadiusPx = 15.5f,
        stiffness = 0.87f,
        bristleLengthPx = 14f,
        inkCapacity = 0.72f,
        strandDensity = 14f,
        shaftColorHex = 0xFF6B4C35,
        ferruleColorHex = 0xFF2B2520
    ),
    JIAN_HAO(
        displayName = "兼毫",
        subtitle = "中楷 · 刚柔",
        hairType = "紫毫羊毫兼配",
        minRadiusPx = 1.5f,
        maxRadiusPx = 27.5f,
        stiffness = 0.66f,
        bristleLengthPx = 22f,
        inkCapacity = 1.05f,
        strandDensity = 18f,
        shaftColorHex = 0xFF8C6442,
        ferruleColorHex = 0xFF3A312A
    ),
    YANG_HAO(
        displayName = "羊毫",
        subtitle = "大楷 · 丰润",
        hairType = "山羊细光锋",
        minRadiusPx = 2.2f,
        maxRadiusPx = 44f,
        stiffness = 0.39f,
        bristleLengthPx = 32f,
        inkCapacity = 1.48f,
        strandDensity = 24f,
        shaftColorHex = 0xFFA4805A,
        ferruleColorHex = 0xFF4B3D32
    ),
    DOU_BI(
        displayName = "斗笔",
        subtitle = "行草 · 豪放",
        hairType = "长锋大兼毫",
        minRadiusPx = 3.4f,
        maxRadiusPx = 68f,
        stiffness = 0.33f,
        bristleLengthPx = 44f,
        inkCapacity = 1.95f,
        strandDensity = 32f,
        shaftColorHex = 0xFF4E3524,
        ferruleColorHex = 0xFF1F1A17
    )
}

/**
 * Quick presets for user-selectable brush tip thickness scaling (笔锋粗细档位).
 */
enum class BrushTipPreset(val displayName: String, val scale: Float) {
    ULTRA_FINE("极细", 0.65f),
    FINE("偏细", 0.85f),
    BALANCED("适中", 1.00f),
    FULL("偏粗", 1.30f),
    BOLD("雄浑", 1.60f);

    companion object {
        const val MIN_SCALE = 0.55f
        const val MAX_SCALE = 1.85f

        fun nearestLabel(scale: Float): String {
            val match = entries.minByOrNull { kotlin.math.abs(it.scale - scale) }
            return if (match != null && kotlin.math.abs(match.scale - scale) < 0.06f) {
                match.displayName
            } else {
                "${(scale * 100).toInt()}%"
            }
        }
    }
}

/**
 * Five authentic Chinese calligraphy papers with distinct capillary bleed,
 * evaporation speed, fiber anisotropy, and base optical tint.
 */
enum class PaperType(
    val displayName: String,
    val description: String,
    /** Rate at which mobile ink diffuses through paper fibers */
    val bleedStrength: Float,
    /** Rate at which wet water evaporates & pigment fixes */
    val evaporationRate: Float,
    /** How fast strokes drain ink from the brush */
    val absorbency: Float,
    /** Surface fiber grain height influencing flying-white texture */
    val fiberRoughness: Float,
    val baseColorRgb: FloatArray,
    val hasGoldFlecks: Boolean = false
) {
    RAW_XUAN(
        displayName = "生宣",
        description = "洇墨丰润，涨墨层次丰富",
        bleedStrength = 0.88f,
        evaporationRate = 0.24f,
        absorbency = 1.25f,
        fiberRoughness = 0.78f,
        baseColorRgb = floatArrayOf(0.955f, 0.933f, 0.886f)
    ),
    SEMI_XUAN(
        displayName = "半熟宣",
        description = "微洇含蓄，行楷皆宜",
        bleedStrength = 0.45f,
        evaporationRate = 0.42f,
        absorbency = 0.95f,
        fiberRoughness = 0.56f,
        baseColorRgb = floatArrayOf(0.962f, 0.945f, 0.902f)
    ),
    SIZED_XUAN(
        displayName = "熟宣",
        description = "不洇不滞，工整清丽",
        bleedStrength = 0.08f,
        evaporationRate = 0.76f,
        absorbency = 0.68f,
        fiberRoughness = 0.26f,
        baseColorRgb = floatArrayOf(0.970f, 0.958f, 0.925f)
    ),
    MAOBIAN(
        displayName = "毛边纸",
        description = "竹浆微黄，枯笔飞白明显",
        bleedStrength = 0.56f,
        evaporationRate = 0.46f,
        absorbency = 1.08f,
        fiberRoughness = 0.86f,
        baseColorRgb = floatArrayOf(0.925f, 0.882f, 0.752f)
    ),
    GOLD_RED_XUAN(
        displayName = "洒金红宣",
        description = "万年红洒金，春联吉庆",
        bleedStrength = 0.32f,
        evaporationRate = 0.52f,
        absorbency = 0.88f,
        fiberRoughness = 0.48f,
        baseColorRgb = floatArrayOf(0.715f, 0.165f, 0.138f),
        hasGoldFlecks = true
    )
}

enum class GridStyle(val displayName: String, val shaderCode: Int) {
    NONE("无格", 0),
    TIAN_ZI("田字格", 1),
    MI_ZI("米字格", 2),
    JIU_GONG("九宫格", 3),
    SQUARE("方格", 4)
}

/**
 * Paper sheet aspect format presets tailored to different devices:
 * - LANDSCAPE_7_5: OPPO Pad 2 / wide tablets (1960x1400, 6x4 grid)
 * - SQUARE_DOUFANG: OPPO Find N5 unfolded inner screen (1680x1680, 4x4 grid)
 * - PORTRAIT_5_7: Regular phones & Find N5 folded cover screen (1400x1960, 4x6 grid)
 */
enum class PaperFormat(
    val displayName: String,
    val subtitle: String,
    val widthPx: Int,
    val heightPx: Int,
    val defaultGridCols: Int,
    val defaultGridRows: Int
) {
    LANDSCAPE_7_5("横幅 7:5", "平板横屏 / 书案横卷", 1960, 1400, 6, 4),
    SQUARE_DOUFANG("斗方 1:1", "折叠展开 / 方形中堂", 1680, 1680, 4, 4),
    PORTRAIT_5_7("竖幅 5:7", "手机竖屏 / 经典条幅", 1400, 1960, 4, 6);

    val aspectRatio: Float
        get() = widthPx.toFloat() / heightPx.toFloat()
}

enum class AppThemeMode(val displayName: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

enum class DeskMaterial(
    val displayName: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val grainAlpha: Float,
    val followsTheme: Boolean = false
) {
    OPENUI_STUDIO("素简案面", 0xFFF5F5F5, 0xFFF5F5F5, 0.0f, followsTheme = true),
    WALNUT("胡桃木", 0xFF2D2118, 0xFF1F1610, 0.14f),
    EBONY("乌木案", 0xFF1B1A19, 0xFF121110, 0.10f),
    SLATE("端石青", 0xFF23282B, 0xFF171B1E, 0.12f),
    LINEN("素麻布", 0xFF3E3830, 0xFF312C25, 0.16f)
}

enum class InkColorPreset(
    val displayName: String,
    /** Beer-Lambert absorption spectrum (RGB absorbance weights) */
    val absorptionRgb: FloatArray,
    val previewHex: Long
) {
    OIL_SOOT(
        displayName = "油烟墨",
        absorptionRgb = floatArrayOf(1.00f, 0.99f, 0.96f),
        previewHex = 0xFF121214
    ),
    PINE_SOOT(
        displayName = "松烟墨",
        absorptionRgb = floatArrayOf(0.95f, 0.97f, 1.04f),
        previewHex = 0xFF1C2026
    ),
    TEA_INK(
        displayName = "茶墨",
        absorptionRgb = floatArrayOf(0.86f, 0.96f, 1.12f),
        previewHex = 0xFF2B231B
    ),
    CINNABAR(
        displayName = "朱砂",
        absorptionRgb = floatArrayOf(0.18f, 1.15f, 1.25f),
        previewHex = 0xFFB82B20
    )
}

/**
 * Single normalized stylus/finger sample saved inside a stroke for exact replay.
 */
data class RecordedSample(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val tilt: Float,
    val orientation: Float,
    val dtMs: Int
)

/**
 * Complete serialized stroke including brush & initial ink conditions so playback
 * reproduces authentic bleeding, ink depletion, and flying-white transitions.
 */
data class StrokeRecord(
    val id: Long,
    val brushType: BrushType,
    val inkColor: InkColorPreset,
    val initialTipInk: Float,
    val initialBellyInk: Float,
    val initialExcessInk: Float,
    val initialWaterLoad: Float,
    val initialInkShade: Float,
    val samples: List<RecordedSample>,
    val tipScale: Float = 1.0f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("brush", brushType.name)
        put("color", inkColor.name)
        put("tipInk", initialTipInk.toDouble())
        put("bellyInk", initialBellyInk.toDouble())
        put("excessInk", initialExcessInk.toDouble())
        put("waterLoad", initialWaterLoad.toDouble())
        put("inkShade", initialInkShade.toDouble())
        put("tipScale", (tipScale * 100f).toInt() / 100.0)
        val arr = JSONArray()
        for (s in samples) {
            arr.put(JSONArray().apply {
                put((s.x * 100f).toInt() / 100.0)
                put((s.y * 100f).toInt() / 100.0)
                put((s.pressure * 1000f).toInt() / 1000.0)
                put((s.tilt * 1000f).toInt() / 1000.0)
                put((s.orientation * 1000f).toInt() / 1000.0)
                put(s.dtMs)
            })
        }
        put("samples", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject): StrokeRecord {
            val arr = obj.getJSONArray("samples")
            val list = ArrayList<RecordedSample>(arr.length())
            for (i in 0 until arr.length()) {
                val p = arr.getJSONArray(i)
                list.add(
                    RecordedSample(
                        x = p.getDouble(0).toFloat(),
                        y = p.getDouble(1).toFloat(),
                        pressure = p.getDouble(2).toFloat(),
                        tilt = p.getDouble(3).toFloat(),
                        orientation = p.getDouble(4).toFloat(),
                        dtMs = p.getInt(5)
                    )
                )
            }
            return StrokeRecord(
                id = obj.optLong("id", System.nanoTime()),
                brushType = runCatching { BrushType.valueOf(obj.getString("brush")) }
                    .getOrDefault(BrushType.JIAN_HAO),
                inkColor = runCatching { InkColorPreset.valueOf(obj.getString("color")) }
                    .getOrDefault(InkColorPreset.OIL_SOOT),
                initialTipInk = obj.optDouble("tipInk", 0.8).toFloat(),
                initialBellyInk = obj.optDouble("bellyInk", 0.8).toFloat(),
                initialExcessInk = obj.optDouble("excessInk", 0.1).toFloat(),
                initialWaterLoad = obj.optDouble("waterLoad", 0.7).toFloat(),
                initialInkShade = obj.optDouble("inkShade", 0.9).toFloat(),
                samples = list,
                tipScale = obj.optDouble("tipScale", 1.0).toFloat()
                    .coerceIn(BrushTipPreset.MIN_SCALE, BrushTipPreset.MAX_SCALE)
            )
        }
    }
}

/**
 * Full artwork document persisted as `.moyan.json` for stroke-level replay & archive.
 */
data class ArtworkDocument(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val paperType: PaperType,
    val gridStyle: GridStyle,
    val gridColumns: Int,
    val gridRows: Int,
    val strokes: List<StrokeRecord>
) {
    fun toJsonString(): String = JSONObject().apply {
        put("version", 1)
        put("app", "MoYan")
        put("id", id)
        put("title", title)
        put("createdAtMs", createdAtMs)
        put("updatedAtMs", updatedAtMs)
        put("canvasWidth", canvasWidth)
        put("canvasHeight", canvasHeight)
        put("paperType", paperType.name)
        put("gridStyle", gridStyle.name)
        put("gridColumns", gridColumns)
        put("gridRows", gridRows)
        val strokeArr = JSONArray()
        for (s in strokes) {
            strokeArr.put(s.toJson())
        }
        put("strokes", strokeArr)
    }.toString()

    companion object {
        fun fromJsonString(raw: String): ArtworkDocument {
            val obj = JSONObject(raw)
            val arr = obj.getJSONArray("strokes")
            val strokes = ArrayList<StrokeRecord>(arr.length())
            for (i in 0 until arr.length()) {
                strokes.add(StrokeRecord.fromJson(arr.getJSONObject(i)))
            }
            return ArtworkDocument(
                id = obj.getString("id"),
                title = obj.optString("title", "未命名习作"),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                canvasWidth = obj.optInt("canvasWidth", 2048),
                canvasHeight = obj.optInt("canvasHeight", 1460),
                paperType = runCatching { PaperType.valueOf(obj.getString("paperType")) }
                    .getOrDefault(PaperType.RAW_XUAN),
                gridStyle = runCatching { GridStyle.valueOf(obj.getString("gridStyle")) }
                    .getOrDefault(GridStyle.MI_ZI),
                gridColumns = obj.optInt("gridColumns", 6),
                gridRows = obj.optInt("gridRows", 4),
                strokes = strokes
            )
        }
    }
}
