# NodePick 反馈后端设计与 API 契约

> 对应任务书 §4（第二层：用户真实反馈）、§6（可信度）、§13 阶段 3（"先交付服务端设计、API 文档、部署要求和安全评审，不要擅自引入高成本基础设施"）
> 状态：**设计稿。尚未实现、未部署、未采购任何资源。**
> 客户端侧的对应实现：`FeedbackPolicy`（准入判定）、`FeedbackBatch`（载荷白名单）、`CrowdAggregateParser`（聚合消费）。

---

## 一、目标与非目标

### 目标

1. 收集**匿名、最小化**的节点质量样本，按「节点 × 用户地区 × 时间」聚合。
2. 发布一份客户端可直接消费的静态聚合文件，读路径零鉴权、可缓存、可 CDN。
3. 样本不足时**不产出结论**：宁可没有数据，也不给一个看起来精确的假分数。
4. 用户可随时关闭上传，关闭后所有本地功能不受影响。
5. 全链路成本可控在**每月 ¥100 以内**（1 万 DAU 量级），不引入 K8s、消息队列、数据仓库。

### 非目标（明确不做）

- 不做账号体系、不做用户画像、不做行为分析。
- 不收集访问目标、域名、流量内容（产品本身也不采集）。
- 不做实时排行（聚合按小时/天跑，节点质量本来也不该分钟级波动）。
- 不做机器学习排序（现阶段的 Wilson + 时间衰减足够且可解释）。

---

## 二、架构

```
                 ┌──────────────────────────────┐
  App(授权后) ──► │ POST /v1/feedback  (HTTPS)   │
                 │ 批量 ≤200 条，幂等去重        │
                 └──────────────┬───────────────┘
                                │ 校验/限流/去重
                                ▼
                      ┌──────────────────┐
                      │  samples 表       │  原始样本，保留 30 天
                      └────────┬─────────┘
                               │ 每小时 rollup
                               ▼
                      ┌──────────────────┐
                      │  aggregates 表    │  按 (node, region, 日) 汇总
                      └────────┬─────────┘
                               │ 每 6 小时导出
                               ▼
        ┌──────────────────────────────────────────┐
        │ quality_aggregate.json（静态文件）         │
        │ → 节点池仓库 data/ 或对象存储 + CDN        │
        └──────────────────┬───────────────────────┘
                           │ GET（无鉴权、可缓存）
                           ▼
                        App 拉取聚合
```

**为什么读路径是静态文件而不是查询 API**：

- 12,000 节点的聚合结果只有几百 KB，静态文件可以被 CDN/raw.githubusercontent 缓存，边际成本接近 0；
- 没有查询 API 就没有鉴权、限流、注入面；
- 客户端已经在拉 `nodecheck.json`，多拉一个同源文件不增加架构复杂度；
- 出问题时把文件删掉/回滚上一个 commit 即可，不需要回滚服务。

**写路径必须是一个小服务**，因为要做校验、限流、去重、防刷。

---

## 三、技术选型与成本

### 方案对比

| 方案 | 组成 | 月成本（1 万 DAU） | 优点 | 缺点 |
|---|---|---|---|---|
| A. 境内云函数 | 腾讯云函数 + TDSQL-C Serverless + COS | ¥50–200 | 国内访问快、生态全 | **域名需 ICP 备案**，个人开发者周期长；冷启动 |
| B. Cloudflare | Workers + D1 + R2 | $0–5 | 免运维、免费额度大 | 中国大陆访问不稳定，写请求易失败 |
| C. 香港轻量 VPS | 2C2G + PostgreSQL/SQLite + Nginx + 定时任务 | ¥70–120 | **无需备案**、完全可控、延迟可接受 | 需自己运维（systemd + 备份 + 监控） |

### 推荐：方案 C

理由很实际：

1. **免备案**。境内服务器 + 域名必须备案，这是数周级的流程，会直接卡住"先跑通再优化"的节奏。
2. **写路径 QPS 极低**。假设 1 万 DAU、人均每天 1 个批次，摊到全天不到 0.12 QPS，2C2G 绰绰有余。
3. **读路径不经过这台机器**（走 GitHub raw / 对象存储），所以它挂了也不影响客户端读聚合，只影响新样本入库。
4. 单机 + 每日备份 + 一份 `docker-compose.yml` 就能讲清楚，不需要 K8s。

**成本明细**

