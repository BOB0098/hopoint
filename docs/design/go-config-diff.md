# Go 配置装配差分验证（阶段 4b）

阶段 4 的第一阶段只画了 `CoreApi` 边界（见 `CORE_API_SPEC.md`）。本阶段把
**出站装配**——`ServerNode` → Xray outbound JSON——移植到 Go，并用差分测试
证明两边产出完全一致。

不改默认路径：App 仍然用 Kotlin 的 `ManualNodeFactory` 生成配置。Go 实现
只在测试里跑，等覆盖率补齐、真机验证通过、并且批准之后才会切换。

---

## 1. 为什么要差分，而不是直接换

`ManualNodeFactory` 1,948 行里有一半是**导入侧**：分享链接解析、Clash /
sing-box 字段映射、协议默认值、SSR 外壳识别。这些逻辑承载了 12,000 条真实
订阅的兼容性，一次重写等于把已知的坑重新踩一遍。

所以这次只切**装配**这一步：输入已经是结构化的节点字段，输出是 Xray 的
outbound 对象。它的行为边界清晰、可以逐字段比对，也正好是桌面端复用时
唯一需要的部分。

```
分享链接 / Clash / sing-box        Kotlin（不动）
        │
        ▼
   ServerNode / LocalNodeDraft     Kotlin（不动）
        │
        ├──────────────► ManualNodeFactory.buildOutboundConfig   ← 现在用这个
        │
        └──────────────► core.BuildOutbound (Go)                 ← 本阶段新增
                                │
                                ▼
                        outbound JSON（逐字段比对一致）
```

---

## 2. 输入契约

`go-core/node.go` 的 `NodeSpec` 与 Kotlin 的 `LocalNodeDraft` 字段一一对应，
枚举用 Kotlin 的 `name`（`VLESS`、`WS`、`REALITY` 等），避免两端各自定义
一套字符串。

Kotlin 侧的导出函数是 `ManualNodeFactory.buildOutboundConfig(draft, address, port)`，
可见性从 `private` 放宽到 `internal`，只给同模块的夹具导出测试用。

---

## 3. 夹具怎么来

夹具是 **Kotlin 生成的**，不是手写的。这一点很关键：如果夹具是人写的，
比对的就是"我以为 Kotlin 会这么生成"，而不是它实际生成的东西。

```bash
NODEPICK_GOLDEN=1 ./gradlew :app:testDebugUnitTest \
    --tests "com.mallocgfw.app.model.OutboundGoldenExportTest"
```

产物是 `go-core/testdata/*.json`，每个文件：

```json
{
  "name": "vless-ws-tls",
  "node": { "protocol": "VLESS", "transport": "WS", "security": "TLS", ... },
  "expected": { "protocol": "vless", "settings": {...}, "streamSettings": {...} }
}
```

导出时会把没有对应用例的旧夹具删掉——陈旧夹具会让差分看起来是全绿的。

不设 `NODEPICK_GOLDEN=1` 时这个测试直接跳过，所以日常跑单测不会悄悄改写夹具。

---

## 4. 差分怎么跑

```bash
cd go-core && go test ./...
```

`outbound_test.go` 读每个夹具，调用 `BuildOutbound`，把结果 marshal 再
unmarshal 成 `any`（让 `int` 和 `float64` 可比），然后**逐路径**比较：

```
vless-ws-tls: streamSettings.tlsSettings.alpn: missing in Go output
vless-grpc-tls: streamSettings.grpcSettings.user_agent: want Shadowrocket/2.2.62 (string), got  (string)
```

一次跑出所有差异，而不是只报第一个。

### 测试本身有效吗

做了反向验证：把 `"protocol": "vless"` 改成 `"vless-mutated"`，31 个用例里
所有 VLESS 的都失败；改回来全绿。说明夹具确实被读取、比较确实在逐字段做。

---

## 5. 当前覆盖

31 个夹具，覆盖 8 种协议（除 SSR——Xray 没有它的出站）：

| 协议 | 用例 |
|---|---|
| VLESS | tcp / ws / grpc / xhttp / httpupgrade / kcp，none / tls / reality，flow、ALPN、证书固定、verifyPeerCertByName、allowInsecure |
| VMess | tcp / ws / grpc，security 字段 |
| Trojan | tcp / ws / grpc（强制 TLS） |
| Shadowsocks | 普通 AEAD、2022-blake3 |
| SOCKS | 明文、TLS |
| HTTP | 明文、TLS + 自定义 headers |
| Hysteria2 | 基础、Salamander 混淆、证书固定、无 udpIdleTimeout |
| WireGuard | 基础、双栈本地地址 + reserved + mtu/workers/keepAlive/domainStrategy/preSharedKey |

已对齐的行为细节：

- Trojan 无论 draft 写什么，stream security 一律 `tls`
- gRPC 的 `user_agent` 是 `Shadowrocket/2.2.62`，`authority` 取 host，host 空时取 serverName
- `tlsSettings.allowInsecure` 只在既没有 pin 也没有 verifyPeerCertByName 时才写（Xray 26 不接受它，运行前会被 `migrateOutboundForCurrentCore` 换掉）
- gRPC 在 TLS 下的默认 ALPN 是 `h2,http/1.1`，其它传输没有默认值
- REALITY 的 `alpn` 只在 gRPC 下写
- `pinnedPeerCertSha256` 会去掉冒号、转小写，并校验 64 位十六进制

未覆盖：

- **SSR**：Xray 本身不支持，Kotlin 侧直接报错，没有可比对的产物
- **路由 / DNS / 规则 / 预代理链**：仍在 Kotlin，属下一阶段

---

## 6. 切换条件

按 `CORE_API_SPEC.md` 的约定，只有下面全部满足才会把默认路径切到 Go：

1. 31 个夹具全绿
2. 预代理链（`dialerProxy`）与 tag 命名也在 Go 侧对齐
3. 真机跑通至少 20 个真实节点（含 Hysteria2、REALITY、SS2022）
4. 明确批准

在此之前，Go 实现不进 APK，只作为可执行的规格存在。
