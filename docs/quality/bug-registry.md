# Hopoint 永久 BUG 注册表

> 任务书 WB-QA-2026-01 第七阶段产物。每个已确认 BUG 对应一条永久回归守卫，
> 由 `.github/workflows/test.yml` 的 `regression-guards` job 在每次 PR/push 自动执行。
> 修复前必须证明守卫失败（红），修复后证明通过（绿），禁止删除守卫或降低断言。
> 本文件只收录 hopoint；nodes 按用户决策全程只读，不纳入本注册表。

- 分支：`workbuddy/qa-bugfix-tooling`（从 `hopoint` @ `58d604ea` 切出）
- 修复 Commit：`5011de5c3a9f38afc959925f660b0dff71133333`（BUG-H-001/002/003）
- PR：https://github.com/BOB0098/hopoint/pull/9 （`open`、`merged=false`、`base=hopoint`，未合并待用户确认）
- 回归脚本：`scripts/qa-regression/check_release_metadata.py`（纯 Python stdlib；**发布元数据回归守卫**，仅覆盖 AAR 哈希与 CI 版本名，非 UI 手势测试）
- 修复前证据：`docs/quality/reports/hopoint-regression-BEFORE-fix-20261206.log`（3 项 FAIL，exit=1）
- 修复后证据：`docs/quality/reports/hopoint-regression-AFTER-fix-20261206.log`（4 项 PASS，exit=0）
- CI 实测（PR #9 head `7af527d9418454fadee5bb990f0cf194c9561ed1`）：`regression-guards` = success、`unit-tests` = success（GitHub Actions API 核对，M-002 落地后最新一次全绿）

## 编号体系说明（两套编号并存，各自独立，不建立映射）

| 编号前缀 | 来源 | 所指问题 |
|---|---|---|
| `BUG-H-001~003` | WorkBuddy 阶段一审计 | 发布元数据三项（AAR 哈希声明 / CI 产物名 / 交接文档） |
| `QA-H-01~03` | Muse 独立 QA 审计 | 生产代码三个 BUG（nonce 重放 / publish 锁外竞态 / claim 不校验 runId） |

> **重要更正（M-003）**：先前版本曾建立「QA-H-01↔BUG-H-001」等一一映射表，这是**错误的**——
> QA-H-01/02/03 指的是三个真实生产代码 BUG（见下文），与 BUG-H-001/002/003 的元数据问题
> 所指完全不同，不能混同。错误映射表已删除，两套编号各自独立登记。

---

## BUG-H-001

| 字段 | 内容 |
|---|---|
| 唯一编号 | BUG-H-001 |
| 所属项目/模块 | hopoint / `THIRD_PARTY_NOTICES.md`、依赖供应链 |
| 严重程度 | P2（供应链合规声明错误） |
| 复现步骤 | 1. `sha256sum app/libs/libXray.aar` → `a73026a0…`<br>2. `grep 'Packaged AAR SHA' THIRD_PARTY_NOTICES.md` → `a8ed8083…`<br>3. 两者不一致；且 `build-libxray.sh` 应用 6 个补丁，声明仅列 2 个 |
| 预期结果 | 声明哈希 = 实测哈希；所有实际应用的补丁均已声明 |
| 实际结果（修复前） | 声明 `a8ed8083…` vs 实测 `a73026a0…`；0003 + 3 个 libXray 补丁未声明 |
| 证据 | `reports/hopoint-regression-BEFORE-fix-20261206.log`；仓库 `xray-patches/` 实存 6 个补丁；`sha256sum` 实测 |
| 根因 | AAR 重建为 0003 补丁版后，合规声明文件未同步；补丁从 2 个扩到 6 个，声明仍停留在旧版 |
| 修复 | `THIRD_PARTY_NOTICES.md`：哈希改为 `a73026a0f5b9d842c6709fc4e96f9a1b1355fd05ebd4562dbcf5f0b4eddd2c66`；补列 `0003-connection-tracker.patch` 与三个 `libxray-*.patch` 的用途说明；补丁计数改为 3+3 |
| 修复 Commit | `5011de5c3a9f38afc959925f660b0dff71133333`（`workbuddy/qa-bugfix-tooling`） |
| 回归测试路径 | `scripts/qa-regression/check_release_metadata.py::check_bug_h001`（哈希一致性 + 补丁声明完整性两条守卫） |
| 验证状态 | 已回归通过（红→绿，2026-12-06） |

