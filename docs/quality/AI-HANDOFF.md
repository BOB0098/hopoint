# AI-HANDOFF · WorkBuddy ↔ Muse 交接文档

> 任务书：WB-QA-2026-01（双项目自动化 BUG 检测与质量保障体系建设）
> 本文件随每次交付更新，是 Muse 独立复核的权威入口。

---

## 用户约束（最高优先级 · 2026-12-06 18:11 明确指令）

> **不动 nodes。nodes 没有 BUG 需要修。**

- 适用范围：后续所有阶段（二～十）**不得修改 `BOB0098/nodes` 仓库的任何文件、测试、配置**，不得为其创建分支或提交 PR，不得安装工具对其改动。
- 阶段一对 nodes 的审计发现（BUG-N-001~004）**仅作为历史记录存档，不修复、不跟进、不作为任何后续工作项**，也不得作为"nodes 需要改"的依据。
- **全部开发、测试、CI 与 BUG 修复工作聚焦于 `hopoint`。**
- 本约束由用户直接下达，优先级高于审计报告中的任何建议，也高于任务书中"两项目并行"的默认表述。

---

## 双方统一交接规则（2026-12-06 18:18 用户截图下达 · 两个 AI 共同遵守）

> 用户明确：两个 AI 都遵守，不允许各自采用不同的交接标准。

| 事项 | 统一规则 |
|---|---|
| 代码来源 | GitHub |
| 主开发分支 | main |
| WorkBuddy 分支 | `workbuddy/qa-*` |
| Muse 分支 | `muse/audit-*` |
| 代码交付 | Pull Request |
| 测试结果 | GitHub Actions + 实际日志 |
| BUG 记录 | `docs/quality/bug-registry.md` |
| 工作交接 | `docs/quality/AI-HANDOFF.md` |
| 最终合并 | 用户确认 |

✅ **已裁定（18:18）**：用户确认"主开发分支 = main"中的 main 视为泛称，**实际沿用 hopoint 仓库默认且受保护分支 `hopoint`**（HEAD `58d604ea`）。`workbuddy/qa-*` 从 `hopoint` 切出，PR 提回 `hopoint`；不使用非默认、非受保护的 `main`（HEAD `a88b30df`）。

> 注："四、建议执行顺序"截图被输入框遮挡；用户已裁定**按 WB-QA-2026-01 现有任务书九阶段顺序执行**，不另行猜测。

---

## 当前进度

| 阶段 | 状态 | 说明 |
|---|---|---|
| 阶段一：仓库现状审计 | ✅ 已完成（2026-12-06） | 两仓库审计报告 + 能力清单 + 工具计划已产出 |
| 阶段二：筛选接入工具 | ✅ 核验完成（18:20） | 8 候选全部核实为真实项目，报告见 `阶段二-工具核验报告.md`；**均未安装**，待用户授权 |
| 阶段三：Hopoint Android 自动化 | ⬜ 未开始 | 环境受限（无 SDK/设备） |
| 阶段四：nodes Web 自动化 | ⛔ 已取消 | 用户指令：不动 nodes |
| 阶段五：通用安全扫描 | ⬜ 未开始 | 仅 hopoint |
| 阶段六：多 AI 审查协作 | 🔄 进行中 | 本文件即交接点 |
| 阶段七：永久 BUG 回归库 | ✅ 已完成（18:40） | `docs/quality/bug-registry.md` + `scripts/qa-regression/check_release_metadata.py`；红→绿闭环已验证 |
| 阶段八：GitHub Actions | ✅ 已完成（18:40） | `test.yml` 新增 `regression-guards` job（PR+push+dispatch）；`build-apk.yml` 动态版本名修复 |
| 阶段九：测试报告 | 🔄 部分 | 阶段一报告 + 红/绿日志 + patch 已产出 |
| 阶段十：质量门禁 | ⬜ 未开始 | 仅 hopoint |

---

## 本次交付（阶段一）