| 项 | 规格 | 月成本 |
|---|---|---|
| 香港轻量 VPS | 2 vCPU / 2 GB / 30 GB SSD / 1 TB 流量 | ¥70–100 |
| 域名 | `.com`，香港服务器无需备案 | ¥5（年费摊月） |
| TLS | Let's Encrypt 自动续期 | ¥0 |
| 对象存储/CDN（可选） | 聚合文件 < 1 MB，日更 4 次 | ¥0–10 |
| 备份 | 异地对象存储，日备 | ¥1 |
| **合计** | | **¥80–120 / 月** |

**带宽估算**：单条样本 ≈ 180 字节 JSON，200 条/批 ≈ 36 KB；1 万 DAU × 1 批/天 ≈ 360 MB/天 ≈ 11 GB/月，远低于 1 TB 套餐。

### 技术栈

- 语言：**Go 1.22**（单二进制、内存占用低、`database/sql` 够用）或 **Node 20 + Fastify**（若更熟悉 TS）。
- 数据库：**PostgreSQL 16**。SQLite 也够，但并发写 + 定时聚合时 Postgres 的 `ON CONFLICT` 与窗口函数更省心。
- 反向代理：Caddy（自动 HTTPS，配置 5 行）。
- 定时任务：systemd timer 或 cron，跑 rollup 与导出。
- 部署：Docker Compose（app + postgres + caddy），一条 `docker compose up -d`。

---

## 四、数据模型

```sql
-- 原始样本，保留 30 天
CREATE TABLE samples (
  id            BIGSERIAL PRIMARY KEY,
  node_id       TEXT        NOT NULL,          -- 节点指纹（节点池公开值）
  region        TEXT        NOT NULL,          -- MAINLAND / EUROPE / ...
  network       TEXT        NOT NULL,          -- WIFI / CELLULAR / ...
  carrier       TEXT,                          -- 可空，仅可靠识别时
  tested_at     BIGINT      NOT NULL,          -- 客户端时间（已做合理区间裁剪）
  received_at   BIGINT      NOT NULL,
  ok            BOOLEAN     NOT NULL,
  conn_ms       INTEGER,
  proxy_ms      INTEGER,
  bps           BIGINT,
  failure       TEXT,
  app_version   TEXT        NOT NULL,
  contributor   TEXT        NOT NULL,          -- 令牌的 HMAC，不存原值
  ip_hash       TEXT                           -- 当轮盐哈希，仅用于限流，7 天后清空
);

-- 幂等键：同一贡献者、同一节点、同一 6 小时窗口只收一条
CREATE UNIQUE INDEX ux_samples_dedup
  ON samples (contributor, node_id, (tested_at / 21600000));

CREATE INDEX ix_samples_node_region_time ON samples (node_id, region, tested_at);
CREATE INDEX ix_samples_received ON samples (received_at);

-- 日粒度汇总，保留 180 天
CREATE TABLE daily_node_region (
  day           DATE    NOT NULL,
  node_id       TEXT    NOT NULL,
  region        TEXT    NOT NULL,
  n             INTEGER NOT NULL,
  ok            INTEGER NOT NULL,
  users         INTEGER NOT NULL,   -- COUNT(DISTINCT contributor)
  lat_sum       DOUBLE PRECISION,
  lat_sq_sum    DOUBLE PRECISION,
  bps_sum       DOUBLE PRECISION,
  bps_n         INTEGER,
  lat_n         INTEGER,
  PRIMARY KEY (day, node_id, region)
);
```

**为什么存 `lat_sum` / `lat_sq_sum`**：聚合时直接得到均值与总体标准差，不需要把 30 天原始样本重新扫一遍；也避免把逐条延迟留着（少一份可被关联的数据）。

### 保留期

| 数据 | 保留 | 到期动作 |
|---|---|---|
| 原始样本 | 30 天 | 物理删除 |
| `ip_hash` | 7 天 | `UPDATE samples SET ip_hash = NULL` |
| 日汇总 | 180 天 | 物理删除 |
| 聚合文件 | 覆盖式，仅保留最近 30 个版本 | 旧文件删除（git 历史除外） |

---

## 五、API 契约

统一前缀 `/v1`，全部 HTTPS，请求与响应均为 `application/json; charset=utf-8`。

### 5.1 领取贡献令牌

```
POST /v1/token
Content-Type: application/json

{ "appVersion": "0.1.0" }
```

响应 `200`：

```json
{ "token": "b64url-32-bytes", "consentVersion": 1 }
```

