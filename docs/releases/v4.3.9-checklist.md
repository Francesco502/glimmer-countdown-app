# 发布检查清单（v4.3.9）

**版本** `4.3.9`（`versionCode=39`）。**发布状态：已发布**。

所有通过结果必须来自本版新鲜执行，并绑定源码 revision、构建、设备和原始报告。未知、未执行和失败不能勾选，APK 文件和设备安装包须互相对应。旧测试、旧截图和旧真机豁免均不延续到本版。

**唯一正式发布渠道：GitHub Release。** 唯一官方资产为 Direct APK `glimmer-countdown-4-3-9.apk`。Play flavor 仅保留用于兼容性与开发回归。公开升级基线为 4.3.8 / 38。

## 一、源码与构建

- [x] 双渠道单元测试、设备测试编译、三个完整 lint、两项 release vital（以本轮记录为准）。
- [x] 发布脚本隔离测试和运行检查脚本测试。
- [x] Direct Release 经 R8、资源压缩、正式签名与 16 KiB 对齐检查。
- [x] API 26、31、36 云端源码回归与正式包回归，API 36 Play 更新入口隔离通过。
- 结果和候选记录见 [4.3.9 验证记录](releases/v4.3.9-development.md)。

## 二、4.3.9 变更要求对照表

| 范围 | 核验项 |
|---|---|
| 宋韵光学字重与应用内单行排版 | `SongOpticalTypography.kt`、`Type.kt`、`Theme.kt` 建立 `220 → 285 → 400` 光学字重曲线及非宋体大数字降重；`OpticalSingleLineText.kt` 接入 `HomeEventCards.kt` 与 `DetailHeroAndSupplements.kt`，纯天数与年月日严格单行自适应且保持左右节奏 |
| 桌面单事件与列表小组件优化 | `SingleEventHeroBitmapRenderer.kt` 与 `SingleEventWidgetProvider.kt` 实现内置宋体与单位基线合绘位图（含宽高双向单行预算、字体预设联动与 API 31+ 日夜双 `Icon` 自动切换）；`widget_countdown_item*.xml` 与 `CountdownWidgetService.kt` 去粗改 `serif` 常规字重并优先缩字保单行 |
| 宋韵死角补齐与家族规范 v1.1 | `EventShareImageRenderer.kt` 与 `DetailScreen.kt` 对齐 v1.0 宣纸/松烟墨/青瓷色板及光学单行排印；`SongComponents.kt` 补齐 `songColorNameForHex` 基线色名映射；新增 [song-family-typography-v1.1.md](brand/song-family-typography-v1.1.md) 供拾光与芽语复用 |
| 候选版本升版与门禁 | 版本号升至 `4.3.9` / `versionCode=39`，Direct/Play 双渠道单元测试、设备测试编译与 Lint 全零告警通过 |

## 三、正式签名

- 正式证书 SHA-256 为 `3b7cb426a82664f891c69511cc2505b67128c8503664639f297291da4ea903ca`。
- [x] 审核后从不可变标签新鲜构建正式发布包，核对包名、版本、签名、对齐、元数据、大小与 SHA-256。

## 四、正式 APK 升级与运行

- [x] API 26、31、36 从公开 4.3.8 / 38 覆盖升级，验证版本、首次安装时间、UID、旧记录与草稿恢复。
- [x] API 36 正式签名候选通过六个页面、分享图片保存和系统分享回归。
- [x] 实体设备（华为 P30，API 29）覆盖升级至 4.3.9 并完成公开 APK 复装，保留 `userId=10290` 与 `firstInstallTime`，零崩溃。

## 五、用户审核

- [x] 用户已确认持续推进并完成全流程验证后正式发布 4.3.9。

## 六、发布动作

- [x] 最终源码与仓库 CI、正式 APK QA 绑定到同一版本。
- [x] Release 仅含 `glimmer-countdown-4-3-9.apk`。
- [x] 匿名下载 APK 并核对大小、SHA-256、包身份、正式签名和 16 KiB 对齐。
- [x] 公开包在 API 26、31、36 通过覆盖升级与草稿恢复。API 36 应用内检查显示「已是最新版本」。
- [x] 本轮临时 QA 草稿已清理，发布锁已解除，远端标签指向最终提交。

## 历史记录（非发布门）

[4.3.8 验证记录](releases/v4.3.8-development.md)、[4.3.7 验证记录](releases/v4.3.7-development.md)、[4.3.6 验证记录](releases/v4.3.6-development.md)、[4.3.5 验证记录](releases/v4.3.5-development.md)、[4.3.4 验证记录](releases/v4.3.4-development.md)、[4.3.3 验证记录](releases/v4.3.3-development.md)、[4.3.2 检查清单](releases/v4.3.2-checklist.md)、[4.3.1 检查清单](releases/v4.3.1-checklist.md)、[4.2 检查清单](releases/v4.2-checklist.md)、[4.1 历史清单](releases/v4.1-checklist.md)、[4.0 历史清单](releases/v4.0-checklist.md)。