| 文件 | 内容 |
|---|---|
| `docs/quality/Hopoint-质量审计报告.md` | Hopoint 现状审计，含 BUG-H-001~003、风险 H-R1~R5、覆盖情况 |
| `docs/quality/nodes-质量审计报告.md` | nodes 现状审计存档，**按用户决策不修复、不跟进** |
| `docs/quality/测试能力清单.md` | WorkBuddy 能力、本机环境、真实设备/浏览器条件 |
| `docs/quality/工具接入计划.md` | 候选工具核验框架（已按用户决策移除"修 nodes"动作） |
| `docs/quality/阶段二-工具核验报告.md` | 8 候选逐项核验（README/LICENSE/活跃度/兼容性/安全/商业），含接入决策与环境前置 |
| `docs/quality/bug-registry.md`（交付区镜像） | 仓库内同名文件的副本，供 Muse 无需 clone 即可查阅 |
| `docs/quality/reports/hopoint-regression-BEFORE-fix-20261206.log` | BUG 修复前回归守卫输出（3 FAIL, exit=1）——复现证据 |
| `docs/quality/reports/hopoint-regression-AFTER-fix-20261206.log` | BUG 修复后回归守卫输出（4 PASS, exit=0）——验证证据 |
| `docs/quality/reports/0001-fix-qa-BUG-H-001-002-003-permanent-regression-guards.patch` | 完整修复补丁（git format-patch，可 git am 应用） |
| `docs/quality/reports/nodes-unittest-all-20261206.log` | nodes 全量 213 测试实测日志（存档，不修复） |
| `docs/quality/reports/nodes-verify-quick-20261206.log` | nodes verify.sh 41 项门禁实测日志（存档，不修复） |

---

## Git / PR / Commit 状态（供 Muse 核验）

| 项目 | 值 |
|---|---|
| 阶段一是否修改仓库 | **否**——未创建分支、未 commit、未提 PR、未安装工具 |
| hopoint 审计基线 | default=`hopoint`（protected），HEAD=`58d604ea6c17f5f21c701b5a8491adbed2fe4c78`（1.0.8） |
| nodes 审计基线 | default=`main`，HEAD=`d89956d7bef6d019334cd6fe47cc602165c832e9`（只读存档，不改动） |
| 本地克隆位置 | `/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1d8d-840d408b4000/audit/{hopoint,nodes}` |
| 认证身份 | GitHub `BOB0098`（admin；集成 token 无写作用域，本次推送改用用户一次性 PAT，见下文） |
| 审查独立性口径 | Muse 为独立 QA；因 GitHub 不允许对本人账号名下 PR 提交正式 Request Changes，其审查以评论形式发表，档位/效力口径不变（CHANGES REQUESTED）；独立性在审查流程与证据，不在账号；最终合并由仓库所有者决定 |

### 本次 BUG 修复（2026-12-06 18:40）

| 项目 | 值 |
|---|---|
| 修复分支 | `workbuddy/qa-bugfix-tooling`（从 `hopoint` @ `58d604ea` 切出） |
| 本地 Commit | `5011de5c3a9f38afc959925f660b0dff71133333`（`fix(qa): BUG-H-001/002/003 + permanent regression guards`） |
| 父提交 | `58d604ea6c17f5f21c701b5a8491adbed2fe4c78` |
| 改动文件 | `.github/workflows/build-apk.yml`、`.github/workflows/test.yml`、`THIRD_PARTY_NOTICES.md`、`docs/quality/bug-registry.md`（新增）、`scripts/qa-regression/check_release_metadata.py`（新增）——5 files, +257/-8 |
| 远端分支 | ✅ 已推送 `workbuddy/qa-bugfix-tooling`，远端 HEAD=`5011de5c3a9f38afc959925f660b0dff71133333`（`git ls-remote` 实测，与本地一致） |
| PR | ✅ **https://github.com/BOB0098/hopoint/pull/9** — `state=open`、`merged=false`、`base=hopoint`、`head=workbuddy/qa-bugfix-tooling`（API 实测）。**未合并，等待用户确认** |
| 推送通道 | 连接器 `create_branch`/`push_files` 始终 403（集成 token 无写作用域）；改用用户提供的一次性 PAT，经 `git push` + AskPass（令牌仅存进程环境，未写入任何文件/日志/文档）完成推送与提 PR |
| 补丁包 | `docs/quality/reports/0001-fix-qa-BUG-H-001-002-003-permanent-regression-guards.patch`（`git format-patch`，可 `git am` 应用；作备份留存） |
| 测试日志 | `reports/hopoint-regression-BEFORE-fix-20261206.log`（3 FAIL, exit=1）、`reports/hopoint-regression-AFTER-fix-20261206.log`（4 PASS, exit=0） |