- 令牌是 32 字节随机数的 base64url，**不含任何设备信息**。
- 服务端只存 `HMAC-SHA256(serverPepper, token)`，原值不落库。
- 限流：单 IP 每小时 5 次、每天 20 次。
- 可选加固：接入 Play Integrity，未通过的请求仍发令牌但标记 `low_trust`，其样本在聚合时降权（见 §6.4）。

### 5.2 上传样本

```
POST /v1/feedback
Content-Type: application/json
X-NodePick-Token: <token>

{
  "schema": 1,
  "token": "<token>",
  "appVersion": "0.1.0",
  "samples": [
    {
      "nodeId": "9f2c...",           // 节点指纹
      "region": "MAINLAND",
      "networkType": "WIFI",
      "carrier": "TELECOM",          // 可省略
      "testedAt": 1796205600000,
      "connectionSuccess": true,
      "connectionLatencyMs": 120,
      "proxyLatencyMs": 158,         // 可省略
      "downloadBytesPerSec": 2400000,// 可省略
      "failureType": "TIMEOUT"       // 成功时省略
    }
  ]
}
```

响应 `202`：

```json
{ "accepted": 18, "duplicated": 2, "rejected": 0, "reasons": {} }
```

**服务端校验（任一不满足即整条拒绝，并计入 `reasons`）**

| 规则 | 拒绝原因 |
|---|---|
| `schema != 1` | `schema` |
| 样本数 0 或 > 200 | `batch_size` |
| 出现白名单外的字段 | `unknown_field`（**严格模式**，防止客户端未来误传敏感字段） |
| `region` 不在枚举内或为 `UNKNOWN` | `region` |
| `networkType` 不在枚举内 | `network` |
| `proxyMs` 存在但 `ok=false` | `inconsistent` |
| `ok=false` 但无 `failureType` | `inconsistent` |
| `testedAt` 比服务器时间超前 1 天或落后 30 天 | `tested_at` |
| `proxyMs < 1` 或 `> 60000` | `outlier_latency` |
| `bps < 0` 或 `> 1 Gbps` | `outlier_speed` |
| 同批内 `(nodeId, testedAt/6h)` 重复 | 只收首条，计 `duplicated` |

**幂等**：`(contributor, node_id, tested_at/6h)` 唯一索引 + `ON CONFLICT DO NOTHING`。客户端重试不会重复计分。

### 5.3 读取聚合（可选，主路径是静态文件）

```
GET /v1/aggregate?window=14
```

返回与 `quality_aggregate.json` 完全一致的结构（见 §7）。用于排查与自测；客户端默认直接读静态文件。

### 5.4 删除我的贡献

```
DELETE /v1/contributor
X-NodePick-Token: <token>
```

响应 `200 { "deleted": 137 }`。物理删除该令牌下全部原始样本，并触发当日汇总重算。

**这条是合规底线**：用户不需要理由，不需要账号，凭本机令牌即可删除自己贡献过的全部数据。

### 5.5 健康检查

```
GET /healthz → 200 {"status":"ok","db":"ok"}
```

### 5.6 错误码

| HTTP | 含义 | 客户端行为 |
|---|---|---|
| 400 | 载荷非法 | 丢弃该批，记录日志，不重试 |
| 401 | 令牌无效/已删除 | 停止上传，提示重新授权 |
| 413 | 批次过大 | 拆批重试 |
| 429 | 触发限流 | 指数退避（1m / 5m / 30m），当天不再重试 |
| 503 | 服务端暂时不可用 | 保留队列，下次同步重试 |

---

## 六、防刷与数据可信

这是整套设计里最容易被低估的部分。一个公开的上报接口，默认假设是"会有人刷"。

### 6.1 三层限流

| 层 | 规则 | 目的 |
|---|---|---|
| IP | 每小时 60 次请求 | 挡住脚本扫接口 |
| 令牌 | 每小时 60 条样本、每天 600 条 | 挡住单设备刷量 |
| 节点 | 单令牌对单节点每天最多 4 条（6 小时窗口） | 挡住"盯住一个节点刷" |

限流状态存 Redis 或 Postgres 计数表，窗口滑动用固定窗口即可（精度够用，实现简单）。

### 6.2 幂等与去重

唯一索引在数据库层兜底，不依赖客户端"保证不重发"。客户端超时重试是常态，没有幂等键就会把一次测速变成三条样本。

### 6.3 统计异常剔除

