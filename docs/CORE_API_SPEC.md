# CORE_API_SPEC

NodePick 核心接口规范 · v1（`CORE_API_VERSION = 1`）

本文件定义 App 与"运行隧道的那一层"之间唯一的契约。当前实现是 `XrayCoreApi`
（Kotlin，包装随包分发的 Xray 二进制）；目标实现是一个 Go 共享核心，通过 JNI
提供同样的语义，供 Android / Windows / Linux 共用。

阶段 4 的第一阶段只做一件事：**把边界画出来**。所以这份规范同时是设计文档和
验收依据——接口里出现的每个字段，都在当前代码里有真实来源；接口没写的，就
不属于核心。

---

## 1. 现状：PurpleBear 的 Xray 集成方式

先看底座已经有什么，避免重复封装（任务书 7.2 的要求）。

| 层 | 现状 | 结论 |
|---|---|---|
| 二进制 | `app/libs/libXray.aar`，内含 `jni/arm64-v8a/libgojni.so`（31.2 MB，gomobile 构建） | 保持 |
| 调用方式 | `LibXray.invoke(jsonString): String`，请求 `{apiVersion:3, method, payload}`，响应 `{success, data, error}` | **已是 RPC 形态，Go 侧可原样对齐** |
| 配置生成 | `XrayConfigFactory`（1,462 行，Kotlin）→ Xray JSON | 阶段 4 第二阶段的候选迁移项 |
| 进程内生命周期 | `XrayCoreManager`（单例，`coreLock` 串行化） | 保持，作为适配器后端 |
| 隧道承载 | `XrayVpnService`（1,976 行）：`VpnService` + TUN fd 传给内核 | 保持由 Kotlin 负责，Go 不接管 |
| 状态 | `VpnRuntimeStore`（隧道）+ `XrayCoreManager.snapshot`（内核） | 合并为 `CoreApi.status`，见 §5 |
| 测速 | `NodeLatencyTester` / `NodeSpeedTester`（独立临时实例或直连探测） | 保持，适配器转发 |
| 日志 | `AppLogManager`（文件 + logcat） | 保持，适配器读文件尾部 |

**关键约束：libXray 是进程级单例。** 同一时刻只能有一个内核实例；独立实例与
VPN 隧道共用同一个全局注册表（dialer/listener controller 只注册一次，见
`XrayVpnService.SocketProtector` 的注释）。因此 `CoreApi` 也是单例，位置在
`CoreApiProvider`，不提供多实例构造。

---

## 2. 分层与依赖方向

```
UI (Compose) ──┐
MCP tools ─────┼──> CoreApi (core/api)  ──> XrayCoreApi ──> 现有实现
Wi-Fi 规则 ────┘                                   │
                                            AppController / XrayVpnService
                                            XrayCoreManager / Testers
```

规则：

1. **向下依赖，不向上。** `core/api` 不 import `ui`、不 import Compose。
2. **节点库与设置在线上方。** 核心只接受 `nodeId`，不持有 `ServerNode`，
   不读 `AppSettings`。节点解析、去重、分组、评分都留在上层。
3. **平台职责留在平台。** VPN 授权、`VpnService`、通知、前台服务、TUN fd 由
   Kotlin 负责；Go 核心只接收一个已建立的 fd。
4. **不重复封装。** 核心不实现 Xray 已有的协议、路由、DNS 能力，只做装配与
   生命周期。

---

## 3. 接口

```kotlin
interface CoreApi {
    val apiVersion: Int
    val status: StateFlow<CoreStatus>
    val events: SharedFlow<CoreEvent>

    suspend fun initialize(config: CoreConfig): CoreStatus
    suspend fun start(nodeId: String): Result<CoreSession>
    suspend fun stop(internal: Boolean = false): Result<Unit>
    suspend fun switchNode(nodeId: String): Result<CoreSession>
    fun statistics(): CoreStatistics
    suspend fun testLatency(nodeId: String): Result<LatencySample>
    suspend fun testDownload(nodeId: String): Result<SpeedSample>
    fun logs(limit: Int = 200): List<CoreLogEntry>
}
```

