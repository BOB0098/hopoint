# 设计：移除 mihomo 兼容内核

状态：已完成（代码与构建验证通过，未做真机验证）
日期：2026-12-03
基线：`mallocfeng/PurpleBear` @ `2f6af78e4efe5dddce7a42b11a57076c2cc554cd`

## 1. 为什么必须删

阶段 1 的许可证审计给出结论：`app/src/main/jniLibs/arm64-v8a/libmihomo.so`
是 MetaCubeX/mihomo **v1.19.34** 的官方产物，**逐字节相同**（SHA-256
`1369bebb…`），该 tag 的许可证为 **GPL-3.0-only**。

PurpleBear 用 `ProcessBuilder` 把它作为独立进程拉起，通过本地 SOCKS 端口通信。
这种「独立进程」结构**不构成 GPL 的免责理由**：配置由宿主生成、生命周期由宿主
管理、通信协议为宿主私有，一旦被认定为单一作品，整个应用都要按 GPL 开源。这
与闭源分发的目标直接冲突，无法通过"升级版本"规避——最新的 tag 仍是 GPL。

同时删除的还有 `app/src/main/assets/panel/index.html`（111 KB，无版权头、无出处
说明，若源自 3x-ui 一类模板则可能是 AGPL）。

## 2. 删了什么

### 2.1 二进制与资源

| 文件 | 大小 | 说明 |
|---|---|---|
| `jniLibs/arm64-v8a/libmihomo.so` | 64,007,896 B | GPL-3.0 的代理内核 |
| `assets/licenses/GPL-3.0.txt` | — | 随二进制分发的许可证全文 |
| `LICENSES/GPL-3.0.txt` | — | 源码仓库副本 |
| `assets/panel/index.html` | 113,506 B | 来源不明的内置网页 |

### 2.2 运行时（sidecar 生命周期与配置生成）

| 文件 | 处理 |
|---|---|
| `xray/SsrRuntimeManager.kt`（148 行） | 整文件删除：进程拉起、端口轮询、日志 drain |
| `model/SsrModels.kt` 中的 `SsrMihomoConfigFactory` | 删除：Clash YAML 生成、监听端口分配、`localSocksOutbound` |
| `model/NodeCompatibility.kt` 中的 `MihomoProxy` 类 | 删除：Clash map 的 YAML 展开、`pb-dialer` 链、前置链上限 |
| `xray/XrayConfigFactory.kt` 的 `sidecarNodesFor()` | 删除：为 sidecar 节点分配监听槽位 |
| `xray/RoutedOutboundFallback.kt` 的 `sidecarOutbounds()` | 删除：失败后摘掉 sidecar 分流节点再重试 |
| `xray/LocalProxyRuntime.kt` 的 sidecar 槽位 | 删除：`ssr` / `extraSidecar` / 6 个槽位 → 只保留 SOCKS + HTTP 两个端口 |

### 2.3 导入侧（Clash map 作为运行载体的部分）

| 位置 | 处理 |
|---|---|
| `ImportParser.buildMihomoNode()` | 删除：不再把节点存成 Clash map 交给第二个内核 |
| `ImportParser.attachDialer()`、`markMissingFront()` | 删除：Clash `dialer-proxy` 前置链只在文件内存在，Xray 无法映射到节点库 |
| `ImportParser.clashMapOf()`、`faithful()`、`outboundShape()` | 删除：Xray→Clash 反向转换的忠实性校验 |
| `ImportParser.applyProviderOverride()`、`downloadedProviderCandidates()` | 删除：`override` 字段只能通过 Clash map 表达 |
| `clashContext` / `clashProviders` / `withClashContext()` / `clashNamesOf()` | 删除：只为解析 `dialer-proxy` 的引用而存在 |

### 2.4 远程面板（来源不明的网页）

| 文件 | 处理 |
|---|---|
| `panel/PanelApi.kt`（273 行） | 删除 |
| `panel/PanelService.kt`（325 行） | 删除 |
| `panel/PanelSettings.kt`（56 行） | 删除 |
| `assets/panel/index.html`（113 KB） | 删除 |
| `AndroidManifest.xml` 的 `PanelService` 声明 | 删除 |
| `ui/StatsScreen.kt` 的「远程面板」页签 | 删除（148 行） |

