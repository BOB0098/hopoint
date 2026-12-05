# 发布与包名迁移

## 身份变更

| 项 | 0.9.x | 1.0.0 |
|---|---|---|
| applicationId（release） | `com.mallocgfw.app` | `io.github.bob0098.nodepick` |
| applicationId（debug） | `com.mallocgfw.app.debug` | `io.github.bob0098.nodepick.debug` |
| 桌面名称 | PurpleBear / 落点 | 落点 / Hopoint |
| versionCode | 360 | 10000 |
| versionName | 0.9.5.10 | 1.0.0 |

**namespace 仍然是 `com.mallocgfw.app`。** 它只决定 `R` 与 `BuildConfig` 的类名，用户和商店都看不到；
改它要重写 200 多个文件的 `package` 声明，收益为零、回归风险却全部落在这次发布上。
真正决定安装身份的是 `applicationId`，这一项已经改了。

## 版本号规则

- `versionCode` 单调递增，不随 `versionName` 回落。1.0.0 定在 `10000`，为后续留出空间：
  `1.0.1 → 10001`，`1.1.0 → 10100`，`2.0.0 → 20000`。
- 应用内的更新检查比较 `versionCode`，不比较字符串（`AppUpdateManager.isNewerThan`）。
  因此 **GitHub Release 的 tag 必须带 `versionCode`**，见下方清单。

## 签名

release 构建从仓库根目录的 `keystore.properties` 读签名信息，该文件不进版本库：

```properties
storeFile=keystore/hopoint-release.jks
storePassword=…
keyAlias=hopoint
keyPassword=…
```

没有该文件时 `assembleRelease` 产出的是未签名 APK，装不上，只能用于验证 R8 是否通过。

### CI 体验包（临时签名）

[`.github/workflows/build-apk.yml`](../.github/workflows/build-apk.yml) 在没有正式 keystore 的环境下
用 `keytool` 现场生成一把临时密钥，写入临时 `keystore.properties`，再跑 `assembleRelease`。
产出的 APK 签名完整（v1/v2/v3）、经过 R8 与资源压缩，形态与发布包一致，可以从 Actions 的
Artifacts 下载安装。

它的定位是**体验与验证**，不是发布：

- 临时密钥每次构建都不同，也不保存；正式版必须用仓库根目录那份长期 keystore。
- 因签名不同，体验包**不能覆盖安装**正式版（反之亦然），切换需先卸载。
- 体验包不会用于 GitHub Release；发布流程仍走下面的检查清单与正式签名。

> 1.0.0 的签名与 0.9.x **不同**（不同 applicationId 无法覆盖安装，签名是否相同都不影响），
> 但此后所有版本必须沿用同一份 keystore，否则用户无法覆盖升级。

## 构建

```bash
export JAVA_HOME=/opt/jdk21 ANDROID_HOME=/opt/android-sdk

# 测试用的可安装包（debug 签名，applicationId 带 .debug）
./gradlew :app:assembleDebug

# 发布包（R8 + 资源压缩 + release 签名，需 keystore.properties）
./gradlew :app:assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`。JDK 需 21+（Paparazzi 插件要求）。

### CI 正式发布（推荐）

[`.github/workflows/release-official.yml`](../.github/workflows/release-official.yml) 从仓库 Secrets
读取正式 keystore（`RELEASE_KEYSTORE_B64` / `RELEASE_STORE_PASS` / `RELEASE_KEY_PASS` /
`RELEASE_KEY_ALIAS`），构建、验签后自动创建 Release 上传 APK 与 `SHA256SUMS.txt`。
密钥不进源码库。点 **Run workflow** 即可发布，tag 留空时自动取 `v${versionName}`。

## 旧数据怎么过来

改成新 applicationId 之后，Android 把新包当成另一个应用，旧包的数据目录不会被继承，
也没有任何官方 API 能让新包读旧包的私有目录。唯一的通道是两版都认的备份文件
（`ConfigBackup`，格式标记 `"PurpleBear"` 保持不变）。

应用内已经接好：

1. **检测**：`LegacyMigration.findInstalled` 查 `com.mallocgfw.app` 与 `com.mallocgfw.app.debug`。
   `AndroidManifest.xml` 的 `<queries>` 里必须保留这两项，否则 Android 11+ 一律报「未安装」。
2. **引导**：首次启动、引导页走完、且当前没有任何节点时，弹一次迁移对话框；
   之后可在「设置 → 备份与恢复 → 从旧版迁移」重新打开。
3. **执行**：对话框提供「打开旧版导出」和「选择备份文件」两个动作，
   导入走的是和普通恢复完全相同的路径（`backupRestoreLauncher` → `ConfigBackup.parse` → 确认 → 应用）。
4. **收尾**：确认节点、订阅、规则都在之后，用户自己卸载旧版。应用不会也不能替用户删。

### 用户可见的步骤

1. 安装 1.0.0，不要先卸载旧版
2. 打开新版 → 引导页走完 → 出现迁移提示
3. 点「打开旧版导出」→ 在旧版「设置 → 备份与恢复 → 导出」保存文件
4. 回到新版 → 点「选择备份文件」→ 选中刚才的文件 → 确认恢复
5. 核对节点数量、订阅、规则
6. 卸载旧版

### 备份文件里没有什么

MCP token、证书固定、Tailscale 节点身份、日志、已下载的规则列表。这些属于「这一台设备」，
换包之后需要重新配置。规则列表在恢复后会自动重新下载。

## 发布检查清单

- [ ] `versionCode` 比上一版大
- [ ] `versionName` 与 tag 一致
- [ ] 全量单测通过：`./gradlew :app:testDebugUnitTest`
- [ ] `go-core` 差分测试通过：`cd go-core && go test ./...`
- [ ] `assembleRelease` 通过（R8 不报 missing class）
- [ ] `aapt2 dump badging` 确认 `package: name='io.github.bob0098.nodepick'`
- [ ] `aapt2 dump badging` 确认 `application-label:'Hopoint'`，`application-label-zh:'落点'`
- [ ] APK 里没有 `libmihomo.so`
- [ ] GitHub Release 说明里写明 `versionCode`，tag 形如 `v1.0.0`
- [ ] Release 资产名形如 `Hopoint-1.0.0-arm64.apk`（`AppUpdateManager` 取第一个 `.apk` 资产）
- [ ] 更新源指向 `bob0098/hopoint`，不是上游仓库

## 已知限制

- 只打包 `arm64-v8a`。32 位设备与 x86 模拟器装不上（与 0.9.x 一致）。
- `minSdk 26`：Android 8.0 以下不支持。
- 首次连接必须由用户手动确认 VPN 授权，无法绕过。
- 分应用代理依赖系统的 VPN 应用列表，部分定制 ROM 上该列表可能为空。