- 单条延迟/速度超物理范围直接拒（见 §5.2）。
- 同一 `(节点, 地区, 日)` 内，若某贡献者样本数 > 该组总样本的 20%，**该贡献者在本组的样本全部剔除**后重算。这条专门对付"一个人把某个节点刷成第一"。
- 成功率与延迟同时异常（例如成功率 100% 但延迟 5ms）不单独处理——Wilson 下界 + 最小样本门槛已经能压住小样本噪声，额外的启发式规则只会带来误杀。

### 6.4 令牌可信度分级

| 等级 | 条件 | 聚合权重 |
|---|---|---|
| `normal` | 默认 | 1.0 |
| `low_trust` | Play Integrity 未通过 / 单 IP 当日领取令牌 > 20 个 | 0.3 |

权重只影响聚合时的 `users` 与 `n` 计数，不改变单条样本的有效性判定。

### 6.5 聚合发布门槛

**不满足以下条件，该 (节点, 地区) 不出现在聚合文件里**：

- 有效样本 ≥ 5
- 独立用户 ≥ 3
- 覆盖天数 ≥ 1

这与客户端 `QualityLevelResolver` 的阈值一致。低于门槛就让它"没有数据"，客户端会显示"国内数据不足"——比给一个 3 个样本的 100% 成功率要好得多。

---

## 七、聚合文件格式

```json
{
  "schema": 1,
  "generatedAt": "2026-12-02T10:00:00Z",
  "windowDays": 14,
  "regions": {
    "MAINLAND": {
      "9f2c8a...": {
        "n": 42, "ok": 39, "users": 12, "days": 5,
        "latMs": 128.4, "latStdMs": 31.2, "bps": 2400000,
        "lastAt": "2026-12-02T09:41:00Z"
      }
    },
    "EUROPE": { "...": {} }
  }
}
```

字段语义与客户端 `AggregateStat` 一一对应：

| 字段 | 类型 | 含义 |
|---|---|---|
| `n` | int | 窗口内有效样本数（已去重） |
| `ok` | int | 其中成功数 |
| `users` | int | 独立贡献者数 |
| `days` | int | 覆盖的不同日期数 |
| `latMs` | double? | 代理延迟均值（**不是** TCP 连接耗时） |
| `latStdMs` | double? | 延迟总体标准差，用于稳定性 |
| `bps` | double? | 下载速度均值（字节/秒） |
| `lastAt` | ISO/epoch | 该组最近一条样本时间 |

### 发布流程

1. 每小时：`samples` → `daily_node_region` 增量汇总。
2. 每 6 小时：按 14 天窗口合并日汇总 → 过滤门槛 → 生成 JSON。
3. 写入方式（二选一）：
   - **提交到节点池仓库** `data/quality_aggregate.json`：有版本历史、可回滚、免费托管；
   - **上传对象存储 + CDN**：更新更快，但要维护缓存刷新。
   
   推荐前者：与 `nodecheck.json` 同源，客户端只信任一个域名。
4. 保留最近 30 个版本，便于回溯"某天排名为什么突变"。

### 与现有发布物的兼容

- `nodes.json` / `picks.json` / `nodecheck.json` **完全不动**，现有订阅使用者零影响。
- `quality_aggregate.json` 是**新增文件**，旧客户端不请求它，新客户端拿不到就当无数据。
- **回滚方案**：停止发布 + 删除该文件。客户端 `fetchOrNull` 返回 null，地区分回到"数据不足"，本机功能不受影响；已写入的快照 21 天后自然失效。

---

## 八、隐私与合规

| 要求 | 实现 |
|---|---|
| 明确同意 | 首次上传前必须有独立勾选，默认关闭；条款版本变化需重新同意 |
| 可关闭 | 关闭后本地队列保留但不上传；测速、连接、排序完全不受影响 |
| 不传凭据 | 载荷无地址/端口/UUID/密码字段；服务端严格模式拒绝未知字段 |
| 不传真实 IP | IP 只在内存中用于限流，落库为当轮盐哈希，7 天后清空 |
| 不可逆节点标识 | 用节点池公开的指纹，非凭据；服务端不存任何可还原凭据的信息 |
| HTTPS | 全站强制 TLS 1.2+，HSTS |
| 防重复提交 | 唯一索引 + 令牌/节点/IP 三层限流 |
| 删除权 | `DELETE /v1/contributor`，无账号、凭本机令牌即可 |
| 数据最小化 | 只收质量判定必需字段；不收访问目标、浏览历史、流量内容 |

