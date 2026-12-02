package io.github.bob0098.nodepick.data

/**
 * 从节点名粗略推断服务器所在地区。
 *
 * 为什么允许"猜"：节点名是用户唯一能看到的地区线索，不展示反而更差。
 * 为什么必须给「未知」兜底：猜错的代价是用户点开一个标着"日本"实际在德国的节点，
 * 所以宁可显示"未知"，也不给一个看起来很确定但没依据的标签。
 *
 * 这是**展示用**标签，不参与任何质量分计算（质量分只认样本，不认名字）。
 */
object NodeRegionGuesser {

    const val UNKNOWN = "未知"

    /** 关键词按顺序匹配，先命中先返回；英文关键词要求词边界，避免 "us" 命中 "russia"。 */
    private val RULES: List<Pair<String, List<String>>> = listOf(
        "香港" to listOf("香港", "hongkong", "hong kong", "hk"),
        "中国台湾" to listOf("台湾", "台北", "taiwan", "tw"),
        "日本" to listOf("日本", "东京", "大阪", "japan", "tokyo", "osaka", "jp"),
        "新加坡" to listOf("新加坡", "狮城", "singapore", "sg"),
        "韩国" to listOf("韩国", "首尔", "korea", "seoul", "kr"),
        "美国" to listOf("美国", "洛杉矶", "圣何塞", "硅谷", "西雅图", "纽约", "united states", "america", "los angeles", "seattle", "us"),
        "加拿大" to listOf("加拿大", "canada", "ca"),
        "英国" to listOf("英国", "伦敦", "united kingdom", "london", "uk"),
        "德国" to listOf("德国", "法兰克福", "germany", "frankfurt", "de"),
        "法国" to listOf("法国", "巴黎", "france", "paris", "fr"),
        "荷兰" to listOf("荷兰", "阿姆斯特丹", "netherlands", "amsterdam", "nl"),
        "俄罗斯" to listOf("俄罗斯", "莫斯科", "russia", "moscow", "ru"),
        "澳大利亚" to listOf("澳大利亚", "悉尼", "australia", "sydney", "au"),
        "印度" to listOf("印度", "india", "in"),
        "土耳其" to listOf("土耳其", "turkey", "tr"),
        "巴西" to listOf("巴西", "brazil", "br"),
        "阿联酋" to listOf("迪拜", "阿联酋", "dubai", "uae")
    )

    fun guess(name: String): String {
        val text = name.lowercase()
        for ((region, keywords) in RULES) {
            for (keyword in keywords) {
                if (containsKeyword(text, keyword)) return region
            }
        }
        return UNKNOWN
    }

    private fun containsKeyword(text: String, keyword: String): Boolean {
        val index = text.indexOf(keyword)
        if (index < 0) return false
        // 两字以内的英文缩写要求词边界，否则 "us" 会命中 "russia"、"au" 会命中 "default"
        if (keyword.length <= 2 && keyword.all { it in 'a'..'z' }) {
            val beforeOk = index == 0 || !text[index - 1].isLetterOrDigit()
            val afterIndex = index + keyword.length
            val afterOk = afterIndex >= text.length || !text[afterIndex].isLetterOrDigit()
            return beforeOk && afterOk
        }
        return true
    }
}
