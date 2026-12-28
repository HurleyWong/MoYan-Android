# 墨研 · MoYan Android

专为 **OPPO Pad 2（7:5 / 2800×2000 / 144Hz）** 与 **OPPO Pencil（4096 级压感与倾斜感应）** 打造的原生 Android 毛笔书法应用，还原俯视拟真书桌体验与传统文房闭环流程。

> **当前版本**：`v0.1.0`（`versionCode = 1`） · `Kotlin` + `Jetpack Compose` + `OpenGL ES 3.0 / GLSL ES 3.0`

---

## 核心特性

### 1. 俯视拟真书桌与文房状态机闭环
严格按真实书写仪式感串联 `DRY → GRINDING → DIPPING → WIPING → LOADED → WRITING → RINSING` 状态机：

- **端砚 · 研墨（`GRINDING`）**：在砚堂上方轻划或点击「执墨条」，黑金墨条随轨迹回旋研墨并伴有触感微震，墨池由清水渐变为浓黑油润；支持「注水」滴入并激起液面波纹。
- **端砚 · 蘸墨（`DIPPING`）**：笔尖浸入墨池驱动 2D 浅水波方程与漩涡平流，实时渲染光泽波纹与高光反射；右侧笔搁毛笔同步从笔尖向笔腹动态染墨。
- **端砚 · 逼墨（`WIPING`）**：轻刮砚沿石壁剥离笔头多余墨汁，防止落纸成团；同时在砚沿形成真实挂壁墨膜，受重力沿石纹微沟槽**汇成细流缓缓淌回墨池**。
- **青瓷清水盂 · 洗笔（`RINSING`）**：笔入水中涮动越快洗得越净，洗下余墨注入半拉格朗日流体与旋度噪声场，化作细缕淡墨云烟扩散并伴随同心水波，水色随清洗次数逐渐浑浊，支持一键「换清水」波纹冲洗。
- **四毫笔搁**：内置 **狼毫（小楷）/ 兼毫（中楷）/ 羊毫（大楷）/ 斗笔（行草）** 四支弹性与蓄墨量各异的毛笔，每支笔独立记忆含墨状态并实时呈现笔毫染墨渐变。

### 2. GPU 宣纸物理洇墨、侧锋与飞白
- **拖锋物理笔触引擎（`BrushMeshBuilder`）**：分离笔根（Stylus Root）与拖尾笔尖（Dragged Tip），结合 `AXIS_PRESSURE`、`AXIS_TILT` 与 `AXIS_ORIENTATION` 实现藏锋、中锋、侧锋、转折顿笔滞后与提笔出锋收尾。
- **Beer–Lambert 双层毛细模拟**：将纸面墨迹分为流动湿墨层（`wetInkFbo`）与定色干墨层（`fixedInkFbo`），每帧按宣纸纤维孔隙率执行各向异性毛细扩散、干燥边界**涨墨积墨**与自然风干，湿墨自带柔和光泽，干后转哑。
- **五种宣纸与四类格线**：支持 **生宣、半熟宣、熟宣、毛边纸、洒金红宣**（含程序生成金箔）以及 **田字格、米字格、九宫格、方格**（墨迹自然覆盖于格线之上）。

### 3. OPPO Pad 2 / OPPO Pencil 低延迟管线
- **144Hz 高刷同步**：通过 `Display.Mode` 锁定最高刷新率、`Surface.setFrameRate(144f, FIXED_SOURCE)` 及自定义 `EGL14 + Choreographer` 帧同步渲染，实现「未提交前台零延迟笔锋 + 1 帧前瞻预测 + 离屏毛细 FBO 合成」。
- **无缓冲触控直通**：调用 `View.requestUnbufferedDispatch(event)` 与 `MotionEvent.getHistorical*` 全量采样；内置手掌防误触冷却、大面积掌压过滤、双指缩放平移、双指轻点撤销（最多 200 步）、三指轻点重做及 OPPO Pencil 侧键/双击切笔。

### 4. 作品导出与笔画级动态回放
- **高清宣纸 PNG 导出**：1960×1400（7:5）无损保存至相册 `Pictures/MoYan/`，支持导出前隐藏辅助格线。
- **去底透明墨迹层 PNG**：直接基于 Beer–Lambert 吸光度反解 Alpha，输出纯净透明底墨迹图。
- **`.moyan.json` 笔画存档与回放**：完整保存笔顺、压感、倾角与初始含墨状态，支持 1x / 2x / 4x / 8x 动态重现书写与洇墨过程，内置《永》字八法示范回放。

---

## 目录结构

```text
app/src/main/
├── java/com/moyan/calligraphy/
│   ├── MainActivity.kt
│   ├── model/CalligraphyModels.kt          # 笔、纸、格线、墨色与 .moyan.json 模型
│   ├── engine/
│   │   ├── InkStateMachine.kt              # 研墨/蘸墨/逼墨/落笔/洗笔双仓物理状态机
│   │   ├── StylusInputSampler.kt           # 4096 级压感、倾斜、历史点、防误触与 1 帧预测
│   │   ├── BrushMeshBuilder.kt             # 拖锋毛笔包络、侧锋与锋芒收笔算法
│   │   └── StrokeReplayController.kt       # 笔画回放引擎与《永》字示范
│   ├── render/
│   │   ├── PaperGLRenderer.kt              # OpenGL ES 3.0 144Hz 双层毛细 FBO 渲染器
│   │   ├── PaperSurfaceView.kt             # 无缓冲直通触控 SurfaceView
│   │   ├── DynamicVesselView.kt            # 端砚 & 清水盂 128×128 RGBA16F 流体模拟
│   │   ├── DisplayRefreshController.kt     # 144Hz 刷新率锁定与 API 35 触控提频
│   │   └── GlUtils.kt                      # 着色器编译与 Mali-G710 半浮点 FBO 兼容
│   ├── data/ArtworkExporter.kt             # MediaStore PNG 导出与本地笔画档案管理
│   └── ui/                                 # Jetpack Compose 7:5 俯视书桌与弹窗面板
└── res/raw/                                # 11 个 GLSL ES 3.0 着色器源码
```

---

## 本地构建与验证

```bash
# 运行核心引擎单元测试
./gradlew testDebugUnitTest

# 构建签名 Release APK（R8 压缩优化）
./gradlew assembleRelease
```

---

## OPPO Pad 2 / ColorOS 调优建议

1. **应用专属 144Hz**：在「设置 → 显示与亮度 → 屏幕刷新率 → 应用专属刷新率」中为「墨研」单独锁定 `144Hz`。
2. **关闭省电限频**：在电池管理中将「墨研」设为不优化电池，避免天玑 9000 / Mali-G710 在湿墨毛细扩散时被降频。
3. **手写笔防误触**：在应用内「纸砚设置」中可开启「仅 OPPO Pencil 落笔」，并在系统「手写笔设置」中开启双击切笔。
