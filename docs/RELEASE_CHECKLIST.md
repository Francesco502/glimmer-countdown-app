# 发布检查清单（v5.0.1）

**版本** `5.0.1`（`versionCode=41`）。**发布状态：已发布**。

所有通过结果必须来自本版新鲜执行，并绑定源码 revision、构建、设备和原始报告。未知、未执行和失败不能勾选，APK 文件和设备安装包须互相对应。旧测试、旧截图和旧真机豁免均不延续到本版。

**唯一正式发布渠道：GitHub Release。** 唯一官方资产为 Direct APK `glimmer-countdown-5-0-1.apk`。Play flavor 仅保留用于兼容性与开发回归。公开升级基线为 5.0.0 / 40。

## 一、源码与构建

- [x] 双渠道单元测试、设备测试编译、三个完整 lint、两项 release vital（以本轮记录为准）。
- [x] 发布脚本隔离测试和运行检查脚本测试。
- [x] Direct Release 经 R8、资源压缩、正式签名与 16 KiB 对齐检查。
- [x] API 26、31、36 云端源码回归与正式包回归，API 36 Play 更新入口隔离通过。
- 结果和候选记录见 [5.0.1 验证记录](releases/v5.0.1-development.md)。

## 二、5.0.1 变更要求对照表

| 范围 | 核验项 |
|---|---|
| 桌面列表小组件行间分隔精修（方案 A） | [widget_countdown_content.xml](../app/src/main/res/layout/widget_countdown_content.xml) 的 `ListView` 恢复 `android:divider="@android:color/transparent"`；删除日夜两份 `widget_list_divider.xml`；[WidgetLayoutResourceTest.kt](../app/src/test/java/com/example/timeapk/widget/WidgetLayoutResourceTest.kt) 新增 `listWidget_usesTransparentRowDividerWithoutLineDrawables` 回归保护 |
| 事件详情页倒数左右滑动切换 | [DetailScreen.kt](../app/src/main/java/com/example/timeapk/ui/detail/DetailScreen.kt) 与 [DetailHeroAndSupplements.kt](../app/src/main/java/com/example/timeapk/ui/detail/DetailHeroAndSupplements.kt) 为 `DetailHeroCard` 接入 `HorizontalPager` 与联动圆点宽度动画，支持左右滑动及点按/无障碍切换，并持久化每事件展示模式；[DetailHeroTimeAccessibilityTest.kt](../app/src/androidTest/java/com/example/timeapk/ui/detail/DetailHeroTimeAccessibilityTest.kt) 新增 `swipingTimeDisplayLeftAndRightSwitchesModes` 验证 |
| 候选版本升版与门禁 | 版本号升至 `5.0.1` / `versionCode=41`，升级基线锁定为公开 `5.0.0` / `40`（`7,821,704` 字节，`77e4e4688ecef65029dedb773e7bb0824078ec36f3ab1fe7401e7e4dbd0d39c7`），Direct/Play 双渠道单元测试、设备测试编译、Debug 构建与 Lint 门禁通过 |

## 三、正式签名

- 正式证书 SHA-256 为 `3b7cb426a82664f891c69511cc2505b67128c8503664639f297291da4ea903ca`。
- [x] 审核后从不可变标签新鲜构建正式发布包，核对包名、版本、签名、对齐、元数据、大小与 SHA-256。

## 四、正式 APK 升级与运行

- [x] API 26、31、36 从公开 5.0.0 / 40 覆盖升级，验证版本、首次安装时间、UID、旧记录与草稿恢复。
- [x] API 36 正式签名候选通过六个页面、分享图片保存和系统分享回归。
- [x] 实体设备（华为 P30 / `8KE0219409008935`，Android 10 / API 29）完成公网正式包原地覆盖升级（`adb install -r` 返回 `Success`，保留 `userId=10290` 与 `firstInstallTime=2026-12-13 23:35:21`，版本确认为 `5.0.1` / `41`，注册 `CountdownAppWidgetProvider` 与 `SingleEventWidgetProvider`，`pid=12240`，`AndroidRuntime:E` 0 崩溃；锁屏状态下未采集冷启动耗时与手动点击交互，功能回归由单测与 API 26/31/36 自动化覆盖）。

## 五、用户审核

- [x] 用户已确认方案 A 并补充事件详情左右滑动需求后持续推进至 `v5.0.1` 正式发布。

## 六、发布动作

- [x] 最终源码与仓库 CI、正式 APK QA 绑定到同一版本。
- [x] Release 仅含 `glimmer-countdown-5-0-1.apk`。
- [x] 匿名下载 APK 并核对大小、SHA-256、包身份、正式签名和 16 KiB 对齐。
- [x] 公开包在 API 26、31、36 通过覆盖升级与草稿恢复。API 36 应用内检查显示「已是最新版本」。
- [x] 本轮临时 QA 草稿已清理，发布锁已解除，远端标签指向最终提交。

## 历史记录（非发布门）

[5.0.0 检查清单](releases/v5.0.0-checklist.md)、[5.0.0 验证记录](releases/v5.0.0-development.md)、[4.3.9 检查清单](releases/v4.3.9-checklist.md)、[4.3.9 验证记录](releases/v4.3.9-development.md)、[4.3.8 验证记录](releases/v4.3.8-development.md)、[4.3.7 验证记录](releases/v4.3.7-development.md)、[4.3.6 验证记录](releases/v4.3.6-development.md)、[4.3.5 验证记录](releases/v4.3.5-development.md)、[4.3.4 验证记录](releases/v4.3.4-development.md)、[4.3.3 验证记录](releases/v4.3.3-development.md)、[4.3.2 检查清单](releases/v4.3.2-checklist.md)、[4.3.1 检查清单](releases/v4.3.1-checklist.md)、[4.2 检查清单](releases/v4.2-checklist.md)、[4.1 历史清单](releases/v4.1-checklist.md)、[4.0 历史清单](releases/v4.0-checklist.md)。
