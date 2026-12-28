package com.moyan.calligraphy.model

enum class CopybookCategory(val displayName: String) {
    ALL("全部"),
    STELE("历代碑帖"),
    POETRY("经典诗词"),
    PRACTICE("笔法入门"),
    FESTIVE("吉庆斗方")
}

enum class CopybookLayoutMode {
    /** Single monumental character centered on paper (e.g. 永 / 福) */
    HERO_SINGLE,
    /** Four-character horizontal calligraphy plaque (e.g. 厚德载物 / 宁静致远) */
    PLAQUE_HORIZONTAL,
    /** Traditional classical vertical scroll reading right-to-left (竖排右起) */
    VERTICAL_RTL,
    /** Character grid aligned directly with Mi-Zi / Tian-Zi grid cells (对格临摹) */
    GRID_ALIGNED
}

enum class CopybookTintMode(
    val displayName: String,
    val tintRgb: FloatArray
) {
    FAINT_INK("淡墨拓本", floatArrayOf(0.18f, 0.18f, 0.20f)),
    VERMILION_TRACE("朱红描红", floatArrayOf(0.76f, 0.19f, 0.15f))
}

/**
 * Curated classical Chinese calligraphy copybook & famous stele template for tracing (字帖临摹).
 */
data class CopybookTemplate(
    val id: String,
    val title: String,
    val source: String,
    val styleLabel: String,
    val category: CopybookCategory,
    val layoutMode: CopybookLayoutMode,
    /** Columns (for VERTICAL_RTL) or lines (for GRID_ALIGNED / PLAQUE_HORIZONTAL) */
    val lines: List<String>,
    val inscription: String,
    val tipNote: String,
    val recommendedPaper: PaperType,
    val recommendedFormat: PaperFormat,
    val recommendedGrid: GridStyle,
    val gridCols: Int = 6,
    val gridRows: Int = 4,
    val hasDemoReplay: Boolean = false
)

object CopybookLibrary {

