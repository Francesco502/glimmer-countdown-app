# 宋韵家族基线 v2.0（Song Family Baseline v2.0 — 拾光 × 芽语）

> 适用范围：**拾光（Glimmer）** 与 **芽语（Sprout）** 共享的品牌标志、色彩与表面层次、有机纸纹、光学排印、全球化线稿图标及动效规范。在 [v1.1 排印规范](song-family-typography-v1.1.md) 基础上全面升级为宋韵家族 v2.0 设计基线。

---

## 一、手工双路径品牌标志（Hand-Crafted 2-Path Logo）

### 1. 几何与安全区规范
- **标准画布**：`viewBox="0 0 1254 1254"`，光学中心对齐 `(627, 627)`。
- **纯数学三阶贝塞尔重绘**：移除历史位图描摹的尖点折痕（cusp kinks），采用 G1 连续圆弧贝塞尔与书法提按收锋：
  - **路径 1（玄墨弯月 `#ink`）**：3 段外圆弧 + 3 段内圆弧平滑闭合，包围盒 `x: 259.56..986.03, y: 290.57..960.01`。
  - **路径 2（汝窑青笔触 `#celadon`）**：4 段 G1 连续书法撇笔，由右上细入锋舒展至左下圆润顿笔。
- **安全边界与单色可读性**：
  - 整体边界严格收敛于 `x: 250..1004, y: 250..1004`，相对 `(627, 627)` 最大半径 `390.20`，在 `1440×1440` 自适应图标 `translate(93, 93)` 下稳居 66% 安全圆（半径 `440`）内。
  - 双路径最小负空间间距 `69.66 >= 38` 单位，保证 `ic_launcher_monochrome.xml` 与 `24dp` 通知小图标清晰可辨。

### 2. 品牌色值同步矩阵
| 载体 | 背景 | 墨弯月 (`ink`) | 汝窑青 (`celadon`) |
|---|---|---|---|
| 浅色主标 (`glimmer-logo.svg` / `values/colors.xml`) | `#F6F3EB` | `#242E2A` | `#3E6675` |
| 深色主标 (`glimmer-logo-dark.svg` / `values-night/colors.xml`) | `#1B2220` | `#EEECE3` | `#8BB3B8` |
| 透明标志 (`glimmer-mark.svg` / `glimmer-mark-dark.svg`) | 无 `<rect>` | `#242E2A` / `#EEECE3` | `#3E6675` / `#8BB3B8` |
| 单色 / 通知 (`ic_launcher_monochrome` / `ic_notification_small`) | 透明 | `#FFFFFF` | `#FFFFFF` |

---

## 二、色板 v2.0、策展主题与三层表面景深

### 1. 语义色板升级
- **错误色**：浅色 `SongLightError = #B3261E`，深色 `SongDarkError = #FF8A80`。
- **新增宋韵色卡令牌（`SongPalette`）**：
  - `CeladonBright = #8BB3B8`、`CeladonPaper = #EEF3F0`、`CeladonSurface = #F8FBF9`
  - `BambooPrimary = #3B6B58`、`BambooOnDark = #8FC4AE`、`BambooPaper = #F2F4EE`、`BambooSurface = #FBFBF7`
- **推荐色边界（`SongColorBoundary`）**：
  `#A3462A`, `#7D321B`, `#3E6675`, `#3B6B58`, `#5B8E79`, `#AC8F62`, `#F6F3EB`, `#FFFCF5`, `#ECEAE2`, `#242E2A`, `#59635D`。

### 2. 四套策展主题预设（`UserPreferencesRepository.themePresetFlow`）
| 预设常量 | 名称 | 浅色底 / 面 / 主色 | 深色底 / 面 / 主色 |
|---|---|---|---|
| `THEME_PRESET_XUAN = 0` | 宣纸朱砂 | `#F6F3EB` / `#FFFCF5` / `#A3462A` | `#1B2220` / `#242E29` / `#E29881` |
| `THEME_PRESET_CELADON = 1` | 汝窑青瓷 | `#EEF3F0` / `#F8FBF9` / `#3E6675` | `#17201E` / `#1F2A27` / `#8BB3B8` |
| `THEME_PRESET_INK_BAMBOO = 2` | 墨竹松烟 | `#F2F4EE` / `#FBFBF7` / `#3B6B58` | `#181F1B` / `#202924` / `#8FC4AE` |
| `THEME_PRESET_SOFT_DYNAMIC = 3` | 壁纸柔色 | API 31+ 取壁纸色相柔融宣纸（8% 纸色染色 + 18% 宋韵柔化 + AA 对比度护栏）；低版本回退宣纸 | 同左 |

- 兼容迁移：若未显式设置 `THEME_PRESET` 且旧开关 `DYNAMIC_COLOR_ENABLED == true`，自动解析为 `THEME_PRESET_SOFT_DYNAMIC`。

### 3. 三层 M3 表面景深（`surfaceContainerLowest`..`Highest`）
- 浅色模式以 `surface`（最亮纸面）→ `background` → `surfaceVariant` 逐层轻步进；深色模式以 `background` → `surface` → `surfaceVariant` 逐层抬升，`surfaceTint = Color.Transparent`，让底部表单、菜单与弹窗自然呈现三层层次感。

