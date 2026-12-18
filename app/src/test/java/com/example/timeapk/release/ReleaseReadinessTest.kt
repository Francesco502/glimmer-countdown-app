package com.example.timeapk.release

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory

class ReleaseReadinessTest {
    @Test
    fun repositoryProvidesExecutableWrapperAndSecretFreePullRequestCi() {
        val wrapper = existingFile("gradlew", "../gradlew")
        assertTrue("gradlew must be executable after checkout", wrapper.canExecute())

        val workflow = existingFile(
            ".github/workflows/android-ci.yml",
            "../.github/workflows/android-ci.yml"
        ).readText(Charsets.UTF_8)
        assertTrue(workflow.contains("pull_request:"))
        assertTrue(workflow.contains("contents: read"))
        assertTrue(workflow.contains("actions/checkout@v6"))
        assertTrue(workflow.contains("actions/setup-java@v5"))
        assertTrue(workflow.contains("gradle/actions/setup-gradle@v4"))
        assertTrue(workflow.contains("testDirectDebugUnitTest"))
        assertTrue(workflow.contains("testPlayDebugUnitTest"))
        assertTrue(workflow.contains("compileDirectDebugAndroidTestKotlin"))
        assertTrue(workflow.contains("compilePlayDebugAndroidTestKotlin"))
        assertTrue(workflow.contains("lintDirectRelease"))
        assertTrue(workflow.contains("lintPlayRelease"))
        assertTrue(workflow.contains("assembleDirectDebug"))
        assertTrue(workflow.contains("assemblePlayDebug"))
        assertTrue(workflow.contains("shell: pwsh"))
        assertTrue(workflow.contains("scripts/tests/publish-release-mock-harness.ps1 -Scenario all"))
        assertFalse(workflow.contains("assembleDirectRelease"))
        assertFalse(workflow.contains("GITHUB_TOKEN"))
        assertFalse(workflow.contains("TIMEAPK_KEYSTORE"))
    }

    @Test
    fun versionConfigTargets501() {
        val properties = Properties().apply {
            rootGradlePropertiesFile().inputStream().use(::load)
        }

        assertEquals("41", properties.getProperty("VERSION_CODE"))
        assertEquals("5.0.1", properties.getProperty("VERSION_NAME"))

        val buildFile = appBuildGradleFile().readText(Charsets.UTF_8)
        assertTrue(buildFile.contains("versionCode = versionCodeOverride ?: 41"))
        assertTrue(buildFile.contains("versionName = versionNameOverride ?: \"5.0.1\""))
        assertTrue(buildFile.contains("val versionNameForApk = versionNameOverride ?: \"5.0.1\""))
        assertTrue(buildFile.contains("applicationIdSuffix = \".play\""))
        assertFalse("Play must keep the shared 5.0.1 versionName", buildFile.contains("versionNameSuffix"))
    }

