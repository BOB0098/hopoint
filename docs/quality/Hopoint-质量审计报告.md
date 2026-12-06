# Hopoint 质量审计报告（阶段一：仓库现状审计）

| 项目 | 内容 |
|---|---|
| 任务编号 | WB-QA-2026-01 / 阶段一 |
| 审计对象 | `BOB0098/hopoint`，默认分支 `hopoint`（受保护） |
| 审计 Commit | `58d604ea6c17f5f21c701b5a8491adbed2fe4c78`（2026-12-06 09:09 UTC，"release: bump version to 1.0.8"） |
| 审计时间 | 2026-12-06 17:35 GMT+8（09:35 UTC） |
| 审计方式 | 只读浅克隆 + 源码审阅 + Gradle 可行性实测 + GitHub API 核对 |
| 审计人 | WorkBuddy（主开发/自动化架构师角色） |
| 独立复核 | Muse（待） |

> 纪律声明：本次**未修改任何仓库文件、未创建分支、未提交 PR、未安装任何工具**。
> 重要提示：交接文档称 1.0.8 在分支 `feature/latency-lifecycle-fixes @ 25daef5` 发布中——**与仓库实际状态不符**。实测默认分支 `hopoint` HEAD 已是 `58d604ea`（含 `fb60092` lifecycle 修复），1.0.8 已合并主线。本报告一律以仓库实际状态为准。

---

## 1. 总体结论

Hopoint 是一个**单测资产非常丰富、但缺乏真机/UI 自动化与静态分析工具链**的 Android 客户端。

- 正面：约 106 个 Kotlin 测试类 + Paparazzi 金图（8 张）+ Go differential 测试；`test.yml` 已在 PR 和主分支 push 上运行全量单测 + go test；MIT 许可证与第三方声明较完整。
- 核心缺口：
  1. **无 `androidTest`（instrumented）目录、无 Maestro、无真机/模拟器 E2E**——任务书第三阶段的 UI 自动化能力为零。
  2. **无 detekt、无独立 Android Lint 配置、无依赖扫描、无 CodeQL/Semgrep**——静态分析与安全扫描缺失。
  3. 交接文档与实际仓库状态脱节（见上文），存在"文档滞后于代码"的工程治理风险。
  4. 一处供应链合规声明错误：`THIRD_PARTY_NOTICES.md` 记录的 libXray AAR SHA-256 与实际打包文件不符。
- 问题统计：**P2×2、P3×2、潜在风险×5**。
- 未覆盖：本地无 JDK 21（当前 JDK 20）、无 Android SDK、无 adb/emulator；x86_64 沙箱无法安装 arm64 APK。**本次未能实际执行 Hopoint 单测**——这是客观盲区，必须明说。
- 最终结论：**检测不充分，暂时无法判断运行时质量**；静态审计结论为**存在一般问题，建议修复后发布**。

## 2. 技术栈与架构

| 维度 | 实测结果 | 证据 |
|---|---|---|
| 语言/框架 | Kotlin + Jetpack Compose；AGP 9.5.1；Gradle 9.9.1；Kotlin Compose 插件 2.4.21 | `build.gradle.kts`、`gradle-wrapper.properties` |
| JDK | CI 用 JDK 21（本地仅 JDK 20 → 本地不可构建） | `test.yml:25-29`、`java -version` |
| SDK | compileSdk `release(37).minorApiLevel=1`（即 `platforms;android-37.1` preview，需 `--channel=1`）；minSdk 26；targetSdk 35 | `app/build.gradle.kts:21-37`、`test.yml:42-51` |
| 架构 | 单 module `:app` + `go-core`（Go 差分测试）+ `tailscale-bridge`(JNI) + `xray-patches`；Xray 单内核 | `settings.gradle.kts`、目录结构 |
| 包名 | `applicationId=io.github.bob0098.nodepick`；`namespace=com.mallocgfw.app` | `app/build.gradle.kts:20,33` |
| ABI | 仅 `arm64-v8a` | `app/build.gradle.kts:45-47` |
| 规模 | 405 tracked files；148 个 main Kotlin；106 个 test Kotlin；3 个 Go 文件 | `git ls-files` |
| 签名 | release 用未入库的 `keystore.properties`；CI 用临时 key；v1/v2/v3 签名 | `app/build.gradle.kts:55-74`、`build-apk.yml:53-69` |

## 3. 已有测试框架与覆盖