理由：来源不明（P0 许可证风险）、不属于 MVP 11 项功能、且在手机上开启 HTTP
服务会额外暴露连接列表。

## 3. 保留了什么，为什么

### 3.1 保留 `mihomoProxyJson` 字段名

`ServerNode.mihomoProxyJson` 与备份文件里的同名 JSON key **必须保留**。改名会让
老版本导出的备份恢复时丢字段，等于静默删除用户数据（任务书 5.3 禁止）。字段现在
只承载历史数据，不参与任何运行路径。

### 3.2 保留格式解析

`model/MihomoNodes.kt` 重命名为 `model/ProxyFormats.kt`，删掉全部运行时函数后保留
解析能力：Clash YAML、sing-box JSON、Surge / Loon / QuantumultX 文本行、各类分享
链接。这些是**读取别人的配置格式**，不是 mihomo 的衍生代码，格式本身也不受版权
保护。删掉它们会让"导入 Clash 订阅"直接失效，属于产品能力损失而非许可证收益。

### 3.3 保留 SSR 链接解析

`model/SsrModels.kt` 只留 `SsrLinkCodec`：SSR 无法运行，但仍要能识别、命名并说明
原因。其中一条真实规则必须保住：`ssr://` 链接若携带的是 Shadowsocks AEAD / 2022
加密且 `protocol`、`obfs` 均为 `none`/`plain`，它其实是普通 Shadowsocks 节点，走
原生 outbound 可以运行。

### 3.4 保留伪造的 `clash.meta` User-Agent

订阅面板按 UA 决定返回什么格式，去掉它就拿不到 Clash 格式节点列表。字符串已去掉
`mihomo; PurpleBear` 后缀，只保留 `clash.meta/1.19.34`。

## 4. 行为变化

### 4.1 协议覆盖（对 NodePick 节点池的净效果）

节点池 12,007 条的实际分布，与两个客户端对比：

| | 现有 NodePick 客户端 | PurpleBear + mihomo | 本次（PurpleBear 去 mihomo） |
|---|---|---|---|
| VMess / VLESS / Trojan | 支持 | 支持 | 支持 |
| Shadowsocks（AEAD / 2022） | 支持 | 支持 | 支持 |
| **Hysteria2（459 条）** | 不支持 | 支持 | **支持（Xray 原生）** |
| AnyTLS（26 条） | 不支持 | 支持 | 不支持（Xray 无实现） |
| SSR / TUIC / Snell | 不支持 | 支持 | 不支持（节点池为 0 条） |
| 可用合计 | 11,522（95.96%） | 11,981 | **11,981（99.78%）** |

净效果：相比现有客户端多支持 459 条 Hysteria2，少 0 条；相比带 mihomo 的底座少
26 条 AnyTLS，但节点池里这两类互不重叠，总量持平且高于现状。

### 4.2 导入行为变化（逐条）

| 场景 | 之前 | 现在 |
|---|---|---|
| Clash 里 `type: tuic/ssr/snell` | 存成 Clash map，交 mihomo 运行 | 跳过，摘要写明「协议暂不支持（tuic 等）」 |
| Clash 里 `ports:`（Hysteria2 端口跳跃） | 交 mihomo | 拒绝导入，说明「端口跳跃」 |
| Clash 里 `dialer-proxy:` | 存成 `pb-dialer` 链，交 mihomo 展开 | 节点照常导入，摘要写明「前置代理已忽略」 |
| provider 的 `override: skip-cert-verify` 等 | 通过 Clash map 生效 | 忽略（Xray 无对应字段），重命名仍生效 |
| 不带 `ports` 的 Clash 节点 | 先试 Xray，失败再交 mihomo | 只试 Xray，失败即跳过并说明 |
| `ssr://` 但实为 SS2022 | 交 mihomo | 走 Xray 原生 SS 出站（**保留**） |

### 4.3 运行行为变化