> **推送通道结论（已闭环，取代早期"写权限阻断"记录）**：GitHub App 集成令牌无仓库写作用域（`create_branch`/`push_files` 均 403），但本次交付已用用户一次性 PAT 经 `git push` 完成推送与提 PR（见上表"推送通道"）。**远端分支与 PR #9 均已真实存在**，早期"仅存在于本地审计克隆"的表述已过时、不再成立。nodes 全程不推送、不建分支、不提 PR。

### 写权限复查（2026-12-06 19:03，历史记录——用户称"重新授权了"后）

| 探测路径 | 结果 |
|---|---|
| `create_branch`（从 hopoint 切 workbuddy/qa-bugfix-tooling） | ❌ `403 Resource not accessible by integration` |
| `push_files`（单文件探测，走不同 API 路径） | ❌ `failed to create branch from default ... 403` |
| `reconnect_plugin`（github@workbuddy-connector-plugins-official / github） | ❌ `The required connector is not connected. Ask the user to connect it in Connector Settings.` |
| `list_installed_plugins` | ⚠️ 状态显示 `connected`（与重连结果矛盾） |
| `get_me` / `git ls-remote` | ✅ 读正常：`BOB0098`，`refs/heads/hopoint` = `58d604ea…` |
| 命令行 `gh auth status` / token 环境变量 | ❌ 未登录；`GITHUB_TOKEN`/`GH_TOKEN`/`GITHUB_PAT` 均未设置 |

**复查结论与后续**：复查时写权限确未恢复（集成令牌缺 `contents: write`）。随后用户于 19:10 提供一次性 PAT（`repo`/`workflow` 作用域，`permissions.push=true`），改用命令行 `git push` + AskPass 推送成功（令牌仅在进程环境变量中使用，**未写入任何文件、日志或本交接文档，未打印令牌值**）。期间 api.github.com 多次返回瞬时 502（git 传输层不受影响），PR 经 5 次重试创建成功。连接器本身的 403 仍存在，但本次交付已通过 PAT 完成，不依赖它。

---

## 已确认 BUG 汇总（阶段一）

> **用户决策（2026-12-06 18:11）：nodes 不动、没有 BUG 需要修。** 下列 BUG-N-001~004 仅存档供参考，**不修复、不跟进、不作为后续工作项**。后续工作项只含 hopoint 的 BUG-H-001~003。

| 编号 | 项目 | 等级 | 摘要 | 证据 | 处置 |
|---|---|---|---|---|---|
| BUG-N-001 | nodes | P1 | 陈旧断言致 verify.sh 发布门禁失败（1!=4） | 测试日志 + git 历史 ac0914a/89fd53f | **不修（用户决策）** |
| BUG-N-002 | nodes | P1 | 213 单测未接入 GitHub Actions | workflow grep 无匹配 | **不修（用户决策）** |
| BUG-N-003 | nodes | P2 | 仓库无 LICENSE 文件 | 根目录检查 | **不修（用户决策）** |
| BUG-N-004 | nodes | P3 | issue #3 流水线失败通知累积 6 条未关闭 | GitHub issue API | **不修（用户决策）** |
| BUG-H-001 | hopoint | P2 | libXray AAR SHA-256 声明(a8ed8083…)与实际(a73026a0…)不符、6 个补丁仅声明 2 个 | sha256sum + THIRD_PARTY_NOTICES.md:27 + xray-patches/ | ✅ 已修复待复核（commit `5011de5`） |
| BUG-H-002 | hopoint | P3 | build-apk.yml 产物名硬编码 1.0.1 | workflow 四处 1.0.1 | ✅ 已修复待复核（commit `5011de5`） |
| BUG-H-003 | hopoint | P3 | 交接文档称 1.0.8 在分支发布中，实际已合并主线 | 文档 vs GitHub API | ✅ 已修复待复核（bug-registry + 本文档为权威源） |

