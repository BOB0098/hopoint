package io.github.bob0098.nodepick.subscription

/**
 * 一个节点订阅源。
 *
 * [format] 只是**提示**，不是硬约束：实际解码会做自动判别（见 SubscriptionCodec）。
 * 真实世界里标注为 plain 的源经常返回 base64，反过来也常见，信标签会漏掉整源节点。
 */
data class SubscriptionSource(
    val id: String,
    val name: String,
    val url: String,
    val format: Format
) {
    enum class Format {
        /** 每行一条 vmess:// / vless:// / ss:// / trojan:// */
        PLAIN,

        /** 整份内容 base64 编码后再按行切 */
        BASE64
    }
}

/**
 * 内置节点源。
 *
 * 来源：节点池仓库 `BOB0098/nodes` 的 `sources.yaml`（该文件是源清单的唯一事实来源），
 * 这里只收录其中 `enabled: true` 且格式为 v2ray（plain / base64）的条目。
 *
 * 为什么只收 v2ray 格式：
 * - 这两个格式的内容本身就是分享链接，拿到的 URI 与源作者发布的一字不差，
 *   指纹可以直接和池子的检测记录对上；
 * - Clash YAML / sing-box JSON 需要额外的结构解析器才能反推出 URI，
 *   属于后续里程碑，不在这一步硬塞（宁可不支持，也不要解析出半对的节点）。
 *
 * 已知局限（必须在文档里写明，不能假装没有）：
 * 这份清单是**编译期快照**。池子新增或下线源时，要发版才能跟上。
 * 运行时从 `sources.yaml` 动态同步需要 YAML 解析器，留给后续版本。
 */
object BuiltinSources {

    val ALL: List<SubscriptionSource> = listOf(
        SubscriptionSource(
            id = "pawdroid",
            name = "Pawdroid",
            url = "https://raw.githubusercontent.com/Pawdroid/Free-servers/main/sub",
            format = SubscriptionSource.Format.BASE64
        ),
        SubscriptionSource(
            id = "v2rayfree",
            name = "v2rayfree",
            url = "https://raw.githubusercontent.com/free-nodes/v2rayfree/main/sub",
            format = SubscriptionSource.Format.BASE64
        ),
        SubscriptionSource(
            id = "free18",
            name = "free18",
            url = "https://raw.githubusercontent.com/free18/v2ray/main/v.txt",
            format = SubscriptionSource.Format.BASE64
        ),
        SubscriptionSource(
            id = "matinghanbari",
            name = "MatinGhanbari",
            url = "https://raw.githubusercontent.com/MatinGhanbari/v2ray-configs/main/subscriptions/base64/all_sub.txt",
            format = SubscriptionSource.Format.BASE64
        ),
        SubscriptionSource(
            id = "zixf-base64",
            name = "zixf",
            url = "https://raw.githubusercontent.com/chenzhihan1751-cyber/node-sub-zixf/main/sub/base64.txt",
            format = SubscriptionSource.Format.BASE64
        ),
        SubscriptionSource(
            id = "ermao-v2ray",
            name = "尔毛子 V2Ray",
            url = "https://blog.ermao.net/sub/v2ray/ermao.net",
            format = SubscriptionSource.Format.PLAIN
        ),
        SubscriptionSource(
            id = "aliilapro",
            name = "ALIILAPRO",
            url = "https://raw.githubusercontent.com/ALIILAPRO/v2rayNG-Config/main/server.txt",
            format = SubscriptionSource.Format.PLAIN
        ),
        SubscriptionSource(
            id = "freeharbor-verified",
            name = "FreeHarbor 验证",
            url = "https://raw.githubusercontent.com/Leechuihui/FreeHarbor/main/sub/verified.txt",
            format = SubscriptionSource.Format.PLAIN
        ),
        SubscriptionSource(
            id = "v2go-all",
            name = "v2go",
            url = "https://raw.githubusercontent.com/Danialsamadi/v2go/main/AllConfigsSub.txt",
            format = SubscriptionSource.Format.PLAIN
        ),
        SubscriptionSource(
            id = "andrejewild",
            name = "Andrejewild",
            url = "https://raw.githubusercontent.com/Andrejewild/hiddify-singbox-configs-ru/main/sub.txt",
            format = SubscriptionSource.Format.PLAIN
        )
    )
}
