# NodePick · 节点优选

自带优选节点池的 Android 客户端（闭源项目，私有仓库）。

- 应用名：NodePick 节点优选
- 包名（applicationId）：`io.github.bob0098.nodepick`
- 节点数据源：[BOB0098/nodes](https://github.com/BOB0098/nodes)（优选 / 稳定 / 低延迟等预筛分组）
- 技术栈：Kotlin 自研壳 + Xray-core (MPL-2.0) / AndroidLibXrayLite (LGPL-3.0) + hev-socks5-tunnel (MIT)；v1.1 加 Hysteria (MIT) 副核心
- 定位：功能对标 MikuRay，体验借鉴 FlClash / Hiddify 的产品设计（不使用其 GPL 代码）

## 文档
- [项目方案包](docs/项目方案包.md) — 定位、架构、MVP 范围、验收标准、风险、决策记录
- [许可证审计表](docs/许可证审计表.md) — 组件版本锁定与禁用清单
- [竞品对标清单](docs/竞品对标清单.md)
- [优点吸收清单](docs/优点吸收清单.md)

## 状态
2026-12-02 立项：方案包 v1.0、MVP 功能表冻结版已入库；Android 项目骨架已搭（单 app 模块，空壳首页 + 开源声明页 + VpnService 骨架），核心接线待联调。

UI 方向：对标 FlClash —— Material You / 动态取色、卡片化仪表盘布局（只借鉴设计，不用其 GPL 代码）。
