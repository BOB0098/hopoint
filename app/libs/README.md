# app/libs — 核心 AAR 放置处（不入库）

构建前把下面两个文件下载到本目录（.gitignore 已排除 *.aar）：

| 文件 | 版本 | 来源 | 许可证 |
|---|---|---|---|
| libv2ray.aar | v26.11.9 | https://github.com/2dust/AndroidLibXrayLite/releases/tag/v26.11.9 | LGPL-3.0（含 Xray-core v26.11.9，MPL-2.0） |
| hev-socks5-tunnel.aar | 2.20.0 | https://github.com/heiher/hev-socks5-tunnel/releases/tag/2.20.0 | MIT |

注意：libv2ray.aar 内置了 Loyalsoldier 的 geoip/geosite 数据（已解包实证，见 docs/AAR核查记录.md）。
运行时由 CoreBridge 用壳层自带的 v2fly dlc.dat 覆盖资产目录，AAR 内置数据不被加载。