> 纪律说明：修复前已核实 0003 与三个 libXray 补丁真实存在、`build-libxray.sh` 会全部应用，
> 并非"直接把哈希数字对上"。补丁用途描述逐字取自补丁源码与脚本注释。

---

## BUG-H-002

| 字段 | 内容 |
|---|---|
| 唯一编号 | BUG-H-002 |
| 所属项目/模块 | hopoint / CI `.github/workflows/build-apk.yml` |
| 严重程度 | P3（CI 产物命名陈旧，误导下载者） |
| 复现步骤 | 1. `grep -rn '1.0.1' .github/workflows/` → build-apk.yml 四处<br>2. `app/build.gradle.kts` versionName 已是 `1.0.8` |
| 预期结果 | 产物名从 versionName 动态生成，无硬编码版本 |
| 实际结果（修复前） | 产物名固定 `Hopoint-1.0.1-arm64.apk` |
| 证据 | `reports/hopoint-regression-BEFORE-fix-20261206.log`；`build-apk.yml:90,91,97,99` |
| 根因 | 早期 workflow 未随版本更新 |
| 修复 | 新增 "Read versionName from Gradle config" 步骤，从 `app/build.gradle.kts` 解析真实版本并写入 `GITHUB_ENV`；产物名/artifact 名改用 `${VERSION}`/`env.VERSION`；解析失败即 fail-fast；上传路径改为通配符 `dist/Hopoint-*.apk`。不新增 gradle task（避免无法本地编译验证的 Kotlin 改动） |
| 修复 Commit | `5011de5c3a9f38afc959925f660b0dff71133333`（`workbuddy/qa-bugfix-tooling`） |
| 回归测试路径 | `scripts/qa-regression/check_release_metadata.py::check_bug_h002`（无硬编码版本 + 动态解析源 + fail-fast 三条守卫） |
| 验证状态 | 已回归通过（红→绿，2026-12-06）；解析逻辑实测输出 `1.0.8`；YAML 语法校验通过 |

---

## BUG-H-003

| 字段 | 内容 |
|---|---|
| 唯一编号 | BUG-H-003 |
| 所属项目/模块 | hopoint / 交接文档治理 |
| 严重程度 | P3（工程治理：AI/开发者依据错误上下文决策） |
| 复现步骤 | 1. 交接文档称 1.0.8 在 `feature/latency-lifecycle-fixes @ 25daef5` 发布中、主线头 `41eeaefb`<br>2. GitHub API 实测默认分支 `hopoint` HEAD=`58d604ea`（1.0.8），`feature/latency-lifecycle-fixes` 不存在 |
| 预期结果 | 交接文档反映真实仓库状态 |
| 实际结果（修复前） | 文档滞后一个版本 |
| 证据 | 阶段一审计 `Hopoint-质量审计报告.md`；GitHub API 分支/提交实测 |
| 根因 | 1.0.8 发布后未按约定补记主线头/字节数/SHA-256 |
| 修复 | 以 `docs/quality/AI-HANDOFF.md`（已入仓库）为权威状态源，记录真实 HEAD `58d604ea`、核对时间与审计结论；本 registry 固化 BUG 状态 |
| 修复 Commit | `5011de5c3a9f38afc959925f660b0dff71133333`（同批提交；`docs/quality/AI-HANDOFF.md` 已入仓库） |
| 回归测试路径 | 文档治理类，无自动化守卫；靠 `AI-HANDOFF.md` 记录 HEAD 与 `git ls-remote` 核对 |
| 验证状态 | 已修复待复核（Muse 用 `git ls-remote` 核对记录 HEAD=`58d604ea`） |

---

## QA-H 系列（Muse 独立 QA 审计确认的生产代码 BUG）

> 以下三项由 Muse 按任务书独立审计确认。WorkBuddy 已于 2026-12-06 逐条**只读复核代码位置**，
> 确认三处代码事实成立；但**未在本机运行复现**（本机 JDK 20 / 无 Android SDK，见 AI-HANDOFF 盲区声明），
> 故复现证据以 Muse 审计意见为准，WorkBuddy 侧证据为源码位置核对。
> 三项已于 2026-12-06 经 **Issue #10 正式授权**修复，Commit `a69f1eb`（分支 `workbuddy/qa-code-bugs`，从主线 `ea1e6fb` 切出）。
> 每个 BUG 附抗故障注入回归守卫（见各条"故障注入复验"字段）。以下只读复核记录保留作为审计证据。

