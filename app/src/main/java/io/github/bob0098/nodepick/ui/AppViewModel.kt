package io.github.bob0098.nodepick.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bob0098.nodepick.BuildConfig
import io.github.bob0098.nodepick.core.CoreBridge
import io.github.bob0098.nodepick.data.NodeSelectionStore
import io.github.bob0098.nodepick.data.PrivacySalt
import io.github.bob0098.nodepick.data.ProxyNode
import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.di.AppGraph
import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.NetworkType
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.UserProfile
import io.github.bob0098.nodepick.domain.privacy.AnonymousIds
import io.github.bob0098.nodepick.domain.ranking.RankSection
import io.github.bob0098.nodepick.speedtest.DelayStatus
import io.github.bob0098.nodepick.speedtest.DelayTester
import io.github.bob0098.nodepick.speedtest.LocalSampleContext
import io.github.bob0098.nodepick.ui.model.DomesticRow
import io.github.bob0098.nodepick.ui.model.DomesticRowFactory
import io.github.bob0098.nodepick.ui.model.NodeRow
import io.github.bob0098.nodepick.ui.model.NodeRowFactory
import io.github.bob0098.nodepick.ui.model.SectionUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 测速的界面状态。独立于 [AppUiState]，这样列表刷新不会把进度条打断。 */
sealed interface SpeedTestUi {
    data object Idle : SpeedTestUi

    data class Running(val done: Int, val total: Int) : SpeedTestUi

    data class Finished(val success: Int, val failed: Int) : SpeedTestUi

    data class Failed(val reason: String) : SpeedTestUi
}

data class AppUiState(
    val initializing: Boolean = true,
    val totalNodes: Int = 0,
    val sections: List<SectionUi> = emptyList(),
    /** 国内口碑榜。当前后端未上线，必然为空——这是事实，不是加载失败。 */
    val domesticRows: List<DomesticRow> = emptyList(),
    val selectedNodeId: String? = null,
    val selectedNodeName: String? = null,
    val selectedLatencyText: String? = null,
    /**
     * 选中节点在列表里的那一行（含来源标签、样本数）。
     *
     * 存成字段而不是每次计算：它是 O(n) 遍历，而首页会因为连接计时器每秒重组。
     * 12,000 条 × 每秒一次的遍历没有必要。
     */
    val selectedRow: NodeRow? = null,
    val profile: UserProfile = UserProfile.UNDECLARED,
    val syncing: Boolean = false,
    val syncMessage: String? = null,
    val speedTest: SpeedTestUi = SpeedTestUi.Idle,
    val notice: String? = null
) {
    val hasNodes: Boolean get() = totalNodes > 0

    /** 本机优选数量，用于头部摘要。 */
    val localBestCount: Int
        get() = sections.firstOrNull { it.section == RankSection.LOCAL_BEST }?.total ?: 0
}

