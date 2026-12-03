# 迁移报告：移除 mihomo 后的历史数据

日期：2026-12-03
适用版本：从 `0.9.5.10`（含 mihomo sidecar）升级到去除 mihomo 的版本

## 1. 迁移对象

旧版本有两类节点在移除 mihomo 后失去运行能力：

| 类别 | 存储形态 | 举例 |
|---|---|---|
| A. Clash map 节点 | `ServerNode.mihomoProxyJson` 非空 | Clash 订阅里的 TUIC、AnyTLS、Snell、SSR、带 `ports` 的 Hysteria2 |
| B. SSR 节点 | `protocol = SHADOWSOCKSR`，`rawUri` 为 `ssr://` | 手动新建或 `ssr://` 链接导入 |

例外必须单独说明：**`ssr://` 链接若携带 Shadowsocks AEAD / 2022 加密，且 `protocol`、`obfs` 均为 `none`/`plain`，它其实是普通 Shadowsocks 节点**，走 Xray 原生出站，不算迁移对象。这条规则由 `SsrEndpoint.canUseNativeShadowsocks()` 判定，测试覆盖。

## 2. 处置原则

任务书 5.3 的四条要求，逐条对应实现：

| 要求 | 实现 |
|---|---|
| 能转换为 Xray 配置的，自动迁移 | 不需要转换：带 `mihomoProxyJson` 的节点本就没有 Xray 配置，硬转会得到错误参数。可迁移的那部分（SS2022 外壳）在构建出站时自动走 SS 路径 |
| 无法转换的，明确提示 | `NodeCompatibility.coreIncompatibility()` 返回「暂不支持 XXX 协议」，节点详情页显示「配置状态：由旧版本保存，当前版本不可运行」，节点列表顶部显示「N 个节点因协议不受支持已隐藏」 |
| 不允许静默删除用户数据 | 字段保留、记录保留、配置文本原样保留在 `mihomoProxyJson` 中；不写迁移日志以外的任何删除动作 |
| 迁移前保留原始数据备份 | 备份格式不变（`ConfigBackup` → `AppStateStore.serializeState` 已包含该字段），用户导出即得原始数据 |

**没有做的事**：不做不可逆的格式转换。把 Clash map 猜成某个 Xray outbound 会产生"看起来能连、实际参数错"的节点，比明确说"不支持"更糟。

## 3. 三条数据路径的实测结果

### 3.1 升级安装（Room / SharedPreferences 就地读取）

节点从 `AppStateStore.parseState()` 读出，`mihomoProxyJson` 原样保留。加载时
`AppStateStore.normalize()` 会重新评估每个节点：

```kotlin
val hidden = NodeCompatibility.coreIncompatibility(server) != null
if (server.hiddenUnsupported == hidden) server else server.copy(hiddenUnsupported = hidden)
```

旧版本已把这些节点标为 `hiddenUnsupported = true`（当时交 sidecar 运行），新版本
重新评估后仍为 true，行为一致，不会出现"升级后节点忽然出现在列表里但连不上"。

### 3.2 备份导出 → 恢复

`ConfigBackup.export()` 序列化整个 `PersistedAppState`，包含该字段；
`ConfigBackup.parse()` 逐字段读回。往返三次后仍一致（测试见 4.1）。

### 3.3 重新导入订阅

新导入**不产生** `mihomoProxyJson`。Xray 不支持的协议在解析阶段被跳过，并计入
`skippedTypes`，导入摘要显示「另有 N 个节点的协议暂不支持（tuic、ssr…）」。
这不是删除用户已有数据，而是新数据不入库，因此与 5.3 不冲突。

## 4. 测试证据

新增 `app/src/test/java/com/mallocgfw/app/model/LegacyNodeMigrationTest.kt`（7 个用例）：

| 用例 | 断言 |
|---|---|
| `theStoredConfigSurvivesSaveAndLoad` | `serializeState` → `parseState` 后 `mihomoProxyJson` 与 `protocol` 逐字相同 |
| `theStoredConfigSurvivesABackupRoundTrip` | `ConfigBackup.export` → `parse` 后字段保留，且 `coreIncompatibility` 给出「暂不支持 SHADOWSOCKSR 协议」 |
| `aRestoredLegacyNodeIsKeptEvenThoughItIsHidden` | 节点被隐藏但**记录与配置都在**，原因不变 |
| `aLegacyNodeKeepsItsReasonAcrossReloads` | 连续三次备份往返，原因始终一致（不出现"第二次加载变成可运行"） |
| `aLegacyNodeIsNeverUsedAsAPreProxyOrFallbackTarget` | 当前置节点时链被拒绝并给出原因，不会退化成直连 |
| `aLegacyNodeCannotBeSharedAsALinkItDoesNotHave` | 分享时以原始 Clash map 输出，配置不丢 |
| `aModernNodeIsUnaffected` | 普通节点 `mihomoProxyJson` 为空、`coreIncompatibility` 为 null |

另外三个用例覆盖"外壳是 SSR、实质是 SS2022"的自动迁移，见
`SsrSupportTest.kt`：

| 用例 | 断言 |
|---|---|
| `ssrWrappedShadowsocks2022LinkUsesNativeShadowsocksOutbound` | `ssr://` + 2022 加密 → `shadowsocks` 出站，`coreIncompatibility` 为 null |
| `staleSsrNodeRebuildsItsNativeOutboundFromTheRawLink` | 旧版本存成 SSR 的同一节点，从 `rawUri` 重建出 SS 出站，`isRunnable` 为 true |
| `aPureSsrNodeIsNotRunnable` | 真 SSR 节点 `buildOutboundConfig` 为 null、`isRunnable` 为 false、原因为「暂不支持 SSR 协议」 |

全量：`:app:testDebugUnitTest` **278 用例 / 0 失败**。

## 5. 已知限制

1. **被隐藏的节点没有独立查看入口。** 列表顶部有计数提示，但点不进去看是哪些。
   数据都在，只是当前 UI 不提供列表。属阶段 5（产品改造）的项。
2. **`override` 字段失效但不提示。** Clash provider 的 `override: skip-cert-verify`
   等字段只作用于 Clash map，现在没有消费端。重命名与 `filter` 仍生效。这些字段用
   户在 App 里看不到，因此不提示，但确实不再生效。
3. **`dialer-proxy` 前置链丢弃但会提示。** 摘要写明「N 个节点的 Clash 专属设置已
   忽略（… 的前置代理（dialer-proxy））」。Xray 有 `dialerProxy` 能力，但 Clash 的
   前置节点是文件内联的，不在节点库里，无法映射成 `preProxyNodeId`。
4. **未在真机验证。** 上述结论来自 JVM 单元测试与静态检查，未安装运行。

## 6. 回滚

改动集中在一个提交范围内，回滚即恢复 `libmihomo.so`、`SsrRuntimeManager.kt`、
`SsrMihomoConfigFactory` 与 `NodeCompatibility` 的 sidecar 分支。数据层**没有**
表结构变更、没有字段改名，因此回滚不需要数据迁移，旧版本可直接读新版本写的数据。
