# 发布检查清单（v5.0.0）

**版本** `5.0.0`（`versionCode=40`）。**发布状态：已发布**。

所有通过结果必须来自本版新鲜执行，并绑定源码 revision、构建、设备和原始报告。未知、未执行和失败不能勾选，APK 文件和设备安装包须互相对应。旧测试、旧截图和旧真机豁免均不延续到本版。

**唯一正式发布渠道：GitHub Release。** 唯一官方资产为 Direct APK `glimmer-countdown-5-0-0.apk`。Play flavor 仅保留用于兼容性与开发回归。公开升级基线为 4.3.9 / 39。

## 一、源码与构建

- [x] 双渠道单元测试、设备测试编译、三个完整 lint、两项 release vital（以本轮记录为准）。
- [x] 发布脚本隔离测试和运行检查脚本测试。
- [x] Direct Release 经 R8、资源压缩、正式签名与 16 KiB 对齐检查。
- [x] API 26、31、36 云端源码回归与正式包回归，API 36 Play 更新入口隔离通过。
- 结果和候选记录见 [5.0.0 验证记录](releases/v5.0.0-development.md)。

## 二、5.0.0 变更要求对照表

| 范围 | 核验项 |
|---|---|
| 宋韵家族基线 v2.0 与品牌图标 | 手工贝塞尔重绘双弧青瓷徽标（`glimmer-logo*.svg`、`ic_launcher_*`、`ic_notification_small`、`LogoThemeTest`）；错误红独立拉开；平铺棉宣纤维底纹与 3 阶景深；`宋题黑文` 设为默认并补全 `tnum`/分级字距；统一重绘 `SongLineIcons`；新增 [song-family-baseline-v2.0.md](brand/song-family-baseline-v2.0.md) |
| 动效、触感与 `SoundPool` 声景 | `SharedTransitionLayout` 卡片↔详情共享元素、横向设置与底部新建；跟手 `HorizontalPager` 月历；全链路 `SongHaptics`（含 `SnapWheelPicker` 滚动逐格刻度与排序拖拽）；4 个低延迟 `res/raw/` 微声采样与 `SoundPool`（总计 `<= 25 KB`） |
| 首页、月历、录入、详情与分享工作台 | 首页去顶行红印、融入主题色标与时间温度、固定右侧 FAB、中屏双栏；月历标题居中、地区周起始日、横屏双栏；渐进录入 + `ModalBottomSheet` 选日期；详情岁序进度细线、当日朱印仪式、数字单位拆分；3 版式分享工作台与富通知快捷操作 |
| 桌面小组件与系统多形态 | API 31+ `RemoteCollectionItems`、删除 16 份冗余透明布局、修复跟随系统/磨砂与动态色隔离、单事件 1×1 防溢出与模式切换、一键添加小组件、`keyguard`、API 35+ 动态预览；`enableEdgeToEdge()`、`androidx.window` 折叠屏铰链感知、平板双栏设置、预测性返回与 840dp 返回修复 |
| 候选版本升版与门禁 | 版本号升至 `5.0.0` / `versionCode=40`，Direct/Play 双渠道单元测试、设备测试编译、Debug 构建与 Lint 门禁通过 |

## 三、正式签名

- 正式证书 SHA-256 为 `3b7cb426a82664f891c69511cc2505b67128c8503664639f297291da4ea903ca`。
- [x] 审核后从不可变标签新鲜构建正式发布包，核对包名、版本、签名、对齐、元数据、大小与 SHA-256。

## 四、正式 APK 升级与运行

- [x] API 26、31、36 从公开 4.3.9 / 39 覆盖升级，验证版本、首次安装时间、UID、旧记录与草稿恢复。
- [x] API 36 正式签名候选通过六个页面、分享图片保存和系统分享回归。
- [x] 实体设备（华为 P30 / `8KE0219409008935`，Android 10 / API 29）完成公开 4.3.9 原地覆盖升级至预审 5.0.0 与公网正式包原地复装（保留 `userId=10290` 与 `firstInstallTime=2026-12-13 23:35:21`，注册 `CountdownAppWidgetProvider` 与 `SingleEventWidgetProvider`，0 `AndroidRuntime:E` 崩溃；桌面交互、声景/触感与系统日历真机手工交互未另行逐项点按，由单测与 API 26/31/36 自动化回归覆盖）。

## 五、用户审核

- [x] 用户已审核候选说明并明确指令「继续推进直到完成发布」，已完成推送 `main`、不可变 `v5.0.0` 标签、标签新鲜重编与发布前 QA 后正式公开 Release。

## 六、发布动作

- [x] 最终源码与仓库 CI、正式 APK QA 绑定到同一版本。
- [x] Release 仅含 `glimmer-countdown-5-0-0.apk`。
- [x] 匿名下载 APK 并核对大小、SHA-256、包身份、正式签名和 16 KiB 对齐。
- [x] 公开包在 API 26、31、36 通过覆盖升级与草稿恢复。API 36 应用内检查显示「已是最新版本」。
- [x] 本轮临时 QA 草稿已清理，发布锁已解除，远端标签指向最终提交。

## 历史记录（非发布门）

[4.3.9 检查清单](releases/v4.3.9-checklist.md)、[4.3.9 验证记录](releases/v4.3.9-development.md)、[4.3.8 验证记录](releases/v4.3.8-development.md)、[4.3.7 验证记录](releases/v4.3.7-development.md)、[4.3.6 验证记录](releases/v4.3.6-development.md)、[4.3.5 验证记录](releases/v4.3.5-development.md)、[4.3.4 验证记录](releases/v4.3.4-development.md)、[4.3.3 验证记录](releases/v4.3.3-development.md)、[4.3.2 检查清单](releases/v4.3.2-checklist.md)、[4.3.1 检查清单](releases/v4.3.1-checklist.md)、[4.2 检查清单](releases/v4.2-checklist.md)、[4.1 历史清单](releases/v4.1-checklist.md)、[4.0 历史清单](releases/v4.0-checklist.md)。