| 规范名（任务书 7.3） | Kotlin | Go（JNI 方法名） | 语义 |
|---|---|---|---|
| `Initialize(config)` | `initialize` | `CoreInitialize` | 加载内核与资产。幂等 |
| `Start(node)` | `start(nodeId)` | `CoreStart` | 起隧道或重连。幂等 |
| `Stop()` | `stop(internal)` | `CoreStop` | 拆隧道 |
| `SwitchNode(node)` | `switchNode(nodeId)` | `CoreSwitchNode` | 在已有连接上换出口 |
| `GetStatus()` | `status` / `CoreStatus` | `CoreGetStatus` | 当前状态，推送式 |
| `GetStatistics()` | `statistics()` | `CoreGetStatistics` | 计数与速率 |
| `TestLatency(node)` | `testLatency(nodeId)` | `CoreTestLatency` | 不改动隧道的延迟测量 |
| `TestDownload(node)` | `testDownload(nodeId)` | `CoreTestDownload` | 下载吞吐 |
| `GetLogs()` | `logs(limit)` | `CoreGetLogs` | 最近 N 行 |
| `SubscribeEvents()` | `events` | `CoreSubscribeEvents` | 状态/切换事件推送 |

### 3.1 为什么用 `nodeId` 而不是节点对象

任务书 7.3 要求"统一节点数据模型，避免两端各自定义一套不兼容格式"。第一
阶段的答案是：**核心不定义节点模型，只认 id**。节点模型由上层（`ServerNode`
+ `ProxyFormats`）拥有，它已经承载了 12,000 条真实节点的解析、归一化与兼容性
判定。

Go 侧需要节点定义时，走单独的回调接口（第二阶段引入）：

```kotlin
interface NodeSource {           // 尚未实现，第二阶段的接口草稿
    fun node(nodeId: String): CoreNodeDefinition?
}
```

这样"节点格式"只有一份，不存在两套需要保持同步的 schema。

### 3.2 幂等规则

| 调用 | 已处在该状态时 |
|---|---|
| `initialize` | 直接返回当前 `status`，不重复加载 |
| `start(id)`，且 `id` 已连接 | 返回现有 `CoreSession`，不重启隧道 |
| `start(id)`，另一个节点在跑 | 断开旧连接后连新节点（等同 `switchNode`） |
| `stop()`，本来就没连接 | 返回成功 |
| `stop()`，正在 `Disconnecting` | 返回成功，不叠加拆链 |

### 3.3 并发规则

- `start` / `stop` / `switchNode` 在核心内部串行（对应 `XrayCoreManager.coreLock`）。
  调用方可以并发调用，结果按调用顺序生效，不会出现两个隧道。
- `status` / `statistics` / `logs` 是只读快照，任意线程可调，不阻塞。
- `testLatency` / `testDownload` 可能与 `start` 竞争同一个内核单例：
  `XrayCoreManager.start` 已有守卫——VPN 在跑时拒绝启动独立实例。适配器
  把这守卫翻译成 `CoreFailure(Rejected)`，不吞掉。

---

## 4. 数据模型

字段名在 Kotlin 与 JSON 中一致（camelCase），与现有 libXray 的 `apiVersion`
风格统一，避免大小写映射层。

### CoreConfig

| 字段 | 类型 | 说明 |
|---|---|---|
| `assetDir` | string | 资产目录（geo 数据等） |
| `workDir` | string | 运行时目录 |
| `logLevel` | enum | `ERROR` / `WARNING` / `INFO` / `DEBUG` |
| `apiVersion` | int | 调用方期望的接口版本 |

当前 `XrayCoreApi` 从 `Context` 自行推导路径（`filesDir/xray-runtime/<abi>`），
`config` 只用于**一致性校验**：路径不符时写一条日志，不改变行为。Go 实现将
以这两个路径为准，届时校验逻辑删除。

### CoreStatus