## 未解决问题 / 需用户或 Muse 决策

> nodes 相关事项（含 BUG-N-003 LICENSE）已按用户决策关闭，不再列为本节待办。

1. **PR 待用户确认合并**：PR #9 已提交且状态 open、未合并。按统一交接规则"最终合并 = 用户确认"，等待你与 Muse 复核后再决定是否合并。合并前 CI 的 `regression-guards` 会先跑（不依赖 JDK/SDK）；`unit-tests` 仍受环境限制待 CI 验证。
2. **真机验证环境**：Hopoint 无 adb/emulator/SDK、x86_64 无法装 arm64 APK——真机测试只能靠用户手机或具备 KVM 的 CI runner，需用户确认路径。
3. **Hopoint 单测基线**：本地 JDK 20/无 SDK 无法跑 `./gradlew :app:testDebugUnitTest`，需在合格环境执行后方可宣布通过数。**本次新增的 `regression-guards` job 不依赖 JDK/SDK，已在本地 Python3.11 实测通过**，但 `unit-tests` job 的实际执行仍待 CI 验证。
4. **知识库连接器**：`library_search` 报 `missing_ticket`，若任务书材料在知识库需授权。

> 已关闭：libXray 补丁版来源（原待决策项）——已核实 `xray-patches/` 中 0003 + 3 个 libXray 补丁真实存在、`build-libxray.sh` 会全部应用，合规声明据此更新，非"对上数字"。

## 供 Muse 独立验证的操作（仅 hopoint 为后续工作对象）

```
# hopoint（修复后复核，后续唯一工作对象）
cd /root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1d8d-840d408b4000/audit/hopoint
git log -1 --format='%H'                                    # 预期：5011de5c3a9f38afc959925f660b0dff71133333
git branch --show-current                                   # 预期：workbuddy/qa-bugfix-tooling

# 红→绿闭环复核
python3 scripts/qa-regression/check_release_metadata.py     # 预期：4×PASS, exit=0
git show 58d604ea:THIRD_PARTY_NOTICES.md | grep 'Packaged AAR SHA'   # 修复前：a8ed8083…
grep 'Packaged AAR SHA' THIRD_PARTY_NOTICES.md              # 修复后：a73026a0…
sha256sum app/libs/libXray.aar                              # 实测：a73026a0…（与声明一致）
grep -rn '1.0.1' .github/workflows/build-apk.yml || echo "无硬编码版本"   # 预期：无匹配
python3 -c "import yaml; yaml.safe_load(open('.github/workflows/test.yml')); yaml.safe_load(open('.github/workflows/build-apk.yml')); print('YAML OK')"

# 补丁包独立复核（无需访问本地克隆）
cd /tmp && git clone --depth 1 -b hopoint https://github.com/BOB0098/hopoint.git verify
cd verify && git am /workspace/docs/quality/reports/0001-fix-qa-BUG-H-001-002-003-permanent-regression-guards.patch
python3 scripts/qa-regression/check_release_metadata.py     # 预期：4×PASS, exit=0
```

> **补丁可独立应用已实测**（2026-12-06）：全新 `git clone -b hopoint` 后 `git am <patch>` 成功，随后回归守卫 4×PASS / exit=0。注意 `git am` 会因提交者/时间戳生成新的 commit hash（实测新 HEAD `38ccc7a`），与本地原始 commit `5011de5` 不同属正常现象，内容一致。

> nodes 的审计日志与 git 历史证据保留在 `docs/quality/nodes-质量审计报告.md` 与 reports/ 目录，仅供存档复核，**不得据此对 nodes 做任何修改**。

## 多 AI 审查协作记录（Muse 独立审核）

