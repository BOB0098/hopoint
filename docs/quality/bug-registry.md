# Hopoint 永久 BUG 注册表

> 任务书 WB-QA-2026-01 第七阶段产物。每个已确认 BUG 对应一条永久回归守卫，
> 由 `.github/workflows/test.yml` 的 `regression-guards` job 在每次 PR/push 自动执行。
> 修复前必须证明守卫失败（红），修复后证明通过（绿），禁止删除守卫或降低断言。
> 本文件只收录 hopoint；nodes 按用户决策全程只读，不纳入本注册表。

- 分支：`workbuddy/qa-bugfix-tooling`（从 `hopoint` @ `58d604ea` 切出，未合并、未推远端）
- 回归脚本：`scripts/qa-regression/check_release_metadata.py`（纯 Python stdlib）
- 修复前证据：`docs/quality/reports/hopoint-regression-BEFORE-fix-20261206.log`（3 项 FAIL，exit=1）
- 修复后证据：`docs/quality/reports/hopoint-regression-AFTER-fix-20261206.log`（4 项 PASS，exit=0）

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
| 修复 Commit | 见本分支 `workbuddy/qa-bugfix-tooling` 的 QA 修复提交（hash 记于 `AI-HANDOFF.md`） |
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
| 修复 Commit | 见本分支 `workbuddy/qa-bugfix-tooling` 的 QA 修复提交（hash 记于 `AI-HANDOFF.md`） |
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
| 修复 Commit | 交付区文档（`/workspace/docs/quality/AI-HANDOFF.md`），非仓库文件 |
| 回归测试路径 | 文档治理类，无自动化守卫；靠 `AI-HANDOFF.md` 记录 HEAD 与 `git rev-parse HEAD` 人工核对 |
| 验证状态 | 已修复待复核（Muse 用 `git ls-remote` 核对记录 HEAD） |
