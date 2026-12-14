# 宋韵家族排版基线 v1.1（Song Family Baseline — 拾光 × 芽语）

> 适用范围：**拾光（Glimmer）** 与 **芽语** 共用的数字、卡片与桌面小组件宋韵排印规范。承接 v1.0 色彩、圆角与「宋题黑文」基线，进一步统一大数字的光学字重、严格单行防溢出与跨进程桌面小组件渲染行为。

---

## 一、宋韵光学字重曲线（Optical Weight Interpolation）

使用内置可变宋体（`glimmer_serif.ttf`，`wght 200–900`）或同源思源宋体变体时，数字与展示型标题不再使用单一固定字重，而是按**实际渲染字号（`sizeSp`）**分段线性插值，保证大字号纤雅清俊、缩字后及暗色松烟墨底上横笔不发虚：

| 渲染字号区间（`sizeSp`） | 目标 `wght` | 视觉角色 | 说明 |
|---|---|---|---|
| `sizeSp >= 34sp` | `220` | 主视觉大数字（首页横幅、单事件 2×2/4×2、详情主卡、分享笺） | 比 `Light 300` 更纤挺，体现宋刻清骨 |
| `24sp <= sizeSp < 34sp` | `285 → 220` 线性插值 | 中等数字、长天数缩字区间 | 随字号缩小自动补重，保持整体墨色灰度一致 |
| `16sp < sizeSp < 24sp` | `400 → 285` 线性插值 | 紧凑卡片、极长「年月日」单行缩字 | 兼顾细横划在常规屏幕及暗色 `#242E29` 底面上的对比度 |
| `sizeSp <= 16sp` | `400`（Regular） | 桌面列表小组件数字、账页行尾数字、正文单位 | 严禁在 `<= 16sp` 使用 `Bold (700)` 或过细字重 |

### Compose 变体字族停靠档位

Compose 仅将变体字轴匹配到已显式注册的 `FontVariation.weight(...)` 条目，因此建议注册以下停靠档位并就近吸附：

`220, 245, 270, 285, 300, 340, 370, 400, 500, 600`

### 非内置宋体预设降重护栏

- **系统黑体（`FONT_PRESET_SYSTEM_SANS`）**：`>= 32sp` 用 `FontWeight.Light (300)`，`< 32sp` 用 `FontWeight.Normal (400)`。
- **系统衬线 / 默认（`FONT_PRESET_SYSTEM_SERIF` / `FONT_PRESET_DEFAULT`）**：统一降为 `FontWeight.Normal (400)`，禁止大数字跳回 `SemiBold (600)` 导致视觉过粗。
- **全数字样式强制启用等宽数字**：`fontFeatureSettings = "tnum"`。

---

## 二、严格单行自适应规则（Strict Single-Line Auto-Fit）

倒数数字与结构化时长文本在所有卡片、桌面小组件与分享长图中严守**单行完整显示（`maxLines = 1, softWrap = false`）**，禁止裁切或省略数字：

1. **基准天花板克制收紧**：
   - 应用内：`displayLarge` 收至 `34sp / 42sp`、`displayMedium` 至 `30sp / 38sp`、`displaySmall` 至 `26sp / 34sp`。
   - 桌面单事件小组件：`1×1`（`<120dp` 或 `<100dp`）基准 `28sp`、`2×2`（`<200dp`）基准 `36sp`、`>=200dp` 基准 `44sp`。
2. **水平 + 垂直双向预算**：
   - 水平方向通过二分测宽（`solveSingleLineFontSizeSp`，12 步收敛）将「数字 + 间隙 + 单位」严格控制在可用宽度之内；当字号缩至上限 `65%` 以下时，单位同步适度缩放（下限 `10sp`），始终保持同一基线对齐。
   - 桌面小组件同时约束垂直高度预算（有日期行时不超过可用高度 `42%`，极小尺寸不超过 `54%`），防止高字号倍率下顶飞标题与日期。
3. **可读下限与节奏保留**：
   - 应用内卡片、详情主卡与桌面单事件小组件下限 `12sp`（极小 `1×1` 窄格下限 `10sp`）。
   - 列表行 / 桌面列表小组件优先保持单行缩字（下限 `9.5sp`），仅在极端窄屏叠加超大系统字号导致仍超宽时才退回双行堆叠。
   - 首页卡片保持左右排布，仅在极窄宽度（`< 248.dp`）或极高系统字号（`fontScale >= 1.8f`）时切换上下堆叠。

---

## 三、桌面小组件跨进程宋韵渲染规范

Android `RemoteViews` 在系统桌面进程绘制，XML 的 `fontFamily="serif"` 只能命中系统衬线且无法控制 `wght` 轴：

1. **单事件小组件（Canvas 合绘高分位图）**：
   - 将「数字 + 单位」（或「今天 / 今日生辰」）按实际光学字重合绘至同一张透明位图，保证绝对基线对齐。
   - **字体加载兼容**：API 29+ 使用 `android.graphics.fonts.Font.Builder` + `setFontVariationSettings("'wght' w")`；API 26–28 将内置字体缓存至应用 `cacheDir/song_fonts/` 后使用 `Typeface.Builder` 设轴。
   - **宋数黑文协同**：`FONT_PRESET_SONG_TITLE_SANS_BODY` 下数字走光学纤宋，单位/标题/日期保持系统无衬线；`FONT_PRESET_ZCOOL_XIAOWEI` 下数字走光学纤宋，「今天」印语走小薇体。
   - **IPC 预算与日夜自适应**：位图总像素封顶 `120,000` 并设置准确 `bitmap.density`；在 API 31+（Android 12+）通过 `RemoteViews.setIcon(viewId, "setImageIcon", lightIcon, darkIcon)` 让桌面根据系统深浅模式无缝切换，无需重刷进程。
   - **文字阴影保护**：在透明、液态玻璃或低不透明度磨砂玻璃底上，Canvas 内按深浅底分别施加 `radius=2dp, dy=1dp` 柔光/深影，并预留 `3dp` 画布内边距防边缘裁切。
2. **列表小组件（轻量无衬线去粗方案）**：
   - 全量列表条目改为 `android:fontFamily="serif"` 并移除 `android:textStyle="bold"`，测宽端同步由 `Typeface.DEFAULT_BOLD` 切换为 `Typeface.SERIF`，在零 Binder 位图内存开销下消除黑体粗重感。

---

## 四、分享长图与双端（拾光 · 芽语）对齐清单

- **分享长图色板同步 v1.0**：
  - 宣纸：`surround #F6F3EB` / `paper #FFFCF5` / `ink #242E2A` / `muted #59635D` / `seal #A3462A`
  - 松烟墨：`surround #1B2220` / `paper #242E29` / `ink #EEECE3` / `muted #BAC7BD` / `seal #E29881`
  - 青瓷：`surround #DDE6E0` / `paper #E8EEE6` / `ink #242E2A` / `muted #475C57` / `seal #3E6675`
- **芽语（Sprout）直接复用建议**：
  1. 复用 `opticalSongWeightValue(sizeSp)` 曲线与 `SongSerifComposeWeightStops` 停靠档位，保持两个应用的大数字墨韵浓淡完全一致；
  2. 芽语的桌面小卡片若展示天数/苗龄/周期等焦点数字，建议直接采用同款「Canvas 合绘光学纤宋位图 + API 31+ `setIcon` 日夜双态」方案，并禁用列表项 `textStyle="bold"`；
  3. 两端所有数值胶囊或卡片右侧倒数槽统一接入 `solveSingleLineFontSizeSp` 严格单行自适应，杜绝千分位或多单位文本折行与省略号截断。