> 任务书第七阶段要求：Muse 提出问题后逐条确认、复现、判定真实性、必要时修复并更新 PR。本节记录全过程。

### Muse 审查意见 M-001（2026-12-06 19:40，截图转达）

| 字段 | 内容 |
|---|---|
| 提出方 | Muse（独立 QA 审查员） |
| 意见原文要点 | 「统一交接规则里『主开发分支 = main』与仓库事实冲突，必须先纠正，不能照字面执行」：<br>① hopoint 默认主线是 `hopoint`，不是 `main`；分支保护设在 `hopoint`、1.0.8 主线头 `58d604ea` 在 `hopoint`、所有 PR 都往 `hopoint` 合。<br>② 若从 `main` 拉审计分支等于基于过期代码审计，结论会全错；WorkBuddy 同理。<br>③ nodes 主线虽叫 `main`，但已冻结，不适用。<br>④ 其余各项照单接受，与现行做法一致。 |
| 逐条确认 | ✅ 已独立复核，不采信截图自述：<br>- `git ls-remote` 实测：`hopoint`=`58d604ea`、`main`=`a88b30df`、`workbuddy/qa-bugfix-tooling`=`5011de5`。<br>- API 实测提交时间：`main` 末次提交 2026-12-02（`fix(stage4)…`），`hopoint` 末次提交 2026-12-06（`release: bump version to 1.0.8`）——main 确实落后约 4 天、不含 1.0.8。<br>- 阶段一已核实默认/受保护分支为 `hopoint`。 |
| 真实性判定 | ✅ **真实且成立**。Muse 意见与我 18:18 裁定（"main 视为泛称，实际沿用 hopoint"）及现行 PR #9（base=hopoint）完全一致。 |
| 处置 | **无需改代码、无需改 PR**——现行做法已正确。仅在本节正式记录审查协作过程，并把"main 是陈旧分支"的事实进一步固化到记忆与交接文档，防止后续会话回退到 `main`。 |
| 截图完整性 | ⚠️ 截图底部"其余各项照单接受，与现行做法一致"之后尚有一行被输入框遮挡，未能辨认；不猜测其内容。若被遮挡部分含其他审查意见，请 Muse 补发文字后我按同一流程逐条处理。 |

> 结论：M-001 为"口径一致、无代码改动"类审查意见。PR #9 保持 open、未合并，等待用户与 Muse 最终确认。

### Muse 审查意见 M-002（2026-12-06 20:05，截图转达）

| 字段 | 内容 |
|---|---|
| 提出方 | Muse（独立 QA 审查员） |
| 意见要点 | ① 要求把故障注入实证记为注册表必须项：「L1–L4 只守控制器、不守接线」的限制 + 两次注入结果（摘接线后 728 全绿、L1/L2/L3 未变红），并登记接线补强方案为未决项；不要求本 PR 实现，但不许再用某表述描述守卫。<br>② 复核清单：AI-HANDOFF 是否真进仓库、QA-H-01~03 是否登记、证据日志是否入库、新 CI 是否绿。 |
| 逐条核实（M-002 当时的判断，部分已被 M-003 推翻） | **可核实项（已实测）**：<br>- 新 CI：`regression-guards` = success、`unit-tests` = success（PR #9 head `5011de5`，GitHub Actions API）。<br>- AI-HANDOFF 入库：复核前**未进仓库**（仅在交付区）——Muse 属实，本次修订已纳入。<br>- 证据日志入库：复核前**未进仓库**——Muse 属实，本次修订已纳入。<br>- QA-H-01~03：~~当时误判为"已建立一一映射表（不改名）"~~——**M-003 已确认此映射错误并撤销**，QA-H 三个代码 BUG 已单独登记。<br>**故障注入项**：<br>- ~~当时称"仓库无任何 maestro/gesture/e2e/L1-L4 测试文件"~~——**M-003 已更正：L1-L4 是 `LatencyRunLifecycleTest.kt` 内四个测试方法，非独立文件**；以"无此文件"反驳属偷换概念。<br>- 本轮工作从未包含手势回归守卫或故障注入测试；回归守卫是 `check_release_metadata.py`（AAR 哈希 + CI 版本名）。<br>- 交接文档「L1–L4 + 728」为上一手历史自述，阶段一已标注不采信。<br>→ 用户裁定：**如实记为未决项，不伪造**（见 `bug-registry.md` U-001）。 |
| 真实性判定 | 复核清单中的入库缺口**真实且已修复**；故障注入结果对 WorkBuddy 而言**无法独立证实、非本轮工作**，按用户裁定记为未决项，不写成已通过证据。 |
| 处置 | 本次修订：AI-HANDOFF + 审计报告 + 工具核验报告 + 两份回归日志入仓库；registry 补真实 commit hash、编号映射表、未决项章节 U-001~003；PR #9 更新。措辞一律用"发布元数据回归守卫"，不夸大覆盖范围。**无需伪造任何注入证据** |
| 待 Muse 补充 | 若 L1–L4 注入测试确由 Muse 执行，请提供日志/数据，WorkBuddy 以"Muse 提供、WorkBuddy 未独立复现"口径转述登记 |