    val allTemplates: List<CopybookTemplate> = listOf(
        CopybookTemplate(
            id = "yong_ba_fa",
            title = "《永字八法》",
            source = "智永 · 楷书笔法总纲",
            styleLabel = "正楷 · 单字精临",
            category = CopybookCategory.PRACTICE,
            layoutMode = CopybookLayoutMode.HERO_SINGLE,
            lines = listOf("永"),
            inscription = "侧 勒 努 趯 策 掠 啄 磔",
            tipNote = "一字具楷书八法：起笔藏锋、中锋行笔、转折顿挫、收笔出锋。",
            recommendedPaper = PaperType.SEMI_XUAN,
            recommendedFormat = PaperFormat.SQUARE_DOUFANG,
            recommendedGrid = GridStyle.MI_ZI,
            gridCols = 1,
            gridRows = 1,
            hasDemoReplay = true
        ),
        CopybookTemplate(
            id = "duo_bao_ta",
            title = "《多宝塔碑》集字 · 厚德载物",
            source = "唐 · 颜真卿",
            styleLabel = "颜楷 · 雄浑端庄",
            category = CopybookCategory.STELE,
            layoutMode = CopybookLayoutMode.PLAQUE_HORIZONTAL,
            lines = listOf("厚德载物"),
            inscription = "集颜真卿多宝塔碑",
            tipNote = "颜体横轻竖重、转折圆厚，宜用兼毫或羊毫饱墨稳行。",
            recommendedPaper = PaperType.SEMI_XUAN,
            recommendedFormat = PaperFormat.LANDSCAPE_7_5,
            recommendedGrid = GridStyle.MI_ZI,
            gridCols = 4,
            gridRows = 1
        ),
        CopybookTemplate(
            id = "jiu_cheng_gong",
            title = "《九成宫醴泉铭》集字 · 宁静致远",
            source = "唐 · 欧阳询",
            styleLabel = "欧楷 · 险峻法度",
            category = CopybookCategory.STELE,
            layoutMode = CopybookLayoutMode.PLAQUE_HORIZONTAL,
            lines = listOf("宁静致远"),
            inscription = "集欧阳询九成宫铭",
            tipNote = "欧楷中宫收紧、撇捺舒展，建议用狼毫小楷或兼毫逼墨后起笔。",
            recommendedPaper = PaperType.SIZED_XUAN,
            recommendedFormat = PaperFormat.LANDSCAPE_7_5,
            recommendedGrid = GridStyle.JIU_GONG,
            gridCols = 4,
            gridRows = 1
        ),
        CopybookTemplate(
            id = "lan_ting_xu",
            title = "《兰亭集序》名句节选",
            source = "东晋 · 王羲之",
            styleLabel = "行书 · 天下第一行书",
            category = CopybookCategory.STELE,
            layoutMode = CopybookLayoutMode.VERTICAL_RTL,
            lines = listOf(
                "永和九年岁在癸丑",
                "暮春之初会于兰亭",
                "群贤毕至少长咸集",
                "天朗气清惠风和畅"
            ),
            inscription = "临王右军兰亭序",
            tipNote = "传统竖排右起，注重笔断意连与轻重提按节奏，行笔宜流畅自然。",
            recommendedPaper = PaperType.SEMI_XUAN,
            recommendedFormat = PaperFormat.LANDSCAPE_7_5,
            recommendedGrid = GridStyle.NONE
        ),
        CopybookTemplate(
            id = "jing_ye_si",
            title = "《静夜思》五言绝句",
            source = "唐 · 李白",
            styleLabel = "古诗条幅 · 竖排右起",
            category = CopybookCategory.POETRY,
            layoutMode = CopybookLayoutMode.VERTICAL_RTL,
            lines = listOf(
                "床前明月光",
                "疑是地上霜",
                "举头望明月",
                "低头思故乡"
            ),
            inscription = "唐 李白 静夜思",
            tipNote = "每列五字右起直书，适合生宣淡润运笔，末句收势可略出飞白。",
            recommendedPaper = PaperType.RAW_XUAN,
            recommendedFormat = PaperFormat.PORTRAIT_5_7,
            recommendedGrid = GridStyle.NONE
        ),
        CopybookTemplate(
            id = "deng_guan_que_lou",
            title = "《登鹳雀楼》五言绝句",
            source = "唐 · 王之涣",
            styleLabel = "盛唐气象 · 竖排古卷",
            category = CopybookCategory.POETRY,
            layoutMode = CopybookLayoutMode.VERTICAL_RTL,
            lines = listOf(
                "白日依山尽",
                "黄河入海流",
                "欲穷千里目",
                "更上一层楼"
            ),
            inscription = "唐 王之涣 登鹳雀楼",
            tipNote = "气势开阔，中锋蓄力，适合兼毫或羊毫书写，末行可留白题款。",
            recommendedPaper = PaperType.RAW_XUAN,
            recommendedFormat = PaperFormat.PORTRAIT_5_7,
            recommendedGrid = GridStyle.NONE
        ),
        CopybookTemplate(
            id = "chi_bi_huai_gu",
            title = "《念奴娇·赤壁怀古》名句",
            source = "北宋 · 苏轼",
            styleLabel = "行草 · 豪放纵横",
            category = CopybookCategory.POETRY,
            layoutMode = CopybookLayoutMode.VERTICAL_RTL,
            lines = listOf(
                "大江东去浪淘尽",
                "千古风流人物",
                "故垒西边人道是",
                "三国周郎赤壁"
            ),
            inscription = "宋 苏东坡 赤壁怀古",
            tipNote = "笔势豪迈，可用斗笔或羊毫大楷蘸浓墨快笔扫出枯笔飞白。",
            recommendedPaper = PaperType.MAOBIAN,
            recommendedFormat = PaperFormat.LANDSCAPE_7_5,
            recommendedGrid = GridStyle.NONE
        ),
        CopybookTemplate(
            id = "qian_zi_wen",
            title = "《千字文》开篇十六字",
            source = "南朝 · 智永真草千字文",
            styleLabel = "蒙学楷书 · 米字对格",
            category = CopybookCategory.PRACTICE,
            layoutMode = CopybookLayoutMode.GRID_ALIGNED,
            lines = listOf(
                "天地玄黄",
                "宇宙洪荒",
                "日月盈昃",
                "辰宿列张"
            ),
            inscription = "千字文开篇",
            tipNote = "精准对齐 4×4 米字格，非常适合每日定格临帖与结构训练。",
            recommendedPaper = PaperType.SEMI_XUAN,
            recommendedFormat = PaperFormat.SQUARE_DOUFANG,
            recommendedGrid = GridStyle.MI_ZI,
            gridCols = 4,
            gridRows = 4
        ),
        CopybookTemplate(
            id = "fu_festive",
            title = "新春吉庆 · 「福」字斗方",
            source = "传统吉庆洒金斗方",
            styleLabel = "斗笔大字 · 洒金红宣",
            category = CopybookCategory.FESTIVE,
            layoutMode = CopybookLayoutMode.HERO_SINGLE,
            lines = listOf("福"),
            inscription = "迎春纳福",
            tipNote = "推荐搭配「洒金红宣」与「斗笔」，饱墨浓写厚重喜庆。",
            recommendedPaper = PaperType.GOLD_RED_XUAN,
            recommendedFormat = PaperFormat.SQUARE_DOUFANG,
            recommendedGrid = GridStyle.MI_ZI,
            gridCols = 1,
            gridRows = 1
        )
    )

    fun findById(id: String?): CopybookTemplate? = allTemplates.firstOrNull { it.id == id }
}
