package io.github.bob0098.nodepick.domain.model

/**
 * 三套分数在数据库里的隔离键。
 *
 * 用**字符串键**而不是三个布尔列/三列分数，是为了让"取错一套分数"这件事在类型上就难发生：
 * 所有按套查询的 SQL 都必须显式给出 scopeKey，写错就是查不到数据，而不是悄悄查到另一套。
 */
object ScopeKeys {

    const val LOCAL = "local"
    const val DOMESTIC = "domestic"

    fun overseas(region: Region): String = "overseas:${region.name}"

    fun of(scope: ScoreScope): String = when (scope) {
        is ScoreScope.Local -> LOCAL
        is ScoreScope.Domestic -> DOMESTIC
        is ScoreScope.Overseas -> overseas(scope.region)
    }
}