### QA-H-01（中）

| 字段 | 内容 |
|---|---|
| 唯一编号 | QA-H-01 |
| 所属项目/模块 | hopoint / `app/src/main/java/com/mallocgfw/app/ui/MainScreens.kt:1771-1773` |
| 严重程度 | 中（P2） |
| 问题描述 | 顶部定位按钮的 `locateNonce` 只判断 `>0` 即执行滚动，未做一次性消费 |
| 代码事实（WorkBuddy 只读复核） | `LaunchedEffect(locateNonce) { if (locateNonce > 0) scrollToSelectedNode() }` —— 无 `lastHandled` 守卫；对比同文件 1666-1669 的 latency nonce 用 `nonceShouldFire(nonce, lastHandled)` + `rememberSaveable` 做一次性消费 |
| 复现步骤 | 1. 点击顶部定位按钮触发滚动<br>2. 切走节点页再切回（nonce 仍 >0）<br>3. 观察滚动被重放 |
| 预期结果 | 一次点击只触发一次滚动，页面重入不重放 |
| 实际结果 | 页面重入重放滚动（Muse 审计意见） |
| 证据 | Muse 独立 QA 审查评论（2026-12-06T12:05:06Z）；`MainScreens.kt:1771-1773` 源码 |
| 修复 | `MainScreens.kt` locateNonce effect 补 `var lastHandledLocateNonce by rememberSaveable` + `nonceShouldFire(locateNonce, lastHandledLocateNonce)` 守卫，与 latency/download nonce 对齐 |
| 修复 Commit | `a69f1eb32c88c594cd9fb6862e7ee358a0785cbc`（`workbuddy/qa-code-bugs`，从主线 `ea1e6fb` 切出） |
| 回归测试（测试层级） | **源码扫描不变量（接线级静态检查）**：`scripts/qa-regression/check_code_bug_wiring.py::check_qa_h01` 守 nonceShouldFire 守卫/lastHandled 声明/无裸 `>0` gate；纯函数语义单测 `LatencyRunLifecycleTest`（已有 nonceShouldFire 用例）。**未做 UI 手势级测试**——Compose effect 无模拟器环境无法跑，已如实标注 |
| 红→绿证据 | `reports/qah-wiring-BEFORE-fix-20261206.log`（4 FAIL）→ `reports/qah-wiring-AFTER-fix-20261206.log`（4 PASS） |
| 故障注入复验 | `reports/qah-fault-injection-20261206.log`：摘掉本处接线后仅 QA-H-01 变红（4 FAIL）、其余保持绿；恢复全绿 |
| 验证状态 | ✅ 已修复待 Muse 复核（接线扫描本地红→绿 + 注入复验通过；UI 手势级未验证，如实标注） |

### QA-H-02（低-中）

