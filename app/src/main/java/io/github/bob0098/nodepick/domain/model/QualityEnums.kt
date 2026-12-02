package io.github.bob0098.nodepick.domain.model

/**
 * 地区分类。中国大陆为第一优先级，单独成组；其余按大区粗粒度划分。
 *
 * 注意：这里的 Region 是"用户/样本所在地"，不是"节点服务器所在地"。
 * 节点服务器地理位置另由 NodeEntity.region 表达，两者不可混用。
 */
enum class Region(val group: RegionGroup) {
    MAINLAND(RegionGroup.DOMESTIC),
    ASIA_OTHER(RegionGroup.OVERSEAS),
    NORTH_AMERICA(RegionGroup.OVERSEAS),
    EUROPE(RegionGroup.OVERSEAS),
    OTHER(RegionGroup.OVERSEAS),

    /**
     * 用户未声明所在地区。
     *
     * 单独成组而不是塞进 OTHER，是因为两者语义不同：
     * - OTHER  = 用户明确说了"我在其他地区"，可以作为海外数据参与统计
     * - UNKNOWN = 用户没说，**不得计入任何地区分**（国内、海外都不行）
     *
     * 若把未声明当成 MAINLAND，等于凭空伪造国内样本；若当成 OTHER，
     * 又会把来源不明的数据混进海外统计。两种情况都必须避免。
     */
    UNKNOWN(RegionGroup.UNDECLARED);

    val isDomestic: Boolean get() = group == RegionGroup.DOMESTIC

    /** 是否可用于地区统计。未声明地区一律为 false。 */
    val isDeclared: Boolean get() = group != RegionGroup.UNDECLARED

    companion object {
        /** 存库字符串 → 枚举。无法识别的值降级为 UNKNOWN（不猜、不当成 MAINLAND）。 */
        fun fromStorage(raw: String?): Region =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class RegionGroup { DOMESTIC, OVERSEAS, UNDECLARED }

/** 网络接入类型。 */
enum class NetworkType {
    WIFI, CELLULAR, ETHERNET, UNKNOWN;

    companion object {
        fun fromStorage(raw: String?): NetworkType =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/**
 * 运营商。仅在可靠识别时填写；无法可靠识别必须用 UNKNOWN，
 * 不允许根据 IP 段猜测后当事实写入。
 */
enum class Carrier {
    TELECOM, UNICOM, MOBILE, BROADBAND, UNKNOWN;

    companion object {
        fun fromStorage(raw: String?): Carrier =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/**
 * 失败分类。任务书 §8 明确要求：连接失败与测试超时不得混为一类。
 * 因此 TIMEOUT 与 CONNECTION_REFUSED / PROTOCOL_ERROR 是并列的独立枚举值。
 */
enum class FailureType {
    /** 测试或连接超时（对方无响应）。 */
    TIMEOUT,
    /** TCP 连接被拒绝（端口关闭/被墙 RST）。 */
    CONNECTION_REFUSED,
    /** 网络不可达（无路由/断网）。 */
    UNREACHABLE,
    /** DNS 解析失败。 */
    DNS_FAILURE,
    /** TLS 握手失败（证书/SNI/中间人）。 */
    TLS_HANDSHAKE,
    /** 协议握手失败（VMess/VLESS/SS/Trojan 层错误）。 */
    PROTOCOL_ERROR,
    /** 认证失败（UUID/密码错误）。 */
    AUTH_FAILED,
    /** 代理隧道已建立，但目标站点访问失败。 */
    PROXY_ACCESS_FAILED,
    UNKNOWN;

    companion object {
        fun fromStorage(raw: String?): FailureType? {
            if (raw == null) return null
            return entries.firstOrNull { it.name == raw }
        }
    }
}

/**
 * 样本来源。决定样本进入哪一套分数体系，绝不交叉。
 * - LOCAL：本机实测，只影响本机质量分与本机排序
 * - CROWD：用户授权后上报的匿名样本，进入地区质量分
 * - PROBE 不在此枚举内：海外基础检测是独立体系（ProbeResultEntity），不进任何用户分数
 */
enum class SampleSource { LOCAL, CROWD }

/** 分数所属体系。三套分数严格隔离，互不覆盖。 */
sealed class ScoreScope {
    /** 国内质量分：只吃 MAINLAND 地区的 CROWD 样本。 */
    data object Domestic : ScoreScope()

    /** 海外质量分：只吃指定海外地区的 CROWD 样本，按地区分别统计。 */
    data class Overseas(val region: Region) : ScoreScope()

    /** 本机质量分：只吃本机 LOCAL 样本，仅用于当前设备排序。 */
    data object Local : ScoreScope()
}

/**
 * 推荐等级。与任务书 §6 表格一一对应。
 *
 * 关键约束：
 * - PROBE_* 只表示海外探测点结果，**不代表国内质量**
 * - INSUFFICIENT 时不得展示"稳定/低延迟/高速"标签，也不得判定节点不可用
 * - LOCAL_* 只对本机生效，不得成为其他用户的结论
 */
enum class QualityLevel(val label: String) {
    /** 尚未检测：没有任何数据。 */
    UNTESTED("尚未检测"),

    /** 海外探测点基础检测通过。仅代表"从该探测点能连上"。 */
    PROBE_OK("基础检测通过"),

    /** 海外探测点基础检测失败。 */
    PROBE_FAILED("基础检测失败"),

    /** 海外探测点暂时不可达（探测点侧网络问题，非节点问题）。 */
    PROBE_UNREACHABLE("海外暂时不可达"),

    /** 国内有效样本不足，不生成正式国内质量分。 */
    INSUFFICIENT("国内数据不足"),

    /** 国内初步验证：至少 5 个有效样本。 */
    PRELIMINARY("国内初步验证"),

    /** 国内可信评价：至少 20 个有效样本。 */
    TRUSTED("国内可信评价"),

    /** 国内稳定推荐：至少 30 个有效样本且覆盖多个时间段。 */
    STABLE_RECOMMEND("国内稳定推荐"),

    /** 对应海外地区有真实连接记录。 */
    OVERSEAS_VERIFIED("海外用户验证"),

    /** 本机实际连接成功。 */
    LOCAL_VERIFIED("本机验证通过"),

    /** 本机多轮测试成功。 */
    LOCAL_STABLE("本机稳定");

    /** 是否允许对外展示"好"的结论性标签。 */
    val isPositive: Boolean
        get() = this in setOf(PRELIMINARY, TRUSTED, STABLE_RECOMMEND, OVERSEAS_VERIFIED, LOCAL_VERIFIED, LOCAL_STABLE)

    /** 是否为国内质量结论（可用于国内排行榜）。 */
    val isDomesticQuality: Boolean
        get() = this in setOf(INSUFFICIENT, PRELIMINARY, TRUSTED, STABLE_RECOMMEND)
}
