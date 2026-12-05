<h1 align="center">落点 · Hopoint</h1>

<p align="center">Android 上的 Xray 客户端。一个内核，一个职责：把订阅里的节点连上。</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC97" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-555" alt="arm64-v8a">
  <img src="https://img.shields.io/badge/core-Xray-3DDC97" alt="Xray">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT"></a>
</p>

<p align="center">
  <a href="https://github.com/BOB0098/hopoint/releases/latest"><b>下载最新版</b></a> ·
  <a href="CHANGELOG.md">更新日志</a> ·
  <a href="privacy-policy.html">隐私政策</a>
</p>

---

## 这是什么

一个只做代理的 Android 客户端：导入订阅或单个节点链接，选一个出口，开 VPN。
不自带任何节点，不提供订阅，不收集使用数据。

代理核心是 Xray-core，通过 gomobile 编译成 `libXray.aar` 随包分发。
没有第二个内核——所有节点都由 Xray 原生协议承载。

## 与 PurpleBear 的关系

本项目基于 [mallocfeng/PurpleBear](https://github.com/mallocfeng/PurpleBear)（MIT）改造，
界面骨架、Compose 组件、订阅解析、分流规则和 Tailscale 桥接都来自上游。

从 1.0 起有三处不同：

| 项 | 上游 | 本项目 |
|---|---|---|
| 内核 | Xray + mihomo 双内核 | 仅 Xray |
| 包名 | `com.mallocgfw.app` | `io.github.bob0098.nodepick` |
| 名称 | PurpleBear | 落点 / Hopoint |

**为什么去掉 mihomo。** mihomo 是 GPL-3.0。它虽然跑在独立进程里，但配置由宿主生成、
生命周期由宿主管理，两者构成单一作品，分发即触发传染。移除后少了一个 64 MB 的 `.so`，
也少了一层许可证义务。代价是不再支持 mihomo 独有的协议（如 SSR 原生格式），
这类节点在导入时会给出说明而不是静默丢弃。

## 功能

| 类别 | 内容 |
|---|---|
| 协议 | VLESS、VMess、Trojan、Shadowsocks（含 2022）、SOCKS、HTTP、Hysteria2、WireGuard |
| 传输 | tcp、ws、grpc、http2、httpupgrade、xhttp、kcp |
| 安全 | none、tls、reality；证书固定与 verifyPeerCertByName |
| 订阅 | 链接导入、二维码、剪贴板识别、定时更新、分组管理 |
| 测速 | 单节点与整组并发探测，独立 `:probe` 进程，不阻塞界面 |
| 分流 | 规则集、分应用代理、流媒体分流、预代理链 |
| 其他 | Tailscale 出口、配置备份与恢复、MCP 服务端、多语言（中 / 英 / 俄） |

## 下载

从 [Releases](https://github.com/BOB0098/hopoint/releases/latest) 取
`Hopoint-x.y.z-arm64.apk`，校验值见同页 `SHA256SUMS.txt`。
发布包用项目正式 keystore 签名，同证书版本可直接覆盖升级，数据不丢。

当前最新 **1.0.1**（versionCode 10001）：
SHA256 `a20e888e4a388f99b5ff6bbce74f927280dfa2be08fb5f1cdf9145dfcd679d07`。

只提供 `arm64-v8a`，Android 8.0 及以上。

> **从 0.9.x 升级**：包名变了，Android 视为另一个应用，数据不会自动继承。
> 先在旧版导出配置备份，再在新版导入。新版首次启动会主动提示这一步。

## 从源码构建

需要 JDK 21 与 Android SDK（compileSdk 37.1、targetSdk 35、minSdk 26）。
Paparazzi 截图测试插件要求 JVM 21+，用 JDK 17 会在配置阶段失败。Gradle Wrapper 已内置。

```bash
./gradlew :app:testDebugUnitTest    # 299 个用例
./gradlew :app:assembleDebug
```

发布包需要仓库根目录放 `keystore.properties`（不进版本库）：

```properties
storeFile=keystore/hopoint-release.jks
storePassword=…
keyAlias=hopoint
keyPassword=…
```

没有签名配置时用 Debug 构建。产物在 `app/build/outputs/apk/{debug,release}/`。

### 用 GitHub Actions 出包

没有本地 Android SDK 也能出包，仓库带两个工作流：

| 工作流 | 签名 | 产物 | 用途 |
|---|---|---|---|
| [Build release APK](.github/workflows/build-apk.yml) | 临时生成 | Actions Artifacts | 体验与验证 |
| [Release official signed APK](.github/workflows/release-official.yml) | 正式 keystore | GitHub Release | 正式发布 |

**正式包**：打开 [Actions → Release official signed APK](../../actions/workflows/release-official.yml)，
点 **Run workflow**。正式 keystore 存在仓库 Secrets 里（`RELEASE_KEYSTORE_B64` 等），
构建时临时注入、不进源码库。工作流跑 `assembleRelease`（R8 + 资源压缩）、验签，
然后创建 Release 并上传 APK 与 `SHA256SUMS.txt`。tag 留空时自动用 `versionName` 加上 `v` 前缀。

**体验包**：打开 [Actions → Build release APK](../../actions/workflows/build-apk.yml)，
点 **Run workflow**，从本次 run 的 Artifacts 下载。它用一把**临时生成的密钥**签名，
**仅供体验**：与正式版签名不同，无法覆盖安装正式版，需先卸载。

签名与发版的完整细节见 [docs/RELEASE.md](docs/RELEASE.md)。

`go-core/` 是一份独立的 Go 实现，把「节点字段 → Xray 出站 JSON」重写了一遍，
用 31 个夹具与 Kotlin 侧做差分校验。它不在 APK 里，只作为可执行的规格存在：

```bash
cd go-core && go test ./...
```

## 第三方组件与许可

| 组件 | 许可 | 说明 |
|---|---|---|
| [Xray-core](https://github.com/XTLS/Xray-core) / libXray | MPL-2.0 / LGPL-3.0 | 代理核心，`app/libs/libXray.aar` |
| [Tailscale](https://github.com/tailscale/tailscale) | BSD-3-Clause | 用户态桥接，`tailscale-bridge/` |
| Geo 数据 | 见 `THIRD_PARTY_NOTICES.md` | 随包分发的 `geoip.dat` / `geosite.dat` |

各组件的版本、源码地址与校验值记录在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)，
许可证全文在 `LICENSES/`。

本项目自身以 MIT 发布，见 [LICENSE](LICENSE)。

## 隐私

应用不收集、不上传任何使用数据。唯一的对外请求是：

- 订阅地址更新（地址由你自己填入）
- 更新检查（`api.github.com` 查询本仓库的 latest release）

## 项目结构

| 路径 | 内容 |
|---|---|
| `app/` | Kotlin 源码、Compose 界面、资源、预编译内核与 Geo 数据 |
| `app/src/main/java/com/mallocgfw/app/core/api/` | 内核接口边界，换内核只需改一处 |
| `go-core/` | 出站装配的 Go 实现与差分测试 |
| `tailscale-bridge/` | Tailscale 桥接源码与构建脚本 |
| `docs/` | 内核契约、设计论证、发版说明 |
| `scripts/release.sh` | 测试 → 构建 → 验签 → 出包 |
