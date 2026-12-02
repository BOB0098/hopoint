# 源码点验报告：v2rayNG / MikuRay（2026-12-02）

方法：不装机点屏，直接查两家 GitHub 官方仓库源码（界面类、设置字符串、Manifest）逐项核对——结论以代码存在为准，比实机点验更硬。证据为文件路径/字符串键名，可复查。

## v2rayNG（2dust/v2rayNG，当前主线源码）
| 功能 | 结论 | 证据 |
|---|---|---|
| 订阅组管理 | ✓ | SubSettingActivity、title_sub_setting、删除订阅组确认串 |
| 订阅自动更新 | ✓ | subscription_updater_job 后台任务 + 订阅更新通知频道；更新后可自动测速 |
| 扫码导入 | ✓ | ScannerActivity + QRCodeDecoder，含从图片识别二维码 |
| 真实延迟测试 | ✓ | title_real_ping_all_server；测试 URL 可配、并发数可配（title_pref_delay_test_url / title_pref_real_ping_concurrency） |
| TCPing | ✓ | title_ping_all_server |
| 按测试结果排序 | ✓ | title_sort_by_test_results + 测试后自动排序开关 |
| 分应用代理 | ✓ | PerAppProxyViewModel 独立界面；含 Bypass Mode（绕过名单模式） |
| 快捷磁贴 | ✓ | service/QSTileService.kt，磁贴名 "Switch" |
| 备份/恢复 | ✓ 本地 + WebDAV | BackupActivity；backup_location_webdav 及 WebDAV URL/账号/密码/远程目录设置项 |
| 开机自启 | ✓ | receiver/BootReceiver.kt + Manifest BOOT_COMPLETED |
| 深链接导入 | ✓ | AndroidManifest 注册 v2rayng scheme |
| 订阅流量展示 | ✓（仅流量） | sub_info_traffic「已用 / 总量」；**无到期时间字段** |
| 实时速率显示 | ✓ | 通知栏显示当前速率（title_pref_speed_enabled） |
| 独立下载测速 | ✗ | 无测速界面/服务，仅有实时速率显示 |
| 累计流量统计 | ✗ | 源码无 queryStats 调用 |

## MikuRay（HatsuneMikuUwU/MikuRay，fork 基线较旧 + 自有壳层改造）
| 功能 | 结论 | 证据 |
|---|---|---|
| 订阅管理 | ✓ | com/miku/ray/ui/subscription/SubSettingActivity |
| 扫码 | ✓ | ui/shortcut/ScScannerActivity + shortcuts.xml 快捷方式 |
| 真实延迟 | ✓ | title_real_ping_all_server、并发设置 |
| 分应用 | ✓ | per_app_proxy_settings 系列字符串 |
| 快捷磁贴 | ✓ | app_tile_name "Switch" |
| 备份/恢复 | ✓ 本地 + WebDAV | 同 v2rayNG 的 WebDAV 设置项 |
| 开机自启 | ✓ | com/miku/ray/receiver/BootReceiver |
| 排序 | ✓（形式不同） | SortSubBottomSheet（订阅内排序底部弹层），无 v2rayNG 的「按测试结果排序」同名项 |
| 订阅流量展示 | ✗ | 无 sub_info 系列字符串（fork 基线没有） |
| 主题定制 | ✓（其主要增量） | App Color Theme 强调色板 + 壁纸动态取色（Android 12+） |
| 特有：加密配置包 | ✓ | .mikuray 文件导入（带密码校验），MikuRay 私有格式 |

## 对 NodePick 的结论
1. 对标基线已实锤：上面 v2rayNG 的 ✓ 项就是 MVP 必须齐的「及格线」，此前清单里的 ? 全部清零。
2. 两家都没有的：独立下载测速、累计流量统计、订阅到期展示——NodePick 若做即是差异化加分项（下载测速可进 v1.1，流量/到期与自有节点池场景关系不大，可不做）。
3. MikuRay 的真正增量只有两类：外观主题（颜色板+动态取色）和 .mikuray 加密配置包。NodePick 学前者（已在吸收清单），后者与「内置节点池」定位冲突，不学。
4. WebDAV 备份两家都有，FlClash 也有——列入 MVP 标配，不再算加分项。