---

## 三、有机棉纸质感、动效与月历格交互

- **棉纸纹缓存（`SongPaperTextureOverlay`）**：废除格纹网格与折线 `crackPaths`，改为进程级单次懒生成 `128×128` 无缝平铺棉纸微粒 `ImageBitmap` + `ImageShader(TileMode.Repeated)`，以 `0.028f`（浅色）/ `0.022f`（深色）叠加在内容下方。
- **`SongPaperSurface`**：新增 `shadowElevation: Dp = 0.dp`。
- **`SongModeTabRow`**：保留 `48.dp` 高度与 `Role.RadioButton` 语义，新增 `animateDpAsState` 驱动的 `2.dp` 底部主色滑块指示器。
- **`SongCalendarCell`**：农历与事件指示字号提升至 `10.5.sp` / `13.sp`；选中态使用柔墨水洗胶囊（`onBackground @ 9%` + `0.5.dp` 边框），与「今日」镂空朱文印章明确区隔。
- **`SongUiComponents.kt`**：圆角统一 `SongDesignTokens.RadiusSm`（`4.dp`）；`SongReminderStatusStrip` 关闭态改用 `surfaceVariant`；`SongSectionHeader` 标题附加 `semantics { heading() }`。

---

## 四、光学排印 v2.0（Typography v2.0）

- **默认字体预设**：`DEFAULT_FONT_PRESET = FONT_PRESET_SONG_TITLE_SANS_BODY`（宋题黑文），置于 `FontPresetValues` 首位并作为 `sanitizeFontPreset` 与 `fontPresetFlow` 默认回退值。
- **光学字距与等宽数字（`Type.kt`）**：
  - `displayLarge/Medium/Small`：`letterSpacing = -0.5.sp`，`fontFeatureSettings = "tnum"`。
  - `headlineLarge (28sp)`、`headlineMedium (24sp)`、`headlineSmall (21sp)`、`titleLarge (20sp)`、`titleMedium (17sp)`、`titleSmall (15sp)`：`letterSpacing = 0.2.sp`；`titleSmall` 启用 `"tnum"`。
  - `bodyMedium`、`bodySmall`、`labelMedium` 启用 `"tnum"`；`labelMedium` / `labelSmall` 使用 `0.4.sp` 舒展字距。
- **`OpticalSingleLineCountdown`**：默认 `unitColor = color.copy(alpha = 0.72f)`、`gap = 4.dp`，主副数字呼吸更均衡。

---

## 五、全球化线稿图标语法（Global-Clarity Icon Grammar）

- `SongLineIcons.kt` 全量 30 枚 `SongLineIconKind` 图标在 `24×24` 光学网格上重绘，默认线宽升级为 `1.5.dp`：
  - `Back` / `Forward` 采用标准几何单向箭头；`Delete` 采用标准垃圾桶轮廓；`Settings` 采用 6 齿对称齿轮；`Edit` 采用 45° 清晰斜笔；`Close` 采用正交 `X`；`More` 采用三圆点；`Filter` 采用漏斗；新增 `Grid`（2×2 圆角方格）。
- **设置项国际化映射（`SongSettingMark`）**：
  `Appearance -> Palette`、`Widget -> Grid`、`Display -> Scroll`、`Categories -> Bookmark`、`Reminders -> Reminder`、`Milestone -> Plum`、`Data -> Book`、`About -> Seal`。

---

## 六、动效令牌升级（`AnimationSpecs` & `Pressable`）

- 新增 `EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)`、`lateralTweenIntOffset()`、`modalSheetTweenIntOffset()`、`springSnappy`、`springGentle`。
- 修复 `rememberPressScale`：通过 `AnimationSpecs.responsiveScale(scaleDown)` 严格遵循系统减弱动画偏好。

---

## 七、芽语（Sprout）v2.0 迁移指南

1. **标志与启动图**：若引用同源宋韵徽标，请采用纯贝塞尔导出路径与 `#242E2A` / `#3E6675`（浅色）及 `#EEECE3` / `#8BB3B8`（深色）矩阵，单色层保持 `>= 38` 单位净空。
2. **色板与三层容器**：接入 `SongPalette` v2.0 与 `withThreeTierDepth` 表面步进规则，弹窗与底部面板统一读取 `surfaceContainerHigh` / `surfaceContainerHighest`，禁止回退到系统默认紫色 `surfaceTint`。
3. **纸纹与排印**：直接复用 `128×128` 缓存棉纸纹 `ImageShader`（`0.028f` / `0.022f`），并将数字、列表日期及小字号标签接入 `tnum` 与 `DEFAULT_FONT_PRESET = FONT_PRESET_SONG_TITLE_SANS_BODY`。
4. **图标与动效**：设置入口与操作栏复用 `24×24` / `1.5.dp` 通用线稿语法及 `EmphasizedDecelerate` / `responsiveScale` 减弱动画护栏。
