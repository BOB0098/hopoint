# AAR 核查记录（2026-12-02）

## 对象
- AndroidLibXrayLite **v26.11.9**（tag 已确认存在，2026-11-10 发布；更新的 v26.11.26 / v26.12.2 也已发布，但与 Xray-core 版本镜像绑定，本项目维持锁定 v26.11.9）
- 官方资产 libv2ray.aar，60.44 MB

## 解包结果（实证，非推测）
AAR 内共 12 个条目，其中 assets/ 下有三个数据文件：

| 文件 | 大小 |
|---|---|
| assets/geoip.dat | 16,475,153 B |
| assets/geosite.dat | 11,372,837 B |
| assets/geoip-only-cn-private.dat | 138,398 B |

这三个文件名与 AndroidLibXrayLite 构建脚本 gen_assets.sh 从 Loyalsoldier 仓库下载的文件完全一致（geoip-only-cn-private.dat 是 Loyalsoldier 特有产物）。

## 结论
- 直接引用官方 AAR，APK 必然内置 Loyalsoldier 数据——复核记录 §2.2 的担忧已证实。
- 按既定方案执行**运行时覆盖**：壳层自带 v2fly dlc.dat（MIT），启动核心时用 xray.location.asset 指向壳层目录，使 AAR 内置 dat 不被加载。
- MVP 联调验收新增一项：抓运行时日志/行为验证路由实际读取的是壳层 dlc.dat；若验证失败，改自编译 AAR（gen_assets.sh 下载源换 v2fly）。