/**
 * 界面唯一的数据入口。
 *
 * 为什么只用一个 ViewModel 而不是每页一个：
 * 首页需要"当前节点 + 延迟"，节点页需要"列表 + 选中态"，两者是同一份数据的两种投影。
 * 拆成两个 ViewModel 就要么共享一个单例（等于没拆），要么各自查库（会出现两页数据不一致）。
 *
 * 所有数据库/网络/测速调用都在 IO 线程，界面只读 [state]。
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val catalog = AppGraph.catalog(app)
    private val profileStore = AppGraph.profile(app)
    private val recorder = AppGraph.recorder(app)

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    /** nodeId → 节点实体。只在本类内部使用，供"选中/连接/测速"取 rawUri。 */
    private var nodesById: Map<String, NodeEntity> = emptyMap()

    private var speedTestJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val prepared = try {
                withContext(Dispatchers.IO) { prepare() }
            } catch (t: Throwable) {
                _state.update { s ->
                    s.copy(initializing = false, notice = "读取节点库失败：${t.message ?: "未知错误"}")
                }
                return@launch
            }
            nodesById = prepared.nodesById
            _state.update { s ->
                s.copy(
                    initializing = false,
                    totalNodes = prepared.nodesById.size,
                    sections = prepared.sections,
                    domesticRows = prepared.domestic,
                    selectedNodeId = prepared.selectedId,
                    selectedNodeName = prepared.selectedName,
                    selectedLatencyText = prepared.latencyText,
                    selectedRow = prepared.selectedRow,
                    profile = prepared.profile
                )
            }
        }
    }

    /**
     * 读库 + 排序 + 行构建，全部在 IO 线程完成。
     *
     * 为什么不能只把 DAO 调用放后台：Room 的 suspend 查询自己会切线程，但返回之后的
     * 12,000 条排序、文案构建仍会回到调用方线程（主线程）。同步时还要解析十几万字符的
     * nodecheck.json。这些放主线程是确定的 ANR，不是"可能有点卡"。
     */
    private suspend fun prepare(): Prepared {
        val rawSections = catalog.ranking()
        val selectedId = NodeSelectionStore.currentId(getApplication())
        val sections = rawSections.map { NodeRowFactory.buildSection(it, selectedId) }
        val selectedRow = sections.asSequence()
            .flatMap { it.rows.asSequence() }
            .firstOrNull { it.nodeId == selectedId }

        return Prepared(
            sections = sections,
            nodesById = rawSections.asSequence()
                .flatMap { it.nodes.asSequence() }
                .associate { it.node.nodeId to it.node },
            selectedId = selectedId,
            selectedName = NodeSelectionStore.currentName(getApplication()),
            latencyText = selectedRow?.latencyText,
            selectedRow = selectedRow,
            profile = profileStore.load(),
            // 国内榜：只读 domestic 分区。没有聚合数据时是空列表，不是异常。
            // 不能因为"空的不好看"就退化成用海外检测结果填充——那是伪造结论。
            domestic = runCatching { catalog.domesticRecommendations() }
                .getOrDefault(emptyList())
                .map { DomesticRowFactory.build(it) }
        )
    }

    private data class Prepared(
        val sections: List<SectionUi>,
        val nodesById: Map<String, NodeEntity>,
        val selectedId: String?,
        val selectedName: String?,
        val latencyText: String?,
        val selectedRow: NodeRow?,
        val profile: UserProfile,
        val domestic: List<DomesticRow>
    )

    // —— 节点库更新 ——

    fun syncAll() {
        if (_state.value.syncing) return
        viewModelScope.launch {
            _state.update { it.copy(syncing = true, syncMessage = null) }
            val message = try {
                // 解析 12,000 条节点与十几万字符的探测文件，必须在 IO 线程。
                withContext(Dispatchers.IO) { catalog.syncAll().summary() }
            } catch (t: Throwable) {
                "更新失败：${t.message ?: t::class.java.simpleName}"
            }
            refresh()
            _state.update { it.copy(syncing = false, syncMessage = message) }
        }
    }

    fun consumeSyncMessage() {
        _state.update { it.copy(syncMessage = null) }
    }

    fun consumeNotice() {
        _state.update { it.copy(notice = null) }
    }

    // —— 选中节点 ——

    /** 返回 true 表示选中成功（节点仍存在且可解析）。 */
    fun select(nodeId: String): Boolean {
        val node = nodesById[nodeId] ?: return false
        if (node.rawUri.isBlank()) return false
        NodeSelectionStore.select(getApplication(), node.nodeId, node.rawUri, node.name)
        _state.update { s ->
            val sections = s.sections.map { section ->
                section.copy(rows = section.rows.map { row -> row.copy(selected = row.nodeId == nodeId) })
            }
            val row = sections.asSequence()
                .flatMap { it.rows.asSequence() }
                .firstOrNull { it.nodeId == nodeId }
            s.copy(
                selectedNodeId = nodeId,
                selectedNodeName = node.name,
                selectedLatencyText = row?.latencyText,
                selectedRow = row,
                sections = sections
            )
        }
        return true
    }

    fun uriOf(nodeId: String): String? = nodesById[nodeId]?.rawUri

    fun selectedUri(): String? = NodeSelectionStore.currentUri(getApplication())

    // —— 本机测速 ——

    /**
     * 批量测速并写入本机质量分。
     *
     * 只测一个有限批次（默认 40）：12,000 个节点全测在本机要几个小时，
     * 且绝大多数会在 TCP 预筛阶段失败。默认取"本机优选 → 基础检测通过 → 尚未检测"
     * 的前 N 个，既覆盖最可能可用的节点，也能让分数逐步积累。
     */
    fun startSpeedTest(limit: Int = DEFAULT_SPEEDTEST_LIMIT) {
        if (speedTestJob?.isActive == true) return

        val candidates = collectCandidates(limit)
        if (candidates.isEmpty()) {
            _state.update { it.copy(speedTest = SpeedTestUi.Failed("没有可测的节点，请先更新节点库")) }
            return
        }

        speedTestJob = viewModelScope.launch {
            _state.update { it.copy(speedTest = SpeedTestUi.Running(0, candidates.size)) }

            val ready = withContext(Dispatchers.IO) { CoreBridge.ensureInit(getApplication()) }
            if (!ready) {
                _state.update { it.copy(speedTest = SpeedTestUi.Failed("核心初始化失败，无法测速")) }
                return@launch
            }

            val profile = profileStore.load()
            val context = LocalSampleContext.of(
                profile = profile,
                networkType = NetworkEnv.currentType(getApplication()),
                userKeyHash = AnonymousIds.userKeyHash(PrivacySalt.get(getApplication())),
                appVersion = BuildConfig.VERSION_NAME
            )

            val byId = candidates.associateBy { it.nodeId }
            val proxies = candidates.map { it.toProxyNode() }
            var done = 0

            val tester = DelayTester(
                concurrency = SPEEDTEST_CONCURRENCY,
                ensureReady = { true } // 已经在上面检查过，避免每个节点再初始化一次
            )

            val results = try {
                tester.testAll(proxies) { _ ->
                    done += 1
                    _state.update { s ->
                        val current = s.speedTest
                        if (current is SpeedTestUi.Running) {
                            s.copy(speedTest = current.copy(done = done))
                        } else {
                            s
                        }
                    }
                }
            } catch (t: Throwable) {
                _state.update { it.copy(speedTest = SpeedTestUi.Failed("测速中断：${t.message}")) }
                return@launch
            }

            // 逐条落库：即使中途被系统杀掉，已测完的样本也不会丢。
            var success = 0
            for (result in results) {
                val node = byId[result.nodeId] ?: continue
                if (result.status == DelayStatus.SUCCESS) success += 1
                withContext(Dispatchers.IO) {
                    runCatching { recorder.record(node, result, context) }
                }
            }

            refresh()
            _state.update {
                it.copy(speedTest = SpeedTestUi.Finished(success = success, failed = results.size - success))
            }
        }
    }

    fun dismissSpeedTestResult() {
        if (speedTestJob?.isActive == true) return
        _state.update { it.copy(speedTest = SpeedTestUi.Idle) }
    }

    private fun collectCandidates(limit: Int): List<NodeEntity> {
        val ordered = _state.value.sections
            .filter { it.section != RankSection.LOCAL_FAILED }
            .flatMap { it.rows }
        return ordered.asSequence()
            .mapNotNull { nodesById[it.nodeId] }
            .filter { it.rawUri.isNotBlank() }
            .take(limit)
            .toList()
    }

    // —— 用户自述与授权 ——

    fun setRegion(region: Region?) {
        profileStore.setRegion(region?.takeIf { it.isDeclared })
        reloadProfile()
    }

    fun setCarrier(carrier: Carrier?) {
        profileStore.setCarrier(carrier?.takeIf { it != Carrier.UNKNOWN })
        reloadProfile()
    }

    fun setFeedbackConsent(granted: Boolean) {
        profileStore.setConsent(granted)
        reloadProfile()
    }

    private fun reloadProfile() {
        val profile = profileStore.load()
        _state.update { it.copy(profile = profile) }
    }

    // —— 数据清除 ——

    /**
     * 删除本机全部个人数据：反馈样本、质量快照、自述信息、匿名盐。
     *
     * 不清节点库：节点是公开数据，不属于个人数据；清掉只会让用户重新下载 12,000 条。
     */
    fun clearLocalData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val db = io.github.bob0098.nodepick.data.db.NodePickDatabase.get(getApplication())
                db.feedbackDao().clearAll()
                db.qualityDao().deleteAll()
                profileStore.clear()
                NodeSelectionStore.clear(getApplication())
                PrivacySalt.reset(getApplication())
            }
            refresh()
            _state.update { it.copy(notice = "本机数据已清除") }
        }
    }

    private fun NodeEntity.toProxyNode() = ProxyNode(
        id = nodeId,
        name = name,
        protocol = protocol,
        address = address,
        port = port,
        rawUri = rawUri,
        groupId = groupId
    )

    companion object {
        /** 单批测速上限。够覆盖默认推荐组，又不至于让用户等十几分钟。 */
        const val DEFAULT_SPEEDTEST_LIMIT = 40

        /** 并发 4：与 DelayTester 默认值一致，过高会让 native 核心互相拖慢，测出的延迟反而失真。 */
        const val SPEEDTEST_CONCURRENCY = 4
    }
}

/** 当前网络类型。识别不了就 UNKNOWN，不猜。 */
object NetworkEnv {
    fun currentType(context: Context): NetworkType {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetworkType.UNKNOWN
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetworkType.UNKNOWN
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            else -> NetworkType.UNKNOWN
        }
    }
}