| 字段 | 内容 |
|---|---|
| 唯一编号 | QA-H-02 |
| 所属项目/模块 | hopoint / `app/src/main/java/com/mallocgfw/app/xray/LatencyRunController.kt:55-59` |
| 严重程度 | 低-中（P2/P3） |
| 问题描述 | `publish` 的 check-then-act 不在同一把锁内，与 `invalidate` 交错时可复活已删组的冻结帧 |
| 代码事实（WorkBuddy 只读复核） | `fun publish(runId, write) { if (!isCurrent(runId)) return false; write(); return true }` —— `isCurrent` 内部 `synchronized(lock)` 返回后释放锁，`write()` 在锁外执行；`invalidate()`（156-168）同样加锁但与之不互斥 |
| 复现步骤 | 1. run A 进行中，publish 通过 isCurrent 检查<br>2. 删组触发 invalidate()（currentRunId 前移）<br>3. A 的 write() 仍执行，冻结帧复活 |
| 预期结果 | invalidate 后旧 run 的任何 write 都被丢弃 |
| 实际结果 | 交错窗口内旧 write 可落地（Muse 审计意见） |
| 证据 | Muse 独立 QA 审查评论；`LatencyRunController.kt:55-59,156-168` 源码 |
| 修复 | `publish` 改为 `= synchronized(lock) { ... }`，`isCurrent` 检查（直接读 `currentRunId`）与 `write()` 在同一临界区内；runId 0/非 current 仍拒绝，语义不变 |
| 修复 Commit | `a69f1eb32c88c594cd9fb6862e7ee358a0785cbc`（`workbuddy/qa-code-bugs`） |
| 回归测试（测试层级） | **源码扫描不变量（接线级静态检查）**：`check_code_bug_wiring.py::check_qa_h02` 守 `synchronized(lock)` 包裹 `write()`、无跨锁 `isCurrent` gate；**接线级 JVM 语义测试** `LatencyRunLifecycleTest::qaH02_publishRejectsStaleRun_writeNeverRuns`（旧 run 的 write 不落地）。并发交错无法在 JVM 确定性复现，故原子性由源码扫描守接线，已如实标注 |
| 红→绿证据 | `reports/qah-wiring-BEFORE-fix-20261206.log`（2 FAIL）→ `reports/qah-wiring-AFTER-fix-20261206.log`（2 PASS）；JVM 测试由 CI `unit-tests` job 背书（本地 JDK20/无 SDK 无法跑） |
| 故障注入复验 | `reports/qah-fault-injection-20261206.log`：摘掉本处接线后仅 QA-H-02 变红（2 FAIL）、其余保持绿；恢复全绿 |
| 验证状态 | ✅ 已修复待 Muse 复核（接线扫描本地红→绿 + 注入复验；JVM 语义测试待 CI 结果） |

### QA-H-03（低）

| 字段 | 内容 |
|---|---|
| 唯一编号 | QA-H-03 |
| 所属项目/模块 | hopoint / `app/src/main/java/com/mallocgfw/app/xray/LatencyRunController.kt:73-78` |
| 严重程度 | 低（P3） |
| 问题描述 | `claim()` 不校验 `runId` 是否为 current，旧 run 的迟到工人可抢占新 run 的标记 |
| 代码事实（WorkBuddy 只读复核） | `claim(runId, nodeId)` 仅检查 `owner != null && owner != runId` 即写 `markOwners[nodeId] = runId`，未校验 `runId == currentRunId` |
| 复现步骤 | 1. run A 排队某节点，worker 迟到<br>2. run B 已成为 current<br>3. A 的 worker 执行 claim，把节点标记归 A，B 无法认领 |
| 预期结果 | 非 current run 的 claim 一律拒绝 |
| 实际结果 | 旧 run 可抢占标记（Muse 审计意见） |
| 证据 | Muse 独立 QA 审查评论；`LatencyRunController.kt:73-78` 源码 |
| 修复 | `claim` 入口（已在 `synchronized(lock)` 内）加 `if (runId == 0L || runId != currentRunId) return false` |
| 修复 Commit | `a69f1eb32c88c594cd9fb6862e7ee358a0785cbc`（`workbuddy/qa-code-bugs`） |
| 回归测试（测试层级） | **接线级 JVM 单测（直接调生产入口 `claim`，可确定性红→绿）**：`LatencyRunLifecycleTest::qaH03_staleRunClaimRejected_cannotOccupyCurrentRunsNode` 与 `qaH03_afterInvalidate_staleRunCannotReclaim`；修复前旧 run claim 错误成功→测试红，修复后拒绝→绿。另有源码扫描 `check_code_bug_wiring.py::check_qa_h03` 守接线 |
| 红→绿证据 | 源码扫描 `qah-wiring-BEFORE/AFTER-fix-20261206.log`（2 FAIL→2 PASS）；JVM 接线级测试红→绿由 CI `unit-tests` job 背书（修复前代码推断：旧 claim 返回 true 使 assertFalse 失败） |
| 故障注入复验 | `reports/qah-fault-injection-20261206.log`：摘掉本处接线后仅 QA-H-03 变红（2 FAIL）、其余保持绿；恢复全绿 |
| 验证状态 | ✅ 已修复待 Muse 复核（接线扫描本地红→绿 + 注入复验；JVM 接线级测试待 CI 结果） |

### 测试缺口条目（Muse 要求登记）