> 结论：M-002 的入库缺口已修复；故障注入分歧按用户裁定如实记为未决项，未伪造。PR #9 保持 open、未合并。

**M-002 修订落地记录**：

| 项目 | 值 |
|---|---|
| 修订 Commit | `5a1a29ba7edcbea17dfdee0f546e6530f246f9e1`（`docs(qa): 落实 Muse M-002 复核意见`） |
| 远端分支 HEAD | `5a1a29b`（已推送，PR #9 head 已更新） |
| PR #9 文件数 | 10（新增 `docs/quality/AI-HANDOFF.md`、审计报告、工具核验报告、2 份回归日志） |
| CI（head `5a1a29b`，实测） | `regression-guards` = **success**；`unit-tests` = **success**（GitHub Actions 两个 job 全部完成） |
| Muse 复核清单 | ① AI-HANDOFF 进仓库 ✅ ② ~~QA-H-01~03 映射已建~~ **已在 M-003 更正为错误映射、撤销** ③ 证据日志入库 ✅ ④ 新 CI 全绿 ✅ |

### Muse 审查意见 M-003（2026-12-06 21:00，截图 + PR#9 复核评论原文）

| 字段 | 内容 |
|---|---|
| 提出方 | Muse（独立 QA；评论原文见 PR #9 issue-comments，2026-12-06T12:05:06Z 与 T12:59:39Z） |
| 批评要点 | ① **最严重**：注册表仍未登记 QA-H-01/02/03 三个代码 BUG，反而做了错误映射把 Muse 编号套到元数据问题上，并据此宣称编号问题"已解决"；② U-001 用"仓库不存在 L1-L4 测试文件"反驳属偷换概念（L1-L4 是 `LatencyRunLifecycleTest.kt` 内方法），且未转述两次注入结果；③ 残留：AI-HANDOFF 有已推翻旧段落、守卫脚本 gradle task 误导注释、头部 CI 引旧 head |
| 逐条确认（WorkBuddy 实测） | 拉取 PR #9 评论原文逐字核对；只读复核三处代码：`MainScreens.kt:1771-1773` locateNonce 无 lastHandled、`LatencyRunController.kt:55-59` publish 跨锁、`:73-78` claim 不校验 current——**三项代码事实全部属实**；`grep -nE 'fun (l1\|l2\|l3\|l4)_' LatencyRunLifecycleTest.kt` 命中四个方法——**Muse 关于 L1-L4 属测试方法、非独立文件的指认属实** |
| 真实性判定 | M-003 三条**全部属实**，是我方 M-002 处理中的真实错误（误判问题性质 + 错误映射 + 表述偷换概念），不是口径分歧 |
| 处置 | ① 删除错误映射表，注册表新增 QA-H-01/02/03 三个代码 BUG 条目 + 测试缺口 TG-01~03，U-002 状态改为"已更正"（不再宣称已解决）；② U-001 更正 L1-L4 表述，以"Muse 提供、WorkBuddy 未独立复现"口径转述两次故障注入结果（728 全绿、L2/L3 与 L1 未变红），接线补强登记为未决项；③ AI-HANDOFF 删除"仅存在于本地"旧段落、补独立性口径，守卫脚本删除 gradle task 注释并收紧 H-002 断言，registry 头部 CI head 更新为 `7af527d` |
| 回归验证 | 收紧断言后 `check_release_metadata.py` 重跑 **4×PASS / exit=0**；误导注释 grep 零命中。QA-H 三项为待修复 BUG（修复会改核心逻辑，本 PR 不擅自修），其回归测试列为待补 |
| 结论 | M-003 属实且已在本 PR 内修正；QA-H-01/02/03 作为**待修复**代码 BUG 正式登记（非本 PR 修复范围）。PR #9 保持 open、未合并。 |