| 测试层 | 现状 | 证据 |
|---|---|---|
| 单元/逻辑测试 | 106 个测试类，覆盖 model/xray/ui/stats/sync/mcp/core 等 | `app/src/test/java/**` |
| 截图回归 | Paparazzi 2.0.0-alpha05.1，8 张金图（home/launch/onboarding/rules/settings/nodes 等，明/暗主题） | `app/src/test/snapshots/images/` |
| Go 差分测试 | `go-core/outbound_test.go`，`test.yml` 中 `go test ./...` | `go-core/`、`test.yml:76-78` |
| CI | `test.yml`：PR + push(hopoint) + dispatch → `testDebugUnitTest` + `go test` | `.github/workflows/test.yml` |
| 其他 workflow | `build-apk.yml`（dispatch + push fix 分支）、`release-official.yml`（dispatch）、`record-goldens.yml`（dispatch） | `.github/workflows/` |
| **androidTest / Maestro / detekt / lint 配置** | **无** | `git ls-files \| grep -iE 'androidTest\|maestro\|detekt\|lint'` → 无匹配 |

### 实测基准

| 命令 | 结果 |
|---|---|
| `./gradlew :app:testDebugUnitTest --dry-run` | **未能执行**：本地 JDK 20（CI 要求 21）、无 ANDROID_HOME/Android SDK，Gradle 发行版下载 SSL 中断 |
| 单测实际通过数 | **未知（本次无法验证）**——须在阶段二用符合要求的构建环境（JDK 21 + SDK）执行，不得采信文档自述的"728 测试 0 失败" |

## 4. BUG 明细清单

### BUG-H-001

```
BUG编号：      BUG-H-001
问题名称：      libXray AAR 的 SHA-256 声明与实际打包文件不符
问题等级：      P2（供应链合规声明错误；发布/许可审计会拿到错误摘要）
所属模块：      THIRD_PARTY_NOTICES.md / 依赖供应链
问题描述：      THIRD_PARTY_NOTICES.md 第 27 行声明 Packaged AAR SHA-256 为 a8ed8083…，
               而仓库实际打包的 app/libs/libXray.aar 实测 SHA-256 为
               a73026a0f5b9d842c6709fc4e96f9a1b1355fd05ebd4562dbcf5f0b4eddd2c66（12,224,539 字节）。
触发条件：      按 THIRD_PARTY_NOTICES 声称的哈希校验 AAR；或合规审计比对
复现步骤：      1. sha256sum app/libs/libXray.aar → a73026a0…
                2. grep 'Packaged AAR SHA' THIRD_PARTY_NOTICES.md → a8ed8083…
                3. 两者不一致
预期结果：      声明哈希与实际文件一致
实际结果：      不一致（a8ed8083… vs a73026a0…）
问题原因：      交接文档明确指出当前使用 libXray-0003 补丁版（哈希 a73026a0…），
               说明 AAR 被替换为补丁版后，合规声明文件未同步更新。
证据及代码位置：THIRD_PARTY_NOTICES.md:27；app/libs/libXray.aar（实测 sha256sum）
影响范围：      许可证合规、发布可复现性、供应链完整性校验
修复建议：      阶段二处理：核实补丁版来源与许可，将 THIRD_PARTY_NOTICES.md 更新为实际哈希
               并说明补丁内容；或在 README/RELEASE 增加 AAR 哈希校验步骤。
               注意：不得在未核实补丁来源前直接改哈希"对上数字"。
验证方法：      sha256sum 与文档一致；CI 增加 AAR 哈希校验步骤。
当前状态：      已确认
```

### BUG-H-002

```
BUG编号：      BUG-H-002
问题名称：      build-apk.yml 产物文件名硬编码为旧版本 1.0.1
问题等级：      P3（CI 产物命名陈旧，易误导下载者）
所属模块：      CI / .github/workflows/build-apk.yml
问题描述：      build-apk.yml 第 90/91/97/99 行把产物命名为 Hopoint-1.0.1-arm64.apk，
               而 app/build.gradle.kts 版本已是 1.0.8（versionCode 10008）。
触发条件：      手动运行 build-apk workflow 或使用其产物
复现步骤：      1. grep -rn '1.0.1' .github/workflows/ → build-apk.yml 四处
                2. 对照 app/build.gradle.kts versionName=1.0.8
预期结果：      产物名与 versionName 一致或由构建动态生成
实际结果：      产物名停留在 1.0.1
问题原因：      早期 workflow 未随版本更新
证据及代码位置：.github/workflows/build-apk.yml:90,91,97,99；app/build.gradle.kts:37
影响范围：      CI 产物标识；下载者可能误装旧版命名包
修复建议：      阶段二处理：从 gradle 读取 versionName 动态命名，或至少更新为当前版本。
验证方法：      运行 workflow 后检查产物文件名与 SHA256SUMS.txt 一致。
当前状态：      已确认
```

