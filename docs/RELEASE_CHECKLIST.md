# 发布检查清单（v4.3.8）

**版本** `4.3.8`（`versionCode=38`）。**发布状态：候选 / 未发布**。

所有通过结果必须来自本版新鲜执行，并绑定源码 revision、构建、设备和原始报告。未知、未执行和失败不能勾选，APK 文件和设备安装包须互相对应。旧测试、旧截图和旧真机豁免均不延续到本版。

**唯一正式发布渠道：GitHub Release。** 唯一官方资产为 Direct APK `glimmer-countdown-4-3-8.apk`。Play flavor 仅保留用于兼容性与开发回归。公开升级基线为 4.3.7 / 37。

## 一、源码与构建

- [x] 双渠道单元测试、设备测试编译、三个完整 lint、两项 release vital 和双渠道 Debug 构建（以本轮记录为准）。
- [x] 发布脚本隔离测试和运行检查脚本测试。
- [x] Direct Release 经 R8、资源压缩、正式签名与 16 KiB 对齐检查。
- [ ] API 26、31、36 本地设备回归，API 36 Play 更新入口隔离通过。
- 结果和候选 APK 指纹见 [4.3.8 验证记录](releases/v4.3.8-development.md)。

## 二、4.3.8 变更要求对照表

| 范围 | 核验项 |
|---|---|
| 宋韵家族图标、启动页与关于页 | `glimmer-logo.svg`、`glimmer-logo-dark.svg`、`colors.xml`、`values-night/colors.xml` 统一底色 `#F6F3EB` / `#1B2220`，`splash_background.xml` 尺寸拉齐至 `108dp`；`AboutSettingsContent.kt` 顶部新增 `52dp` 自适应徽标纸笺品牌卡、`about_tagline` 与底部 `about_family_signature`（三套 `strings.xml` 同步） |
| 色彩基线与松烟墨暗色 | `SongDesignTokens.kt`、`Color.kt`、`Theme.kt` 迁至 Song Family Baseline v1.0 中性色与松烟墨暗色（`#1B2220` / `#242E29` / `#2E3833`），浅色主辅色收至 `#A3462A` / `#3E6675`，暗色主色迁至 `SealOnDark (#E29881)` 配 `#1B2220`，显式声明 `error` / `onError`；`SongComponents.kt` 暗色表面启用轻纸纹 `PaperTextureAlphaDark`；桌面小组件日夜资源与 `WidgetRenderPolicy.kt` 同步对齐 |
| 圆角阶梯、弹窗层级与字体动效 | `songShapes` 全面接入 `2 / 4 / 8 / 12 dp`；`SongDialogScaffold.kt` 采用 `12dp` 外框、`SongConfirmDialog` 右侧采用实心确认按钮（危险操作用 `error/onError`）；新增「宋题黑文」预设（`FONT_PRESET_SONG_TITLE_SANS_BODY`），默认宋体正文字重提至 `Normal`、大数字设 `tnum`、首页标题字号拉齐至 `headlineLarge`（`28sp`）；`DurationHandscrollMs = 260` / `DurationMistMs = 240` 并修正 `TimeApp.kt` 对称反向退场 |
| 构建与发布门禁 | 版本号更新为 `4.3.8` / `versionCode=38`，Direct/Play 双渠道单元测试、设备测试编译与 Lint 全零告警通过，华为 P30（API 29）覆盖升级与视觉验收记录在案 |

## 三、正式签名

- 正式证书 SHA-256 为 `3b7cb426a82664f891c69511cc2505b67128c8503664639f297291da4ea903ca`。
- [ ] 审核后从不可变标签新鲜构建正式发布包，核对包名、版本、签名、对齐、元数据、大小与 SHA-256。

## 四、正式 APK 升级与运行

- [ ] API 26、31、36 从公开 4.3.7 / 37 覆盖升级，验证版本、首次安装时间、UID、旧记录与草稿恢复。
- [ ] API 36 正式签名候选通过六个页面、分享图片保存和系统分享回归。
- [x] 实体设备（华为 P30，API 29）从公开 4.3.7 覆盖升级至 4.3.8，完成浅/暗松烟墨模式、宋题黑文、弹窗、200% 字号与桌面图标实测。

## 五、用户审核

- [x] 用户已确认推送、创建标签并全流程验证通过后发布 4.3.8。

## 六、发布动作

- [ ] 最终源码与仓库 CI、正式 APK QA 绑定到同一版本。
- [ ] Release 仅含 `glimmer-countdown-4-3-8.apk`。
- [ ] 匿名下载 APK 并核对大小、SHA-256、包身份、正式签名和 16 KiB 对齐。
- [ ] 公开包在 API 26、31、36 通过覆盖升级与草稿恢复。API 36 应用内检查显示「已是最新版本」。
- [ ] 本轮临时 QA 草稿已清理，发布锁已解除，远端标签指向最终提交。

## 历史记录（非发布门）

[4.3.7 验证记录](releases/v4.3.7-development.md)、[4.3.6 验证记录](releases/v4.3.6-development.md)、[4.3.5 验证记录](releases/v4.3.5-development.md)、[4.3.4 验证记录](releases/v4.3.4-development.md)、[4.3.3 验证记录](releases/v4.3.3-development.md)、[4.3.2 检查清单](releases/v4.3.2-checklist.md)、[4.3.1 检查清单](releases/v4.3.1-checklist.md)、[4.2 检查清单](releases/v4.2-checklist.md)、[4.1 历史清单](releases/v4.1-checklist.md)、[4.0 历史清单](releases/v4.0-checklist.md)。