**合规提示**：在中国大陆运营需遵循《个人信息保护法》。本设计的匿名化程度较高（无账号、无设备标识、无精确位置），但仍需：隐私政策明示收集项与用途、提供撤回与删除入口、记录同意版本。若用户量达到需要安全评估/备案的规模，应另行评估——本文件不构成法律意见。

---

## 九、部署要求

### 9.1 服务器

- 2 vCPU / 2 GB / 30 GB SSD，Ubuntu 22.04
- 安全组：仅开放 80/443（22 限制来源 IP）
- 时区 UTC，`chrony` 对时（时间戳判定依赖准确时钟）

### 9.2 组件

```yaml
# docker-compose.yml 结构示意
services:
  caddy:      # 443 + 自动证书
  api:        # Go 二进制，监听 8080（仅内网）
  postgres:   # 数据卷持久化
  backup:     # 每日 pg_dump → 对象存储
```

### 9.3 必做的运维项

| 项 | 频率 | 说明 |
|---|---|---|
| 数据库备份 | 每日 | `pg_dump` 加密后传异地，保留 14 天 |
| 恢复演练 | 每季度 | 不演练的备份等于没有备份 |
| 磁盘与连接数监控 | 5 分钟 | 超 80% 告警 |
| 聚合文件校验 | 每次发布 | 条目数、门槛过滤统计、schema 版本 |
| 日志脱敏检查 | 每次发版 | 确认日志不打印 token、IP 原值、载荷全文 |

### 9.4 上线顺序

1. 部署服务，只开 `/healthz` 与 `/v1/token`，先不发令牌。
2. 客户端灰度：仅内部测试包拿到令牌，验证上报链路与幂等。
3. 打开 `/v1/feedback`，观察 7 天：拒绝原因分布、重复率、单令牌样本量分布。
4. 达到发布门槛后开始生成聚合文件，但客户端先不读取（`CROWD_AGGREGATE` 指向 404）。
5. 客户端切到真实地址，观察"有数据的节点占比"与用户反馈。
6. 全量。

---

## 十、风险与对策

| 风险 | 影响 | 对策 |
|---|---|---|
| 刷分 | 排行榜失真，产品信任崩塌 | 三层限流 + 单贡献者占比剔除 + 最小独立用户门槛；异常时暂停发布 |
| 香港节点被墙/抖动 | 上传失败（读路径不受影响） | 客户端指数退避 + 本地队列；必要时增加境内备援入口 |
| 聚合文件体积膨胀 | 客户端下载变慢 | 只发布过门槛的节点；实测控制在 1 MB 内，超限则改为按地区分文件 |
| 样本地区误报（用户乱选） | 国内分被污染 | 无法完全杜绝；靠独立用户门槛 + 异常剔除 + 后续可加"网络类型一致性"校验 |
| 误删/误发布 | 数据错误 | 聚合文件走 git 提交，可 revert；数据库每日备份 |
| 法律合规 | 下架风险 | 最小化采集 + 明示同意 + 删除入口；规模扩大前做合规评估 |

---

## 十一、工作量估算

| 阶段 | 内容 | 人日 |
|---|---|---|
| 服务端 MVP | token / feedback / delete / 限流 / 幂等 | 3 |
| 聚合任务 | 日汇总 + 14 天窗口 + 门槛过滤 + JSON 导出 | 2 |
| 部署运维 | Compose、Caddy、备份、监控 | 1.5 |
| 安全评审 | 字段白名单、日志脱敏、渗透自查 | 1 |
| 客户端接入 | 上传队列、退避重试、令牌管理 | 2 |
| **合计** | | **9.5** |

---

## 十二、验收清单（服务端）

- [ ] 未带令牌 → 401，且不写库
- [ ] 同批重复样本 → 只入库一条，`duplicated` 计数正确
- [ ] 未知字段 → 整条拒绝，`reasons.unknown_field` +1
- [ ] `ok=false` 且带 `proxyLatencyMs` → 拒绝
- [ ] 单令牌 1 小时内第 61 条 → 429
- [ ] 单贡献者占某节点样本 > 20% → 聚合时被剔除
- [ ] 独立用户 < 3 的节点 → 不出现在聚合文件
- [ ] `DELETE /v1/contributor` → 该令牌样本全部物理删除
- [ ] 日志中检索不到 token 原值、IP 原值、载荷全文
- [ ] 备份可在空库上完整恢复