| 字段 | 类型 | 说明 |
|---|---|---|
| `phase` | enum | 见 §5 |
| `nodeId` | string? | 隧道当前使用的节点；独立实例为 null |
| `nodeName` | string? | 展示用 |
| `message` | string? | 用户可读的说明（失败原因、进度） |
| `sinceMs` | long | 进入当前 `phase` 的时刻（epoch ms） |
| `version` | string? | 内核版本，如 `Xray 26.11.9` |
| `abi` | string? | 资产 ABI，如 `arm64-v8a` |
| `socksPort` / `httpPort` | int? | 独立实例的本地端口，隧道模式下为 null |
| `standalone` | bool | true 表示内核在跑但不由 VpnService 承载（测速临时实例） |

### CoreSession / CoreStatistics / LatencySample / SpeedSample / CoreLogEntry

见 `core/api/CoreTypes.kt`，字段含义写在注释里。要点：

- `CoreStatistics.durationMs` 由隧道侧维护，核心不自己计时。
- `LatencySample.viaCore` 区分"经内核探测"与"直连 TCP/TLS 探测"：两者的
  数值不可直接比较，展示时必须能区分（V2.1 任务书的"不虚报"要求）。
- `CoreLogEntry.timestamp` 是展示文本，不保证可解析；Go 侧可以给任意格式。

---

## 5. 状态映射表（必须两端一致）

输入是两个既有状态源：隧道（`ConnectionStatus`）与内核（`XrayCoreStatus`）。
**隧道优先**——用户看到的是隧道，内核状态只用于细分"没有隧道时"的情况。

| 隧道 | 内核 | phase | standalone |
|---|---|---|---|
| `Connecting` | 任意 | `Connecting` | false |
| `Connected` | 任意 | `Connected` | false |
| `Disconnecting` | 任意 | `Disconnecting` | false |
| `Disconnected` | `Running` | `Connected` | **true** |
| `Disconnected` | `Failed` | `Failed` | false |
| `Disconnected` | `Preparing` / `Starting` | `Preparing` | false |
| `Disconnected` | `Idle` / `Ready` | `Idle` | false |

为什么"隧道 Connecting + 内核 Failed"仍是 `Connecting`：服务在重试，此时报
失败会让界面闪一下"失败"再变"连接中"，用户以为出了问题。真正的失败是
`XrayVpnService` 放弃重试并把隧道置为 `Disconnected` 之后的状态。

这张表由 `CoreStatusMappingTest`（9 个用例）锁定。

---

## 6. 错误码

`CoreFailure(code, message, detail, cause)`。调用方按 `code` 分支，`message`
只用于展示。

| code | 产生条件 | 当前实现 |
|---|---|---|
| `NodeNotFound` | 节点库里没有该 id | 适配器先查 `AppController.current().servers` |
| `UnsupportedNode` | `NodeCompatibility.coreIncompatibility()` 非空 | 阶段 2 的单内核判定，含 Hysteria2 无证书固定、anytls、纯 SSR |
| `VpnPermissionMissing` | `VpnService.prepare() != null` | `AppController.vpnPermissionGranted()` |
| `Rejected` | 内核拒绝配置，或测速/连接被守卫拒绝 | `AppController.connect` 的失败原因、测速异常 |
| `NotConnected` | `switchNode` 时隧道未建立 | 读 `VpnRuntimeStore` |
| `BlockedByLockdown` | 常开 VPN + 屏蔽非 VPN 连接 | `VpnServiceController.manualDisconnectBlocked()` |
| `Timeout` | 等待状态超时 | 当前适配器未产生，为 Go 实现保留 |
| `Internal` | 其他异常 | 兜底，保留 `cause` |

约定：**适配器不解析错误字符串来分类**。`NodeNotFound` / `UnsupportedNode` /
`VpnPermissionMissing` 都在调用前独立判定，只有 `Rejected` 沿用现有实现的
message。

---

## 7. 生命周期与线程

```
进程启动
  ├─ UI 打开 ──> CoreApiProvider.installDefault(context) ──> initialize()  （预热）
  └─ MCP 服务 ─> CoreApiProvider.installDefault(this)      （惰性：首次 start 时加载）

start(id):
  ensureInitialized() → 查节点 → 兼容性判定 → VPN 权限检查 → AppController.connect
stop():
  AppController.disconnect（未加载内核时直接执行，不触发加载）
```