    @Test
    fun launcherSplashAndNotificationUseTheApprovedLogo() {
        val xml = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        fun parse(path: String) = xml.parse(existingFile(path, "../$path")).documentElement
        val android = "http://schemas.android.com/apk/res/android"
        fun org.w3c.dom.Element.children(tag: String) =
            getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element } }
        fun normalizePath(data: String) = data.replace(Regex("""\s+"""), " ").trim()

        val light = parse("docs/brand/glimmer-logo.svg")
        val dark = parse("docs/brand/glimmer-logo-dark.svg")
        val approvedPaths = light.children("path").map { normalizePath(it.getAttribute("d")) }
        assertEquals(2, approvedPaths.size)
        for (name in listOf("ic_launcher_foreground", "ic_launcher_monochrome", "ic_notification_small")) {
            val vector = parse("app/src/main/res/drawable/$name.xml")
            val paths = vector.children("path")
            assertEquals(approvedPaths, paths.map { normalizePath(it.getAttributeNS(android, "pathData")) })
            val expectedFills = if (name == "ic_launcher_foreground") {
                listOf("@color/logo_ink", "@color/logo_celadon")
            } else {
                listOf("#FFFFFF", "#FFFFFF")
            }
            assertEquals(expectedFills, paths.map { it.getAttributeNS(android, "fillColor") })
        }

        for ((folder, master) in listOf("values" to light, "values-night" to dark)) {
            val colors = parse("app/src/main/res/$folder/colors.xml").children("color")
                .associate { it.getAttribute("name") to it.textContent }
            assertEquals(master.children("rect").single().getAttribute("fill"), colors["logo_background"])
            assertEquals(master.children("path").map { it.getAttribute("fill") },
                listOf(colors["logo_ink"], colors["logo_celadon"]))
        }
    }

    @Test
    fun buildUsesKspThatSupportsAgpBuiltInKotlinWithoutCompatibilityFlag() {
        val propertiesFile = rootGradlePropertiesFile()
        val properties = Properties().apply { propertiesFile.inputStream().use(::load) }
        val rootBuild = rootBuildGradleFile().readText(Charsets.UTF_8)

        assertFalse(properties.containsKey("android.disallowKotlinSourceSets"))
        assertTrue(rootBuild.contains("id(\"com.google.devtools.ksp\") version \"2.3.9\""))
    }

    @Test
    fun fullReleaseGateHasStableDaemonMetaspaceBudget() {
        val propertiesText = rootGradlePropertiesFile().readText(Charsets.UTF_8)

        assertTrue(
            "The complete release gate must not exhaust the Gradle daemon metaspace budget",
            propertiesText.contains("-XX:MaxMetaspaceSize=2g")
        )
    }

    @Test
    fun releasePackagingFailsClosedButReleaseLintRemainsSecretFree() {
        val build = appBuildGradleFile().readText(Charsets.UTF_8)

        assertTrue(build.contains("validateReleaseSigning"))
        assertTrue(build.contains("Missing or invalid release signing configuration"))
        assertTrue(build.contains("(?:assemble|bundle).+Release"))
        assertTrue(build.contains("package.+Release(?:Bundle|UniversalApk)?"))
        assertTrue(build.contains("dependsOn(validateReleaseSigning)"))
        assertTrue(build.contains("mustRunAfter(validateReleaseSigning)"))
        assertFalse(build.contains("pre.+ReleaseBuild"))
        assertFalse(build.contains("Release.*"))
        assertFalse(build.contains("taskGraph.whenReady"))
    }

    @Test
    fun directArtifactRenameRequiresSignedSourceAndExactOutput() {
        val build = appBuildGradleFile().readText(Charsets.UTF_8)

        assertTrue(build.contains("glimmer-countdown-${'$'}{versionNameForApk.replace(\".\", \"-\")}"))
        assertTrue(build.contains("Missing signed Direct release APK"))
        assertTrue(build.contains("StandardCopyOption.REPLACE_EXISTING"))
        assertTrue(build.contains("abstract class RenameDirectReleaseApkTask"))
        assertTrue(build.contains("if (source.isFile)"))
        assertTrue(build.contains("target.isFile && target.length() > 0L"))
        assertTrue(build.contains("metadataText.contains(expectedMetadataEntry)"))
    }

    @Test
    fun releaseDocsDeclare501IdentityAndRecognizedPublicationStage() {
        val readme = existingFile("README.md", "../README.md").readText(Charsets.UTF_8)
        val changelog = existingFile("CHANGELOG.md", "../CHANGELOG.md").readText(Charsets.UTF_8)
        val checklist = existingFile(
            "docs/RELEASE_CHECKLIST.md",
            "../docs/RELEASE_CHECKLIST.md"
        ).readText(Charsets.UTF_8)
        val githubGuide = existingFile(
            "docs/GITHUB_AND_RELEASE.md",
            "../docs/GITHUB_AND_RELEASE.md"
        ).readText(Charsets.UTF_8)
        val releaseGuide = existingFile(
            "docs/release_and_update_guide.md",
            "../docs/release_and_update_guide.md"
        ).readText(Charsets.UTF_8)
        val combined = listOf(readme, changelog, checklist, githubGuide, releaseGuide).joinToString("\n")

        val publicationState = Regex("发布状态：([^*\\r\\n]+)").find(checklist)
            ?.groupValues?.get(1)?.trim()
        assertTrue(publicationState in setOf("候选 / 未发布", "已发布"))
        val latestPublicVersion = if (publicationState == "已发布") "5.0.1" else "5.0.0"

        assertTrue(readme.contains("拾光（Glimmer）5.0.1"))
        assertTrue(readme.contains("最新公开版本为 `$latestPublicVersion`"))
        assertTrue(readme.contains("releases/tag/v$latestPublicVersion"))
        assertTrue(changelog.contains("## [4.0] - 2026-07-20"))
        assertTrue(changelog.contains("## [4.1] - 2026-10-10"))
        val changelogStatus = if (publicationState == "已发布") "\\d{4}-\\d{2}-\\d{2}" else "未发布"
        assertTrue(Regex("(?m)^## \\[5\\.0\\.1\\] - $changelogStatus\\r?$").containsMatchIn(changelog))
        assertTrue(checklist.contains("# 发布检查清单（v5.0.1）"))
        listOf(readme, githubGuide, releaseGuide).forEach { document ->
            assertFalse(document.contains("最新公开版本仍为 3.17"))
            assertFalse(document.contains("4.0 尚未发布"))
        }
        assertTrue(combined.contains("versionCode=41"))
        assertFalse(githubGuide.contains("5.0.1-play"))
        assertFalse(releaseGuide.contains("5.0.1-play"))
        assertTrue(combined.contains("glimmer-countdown-5-0-1.apk"))
        assertTrue(combined.contains("预览宽度 / 预览高度"))
        assertTrue(combined.contains("无可写系统日历"))
        assertFalse(combined.contains("小组件 2x2、3x3、4x2 模板"))

        val script = existingFile(
            "scripts/publish-release.ps1",
            "../scripts/publish-release.ps1"
        ).readText(Charsets.UTF_8)

        assertTrue(script.contains("Publish the direct APK to GitHub Release"))
        assertTrue(script.contains("publish-release.ps1 -Tag"))
        assertTrue(script.contains("Unable to resolve VERSION_NAME"))
        assertTrue(script.contains("does not match VERSION_NAME"))
        assertFalse(script.contains("${'$'}fallback = '3.17'"))
        assertFalse(script.contains("Upload-ReleaseAsset `\n    -Release ${'$'}release `\n    -AssetName ${'$'}aabName"))
        assertFalse(script.contains("ERROR: AAB not found"))
    }

    @Test
    fun releaseDocsRequireImmutableTagAndLockedOwnedDraftPublication() {
        val githubGuide = existingFile(
            "docs/GITHUB_AND_RELEASE.md",
            "../docs/GITHUB_AND_RELEASE.md"
        ).readText(Charsets.UTF_8)
        val releaseGuide = existingFile(
            "docs/release_and_update_guide.md",
            "../docs/release_and_update_guide.md"
        ).readText(Charsets.UTF_8)
        val combined = "$githubGuide\n$releaseGuide"

        assertTrue(combined.contains("最终发布 commit"))
        assertTrue(combined.contains("本地与远端 tag 解引用后的 commit"))
        assertTrue(combined.contains("ownership marker"))
        assertTrue(combined.contains("Git ref 锁"))
        assertTrue(combined.contains("残留锁"))
        assertTrue(combined.contains("GitHub Contents: write"))
        assertTrue(combined.contains("GLIMMER_RELEASE_CERT_SHA256"))
        assertTrue(combined.contains("ANDROID_HOME"))
        assertTrue(combined.contains("GITHUB_TOKEN"))
        assertTrue(combined.contains("size、digest、下载 URL"))
        assertTrue(combined.contains("最终 GET"))
        assertTrue(combined.contains("唯一官方资产为"))
        assertTrue(combined.contains("任何其他附件夹带"))
        assertFalse(combined.contains("git tag -fa"))
        assertFalse(combined.contains("git push origin v4.2.4 --force"))
        assertFalse(combined.contains("自动更新已存在的 GitHub Release"))
        assertFalse(combined.contains("自动替换同名 Direct APK 资产"))
    }

    @Test
    fun releaseDocsRequireFreshTagBoundBuildAndSafeCredentialFlow() {
        val documents = listOf(
            existingFile("README.md", "../README.md"),
            existingFile("CHANGELOG.md", "../CHANGELOG.md"),
            existingFile("docs/GITHUB_AND_RELEASE.md", "../docs/GITHUB_AND_RELEASE.md"),
            existingFile("docs/RELEASE_CHECKLIST.md", "../docs/RELEASE_CHECKLIST.md"),
            existingFile("docs/release_and_update_guide.md", "../docs/release_and_update_guide.md"),
        ).associateWith { it.readText(Charsets.UTF_8) }
        val combined = documents.values.joinToString("\n")
        val githubGuide = documents.entries.single { it.key.name == "GITHUB_AND_RELEASE.md" }.value
        val releaseGuide = documents.entries.single { it.key.name == "release_and_update_guide.md" }.value

        listOf(githubGuide, releaseGuide).forEach { guide ->
            val cleanCommit = guide.indexOf("最终代码与发布文档已提交，且工作区干净")
            val immutableTag = guide.indexOf("创建并推送不可变的 exact tag")
            val freshBuild = guide.indexOf("从该 tag 对应 commit 的工作树重新正式签名构建")
            val verify = guide.indexOf("验证签名、精确证书指纹与 SHA-256")
            val credentials = guide.indexOf("准备安全凭据环境")
            val publish = guide.indexOf("运行发布脚本")
            assertTrue(cleanCommit >= 0)
            assertTrue(cleanCommit < immutableTag)
            assertTrue(immutableTag < freshBuild)
            assertTrue(freshBuild < verify)
            assertTrue(verify < credentials)
            assertTrue(credentials < publish)
            assertTrue(guide.contains("不得复用旧构建产物"))
            assertTrue(guide.contains("gh auth login"))
            assertTrue(guide.contains("gh auth token"))
            assertTrue(guide.contains("CI"))
        }

        assertTrue(combined.contains("删除 owned draft 中的所有旧资产"))
        assertTrue(combined.contains("整个 Release 只保留唯一的 exact Direct APK"))
        assertTrue(combined.contains("唯一官方资产为 Direct APK"))
        assertFalse(Regex("(?m)\\${'$'}env:GITHUB_TOKEN\\s*=").containsMatchIn(combined))
        assertFalse(combined.contains("不写入命令历史"))
    }

    @Test
    fun v501OfficialReleaseContractIsGithubOnlyWithDirectApkAndFreshScreenshots() {
        val readme = existingFile("README.md", "../README.md").readText(Charsets.UTF_8)
        val changelog = existingFile("CHANGELOG.md", "../CHANGELOG.md").readText(Charsets.UTF_8)
        val checklist = existingFile(
            "docs/RELEASE_CHECKLIST.md",
            "../docs/RELEASE_CHECKLIST.md"
        ).readText(Charsets.UTF_8)
        val githubGuide = existingFile(
            "docs/GITHUB_AND_RELEASE.md",
            "../docs/GITHUB_AND_RELEASE.md"
        ).readText(Charsets.UTF_8)
        val releaseGuide = existingFile(
            "docs/release_and_update_guide.md",
            "../docs/release_and_update_guide.md"
        ).readText(Charsets.UTF_8)

        listOf(readme, checklist, githubGuide, releaseGuide).forEach { document ->
            assertTrue(document.contains("唯一正式发布渠道：GitHub Release"))
            assertTrue(document.contains("glimmer-countdown-5-0-1.apk"))
            assertTrue(document.contains("Play flavor 仅保留用于兼容性与开发回归"))
        }
        assertTrue(checklist.contains("历史记录（非发布门）"))
        assertTrue(changelog.contains("历史记录（非发布门）"))
        assertTrue(readme.contains("docs/screenshots/4.0"))
        assertTrue(readme.contains("v4.0 历史截图"))
        assertTrue(readme.contains("v4.1 历史截图"))
        assertTrue(readme.contains("本轮不将这些截图视为发布证据"))
        assertTrue(readme.contains("同一最终候选与新鲜构建"))
        assertTrue(checklist.contains("所有通过结果必须来自本版新鲜执行，并绑定源码 revision、构建、设备和原始报告"))

        val finalActions = checklist.substringAfter("## 六、发布动作")
        assertFalse(finalActions.contains("Play Console"))
        assertFalse(finalActions.contains("Play AAB"))
        assertFalse(finalActions.contains("Play 渠道"))
        assertTrue(finalActions.contains("Release 仅含 `glimmer-countdown-5-0-1.apk`"))

        listOf(readme, githubGuide, releaseGuide).forEach { officialGuide ->
            assertFalse(officialGuide.contains("Play Console"))
            assertFalse(officialGuide.contains("app-play-release.aab"))
            assertFalse(officialGuide.contains("bundlePlayRelease"))
            assertFalse(officialGuide.contains("assemblePlayRelease"))
        }
        assertTrue(githubGuide.contains("10/10"))
        assertFalse(githubGuide.contains("必须看到 5/5"))
        assertTrue(githubGuide.contains("output-metadata.json"))
        assertTrue(githubGuide.contains("`aapt`"))
        assertTrue(releaseGuide.contains("工作区存在 tracked / untracked 改动时拒绝发布"))
    }

    @Test
    fun releaseChecklistSeparates501EvidenceFromHistoricalResults() {
        val checklist = existingFile(
            "docs/RELEASE_CHECKLIST.md",
            "../docs/RELEASE_CHECKLIST.md"
        ).readText(Charsets.UTF_8)

        assertTrue(checklist.contains("releases/v5.0.0-checklist.md"))
        assertTrue(checklist.contains("releases/v5.0.0-development.md"))
        assertTrue(checklist.contains("releases/v4.3.9-checklist.md"))
        assertTrue(checklist.contains("releases/v4.3.9-development.md"))
        assertTrue(checklist.contains("releases/v4.3.8-development.md"))
        assertTrue(checklist.contains("releases/v4.3.7-development.md"))
        assertTrue(checklist.contains("releases/v4.3.6-development.md"))
        assertTrue(checklist.contains("releases/v4.1-checklist.md"))
        assertTrue(checklist.contains("releases/v4.0-checklist.md"))
        assertTrue(checklist.contains("旧测试、旧截图和旧真机豁免均不延续到本版"))
        assertTrue(checklist.contains("未知、未执行和失败不能勾选"))
        assertTrue(checklist.contains("5.0.1 变更要求对照表"))
        assertTrue(checklist.contains("源码 revision"))
        assertTrue(checklist.contains("APK 文件和设备安装包须互相对应"))
        assertTrue(checklist.contains("3b7cb426a82664f891c69511cc2505b67128c8503664639f297291da4ea903ca"))
        assertFalse(checklist.contains("发布负责人于 2026-07-20 明确豁免"))
        val archived42 = existingFile("docs/releases/v4.2-checklist.md", "../docs/releases/v4.2-checklist.md")
            .readText(Charsets.UTF_8)
        assertTrue(archived42.contains("# 发布检查清单（v4.2）"))
        assertTrue(archived42.contains("发布状态：已发布"))
        assertTrue(archived42.contains("f0937448efa02232d5c6b1d47c531d50cad0797e"))
        assertTrue(archived42.contains("7fe9673e4b3a85f4152c1e5786f8a221779a95fc56578f9c93b660b4e9019e74"))
    }

    @Test
    fun archived41ChecklistRetainsVerifiedPublication() {
        val checklist = existingFile(
            "docs/releases/v4.1-checklist.md",
            "../docs/releases/v4.1-checklist.md"
        ).readText(Charsets.UTF_8)

        assertTrue(checklist.contains("# 发布检查清单（v4.1）"))
        assertTrue(checklist.contains("发布状态：已发布"))
        assertTrue(checklist.contains("6c52a3a0e7f495e015f12c035ea94bd614fc2813"))
        assertTrue(checklist.contains("8fbeee7590f89104995ecce98769842dc2a75cf84d8641efd6a0c7b67619e5b4"))
        assertTrue(checklist.contains("Release 仅含 `glimmer-countdown-4-1.apk`"))
        assertTrue(checklist.contains("releases/v4.0-checklist.md"))
    }

    @Test
    fun archived40ChecklistRetainsVerifiedPublicationAndHistoricalWaiver() {
        val checklist = existingFile(
            "docs/releases/v4.0-checklist.md",
            "../docs/releases/v4.0-checklist.md"
        ).readText(Charsets.UTF_8)
        val publisherHarness = existingFile(
            "scripts/tests/publish-release-mock-harness.ps1",
            "../scripts/tests/publish-release-mock-harness.ps1"
        ).readText(Charsets.UTF_8)
        val githubGuide = existingFile(
            "docs/GITHUB_AND_RELEASE.md",
            "../docs/GITHUB_AND_RELEASE.md"
        ).readText(Charsets.UTF_8)

        assertTrue(checklist.contains("临时签名配置"))
        assertTrue(checklist.contains("候选提交使用与线上 v3.17 相同的正式发布证书"))
        assertTrue(checklist.contains("最终 APK 已从不可变 `v4.0` tag 对应 commit 新鲜构建"))
        assertTrue(checklist.contains("Direct / Play 各 410 项通过"))
        assertTrue(checklist.contains("- [x] Direct Debug APK 包含 `REQUEST_INSTALL_PACKAGES`"))
        assertTrue(checklist.contains("- [x] 使用正式发布证书重复完整构建、签名、权限"))
        assertTrue(checklist.contains("证书与线上 v3.17 一致"))
        assertTrue(checklist.contains("保留数据原地升级"))
        assertTrue(checklist.contains("AAB 已通过 bundletool 生成与安装测试"))
        assertTrue(checklist.contains("PowerShell 脚本运行（2026-07-17）"))
        assertTrue(checklist.contains("5/5 场景通过"))
        assertTrue(checklist.contains("GitHub Release `v4.0` 于 2026-07-20 正式公开"))
        assertTrue(checklist.contains("5e9c544ffa15d8485a0ed272ba91805f7080feb9"))
        assertTrue(checklist.contains("f45afe96cbc6602e539e9300c424a56f4e9488bcab3ec69e0a91ce56069c7543"))
        assertTrue(checklist.contains("- [x] publisher 隔离 PowerShell 状态机 10/10 通过"))
        assertTrue(publisherHarness.contains("'Signer #1'"))
        assertTrue(publisherHarness.contains("'V2 Signer:'"))
        assertTrue(publisherHarness.contains("certificate SHA-256 digest:"))
        assertTrue(publisherHarness.contains("releases/download/untagged-mock/"))
        assertTrue(publisherHarness.contains("'lock-contention'"))
        assertTrue(publisherHarness.contains("'owned-draft'"))
        assertTrue(publisherHarness.contains("'failure-cleanup'"))
        assertTrue(publisherHarness.contains("'residual-lock'"))
        assertTrue(publisherHarness.contains(". ${'$'}publisherPath"))
        assertTrue(githubGuide.contains("--network none"))
        assertTrue(checklist.contains("- [ ] 冷启动、首页滚动、月历切换、详情与设置导航"))
        assertTrue(checklist.contains("从该 tag 对应 commit 的工作树重新正式签名构建"))
        assertTrue(checklist.contains("发布后重新下载并安装线上 APK"))
        assertTrue(checklist.contains("Backup / restore smoke"))
        assertTrue(checklist.contains("筛选后的真实拖拽"))
        assertTrue(checklist.contains("真机：未检查"))
        assertTrue(checklist.contains("发布负责人于 2026-07-20 明确豁免"))
        assertTrue(checklist.contains("API 37"))
        assertFalse(checklist.contains("Android 17"))
        assertTrue(checklist.contains("创建并推送不可变的 exact `v4.0` tag"))
        assertTrue(checklist.contains("Release 仅含 `glimmer-countdown-4-0.apk`"))
    }

    @Test
    fun songTypographyUsesBundledNotoSerifFont() {
        val source = mainSource("ui/theme/Type.kt").readText(Charsets.UTF_8)

        assertTrue(source.contains("R.font.glimmer_serif"))
        bundledFontFiles.forEach { assertTrue(fontResource(it).isFile) }
        assertFalse(fontResourcePath("noto_serif_sc.ttf").exists())
        assertFalse(fontResourcePath("zcool_xiaowei_regular.ttf").exists())
        assertFalse(fontResourcePath("noto_sans_sc.ttf").exists())
        assertTrue(source.contains("Font("))
        assertFalse(source.contains("If a licensed Song-style font is bundled later"))
    }

    @Test
    fun bundledFontResourcesStayWithinReleaseBudget() {
        val fontBytes = bundledFontFiles.map(::fontResource).sumOf { it.length() }

        assertTrue(
            "Bundled font resources are too large: $fontBytes bytes",
            fontBytes <= 8_000_000
        )
    }

    @Test
    fun playFlavorRemovesDirectApkUpdateCapability() {
        val buildFile = appBuildGradleFile().readText(Charsets.UTF_8)
        assertTrue(buildFile.contains("buildConfigField(\"boolean\", \"DIRECT_APK_UPDATES_ENABLED\", \"true\")"))
        assertTrue(buildFile.contains("buildConfigField(\"boolean\", \"DIRECT_APK_UPDATES_ENABLED\", \"false\")"))

        val playManifest = existingFile(
            "src/play/AndroidManifest.xml",
            "app/src/play/AndroidManifest.xml"
        ).readText(Charsets.UTF_8)
        assertTrue(playManifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue(playManifest.contains("tools:node=\"remove\""))
    }

    @Test
    fun updateCheckerIsSelectedByChannelCapability() {
        val appSource = mainSource("TimeApplication.kt").readText(Charsets.UTF_8)
        val factorySource = mainSource("update/UpdateCheckerFactory.kt").readText(Charsets.UTF_8)

        assertTrue(appSource.contains("UpdateCheckerFactory.create()"))
        assertFalse(appSource.contains("GitHubReleaseUpdateChecker()"))
        assertTrue(factorySource.contains("BuildConfig.DIRECT_APK_UPDATES_ENABLED"))
        assertTrue(factorySource.contains("GitHubReleaseUpdateChecker()"))
        assertTrue(factorySource.contains("StubUpdateChecker()"))
    }

    @Test
    fun aboutScreenHidesManualUpdateCheckForPlayChannel() {
        val source = com.example.timeapk.SettingsSourceFiles.combined()
        val about = source.substringAfter("fun AboutSettingsContent(")
        val controls = about.substringAfter("text = stringResource(R.string.settings_about_version")

        assertTrue(about.contains("fun startUpdateCheck()"))
        assertTrue(controls.contains("if (directApkUpdatesEnabled)"))
        val manualActionIndex = controls.indexOf("R.string.settings_check_update")
        val directGateIndex = controls.lastIndexOf("if (directApkUpdatesEnabled) {", manualActionIndex)
        val directClickIndex = controls.indexOf("onClick = { startUpdateCheck() }", manualActionIndex)
        val managedStoreIndex = controls.indexOf("R.string.settings_updates_managed_by_store")
        assertTrue(directGateIndex in 0 until manualActionIndex)
        assertTrue(directClickIndex in (manualActionIndex + 1) until managedStoreIndex)
        assertTrue(
            controls.contains(
                "} else {\n            Text(\n                " +
                    "text = stringResource(R.string.settings_updates_managed_by_store)"
            )
        )
    }

    @Test
    fun composeEntryPointsStartWithStoredDefaultSongFontPreset() {
        listOf(
            mainSource("MainActivity.kt"),
            mainSource("widget/WidgetConfigActivity.kt")
        ).forEach { sourceFile ->
            val source = sourceFile.readText(Charsets.UTF_8)
            assertTrue(sourceFile.path, source.contains("DEFAULT_FONT_PRESET"))
            assertTrue(
                sourceFile.path,
                source.contains("fontPresetFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_FONT_PRESET)")
            )
            assertFalse(sourceFile.path, source.contains("fontPresetFlow.collectAsState(initial = 0)"))
        }
    }

    @Test
    fun mainActivityUsesLocaleMirrorWithoutRunBlocking() {
        val main = mainSource("MainActivity.kt").readText()
        assertFalse(main.contains("runBlocking"))
        assertTrue(main.contains("LocalePreferenceMirror.read(newBase)"))
        assertTrue(main.contains("migrateLocaleMirror"))
        val prefs = mainSource("data/UserPreferencesRepository.kt").readText()
        val setter = prefs.substringAfter("suspend fun setLanguageMode")
            .substringBefore("suspend fun setDateFormatMode")
        assertTrue(setter.contains("LocalePreferenceMirror.write"))
    }

    @Test
    fun localeMirrorUsesCoreEditExtensionWithoutRawEditorChain() {
        val mirror = mainSource("LocalePreferenceMirror.kt").readText()

        assertTrue(mirror.contains("import androidx.core.content.edit"))
        assertTrue(mirror.contains(".edit(commit = false) {"))
        assertFalse(mirror.contains(".edit()\n            .putInt(KEY, mode)\n            .apply()"))
    }

    @Test
    fun nativeSplashAssetsRemainConfiguredWithoutComposeSplashRoute() {
        val timeAppSource = mainSource("TimeApp.kt").readText(Charsets.UTF_8)
        assertTrue(timeAppSource.contains("val startDestination = Routes.Home"))
        assertFalse(timeAppSource.contains("Routes.Splash"))
        assertFalse(timeAppSource.contains("SplashScreen"))
        assertFalse(File(mainSourceRoot(), "ui/splash/SplashScreen.kt").exists())

        val splashBackground = existingFile(
            "src/main/res/drawable/splash_background.xml",
            "app/src/main/res/drawable/splash_background.xml"
        ).readText(Charsets.UTF_8)
        assertTrue(splashBackground.contains("android:drawable=\"@drawable/ic_launcher_foreground\""))

        val android12Theme = existingFile(
            "src/main/res/values-v31/themes.xml",
            "app/src/main/res/values-v31/themes.xml"
        ).readText(Charsets.UTF_8)
        assertTrue(android12Theme.contains("android:windowSplashScreenAnimatedIcon"))
        assertTrue(android12Theme.contains("@drawable/ic_launcher_foreground"))

        val adaptiveIcon = existingFile(
            "src/main/res/drawable-anydpi/ic_launcher.xml",
            "app/src/main/res/drawable-anydpi/ic_launcher.xml"
        ).readText(Charsets.UTF_8)
        assertTrue(adaptiveIcon.contains("<monochrome android:drawable=\"@drawable/ic_launcher_monochrome\""))
        assertTrue(existingFile("src/main/res/drawable/ic_launcher_monochrome.xml", "app/src/main/res/drawable/ic_launcher_monochrome.xml").isFile)
        assertTrue(existingFile("src/main/res/drawable/ic_launcher_foreground.xml", "app/src/main/res/drawable/ic_launcher_foreground.xml").isFile)
    }

    @Test
    fun eventEntryRequestsNotificationPermissionThroughCompatHelper() {
        val source = com.example.timeapk.EventEntrySourceFiles.combined()

        assertTrue(source.contains("notificationRuntimePermissionName()"))
        assertFalse(source.contains("Manifest.permission.POST_NOTIFICATIONS"))
    }

    @Test
    fun notificationDeepLinksNavigateHomeBeforeShowingDetailOverlay() {
        val source = mainSource("TimeApp.kt").readText(Charsets.UTF_8)
        val launchBlock = source.substringAfter("LaunchedEffect(initialOpenEventId)")
            .substringBefore("val startDestination")

        assertTrue(launchBlock.contains("navController.navigate(Routes.Home)"))
        assertTrue(launchBlock.contains("launchSingleTop = true"))
        assertTrue(launchBlock.contains("selectedEventIdForDetail = id"))
    }

    @Test
    fun mainKotlinSourcesDoNotContainKnownMojibakeMarkers() {
        val markers = listOf("锛", "鎻", "閲", "鍒", "歊", "绯荤", "堕棿", "�")
        val offenders = mainSourceRoot()
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .mapNotNull { file ->
                val content = file.readText(Charsets.UTF_8)
                val marker = markers.firstOrNull(content::contains)
                marker?.let { "${file.relativeTo(mainSourceRoot()).path}: $it" }
            }
            .toList()

        assertTrue("Mojibake markers found: $offenders", offenders.isEmpty())
    }

    @Test
    fun backupRulesIncludeRoomDataStoresAndEventImagesForCloudAndTransfer() {
        val expectedIncludes = listOf(
            "database" to "event_database",
            "database" to "event_database-wal",
            "database" to "event_database-shm",
            "file" to "datastore/",
            "file" to "event_images/"
        )
        val documentBuilder = javax.xml.parsers.DocumentBuilderFactory
            .newInstance()
            .newDocumentBuilder()

        fun directChildren(
            parent: org.w3c.dom.Element,
            tagName: String
        ): List<org.w3c.dom.Element> {
            return (0 until parent.childNodes.length)
                .map(parent.childNodes::item)
                .filterIsInstance<org.w3c.dom.Element>()
                .filter { it.tagName == tagName }
        }

        fun directIncludes(parent: org.w3c.dom.Element): List<Pair<String, String>> {
            return directChildren(parent, "include")
                .map { it.getAttribute("domain") to it.getAttribute("path") }
        }

        fun singleDirectChild(
            parent: org.w3c.dom.Element,
            tagName: String
        ): org.w3c.dom.Element {
            return directChildren(parent, tagName).single()
        }

        val legacyRoot = documentBuilder.parse(existingFile(
            "src/main/res/xml/backup_rules.xml",
            "app/src/main/res/xml/backup_rules.xml"
        )).documentElement
        assertEquals("full-backup-content", legacyRoot.tagName)
        assertEquals(expectedIncludes, directIncludes(legacyRoot))

        val modernRoot = documentBuilder.parse(existingFile(
            "src/main/res/xml/data_extraction_rules.xml",
            "app/src/main/res/xml/data_extraction_rules.xml"
        )).documentElement
        assertEquals("data-extraction-rules", modernRoot.tagName)

        val cloudBackup = singleDirectChild(modernRoot, "cloud-backup")
        val deviceTransfer = singleDirectChild(modernRoot, "device-transfer")
        assertEquals("true", cloudBackup.getAttribute("disableIfNoEncryptionCapabilities"))
        assertEquals(expectedIncludes, directIncludes(cloudBackup))
        assertEquals(expectedIncludes, directIncludes(deviceTransfer))
    }

    private fun rootGradlePropertiesFile(): File {
        return existingFile("gradle.properties", "../gradle.properties")
    }

    private fun rootBuildGradleFile(): File {
        return existingFile("../build.gradle.kts", "build.gradle.kts")
    }

    private fun appBuildGradleFile(): File {
        return listOf(File("build.gradle.kts"), File("app/build.gradle.kts"))
            .firstOrNull { file ->
                file.exists() && file.readText(Charsets.UTF_8).contains("com.android.application")
            }
            ?: error("Missing app build.gradle.kts")
    }

    private fun mainSource(relative: String): File {
        return existingFile("src/main/java/com/example/timeapk/$relative", "app/src/main/java/com/example/timeapk/$relative")
    }

    private fun mainSourceRoot(): File {
        return existingFile("src/main/java/com/example/timeapk", "app/src/main/java/com/example/timeapk")
    }

    private val bundledFontFiles = listOf(
        "glimmer_serif.ttf",
        "glimmer_xiaowei_regular.ttf"
    )

    private fun fontResource(name: String): File {
        return fontResourcePath(name).takeIf(File::exists) ?: error("Missing font resource: $name")
    }

    private fun fontResourcePath(name: String): File {
        val direct = File("src/main/res/font/$name")
        return if (direct.parentFile?.exists() == true) {
            direct
        } else {
            File("app/src/main/res/font/$name")
        }
    }

    private fun existingFile(vararg paths: String): File {
        return paths.map(::File).firstOrNull(File::exists) ?: error("Missing file: ${paths.joinToString()}")
    }
}