- 启动失败不再有「去掉 sidecar 分流节点再重试一次」的兜底。改为**启动前**过滤：
  `RoutedOutboundFallback.unusableOutbounds()` 按 `coreIncompatibility()` 摘掉
  不可运行的分流节点，并把原因写进 `routedFallbackNotice`。少一次失败启动。
- `Hysteria2` 且要求跳过证书校验的节点：QUIC 无法在 TCP 上抓证书做固定，
  `coreIncompatibility()` 现在直接给出「未校验证书，且该传输无法固定证书」，
  不再等到连接时才失败。
- 本地代理端口从 8 个（2 + 6 个 sidecar 槽）降到 2 个，端口与凭据仍每次随机会话。

## 5. 验证

| 项目 | 结果 |
|---|---|
| `:app:assembleDebug` | 成功，APK 61 MB（改造前 87,541,976 B） |
| 单元测试 | **271 用例 / 0 失败**（改造前 226 用例） |
| APK 内 `libmihomo.so` | 不存在 |
| APK 内 `assets/panel/` | 不存在 |
| APK 内 `assets/licenses/GPL-3.0.txt` | 不存在 |
| DEX 内 `SsrRuntimeManager` / `SsrMihomoConfigFactory` / `MihomoProxy` / `PanelService` / `PanelApi` | 全部为 0 命中 |
| DEX 内 `mihomo` 字样 | 只剩 `mihomoProxyJson` / `getMihomoProxyJson`（历史字段，见 3.1） |
| Manifest 权限 | 未新增；删掉 panel 后 `FOREGROUND_SERVICE_SPECIAL_USE` 仍被 MCP 服务使用 |

**未验证**：APK 未在真机安装运行（沙箱无设备、无 KVM）。启动路径、VPN 授权、
真实连接、测速均未跑通。

## 6. 没做的事

### 6.1 Tailscale（阶段 2b）

Tailscale 是 BSD-3-Clause，**没有闭源分发障碍**，与 mihomo 的 GPL 风险性质不同。
但它与核心 VPN 通路**同参数同函数**：`XrayConfigFactory.build()` 收
`tailscale: TailscaleRouting?`，`tailscaleOutbound()` 进 outbounds，
`magicDnsOutbounds()` 进 DNS，`remoteDnsOutbound()` 按 `routeAllTraffic` 选 tag；
`XrayVpnService` 启动时还要调 `TailscaleRuntimeManager`。

耦合规模：41 个文件、22,616 行提到 tailscale，核心文件 807 行 + Go bridge 646 行，
二进制 21.8 MB。移除它要改 `build()` 签名与六个调用点、删一个 UI 页面、改
备份格式。

按任务书 5.4「若确认不影响核心 VPN 通路，则一并移除」，本轮审计结论是**影响**
（同函数、同配置、同服务），因此不满足"一并移除"的前提条件，留作独立阶段，避免
与 GPL 清理在同一批改动里互相掩盖构建错误。

### 6.2 其他未处理项

- ML Kit（4.98 MB，专有，扫码用）：可换 ZXing，属阶段 2b 的瘦身项，不影响许可证合规。
- `geoip.dat` 为 CC-BY-SA-4.0，需在分发时署名并以相同许可提供该数据文件。
  已在 `THIRD_PARTY_NOTICES.md` 记录。
- 体积仍大：`libgojni.so` 31.2 MB + `geoip.dat` 23.8 MB + Tailscale 21.8 MB。
  dex 44 MB 是 debug 未混淆所致，release 会显著下降。

## 7. 风险与遗留

| 风险 | 说明 | 处置 |
|---|---|---|
| 未真机验证 | 界面未渲染、VPN 未连接过 | 交付时明确标注，首次真机测试优先跑三条路径 |
| 26 条 AnyTLS 不可用 | 节点池占 0.2% | 已在导入时说明原因；若未来 Xray 支持 AnyTLS 可再加回 |
| provider `override` 失效 | 只影响 Clash 专属字段 | 摘要不提示（字段本身不可见），重命名与 filter 仍生效 |
| `mihomoProxyJson` 字段名遗留 | 会让人误以为还有依赖 | 已在字段注释说明，仅为备份兼容 |