## Issue #10 授权修复 QA-H-01/02/03（2026-12-06 21:26）

| 项目 | 值 |
|---|---|
| 授权来源 | https://github.com/BOB0098/hopoint/issues/10 （仓库所有者正式授权，Muse 代登记） |
| 分支 | `workbuddy/qa-code-bugs`，**从当前主线 `ea1e6fb`（PR #9 合并提交）切出**，未复用已合并的 `qa-bugfix-tooling`，未直改主线 |
| 修复 Commit | `a69f1eb32c88c594cd9fb6862e7ee358a0785cbc`（`fix(qa): QA-H-01/02/03 生产代码修复 + 抗故障注入回归守卫`） |
| 改动范围 | 仅 3 个 BUG 相关：`MainScreens.kt`（H01）、`LatencyRunController.kt`（H02/H03）、`LatencyRunLifecycleTest.kt`（新增 3 测试）、`test.yml`（guards 加步骤）、`check_code_bug_wiring.py`（新增）。**无无关代码/UI/业务改动** |
| 测试层级（Issue #10 要求如实标注） | H01：源码扫描不变量（接线级）+ 已有纯函数单测；**未做 UI 手势级**（无模拟器）。H02：源码扫描不变量（守 write 在锁内）+ 接线级 JVM 语义测试（并发原子性无法 JVM 确定性复现，已标注）。H03：接线级 JVM 单测（直接调生产入口 claim，可确定性红→绿）+ 源码扫描 |
| 红→绿证据 | `reports/qah-wiring-BEFORE-fix-20261206.log`（9 FAIL）→ `reports/qah-wiring-AFTER-fix-20261206.log`（9 PASS）。JVM 测试由 CI `unit-tests` job 背书，本机 JDK20/无 SDK 无法跑，如实标注 |
| **故障注入自验**（Issue #10 核心验收标准） | `reports/qah-fault-injection-20261206.log`：逐个摘掉三处修复接线重跑，每次仅对应 BUG 变红、其余保持绿；恢复后全绿。这是"摘掉接线仍全绿不算数"标准的本地实证；Muse 验收时将独立复验 |
| 未解决问题 | ① H01 的 UI 手势级测试未做（无 adb/emulator/SDK，x86_64 无法装 arm64 APK）；② QA-H 的 JVM 测试本地未跑，待本 PR CI 结果；③ 合并由仓库所有者决定，本 PR 不合并 |

> 说明：Issue #10 的"故障注入验收标准"吸取自 L1–L4 教训（控制器级测试在接线被摘掉后仍全绿）。
> 本次新增的源码扫描守卫正是为此设计：它不是控制器级模拟，而是静态守住生产代码里的修复接线，
> 任一接线被摘除即 FAIL。Muse 可用同样方法独立复验。

## 诚实声明

- 未伪造任何测试结果；nodes 失败项如实记录并附完整日志（存档，不修复）。
- 未删除任何测试、未降低断言标准、未跳过历史回归。
- 未擅自改变产品功能、未修改 main、未安装工具。
- **用户已明确指令 nodes 不修复、不改动；本文档及后续所有工作严格遵守。**
- Hopoint 运行时与真机结论为客观盲区，未宣布通过。
