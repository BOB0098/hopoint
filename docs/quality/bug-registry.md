# Hopoint 永久 BUG 注册表

> 任务书 WB-QA-2026-01 第七阶段产物。每个已确认 BUG 对应一条永久回归守卫，
> 由 `.github/workflows/test.yml` 的 `regression-guards` job 在每次 PR/push 自动执行。
> 修复前必须证明守卫失败（红），修复后证明通过（绿），禁止删除守卫或降低断言。
> 本文件只收录 hopoint；nodes 按用户决策全程只读，不纳入本注册表。

- 分支：`workbuddy/qa-bugfix-tooling`（从 `hopoint` @ `58d604ea` 切出）
- 修复 Commit：`5011de5c3a9f38afc959925f660b0dff71133333`
- PR：https://github.com/BOB0098/hopoint/pull/9 （`open`、`merged=false`、`base=hopoint`，未合并待用户确认）
- 回归脚本：`scripts/qa-regression/check_release_metadata.py`（纯 Python stdlib；**发布元数据回归守卫**，非 UI 手势测试）
- 修复前证据：`docs/quality/reports/hopoint-regression-BEFORE-fix-20261206.log`（3 项 FAIL，exit=1）
- 修复后证据：`docs/quality/reports/hopoint-regression-AFTER-fix-20261206.log`（4 项 PASS，exit=0）
- CI 实测（PR #9 head `5011de5`）：`regression-guards` = success、`unit-tests` = success（GitHub Actions API 核对）

## 编号映射（Muse QA-H ↔ 本注册表 BUG-H）

| Muse 复核编号 | 本注册表编号 | 说明 |
|---|---|---|
| QA-H-01 | BUG-H-001 | libXray AAR SHA-256 声明错误 |
| QA-H-02 | BUG-H-002 | build-apk.yml 产物名硬编码 |
| QA-H-03 | BUG-H-003 | 交接文档脱节 |

> 编号沿用阶段一审计报告的 `BUG-H-*` 体系；`QA-H-*` 为 Muse 独立 QA 的复核编号，二者一一对应，不做改名。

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
| 修复 | 以 `docs/quality/AI-HANDOFF.md`（交付区）为权威状态源，记录真实 HEAD `58d604ea`、核对时间与审计结论；本 registry 固化 BUG 状态 |
| 修复 Commit | `5011de5c3a9f38afc959925f660b0dff71133333`（同批提交；`docs/quality/AI-HANDOFF.md` 已入仓库） |
| 回归测试路径 | 文档治理类，无自动化守卫；靠 `AI-HANDOFF.md` 记录 HEAD 与 `git ls-remote` 核对 |
| 验证状态 | 已修复待复核（Muse 用 `git ls-remote` 核对记录 HEAD=`58d604ea`） |

---

## 未决项与审查分歧（如实记录，非已确认 BUG）

> 本节按用户裁定记录 Muse 审查意见 M-002 中、WorkBuddy 无法独立证实或不属于本轮工作范围的事项。
> 严禁把下列内容写成"已由 WorkBuddy 执行并通过"的证据。

### U-001：L1–L4 手势回归 / 接线故障注入（待 Muse 提供证据）

| 字段 | 内容 |
|---|---|
| 事项 | Muse 要求记录「L1–L4 只守控制器、不守接线」的限制，以及「摘接线后 728 全绿、L1/L2/L3 未变红」的故障注入结果 |
| WorkBuddy 实际情况 | **未执行、无证据**。本轮工作范围为阶段一审计 + BUG-H-001~003 修复 + `scripts/qa-regression/check_release_metadata.py`（发布元数据回归守卫：AAR 哈希一致性、CI 版本名动态化）。未实现任何手势/E2E 回归守卫，未做过故障注入测试 |
| 仓库事实 | `git ls-files` 核查：仓库中不存在任何 `maestro/`/`gesture/`/`e2e/`/`L1-L4` 测试文件；无 `androidTest` 目录。阶段一审计报告已记录"无 androidTest/Maestro，UI 自动化能力为零" |
| 交接文档自述 | 交接文档曾称 1.0.8 含「L1–L4 手势回归序列、728 测试 0 失败」——属上一手历史自述，阶段一审计已明确标注"不得采信"，本轮未验证 |
| 处置 | 列为**未决项**，不计入已确认 BUG 数，不写为已通过证据。接线补强方案列为待办（不在本 PR 实现，符合 Muse"不要求本 PR 实现"的意见） |
| 需 Muse 提供 | 若这些注入测试确由 Muse 独立执行，请提供测试日志/数据，WorkBuddy 将以"Muse 提供、WorkBuddy 未独立复现"口径如实转述登记 |
| 表述纪律 | 本轮回归守卫一律准确称为"发布元数据回归守卫"（仅覆盖 AAR 哈希与 CI 版本名），不夸大其覆盖范围 |

### U-002：QA-H 编号口径（已解决）

- Muse 使用 `QA-H-01~03`，本注册表使用 `BUG-H-001~003`（沿用阶段一审计报告）。
- 已在本文件顶部建立一一映射表，不改名。状态：已解决。

### U-003：AI-HANDOFF 与证据日志入库（已解决）

- Muse 复核指出 AI-HANDOFF 与证据日志未进仓库——属实，为交付缺口。
- 本次修订已将 `docs/quality/AI-HANDOFF.md`、`Hopoint-质量审计报告.md`、`阶段二-工具核验报告.md` 与两份回归日志纳入仓库，随 PR #9 一并提交。状态：已解决。