### BUG-H-003

```
BUG编号：      BUG-H-003
问题名称：      交接文档与实际仓库状态脱节
问题等级：      P3（工程治理风险：AI/开发者依据错误上下文决策）
所属模块：      项目文档 / 交接
问题描述：      交接文档称 1.0.8 在分支 feature/latency-lifecycle-fixes @ 25daef5 发布中、
               主线头 41eeaefb（1.0.7）。实测：默认分支 hopoint HEAD=58d604ea（1.0.8），
               分支列表中不存在 feature/latency-lifecycle-fixes，lifecycle 修复 fb60092 已合并主线。
触发条件：      接手者按文档执行发布/审计
复现步骤：      1. 文档声称 vs git ls-remote / GitHub API 核对 → 不一致
预期结果：      交接文档反映真实状态
实际结果：      文档滞后一个版本
问题原因：      1.0.8 发布完成后未按约定"在文档补记主线头/字节数/SHA-256"
证据及代码位置：交接文档（用户提供）；GitHub API 实测分支与提交
影响范围：      交接、发布决策、Muse 复核依据
修复建议：      阶段二处理：更新 docs/quality/AI-HANDOFF.md 为权威状态源，标注 commit 与核对时间。
验证方法：      AI-HANDOFF.md 记录的 HEAD 与 git rev-parse 一致。
当前状态：      已确认
```

## 5. 风险分析（潜在风险，非已确认缺陷）

| 编号 | 风险 | 依据 | 建议验证 |
|---|---|---|---|
| H-R1 | 无 androidTest/Maestro，页面切换、后台恢复、权限、网络恢复等真机行为无自动化覆盖 | 目录检查 | 阶段三按任务书接入 Maestro |
| H-R2 | compileSdk 使用 preview 包 `platforms;android-37.1`，上游变动可能导致 CI 突发失败 | `test.yml:50` `--channel=1` | 阶段八评估是否锁版本 |
| H-R3 | Paparazzi 2.0.0-alpha05.1 为 alpha 版，稳定性与 API 变动风险 | `build.gradle.kts:8` | 阶段二核查最新稳定版与 AGP 9 兼容性 |
| H-R4 | 无 detekt/Android Lint 独立配置、无依赖扫描、无 CodeQL/Semgrep | 目录检查 | 阶段五/六接入 |
| H-R5 | `build-apk.yml` 用固定口令 `hopoint123` 生成临时 key（仅 CI 临时产物，非官方签名） | `build-apk.yml:61-68` | 阶段二确认不误用于发布；已在注释声明为临时 key |

## 6. 检测覆盖情况

| 检测项 | 状态 | 说明 |
|---|---|---|
| 技术栈/架构/目录依赖 | ✅ 已检 | 源码 + git |
| 已有测试框架 | ✅ 已检 | 106 测试类 + Paparazzi + Go 测试 |
| GitHub Actions | ✅ 已检 | 4 个 workflow |
| 测试覆盖情况 | ⚠️ 部分 | 资产已清点；**实际执行受环境阻断**（JDK 20/无 SDK/无 adb） |
| 历史 BUG/修复记录 | ✅ 已检 | CHANGELOG、docs/releases、git log（含 fb60092 lifecycle batch） |
| 依赖版本/许可证 | ✅ 已检 | MIT + THIRD_PARTY_NOTICES + LICENSES/Tailscale-BSD；发现 BUG-H-001 |
| WorkBuddy Skill/MCP/命令能力 | ✅ 已检 | 见《测试能力清单.md》 |
| 真实设备/浏览器条件 | ❌ 无法验证 | x86_64 沙箱无法装 arm64 APK；真机只能靠用户手机 |
| 运行时/真机功能 | ❌ 未检 | 客观盲区，须明说 |

## 7. 最终结论

**静态审计：存在一般问题，建议修复后发布；运行时质量：检测不充分，暂时无法判断。**

P0=0、P1=0。主要问题集中在工程治理（文档脱节、AAR 哈希声明错误、CI 产物命名陈旧）与能力缺口（无真机 UI 自动化、无静态分析）。Hopoint 单测本次未能实际执行，不得采信任何未经本环境验证的"全部通过"自述。所有结论供 Muse 独立复核。