- 所有 `suspend` 方法内部自行切到 `Dispatchers.IO`；调用方不需要包
  `withContext`。
- `status` 由 `combine(VpnRuntimeStore.snapshot, XrayCoreManager.snapshot)`
  在 `Dispatchers.Default` 上派生，赋值给 `MutableStateFlow`，Compose 可直接
  `collectAsState()`。
- `events` 是 `MutableSharedFlow(extraBufferCapacity = 32)`，`tryEmit`：状态
  订阅者接不到也不阻塞核心。只在 `phase` 或 `nodeId` 变化时发。
- `initialize` **不是必须的前置调用**。MCP 请求可能在 UI 从未打开时到达，
  `start` 会自行加载。

---

## 8. 版本协商

`CoreConfig.apiVersion` 与 `CoreApi.apiVersion` 都必须是 `CORE_API_VERSION`。
不匹配时：

- 当前实现：写一条 `core api version X != Y` 日志，继续运行（兼容旧调用方）。
- Go 实现：**必须拒绝初始化**，返回 `CoreFailure(Internal, "api version mismatch")`。
  理由：跨语言 ABI 不匹配会导致崩溃，而不是降级。

---

## 9. Go 实现路线（第二阶段起）

任务书 7.4 的三个阶段，映射到具体动作：

**第一阶段（已完成）**
- 定义 `CoreApi` + 数据模型 + 错误码 + 本文档。
- 现有调用点接入：UI 的初始化、MCP 的 connect / disconnect / switch_node。
- 不加任何 Go 代码，不改变运行时行为。

**第二阶段（待批准）**
- 用 Go 重写 `XrayConfigFactory` 的配置装配（1,462 行，纯函数式，最适合迁移）。
- 通过 `LibXray.invoke` 同样的 JSON-RPC 形态暴露 `CoreBuildConfig(nodeId)`。
- Kotlin 侧保留 `XrayConfigFactory` 作为对照实现，用现有单测做差分验证：
  同一节点，两份配置语义等价（JSON 规范化后比较）。
- 只有在差分测试全绿后才切换默认路径。

**第三阶段（待批准）**
- 生命周期与日志搬进 Go（`CoreStart` / `CoreStop` / `CoreGetLogs`）。
- Android 的 `VpnService`、通知、权限仍留在 Kotlin。
- 桌面端复用同一个 Go core，UI 另做。

不做的事：不为了"用 Go"重新实现 Xray 的协议栈；不让 Go 接管 Android 权限流程；
不在 Android 未稳定时启动桌面端。

---

## 10. 迁移检查清单

从当前实现换到 Go 实现时，逐条确认：

- [ ] `CoreStatusMappingTest` 9 个用例在 Go 侧等价实现上通过
- [ ] `CoreLogParserTest` 3 个用例通过（或 Go 侧直接返回结构化日志，删除解析）
- [ ] `start` 对同一节点的幂等性：连点两次不重启隧道
- [ ] `stop` 在未连接时返回成功
- [ ] `switchNode` 在未连接时返回 `NotConnected`
- [ ] 节点不支持的报错码是 `UnsupportedNode`，message 与 `NodeCompatibility` 一致
- [ ] lockdown 下 `stop` 返回 `BlockedByLockdown`，且不拆隧道
- [ ] `testLatency` 在 VPN 已连接时不打断隧道（复用现有守卫）
- [ ] `status.standalone` 在测速临时实例期间为 true
- [ ] `apiVersion` 不匹配时拒绝初始化

---

## 11. 本阶段的边界

明确不在本阶段做的：

- 不改 UI 的状态消费方式（`MallocGfwApp` 仍直接读 `XrayCoreManager.snapshot`
  渲染内核信息；`CoreApi.status` 目前由初始化流程与 MCP 使用）。
- 不迁移 `XrayConfigFactory`、`XrayVpnService`、`AppController`。
- 不引入 Go 构建链（`gomobile` / NDK 交叉编译）。
- 不改 `applicationId`（属阶段 5）。