| 编号 | 缺口 | 证据/状态 |
|---|---|---|
| TG-01 | L1–L4 为控制器级模拟测试，不覆盖生产接线（见 U-001 故障注入实证） | `LatencyRunLifecycleTest.kt` 内 `l1_reentry…`/`l2_deleteGroup…`/`l3_…`/`l4_…` 四个测试方法；均为 controller 层模拟 |
| TG-02 | `androidTest` = 0，无真机/模拟器 E2E | 阶段一审计 + `git ls-files` 核查 |
| TG-03 | Paparazzi golden `nodes_empty_stale_frame` 尚未同步远端 | Muse 审查意见；二进制金图需走 record-goldens 工作流，不由文本推送 |

---

## 未决项与审查分歧（如实记录）

> 本节记录 Muse 审查意见中、WorkBuddy 无法独立复现或需用户决策的事项。
> 严禁把下列内容写成"已由 WorkBuddy 执行并通过"的证据。

### U-001：L1–L4 控制器级测试与接线故障注入（已更正表述 + 转述 Muse 结果）

| 字段 | 内容 |
|---|---|
| 事项 | Muse 要求记录「L1–L4 只守控制器语义、不守生产接线」的限制，以及两次故障注入结果 |
| **表述更正（M-003）** | 先前版本称"仓库中不存在任何 L1–L4 测试文件"——**此为偷换概念，已更正**。L1–L4 不是独立文件，而是 `app/src/test/java/com/mallocgfw/app/ui/LatencyRunLifecycleTest.kt` 内的四个测试方法（`l1_reentryDuringRun…`、`l2_deleteGroupMidRun…`、`l3_deleteGroupAfterFinish…`、`l4_switchGroupMidRun…`）。准确表述是：**这些测试是控制器级模拟，不覆盖生产代码里的接线**。 |
| **故障注入实证（来源：Muse，WorkBuddy 未独立复现）** | Muse 按任务书第五阶段在隔离克隆（基底 `58d604ea`，InstaBox，计数取自 JUnit XML）完成两次无害注入：<br>1. 摘除删组接线 `MallocGfwApp.kt:1867 invalidate()` 与 `:1873 latencyRunProgress=null` 后，全量 **728 测试仍 0 失败**，L2/L3 未变红（未检出接线缺失）。<br>2. 摘除 nonce 消费接线 `MainScreens.kt:1669`（`lastHandledLatencyNonce = oneTapLatencyNonce`）后，全量 **728 测试仍 0 失败**，L1 未变红。<br>3. 两次注入后均已恢复并复跑全绿，克隆工作区干净。日志存于审查方 InstaBox `~/mut-*.log`。 |
| WorkBuddy 独立核实范围 | 仅只读核对了代码位置与测试方法存在性（L1–L4 四方法、删组接线、nonce 接线均属实）；**未运行故障注入、未读取 Muse 的注入日志**，故上述结果以"Muse 提供、WorkBuddy 未独立复现"口径转述登记 |
| 结论 | L1–L4 只守控制器语义，不守生产接线；注册表与发版门文档不得用"手势级回归守卫"表述本轮守卫 |
| 接线补强方案（部分已落地） | 方案 B（源码扫描不变量）已随 Issue #10 落地：`scripts/qa-regression/check_code_bug_wiring.py` 守 QA-H-01/02/03 三处生产接线，并经本地故障注入复验（摘接线即变红）。方案 A（CI 模拟器真手势测试）仍需 adb/emulator，环境未满足，保持未决 |
| 状态 | 部分解决（源码扫描守接线已落地；真手势测试仍待环境），不计入已确认 BUG 数 |

### U-002：QA-H 编号口径（错误映射已撤销）

- 先前版本的「QA-H-01↔BUG-H-001」等映射表是**错误的**：QA-H-01/02/03 是三个真实生产代码 BUG，
  与 BUG-H-001/002/003 的元数据问题所指完全不同。映射表已删除。
- 现两套编号各自独立：QA-H 系列见上文三个条目，BUG-H 系列见上文三个条目。
- 状态：**已更正**（不再宣称"编号口径已解决"，因为问题本质是遗漏登记而非编号差异）。

### U-003：AI-HANDOFF 与证据日志入库（已解决）

- Muse 复核指出 AI-HANDOFF 与证据日志未进仓库——属实，为交付缺口。
- 已修订：`docs/quality/AI-HANDOFF.md`、`Hopoint-质量审计报告.md`、`阶段二-工具核验报告.md` 与两份回归日志纳入仓库，随 PR #9 提交。状态：已解决。
