package com.mallocgfw.app.ui

import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.core.api.CoreApiProvider
import com.mallocgfw.app.core.api.androidCoreConfig
import com.mallocgfw.app.core.StateOps
import com.mallocgfw.app.mcp.McpRuntime
import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mallocgfw.app.MainActivity
import com.mallocgfw.app.R
import com.mallocgfw.app.model.AppScreen
import com.mallocgfw.app.model.AppDnsMode
import com.mallocgfw.app.model.CustomConfig
import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.ImportLinks
import com.mallocgfw.app.model.ImportParser
import com.mallocgfw.app.model.ImportPreview
import com.mallocgfw.app.model.AppLanguage
import com.mallocgfw.app.model.AppLogLevel
import com.mallocgfw.app.model.LocalNodeDraft
import com.mallocgfw.app.model.MainTab
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.RuleRefreshResult
import com.mallocgfw.app.model.RuleSourceItem
import com.mallocgfw.app.model.RuleSourceDetailSummary
import com.mallocgfw.app.model.RuleSourceKind
import com.mallocgfw.app.model.RuleSourceManager
import com.mallocgfw.app.model.RuleSourceStatus
import com.mallocgfw.app.model.RuleSourceType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.ProtectedApp
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.AppTextLanguage
import com.mallocgfw.app.model.AutoSelectEngine
import com.mallocgfw.app.model.FirstTestAutoConnect
import com.mallocgfw.app.model.isSameImportedNode
import com.mallocgfw.app.model.tr
import com.mallocgfw.app.core.RuleAnalysisCollector
import com.mallocgfw.app.core.RuleAnalysisReport
import com.mallocgfw.app.model.mergedSubscriptionGroupNodes
import com.mallocgfw.app.model.KeepTopPool
import com.mallocgfw.app.model.RuleTargetPolicy
import com.mallocgfw.app.model.StreamingMediaManager
import com.mallocgfw.app.model.subscriptionMergeKey
import com.mallocgfw.app.model.subscriptionNameKey
import com.mallocgfw.app.ui.theme.Background
import com.mallocgfw.app.ui.theme.MallocGfwTheme
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.update.AppUpdateManager
import com.mallocgfw.app.update.AppUpdateStatus
import com.mallocgfw.app.update.AppUpdateUiState
import com.mallocgfw.app.sync.BackgroundSyncManager
import com.mallocgfw.app.sync.DailySyncScheduler
import com.mallocgfw.app.sync.MonitorScheduler
import com.mallocgfw.app.sync.WebDavBackup
import com.mallocgfw.app.sync.WebDavBackupScheduler
import com.mallocgfw.app.sync.SubscriptionReminders
import com.mallocgfw.app.sync.SyncNotifications
import com.mallocgfw.app.quicksettings.VpnQuickSettingsTileService
import com.mallocgfw.app.xray.AppLogManager
import com.mallocgfw.app.xray.DiagnosticsManager
import com.mallocgfw.app.xray.GeoDataManager
import com.mallocgfw.app.xray.GeoDataSnapshot
import com.mallocgfw.app.xray.GeoDataStatus
import com.mallocgfw.app.xray.NodeLatencyTester
import com.mallocgfw.app.xray.LatencyBatchRun
import com.mallocgfw.app.xray.NodeMonitor
import com.mallocgfw.app.xray.ArbiterKind
import com.mallocgfw.app.xray.NodeSpeedTester
import com.mallocgfw.app.xray.SpeedTestArbiter
import com.mallocgfw.app.xray.SpeedTestOwner
import com.mallocgfw.app.xray.AutoSelectRunner
import com.mallocgfw.app.xray.CoreFailureCategory
import com.mallocgfw.app.xray.TailscaleRuntimeManager
import com.mallocgfw.app.xray.normalizePrivateTailscaleSubnet
import com.mallocgfw.app.xray.VpnRuntimeStore
import com.mallocgfw.app.xray.VpnServiceController
import com.mallocgfw.app.xray.XrayCoreManager
import com.mallocgfw.app.xray.XrayCoreStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections

/**
 * P3-A: shared-element helper. Applies [SharedTransitionScope.sharedElement]
 * for [key] only when both scopes are present; otherwise returns the
 * receiver unchanged, so screens keep working from call sites that do not
 * pass scopes (and so a mismatched/missing key degrades to the plain page
 * transition instead of crashing). The scopes never flip null<->non-null
 * for a given screen instance: MallocGfwApp always passes both, other
 * call sites always pass neither.
 *
 * Keys carry a source prefix ("home" / "servers" / "custom" / "default") so
 * two lists that can show the same node/rule id never share a key while
 * both are mounted — e.g. tabbing Home -> Servers must not fling the node
 * name from the Home card into the Servers row. The detail side takes its
 * prefix from the screen it was opened from (screenHistory.lastOrNull());
 * a prefix mismatch simply means no shared element runs.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedElementOrSelf(
    key: String?,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
): Modifier {
    val scope = sharedTransitionScope
    val visibilityScope = animatedVisibilityScope
    if (key == null || scope == null || visibilityScope == null) return this
    val state = scope.rememberSharedContentState(key = key)
    return with(scope) {
        sharedElement(sharedContentState = state, animatedVisibilityScope = visibilityScope)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MallocGfwApp(
    launchRequest: MainActivity.LaunchRequest? = null,
    onLaunchRequestConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val quickTileLabel = stringResource(R.string.qs_tile_label)
    val scope = rememberCoroutineScope()
    val screenStateHolder = rememberSaveableStateHolder()
    val initialLoad = remember { AppController.loadForUi(context) }
    val initialState = initialLoad.state
    val xraySnapshot by XrayCoreManager.snapshot.collectAsState()
    val tailscaleSnapshot by TailscaleRuntimeManager.snapshot.collectAsState()
    val mcpStatus by McpRuntime.status.collectAsState()
    val vpnSnapshot by VpnRuntimeStore.snapshot.collectAsState()
    val unappliedStreamingServices by StreamingMediaManager.unappliedServices.collectAsState()
    var screen by rememberSaveable { mutableStateOf(AppScreen.Launch) }
    var screenHistory by rememberSaveable { mutableStateOf(listOf<AppScreen>()) }
    // P3-A: direction of the last navigation, read by pageTransitionSpec.
    // True only for a back navigation (onBack); every forward step
    // (goToMain / navigateSecondary) clears it. Set after the navigation
    // itself inside onBack, because onBack routes through goToMain.
    // P3-A: shared-element key prefix for the detail page, captured when
    // the detail is opened (not derived from screenHistory, which onBack
    // has already popped by the time the return transition runs).
    var nodeDetailSharedPrefix by rememberSaveable { mutableStateOf<String?>(null) }
    var ruleDetailSharedPrefix by rememberSaveable { mutableStateOf<String?>(null) }
    var isBackNavigation by remember { mutableStateOf(false) }
    var previousMainTab by rememberSaveable { mutableStateOf(MainTab.Home) }
    // Where "Add nodes" was opened from (Nodes "+", or Home with no nodes yet).
    var importReturnTab by rememberSaveable { mutableStateOf(MainTab.Servers) }
    var mainTab by rememberSaveable { mutableStateOf(MainTab.Home) }
    var connectionStatus by rememberSaveable { mutableStateOf(ConnectionStatus.Disconnected) }
    // The saved state lives in AppController, shared with the MCP server, the
    // VPN service and background sync. These read it (recomposing on any
    // change, wherever it came from) and write through it; it saves itself.
    var proxyMode: ProxyMode by AppStateField({ it.proxyMode }) { s, v -> s.copy(proxyMode = v) }
    var appSettings: com.mallocgfw.app.model.AppSettings by AppStateField({ it.settings }) { s, v -> s.copy(settings = v) }
    var selectedServerId: String by AppStateField(
        { s -> s.selectedServerId.ifBlank { s.servers.firstOrNull { !it.hiddenUnsupported }?.id.orEmpty() } },
    ) { s, v -> s.copy(selectedServerId = v) }
    // Nodes page current group (FlClash proxies tab): the chip bar shows
    // this group; "" means "the group holding the selected node, else
    // the first" (currentServerSection).
    var currentServerGroupId: String by AppStateField({ it.currentServerGroupId }) { s, v -> s.copy(currentServerGroupId = v) }
    // Last "全部同步" batch completion (b7): null until the first full
    // update has run; shown on the 配置 tab.
    var lastRefreshAllAtMs: Long? by AppStateField({ it.lastRefreshAllAtMs }) { s, v -> s.copy(lastRefreshAllAtMs = v) }
    var selectedRuleSourceId by rememberSaveable {
        mutableStateOf(initialState.ruleSources.firstOrNull()?.id.orEmpty())
    }
    /** The subscription whose override editor is open (a3); "" when none. */
    var selectedOverrideSubscriptionId by rememberSaveable { mutableStateOf("") }
    var ruleEditorSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var ruleEditorKind by rememberSaveable { mutableStateOf(RuleSourceKind.RemoteUrl) }
    var preProxyPickerOwnerNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var nodeLinkPickerMode by rememberSaveable { mutableStateOf(NodeLinkPickerMode.PreProxy) }
    var showSpeedTestOptions by remember { mutableStateOf(false) }
    // G1: the Settings → General → Speed test row opens the same dialog
    // in settings mode (size default only, no test runs).
    var showSettingsSpeedTestDialog by rememberSaveable { mutableStateOf(false) }
    // F7 anchor: long-press on the Nodes page jumps to General scrolled
    // to the Speed test group; consumed by GeneralSettingsScreen.
    var settingsGeneralScrollTarget by remember { mutableStateOf<String?>(null) }
    var importInput by rememberSaveable { mutableStateOf("") }
    val servers: List<ServerNode> by AppStateView { it.servers }
    // F2 KeepTop pool preview for the nodes-page footer: the members the
    // next connect would balance across, from the same saved measurements
    // the connect path reads (no new probes here). Recomputed when the
    // nodes or the settings change — the same moments the pool itself
    // would change.
    // A9: the same membership test evaluate() uses, so the preview counts
    // the pool the next connect would really run. usable() reads whether
    // the VPN is running, so connectionStatus is a remember key.
    val keepTopPoolSize = remember(servers, selectedServerId, appSettings, connectionStatus) {
        KeepTopPool.select(
            selected = servers.firstOrNull { it.id == selectedServerId },
            servers = servers,
            settings = appSettings,
            usable = AutoSelectRunner.usable(context),
        )?.members?.size ?: 0
    }
    val serverGroups: List<ServerGroup> by AppStateView { it.serverGroups }
    val subscriptions: List<SubscriptionItem> by AppStateView { it.subscriptions }
    val ruleSources: List<RuleSourceItem> by AppStateView { it.ruleSources }
    val recentImports: List<String> by AppStateView { it.recentImports }
    val protectedApps: List<ProtectedApp> by AppStateView { it.protectedApps }
    // Nodes tab: the chip bar shows one group at a time (FlClash proxies
    // tab); the group is remembered in [currentServerGroupId]. There are
    // no collapsible sections anymore, so there is no per-group expanded
    // map to keep.
    var diagnostics by remember { mutableStateOf(buildDiagnostics()) }
    var diagnosticRunId by remember { mutableIntStateOf(0) }
    var pendingImport by remember { mutableStateOf<ImportPreview?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var importInFlight by remember { mutableStateOf(false) }
    /** Settings cleared because nodes went away (delete, refresh, sync), shown once. */
    val removalNotice by AppController.removalNotice.collectAsState()
    var startupHiddenUnsupportedNodeCount by rememberSaveable {
        mutableIntStateOf(initialLoad.newlyHiddenUnsupportedNodeCount)
    }
    var runtimeMessage by remember { mutableStateOf<String?>(null) }
    // T3-2: a failed camera scan must unlock the camera and show the error
    // on the scan page. importScannedCode bumps this on failure; the scan
    // screen resets its lock and shows the message when it changes.
    var qrScanFailureNonce by remember { mutableIntStateOf(0) }
    var qrScanFailureMessage by remember { mutableStateOf<String?>(null) }
    var ruleMessage by remember { mutableStateOf<String?>(null) }
    /** "Geo data updated", shown for a moment in the Geo line at the bottom of Rules. */
    var geoDataUpdatedNotice by remember { mutableStateOf(false) }
    // C7: survives rotation — a plain remember dropped the banner and
    // its per-item failure list before the user had read them.
    var subscriptionMessage by rememberSaveable { mutableStateOf<String?>(null) }
    // "全部同步" batch (FlClash profiles.dart _handleRefreshAll): the
    // per-item failures of the last batch, shown when the user taps the
    // "更新失败 N 项" banner. Cleared when a new batch starts and by any
    // single refresh, so the banner never opens a stale list.
    // C7: rememberSaveable too — Pair is not Parcelable, so the list is
    // flattened to strings by an explicit saver instead of relying on
    // the default saver.
    var refreshFailures by rememberSaveable(
        stateSaver = listSaver(
            save = { failures -> failures.flatMap { (name, error) -> listOf(name, error) } },
            restore = { flat ->
                flat.filterIsInstance<String>().chunked(2).mapNotNull { part ->
                    if (part.size == 2) part[0] to part[1] else null
                }
            },
        ),
    ) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    // Monotonic id so only the newest "全部同步" batch may write the
    // final summary; an older batch finishing late must not overwrite it.
    var refreshAllBatchId by remember { mutableIntStateOf(0) }
    var settingsMessage by remember { mutableStateOf<String?>(null) }
    var updateState by remember { mutableStateOf(AppUpdateUiState()) }
    // Red dots on Me, Settings, About and "Check for updates" while a newer
    // release exists. Opening the update page hides them until the app is
    // next opened (then the check runs again and they come back if the user
    // still hasn't updated).
    var seenUpdateTag by rememberSaveable { mutableStateOf<String?>(null) }
    val updateBadge by remember {
        derivedStateOf {
            val info = updateState.info
            info != null &&
                info.tagName != seenUpdateTag &&
                info.isNewerThan(AppUpdateManager.currentVersionCode(context), AppUpdateManager.currentVersionName(context))
        }
    }
    var showUpdatePrompt by rememberSaveable { mutableStateOf(false) }
    var showLatestVersionDialog by rememberSaveable { mutableStateOf(false) }
    var pendingVpnServerId by rememberSaveable { mutableStateOf<String?>(null) }
    /** Whether the pending permission-grant connect was automatic: carried to beginConnect's guard. */
    var pendingVpnAutomatic by rememberSaveable { mutableStateOf(false) }
    /** Whether the pending permission-grant connect was a settings-change reconnect: carried to the breaker's exemption. */
    var pendingVpnSettingsChange by rememberSaveable { mutableStateOf(false) }
    var pendingReconnectServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReconnectMessage by rememberSaveable { mutableStateOf<String?>(null) }
    /** Whether the queued blocking reconnect was automatic (not a tap): carried to beginConnect's guard. */
    var pendingReconnectAutomatic by rememberSaveable { mutableStateOf(false) }
    /** Whether the queued blocking reconnect re-applies a settings change: exempt from breaker accounting. */
    var pendingReconnectSettingsChange by rememberSaveable { mutableStateOf(false) }
    var blockingReconnectInFlight by rememberSaveable { mutableStateOf(false) }
    var ruleAnalysisReport by remember { mutableStateOf<RuleAnalysisReport?>(null) }
    var ruleAnalysisInFlight by remember { mutableStateOf(false) }
    var blockingReconnectMessage by rememberSaveable { mutableStateOf<String?>(null) }
    // The service still reports Connected for a moment after a reconnect is
    // asked for: only a Connected seen after it went down ends the dialog.
    var blockingReconnectSawDrop by rememberSaveable { mutableStateOf(false) }
    var pendingProtectedAppsApply by rememberSaveable { mutableStateOf(false) }
    var pendingStreamingRoutingApply by rememberSaveable { mutableStateOf(false) }
    var disconnectInFlight by rememberSaveable { mutableStateOf(false) }
    var lastAutoLatencyProbeServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastRequestedConnectionServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastFallbackTargetServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var defaultRulesBootstrapped by rememberSaveable { mutableStateOf(false) }
    /** Bumped to check again for rule lists to download (after a restore). */
    var ruleBootstrapNonce by remember { mutableIntStateOf(0) }
    var manualDisconnectRequested by rememberSaveable { mutableStateOf(false) }
    var perAppSearch by rememberSaveable { mutableStateOf("") }
    var selectedStreamingServiceId by rememberSaveable { mutableStateOf("") }
    var selectedPerAppId by rememberSaveable { mutableStateOf("") }
    var localNodeDraft by remember { mutableStateOf(LocalNodeDraft()) }
    var editingLocalNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var localNodeCompatibilityWarning by rememberSaveable { mutableStateOf<String?>(null) }
    var localNodeBuilderMessage by remember { mutableStateOf<String?>(null) }
    var geoDataSnapshot by remember {
        mutableStateOf(
            GeoDataSnapshot(
                status = GeoDataStatus.Idle,
                updatedAt = "加载中…",
                sourceLabel = "加载中…",
                geoipBytes = 0L,
                geositeBytes = 0L,
            ),
        )
    }
    var geoDataUpdating by remember { mutableStateOf(false) }
    var syncInFlight by remember { mutableStateOf(false) }
    var logViewerText by remember { mutableStateOf("") }
    val homeListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val rulesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val latencyTestInFlight = remember { mutableStateMapOf<String, Boolean>() }
    /** S3: nodes whose probe has run 1 s without answering yet — their rows
     * show "暂无结果" instead of the pre-test state until the real result
     * lands. Cleared with the in-flight mark in runLatencyTest. */
    val latencyProvisionalIds = remember { mutableStateMapOf<String, Boolean>() }
    // (Single-source latency, 2026-12-06: the old warm-throttle state that
    // gated snapshot rebuilds is gone with the snapshot itself — sections
    // now derive from the live servers state, see serverSections below.
    // The 200 ms rhythm that remains is the batch flush's write-back
    // cadence, LATENCY_FLUSH_INTERVAL_MS.)
    // E: the group latency run's progress for the nodes page status line.
    // Written only from testGroupLatency (start / flushBatch rhythm /
    // finally) out of LatencyBatchRun's own bookkeeping — the UI never
    // estimates these numbers from list state.
    var latencyRunProgress by remember { mutableStateOf<LatencyRunProgressUi?>(null) }
    val downloadTestInFlight = remember { mutableStateMapOf<String, Boolean>() }
    var downloadGroupJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // B-F2: every speed-test run keeps its own cancellation handle —
    // the group latency job (previously launched anonymously, with no
    // stop at all) and the per-node single-test jobs (previously
    // anonymous launches that nothing could cancel). Cancelling one
    // handle cancels only that run.
    var latencyGroupJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // 线1–4 fix: the group latency run lifecycle controller — run
    // generations, in-flight mark ownership, stopped-run memory. Every
    // progress write and every mark release for a group run goes
    // through it (see LatencyRunController).
    val latencyRunController = remember { com.mallocgfw.app.xray.LatencyRunController() }
    val singleDownloadJobs = remember { mutableMapOf<String, kotlinx.coroutines.Job>() }
    val singleLatencyJobs = remember { mutableMapOf<String, kotlinx.coroutines.Job>() }
    var downloadGroupId by remember { mutableStateOf<String?>(null) }
    var downloadGroupProgress by remember { mutableStateOf<String?>(null) }
    val ruleUpdateInFlight = remember { mutableStateMapOf<String, Boolean>() }
    val subscriptionRefreshInFlight = remember { mutableStateMapOf<String, Boolean>() }
    // Single-source latency (2026-12-06): there is deliberately NO cached
    // copy of the node sections here anymore. The old warmServerSections()
    // snapshot froze whatever latency values existed when some UI action
    // last remembered to warm it, while service-side writers (NodeMonitor,
    // AutoSelectRunner, MonitorWorker, the session health checker) never
    // warmed at all — so cards showed indefinitely old numbers while Home
    // read the live state. serverSections below derives from the live
    // servers/serverGroups state on every state change, so every reader
    // sees the one ServerNode.latencyMs fact source at the same moment.

    fun currentPersistedState(): PersistedAppState = AppController.current()

    /**
     * Another app's VPN, confirmed twice 500 ms apart: right after our own
     * tunnel goes down the system can still briefly report a VPN network,
     * and that must not read as "another VPN". Only used by automatic
     * connects/reconnects — a manual tap never calls this.
     */
    suspend fun anotherVpnActiveConfirmed(): Boolean {
        if (!VpnServiceController.isAnotherVpnActive(context)) return false
        delay(500)
        return VpnServiceController.isAnotherVpnActive(context)
    }

    fun applyPersistedState(nextState: PersistedAppState) {
        AppController.edit { nextState }
    }

    fun goToMain(tab: MainTab) {
        isBackNavigation = false
        if (screen == AppScreen.Subscriptions && tab != MainTab.Import) {
            subscriptionMessage = null
        }
        if (tab == MainTab.Import && mainTab != MainTab.Import) {
            importReturnTab = mainTab
        }
        mainTab = tab
        previousMainTab = tab
        screenHistory = emptyList()
        screen = when (tab) {
            MainTab.Home -> AppScreen.Home
            MainTab.Servers -> AppScreen.Servers
            MainTab.Subscriptions -> AppScreen.Subscriptions
            MainTab.Settings -> AppScreen.Settings
            MainTab.Import -> AppScreen.Import
        }
    }

    fun syncMainTabWithScreen(target: AppScreen) {
        mainTab = target.toMainTab(fallback = mainTab)
    }

    // Selection only — it must never connect by itself: opening a node's
    // detail page or a pre-proxy/fallback picker selects the node to show
    // it, and switching the live tunnel is a separate, explicit step
    // (the Servers list's onSelectServer switches directly; the detail
    // page has its own "连接" button). The staging assignment that lived
    // here ("待切换节点" banner + a second tap) was removed 2026-12-04:
    // tapping a node while connected switches at once.
    fun selectServerForUi(serverId: String) {
        selectedServerId = serverId
    }

    fun navigateSecondary(target: AppScreen) {
        if (screen == AppScreen.Subscriptions && target != AppScreen.Subscriptions) {
            subscriptionMessage = null
        }
        if (screen == target) return
        isBackNavigation = false
        previousMainTab = screen.toMainTab(fallback = MainTab.Home)
        screenHistory = screenHistory + screen
        screen = target
    }

    fun startVpnService(serverId: String, automatic: Boolean = false, settingsChange: Boolean = false) {
        lastRequestedConnectionServerId = serverId
        val server = servers.firstOrNull { it.id == serverId }
            ?: error("未找到要连接的节点。")
        VpnServiceController.start(context, server, automatic = automatic, settingsChange = settingsChange)
    }

    fun scheduleBlockingReconnect(
        server: ServerNode,
        message: String,
        disconnectFirst: Boolean,
        automatic: Boolean = true,
        settingsChange: Boolean = false,
    ) {
        pendingReconnectServerId = server.id
        pendingReconnectMessage = message
        pendingReconnectAutomatic = automatic
        pendingReconnectSettingsChange = settingsChange
        blockingReconnectInFlight = true
        blockingReconnectMessage = message
        blockingReconnectSawDrop = !disconnectFirst
        runtimeMessage = message
        if (disconnectFirst) {
            disconnectInFlight = true
            connectionStatus = ConnectionStatus.Disconnecting
            // Our own reconnect: allowed in lockdown mode, unlike the user's disconnect.
            VpnServiceController.disconnectForReconnect(context)
        } else {
            disconnectInFlight = false
            connectionStatus = ConnectionStatus.Disconnected
        }
    }

    /**
     * [automatic]: a settings change / failover reconnect, not a tap.
     * Defaults to true — every caller except the manual node switch in
     * [connectOrSwitchServer] is automatic. Automatic reconnects stand
     * down at the service when another app's VPN owns the slot.
     */
    fun reconnectVpnForSettingsChange(server: ServerNode, message: String, automatic: Boolean = true, settingsChange: Boolean = false) {
        // This entry point is the settings-change reconnect chain: an
        // automatic call here re-applies a settings change, so it is
        // exempt from breaker accounting. The one automatic=false caller
        // (the manual node switch in connectOrSwitchServer) is a tap and
        // stays unmarked unless a caller passes settingsChange explicitly.
        scheduleBlockingReconnect(
            server = server,
            message = message,
            disconnectFirst = true,
            automatic = automatic,
            settingsChange = automatic || settingsChange,
        )
    }

    fun resolveServerForSettingsReconnect(): ServerNode? {
        val candidateIds = listOf(
            vpnSnapshot.activeServerId,
            selectedServerId,
            appSettings.lastConnectedServerId,
        ).filterNotNull().filter { it.isNotBlank() }
        return candidateIds.firstNotNullOfOrNull { candidateId ->
            servers.firstOrNull { it.id == candidateId }
        } ?: servers.firstOrNull()
    }

    fun reconnectForTailscaleChange(message: String) {
        if (connectionStatus == ConnectionStatus.Connected || VpnServiceController.isRunning()) {
            resolveServerForSettingsReconnect()?.let { reconnectVpnForSettingsChange(it, message) }
        }
    }

    fun connectTailscale(authKey: String) {
        val nextSettings = appSettings.copy(tailscaleEnabled = true)
        appSettings = nextSettings
        scope.launch {
            TailscaleRuntimeManager.restart(context, nextSettings, authKey)
                .onSuccess {
                    runtimeMessage = "Tailscale 已连接，Tailnet 分流已准备就绪。"
                    reconnectForTailscaleChange("Tailscale 已连接，正在重新加载分流…")
                }
                .onFailure { error ->
                    runtimeMessage = error.message ?: "Tailscale 连接失败。"
                }
        }
    }

    fun restartTailscaleForSettings(nextSettings: com.mallocgfw.app.model.AppSettings, message: String) {
        appSettings = nextSettings
        scope.launch {
            TailscaleRuntimeManager.restart(context, nextSettings)
                .onSuccess {
                    runtimeMessage = message
                    reconnectForTailscaleChange("Tailscale 设置已变更，正在重新加载分流…")
                }
                .onFailure { error ->
                    runtimeMessage = error.message ?: "Tailscale 设置未能应用。"
                }
        }
    }

    // Real VPN permission state for the Me row and the permission page.
    // Refreshed on every resume: the user can revoke it in system settings,
    // or another VPN app can take it over.
    var vpnPermissionGranted by remember { mutableStateOf(VpnService.prepare(context) == null) }
    LifecycleResumeEffect(Unit) {
        vpnPermissionGranted = VpnService.prepare(context) == null
        onPauseOrDispose { }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val serverId = pendingVpnServerId
        pendingVpnServerId = null
        val automatic = pendingVpnAutomatic
        pendingVpnAutomatic = false
        val settingsChange = pendingVpnSettingsChange
        pendingVpnSettingsChange = false
        vpnPermissionGranted = VpnService.prepare(context) == null
        if (serverId == null) {
            // Asked from the permission page only: no connection to start.
            return@rememberLauncherForActivityResult
        }
        if (result.resultCode == Activity.RESULT_OK && !serverId.isNullOrBlank()) {
            disconnectInFlight = false
            connectionStatus = ConnectionStatus.Connecting
            runtimeMessage = "VPN 权限已授予，正在启动连接…"
            startVpnService(serverId, automatic = automatic, settingsChange = settingsChange)
        } else {
            disconnectInFlight = false
            connectionStatus = ConnectionStatus.Disconnected
            runtimeMessage = "未授予 VPN 权限。"
            blockingReconnectInFlight = false
            blockingReconnectMessage = null
            appSettings = appSettings.copy(resumeConnectionOnLaunch = false)
        }
    }

    // ---- settings backup (ConfigBackup) ----
    var pendingRestore by remember { mutableStateOf<PersistedAppState?>(null) }
    var pendingSettingsImport by remember { mutableStateOf<com.mallocgfw.app.model.AppSettings?>(null) }
    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = com.mallocgfw.app.model.ConfigBackup.export(AppController.current(), APP_DISPLAY_VERSION, System.currentTimeMillis())
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("openOutputStream returned null")
                    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }
            settingsMessage = result.fold(
                onSuccess = {
                    tr(
                        "配置已导出。文件里有节点密码和订阅链接，请妥善保管。",
                        "Settings exported. The file holds node passwords and subscription links: keep it safe.",
                        "Настройки экспортированы. В файле пароли узлов и ссылки подписок: храните его надёжно.",
                    )
                },
                onFailure = { error ->
                    AppLogManager.append(context, "BACKUP", "配置导出失败", error)
                    tr("导出失败：${error.message.orEmpty()}", "Export failed: ${error.message.orEmpty()}", "Не удалось экспортировать: ${error.message.orEmpty()}")
                },
            )
        }
    }
    val backupRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: error("openInputStream returned null")
                    val bytes = input.use { stream ->
                        // A backup is a few megabytes at most; refuse anything absurd.
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val read = stream.read(chunk)
                            if (read < 0) break
                            buffer.write(chunk, 0, read)
                            if (buffer.size() > 64 * 1024 * 1024) error(tr("文件太大，不是备份文件。", "The file is too large to be a backup.", "Файл слишком большой для резервной копии."))
                        }
                        buffer.toByteArray()
                    }
                    com.mallocgfw.app.model.ConfigBackup.parse(String(bytes, Charsets.UTF_8))
                }
            }.onSuccess { restored ->
                pendingRestore = restored
            }.onFailure { error ->
                AppLogManager.append(context, "BACKUP", "备份文件读取失败", error)
                settingsMessage = error.message ?: tr("无法读取备份文件。", "Couldn't read the backup file.", "Не удалось прочитать файл резервной копии.")
            }
        }
    }

    // F6: anonymous settings export / import — settings only, no nodes,
    // subscriptions, rules or secrets (ConfigBackup strips those keys).
    val settingsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = com.mallocgfw.app.model.ConfigBackup.exportSettingsAnonymized(currentPersistedState(), APP_DISPLAY_VERSION, System.currentTimeMillis())
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("openOutputStream returned null")
                    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }
            settingsMessage = result.fold(
                onSuccess = {
                    tr(
                        "设置已导出（不含节点、订阅与密钥）。",
                        "Settings exported (no nodes, subscriptions or keys).",
                        "Настройки экспортированы (без узлов, подписок и ключей).",
                    )
                },
                onFailure = { error ->
                    AppLogManager.append(context, "BACKUP", "设置导出失败", error)
                    tr("导出失败：${error.message.orEmpty()}", "Export failed: ${error.message.orEmpty()}", "Не удалось экспортировать: ${error.message.orEmpty()}")
                },
            )
        }
    }
    val settingsImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: error("openInputStream returned null")
                    val bytes = input.use { stream ->
                        // A settings file is kilobytes; refuse anything absurd.
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val read = stream.read(chunk)
                            if (read < 0) break
                            buffer.write(chunk, 0, read)
                            if (buffer.size() > 1024 * 1024) error(tr("文件太大，不是设置文件。", "The file is too large to be a settings file.", "Файл слишком большой для файла настроек."))
                        }
                        buffer.toByteArray()
                    }
                    com.mallocgfw.app.model.ConfigBackup.parseSettings(String(bytes, Charsets.UTF_8), currentPersistedState())
                }
            }.onSuccess { parsed ->
                pendingSettingsImport = parsed
            }.onFailure { error ->
                AppLogManager.append(context, "BACKUP", "设置文件读取失败", error)
                settingsMessage = error.message ?: tr("无法读取设置文件。", "Couldn't read the settings file.", "Не удалось прочитать файл настроек.")
            }
        }
    }

    /** Opens the settings file picker, refusing while a tunnel built from the old settings is up. */
    fun pickSettingsImportFile() {
        if (VpnServiceController.isRunning()) {
            settingsMessage = tr("请先断开 VPN，再导入设置。", "Disconnect the VPN first, then import settings.", "Сначала отключите VPN, затем импортируйте настройки.")
        } else {
            runCatching { settingsImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                .onFailure { settingsMessage = tr("无法打开文件选择器。", "Couldn't open the file picker.", "Не удалось открыть выбор файла.") }
        }
    }

    /** Applies a confirmed settings import. Guarded like a restore: never swap the settings under a live tunnel. */
    fun applySettingsImport(parsed: com.mallocgfw.app.model.AppSettings) {
        if (VpnServiceController.isRunning()) {
            settingsMessage = tr("请先断开 VPN，再导入设置。", "Disconnect the VPN first, then import settings.", "Сначала отключите VPN, затем импортируйте настройки.")
            return
        }
        val oldLogLevel = appSettings.logLevel
        AppController.edit { it.copy(settings = parsed) }
        com.mallocgfw.app.model.AppTextLanguage.apply(parsed.language)
        // The import only runs while disconnected (guard above), so a new
        // log level follows updateLogLevel's disconnected rule: it takes
        // effect on the next connection, and the message says so.
        settingsMessage = if (parsed.logLevel != oldLogLevel) {
            tr("设置已导入。日志级别将在下次连接时生效。", "Settings imported. The log level takes effect on the next connection.", "Настройки импортированы. Уровень журнала вступит в силу при следующем подключении.")
        } else {
            tr("设置已导入。", "Settings imported.", "Настройки импортированы.")
        }
    }

    /** Opens the file picker, refusing while a tunnel built from the old state is up. */
    fun pickBackupFile() {
        if (VpnServiceController.isRunning()) {
            settingsMessage = tr("请先断开 VPN，再恢复配置。", "Disconnect the VPN first, then restore.", "Сначала отключите VPN, затем восстановите настройки.")
        } else {
            runCatching { backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }
                .onFailure { settingsMessage = tr("无法打开文件选择器。", "Couldn't open the file picker.", "Не удалось открыть выбор файла.") }
        }
    }

    fun applyRestoredState(restored: PersistedAppState) {
        // The tunnel was built from the settings being replaced.
        if (VpnServiceController.isRunning()) {
            settingsMessage = tr("请先断开 VPN，再恢复配置。", "Disconnect the VPN first, then restore.", "Сначала отключите VPN, затем восстановите настройки.")
            return
        }
        AppController.edit { restored }
        com.mallocgfw.app.model.AppTextLanguage.apply(restored.settings.language)
        // Downloaded rule lists aren't in a backup: fetch the ones that are on.
        defaultRulesBootstrapped = false
        ruleBootstrapNonce += 1
        AppLogManager.append(context, "BACKUP", "已从备份恢复配置：${restored.servers.size} 个节点，${restored.subscriptions.size} 个订阅")
        settingsMessage = tr(
            "配置已恢复：${restored.servers.size} 个节点，${restored.subscriptions.size} 个订阅。",
            "Settings restored: ${restored.servers.size} nodes, ${restored.subscriptions.size} subscriptions.",
            "Настройки восстановлены: узлов ${restored.servers.size}, подписок ${restored.subscriptions.size}.",
        )
    }

    /** G3: settings reset — defaults only; subscriptions, nodes and rules stay. Guarded like a restore: never swap the settings under a live tunnel. */
    fun resetAllSettings() {
        if (VpnServiceController.isRunning()) {
            settingsMessage = tr("请先断开 VPN，再重置设置。", "Disconnect the VPN first, then reset settings.", "Сначала отключите VPN, затем сбросьте настройки.")
            return
        }
        AppController.edit { StateOps.resetSettings(it) }
        com.mallocgfw.app.model.AppTextLanguage.apply(AppController.current().settings.language)
        settingsMessage = tr(
            "设置已恢复成默认值。订阅、节点和规则都不动。",
            "Settings reset to defaults. Subscriptions, nodes and rules are untouched.",
            "Настройки возвращены к значениям по умолчанию. Подписки, узлы и правила не тронуты.",
        )
    }

    // ---- WebDAV backup sync (same payload as the file export) ----
    fun saveWebDavConfig(serverUrl: String, username: String, password: String) {
        val normalized = serverUrl.trim().trimEnd('/')
        if (!com.mallocgfw.app.sync.isValidWebDavServerUrl(normalized)) {
            settingsMessage = tr("服务器地址不对：请填 http(s) 开头的地址。", "That server address is wrong: use an http(s) address.", "Неверный адрес сервера: используйте адрес http(s).")
            return
        }
        if (username.isBlank() || password.isEmpty()) {
            settingsMessage = tr("请填写 WebDAV 账号和密码。", "Enter the WebDAV username and password.", "Введите имя и пароль WebDAV.")
            return
        }
        AppController.edit {
            it.copy(settings = it.settings.copy(webDavServerUrl = normalized, webDavUsername = username.trim(), webDavPassword = password))
        }
        settingsMessage = tr("WebDAV 服务器已保存，可以测试连接或备份一次。", "WebDAV server saved. Test the connection or back up once.", "Сервер WebDAV сохранён. Проверьте соединение или сделайте копию.")
    }

    fun clearWebDavConfig() {
        AppController.edit {
            it.copy(settings = it.settings.copy(webDavServerUrl = "", webDavUsername = "", webDavPassword = "", webDavAutoBackup = false, webDavLastBackupMs = 0L))
        }
        settingsMessage = tr("已断开 WebDAV，自动备份已关闭。", "WebDAV disconnected; auto-backup is off.", "WebDAV отключён, автобэкап выключен.")
    }

    fun setWebDavAutoBackup(enabled: Boolean) {
        if (enabled && WebDavBackup.configOf(appSettings) == null) {
            settingsMessage = tr("请先设置 WebDAV 服务器。", "Set up a WebDAV server first.", "Сначала настройте сервер WebDAV.")
            return
        }
        AppController.edit { it.copy(settings = it.settings.copy(webDavAutoBackup = enabled)) }
    }

    fun testWebDavConnection() {
        val config = WebDavBackup.configOf(appSettings)
        if (config == null) {
            settingsMessage = tr("请先设置 WebDAV 服务器。", "Set up a WebDAV server first.", "Сначала настройте сервер WebDAV.")
            return
        }
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { WebDavBackup.testConnection(config) } }
            settingsMessage = result.fold(
                onSuccess = { tr("WebDAV 连接正常，备份目录可读写。", "WebDAV connection works; the backup folder is readable.", "Соединение WebDAV работает, папка копий доступна.") },
                onFailure = { error ->
                    AppLogManager.append(context, "WEBDAV", "WebDAV 连接测试失败", error)
                    tr("连接失败：${error.message.orEmpty()}", "Connection failed: ${error.message.orEmpty()}", "Не удалось подключиться: ${error.message.orEmpty()}")
                },
            )
        }
    }

    fun backupToWebDav() {
        val config = WebDavBackup.configOf(appSettings)
        if (config == null) {
            settingsMessage = tr("请先设置 WebDAV 服务器。", "Set up a WebDAV server first.", "Сначала настройте сервер WebDAV.")
            return
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { WebDavBackup.uploadNow(config, AppController.current(), APP_DISPLAY_VERSION) }
            }
            result.onSuccess { nowMs ->
                WebDavBackup.markBackedUp(nowMs)
                settingsMessage = tr("已备份到 WebDAV。", "Backed up to WebDAV.", "Сохранено в WebDAV.")
            }.onFailure { error ->
                AppLogManager.append(context, "WEBDAV", "备份到 WebDAV 失败", error)
                settingsMessage = tr("备份失败：${error.message.orEmpty()}", "Backup failed: ${error.message.orEmpty()}", "Не удалось сохранить: ${error.message.orEmpty()}")
            }
        }
    }

    /** Downloads the backup and hands it to the existing restore confirmation flow (never overwrites silently). */
    fun restoreFromWebDav() {
        if (VpnServiceController.isRunning()) {
            settingsMessage = tr("请先断开 VPN，再恢复配置。", "Disconnect the VPN first, then restore.", "Сначала отключите VPN, затем восстановите настройки.")
            return
        }
        val config = WebDavBackup.configOf(appSettings)
        if (config == null) {
            settingsMessage = tr("请先设置 WebDAV 服务器。", "Set up a WebDAV server first.", "Сначала настройте сервер WebDAV.")
            return
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { WebDavBackup.downloadText(config) }
            }.mapCatching { text ->
                com.mallocgfw.app.model.ConfigBackup.parse(text)
            }.onSuccess { restored ->
                pendingRestore = restored
            }.onFailure { error ->
                AppLogManager.append(context, "BACKUP", "从 WebDAV 读取备份失败", error)
                settingsMessage = error.message ?: tr("无法读取 WebDAV 上的备份。", "Couldn't read the backup on WebDAV.", "Не удалось прочитать копию из WebDAV.")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            navigateSecondary(AppScreen.QrScanner)
        } else {
            runtimeMessage = "未授予相机权限，无法扫码导入。"
        }
    }

    fun requestVpnConnection(server: ServerNode?, navigateHomeAfterStart: Boolean = false, automatic: Boolean = false, settingsChange: Boolean = false) {
        if (server == null) {
            runtimeMessage = "请先导入并选择一个节点。"
            goToMain(MainTab.Import)
            return
        }
        if (navigateHomeAfterStart) {
            goToMain(MainTab.Home)
        }
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            pendingVpnServerId = server.id
            pendingVpnAutomatic = automatic
            pendingVpnSettingsChange = settingsChange
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            pendingVpnServerId = null
            pendingVpnAutomatic = false
            pendingVpnSettingsChange = false
            disconnectInFlight = false
            connectionStatus = ConnectionStatus.Connecting
            runtimeMessage = "正在申请系统 VPN 并启动连接…"
            startVpnService(server.id, automatic = automatic, settingsChange = settingsChange)
        }
    }

    fun requestVpnPermission() {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent == null) {
            vpnPermissionGranted = true
            return
        }
        pendingVpnServerId = null
        pendingVpnAutomatic = false
        pendingVpnSettingsChange = false
        vpnPermissionLauncher.launch(prepareIntent)
    }

    fun requestQuickSettingsTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            settingsMessage = "当前系统不支持应用内直接添加快捷开关，请到系统下拉菜单的编辑页手动添加。"
            return
        }
        val activity = context as? Activity
        if (activity == null || activity.isFinishing) {
            settingsMessage = "当前无法拉起系统快捷开关面板，请稍后重试。"
            return
        }
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager == null) {
            settingsMessage = "当前系统没有提供快捷开关服务，请在系统编辑页手动添加。"
            return
        }
        statusBarManager.requestAddTileService(
            ComponentName(context, VpnQuickSettingsTileService::class.java),
            quickTileLabel,
            Icon.createWithResource(context, R.drawable.ic_vpn_tile),
            ContextCompat.getMainExecutor(context),
        ) { result ->
            settingsMessage = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "VPN 快捷开关已添加到下拉菜单。"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "VPN 快捷开关已经添加过了。"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "你取消了添加快捷开关。"
                StatusBarManager.TILE_ADD_REQUEST_ERROR_APP_NOT_IN_FOREGROUND -> "请保持应用在前台后再试一次。"
                StatusBarManager.TILE_ADD_REQUEST_ERROR_BAD_COMPONENT -> "快捷开关组件无效，请重新安装这版应用后再试。"
                StatusBarManager.TILE_ADD_REQUEST_ERROR_MISMATCHED_PACKAGE -> "系统拒绝了当前快捷开关请求。"
                StatusBarManager.TILE_ADD_REQUEST_ERROR_NOT_CURRENT_USER -> "当前系统用户不支持添加这个快捷开关。"
                StatusBarManager.TILE_ADD_REQUEST_ERROR_NO_STATUS_BAR_SERVICE -> "当前系统没有状态栏快捷开关服务。"
                StatusBarManager.TILE_ADD_REQUEST_ERROR_REQUEST_IN_PROGRESS -> "系统已经在处理另一个快捷开关请求，请稍后再试。"
                else -> tr("添加快捷开关失败，系统返回代码 $result。", "Couldn't add the Quick Settings tile (system code $result).", "Не удалось добавить плитку быстрых настроек (код системы $result).")
            }
        }
    }

    // The system's light/dark setting until the user picks one with the toggle.
    val systemDarkTheme = isSystemInDarkTheme()
    val lightTheme = if (appSettings.followSystemTheme) !systemDarkTheme else appSettings.lightThemeEnabled

    fun toggleThemeMode() {
        appSettings = appSettings.copy(lightThemeEnabled = !lightTheme, followSystemTheme = false)
    }

    fun updateLanguage(language: AppLanguage) {
        if (appSettings.language == language) return
        val previousRegion = appSettings.geoRoutingRegion
        AppController.edit { StateOps.setLanguage(it, language) }
        val geoRoutingRegionChanged = appSettings.geoRoutingRegion != previousRegion
        val shouldReconnect = geoRoutingRegionChanged && (
            VpnServiceController.isRunning() ||
                connectionStatus == ConnectionStatus.Connected ||
                connectionStatus == ConnectionStatus.Connecting ||
                connectionStatus == ConnectionStatus.Disconnecting
            )
        val reconnectServer = resolveServerForSettingsReconnect()
        if (shouldReconnect && reconnectServer != null) {
            reconnectVpnForSettingsChange(
                server = reconnectServer,
                message = "Geo 分流国家已随界面语言更新，正在重连 VPN 以应用新规则…",
            )
        }
    }

    fun updateGeoRoutingRegion(region: AppGeoRoutingRegion) {
        if (blockingReconnectInFlight) return
        if (appSettings.geoRoutingRegion == region) return
        AppController.edit { StateOps.setGeoRoutingRegion(it, region) }
        val shouldReconnect = VpnServiceController.isRunning() ||
            connectionStatus == ConnectionStatus.Connected ||
            connectionStatus == ConnectionStatus.Connecting ||
            connectionStatus == ConnectionStatus.Disconnecting
        val reconnectServer = resolveServerForSettingsReconnect()
        if (shouldReconnect && reconnectServer != null) {
            reconnectVpnForSettingsChange(
                server = reconnectServer,
                message = "Geo 分流国家已更新，正在重连 VPN 以应用新规则…",
            )
        }
    }

    fun updateStreamingRoutingEnabled(enabled: Boolean) {
        AppController.edit { StateOps.setStreamingRoutingEnabled(it, enabled) }
        pendingStreamingRoutingApply = true
        settingsMessage = if (enabled) {
            "流媒体分流已开启。"
        } else {
            "流媒体分流已关闭。"
        }
    }

    fun updateGlobalProxyEnabled(enabled: Boolean) {
        if (blockingReconnectInFlight) return
        if (appSettings.globalProxyEnabled == enabled) return
        AppController.edit { StateOps.setGlobalProxy(it, enabled) }
        val shouldReconnect = VpnServiceController.isRunning() ||
            connectionStatus == ConnectionStatus.Connected ||
            connectionStatus == ConnectionStatus.Connecting ||
            connectionStatus == ConnectionStatus.Disconnecting
        // A running VPN reconnects behind the blocking dialog; no inline line.
        val reconnectServer = resolveServerForSettingsReconnect()
        if (shouldReconnect && reconnectServer != null) {
            reconnectVpnForSettingsChange(
                server = reconnectServer,
                message = if (enabled) {
                    "全局代理已开启，正在重启 VPN 服务。完成前请稍候，局域网/私网仍不走代理。"
                } else {
                    "全局代理已关闭，正在重连 VPN 以恢复规则分流…"
                },
            )
        }
    }

    fun updateProxyMode(nextMode: ProxyMode) {
        if (proxyMode == nextMode) return
        proxyMode = nextMode
        // The two per-app modes exclude each other.
        if (nextMode == ProxyMode.PerApp && appSettings.bypassAppsEnabled) {
            appSettings = appSettings.copy(bypassAppsEnabled = false)
        }
        val perAppEnabled = nextMode == ProxyMode.PerApp
        val shouldReconnect = VpnServiceController.isRunning() ||
            connectionStatus == ConnectionStatus.Connected ||
            connectionStatus == ConnectionStatus.Connecting ||
            connectionStatus == ConnectionStatus.Disconnecting
        if (!perAppEnabled) {
            pendingProtectedAppsApply = false
        }
        settingsMessage = if (perAppEnabled) {
            if (shouldReconnect) {
                "已开启分应用代理，正在重连 VPN 以只代理指定应用。"
            } else {
                "分应用代理已开启。"
            }
        } else {
            if (shouldReconnect) {
                "已关闭分应用代理，正在重连 VPN 以恢复默认模式。"
            } else {
                "已关闭分应用代理，已切回默认模式。"
            }
        }
        val reconnectServer = resolveServerForSettingsReconnect()
        if (shouldReconnect && reconnectServer != null) {
            reconnectVpnForSettingsChange(
                server = reconnectServer,
                message = if (perAppEnabled) {
                    "分应用代理已开启，正在重连 VPN 以应用新模式…"
                } else {
                    "分应用代理已关闭，正在重连 VPN 以恢复默认模式…"
                },
            )
        }
    }

    fun setBypassAppsMode(enabled: Boolean) {
        val shouldReconnect = VpnServiceController.isRunning() ||
            connectionStatus == ConnectionStatus.Connected ||
            connectionStatus == ConnectionStatus.Connecting
        // The two per-app modes exclude each other.
        if (enabled && proxyMode == ProxyMode.PerApp) proxyMode = ProxyMode.Smart
        appSettings = appSettings.copy(bypassAppsEnabled = enabled)
        pendingProtectedAppsApply = false
        settingsMessage = if (enabled) {
            tr("已开启：选中的应用不走 VPN。", "On: the picked apps skip the VPN.", "Включено: выбранные приложения идут без VPN.")
        } else {
            tr("已关闭：所有应用照常走 VPN。", "Off: all apps use the VPN again.", "Выключено: все приложения снова идут через VPN.")
        }
        val reconnectServer = resolveServerForSettingsReconnect()
        if (shouldReconnect && reconnectServer != null) {
            reconnectVpnForSettingsChange(
                server = reconnectServer,
                message = tr("正在重连 VPN 以应用新的分应用设置…", "Reconnecting the VPN to apply the per-app setting…", "Переподключение VPN для применения настройки по приложениям…"),
            )
        }
    }

    fun toggleBypassApp(packageName: String) {
        val current = appSettings.bypassApps
        val next = if (packageName in current) current - packageName else current + packageName
        appSettings = appSettings.copy(bypassApps = next)
        pendingProtectedAppsApply = true
    }

    fun updateProtectedAppEnabled(appId: String) {
        val current = protectedApps.firstOrNull { it.id == appId } ?: return
        val nextEnabled = !current.enabled
        AppController.edit { StateOps.setProtectedApps(it, mapOf(appId to nextEnabled)) }
        pendingProtectedAppsApply = true
        settingsMessage = if (nextEnabled) {
            tr("${current.name} 已加入名单。", "${current.name} added to the list.", "${current.name}: добавлено в список.")
        } else {
            tr("${current.name} 已移出名单。", "${current.name} removed from the list.", "${current.name}: удалено из списка.")
        }
    }

    fun updateProtectedAppRoute(appId: String, enabled: Boolean, serverId: String) {
        val current = protectedApps.firstOrNull { it.id == appId } ?: return
        AppController.edit { StateOps.setProtectedAppRoute(it, appId, enabled, serverId) }
        pendingProtectedAppsApply = true
        settingsMessage = when {
            !enabled -> tr("${current.name} 不再代理。", "${current.name} is no longer proxied.", "${current.name}: без прокси.")
            serverId.isBlank() -> tr("${current.name} 使用默认节点。", "${current.name} uses the default node.", "${current.name}: узел по умолчанию.")
            else -> {
                val name = servers.firstOrNull { it.id == serverId }?.name.orEmpty()
                tr("${current.name} 改走 $name。", "${current.name} now uses $name.", "${current.name}: через $name.")
            }
        }
    }

    fun setProtectedAppsEnabled(appIds: List<String>, enabled: Boolean) {
        if (appIds.isEmpty()) return
        AppController.edit { StateOps.setProtectedApps(it, appIds.associateWith { enabled }) }
        pendingProtectedAppsApply = true
    }

    fun applyProtectedAppsSelection() {
        if (proxyMode != ProxyMode.PerApp && !appSettings.bypassAppsEnabled) {
            settingsMessage = "请先启用分应用代理，再应用当前应用名单。"
            return
        }
        if (!pendingProtectedAppsApply) {
            settingsMessage = "当前分应用代理名单已经是最新状态。"
            return
        }
        val activeServer = servers.firstOrNull { it.id == (vpnSnapshot.activeServerId ?: selectedServerId) }
        if (connectionStatus == ConnectionStatus.Connected && activeServer != null) {
            reconnectVpnForSettingsChange(
                server = activeServer,
                message = "正在重连 VPN 以应用新的分应用代理名单…",
            )
        } else {
            settingsMessage = "应用名单已保存。"
        }
    }

    fun updateStreamingServiceSelection(serviceId: String, serverId: String) {
        AppController.edit { StateOps.setStreamingRoute(it, serviceId, serverId) }
        pendingStreamingRoutingApply = true
        val name = StreamingMediaManager.serviceById(serviceId)?.name
        settingsMessage = if (serverId == StreamingMediaManager.DIRECT) {
            tr("${name ?: "流媒体"} 已设为直连。", "${name ?: "Media"} now goes direct.", "${name ?: "Медиа"}: напрямую.")
        } else {
            tr("${name ?: "流媒体"} 节点已保存。", "${name ?: "Media"} node saved.", "Узел для ${name ?: "медиа"} сохранён.")
        }
    }

    fun applyStreamingRoutingChanges() {
        // Also a retry for services whose rules couldn't be downloaded.
        if (!pendingStreamingRoutingApply && unappliedStreamingServices.isEmpty()) {
            settingsMessage = "当前流媒体分流设置已经是最新状态。"
            return
        }
        val activeServer = servers.firstOrNull { it.id == (vpnSnapshot.activeServerId ?: selectedServerId) }
        if (connectionStatus == ConnectionStatus.Connected && activeServer != null) {
            reconnectVpnForSettingsChange(
                server = activeServer,
                message = if (appSettings.streamingRoutingEnabled) {
                    "正在重连 VPN 以应用新的流媒体分流设置…"
                } else {
                    "正在重连 VPN 以移除流媒体分流设置…"
                },
            )
        } else {
            settingsMessage = "流媒体分流设置已保存。"
        }
    }


    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importInFlight = true
            importError = null
            pendingImport = null
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            runCatching {
                val name = context.resolveDisplayName(uri) ?: "附件导入"
                val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    // C9: cap the read — a wrong pick (a video, a backup
                    // archive) must fail fast instead of loading the whole
                    // file into memory. One byte past the cap is enough to
                    // know it is over.
                    val out = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(chunk)
                        if (read < 0) break
                        total += read
                        if (total > ImportParser.MAX_IMPORT_FILE_BYTES) {
                            error(tr("文件太大（超过 2 MB），请选择订阅文件。", "The file is too large (over 2 MB). Choose a subscription file.", "Файл слишком большой (больше 2 МБ). Выберите файл подписки."))
                        }
                        out.write(chunk, 0, read)
                    }
                    out.toByteArray()
                } ?: error("无法读取文件内容。")
                val content = ImportParser.decodeImportFileText(bytes)
                ImportParser.buildFilePreviewWithProviders(name, content)
            }.onSuccess {
                pendingImport = it
                navigateSecondary(AppScreen.ConfirmImport)
            }.onFailure {
                importError = it.message ?: "文件导入失败。"
            }
            importInFlight = false
        }
    }

    fun onBack() {
        if (screen == AppScreen.Launch || screen == AppScreen.Onboarding) return
        // Import is still a main "tab" internally but is opened from another page
        // (Nodes "+", or Home with no nodes), so go back there; previousMainTab
        // would be Import itself.
        if (screen == AppScreen.Import) {
            goToMain(importReturnTab)
        } else if (screenHistory.isNotEmpty()) {
            val previousScreen = screenHistory.last()
            screenHistory = screenHistory.dropLast(1)
            syncMainTabWithScreen(previousScreen)
            screen = previousScreen
        } else {
            goToMain(previousMainTab)
        }
        // Every branch above routes through goToMain (which clears the flag),
        // so set it last: this whole navigation slides back, not forward.
        isBackNavigation = true
    }

    fun rerunDiagnostics() {
        diagnosticRunId += 1
        diagnostics = DiagnosticsManager.pendingSteps()
        val runId = diagnosticRunId
        val diagnosticServer = servers.firstOrNull { it.id == (vpnSnapshot.activeServerId ?: selectedServerId) }
            ?: servers.firstOrNull { it.id == selectedServerId }
            ?: servers.firstOrNull()
        val ruleSourcesSnapshot = ruleSources.toList()
        scope.launch {
            val result = DiagnosticsManager.run(
                context = context,
                connectionStatus = connectionStatus,
                vpnSnapshot = vpnSnapshot,
                xraySnapshot = xraySnapshot,
                server = diagnosticServer,
                ruleSources = ruleSourcesSnapshot,
                settings = appSettings,
                // Diagnostics shows the config that actually runs (a3):
                // the active subscription's override included.
                overrideJson = diagnosticServer?.let { server ->
                    subscriptions.firstOrNull { it.id == server.groupId }?.configOverrideJson.orEmpty()
                }.orEmpty(),
            )
            if (runId == diagnosticRunId) {
                diagnostics = result
            }
        }
    }

    fun applyImport(preview: ImportPreview): ImportApplyResult {
        // Also while connecting: the service may already be building this node's tunnel.
        val connectedServerId = AppController.tunnelServerId()
        var applied: StateOps.ImportOutcome? = null
        // editNodes posts what the refresh cleared (dropped nodes) for the dialog;
        // outcome.reconnectServer below covers the reconnect.
        AppController.editNodes(reconnect = false, preferConnectedSelection = false) { state ->
            StateOps.applyImport(state, preview, connectedServerId, AppController.runningNodeIds()).also { applied = it }.state
        }
        val outcome = checkNotNull(applied)
        // The import dropped the connected node and left nothing usable
        // (the app's own disconnect: lockdown mode doesn't block it).
        outcome.disconnectMessage?.let { AppController.uiHost?.disconnect(internal = true) }
        return ImportApplyResult(
            selectedServerChanged = outcome.selectedServerChanged,
            message = outcome.message,
            reconnectServer = outcome.reconnectServer,
        )
    }

    /**
     * Batch subscription import (FlClash profiles.dart importFromUrl
     * de-dupe): the input's every non-blank line is an http(s) URL
     * (the caller checked). URLs that already have a subscription are
     * skipped, the rest are fetched and applied one by one, and the
     * outcome is summarized in one message. Single-URL imports, pasted
     * node links and Clash bodies never reach here — they keep the
     * existing confirm flow.
     */
    /** Batch subscription import: true when at least one subscription was imported. */
    suspend fun importBatchSubscriptions(urls: List<String>): Boolean {
        // T3-7: de-duplicate by the normalised URL — a trailing slash or a
        // differently-cased host is the same subscription, not a new one.
        // (The stored group id is still the raw URL's hash, so a variant
        // pasted singly can still land as a second group — see the log.)
        val distinct = urls.distinctBy { ImportParser.normalizeSubscriptionUrl(it) }
        val existingUrls = subscriptions.mapNotNull { it.sourceUrl?.let(ImportParser::normalizeSubscriptionUrl) }.toSet()
        val fresh = distinct.filter { ImportParser.normalizeSubscriptionUrl(it) !in existingUrls }
        val skipped = distinct.size - fresh.size
        if (fresh.isEmpty()) {
            importError = tr(
                "这 ${distinct.size} 个订阅链接都已存在，已跳过。",
                "These ${distinct.size} subscription links already exist and were skipped.",
                "Эти ссылки подписок (${distinct.size}) уже существуют и пропущены.",
            )
            return false
        }
        var imported = 0
        var reconnectServer: ServerNode? = null
        val failed = mutableListOf<String>()
        for (url in fresh) {
            runCatching { ImportParser.buildPreview(url) }
                .onSuccess { preview ->
                    val result = applyImport(preview)
                    imported++
                    result.reconnectServer?.let { reconnectServer = it }
                }
                .onFailure { failed += url }
        }
        if (imported == 0) {
            importError = tr(
                "这 ${fresh.size} 个订阅都导入失败，请检查链接是否有效。",
                "All ${fresh.size} subscriptions failed to import. Check the links and try again.",
                "Не удалось импортировать подписки (${fresh.size}). Проверьте ссылки и попробуйте снова.",
            )
            return false
        }
        subscriptionMessage = buildString {
            append(tr("已导入 $imported 个订阅", "Imported $imported subscriptions", "Импортировано подписок: $imported"))
            if (skipped > 0) append(tr("，跳过 $skipped 个已存在", ", skipped $skipped already present", ", пропущено уже существующих: $skipped"))
            if (failed.isNotEmpty()) append(tr("，${failed.size} 个失败", ", ${failed.size} failed", ", не удалось: ${failed.size}"))
            append("。")
        }
        // C5: only pull the user to the subscription list if they are
        // still in the import flow — a batch takes a while, and the user
        // may have backed out meanwhile; then the message above is
        // enough (it shows on the next visit to Subscriptions).
        if (screen == AppScreen.Import) {
            goToMain(MainTab.Subscriptions)
        }
        reconnectServer?.let { server ->
            reconnectVpnForSettingsChange(
                server = server,
                message = "订阅已更新，正在重新连接当前线路…",
            )
        }
        return true
    }

    /** A subscription refresh: null when it no longer applies (StateOps.applySubscriptionRefresh). */
    fun applySubscriptionRefresh(
        subscriptionId: String,
        sourceUrl: String?,
        preview: ImportPreview,
        fetchStartedAtMs: Long,
    ): ImportApplyResult? {
        var applied: StateOps.ImportOutcome? = null
        AppController.editNodes(reconnect = false, preferConnectedSelection = false) { state ->
            StateOps.applySubscriptionRefresh(
                state, subscriptionId, sourceUrl, preview, fetchStartedAtMs,
                AppController.tunnelServerId(), AppController.runningNodeIds(),
            )?.also { applied = it }?.state
        }
        val outcome = applied ?: return null
        outcome.disconnectMessage?.let { AppController.uiHost?.disconnect(internal = true) }
        return ImportApplyResult(
            selectedServerChanged = outcome.selectedServerChanged,
            message = outcome.message,
            reconnectServer = outcome.reconnectServer,
        )
    }

    fun openLocalNodeBuilder() {
        editingLocalNodeId = null
        localNodeCompatibilityWarning = null
        localNodeDraft = LocalNodeDraft()
        localNodeBuilderMessage = null
        navigateSecondary(AppScreen.LocalNodeBuilder)
    }

    fun openLocalNodeEditor(nodeId: String) {
        val server = servers.firstOrNull { it.id == nodeId } ?: return
        if (server.mihomoProxyJson.isNotBlank()) {
            runtimeMessage = tr("${server.protocol} 节点由旧版本保存，当前版本不支持编辑；如需修改，请删除后重新导入。", "${server.protocol} nodes were saved by an older build and can't be edited. To change one, delete it and import it again.", "Узлы ${server.protocol} сохранены старой версией и не редактируются. Чтобы изменить узел, удалите его и импортируйте снова.")
            return
        }
        runCatching {
            ManualNodeFactory.prefillFromServerNode(server)
        }.onSuccess { draft ->
            selectedServerId = nodeId
            editingLocalNodeId = nodeId
            localNodeCompatibilityWarning = if (ManualNodeFactory.requiresCompatibilityEditWarning(server)) {
                "旧版 Local 节点，建议谨慎编辑。"
            } else {
                null
            }
            localNodeDraft = draft
            localNodeBuilderMessage = null
            navigateSecondary(AppScreen.LocalNodeBuilder)
        }.onFailure { error ->
            runtimeMessage = error.message ?: "当前 Local 节点暂时无法编辑。"
        }
    }

    fun openNodeDetailForServer(nodeId: String?) {
        val server = servers.firstOrNull { it.id == nodeId } ?: return
        // P3-A: remember which list opened the detail, so the shared
        // element matches on the way back too (see nodeDetailSharedPrefix).
        nodeDetailSharedPrefix = when (screen) {
            AppScreen.Home -> "home"
            AppScreen.Servers -> "servers"
            else -> null
        }
        selectServerForUi(server.id)
        navigateSecondary(AppScreen.NodeDetail)
    }

    fun openPreProxyPicker(nodeId: String) {
        val server = servers.firstOrNull { it.id == nodeId } ?: return
        preProxyPickerOwnerNodeId = server.id
        nodeLinkPickerMode = NodeLinkPickerMode.PreProxy
        selectServerForUi(server.id)
        navigateSecondary(AppScreen.PreProxyNodePicker)
    }

    fun openFallbackNodePicker(nodeId: String) {
        val server = servers.firstOrNull { it.id == nodeId } ?: return
        if (!NodeLatencyTester.supportsHeartbeatFallback(server)) {
            selectServerForUi(server.id)
            runtimeMessage = NodeLatencyTester.heartbeatFallbackUnsupportedMessage(server)
            return
        }
        preProxyPickerOwnerNodeId = server.id
        nodeLinkPickerMode = NodeLinkPickerMode.Fallback
        selectServerForUi(server.id)
        navigateSecondary(AppScreen.PreProxyNodePicker)
    }

    /** [candidateId] can be linked to [owner]: any runnable node other than the owner. */
    fun isRunnableOtherNode(owner: ServerNode, candidateId: String): Boolean {
        return candidateId.trim().takeIf { it.isNotBlank() }?.let { normalizedId ->
            normalizedId != owner.id &&
                servers.any { candidate ->
                    candidate.id == normalizedId && ManualNodeFactory.isRunnable(candidate)
                }
        } == true
    }

    fun isValidLinkedNodeCandidate(owner: ServerNode, candidateId: String): Boolean {
        // The picker leaves out nodes that would close a loop or make the chain too long.
        return StateOps.isValidPreProxy(servers, owner, candidateId)
    }

    fun isValidFallbackNodeCandidate(owner: ServerNode, candidateId: String): Boolean {
        return ManualNodeFactory.isRunnable(owner) &&
            NodeLatencyTester.supportsHeartbeatFallback(owner) &&
            isRunnableOtherNode(owner, candidateId)
    }

    fun updateNodePreProxy(nodeId: String, preProxyNodeId: String) {
        val node = servers.firstOrNull { it.id == nodeId } ?: return
        // The picker only offers valid nodes; anything else clears the link.
        val target = preProxyNodeId.trim().takeIf { isValidLinkedNodeCandidate(node, it) }.orEmpty()
        var outcome: StateOps.LinkOutcome? = null
        AppController.edit { state -> StateOps.setPreProxy(state, nodeId, target).also { outcome = it }.state }
        val result = outcome ?: return
        if (!result.changed) return
        runtimeMessage = result.message
    }

    fun updateNodeFallback(nodeId: String, fallbackNodeId: String) {
        val node = servers.firstOrNull { it.id == nodeId } ?: return
        val target = fallbackNodeId.trim().takeIf { isValidFallbackNodeCandidate(node, it) }.orEmpty()
        var outcome: StateOps.LinkOutcome? = null
        AppController.edit { state -> StateOps.setFallback(state, nodeId, target).also { outcome = it }.state }
        val result = outcome ?: return
        (result.error ?: result.message)?.let { runtimeMessage = it }
    }

    fun fallbackNodeFor(server: ServerNode?): ServerNode? {
        val source = server ?: return null
        val fallbackId = source.fallbackNodeId.trim().takeIf { it.isNotBlank() } ?: return null
        if (!NodeLatencyTester.supportsHeartbeatFallback(source)) return null
        if (source.id == lastFallbackTargetServerId) return null
        return servers.firstOrNull { candidate ->
            candidate.id == fallbackId &&
                candidate.id != source.id &&
                ManualNodeFactory.isRunnable(candidate)
        }
    }

    fun triggerFallbackReconnect(
        source: ServerNode,
        fallback: ServerNode,
        reason: String,
        disconnectFirst: Boolean,
    ) {
        val message = tr("$reason，正在切换到备用节点 ${fallback.name}…", "$reason. Switching to fallback node ${fallback.name}…", "$reason. Переключение на резервный узел ${fallback.name}…")
        AppLogManager.append(
            context,
            "FALLBACK",
            "节点 ${source.name} 触发备用切换：${fallback.name}，原因：$reason",
        )
        lastFallbackTargetServerId = fallback.id
        selectedServerId = fallback.id
        scheduleBlockingReconnect(
            server = fallback,
            message = message,
            disconnectFirst = disconnectFirst,
        )
    }

    fun saveLocalNodeDraft() {
        runCatching {
            ManualNodeFactory.buildServerNode(localNodeDraft)
        }.onSuccess { node ->
            localNodeBuilderMessage = null
            val description = "手动编辑的 ${localNodeDraft.protocol.displayName} Local 节点"
            AppController.edit { StateOps.saveLocalNode(it, node, editingLocalNodeId, description) }
            editingLocalNodeId = null
            localNodeCompatibilityWarning = null
            // Back to wherever the builder was opened from: the manual-nodes
            // list (create) or the node detail (edit). It used to land on
            // the Nodes page, but Local no longer renders there.
            onBack()
        }.onFailure { error ->
            localNodeBuilderMessage = error.message ?: if (editingLocalNodeId != null) {
                "保存节点失败，请检查必填项。"
            } else {
                "新建节点失败，请检查必填项。"
            }
        }
    }

    fun removeServerNode(nodeId: String) {
        val wasLocal = servers.firstOrNull { it.id == nodeId }?.groupId == ImportParser.LOCAL_GROUP_ID
        // 生命周期批次 (2026-12-06): same收口 as group deletion when
        // the deleted node belongs to the in-flight run's pending set.
        val affectsRun = latencyRunController.isRunInFlight() &&
            nodeId in latencyRunController.inFlightPendingIds()
        AppController.removeNodes { StateOps.removeNode(it, nodeId) } ?: return
        if (affectsRun) {
            // stopGroupLatency()'s sequence, inlined: it is declared
            // further down and local functions cannot be called before
            // their declaration point.
            latencyRunController.markStopped(latencyRunController.currentRunId)
            latencyRunController.endRun(latencyRunController.currentRunId)
            latencyGroupJob?.cancel()
            latencyRunController.invalidate()
            latencyTestInFlight.remove(nodeId)
            latencyProvisionalIds.remove(nodeId)
            latencyRunProgress = null
        }
        if (screen == AppScreen.NodeDetail) {
            // A deleted manual node came from Settings → 手动节点, so go
            // back there — not to the Nodes page, where Local no longer
            // renders. Subscription nodes still land on the Nodes page.
            if (wasLocal) {
                goToMain(MainTab.Settings)
                navigateSecondary(AppScreen.ManualNodes)
            } else {
                goToMain(MainTab.Servers)
            }
        }
    }

    /**
     * Fetches a subscription again, from Subscriptions or a group's menu on the
     * node list. The result shows in Subscriptions' message area
     * (subscriptionMessage page state); there is no floating notice.
     */
    /**
     * Refreshes one subscription. [onResult] is the batch hook for
     * [refreshAllSubscriptions]: when set, the terminal outcome is
     * reported to the batch instead of (only) the message banner, so
     * "全部同步" can collect per-item failures and report them together
     * (FlClash profiles.dart _handleRefreshAll). Single refreshes pass
     * null and behave exactly as before.
     */
    fun refreshSubscription(subscriptionId: String, onResult: ((name: String, error: String?) -> Unit)? = null) {
        val fromSubscriptions = screen == AppScreen.Subscriptions
        fun report(message: String) {
            subscriptionMessage = message
            // A single refresh supersedes the last batch's failures, so
            // the "失败 N 项" banner never opens a stale list. Batch items
            // pass onResult and never clear it; the batch finalize owns it.
            if (onResult == null) refreshFailures = emptyList()
        }
            val index = subscriptions.indexOfFirst { it.id == subscriptionId }
            if (index < 0 || subscriptionRefreshInFlight[subscriptionId] == true) return
            val subscription = subscriptions[index]
            if (!subscription.autoUpdate || subscription.sourceUrl.isNullOrBlank()) {
                val message = if (subscription.sourceUrl.isNullOrBlank()) {
                    tr("${subscription.name} 来自文件导入，没有可刷新的订阅 URL，请重新导入文件。", "${subscription.name} was imported from a file and has no URL to refresh. Import the file again.", "${subscription.name} импортирована из файла, URL для обновления нет. Импортируйте файл снова.")
                } else {
                    tr("${subscription.name} 是快照，不参与刷新。可在“订阅管理”里点“恢复刷新”重新开启。", "${subscription.name} is a snapshot and isn't refreshed. Tap “Resume refresh” in Subscriptions to turn refreshing back on.", "${subscription.name} — снимок и не обновляется. Нажмите «Возобновить обновление» в подписках, чтобы включить обновление снова.")
                }
                report(message)
                onResult?.invoke(subscription.name, message)
                return
            }
            subscriptionRefreshInFlight[subscriptionId] = true
            val previousStatus = subscription.status
            AppController.edit { StateOps.setSubscriptionStatus(it, subscriptionId, "刷新中") }
            val sourceUrl = subscription.sourceUrl
            val fetchStartedAtMs = System.currentTimeMillis()
            scope.launch {
                runCatching {
                    ImportParser.buildPreview(sourceUrl)
                }.onSuccess { preview ->
                    val applyResult = applySubscriptionRefresh(subscriptionId, sourceUrl, preview, fetchStartedAtMs)
                    if (applyResult == null) {
                        // Deleted, re-pointed or refreshed again while downloading:
                        // nothing applied. Don't leave "刷新中" behind.
                        AppController.edit { StateOps.endDroppedSubscriptionRefresh(it, subscriptionId, previousStatus) }
                        val droppedMessage = tr(
                            "${subscription.name} 在刷新期间已修改、删除或已被更新的刷新覆盖，本次结果未保存。",
                            "${subscription.name} was changed, deleted or refreshed again while refreshing; this result wasn't saved.",
                            "${subscription.name} изменена, удалена или обновлена повторно во время обновления; результат не сохранён.",
                        )
                        report(droppedMessage)
                        onResult?.invoke(subscription.name, droppedMessage)
                        subscriptionRefreshInFlight.remove(subscriptionId)
                        return@launch
                    }
                    val successMessage = applyResult.message
                        ?: tr("${preview.group.name} 刷新完成，共同步 ${preview.nodes.count { !it.hiddenUnsupported }} 个节点。", "${preview.group.name} refreshed: ${preview.nodes.count { !it.hiddenUnsupported }} nodes synced.", "${preview.group.name}: обновлено, синхронизировано узлов: ${preview.nodes.count { !it.hiddenUnsupported }}.")
                    report(successMessage)
                    onResult?.invoke(subscription.name, null)
                    if (applyResult.selectedServerChanged) {
                        goToMain(MainTab.Servers)
                    }
                    applyResult.reconnectServer?.let { reconnectServer ->
                        reconnectVpnForSettingsChange(
                            server = reconnectServer,
                            message = "订阅已刷新，正在重新连接当前线路…",
                        )
                    }
                }.onFailure { error ->
                    // U-4: cancellation is not a fetch failure — rethrow
                    // it instead of recording a refresh failure for it.
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    AppController.edit {
                        StateOps.markSubscriptionRefreshFailed(it, subscriptionId, sourceUrl, fetchStartedAtMs)
                            ?: StateOps.endDroppedSubscriptionRefresh(it, subscriptionId, previousStatus)
                    }
                    val failureMessage = (error.message ?: tr("订阅刷新失败。", "Subscription refresh failed.", "Не удалось обновить подписку.")) +
                        tr(" 原有节点已保留。", " Your existing nodes were kept.", " Прежние узлы сохранены.")
                    report(failureMessage)
                    onResult?.invoke(subscription.name, failureMessage)
                }
                subscriptionRefreshInFlight.remove(subscriptionId)
            }

    }

    /**
     * W4 item 6 (subscriptions flat): the AppBar "sync all" action. Refreshes
     * every subscription that can be refreshed (auto-update on + a URL);
     * snapshots and file imports never participate. The per-item outcomes
     * are collected and reported together (FlClash profiles.dart
     * _handleRefreshAll): 0 failures = no prompt, 1 = its error banner,
     * many = "失败 N 项", tappable for the per-subscription details. Each
     * item still reports its own result into [subscriptionMessage] while
     * it runs; the batch finalize overwrites it at the end. Only the
     * newest batch may finalize (see [refreshAllBatchId]).
     */
    fun refreshAllSubscriptions() {
        val refreshable = subscriptions.filter {
            it.autoUpdate && !it.sourceUrl.isNullOrBlank() && subscriptionRefreshInFlight[it.id] != true
        }
        if (refreshable.isEmpty()) {
            subscriptionMessage = tr(
                "没有可同步的订阅：快照和文件导入的订阅不会参与同步。",
                "Nothing to sync: snapshots and file imports don't sync.",
                "Синхронизировать нечего: снимки и импорты из файлов не синхронизируются.",
            )
            return
        }
        refreshFailures = emptyList()
        val batchId = ++refreshAllBatchId
        val pendingIds = refreshable.map { it.id }.toMutableSet()
        val failures = mutableListOf<Pair<String, String>>()
        subscriptionMessage = tr(
            "正在同步 ${refreshable.size} 个订阅…",
            "Syncing ${refreshable.size} subscriptions…",
            "Синхронизация подписок: ${refreshable.size}…",
        )
        refreshable.forEach { subscription ->
            refreshSubscription(subscription.id) { name, error ->
                if (batchId != refreshAllBatchId) return@refreshSubscription
                if (error != null) failures += name to error
                pendingIds -= subscription.id
                if (pendingIds.isNotEmpty()) return@refreshSubscription
                // b7: the batch ran to completion — stamp "上次全部更新时间".
                lastRefreshAllAtMs = System.currentTimeMillis()
                when {
                    failures.isEmpty() -> subscriptionMessage = null
                    failures.size == 1 -> subscriptionMessage = failures.single().second
                    else -> {
                        refreshFailures = failures.toList()
                        subscriptionMessage = tr(
                            "更新失败 ${failures.size} 项，点击查看详情。",
                            "${failures.size} subscriptions failed to update. Tap for details.",
                            "Не удалось обновить подписок: ${failures.size}. Нажмите, чтобы увидеть подробности.",
                        )
                    }
                }
            }
        }
    }

    /**
     * W4 item 6: what uses a subscription, for the delete guard (FlClash
     * _handleDeleteProfile). Each line is one user-visible consequence of
     * deleting the group; empty when nothing references it.
     */
    fun subscriptionDeleteUsages(groupId: String): List<String> {
        val groupServers = servers.filter { it.groupId == groupId }
        if (groupServers.isEmpty()) return emptyList()
        val groupServerIds = groupServers.map { it.id }.toSet()
        val usages = mutableListOf<String>()
        servers.firstOrNull { it.id == selectedServerId }?.takeIf { it.id in groupServerIds }?.let { current ->
            usages += tr(
                "当前节点「${current.name}」属于这个订阅，删除后会自动切换到其他节点。",
                "The current node “${current.name}” is in this subscription; another node will be picked after deletion.",
                "Текущий узел «${current.name}» в этой подписке; после удаления будет выбран другой.",
            )
        }
        RuleSourceManager.nodeRuleTargets(ruleSources, servers)
            .filter { it.node.groupId == groupId }
            .map { RuleSourceManager.displayName(it.source) }
            .distinct()
            .forEach { name ->
                usages += tr(
                    "规则「$name」指定了这个订阅里的节点，删除后这些规则会默认走代理。",
                    "Rule “$name” pins nodes from this subscription; those rules will use the proxy by default after deletion.",
                    "Правило «$name» привязано к узлам этой подписки; после удаления они пойдут через прокси.",
                )
            }
        protectedApps.filter { it.enabled && it.serverId in groupServerIds }.map { it.name }.forEach { name ->
            usages += tr(
                "分应用代理里「$name」指定了这个订阅里的节点，删除后会改用当前节点。",
                "Per-app proxy sends “$name” through a node in this subscription; it will use the current node after deletion.",
                "В прокси по приложениям «$name» привязано к узлу этой подписки; после удаления будет использоваться текущий узел.",
            )
        }
        val streamingCount = appSettings.streamingSelections.count { it.serverId in groupServerIds }
        if (streamingCount > 0) {
            usages += tr(
                "流媒体分流里有 $streamingCount 项指定了这个订阅里的节点，删除后会改用当前节点。",
                "$streamingCount media-routing entries use nodes from this subscription; they will use the current node after deletion.",
                "В маршрутизации медиа $streamingCount записей используют узлы этой подписки; после удаления будет использоваться текущий узел.",
            )
        }
        return usages
    }

    fun removeSubscriptionGroup(groupId: String) {
        // 生命周期批次 (2026-12-06): captured BEFORE the delete —
        // whether this group feeds the in-flight run's pending set.
        val groupNodeIds = servers.filter { it.groupId == groupId }.map { it.id }.toSet()
        val affectsRun = latencyRunController.isRunInFlight() &&
            groupNodeIds.any { it in latencyRunController.inFlightPendingIds() }
        AppController.removeNodes { StateOps.removeSubscriptionGroup(it, groupId) } ?: return
        // 生命周期批次 (2026-12-06): deletion now收口s run state.
        // The progress frame is cleared in ALL cases (the first null
        // write of latencyRunProgress in the codebase — a frozen
        // frame for a group that no longer exists must never
        // survive); when the in-flight run's pending set is hit, the
        // run is also stopped and invalidated, so its finally cannot
        // resurrect a FINISHED frame over the empty state (the
        // 6/328 mechanism), and its claimed marks are mirrored out of
        // the page's in-flight set.
        if (affectsRun) {
            // stopGroupLatency()'s sequence, inlined: it is declared
            // further down and local functions cannot be called before
            // their declaration point.
            latencyRunController.markStopped(latencyRunController.currentRunId)
            latencyRunController.endRun(latencyRunController.currentRunId)
            latencyGroupJob?.cancel()
            latencyRunController.invalidate()
            groupNodeIds.forEach { id ->
                latencyTestInFlight.remove(id)
                latencyProvisionalIds.remove(id)
            }
        }
        latencyRunProgress = null
        // W4 item 6 (Hiddify: back Home only when the last subscription is
        // gone). Deleting one of several stays on the list; NodeDetail still
        // exits, because the node it showed is gone. Before, any delete from
        // the subscriptions screen kicked the user out.
        val noSubscriptionsLeft = AppController.current().serverGroups.none { it.type == ServerGroupType.Subscription }
        if (noSubscriptionsLeft || screen == AppScreen.NodeDetail) {
            goToMain(MainTab.Servers)
        }
    }

    fun replaceRuleSource(updated: RuleSourceItem) {
        AppController.edit { StateOps.upsertRuleSource(it, updated) }
        selectedRuleSourceId = updated.id
    }

    fun refreshRuleSource(sourceId: String, openDetailAfter: Boolean = false) {
        val source = ruleSources.firstOrNull { it.id == sourceId } ?: return
        if (ruleUpdateInFlight[sourceId] == true) return
        ruleUpdateInFlight[sourceId] = true
        replaceRuleSource(source.copy(status = RuleSourceStatus.Updating))
        if (openDetailAfter) {
            navigateSecondary(AppScreen.RuleSourceDetail)
        }
        scope.launch {
            // An edit saved while this refresh ran asked for its own refresh,
            // which the in-flight guard above turned away: run it afterwards.
            var refreshEditedVersion = false
            try {
                // Committed only if the source wasn't deleted, edited or refreshed
                // again meanwhile; its on/off switch stays as it is now.
                val commit = AppController.refreshRuleSourceAndCommit(source, expected = source)
                val result = commit.result
                if (commit.stored == null) {
                    val current = AppController.current().ruleSources.firstOrNull { it.id == sourceId }
                    refreshEditedVersion = current != null && current.status == RuleSourceStatus.Updating &&
                        RuleSourceManager.definitionKey(current) != RuleSourceManager.definitionKey(source)
                }
                ruleMessage = when {
                    refreshEditedVersion -> tr(
                        "${RuleSourceManager.displayName(source)} 在更新期间已修改，正在按新内容更新…",
                        "${RuleSourceManager.displayName(source)} was changed while updating; updating the new version…",
                        "${RuleSourceManager.displayName(source)} изменён во время обновления; обновляется новая версия…",
                    )
                    commit.stored == null -> tr(
                        "${RuleSourceManager.displayName(source)} 在更新期间已修改或删除，本次结果未保存。",
                        "${RuleSourceManager.displayName(source)} was changed or deleted while updating; this result wasn't saved.",
                        "${RuleSourceManager.displayName(source)} изменён или удалён во время обновления; результат не сохранён.",
                    )
                    result != null -> tr("${RuleSourceManager.displayName(result.source)} 已更新，转换 ${result.compiled.convertedRules} 条。", "${RuleSourceManager.displayName(result.source)} updated, ${result.compiled.convertedRules} rules converted.", "${RuleSourceManager.displayName(result.source)}: обновлено, преобразовано правил: ${result.compiled.convertedRules}.")
                    else -> commit.error?.message ?: "规则更新失败。"
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                // Saving the compiled list failed (disk full …): nothing was changed.
                AppLogManager.append(context, "RULES", "规则保存失败：${source.name}", error)
                ruleMessage = error.message ?: "规则更新失败。"
            } finally {
                ruleUpdateInFlight.remove(sourceId)
            }
            if (refreshEditedVersion) refreshRuleSource(sourceId)
        }
    }

    fun refreshGeoData() {
        if (geoDataUpdating) return
        geoDataUpdating = true
        geoDataSnapshot = geoDataSnapshot.copy(status = GeoDataStatus.Updating, lastError = null)
        scope.launch {
            runCatching {
                GeoDataManager.refresh(context)
            }.onSuccess { snapshot ->
                geoDataSnapshot = snapshot
                geoDataUpdatedNotice = true
            }.onFailure { error ->
                geoDataSnapshot = geoDataSnapshot.copy(
                    status = GeoDataStatus.Failed,
                    lastError = error.message ?: "Geo 数据更新失败。",
                )
                // The error shows in the Geo line itself (snapshot.lastError).
            }
            geoDataUpdating = false
        }
    }

    fun syncAllResources() {
        if (syncInFlight) return
        syncInFlight = true
        settingsMessage = "已开始后台同步订阅、规则和 Geo 资源。"
        scope.launch {
            try {
                val report = BackgroundSyncManager.syncAll(context, currentPersistedState())
                // Merged into the state as it is now (changes made during the
                // sync are kept). Reconnects (or disconnects) when the refresh
                // dropped the connected node or one the tunnel uses, and posts
                // what it cleared. A rule cache that can't be written (disk
                // full …) marks only that source as failed.
                AppController.editNodes(reconnect = true) { state ->
                    report.applyTo(state) { source, compiled -> RuleSourceManager.commitCompiled(context, source, compiled) }
                }
                geoDataSnapshot = report.geoDataSnapshot
                settingsMessage = report.summary
                ruleMessage = report.summary
                subscriptionMessage = report.summary
                if (appSettings.showUpdateNotifications) {
                    SyncNotifications.showSyncCompleted(context, report.summary)
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                settingsMessage = error.message ?: "后台同步失败。"
                AppLogManager.append(context, "SYNC", "手动同步失败", error)
            } finally {
                syncInFlight = false
            }
        }
    }

    fun applyUpdateCheckResult(
        info: com.mallocgfw.app.update.AppUpdateInfo,
        promptIfAvailable: Boolean,
        promptIfLatest: Boolean = false,
    ) {
        val currentCode = AppUpdateManager.currentVersionCode(context)
        val currentName = AppUpdateManager.currentVersionName(context)
        if (info.isNewerThan(currentCode, currentName)) {
            updateState = AppUpdateUiState(
                status = AppUpdateStatus.Available,
                info = info,
                message = tr("发现新版本 ${info.versionName}。", "New version ${info.versionName} available.", "Доступна новая версия ${info.versionName}."),
            )
            if (promptIfAvailable) {
                showUpdatePrompt = true
            }
        } else {
            updateState = AppUpdateUiState(
                status = AppUpdateStatus.Latest,
                info = info,
                message = "当前为最新版。",
            )
            if (promptIfLatest) {
                showLatestVersionDialog = true
            }
        }
    }

    fun checkForUpdates(
        promptIfAvailable: Boolean = false,
        promptIfLatest: Boolean = false,
    ) {
        if (updateState.status == AppUpdateStatus.Checking ||
            updateState.status == AppUpdateStatus.Downloading
        ) {
            return
        }
        updateState = updateState.copy(
            status = AppUpdateStatus.Checking,
            message = "正在检查 GitHub Release…",
            downloadedApkPath = null,
            downloadedBytes = 0L,
            totalBytes = 0L,
        )
        scope.launch {
            runCatching {
                AppUpdateManager.checkLatest()
            }.onSuccess { info ->
                applyUpdateCheckResult(info, promptIfAvailable, promptIfLatest)
            }.onFailure { error ->
                updateState = AppUpdateUiState(
                    status = AppUpdateStatus.Failed,
                    info = updateState.info,
                    message = error.message ?: "检查更新失败。",
                )
            }
        }
    }

    fun openUpdateScreen() {
        navigateSecondary(AppScreen.Update)
        if (updateState.status in setOf(
                AppUpdateStatus.Idle,
                AppUpdateStatus.Latest,
                AppUpdateStatus.Failed,
            )
        ) {
            checkForUpdates()
        }
    }

    fun downloadUpdateApk() {
        val info = updateState.info ?: return
        if (updateState.status == AppUpdateStatus.Downloading) return

        updateState = updateState.copy(
            status = AppUpdateStatus.Downloading,
            message = tr("正在从 GitHub 下载 ${info.apkName}…", "Downloading ${info.apkName} from GitHub…", "Загрузка ${info.apkName} с GitHub…"),
            downloadedApkPath = null,
            downloadedBytes = 0L,
            totalBytes = info.apkSizeBytes,
        )
        scope.launch {
            runCatching {
                AppUpdateManager.downloadApk(context, info) { downloadedBytes, totalBytes ->
                    if (updateState.status == AppUpdateStatus.Downloading) {
                        updateState = updateState.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes.takeIf { it > 0L } ?: info.apkSizeBytes,
                        )
                    }
                }
            }.onSuccess { file ->
                updateState = AppUpdateUiState(
                    status = AppUpdateStatus.Downloaded,
                    info = info,
                    message = "安装包下载完成，点击“安装”继续升级。",
                    downloadedApkPath = file.absolutePath,
                    downloadedBytes = file.length(),
                    totalBytes = file.length(),
                )
            }.onFailure { error ->
                updateState = AppUpdateUiState(
                    status = AppUpdateStatus.Available,
                    info = info,
                    message = error.message ?: "安装包下载失败，请稍后重试。",
                    totalBytes = info.apkSizeBytes,
                )
                AppLogManager.append(context, "UPDATE", "下载更新失败", error)
            }
        }
    }

    fun installDownloadedUpdate() {
        val file = AppUpdateManager.downloadedFile(updateState.downloadedApkPath)
        if (file == null) {
            updateState = updateState.copy(message = "安装包不存在，请重新下载。")
            return
        }
        val message = runCatching {
            AppUpdateManager.installDownloadedApk(context, file)
        }.getOrElse { error ->
            error.message ?: "无法打开系统安装器。"
        }
        if (!message.isNullOrBlank()) {
            updateState = updateState.copy(message = message)
        }
    }

    fun updateDelayTestSettings(
        url: String,
        timeoutSeconds: Int,
    ) {
        // a8: fail-closed like updateDnsSettings — StateOps.setDelayTest
        // returns null for a bad URL or timeout, and the old values stay.
        if (AppController.edit { StateOps.setDelayTest(it, url, timeoutSeconds) } == null) {
            settingsMessage = tr("请输入有效的 http(s) 测速地址。", "Enter a valid http(s) test URL.", "Введите корректный http(s)-адрес проверки.")
            return
        }
        settingsMessage = tr("延迟测速已更新。", "Latency test settings updated.", "Настройки проверки задержки обновлены.")
    }

    fun updateDnsSettings(
        dnsMode: AppDnsMode,
        customDnsValue: String,
    ) {
        val normalizedCustomValue = com.mallocgfw.app.model.DnsInput.normalize(customDnsValue)
        if (AppController.edit { StateOps.setDns(it, dnsMode, normalizedCustomValue) } == null) {
            settingsMessage = "请输入自定义 DNS 地址。"
            return
        }
        settingsMessage = when (dnsMode) {
            AppDnsMode.System -> "DNS 已切换为系统解析。"
            AppDnsMode.Remote -> "DNS 已切换为远端 DoH（Cloudflare）。"
            AppDnsMode.Custom -> tr("DNS 已更新为 $normalizedCustomValue。", "DNS set to $normalizedCustomValue.", "DNS изменён на $normalizedCustomValue.")
        }
        // Like MTU: the tunnel picks up DNS only when it starts.
        val activeServer = resolveServerForSettingsReconnect()
        if (connectionStatus == ConnectionStatus.Connected && activeServer != null) {
            reconnectVpnForSettingsChange(
                server = activeServer,
                message = tr("DNS 已更新，正在重连 VPN…", "DNS updated. Reconnecting VPN…", "DNS обновлён. Переподключение VPN…"),
            )
        } else {
            // D8: no running tunnel to reconnect (or no server left to
            // reconnect to) — say the change waits for the next connect
            // instead of leaving "已切换" to imply it applied.
            settingsMessage = (settingsMessage ?: "") + tr("下次连接时生效。", "Takes effect on the next connection.", "Вступит в силу при следующем подключении.")
        }
    }

    /** Hand-written full Xray config (a4). Returns the refusal reason, or
     * null when the save landed. Enabling requires valid text; saving text
     * while enabled requires the new text to be valid too, so the enabled
     * config is never replaced by an invalid one. A change that affects the
     * running tunnel reconnects it, like a DNS change. D8: the outcome
     * also says whether a reconnect actually started, so the screen's
     * "正在重连 VPN…" copy is decided by the real reconnect, not by
     * `connected && affectsTunnel` alone (the resolve can return null
     * when no server is left at all). */
    fun updateCustomConfig(text: String, enabled: Boolean): CustomConfigSaveOutcome {
        if (enabled) {
            when (val check = CustomConfig.validate(text)) {
                is CustomConfig.Check.Invalid -> return CustomConfigSaveOutcome(error = check.reason, reconnected = false)
                is CustomConfig.Check.Valid -> Unit
            }
        }
        val wasEnabled = appSettings.customConfigEnabled
        val wasText = appSettings.customConfigText
        AppController.edit { StateOps.setCustomConfig(it, enabled, text) }
        settingsMessage = if (enabled) {
            tr("自定义配置已保存，核心将使用手写配置。", "Custom config saved. The core will use your hand-written config.", "Пользовательская конфигурация сохранена. Ядро будет использовать вашу конфигурацию.")
        } else {
            tr("自定义配置已关闭，将使用生成配置。", "Custom config turned off. The generated config will be used.", "Пользовательская конфигурация отключена. Будет использоваться сгенерированная.")
        }
        if (connectionStatus == ConnectionStatus.Connected && (enabled != wasEnabled || (enabled && text != wasText))) {
            val server = resolveServerForSettingsReconnect()
            if (server != null) {
                reconnectVpnForSettingsChange(
                    server = server,
                    message = tr("自定义配置已更新，正在重连 VPN…", "Custom config updated. Reconnecting VPN…", "Пользовательская конфигурация обновлена. Переподключение VPN…"),
                )
                return CustomConfigSaveOutcome(error = null, reconnected = true)
            }
            // D8: connected, but nothing left to reconnect to — the
            // change waits for the next connect.
            settingsMessage = (settingsMessage ?: "") + tr("下次连接时生效。", "Takes effect on the next connection.", "Вступит в силу при следующем подключении.")
        }
        return CustomConfigSaveOutcome(error = null, reconnected = false)
    }

    /** "恢复生成配置" (a4): disables custom mode at once — it always works,
     * because the generated config is always available. The hand-written
     * text is kept, so it can be fixed and re-enabled later. Returns true
     * when a reconnect actually started (D8: the screen's "正在重连 VPN…"
     * copy is decided by this, not by `connected && wasEnabled` alone). */
    fun restoreGeneratedConfig(): Boolean {
        val wasEnabled = appSettings.customConfigEnabled
        if (!wasEnabled && appSettings.customConfigText.isBlank()) return false
        AppController.edit { StateOps.setCustomConfig(it, false, appSettings.customConfigText) }
        settingsMessage = tr("已恢复生成配置。", "Generated config restored.", "Сгенерированная конфигурация восстановлена.")
        if (connectionStatus == ConnectionStatus.Connected && wasEnabled) {
            val server = resolveServerForSettingsReconnect()
            if (server != null) {
                reconnectVpnForSettingsChange(
                    server = server,
                    message = tr("已恢复生成配置，正在重连 VPN…", "Generated config restored. Reconnecting VPN…", "Сгенерированная конфигурация восстановлена. Переподключение VPN…"),
                )
                return true
            }
            // D8: connected, but nothing left to reconnect to.
            settingsMessage = (settingsMessage ?: "") + tr("下次连接时生效。", "Takes effect on the next connection.", "Вступит в силу при следующем подключении.")
        }
        return false
    }

    fun openLogViewer() {
        logViewerText = AppLogManager.readRecentLogs(context)
        navigateSecondary(AppScreen.LogViewer)
    }

    fun openRequestLog() {
        navigateSecondary(AppScreen.RequestLog)
    }

    /**
     * b4: the About hero's five taps land here. Enabling is one-way from
     * the gesture — switching off lives on the Developer screen, where
     * the user can see what the mode does.
     */
    fun enableDeveloperMode() {
        if (appSettings.developerMode) return
        AppController.edit { StateOps.setDeveloperMode(it, true) }
        runtimeMessage = tr(
            "开发者模式已启用：高级设置里出现开发者入口。",
            "Developer mode on: a developer entry appears in Advanced settings.",
            "Режим разработчика включён: в «Дополнительно» появилась запись для разработчиков.",
        )
    }

    /**
     * b4: the Developer screen's log-level selector — the single owner of
     * the level since the settings subtraction (#14) removed the Request
     * Log screen's "记录请求" switch. The level is baked into the Xray
     * config at core start, so a connected VPN reconnects once for the
     * change to take effect.
     */
    fun updateLogLevel(level: AppLogLevel) {
        if (appSettings.logLevel == level) return
        AppController.edit { StateOps.setLogLevel(it, level) }
        if (connectionStatus == ConnectionStatus.Connected || VpnServiceController.isRunning()) {
            val server = resolveServerForSettingsReconnect()
            if (server != null) {
                reconnectVpnForSettingsChange(
                    server,
                    tr(
                        "日志级别已更改，正在重连 VPN…",
                        "Log level changed. Reconnecting VPN…",
                        "Уровень журнала изменён. Переподключение VPN…",
                    ),
                )
            } else {
                // D8: connected, but nothing left to reconnect to — the
                // old `?.let` silently did nothing here.
                runtimeMessage = tr(
                    "日志级别已更改，下次连接时生效。",
                    "Log level changed. Takes effect on the next connection.",
                    "Уровень журнала изменён. Вступит в силу при следующем подключении.",
                )
            }
        } else {
            runtimeMessage = tr(
                "日志级别已更改，下次连接时生效。",
                "Log level changed. Takes effect on the next connection.",
                "Уровень журнала изменён. Вступит в силу при следующем подключении.",
            )
        }
    }

    fun importScannedCode(rawValue: String) {
        val scanned = rawValue.trim()
        importInput = ""
        if (scanned.isBlank()) {
            // T3-2: report the failure to the scan page too, so the camera
            // unlocks and the user can retry (the lock was already set by
            // the time onDetected fired).
            runtimeMessage = "二维码里没有可导入的链接。"
            qrScanFailureMessage = "二维码里没有可导入的链接。"
            qrScanFailureNonce++
            return
        }
        scope.launch {
            runCatching {
                ImportParser.buildPreview(scanned)
            }.onSuccess { preview ->
                pendingImport = preview
                navigateSecondary(AppScreen.ConfirmImport)
            }.onFailure { error ->
                val message = error.message ?: "二维码内容无法识别为订阅或节点链接。"
                runtimeMessage = message
                // T3-2: the scan page must learn the failure, or the camera
                // stays locked with no retry and no visible reason.
                qrScanFailureMessage = message
                qrScanFailureNonce++
                AppLogManager.append(context, "SCAN", "二维码导入失败", error)
            }
        }
    }

    /** A "one-tap import" link from a subscription page: parsed, then shown for confirmation. */
    fun importFromLink(link: ImportLinks.Request) {
        appSettings = appSettings.copy(onboardingCompleted = true)
        goToMain(MainTab.Import)
        importInput = link.url
        scope.launch {
            importInFlight = true
            importError = null
            pendingImport = null
            runCatching { ImportParser.withDisplayName(ImportParser.buildPreview(link.url), link.name) }
                .onSuccess {
                    pendingImport = it
                    importInput = ""
                    navigateSecondary(AppScreen.ConfirmImport)
                }
                // The link stays in the box so it can be checked or tried again.
                .onFailure { importError = it.message ?: tr("导入失败，请检查链接格式。", "Import failed. Check the link format.", "Импорт не удался. Проверьте формат ссылки.") }
            importInFlight = false
        }
    }

    fun scanSubscriptionQr() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            navigateSecondary(AppScreen.QrScanner)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    /** After saving a custom rule: the custom rules list, with Rules underneath (Settings → 路由). */
    fun showCustomRulesAfterSave() {
        goToMain(MainTab.Settings)
        navigateSecondary(AppScreen.Rules)
        navigateSecondary(AppScreen.CustomRules)
    }

    fun addRuleSource(name: String, url: String, type: RuleSourceType, policy: RuleTargetPolicy = RuleTargetPolicy.Proxy) {
        val draft = RuleSourceManager.createDraft(name = name, url = url, requestedType = type, policy = policy)
        replaceRuleSource(draft.copy(status = RuleSourceStatus.Updating))
        showCustomRulesAfterSave()
        refreshRuleSource(draft.id)
    }

    fun addTextRuleSource(name: String, text: String, type: RuleSourceType) {
        val draft = RuleSourceManager.createTextDraft(name = name, text = text, requestedType = type)
        replaceRuleSource(draft.copy(status = RuleSourceStatus.Updating))
        showCustomRulesAfterSave()
        refreshRuleSource(draft.id)
    }

    fun saveRuleSourceEdits(
        editingSourceId: String?,
        name: String,
        content: String,
        type: RuleSourceType,
        sourceKind: RuleSourceKind,
        policy: RuleTargetPolicy = RuleTargetPolicy.Proxy,
    ) {
        if (editingSourceId == RuleSourceManager.TOP_RULE_ID && ruleSources.none { it.id == editingSourceId }) {
            val draft = RuleSourceManager.createTopRuleDraft(content, type)
            replaceRuleSource(draft.copy(status = RuleSourceStatus.Updating))
            goToMain(MainTab.Settings)
            navigateSecondary(AppScreen.Rules)
            refreshRuleSource(draft.id)
            return
        }
        if (editingSourceId.isNullOrBlank() || ruleSources.none { it.id == editingSourceId }) {
            if (sourceKind == RuleSourceKind.LocalText) {
                addTextRuleSource(name, content, type)
            } else {
                addRuleSource(name, content, type, policy)
            }
            return
        }
        val index = ruleSources.indexOfFirst { it.id == editingSourceId }
        val current = ruleSources[index]
        val updated = current.copy(
            name = name.ifBlank { current.name },
            url = if (sourceKind == RuleSourceKind.LocalText) current.url.ifBlank { "local://manual-rule" } else content.trim(),
            content = if (sourceKind == RuleSourceKind.LocalText) content else "",
            type = type,
            sourceKind = sourceKind,
            policy = if (sourceKind == RuleSourceKind.RemoteUrl) policy else current.policy,
            status = RuleSourceStatus.Updating,
            lastError = null,
        )
        replaceRuleSource(updated)
        if (RuleSourceManager.isTopRule(updated) || updated.systemDefault) {
            goToMain(MainTab.Settings)
            navigateSecondary(AppScreen.Rules)
        } else showCustomRulesAfterSave()
        refreshRuleSource(updated.id)
    }

    fun toggleRuleSourceEnabled(sourceId: String) {
        val current = ruleSources.firstOrNull { it.id == sourceId } ?: return
        val enabled = !current.enabled
        // The top-priority list's stored name is Chinese; say it in the UI language.
        val name = if (RuleSourceManager.isTopRule(current)) {
            tr("最高优先级规则", "Top-priority rules", "Правила высшего приоритета")
        } else {
            current.name
        }
        AppController.edit { StateOps.setRuleSourceEnabled(it, sourceId, enabled) }
        // A built-in or added source that was never downloaded has no rules yet.
        if (
            enabled && current.status != RuleSourceStatus.Ready && current.sourceKind == RuleSourceKind.RemoteUrl &&
            !RuleSourceManager.usesGeoData(current, appSettings.geoRoutingRegion)
        ) {
            refreshRuleSource(sourceId)
        }
        ruleMessage = if (enabled) {
            tr("$name 已启用。重新开关代理后生效。", "$name enabled. Takes effect after turning the proxy off and on.", "$name: включено. Вступит в силу после перезапуска прокси.")
        } else {
            tr("$name 已停用。重新开关代理后生效。", "$name disabled. Takes effect after turning the proxy off and on.", "$name: отключено. Вступит в силу после перезапуска прокси.")
        }
    }

    fun deleteRuleSource(sourceId: String) {
        val source = ruleSources.firstOrNull { it.id == sourceId } ?: return
        RuleSourceManager.deleteSource(context, source)
        AppController.edit { StateOps.removeRuleSource(it, sourceId) }
        if (selectedRuleSourceId == sourceId && !source.systemDefault) {
            selectedRuleSourceId = ruleSources.firstOrNull()?.id.orEmpty()
        }
        // T3-5: resetting a built-in source deletes its compiled rules; if
        // the factory default has it enabled, re-fetch them now instead of
        // leaving an enabled source with an empty list until next launch.
        // (ruleSources is a live delegate, so it already sees the reset.)
        if (source.systemDefault) {
            val factory = RuleSourceManager.defaultSources.firstOrNull { it.id == sourceId }
            if (factory?.enabled == true && factory.sourceKind == RuleSourceKind.RemoteUrl &&
                !RuleSourceManager.usesGeoData(factory, appSettings.geoRoutingRegion)
            ) {
                refreshRuleSource(sourceId)
            }
        }
        ruleMessage = tr("${RuleSourceManager.displayName(source)} 已移除。", "${RuleSourceManager.displayName(source)} removed.", "${RuleSourceManager.displayName(source)}: удалено.")
    }

    fun toggleCore(server: ServerNode?, navigateHomeAfterStart: Boolean = false) {
        when (connectionStatus) {
            ConnectionStatus.Disconnected -> {
                manualDisconnectRequested = false
                requestVpnConnection(server, navigateHomeAfterStart)
            }

            ConnectionStatus.Connected -> {
                if (VpnServiceController.manualDisconnectBlocked()) {
                    // Page state only: the reason stays in runtimeMessage.
                    val message = VpnServiceController.lockdownDisconnectMessage()
                    runtimeMessage = message
                    return
                }
                scope.launch {
                    manualDisconnectRequested = true
                    // C3: a manual disconnect cancels any queued reconnect,
                    // like UiHost.disconnect does — otherwise the pending
                    // id fires the moment the status lands on Disconnected
                    // and the VPN comes back right after the user turned
                    // it off.
                    pendingReconnectServerId = null
                    pendingReconnectMessage = null
                    pendingReconnectAutomatic = false
                    pendingReconnectSettingsChange = false
                    lastRequestedConnectionServerId = null
                    lastFallbackTargetServerId = null
                    appSettings = appSettings.copy(resumeConnectionOnLaunch = false)
                    disconnectInFlight = true
                    connectionStatus = ConnectionStatus.Disconnecting
                    runtimeMessage = "正在断开 VPN…"
                    VpnServiceController.disconnect(context)
                }
            }

            ConnectionStatus.Connecting,
            ConnectionStatus.Disconnecting -> Unit
        }
    }

    fun connectOrSwitchServer(server: ServerNode?, navigateHomeAfterStart: Boolean = false, automatic: Boolean = false) {
        if (server == null) {
            runtimeMessage = "请先导入并选择一个节点。"
            goToMain(MainTab.Import)
            return
        }
        if (connectionStatus != ConnectionStatus.Connected || !VpnServiceController.isRunning()) {
            manualDisconnectRequested = false
            requestVpnConnection(server, navigateHomeAfterStart, automatic = automatic)
            return
        }
        val activeServerId = vpnSnapshot.activeServerId
        if (activeServerId == server.id) {
            runtimeMessage = tr("${server.name} 已经是当前线路。", "${server.name} is already the current node.", "${server.name} уже выбран.")
            if (navigateHomeAfterStart) {
                goToMain(MainTab.Home)
            }
            return
        }
        selectedServerId = server.id
        if (navigateHomeAfterStart) {
            goToMain(MainTab.Home)
        }
        reconnectVpnForSettingsChange(
            server = server,
            message = tr("正在切换到 ${server.name}，将重新连接 VPN 以应用新线路…", "Switching to ${server.name}; reconnecting VPN to apply the new node…", "Переключение на ${server.name}: VPN переподключится для применения нового узла…"),
            // Manual tap on another node while connected: never guarded.
            automatic = false,
        )
    }

    /** Whether [nodeId] can start a download test now; marks it as testing when it can. */
    fun beginDownloadTest(nodeId: String): Boolean {
        val server = servers.firstOrNull { it.id == nodeId } ?: return false
        if (downloadTestInFlight[nodeId] == true) {
            runtimeMessage = tr("节点 ${server.name} 正在测下载速度，请稍候。", "Node ${server.name} is being download-tested. Please wait.", "Узел ${server.name} проверяется на загрузку, подождите.")
            return false
        }
        // B6: the mirror of beginLatencyTest. A group run owns the same
        // flag for every node it steps through (and clears it in its
        // finally) — a single test started under it would have its flag
        // cleared early by the group run, leaving the detail button live
        // while the test still runs and allowing a second test on top.
        // T2-1: the same check now also covers a latency run (group or
        // single) — both hold the shared probe lock. See speedTestBlocker.
        when (speedTestBlocker(SpeedTestKind.SingleDownload, latencyTestInFlight.isNotEmpty(), downloadTestInFlight.isNotEmpty(), downloadGroupJob?.isActive == true)) {
            SpeedTestBlocker.Latency -> {
                runtimeMessage = tr("正在测延迟，请等它完成后再测下载。", "A latency test is running; wait for it to finish before testing downloads.", "Идёт проверка задержки; дождитесь её завершения, затем проверяйте загрузку.")
                return false
            }
            SpeedTestBlocker.GroupDownload -> {
                runtimeMessage = tr("分组下载测速进行中，请等它完成或先停止。", "A group download test is running; wait for it to finish or stop it first.", "Идёт групповая проверка загрузки; дождитесь её завершения или остановите её.")
                return false
            }
            else -> {}
        }
        if (!NodeSpeedTester.supports(context, server)) {
            runtimeMessage = NodeSpeedTester.unsupportedMessage()
            return false
        }
        downloadTestInFlight[nodeId] = true
        return true
    }

    fun testNodeDownload(nodeId: String) {
        val server = servers.firstOrNull { it.id == nodeId } ?: return
        if (!beginDownloadTest(nodeId)) return
        runtimeMessage = tr("正在测 ${server.name} 的下载速度…", "Testing the download speed of ${server.name}…", "Проверка загрузки ${server.name}…")
        // B-F2: the launch is registered (singleDownloadJobs) so this
        // one test — and only this one — can be stopped.
        singleDownloadJobs[nodeId] = scope.launch {
            val startedAtMs = System.currentTimeMillis()
            val result = runCatching { NodeSpeedTester.measure(context, server, appSettings) }
            if (result.exceptionOrNull() is kotlinx.coroutines.CancellationException) {
                downloadTestInFlight.remove(nodeId)
                singleDownloadJobs.remove(nodeId)
                return@launch
            }
            AppController.edit { StateOps.setNodeDownload(it, nodeId, result.getOrNull(), startedAtMs = startedAtMs) }
            result.onSuccess { speed ->
                AppLogManager.append(context, "SPEED", "下载测速：${server.name} -> ${formatRate(speed)}")
                runtimeMessage = tr("${server.name} 下载速度 ${formatRate(speed)}", "${server.name}: ${formatRate(speed)}", "${server.name}: ${formatRate(speed)}")
            }.onFailure { error ->
                AppLogManager.append(context, "SPEED", "下载测速失败：${server.name}", error)
                runtimeMessage = error.message ?: tr("下载测速失败。", "Download test failed.", "Проверка загрузки не удалась.")
            }
            downloadTestInFlight.remove(nodeId)
            singleDownloadJobs.remove(nodeId)
        }
    }

    /** B-F2: stops only this node's single download test, via its own Job handle. */
    fun stopNodeDownload(nodeId: String) {
        singleDownloadJobs[nodeId]?.cancel()
    }

    /** B-F2: stops only this node's single latency test, via its own Job handle. */
    fun stopSingleLatency(nodeId: String) {
        singleLatencyJobs[nodeId]?.cancel()
    }

    fun testGroupDownload(groupId: String, nodeIds: List<String>) {
        // B3: mirror of the latency guard above — a latency batch holds
        // the same probe lock, and downloads queue behind it (up to 10 s
        // + 8 s header each), so refuse instead of silently timing out.
        // There is no stop for a latency batch, so the message only asks
        // to wait.
        // T2-1: the same check now also covers a single download test —
        // it owns its node's in-flight flag, and this run's finally clears
        // the flag for every supported node, so a group run started under
        // a single test would clear the single test's flag early (and the
        // two would contend on the probe lock). See speedTestBlocker.
        when (speedTestBlocker(SpeedTestKind.GroupDownload, latencyTestInFlight.isNotEmpty(), downloadTestInFlight.isNotEmpty(), downloadGroupJob?.isActive == true)) {
            SpeedTestBlocker.Latency -> {
                runtimeMessage = tr("正在测延迟，请等它完成后再测下载。", "A latency test is running; wait for it to finish before testing downloads.", "Идёт проверка задержки; дождитесь её завершения, затем проверяйте загрузку.")
                return
            }
            SpeedTestBlocker.SingleDownload -> {
                runtimeMessage = tr("正在测单个节点的下载速度，请等它完成后再测分组。", "A single-node download test is running; wait for it to finish before testing a group.", "Идёт проверка загрузки одного узла; дождитесь её завершения, затем проверяйте группу.")
                return
            }
            SpeedTestBlocker.GroupDownload -> {
                runtimeMessage = tr("已经有分组在测速，请等它完成或先停止。", "Another group is being tested; wait or stop it first.", "Уже идёт проверка другой группы; дождитесь или остановите её.")
                return
            }
            else -> {}
        }
        val targets = nodeIds.mapNotNull { id -> servers.firstOrNull { it.id == id } }
        // 问题四 (2026-12-06): a manual download run tests every requested
        // node too — the S8 15-minute download-freshness partition is
        // gone, exactly like the latency path. Which nodes are requested
        // is still the call site's scope selection (fastest N / all);
        // only the freshness skip is removed. Unsupported nodes are
        // still filtered below and reported in the summary.
        val supported = targets.filter { NodeSpeedTester.supports(context, it) }
        if (supported.isEmpty()) {
            runtimeMessage = NodeSpeedTester.unsupportedMessage()
            return
        }
        downloadGroupId = groupId
        // B-F2: a lease-holder keeps the arbiter slot for the whole
        // group run (the per-node measures nest under owner UI), so no
        // other component's run can interleave between nodes.
        val downloadLeaseHolder = scope.launch {
            SpeedTestArbiter.withSlot(SpeedTestOwner.UI, ArbiterKind.DOWNLOAD) {
                kotlinx.coroutines.suspendCancellableCoroutine<Unit> { }
            }
        }
        downloadGroupJob = scope.launch {
            var fastest: Pair<ServerNode, Long>? = null
            var tested = 0
            // B10: like the latency summary, failures count as tested
            // but are called out separately — a run where half the nodes
            // failed must not read as "done: N nodes".
            var failed = 0
            try {
                supported.forEachIndexed { index, node ->
                    downloadGroupProgress = "${index + 1}/${supported.size}"
                    downloadTestInFlight[node.id] = true
                    val nodeStartedAtMs = System.currentTimeMillis()
                    val result = runCatching { NodeSpeedTester.measure(context, node, appSettings) }
                    result.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
                    AppController.edit { StateOps.setNodeDownload(it, node.id, result.getOrNull(), startedAtMs = nodeStartedAtMs) }
                    result.getOrNull()?.let { speed -> if (speed > (fastest?.second ?: 0L)) fastest = node to speed }
                    if (result.getOrNull() == null) failed++
                    tested++
                    downloadTestInFlight.remove(node.id)
                    // Sections derive from live state: nothing to refresh
                    // here (the download write itself drives recomposition).
                }
                // `skipped` counts the unsupported ones among the
                // targets, so a run that tested nothing can never hide
                // behind "下载测速完成：0 个".
                val skipped = targets.size - supported.size
                val best = fastest
                val message = buildString {
                    append(
                        if (failed > 0) {
                            tr("下载测速完成：$tested 个，$failed 个失败。", "Download test done: $tested nodes, $failed failed.", "Проверка загрузки завершена: $tested, неудач — $failed.")
                        } else {
                            tr("下载测速完成：$tested 个", "Download test done: $tested nodes", "Проверка завершена: $tested")
                        },
                    )
                    if (best != null) append(tr("，最快 ${best.first.name}（${formatRate(best.second)}）", "; fastest ${best.first.name} (${formatRate(best.second)})", "; быстрее всех ${best.first.name} (${formatRate(best.second)})"))
                    if (skipped > 0) append(tr("，跳过 $skipped 个不支持的节点", "; $skipped unsupported skipped", "; пропущено неподдерживаемых: $skipped"))
                }
                runtimeMessage = message
            } catch (e: kotlinx.coroutines.CancellationException) {
                // B2: stopping is a user action, not a failure — say how
                // far it got. The finally below still clears the run
                // state (progress, job, in-flight ids).
                val message = if (failed > 0) {
                    tr("下载测速已停止：已测 $tested 个，$failed 个失败。", "Download test stopped: $tested nodes tested, $failed failed.", "Проверка загрузки остановлена: проверено $tested, неудач — $failed.")
                } else {
                    tr("下载测速已停止：已测 $tested 个。", "Download test stopped: $tested nodes tested.", "Проверка загрузки остановлена: проверено $tested.")
                }
                runtimeMessage = message
                throw e
            } finally {
                downloadLeaseHolder.cancel()
                supported.forEach { downloadTestInFlight.remove(it.id) }
                downloadGroupId = null
                downloadGroupProgress = null
                downloadGroupJob = null
            }
        }
    }

    fun stopGroupDownload() {
        downloadGroupJob?.cancel()
    }

    /** B-F2: stops the group latency run via its own Job handle (it had no stop entry before). */
    fun stopGroupLatency() {
        // 线4 fix: remember WHICH run was stopped — its frozen frame is
        // the stopped state and it must not fire auto-connect/failover.
        latencyRunController.markStopped(latencyRunController.currentRunId)
        // 生命周期批次 (2026-12-06): free the start slot here too —
        // the run body's finally also calls endRun, but a Job cancelled
        // before its body ever ran has no finally to do it.
        latencyRunController.endRun(latencyRunController.currentRunId)
        latencyGroupJob?.cancel()
    }

    fun updateAutoSelect(next: com.mallocgfw.app.model.AutoSelectSettings) {
        AppController.edit { StateOps.setAutoSelect(it, next) }
    }

    fun toggleAutoSelect() {
        val current = appSettings.autoSelect
        if (current.enabled) {
            updateAutoSelect(current.copy(enabled = false))
            runtimeMessage = tr("已关闭自动选择节点", "Auto-select is off", "Автовыбор выключен")
            return
        }
        val inUse = servers.firstOrNull { it.id == (vpnSnapshot.activeServerId ?: selectedServerId) }
        // "Stay in the current country" locks onto the node in use now.
        val reset = if (current.regionMode == com.mallocgfw.app.model.AutoRegionMode.KeepCurrent) current.copy(lockedRegion = "") else current
        // Turning it back on starts fresh: any manual pause is cleared.
        updateAutoSelect(AutoSelectRunner.withLockedRegion(reset.copy(enabled = true, manualPaused = false), inUse))
        val connected = connectionStatus == ConnectionStatus.Connected
        runtimeMessage =
            if (connected) tr("已开启自动选择节点，正在检测…", "Auto-select is on; checking…", "Автовыбор включён; проверка…")
            else tr("已开启自动选择节点，连接 VPN 后开始工作", "Auto-select is on; it works once the VPN is connected", "Автовыбор включён; заработает после подключения VPN")
    }

    fun autoSelectCheckNow() {
        if (connectionStatus == ConnectionStatus.Connected && VpnServiceController.isRunning()) {
            AutoSelectRunner.requestCheck()
            return
        }
        // Not connected: check and pick, so the next connection starts on it.
        scope.launch {
            val decision = runCatching {
                AutoSelectRunner.evaluate(context, selectedServerId, initial = true, lastSwitchAtMs = 0L)
            }.getOrNull()
            if (decision is com.mallocgfw.app.model.AutoSelectEngine.Decision.Switch) {
                val now = System.currentTimeMillis()
                val message = tr(
                    "${decision.reason}，已改用 ${decision.target.name}。",
                    "${decision.reason}; switched to ${decision.target.name}.",
                    "${decision.reason}; переход на ${decision.target.name}.",
                )
                // A1: mirror the connected path (switchForAutoSelect) — a
                // failover switch clears the manual pause (the node the user
                // picked by hand is gone), and the switch is recorded and
                // notified per settings, so the "paused" state can't outlive
                // a failover that already moved the selection. A "better"
                // switch leaves the pause alone, same as the service path.
                AppController.edit { state ->
                    state.copy(
                        selectedServerId = decision.target.id,
                        settings = state.settings.copy(
                            autoSelect = com.mallocgfw.app.model.AutoSelectEngine.settingsAfterSwitch(
                                state.settings.autoSelect, decision.failover,
                            ),
                        ),
                    )
                }
                // Failover (2026-12-04): say why the selection moved, or
                // the node changes under the user with no explanation.
                runtimeMessage = message
                AutoSelectRunner.recordSwitch(message, now)
                if (appSettings.autoSelect.notifyOnSwitch) AutoSelectRunner.notifySwitch(context, message)
            }
        }
    }

    /**
     * Failover trigger (2026-12-04): a fresh latency failure of the node in
     * use must wake automatic selection instead of waiting for the next round. The failover itself stays the existing machinery —
     * this only asks for a check ([autoSelectCheckNow]: the service loop
     * re-probes the current node once and switches on a second failure, so
     * one flaky probe never flaps the live tunnel; disconnected, the check
     * moves the selection so the next connect starts on the best node).
     *
     * Guards: the auto-select setting off means off; a manual tap only
     * pauses "switch when better" (see stopAutoSelectForManualChoice),
     * failover still wakes the loop. Connecting/Disconnecting means a
     * manual switch or connect is in flight, don't interfere; a blocking
     * reconnect in flight means the per-node fallback path already owns
     * this failure. Only a fresh failure counts (within the shared
     * auto-select freshness window, [AutoSelectEngine.isFresh]); a stale
     * one is the next round's job.
     */
    // MallocGfwApp is a @Composable function, so the helpers declared
    // inside it are local functions — `private` is not applicable to
    // them (the compiler rejects it). No modifier: still invisible
    // outside this function.
    fun maybeFailoverAfterLatencyFailure() {
        if (!appSettings.autoSelect.enabled) return
        if (connectionStatus != ConnectionStatus.Connected && connectionStatus != ConnectionStatus.Disconnected) return
        if (blockingReconnectInFlight) return
        val currentId = if (connectionStatus == ConnectionStatus.Connected) {
            vpnSnapshot.activeServerId?.takeIf { it.isNotBlank() }
        } else {
            selectedServerId.takeIf { it.isNotBlank() }
        } ?: return
        val current = servers.firstOrNull { it.id == currentId } ?: return
        val nowMs = System.currentTimeMillis()
        // G: "latest result is a failure" is latencyError set (or no value
        // at all) — a preserved good value must not mask a fresh failure.
        if ((current.latencyMs > 0 && current.latencyError == null) ||
            !com.mallocgfw.app.model.AutoSelectEngine.isFresh(current, appSettings.autoSelect, nowMs)
        ) return
        AppLogManager.append(context, "AUTO", "当前节点 ${current.name} 最新延迟检测失败，触发自动选择复核")
        autoSelectCheckNow()
    }

    /**
     * Choosing a node by hand pauses only "switch when better": the user's
     * pick stands while it works. Failure still switches (the failover
     * hooks wake the loop, and decide() keeps its failure branch) — the
     * master switch in settings is the only thing that turns automatic
     * selection off entirely. Persisted: the pause survives a restart,
     * and only turning the master switch off and on clears it.
     */
    fun stopAutoSelectForManualChoice(nodeId: String?) {
        if (!appSettings.autoSelect.enabled || nodeId == null) return
        if (nodeId == (vpnSnapshot.activeServerId ?: selectedServerId)) return
        if (appSettings.autoSelect.manualPaused) return
        updateAutoSelect(appSettings.autoSelect.copy(manualPaused = true))
        runtimeMessage = tr("已手动选节点，自动切最优已暂停；节点失效时仍会自动切换", "Manual node picked — switching to the best is paused; it still switches if this node fails", "Узел выбран вручную — переход на лучший приостановлен; при сбое переключение продолжится")
    }

    /**
     * One node's latency probe. When [report] is given (group tests), the
     * result is handed to the caller for batched application instead of
     * publishing a full state edit per node — hundreds of results arriving
     * in bursts used to recompose the whole nodes list per result and the
     * page stopped scrolling. Single manual tests pass null and keep the
     * immediate edit and the per-result message. A failed probe never
     * disconnects the live tunnel (U-1): the failure is recorded and the
     * finally block wakes auto-select, which decides whether to switch.
     *
     * [timeoutSecondsOverride] is the S1 first pass: a group test sweeps
     * every node with a short timeout first, and only the nodes that timed
     * out get a second attempt at the settings timeout. Null means the
     * settings timeout ([appSettings.delayTestTimeoutSeconds]).
     * [report] also carries the failure, so the caller can tell a timeout
     * (worth retrying) from a fast failure (not worth retrying).
     */
    suspend fun runLatencyTest(
        nodeId: String,
        allowTemporaryCore: Boolean,
        announce: Boolean,
        timeoutSecondsOverride: Int? = null,
        batchMode: Boolean = false,
        report: ((String, Int?, Throwable?, Long, String) -> Unit)? = null,
        // 线3/线4 fix: in a group run the in-flight mark is released by
        // the flush that lands this node's verdict (claim-on-start,
        // release-on-land), not here — releasing here while the value
        // lands up to a flush later was the tier bounce (old value pops
        // the node back before the new value arrives).
        deferUnmark: Boolean = false,
    ) {
        // B-F2 freshness: when this measurement started. The result is
        // stamped with its completion time, but a measurement that
        // started before a newer result landed is rejected as late.
        val startedAtMs = System.currentTimeMillis()
        val server = servers.firstOrNull { it.id == nodeId }
        if (server == null) {
            latencyTestInFlight.remove(nodeId)
            return
        }
        if (announce) {
            runtimeMessage = tr("正在检测节点 ${server.name}…", "Testing node ${server.name}…", "Проверка узла ${server.name}…")
            AppLogManager.append(context, "LATENCY", "开始检测节点：${server.name} (${server.address}:${server.port})")
        }
        var latencyStateChanged = false
        var singleTestFailed = false
        try {
            // a8: the delay-test URL + timeout come from settings; both
            // the single test and the group test go through here. S1: the
            // group test's first pass overrides the timeout (short sweep),
            // the second pass passes null and gets the settings value.
            // S3: the staged probe reports "no result yet" after 1 s so
            // the row can say so; the real answer still replaces it.
            runCatching {
                NodeLatencyTester.measureStagedDetailed(
                    context,
                    server,
                    allowTemporaryCore,
                    appSettings.delayTestUrl,
                    timeoutSecondsOverride ?: appSettings.delayTestTimeoutSeconds,
                    onProvisional = { latencyProvisionalIds[nodeId] = true },
                    batchMode = batchMode,
                )
            }
                .onSuccess { outcome ->
                    val latency = outcome.latencyMs
                    if (report != null) {
                        report(nodeId, latency, null, startedAtMs, outcome.method)
                        latencyStateChanged = true
                    } else {
                        val before = servers.firstOrNull { it.id == nodeId }
                        // The method rides along so StateOps records the
                        // producing tier; since the single-source rework
                        // (2026-12-06) only real-request tiers exist here
                        // (real / tempCore / tunnel) — the bare-TCP tier
                        // and its downgrade path are deleted.
                        AppController.edit { StateOps.setNodeLatency(it, nodeId, latency, startedAtMs = startedAtMs, method = outcome.method) }
                        if (before != null && before != servers.firstOrNull { it.id == nodeId }) latencyStateChanged = true
                    }
                    AppLogManager.append(context, "LATENCY", "节点检测成功：${server.name} -> ${latency} ms")
                    if (announce) {
                        runtimeMessage = tr("节点 ${server.name} 检测完成，延迟 ${latency} ms。", "Node ${server.name} tested: ${latency} ms.", "Узел ${server.name} проверен: ${latency} мс.")
                    }
                }
                .onFailure { error ->
                    // F3: the probe's own message rides with the failure
                    // into the node state, so the list and the detail page
                    // can say why it failed instead of just "failed".
                    val failureReason = error.message?.take(200)
                    if (report != null) {
                        report(nodeId, null, error, startedAtMs, "")
                        latencyStateChanged = true
                    } else if (error is NodeLatencyTester.NodeUnmeasurableException) {
                        // F2: the probe never ran for this node (no config
                        // / gate refusal) — that is not a node verdict, so
                        // nothing is stamped; the message above still
                        // tells the user why nothing was measured.
                        AppLogManager.append(context, "LATENCY", "节点本轮未测：${server.name}（${error.message}）")
                    } else {
                        singleTestFailed = true
                        val before = servers.firstOrNull { it.id == nodeId }
                        AppController.edit { StateOps.setNodeLatency(it, nodeId, null, failureReason, startedAtMs = startedAtMs) }
                        if (before != null && before != servers.firstOrNull { it.id == nodeId }) latencyStateChanged = true
                    }
                    AppLogManager.append(context, "LATENCY", "节点检测失败：${server.name}", error)
                    if (announce) {
                        runtimeMessage = tr("节点 ${server.name} 检测失败：${error.message ?: "请稍后重试。"}", "Node ${server.name} test failed: ${error.message ?: "Try again later."}", "Не удалось проверить узел ${server.name}: ${error.message ?: "Повторите попытку позже."}")
                    }
                    // U-1: a probe failure only records the failure (the
                    // setNodeLatency edit above) — it never disconnects
                    // the live tunnel, not even for a manual single-node
                    // test of the node in use. The probe bypasses the VPN
                    // (probe process / direct socket), so a failed probe
                    // says nothing about the tunnel; the finally block
                    // below still wakes auto-select
                    // (maybeFailoverAfterLatencyFailure), which decides
                    // with its two-confirmation rule whether to switch.
                }
        } finally {
            // Always, or one stuck test keeps its node "testing" for the rest of the session.
            // (Group runs defer this to the landing flush; their run
            // finally sweeps any mark a cancellation left behind.)
            if (!deferUnmark) latencyTestInFlight.remove(nodeId)
            latencyProvisionalIds.remove(nodeId)
            // Sections derive from live state: a landed latency write
            // recomposes the nodes page by itself, no refresh call needed.
            // Failover (2026-12-04): a manual single-node test of the node
            // in use just failed — same wake-up as the group test's. The
            // group test passes a report, so it never lands here; its own
            // completion hook covers it once per round instead of per node.
            if (singleTestFailed) maybeFailoverAfterLatencyFailure()
        }
    }

    /** Whether [nodeId] can start a test now; marks it as testing when it can. */
    fun beginLatencyTest(nodeId: String): Boolean {
        val server = servers.firstOrNull { it.id == nodeId } ?: return false
        if (latencyTestInFlight[nodeId] == true) {
            runtimeMessage = tr("节点 ${server.name} 正在检测中，请稍候。", "Node ${server.name} is being tested. Please wait.", "Узел ${server.name} проверяется, подождите.")
            return false
        }
        if (NodeLatencyTester.requiresDisconnectToTest(context, server)) {
            runtimeMessage = tr("当前已连接 VPN，这类 ${server.protocol} 节点请先断开当前连接后再检测。", "VPN is connected. Disconnect first to test this ${server.protocol} node.", "VPN подключён. Чтобы проверить этот узел ${server.protocol}, сначала отключитесь.")
            AppLogManager.append(
                context,
                "LATENCY",
                "跳过检测：${server.name} 使用 ${server.protocol}/${server.transport}，当前 VPN 已连接",
            )
            return false
        }
        latencyTestInFlight[nodeId] = true
        return true
    }

    /**
     * 线4 fix: side-effect-free eligibility for a GROUP run — the old
     * code called [beginLatencyTest] for the whole queue up front, which
     * marked every queued node "testing" (the open-of-run tier collapse)
     * and leaked the marks of nodes the workers never reached, so the
     * next run rejected them and the testable set shrank run over run
     * (382→73→10). Eligibility only READS state; marking is [claimLatencyTest].
     */
    fun latencyEligible(nodeId: String): Boolean {
        val server = servers.firstOrNull { it.id == nodeId } ?: return false
        if (latencyTestInFlight[nodeId] == true) return false
        if (NodeLatencyTester.requiresDisconnectToTest(context, server)) {
            AppLogManager.append(
                context,
                "LATENCY",
                "跳过检测：${server.name} 使用 ${server.protocol}/${server.transport}，当前 VPN 已连接",
            )
            return false
        }
        return true
    }

    /** 线4 fix: a worker claims a node only when it actually starts measuring it. */
    fun claimLatencyTest(runId: Long, nodeId: String): Boolean {
        if (!latencyRunController.claim(runId, nodeId)) return false
        latencyTestInFlight[nodeId] = true
        return true
    }

    /** Releases group-run marks after their verdicts have landed in the store. */
    fun releaseLatencyClaims(runId: Long, nodeIds: Collection<String>) {
        latencyRunController.release(runId, nodeIds)
        nodeIds.forEach { id ->
            if (latencyRunController.ownerOf(id) == null) {
                latencyTestInFlight.remove(id)
                latencyProvisionalIds.remove(id)
            }
        }
    }

    fun testServerLatency(nodeId: String) {
        // T2-1: a single latency test must not start under a download run
        // (single or group) — both contend on the probe lock and the loser
        // times out into a false failure. This check lives here, not in
        // beginLatencyTest, because testGroupLatency calls beginLatencyTest
        // before it preempts a group download (F-LOCKOUT); putting the
        // check in beginLatencyTest would make every group-latency node
        // refuse and break the preemption. A single test is not worth
        // cancelling a batch for, so it refuses instead of preempting.
        when (speedTestBlocker(SpeedTestKind.SingleLatency, latencyTestInFlight.isNotEmpty(), downloadTestInFlight.isNotEmpty(), downloadGroupJob?.isActive == true)) {
            SpeedTestBlocker.SingleDownload -> {
                runtimeMessage = tr("正在测单个节点的下载速度，请等它完成或先停止。", "A single-node download test is running; wait for it to finish or stop it first.", "Идёт проверка загрузки одного узла; дождитесь её завершения или остановите её.")
                return
            }
            SpeedTestBlocker.GroupDownload -> {
                runtimeMessage = tr("正在测下载速度，请等它完成或先停止。", "A download test is running; wait for it to finish or stop it first.", "Идёт проверка загрузки; дождитесь её завершения или остановите её.")
                return
            }
            else -> {}
        }
        if (!beginLatencyTest(nodeId)) return
        singleLatencyJobs[nodeId] = scope.launch {
            try {
                runLatencyTest(nodeId, allowTemporaryCore = true, announce = true)
            } finally {
                singleLatencyJobs.remove(nodeId)
            }
        }
    }

    /**
     * A whole group. Bounded: hundreds of nodes tested at once only queue
     * behind each other in the probe process, and a UDP node whose probe
     * can't run must not start and stop the core once per node.
     *
     * 问题四 (2026-12-06): a manual tap tests ALL requested nodes —
     * no 15-minute freshness skip and no retest switch (the S8 skip was
     * removed: on a real device a tap tested one fresh node and silently
     * skipped the rest). The target set is [manualLatencyTestTargets].
     * Pass-2 retries are part of the same run and are never re-filtered
     * (they were just stamped by pass 1 — filtering them would skip the
     * retry entirely). Single-node manual tests ([testServerLatency])
     * never filter: tapping one node always tests that node.
     *
     * S1 two passes: the first sweep runs every node with a short
     * [FIRST_PASS_TIMEOUT_SECONDS] timeout, so the dead majority (a free
     * subscription is mostly dead nodes) only burns 2 s each instead of
     * the full settings timeout. Only the nodes that actually timed out
     * get a second attempt at the settings timeout — a node that failed
     * fast (refused, DNS failure) fails in milliseconds whatever the
     * timeout is, so retesting it would only burn time. The two passes run
     * strictly one after the other: the probe queue coalesces requests
     * into batches that share the first request's timeout, so mixing
     * timeouts in one run would cut the long-timeout nodes short.
     * Both passes share one flush loop and one in-flight window: pass 2's
     * nodes are re-marked before pass 1's workers finish yielding (this
     * runs on the Main-dispatcher [scope], so no recomposition can observe
     * the set empty between passes), which keeps the pin and the bulk
     * results panel from firing early.
     */
    fun testGroupLatency(nodeIds: List<String>) {
        // 生命周期批次 (2026-12-06): attach guard — while a group run
        // is in flight, EVERY repeat call (page re-entry replaying an
        // old nonce, a tap aimed at another group, the dialog's
        // Start) attaches to the existing run and returns: no new
        // runId, no Job overwrite (the old run's Job used to be
        // orphaned here), no first-frame reset. The decision is
        // LatencyRunController.tryStartRun's (unit-tested, L1/L4).
        if (latencyRunController.isRunInFlight()) return
        // T2-1: a single download test is running — the group latency run
        // would contend with it on the probe lock. (A group download is
        // preempted instead — F-LOCKOUT — but a single download has no Job
        // to join, and it finishes within ~33 s, so waiting is the right
        // call.) This sits before the S8 partition so a refused tap never
        // marks nodes in flight. See speedTestBlocker.
        if (speedTestBlocker(SpeedTestKind.GroupLatency, latencyTestInFlight.isNotEmpty(), downloadTestInFlight.isNotEmpty(), downloadGroupJob?.isActive == true) == SpeedTestBlocker.SingleDownload) {
            runtimeMessage = tr("正在测单个节点的下载速度，请等它完成或先停止。", "A single-node download test is running; wait for it to finish or stop it first.", "Идёт проверка загрузки одного узла; дождитесь её завершения или остановите её.")
            return
        }
        // 问题四: the candidates are the full requested set (resolved
        // against the current node list) — no freshness partition, so
        // every requested node reaches beginLatencyTest below.
        val requestedNodes = nodeIds.mapNotNull { id -> servers.firstOrNull { it.id == id } }
        val candidates = manualLatencyTestTargets(requestedNodes).map { it.id }
        // T2-3: nodes that require disconnect to test are rejected by
        // beginLatencyTest below and never reach the run — count them here
        // so the end summary can say so instead of silently dropping them.
        // (requiresDisconnectToTest short-circuits on protocol/transport,
        // so this second call is cheap for nodes that don't need it.)
        val requiresDisconnectCount = candidates.count { id ->
            servers.firstOrNull { it.id == id }?.let { NodeLatencyTester.requiresDisconnectToTest(context, it) } == true
        }
        // 线4 fix: eligibility is side-effect free — nothing is marked
        // here. Workers claim nodes as they start them (claimLatencyTest).
        // 口径: total is frozen at this first-pass pending count; the
        // second pass re-tests a subset and never changes the total.
        val pending = candidates.filter { latencyEligible(it) }
        if (pending.isEmpty()) {
            // Nothing to run: everything requested is already in flight
            // or was rejected per node by beginLatencyTest (which has
            // already messaged the reason) — the old silent return.
            return
        }
        // 生命周期批次 (2026-12-06): the run generation is claimed
        // HERE, at the entry — the launched body below publishes under
        // this runId from its first frame (it used to call startRun()
        // inside the body, so a repeat call landing in between could
        // interleave generations). A lost race attaches instead.
        val runId = latencyRunController.tryStartRun(pending.toSet()) ?: return
        // F-LOCKOUT (2026-12-05): a download run no longer refuses the
        // fast latency check. B3's mutual exclusion stays — the two runs
        // still never probe at once (the probes would queue behind the
        // download's probe-core lock and time out into false failures) —
        // but the shape changes from "refuse" to "preempt": the download
        // is stopped here and the latency run starts once the download's
        // current node finishes (the bounded join in the launch below).
        // The download's already-stamped results stay; its own finally
        // clears its run state. This sits after the empty check above,
        // so a tap that would test nothing never cancels a download
        // run for no reason.
        val downloadJob = downloadGroupJob?.takeIf { it.isActive }
        if (latencyStartAction(downloadJob != null) == LatencyStartAction.PREEMPT_DOWNLOAD) {
            stopGroupDownload()
            runtimeMessage = tr("正在停止下载测速，改测延迟…", "Stopping the download test to run a latency test…", "Останавливаю проверку загрузки, запускаю проверку задержки…")
        }
        // S5: fastest first from the cached latencies (untested
        // interleaved, failed last), so the user sees the fastest nodes
        // first instead of waiting for the whole batch in subscription
        // order. Ids missing from the node list (state drift between the
        // filter above and this lookup) keep their place at the end
        // rather than leaking their in-flight mark.
        val byId = pending.mapNotNull { id -> servers.firstOrNull { it.id == id } }.associateBy { it.id }
        val ordered = orderNodesForLatencyTest(byId.values.toList()).map { it.id } +
            pending.filter { it !in byId }
        runtimeMessage = tr("正在检测 ${pending.size} 个节点…", "Testing ${pending.size} nodes…", "Проверка узлов: ${pending.size}…")
        // B-F2: a lease-holder keeps the arbiter slot for the whole
        // group run (the per-node probes nest under owner UI), and the
        // run's Job is kept in latencyGroupJob — it used to be an
        // anonymous launch with no stop entry at all (see
        // stopGroupLatency).
        val latencyLeaseHolder = scope.launch {
            SpeedTestArbiter.withSlot(SpeedTestOwner.UI, ArbiterKind.LATENCY) {
                kotlinx.coroutines.suspendCancellableCoroutine<Unit> { }
            }
        }
        latencyGroupJob = scope.launch {
            // 线2 fix: this run's generation + its own Job identity.
            // Every progress write below goes through the controller's
            // publish gate for this runId, and the finally may only
            // clear latencyGroupJob if it still holds THIS job.
            // (runId was claimed at the entry by tryStartRun — see above.)
            val myJob = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
            if (downloadJob != null) {
                // B3: wait for the download run to actually end before
                // the probes start. Bounded: one node finishes within
                // ~20 s (the Go download context); past that the probe
                // is wedged and the latency probes fall back to the
                // direct test, which needs no probe lock — so the run
                // still proceeds instead of hanging on the join.
                withTimeoutOrNull(DOWNLOAD_PREEMPT_WAIT_MS) { downloadJob.join() }
            }
            // (S7's per-round DNS cache bracketed the group run for the
            // old direct-TCP probe; both are gone — single-source latency,
            // 2026-12-06.)
            // Batch the results: hundreds of per-node state edits arriving
            // in bursts recomposed the whole nodes list per result and the
            // page stopped scrolling. Collect for up to 200 ms (or 10
            // results) and publish one edit per batch instead; one summary
            // at the end replaces the per-node messages.
            // The run's bookkeeping (verdicts, pending stamps, the
            // timeout set, infrastructure failures) lives in
            // LatencyBatchRun: only real verdicts are ever stamped onto
            // nodes — a probe that never ran because the probe pipe
            // failed leaves the node's state untouched and counts
            // towards a batch-level failure instead. (F3's failure
            // reasons and B-F2's measurement starts ride along in its
            // stamps, as they did in the maps this replaces.)
            val batchRun = LatencyBatchRun()
            // E: progress bookkeeping. Total = the distinct nodes this
            // run enqueued (pending); the second pass only re-tests a
            // subset of them, so it never inflates the total. Tested =
            // batchRun.verdictCount() (distinct nodes with a real
            // verdict; a retest replaces a verdict, never double-counts).
            val runStartedAtMs = System.currentTimeMillis()
            var currentPhase = com.mallocgfw.app.xray.LatencyRunPhase.FIRST_PASS
            // 线2 fix: the ONLY progress publish point of this run —
            // gated on runId still being current, so a stopped/old run's
            // late writes can never overwrite a newer run's frame.
            fun publishProgress(finished: Boolean, phase: com.mallocgfw.app.xray.LatencyRunPhase, stopped: Boolean = false) {
                latencyRunController.publish(runId) {
                    latencyRunProgress = LatencyRunProgressUi(
                        tested = batchRun.verdictCount(),
                        total = pending.size,
                        elapsedSeconds = (System.currentTimeMillis() - runStartedAtMs) / 1000L,
                        finished = finished,
                        runId = runId,
                        phase = phase,
                        stopped = stopped,
                    )
                }
            }
            publishProgress(finished = false, phase = currentPhase)
            fun flushBatch() {
                val stamps = batchRun.drainStamps()
                publishProgress(finished = false, phase = currentPhase)
                if (!stamps.isEmpty) {
                    AppController.edit { StateOps.setNodeLatencies(it, stamps.results, stamps.errors, startedAtMs = stamps.startedAtMs.values.minOrNull() ?: System.currentTimeMillis(), methods = stamps.methods) }
                }
                // 线3/线4 fix: release-on-land — a node's in-flight mark
                // is dropped only now, in the same step that writes its
                // verdict to the store (plus the no-verdict completions
                // the batch run tracked), so mark and value never drift
                // a flush apart (the per-node tier bounce).
                val landedIds = stamps.results.keys + batchRun.drainCompletedNoVerdict()
                if (landedIds.isNotEmpty()) releaseLatencyClaims(runId, landedIds)
            }
            // 线2 fix: the flush loop is a CHILD of this run's Job (the
            // old code launched it as a scope sibling, so Stop — which
            // cancels only the run Job — left the old flush loop writing
            // its large elapsed/count for tens of seconds into the next
            // run, making the progress line jump back and forth).
            val flushJob = launch {
                while (isActive) {
                    delay(LATENCY_FLUSH_INTERVAL_MS)
                    flushBatch()
                }
            }
            // One pass over [ids] with one timeout. 线4 fix: a worker
            // claims a node only when it actually starts it; queueing
            // marks nothing. 线1 fix: the abort rule is per pass.
            suspend fun runPass(ids: List<String>, timeoutSecondsOverride: Int?, phase: com.mallocgfw.app.xray.LatencyRunPhase) {
                currentPhase = phase
                batchRun.beginPass()
                publishProgress(finished = false, phase = phase)
                val queue = Channel<String>(Channel.UNLIMITED)
                ids.forEach { queue.trySend(it) }
                queue.close()
                try {
                    coroutineScope {
                        repeat(minOf(GROUP_LATENCY_WORKERS, ids.size)) {
                            launch {
                                for (id in queue) {
                                    if (batchRun.shouldAbortPass()) break
                                    if (!claimLatencyTest(runId, id)) continue
                                    runLatencyTest(
                                        id,
                                        allowTemporaryCore = false,
                                        announce = false,
                                        timeoutSecondsOverride = timeoutSecondsOverride,
                                        batchMode = true,
                                        deferUnmark = true,
                                        report = { nodeId, latency, error, startedAt, method ->
                                        batchRun.record(nodeId, latency, error, startedAt, method)
                                            if (batchRun.pendingCount() >= 10) flushBatch()
                                        },
                                    )
                                }
                            }
                        }
                    }
                } finally {
                    // Ids never claimed need no hand-back (queueing marked
                    // nothing); claimed-but-unlanded marks are swept by
                    // the run's finally, keyed by runId.
                }
            }
            try {
                val firstPassTimeout = FIRST_PASS_TIMEOUT_SECONDS
                val fullTimeout = appSettings.delayTestTimeoutSeconds
                runPass(ordered, firstPassTimeout, com.mallocgfw.app.xray.LatencyRunPhase.FIRST_PASS)
                val firstPassElapsedMs = System.currentTimeMillis() - runStartedAtMs
                val timedOut = batchRun.timedOutIds()
                // A second pass only helps when the settings timeout is
                // actually longer than the sweep. A run the probe pipe
                // ate gets no second pass either.
                if (!batchRun.isBatchLevelFailure() && timedOut.isNotEmpty() && fullTimeout > firstPassTimeout) {
                    if (latencyRunController.isCurrent(runId)) {
                        runtimeMessage = tr(
                            "第一遍 ${pending.size} 个节点扫完，${timedOut.size} 个超时，正在用 ${fullTimeout} 秒重测…",
                            "First sweep of ${pending.size} nodes done, ${timedOut.size} timed out, retrying at ${fullTimeout}s…",
                            "Первый проход: узлов — ${pending.size}, не ответили — ${timedOut.size}, повторная проверка (${fullTimeout} с)…",
                        )
                    }
                    // 线1 fix: the retry pass has a wall-clock budget —
                    // the first pass's actual elapsed time. On budget
                    // expiry the remaining nodes keep their first-pass
                    // verdicts and the run finishes normally instead of
                    // dragging for minutes with no pass indicator.
                    // Total stays frozen at the first-pass pending count
                    // (a retest replaces a verdict, never adds one).
                    kotlinx.coroutines.withTimeoutOrNull(latencyRunController.secondPassBudgetMs(firstPassElapsedMs)) {
                        runPass(timedOut, null, com.mallocgfw.app.xray.LatencyRunPhase.SECOND_PASS)
                    }
                }
            } finally {
                latencyRunController.endRun(runId)
                latencyLeaseHolder.cancel()
                // 线2 fix: identity check — an old run's finally must
                // never clear a NEWER run's stop handle.
                if (latencyGroupJob === myJob) latencyGroupJob = null
                flushJob.cancel()
                // 线4 fix: frozen-frame / summary / side-effect writes
                // happen only while this run is still the current one;
                // a user-stopped run gets the stopped frame and NO
                // auto-connect / failover side effects.
                val wasStopped = latencyRunController.isStopped(runId) || myJob?.isCancelled == true
                val stillCurrent = latencyRunController.isCurrent(runId)
                if (stillCurrent) {
                    flushBatch()
                }
                // 线4 fix: sweep this run's leftover in-flight marks by
                // runId (queued nodes that never started, probes
                // cancelled mid-flight). A newer run's marks survive.
                val sweptIds = latencyRunController.sweep(runId)
                if (sweptIds.isNotEmpty()) releaseLatencyClaims(runId, sweptIds)
                // 生命周期批次 (2026-12-06): frozen-frame liveness
                // gate — when EVERY pending node vanished mid-run
                // (its group was deleted; deleted ids are skipped
                // silently at probe entry, so the queue drains into
                // a "normal" finish — the 6/328 mechanism), there is
                // nothing to freeze: the frame is dropped (null) and
                // the failover / first-test auto-connect side effects
                // inside the block are skipped with it.
                val frameSurvives = latencyRunSurvives(pending, servers.map { it.id }.toSet())
                if (stillCurrent && !frameSurvives) {
                    latencyRunProgress = null
                }
                if (stillCurrent && frameSurvives) {
                    latencyRunProgress = LatencyRunProgressUi(
                        tested = batchRun.verdictCount(),
                        total = pending.size,
                        elapsedSeconds = (System.currentTimeMillis() - runStartedAtMs) / 1000L,
                        finished = true,
                        runId = runId,
                        phase = if (wasStopped) com.mallocgfw.app.xray.LatencyRunPhase.STOPPED else com.mallocgfw.app.xray.LatencyRunPhase.FINISHED,
                        stopped = wasStopped,
                    )
                    // Sections derive from live state, so the final flush's
                    // writes are visible on the nodes page immediately.
                    if (wasStopped) {
                        runtimeMessage = tr(
                            "测速已停止：已测 ${batchRun.verdictCount()} 个节点。",
                            "Test stopped: ${batchRun.verdictCount()} nodes tested.",
                            "Проверка остановлена: проверено узлов — ${batchRun.verdictCount()}.",
                        )
                    } else {
                        runtimeMessage = if (batchRun.isBatchLevelFailure()) {
                            tr("测速服务暂时不可用，本轮没有测到任何节点，请稍后重试。", "The speed-test service is temporarily unavailable; no node could be tested this round. Try again later.", "Служба проверки скорости временно недоступна; в этом проходе не удалось проверить ни одного узла. Повторите позже.")
                        } else {
                            latencySummaryMessage(batchRun.verdictCount(), batchRun.failedCount(), requiresDisconnectCount)
                        }
                        // Failover (2026-12-04): the round just measured
                        // the nodes — if the one in use failed, wake
                        // automatic selection now. (Natural finishes
                        // only: a stopped run never reaches here.)
                        maybeFailoverAfterLatencyFailure()
                        // F4 (middle route): first-test auto-connect to
                        // the best node. Natural finishes only — a
                        // user-stopped run must not connect anything.
                        val summaryBeforeConnect = runtimeMessage
                        val autoConnectTarget = FirstTestAutoConnect.decide(
                            status = connectionStatus,
                            runCancelled = false,
                            realSuccessCount = batchRun.verdictCount() - batchRun.failedCount(),
                            batchLevelFailure = batchRun.isBatchLevelFailure(),
                            servers = servers,
                            selected = servers.firstOrNull { it.id == selectedServerId },
                            settings = AutoSelectRunner.withLockedRegion(appSettings.autoSelect, servers.firstOrNull { it.id == selectedServerId }),
                            usable = AutoSelectRunner.usable(context),
                            nowMs = System.currentTimeMillis(),
                            freshMs = AutoSelectEngine.freshMs(appSettings.autoSelect),
                            runMeasuredIds = batchRun.successfulIds(),
                        )
                        if (autoConnectTarget != null) {
                            AppLogManager.append(context, "AUTO", "F4：测速完成自动连接 ${autoConnectTarget.name}")
                            connectOrSwitchServer(autoConnectTarget, automatic = true)
                            runtimeMessage = summaryBeforeConnect + tr(
                                "已自动连接最快节点：${autoConnectTarget.name}。",
                                " Auto-connected to the fastest node: ${autoConnectTarget.name}.",
                                " Автоподключение к самому быстрому узлу: ${autoConnectTarget.name}.",
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(1200)
        if (screen != AppScreen.Launch) return@LaunchedEffect
        if (appSettings.onboardingCompleted) {
            goToMain(MainTab.Home)
        } else {
            screen = AppScreen.Onboarding
        }
    }

    LaunchedEffect(Unit) {
        VpnRuntimeStore.initialize(context)
        // Everything below the UI talks to the core through this one seam; see
        // docs/CORE_API_SPEC.md. Installed here because the app has no custom
        // Application class to do it at process start.
        val core = CoreApiProvider.installDefault(context)
        runCatching { core.initialize(androidCoreConfig(context)) }
            .onSuccess {
                // The core-init status message is never forwarded to
                // runtimeMessage: it can be the stale "preparing assets"
                // progress line, which is launch page state at most, not
                // an action result. See runtimeMessageForCoreInitSuccess.
                runtimeMessageForCoreInitSuccess(it.message)?.let { message -> runtimeMessage = message }
            }
            .onFailure { error ->
                // The load failure's raw message can be core/native
                // English text: it goes to the log, the user gets the
                // fixed Chinese line.
                AppLogManager.append(context, "CORE", "Xray 内核加载失败：${error.message.orEmpty()}")
                runtimeMessage = "无法加载 Xray 内核。"
            }
    }

    LaunchedEffect(launchRequest?.nonce) {
        val request = launchRequest ?: return@LaunchedEffect
        when (request.action) {
            MainActivity.LaunchAction.TileConnect -> {
                val requestedServer = request.serverId?.let { serverId ->
                    servers.firstOrNull { it.id == serverId }
                }
                val fallbackServer = servers.firstOrNull { it.id == appSettings.lastConnectedServerId }
                    ?: servers.firstOrNull { it.id == selectedServerId }
                    ?: servers.firstOrNull()
                manualDisconnectRequested = false
                requestVpnConnection(requestedServer ?: fallbackServer, navigateHomeAfterStart = true)
            }
            MainActivity.LaunchAction.TilePreferences -> {
                appSettings = appSettings.copy(onboardingCompleted = true)
                navigateSecondary(AppScreen.Settings)
            }
            MainActivity.LaunchAction.ImportLink -> request.importLink?.let(::importFromLink)
        }
        onLaunchRequestConsumed()
    }

    // Notices at the top of Settings and Rules are confirmations, not states:
    // let them go after a few seconds instead of staying until the next one.
    LaunchedEffect(settingsMessage) {
        if (settingsMessage != null) {
            delay(NOTICE_VISIBLE_MS)
            settingsMessage = null
        }
    }
    LaunchedEffect(geoDataUpdatedNotice) {
        if (geoDataUpdatedNotice) {
            delay(NOTICE_VISIBLE_MS)
            geoDataUpdatedNotice = false
        }
    }
    LaunchedEffect(ruleMessage) {
        if (ruleMessage != null) {
            delay(NOTICE_VISIBLE_MS)
            ruleMessage = null
        }
    }

    // runtimeMessage is page state only (rendered by NodeDetailScreen's
    // NoteBox and read by other in-page status areas). It is never routed
    // to a floating notice: the root Snackbar channel was removed at the
    // user's request (2026-12-06, second request — every black bar goes).
    // This effect only owns the message's lifetime, clearing it after a
    // few seconds like the other transient page notices, so a stale line
    // cannot resurface in an unrelated detail page later.
    LaunchedEffect(runtimeMessage) {
        if (runtimeMessage == null) return@LaunchedEffect
        delay(NOTICE_VISIBLE_MS)
        runtimeMessage = null
    }

    LaunchedEffect(Unit) {
        val sources = ruleSources
        withContext(Dispatchers.IO) { RuleSourceManager.removeOrphanFiles(context, sources) }
    }

    LaunchedEffect(ruleSources.size, defaultRulesBootstrapped, ruleBootstrapNonce) {
        if (defaultRulesBootstrapped) return@LaunchedEffect
        val enabledRemote = ruleSources
            .filter { it.enabled && it.sourceKind == RuleSourceKind.RemoteUrl }
            .filterNot { RuleSourceManager.usesGeoData(it, appSettings.geoRoutingRegion) }
        // Built-ins never downloaded (optional ones start off and download
        // when turned on), and lists that say Ready but aren't on this phone
        // (settings moved from another phone, cache cleared): without the
        // file their rules silently wouldn't apply.
        val missingLists = withContext(Dispatchers.IO) {
            enabledRemote.filter { it.status == RuleSourceStatus.Ready && !RuleSourceManager.hasCompiledFile(context, it) }
        }
        val bootstrapCandidates = (
            enabledRemote.filter { it.systemDefault && it.convertedRules == 0 && it.status != RuleSourceStatus.Ready } + missingLists
            ).distinctBy { it.id }
        if (bootstrapCandidates.isNotEmpty()) {
            defaultRulesBootstrapped = true
            bootstrapCandidates.forEach { refreshRuleSource(it.id) }
        }
    }

    // Lets the MCP server and background sync change the state while the UI
    // is open: they start from this in-memory copy and push results back.
    DisposableEffect(Unit) {
        val host = object : AppController.UiHost {
            override fun showMessage(message: String) {
                runtimeMessage = message
            }

            override fun connect(server: ServerNode, automatic: Boolean) {
                selectedServerId = server.id
                connectOrSwitchServer(server, automatic = automatic)
            }

            override fun disconnect(internal: Boolean) {
                if (!internal && VpnServiceController.manualDisconnectBlocked()) {
                    val message = VpnServiceController.lockdownDisconnectMessage()
                    runtimeMessage = message
                    return
                }
                // Drop reconnects queued by earlier setting changes, or the
                // UI would start the VPN again right after it stops.
                pendingReconnectServerId = null
                pendingReconnectMessage = null
                blockingReconnectInFlight = false
                blockingReconnectMessage = null
                manualDisconnectRequested = true
                lastRequestedConnectionServerId = null
                lastFallbackTargetServerId = null
                appSettings = appSettings.copy(resumeConnectionOnLaunch = false)
                if (VpnServiceController.isRunning() || connectionStatus != ConnectionStatus.Disconnected) {
                    disconnectInFlight = true
                    connectionStatus = ConnectionStatus.Disconnecting
                    runtimeMessage = "正在断开 VPN…"
                    if (internal) VpnServiceController.disconnectInternal(context) else VpnServiceController.disconnect(context)
                }
            }

            override fun reconnect(server: ServerNode, message: String, automatic: Boolean, settingsChange: Boolean) {
                reconnectVpnForSettingsChange(server, message, automatic = automatic, settingsChange = settingsChange)
            }

            override fun restartTailscale(settings: com.mallocgfw.app.model.AppSettings, message: String) {
                if (settings.tailscaleEnabled) {
                    restartTailscaleForSettings(settings, message)
                } else {
                    appSettings = settings
                    scope.launch {
                        TailscaleRuntimeManager.stopNow(context)
                        runtimeMessage = message
                        reconnectForTailscaleChange(message)
                    }
                }
            }
        }
        AppController.uiHost = host
        onDispose {
            if (AppController.uiHost === host) AppController.uiHost = null
        }
    }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { GeoDataManager.load(context) }
        geoDataSnapshot = loaded
    }

    LaunchedEffect(appSettings.dailyAutoUpdate) {
        DailySyncScheduler.schedule(context, appSettings.dailyAutoUpdate)
    }

    LaunchedEffect(appSettings.webDavAutoBackup) {
        WebDavBackupScheduler.schedule(context, appSettings.webDavAutoBackup)
    }

    // S2/F1 (Hiddify monitoring), background leg: the periodic round
    // follows the interval setting; re-enqueueing with UPDATE re-plans
    // when it changes. WorkManager clamps below 15 minutes (see
    // MonitorScheduler) — the foreground leg below is what makes
    // sub-15-minute intervals real.
    LaunchedEffect(appSettings.monitorIntervalMinutes) {
        MonitorScheduler.schedule(context, appSettings.monitorIntervalMinutes)
    }

    // S2/F1, foreground leg: while the app is resumed and the VPN is
    // connected, tick on the configured interval (1–60 min). Silent:
    // results land through the stored latency numbers, no snackbar. A
    // round already running (background worker or an earlier tick) is
    // skipped by NodeMonitor, and nodes measured within the interval are
    // skipped by the round itself.
    var appResumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        appResumed = true
        onPauseOrDispose { appResumed = false }
    }
    LaunchedEffect(appResumed, connectionStatus, appSettings.monitorIntervalMinutes) {
        if (!appResumed || connectionStatus != ConnectionStatus.Connected) return@LaunchedEffect
        val intervalMs = appSettings.monitorIntervalMinutes.coerceIn(1, 60) * 60_000L
        while (true) {
            delay(intervalMs)
            if (!appResumed || connectionStatus != ConnectionStatus.Connected) break
            NodeMonitor.runRound(context)
        }
    }

    // Also checked on launch and whenever a subscription's usage changes (refresh, sync).
    val subscriptionUsages = subscriptions.map { it.usage }
    LaunchedEffect(appSettings.subscriptionReminders, subscriptionUsages) {
        SubscriptionReminders.schedule(context, appSettings.subscriptionReminders)
        withContext(Dispatchers.IO) { SubscriptionReminders.check(context) }
    }

    // Checked each time the app is opened.
    LaunchedEffect(Unit) {
        runCatching {
            AppUpdateManager.checkLatest()
        }.onSuccess { info ->
            if (updateState.status != AppUpdateStatus.Checking && updateState.status != AppUpdateStatus.Downloading) {
                applyUpdateCheckResult(info, promptIfAvailable = false)
            }
        }.onFailure { error ->
            AppLogManager.append(context, "UPDATE", "自动检查更新失败", error)
        }
    }

    LaunchedEffect(screen, updateBadge) {
        val tag = updateState.info?.tagName
        if (screen == AppScreen.Update && updateBadge && tag != null) {
            seenUpdateTag = tag
        }
    }

    LaunchedEffect(screen) {
        if (screen == AppScreen.Diagnostics) {
            rerunDiagnostics()
        }
    }

    // D4: developer mode is a state gate, not just an entry row. Turning
    // it off while standing on a developer screen (or landing on one
    // while it is off, e.g. restored state) goes back at once, so the
    // log-level picker and the diagnostics/preview screens can't keep
    // working with the mode off. The entry rows on the Advanced page
    // already hide when the mode is off; this is the second layer.
    LaunchedEffect(appSettings.developerMode, screen) {
        if (!appSettings.developerMode &&
            screen in setOf(AppScreen.Developer, AppScreen.Diagnostics, AppScreen.ConfigPreview)
        ) {
            onBack()
        }
    }

    // Auto-connect is boot/update-only (VpnBootAutoConnect, v2rayNG / Throne
    // mode): opening the app never starts a connection, so there is no
    // on-open auto-connect effect here anymore. The old effect's
    // autoConnectOnLaunch default stays on — only the trigger moved.

    var lastAppliedActiveServerId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vpnSnapshot.status, vpnSnapshot.activeServerId) {
        connectionStatus = vpnSnapshot.status
        if (vpnSnapshot.status != ConnectionStatus.Connecting &&
            vpnSnapshot.status != ConnectionStatus.Disconnecting
        ) {
            disconnectInFlight = false
        }
        if (blockingReconnectInFlight) {
            if (vpnSnapshot.status != ConnectionStatus.Connected) blockingReconnectSawDrop = true
            when (vpnSnapshot.status) {
                ConnectionStatus.Connected -> if (blockingReconnectSawDrop) {
                    blockingReconnectInFlight = false
                    blockingReconnectMessage = null
                }
                // Disconnected is only the gap between the old service and the
                // new one; failures, a missing node and the timeout end it instead.
                else -> Unit
            }
        }
        vpnSnapshot.activeServerId?.takeIf { it.isNotBlank() }?.let { activeId ->
            if (activeId != lastAppliedActiveServerId || selectedServerId.isBlank()) {
                selectedServerId = activeId
                lastAppliedActiveServerId = activeId
            }
        } ?: run {
            lastAppliedActiveServerId = null
        }
        // A-F8: vpnSnapshot.message is NOT forwarded to runtimeMessage.
        // It is page state only:
        // HomeScreen renders it in the home status area straight from
        // VpnRuntimeStore's snapshot. See snackbarMessageForSnapshotMessage.
        snackbarMessageForSnapshotMessage(vpnSnapshot.message)?.let { runtimeMessage = it }
        if (vpnSnapshot.status == ConnectionStatus.Connected && !vpnSnapshot.activeServerId.isNullOrBlank()) {
            appSettings = appSettings.copy(
                lastConnectedServerId = vpnSnapshot.activeServerId.orEmpty(),
                resumeConnectionOnLaunch = true,
            )
            lastRequestedConnectionServerId = null
            lastFallbackTargetServerId = null
            if (pendingProtectedAppsApply) {
                pendingProtectedAppsApply = false
            }
            if (pendingStreamingRoutingApply) {
                pendingStreamingRoutingApply = false
            }
            manualDisconnectRequested = false
        }
        if (manualDisconnectRequested && vpnSnapshot.status == ConnectionStatus.Disconnected) {
            manualDisconnectRequested = false
        }
    }

    LaunchedEffect(vpnSnapshot.status, pendingReconnectServerId) {
        val reconnectServerId = pendingReconnectServerId ?: return@LaunchedEffect
        if (vpnSnapshot.status != ConnectionStatus.Disconnected) return@LaunchedEffect
        var attempts = 0
        while (VpnServiceController.isRunning() && attempts < 40) {
            delay(100)
            attempts += 1
        }
        if (VpnServiceController.isRunning()) {
            // C3: the service never stopped, so this reconnect is
            // abandoned — clear the pending id like the normal path does,
            // or it stays stale and fires on the next Disconnected, and
            // keeps the Xray-Failed fallback suppressed (it requires a
            // blank pending id).
            pendingReconnectServerId = null
            pendingReconnectMessage = null
            pendingReconnectAutomatic = false
            pendingReconnectSettingsChange = false
            return@LaunchedEffect
        }
        val server = servers.firstOrNull { it.id == reconnectServerId }
        pendingReconnectServerId = null
        val message = pendingReconnectMessage
        pendingReconnectMessage = null
        val automatic = pendingReconnectAutomatic
        pendingReconnectAutomatic = false
        val settingsChange = pendingReconnectSettingsChange
        pendingReconnectSettingsChange = false
        if (server == null) {
            blockingReconnectInFlight = false
            blockingReconnectMessage = null
            runtimeMessage = "原线路已不存在，无法自动重连。"
            return@LaunchedEffect
        }
        // The slot may have been taken while we were disconnected: don't
        // tear another app's VPN down to finish our reconnect.
        if (anotherVpnActiveConfirmed()) {
            blockingReconnectInFlight = false
            blockingReconnectMessage = null
            runtimeMessage = tr("检测到已有 VPN 在运行，未自动重连。", "Another VPN is already running — didn't auto-reconnect.", "Обнаружен другой активный VPN — автопереподключение не выполнено.")
            return@LaunchedEffect
        }
        runtimeMessage = message ?: "设置已更新，正在重新连接当前线路…"
        requestVpnConnection(server, automatic = automatic, settingsChange = settingsChange)
    }

    LaunchedEffect(xraySnapshot.status, vpnSnapshot.status) {
        when (xraySnapshot.status) {
            XrayCoreStatus.Failed -> {
                val failedServer = (
                    vpnSnapshot.activeServerId?.takeIf { it.isNotBlank() }
                        ?: lastRequestedConnectionServerId
                    )?.let { failedId -> servers.firstOrNull { it.id == failedId } }
                // A-F7: a deterministic Config failure must not trigger
                // the fallback reconnect either — the node needs fixing,
                // not routing around, and the failure is already shown
                // as the page state from the core snapshot's message.
                if (xraySnapshot.failureCategory == CoreFailureCategory.Config && failedServer != null) {
                    AppLogManager.append(
                        context,
                        "FALLBACK",
                        "节点 ${failedServer.name} 是配置类错误 [failureCategory=Config]，不触发备用节点重连：${xraySnapshot.message.orEmpty()}",
                    )
                }
                val fallbackServer = if (
                    failedServer != null &&
                    xraySnapshot.failureCategory != CoreFailureCategory.Config &&
                    !blockingReconnectInFlight &&
                    pendingReconnectServerId.isNullOrBlank()
                ) {
                    fallbackNodeFor(failedServer)
                } else {
                    null
                }
                disconnectInFlight = false
                blockingReconnectInFlight = false
                blockingReconnectMessage = null
                if (vpnSnapshot.status == ConnectionStatus.Disconnected) {
                    connectionStatus = ConnectionStatus.Disconnected
                }
                if (failedServer != null && fallbackServer != null) {
                    triggerFallbackReconnect(
                        source = failedServer,
                        fallback = fallbackServer,
                        reason = "当前节点连接失败",
                        disconnectFirst = false,
                    )
                }
            }
            XrayCoreStatus.Ready -> if (connectionStatus == ConnectionStatus.Connecting &&
                vpnSnapshot.status == ConnectionStatus.Disconnected
            ) {
                disconnectInFlight = false
                connectionStatus = ConnectionStatus.Disconnected
            }
            else -> Unit
        }
        // A-F8: same disconnect for the core snapshot — its message
        // (raw libXray text included) is page state / log material, never
        // a floating notice. See snackbarMessageForSnapshotMessage.
        snackbarMessageForSnapshotMessage(xraySnapshot.message)?.let { runtimeMessage = it }
    }

    // Safety net: never leave the app blocked if the service doesn't report back.
    LaunchedEffect(blockingReconnectInFlight) {
        if (!blockingReconnectInFlight) return@LaunchedEffect
        delay(BLOCKING_RECONNECT_TIMEOUT_MS)
        if (blockingReconnectInFlight) {
            blockingReconnectInFlight = false
            blockingReconnectMessage = null
            // C3: the reconnect this flag belonged to is abandoned with
            // it — a stale pending id would reconnect the VPN after the
            // user (or the timeout) gave up on it, and would keep the
            // Xray-Failed fallback suppressed.
            pendingReconnectServerId = null
            pendingReconnectMessage = null
            pendingReconnectAutomatic = false
            pendingReconnectSettingsChange = false
        }
    }

    // Reconnecting after a dropped connection is the VPN service's job
    // (XrayVpnService.scheduleAutoReconnect): it works with these screens gone,
    // and two retry loops would race each other.

    // Splash and onboarding are the first screens: Back leaves the app there.
    // (Back from onboarding used to show the splash again, which only moves on
    // once at launch, so the app was stuck on it.)
    BackHandler(
        enabled = screen !in setOf(
            AppScreen.Home, AppScreen.Servers, AppScreen.Settings, AppScreen.Import,
            AppScreen.Launch, AppScreen.Onboarding,
        ),
    ) {
        onBack()
    }
    // Import is opened from the "+" on Nodes, so Back returns there instead of leaving the app
    // (onBack handles it, shared with the on-screen back button).
    BackHandler(enabled = screen == AppScreen.Import) {
        onBack()
    }

    // App-level dialogs: give them the app language, not the system one.
    CompositionLocalProvider(LocalAppLanguage provides appSettings.language.resolveAppLanguage()) {
        pendingRestore?.let { restored ->
            RestoreBackupDialog(
                nodeCount = restored.servers.count { !it.hiddenUnsupported },
                subscriptionCount = restored.subscriptions.size,
                onDismiss = { pendingRestore = null },
                onConfirm = {
                    pendingRestore = null
                    applyRestoredState(restored)
                },
            )
        }

        // D1: anonymous settings import asks first (Hiddify import prompt /
        // MikuRay "This will overwrite…" warning). The merge rule is in
        // ConfigBackup.parseSettings: only keys present in the file are
        // applied, so the dialog can promise the local credentials stay.
        pendingSettingsImport?.let { parsed ->
            AlertDialog(
                onDismissRequest = { pendingSettingsImport = null },
                title = { Text(uiText("导入设置？", "Import settings?", "Импортировать настройки?")) },
                text = {
                    Text(
                        uiText(
                            "将用文件里的设置替换本机设置。文件中没有的项保持不变，包括 Tailscale 密钥、WebDAV 账号与密码、自定义配置；开发者模式开关也不会被改动。",
                            "Settings in the file replace the current ones. Anything missing from the file stays as it is, including the Tailscale key, the WebDAV account and password, and the custom config; the developer-mode switch is left alone too.",
                            "Настройки из файла заменят текущие. Всё, чего нет в файле, останется как есть, включая ключ Tailscale, учётные данные WebDAV и пользовательскую конфигурацию; переключатель режима разработчика тоже не изменится.",
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingSettingsImport = null
                        applySettingsImport(parsed)
                    }) { Text(uiText("导入", "Import", "Импортировать")) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingSettingsImport = null }) { Text(uiText("取消")) }
                },
            )
        }

        removalNotice?.let { notice ->
            AlertDialog(
                onDismissRequest = AppController::consumeRemovalNotice,
                title = { Text(uiText("相关设置已调整", "Related settings changed", "Связанные настройки изменены")) },
                text = { Text(notice) },
                confirmButton = {
                    TextButton(onClick = AppController::consumeRemovalNotice) {
                        Text(uiText("知道了"))
                    }
                },
            )
        }

        if (startupHiddenUnsupportedNodeCount > 0 && screen != AppScreen.Launch) {
            AlertDialog(
                onDismissRequest = { startupHiddenUnsupportedNodeCount = 0 },
                title = { Text(uiText("已隐藏不支持节点")) },
                text = {
                    Text(
                        uiText(
                            "启动时已自动隐藏 $startupHiddenUnsupportedNodeCount 个 REALITY + gRPC 节点，这类线路当前版本暂不支持。",
                            "$startupHiddenUnsupportedNodeCount unsupported REALITY + gRPC nodes were hidden at launch.", "При запуске скрыто неподдерживаемых узлов REALITY + gRPC: $startupHiddenUnsupportedNodeCount.",
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = { startupHiddenUnsupportedNodeCount = 0 }) {
                        Text(uiText("知道了"))
                    }
                },
            )
        }

        if (showUpdatePrompt && updateState.info != null && screen != AppScreen.Launch) {
            val info = updateState.info
            AlertDialog(
                onDismissRequest = { showUpdatePrompt = false },
                title = { Text(uiText("发现新版本")) },
                text = {
                    Text(
                        uiText(
                            "落点 ${info?.versionName.orEmpty()} 已发布，是否查看更新说明？",
                            "Hopoint ${info?.versionName.orEmpty()} is available. View release notes?", "Вышла версия Hopoint ${info?.versionName.orEmpty()}. Посмотреть список изменений?",
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showUpdatePrompt = false
                            navigateSecondary(AppScreen.Update)
                        },
                    ) {
                        Text(uiText("查看"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUpdatePrompt = false }) {
                        Text(uiText("稍后"))
                    }
                },
            )
        }

        if (showLatestVersionDialog && screen != AppScreen.Launch) {
            AlertDialog(
                onDismissRequest = { showLatestVersionDialog = false },
                title = { Text(uiText("已是最新版")) },
                text = {
                    Text(
                        uiText(
                            "当前安装的落点 ${AppUpdateManager.currentVersionName(context)} 已是最新版。",
                            "Hopoint ${AppUpdateManager.currentVersionName(context)} is already up to date.", "Установленная версия Hopoint ${AppUpdateManager.currentVersionName(context)} последняя.",
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showLatestVersionDialog = false }) {
                        Text(uiText("知道了"))
                    }
                },
            )
        }

        // The Settings → General → Speed test row opens the adjustment
        // dialog in settings mode — the whole page lives here now
        // (2026-12-05): size, scope and retest defaults, no test runs.
        if (showSettingsSpeedTestDialog) {
            NodesSpeedTestDialog(
                nodes = servers,
                sizeMb = appSettings.speedTestSizeMb,
                freshMs = com.mallocgfw.app.model.AutoSelectEngine.freshMs(appSettings.autoSelect),
                onSizeChange = { size -> AppController.edit { StateOps.setSpeedTestOptions(it, size, appSettings.speedTestServer) } },
                onClearResults = { AppController.edit { StateOps.clearTestResults(it) } },
                // Settings mode never starts a test (onSave guards on
                // settingsMode), so this is a defensive no-op.
                onTestDownload = { _, _ -> },
                onDismiss = { showSettingsSpeedTestDialog = false },
                settingsMode = true,
                initialScope = appSettings.speedTestScope,
                onRunDefaultsChange = { scope ->
                    AppController.edit { StateOps.setSpeedTestRunDefaults(it, scope) }
                },
            )
        }
    }

    val selectedServer = servers.firstOrNull { it.id == selectedServerId } ?: servers.firstOrNull()
    val activeServer = servers.firstOrNull { it.id == vpnSnapshot.activeServerId }
    val homeDisplayedServer = when (connectionStatus) {
        ConnectionStatus.Connected,
        ConnectionStatus.Connecting,
        ConnectionStatus.Disconnecting -> activeServer ?: selectedServer
        ConnectionStatus.Disconnected -> selectedServer
    }

    LaunchedEffect(screen, homeDisplayedServer?.id, homeDisplayedServer?.latencyMs) {
        if (screen != AppScreen.Home) return@LaunchedEffect
        val server = homeDisplayedServer ?: return@LaunchedEffect
        if (server.latencyMs > 0) return@LaunchedEffect
        if (latencyTestInFlight[server.id] == true) return@LaunchedEffect
        if (lastAutoLatencyProbeServerId == server.id) return@LaunchedEffect
        lastAutoLatencyProbeServerId = server.id
        testServerLatency(server.id)
    }

    val selectedServerGroup = selectedServer?.let { server ->
        serverGroups.firstOrNull { it.id == server.groupId }
    }
    val selectedStreamingService = StreamingMediaManager.serviceById(selectedStreamingServiceId)
    val mediaRoutingDefaultServer = activeServer ?: selectedServer
    val selectedRuleSource = ruleSources.firstOrNull { it.id == selectedRuleSourceId } ?: ruleSources.firstOrNull()
    // Reading a compiled rule file is disk IO plus JSON parsing (and can
    // recompile a local text source). derivedStateOf would run that on the main
    // thread during composition; move it to IO and publish the result as state.
    val ruleDetailSummary by produceState<RuleSourceDetailSummary?>(null, selectedRuleSource, ruleSources.size) {
        val source = selectedRuleSource
        value = if (source == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                RuleSourceManager.loadDetailSummary(context, source)
            }
        }
    }
    val needsServerSections = screen == AppScreen.Servers || screen == AppScreen.NodeDetail
    // Single-source latency (2026-12-06): sections are DERIVED from the
    // live servers/serverGroups state, keyed on that state — every state
    // change (a batch flush landing, a service-side write from the VPN
    // service, a subscription refresh) recomputes them from the current
    // values, and no code path can resurrect a frozen copy. The grouping
    // itself is the same groupedServers() as before (comparator
    // untouched); derivedStateOf confines recomputation to reads of a
    // changed snapshot, so a group run's 200 ms flush rhythm — not frame
    // rate — still bounds how often the list rebuilds.
    val serverSections by remember(servers, serverGroups, needsServerSections) {
        derivedStateOf {
            if (!needsServerSections) {
                emptyList()
            } else {
                // No search or filter exists anymore (Nodes page, user
                // decision 2026-12-04): sections always arrive unfiltered.
                groupedServers(serverGroups, servers, "all", "")
            }
        }
    }

    BackHandler(enabled = blockingReconnectInFlight) {}

    val resolvedLanguage = appSettings.language.resolveAppLanguage()
    // Messages built outside Compose (tr) follow the same language.
    AppTextLanguage.apply(appSettings.language)

    // Root page transition (H2, 4.53): tab screens cross-fade and slide a
    // short distance, so a tap reads as moving to a new page rather than the
    // whole UI teleporting. Direction-aware (P3-A): forward slides the new
    // page in from the right (old out to the left); back reverses it (new
    // in from the left, old out to the right), read from isBackNavigation,
    // which onBack() sets and every forward step clears. The flag and the
    // screen change in the same snapshot, so the spec sees the new value.
    // The specs are computed here (motionSpec is @Composable) and only
    // referenced inside the transition lambda, which is not a composable
    // scope; motionSpec already returns a 0ms tween under reduced motion,
    // so no separate branch is needed.
    val pageFadeEnter: FiniteAnimationSpec<Float> = motionSpec(MotionDuration.Page, MotionEasing.Enter)
    val pageSlideEnter: FiniteAnimationSpec<IntOffset> = motionSpec(MotionDuration.Page, MotionEasing.Enter)
    val pageFadeExit: FiniteAnimationSpec<Float> = motionSpec(MotionDuration.Page * 3 / 5, MotionEasing.Exit)
    val pageSlideExit: FiniteAnimationSpec<IntOffset> = motionSpec(MotionDuration.Page * 3 / 5, MotionEasing.Exit)
    val pageTransitionSpec: AnimatedContentTransitionScope<AppScreen>.() -> ContentTransform = {
        if (isBackNavigation) {
            (fadeIn(animationSpec = pageFadeEnter) + slideInHorizontally(animationSpec = pageSlideEnter) { -it / 6 }) togetherWith
                (fadeOut(animationSpec = pageFadeExit) + slideOutHorizontally(animationSpec = pageSlideExit) { it / 12 })
        } else {
            (fadeIn(animationSpec = pageFadeEnter) + slideInHorizontally(animationSpec = pageSlideEnter) { it / 6 }) togetherWith
                (fadeOut(animationSpec = pageFadeExit) + slideOutHorizontally(animationSpec = pageSlideExit) { -it / 12 })
        }
    }

    CompositionLocalProvider(LocalAppLanguage provides resolvedLanguage) {
    MallocGfwTheme(lightTheme = lightTheme) {
        // Changes an AI client asked for over MCP, waiting for the phone owner's
        // answer. Inside the language provider so the dialog follows the app language.
        McpApprovalDialogHost()
        Surface(color = Background, modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                screenStateHolder.SaveableStateProvider(screen.name) {
                // Nodes top-bar actions (user feedback 2026-12-04):
                // locate + one-tap latency + download test live in the
                // fixed top bar next to "+", and the top bar is rendered
                // by the scaffold, outside ServersScreen — so their
                // triggers are hoisted here and ServersScreen observes
                // the nonces with LaunchedEffect (the same pattern the
                // one-tap latency nonce already used locally). The
                // dialog open state lives here for the same reason.
                var serversLocateNonce by rememberSaveable { mutableIntStateOf(0) }
                var serversOneTapLatencyNonce by rememberSaveable { mutableIntStateOf(0) }
                // 2026-12-05: the download button runs directly with the
                // Settings defaults (no adjustment dialog on Nodes), so
                // it is a nonce like the other two, not dialog state.
                var serversDownloadNonce by rememberSaveable { mutableIntStateOf(0) }
                // The three buttons only show once a subscription group
                // exists (the old action row was hidden the same way);
                // locate is dimmed when the selected node is not in the
                // current group. Both read the same filtered sections
                // ServersScreen reads.
                val serversSubscriptionSections = remember(serverSections) {
                    serverSections.filter { it.group.type != ServerGroupType.Local }
                }
                val serversActionsEnabled = serversSubscriptionSections.isNotEmpty()
                val serversLocateEnabled = selectedServerId.isNotBlank() &&
                    currentServerSection(serversSubscriptionSections, currentServerGroupId, selectedServerId)
                        ?.servers?.any { it.id == selectedServerId } == true
                // F7 (Hiddify HISTORY.md v5.9.9): long-press the dialog
                // title or the top-bar download button opens the
                // speed-test settings — General, scrolled to the Speed
                // test group (D track's item key "general-speed-test";
                // GeneralSettingsScreen consumes the scroll target once).
                val openSpeedTestSettings: () -> Unit = {
                    settingsGeneralScrollTarget = "general-speed-test"
                    navigateSecondary(AppScreen.SettingsGeneral)
                }
                when (screen) {
                AppScreen.Launch -> LaunchScreen(onSkip = { goToMain(MainTab.Home) })
                AppScreen.Onboarding -> OnboardingScreen(
                    onNext = {
                        appSettings = appSettings.copy(onboardingCompleted = true)
                        goToMain(MainTab.Home)
                    },
                    onSkip = {
                        appSettings = appSettings.copy(onboardingCompleted = true)
                        goToMain(MainTab.Home)
                    },
                )

                else -> AppScaffold(
                    screen = screen,
                    currentTab = mainTab,
                    lightThemeEnabled = lightTheme,
                    onSelectTab = ::goToMain,
                    onToggleTheme = ::toggleThemeMode,
                    onOpenScan = ::scanSubscriptionQr,
                    onBack = ::onBack,
                    updateBadge = updateBadge,
                    openedFrom = screenHistory.lastOrNull(),
                    // C11: the import screens highlight the tab they
                    // were opened from, not always Nodes.
                    importSourceTab = importReturnTab,
                    // Nodes top-bar actions (user feedback 2026-12-04):
                    // the three buttons sit next to "+" in the fixed top
                    // bar; their triggers are the hoisted state above.
                    onServersLocate = { serversLocateNonce++ },
                    serversLocateEnabled = serversLocateEnabled,
                    onServersTestLatency = { serversOneTapLatencyNonce++ },
                    onServersTestDownload = {
                        serversDownloadNonce++
                    },
                    onServersOpenSpeedTestSettings = openSpeedTestSettings,
                    downloadGroupProgress = downloadGroupProgress,
                    onServersStopDownload = ::stopGroupDownload,
                    latencyGroupRunning = latencyGroupJob?.isActive == true,
                    onServersStopLatency = ::stopGroupLatency,
                    serversActionsEnabled = serversActionsEnabled,
                ) { padding ->
                    // P3-A: shared-element root. The scopes are passed into
                    // the screens that own a shared pair (Home, NodeDetail,
                    // Custom/DefaultRules, RuleSourceDetail); other screens
                    // ignore them. See sharedElementOrSelf above.
                    SharedTransitionLayout {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = pageTransitionSpec,
                        label = "page-transition",
                    ) { targetScreen ->
                    when (targetScreen) {
                        AppScreen.Permission -> PermissionScreen(
                            padding = padding,
                            granted = vpnPermissionGranted,
                            onGrant = ::requestVpnPermission,
                            onClose = ::onBack,
                        )

                        AppScreen.Home -> HomeScreen(
                            padding = padding,
                            listState = homeListState,
                            connectionStatus = connectionStatus,
                            vpnSnapshot = vpnSnapshot,
                            // The Rules page's global switch overrides routing (see XrayVpnService).
                            proxyMode = if (appSettings.globalProxyEnabled) ProxyMode.Global else proxyMode,
                            currentServer = homeDisplayedServer,
                            coreVersion = xraySnapshot.version,
                            latencyTesting = homeDisplayedServer?.id?.let { latencyTestInFlight[it] == true } == true,
                            latencyProvisional = homeDisplayedServer?.id?.let { latencyProvisionalIds[it] == true } == true,
                            onToggleConnection = { toggleCore(selectedServer) },
                            onRetestLatency = {
                                homeDisplayedServer?.id?.let(::testServerLatency)
                                if (connectionStatus == ConnectionStatus.Connected) {
                                    VpnServiceController.refreshSpeedMeasurement(context)
                                }
                            },
                            // F5: "use the fastest" — the app's own
                            // recommendation, not a manual node pick: it
                            // must NOT pause "switch when better" (A5).
                            // The home offer row only mounts while
                            // auto-select is off (where the pause is a
                            // no-op anyway). Tapping a node row or
                            // the detail page's connect button still
                            // pauses — those are real manual picks.
                            onSwitchToFastest = { id ->
                                servers.firstOrNull { it.id == id }?.let { connectOrSwitchServer(it, navigateHomeAfterStart = true) }
                            },
                            onOpenStats = { navigateSecondary(AppScreen.Stats) },
                            // W3 simplify/home: mode changes go through
                            // updateProxyMode (reconnects a running VPN).
                            onSelectProxyMode = ::updateProxyMode,
                            // TOP-1 Smart Routing: rule switches go through
                            // the same toggle the Rules page uses (it also
                            // downloads a list that was never fetched); the
                            // DNS switch flips System <-> Remote and
                            // reconnects a running VPN like Settings does.
                            // Custom DNS is guarded in the sheet itself.
                            onToggleRuleSource = ::toggleRuleSourceEnabled,
                            onSetDnsDirect = { direct ->
                                updateDnsSettings(if (direct) AppDnsMode.System else AppDnsMode.Remote, "")
                            },
                            onOpenRules = {
                                goToMain(MainTab.Settings)
                                navigateSecondary(AppScreen.Rules)
                            },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            sharedKeyPrefix = "home",
                        )

                        AppScreen.Servers -> ServersScreen(
                            padding = padding,
                            sections = serverSections,
                            currentGroupId = currentServerGroupId,
                            onSelectGroup = { currentServerGroupId = it },
                            selectedServerId = selectedServerId,
                            // Tapping a node switches at once (user
                            // feedback 2026-12-04): no staging, no
                            // "待切换节点" banner, no second tap. While
                            // connected and the tap is not the active
                            // node, the same connectOrSwitchServer path
                            // the banner used to run on the second tap
                            // runs now — including the "正在切换到…"
                            // transient and the trip back Home. While
                            // disconnected (or tapping the active node)
                            // this stays a plain selection: the power
                            // button connects to the selected node. A
                            // second tap mid-switch is a true no-op: the
                            // first tap already moved the status to
                            // Disconnecting, so nothing runs — not even
                            // the selection move (it used to flash the
                            // later-tapped node until activeServerId was
                            // written back on reconnect).
                            onSelectServer = { id ->
                                // T2-2: treat Connecting like Disconnecting —
                                // a tap on another node while a connection is
                                // in flight must be a no-op. Before this, the
                                // tap moved the selection to the new node and
                                // set manualPaused=true (via
                                // stopAutoSelectForManualChoice below), but
                                // connectOrSwitchServer only runs when
                                // Connected, so the in-flight connection
                                // completed and the selection snapped back —
                                // leaving a spurious manual pause behind.
                                // See canSelectServerNow.
                                if (!canSelectServerNow(connectionStatus)) return@ServersScreen
                                stopAutoSelectForManualChoice(id)
                                selectServerForUi(id)
                                if (connectionStatus == ConnectionStatus.Connected) {
                                    val server = servers.firstOrNull { it.id == id }
                                    val activeId = vpnSnapshot.activeServerId
                                    if (server != null && !activeId.isNullOrBlank() && id != activeId) {
                                        connectOrSwitchServer(server, navigateHomeAfterStart = true)
                                    }
                                }
                            },
                            onOpenServerDetail = ::openNodeDetailForServer,
                            latencyTestingIds = latencyTestInFlight.keys,
                            latencyProvisionalIds = latencyProvisionalIds.keys,
                            onTestLatency = ::testServerLatency,
                            onTestGroupLatency = ::testGroupLatency,
                            downloadGroupId = downloadGroupId,
                            speedTestSizeMb = appSettings.speedTestSizeMb,
                            serversLoading = false,
                            onTestGroupDownload = ::testGroupDownload,
                            // Top-bar action triggers (hoisted state above):
                            // locate / one-tap latency / direct download
                            // run all arrive as nonces.
                            locateNonce = serversLocateNonce,
                            oneTapLatencyNonce = serversOneTapLatencyNonce,
                            downloadTestNonce = serversDownloadNonce,
                            speedTestScope = appSettings.speedTestScope,
                            hideTimeoutProxies = appSettings.hideTimeoutProxies,
                            freshMs = com.mallocgfw.app.model.AutoSelectEngine.freshMs(appSettings.autoSelect),
                            latencyProgress = latencyRunProgress,
                            // P3 merge wiring: threads the shared-transition scopes into
                            // ServersScreen -> ServerGridCard ("servers"
                            // prefix matches nodeDetailSharedPrefix on the detail side).
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            sharedKeyPrefix = "servers",
                        )

                        AppScreen.AutoSelect -> {
                            if (showSpeedTestOptions) {
                                SpeedTestOptionsDialog(
                                    sizeMb = appSettings.speedTestSizeMb,
                                    server = appSettings.speedTestServer,
                                    onDismiss = { showSpeedTestOptions = false },
                                    onSave = { size, server ->
                                        showSpeedTestOptions = false
                                        AppController.edit { StateOps.setSpeedTestOptions(it, size, server) }
                                    },
                                )
                            }
                            AutoSelectScreen(
                            padding = padding,
                            appSettings = appSettings,
                            servers = servers,
                            groups = AppController.observed().serverGroups,
                            currentNode = servers.firstOrNull { it.id == (vpnSnapshot.activeServerId ?: selectedServerId) },
                            connectionStatus = connectionStatus,
                            onBack = ::onBack,
                            onChange = ::updateAutoSelect,
                            onToggle = ::toggleAutoSelect,
                            onCheckNow = ::autoSelectCheckNow,
                        )
                        }

                        AppScreen.Rules -> RulesScreen(
                            padding = padding,
                            listState = rulesListState,
                            ruleSources = ruleSources,
                            geoDataSnapshot = geoDataSnapshot,
                            geoDataUpdating = geoDataUpdating,
                            geoDataUpdatedNotice = geoDataUpdatedNotice,
                            geoRoutingRegion = appSettings.geoRoutingRegion,
                            globalProxyEnabled = appSettings.globalProxyEnabled,
                            ruleMessage = ruleMessage,
                            onGlobalProxyChange = ::updateGlobalProxyEnabled,
                            onGeoRoutingRegionChange = ::updateGeoRoutingRegion,
                            onRefreshGeoData = ::refreshGeoData,
                            onToggleEnabled = ::toggleRuleSourceEnabled,
                            onOpenCustomRules = { navigateSecondary(AppScreen.CustomRules) },
                            onOpenDefaultRules = { navigateSecondary(AppScreen.DefaultRules) },
                            ruleAnalysisInFlight = ruleAnalysisInFlight,
                            ruleAnalysisShowing = ruleAnalysisReport != null,
                            perAppEnabled = proxyMode == ProxyMode.PerApp,
                            perAppBypassCount = if (appSettings.bypassAppsEnabled && proxyMode != ProxyMode.PerApp) appSettings.bypassApps.size else 0,
                            streamingRoutingEnabled = appSettings.streamingRoutingEnabled,
                            onOpenPerApp = { navigateSecondary(AppScreen.PerApp) },
                            onOpenMediaRouting = { navigateSecondary(AppScreen.MediaRouting) },
                            onOpenTopRule = {
                                ruleEditorSourceId = RuleSourceManager.TOP_RULE_ID
                                ruleEditorKind = RuleSourceKind.LocalText
                                navigateSecondary(AppScreen.AddRuleSource)
                            },
                            onAnalyzeRules = {
                                if (!ruleAnalysisInFlight) {
                                    ruleAnalysisInFlight = true
                                    scope.launch {
                                        try {
                                            ruleAnalysisReport = RuleAnalysisCollector.collect(context.applicationContext)
                                        } catch (error: kotlinx.coroutines.CancellationException) {
                                            throw error
                                        } catch (error: Exception) {
                                            android.util.Log.w("RuleAnalysis", "Rule analysis failed", error)
                                            ruleMessage = tr("规则分析失败：", "Rule analysis failed: ", "Ошибка анализа правил: ") + (error.message ?: error.javaClass.simpleName)
                                        } finally {
                                            ruleAnalysisInFlight = false
                                        }
                                    }
                                }
                            },
                        )

                        AppScreen.NodeDetail -> NodeDetailScreen(
                            padding = padding,
                            server = selectedServer,
                            group = selectedServerGroup,
                            preProxyNode = servers.firstOrNull { it.id == selectedServer?.preProxyNodeId },
                            fallbackNode = servers.firstOrNull { it.id == selectedServer?.fallbackNodeId },
                            canSelectPreProxy = selectedServer?.let(ManualNodeFactory::supportsPreProxy) == true,
                            // A node run by the compatibility core can be a hop but can't use one.
                            preProxyUnsupported = selectedServer?.let { node ->
                                ManualNodeFactory.isRunnable(node) && !ManualNodeFactory.supportsPreProxy(node)
                            } == true,
                            canSelectFallback = selectedServer?.let(ManualNodeFactory::isRunnable) == true,
                            connectionStatus = connectionStatus,
                            activeServerId = vpnSnapshot.activeServerId,
                            runtimeMessage = runtimeMessage,
                            onBack = ::onBack,
                            onConnect = {
                                stopAutoSelectForManualChoice(selectedServer?.id)
                                connectOrSwitchServer(selectedServer, navigateHomeAfterStart = true)
                            },
                            onTestDownload = { selectedServer?.id?.let(::testNodeDownload) },
                            downloadTesting = selectedServer?.id?.let { downloadTestInFlight[it] == true } == true,
                            onTestLatency = { selectedServer?.id?.let(::testServerLatency) },
                            latencyTesting = selectedServer?.id?.let { latencyTestInFlight[it] == true } == true,
                            onOpenPreProxyPicker = { selectedServer?.id?.let(::openPreProxyPicker) },
                            onOpenFallbackPicker = { selectedServer?.id?.let(::openFallbackNodePicker) },
                            onEditLocalNode = { selectedServer?.id?.let(::openLocalNodeEditor) },
                            onDeleteNode = ::removeServerNode,
                            onDeleteGroup = ::removeSubscriptionGroup,
                            onToggleFavorite = { id ->
                                AppController.edit { StateOps.toggleFavorite(it, id) }
                            },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            sharedKeyPrefix = nodeDetailSharedPrefix,
                        )

                        AppScreen.Import -> ImportScreen(
                            padding = padding,
                            input = importInput,
                            recentImports = recentImports,
                            importInFlight = importInFlight,
                            errorMessage = importError,
                            onInputChange = { importInput = it },
                            onOpenFile = { fileLauncher.launch(arrayOf("*/*")) },
                            onOpenConfirm = {
                                // C5: single-flight — the button disables
                                // on recomposition, but two fast taps can
                                // both land before it recomposes and launch
                                // two coroutines. The check-and-set runs
                                // synchronously on the main thread, so the
                                // second tap sees the flag and returns.
                                if (importInFlight) return@ImportScreen
                                importInFlight = true
                                scope.launch {
                                    try {
                                        val submittedInput = importInput
                                        importError = null
                                        pendingImport = null
                                        // Batch subscription import (FlClash
                                        // importFromUrl de-dupe): every
                                        // non-blank line an http(s) subscription
                                        // URL. Fetch-first (C1/C2) — an http(s)
                                        // URL is a subscription, even with
                                        // userInfo or a fragment; ImportParser
                                        // fetches it and never turns it into a
                                        // single HTTP node. A line shaped like
                                        // a single HTTP node
                                        // (looksLikeHttpProxyShareLink — bare
                                        // host:port, no path) is NOT a batch
                                        // URL: the batch gate would fetch it and
                                        // hang, so it falls through to the
                                        // single-preview flow, which parses it
                                        // as a node. Anything else keeps the
                                        // single-preview confirm flow.
                                        val batchUrls = submittedInput.lines()
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() }
                                            .takeIf { lines ->
                                                lines.size >= 2 && lines.all { line ->
                                                    (line.startsWith("http://") || line.startsWith("https://")) &&
                                                        !ImportParser.looksLikeHttpProxyShareLink(line)
                                                }
                                            }
                                        if (batchUrls != null) {
                                            // C4: clear the pasted text only
                                            // when the batch imported something —
                                            // on total failure the input stays
                                            // in the box so it can be checked or
                                            // tried again (same rule as
                                            // importFromLink above).
                                            if (importBatchSubscriptions(batchUrls)) importInput = ""
                                        } else {
                                            runCatching { ImportParser.buildPreview(submittedInput) }
                                                .onSuccess {
                                                    pendingImport = it
                                                    importInput = ""
                                                    navigateSecondary(AppScreen.ConfirmImport)
                                                }
                                                .onFailure { importError = it.message ?: "导入失败，请检查链接格式。" }
                                        }
                                    } finally {
                                        importInFlight = false
                                    }
                                }
                            },
                        )

                        AppScreen.ConfirmImport -> ConfirmImportScreen(
                            padding = padding,
                            preview = pendingImport,
                            onConfirm = {
                                // B-F1: consume the preview FIRST — clear
                                // pendingImport before applying/navigating,
                                // so the confirm page can never be re-entered
                                // with a stale preview (Back used to pop the
                                // pushed Subscriptions page back onto this
                                // screen and the same import could be
                                // submitted again). The landing is a main tab
                                // (goToMain clears the back stack), matching
                                // the batch-import path; see
                                // resolveImportConfirm.
                                val previewToApply = pendingImport
                                pendingImport = null
                                previewToApply?.let {
                                    val applyResult = applyImport(it)
                                    applyResult.message?.let { message -> subscriptionMessage = message }
                                    val resolution = resolveImportConfirm(it.group.type)
                                    // Single nodes land in Local: show them in Settings →
                                    // 手动节点, not the subscription list (Local no longer
                                    // renders on the Nodes page).
                                    goToMain(resolution.landingTab)
                                    if (resolution.openManualNodes) {
                                        navigateSecondary(AppScreen.ManualNodes)
                                    }
                                    applyResult.reconnectServer?.let { reconnectServer ->
                                        reconnectVpnForSettingsChange(
                                            server = reconnectServer,
                                            message = "订阅已更新，正在重新连接当前线路…",
                                        )
                                    }
                                }
                            },
                            onImportOnly = { goToMain(MainTab.Import) },
                        )

                        AppScreen.Subscriptions -> SubscriptionsScreen(
                            padding = padding,
                            subscriptions = subscriptions,
                            message = subscriptionMessage,
                            refreshingIds = subscriptionRefreshInFlight.keys,
                            onRefresh = ::refreshSubscription,
                            onOpenWebPage = { url ->
                                runCatching { uriHandler.openUri(url) }
                                    .onFailure { subscriptionMessage = tr("没有可以打开链接的浏览器。", "No browser available to open the link.", "Нет браузера, чтобы открыть ссылку.") }
                            },
                            onSetAutoUpdate = { subscriptionId, enabled ->
                                val subscription = subscriptions.firstOrNull { it.id == subscriptionId } ?: return@SubscriptionsScreen
                                AppController.edit { StateOps.setSubscriptionAutoUpdate(it, subscriptionId, enabled) }
                                    ?: return@SubscriptionsScreen
                                subscriptionMessage = if (enabled) {
                                        tr("已恢复刷新：${subscription.name} 会在手动刷新和每日同步时重新拉取节点。", "Refresh resumed: ${subscription.name} will be fetched again on manual refresh and the daily sync.", "Обновление возобновлено: ${subscription.name} снова будет загружаться при ручном обновлении и ежедневной синхронизации.")
                                    } else {
                                        tr("已设为快照：${subscription.name} 的现有节点会保留，手动刷新和每日同步都不再拉取这个链接。", "Set as a snapshot: ${subscription.name} keeps its current nodes, and neither manual refresh nor the daily sync fetches this link again.", "Сделано снимком: ${subscription.name} сохраняет текущие узлы, ни ручное обновление, ни ежедневная синхронизация больше не загружают эту ссылку.")
                                    }
                            },
                            // The 配置 tab is a tab root: no back button
                            // there (the tab bar is the way out). Reached
                            // from Home or the import flow it keeps ::onBack.
                            onBack = if (mainTab == MainTab.Subscriptions) null else ::onBack,
                            onOpenSettings = { navigateSecondary(AppScreen.Settings) },
                            onDelete = ::removeSubscriptionGroup,
                            // W4 item 6: the active subscription is the one
                            // holding the selected node; the screen reveals
                            // it on entry (FlClash _revealSelected).
                            activeSubscriptionId = selectedServer?.groupId,
                            onRefreshAll = ::refreshAllSubscriptions,
                            // Per-item failures of the last "全部同步" batch;
                            // the banner opens them on tap.
                            refreshFailures = refreshFailures,
                            lastRefreshAllAtMs = lastRefreshAllAtMs,
                            onAdd = { importReturnTab = MainTab.Subscriptions; navigateSecondary(AppScreen.Import) },
                            onGetDeleteUsages = ::subscriptionDeleteUsages,
                            onOpenOverride = { subscriptionId ->
                                selectedOverrideSubscriptionId = subscriptionId
                                navigateSecondary(AppScreen.SubscriptionOverride)
                            },
                            // b2: manual drag order commits on release.
                            onReorderSubscriptions = { ids ->
                                AppController.edit { StateOps.reorderSubscriptions(it, ids) }
                            },
                        )

                        // Per-subscription config override editor (a3).
                        // Saving reconnects when the VPN is running on this
                        // subscription's node, so the patch takes effect at
                        // once; otherwise it applies from the next connect.
                        AppScreen.SubscriptionOverride -> {
                            val target = subscriptions.firstOrNull { it.id == selectedOverrideSubscriptionId }
                            if (target != null) {
                                SubscriptionOverrideScreen(
                                    padding = padding,
                                    subscription = target,
                                    onBack = ::onBack,
                                    onSave = { fragment ->
                                        AppController.edit { state ->
                                            StateOps.setSubscriptionConfigOverride(state, target.id, fragment)
                                        } ?: return@SubscriptionOverrideScreen
                                        val connected = servers.firstOrNull { it.id == vpnSnapshot.activeServerId }
                                        if (connectionStatus == ConnectionStatus.Connected && connected?.groupId == target.id) {
                                            reconnectVpnForSettingsChange(
                                                connected,
                                                tr("配置覆写已保存，正在重新连接以生效…", "Config override saved. Reconnecting to apply it…", "Переопределение сохранено. Переподключение для применения…"),
                                            )
                                        } else {
                                            subscriptionMessage = tr("配置覆写已保存，下次连接时生效。", "Config override saved. It applies from the next connection.", "Переопределение сохранено. Вступит в силу со следующего подключения.")
                                        }
                                        onBack()
                                    },
                                )
                            }
                        }

                        AppScreen.PerApp -> PerAppScreen(
                            lockdownActive = VpnServiceController.manualDisconnectBlocked(),
                            globalProxyEnabled = appSettings.globalProxyEnabled,
                            padding = padding,
                            proxyMode = proxyMode,
                            search = perAppSearch,
                            apps = protectedApps,
                            hasPendingChanges = pendingProtectedAppsApply,
                            applyEnabled = (proxyMode == ProxyMode.PerApp || appSettings.bypassAppsEnabled) &&
                                pendingProtectedAppsApply &&
                                connectionStatus == ConnectionStatus.Connected,
                            bypassMode = appSettings.bypassAppsEnabled && proxyMode != ProxyMode.PerApp,
                            bypassApps = appSettings.bypassApps.toSet(),
                            onBypassModeChange = ::setBypassAppsMode,
                            onToggleBypassApp = ::toggleBypassApp,
                            onBack = ::onBack,
                            onModeChange = ::updateProxyMode,
                            onSearchChange = { perAppSearch = it },
                            onToggleApp = ::updateProtectedAppEnabled,
                            onSetApps = ::setProtectedAppsEnabled,
                            onApplyChanges = ::applyProtectedAppsSelection,
                            serverNames = servers.associate { it.id to it.name },
                            onOpenApp = { appId ->
                                selectedPerAppId = appId
                                navigateSecondary(AppScreen.PerAppNodePicker)
                            },
                        )

                        AppScreen.PerAppNodePicker -> PerAppNodePickerScreen(
                            padding = padding,
                            app = protectedApps.firstOrNull { it.id == selectedPerAppId },
                            currentServer = mediaRoutingDefaultServer,
                            groups = serverGroups.filter { it.type == ServerGroupType.Local || it.type == ServerGroupType.Subscription },
                            servers = servers.toList(),
                            onBack = ::onBack,
                            onSelect = { enabled, serverId ->
                                updateProtectedAppRoute(selectedPerAppId, enabled, serverId)
                                onBack()
                            },
                        )

                        AppScreen.Diagnostics -> DiagnosticsScreen(
                            padding = padding,
                            steps = diagnostics,
                            connectionStatus = connectionStatus,
                            onBack = ::onBack,
                            onRerun = ::rerunDiagnostics,
                            onChangeServer = { goToMain(MainTab.Servers) },
                            onCopySummary = { navigateSecondary(AppScreen.Settings) },
                        )

                        AppScreen.Settings -> SettingsScreen(
                            padding = padding,
                            onBack = ::onBack,
                            onOpenGeneral = { navigateSecondary(AppScreen.SettingsGeneral) },
                            onOpenAdvanced = { navigateSecondary(AppScreen.SettingsAdvanced) },
                            onViewLogs = ::openLogViewer,
                            onOpenRequestLog = ::openRequestLog,
                            // Apple redo: backup / reset are sub-pages
                            // now; the root rows only navigate there.
                            onOpenBackup = { navigateSecondary(AppScreen.SettingsBackup) },
                            onOpenReset = { navigateSecondary(AppScreen.SettingsReset) },
                        )

                        AppScreen.SettingsGeneral -> GeneralSettingsScreen(
                            onOpenSystemVpnSettings = {
                                // No API turns Always-on VPN on; the system page does.
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }.onFailure {
                                    settingsMessage = tr(
                                        "无法打开系统 VPN 设置，请在系统设置中搜索“VPN”。",
                                        "Couldn't open system VPN settings. Search for \"VPN\" in system settings.",
                                        "Не удалось открыть настройки VPN. Найдите «VPN» в настройках системы.",
                                    )
                                }
                            },
                            padding = padding,
                            settings = appSettings,
                            lightThemeEnabled = lightTheme,
                            appVersion = APP_DISPLAY_VERSION,
                            updateBadge = updateBadge,
                            message = settingsMessage,
                            onBack = ::onBack,
                            onLanguageChange = ::updateLanguage,
                            onToggleTheme = ::toggleThemeMode,
                            onOpenAbout = { navigateSecondary(AppScreen.About) },
                            // ONE-HUNK wiring for the flclash-settings move:
                            // the auto-select row now lives in General and
                            // re-uses the existing AutoSelect route (already
                            // reached from the Nodes page, which the parallel
                            // flclash-nodes agent is removing it from).
                            onOpenAutoSelect = { navigateSecondary(AppScreen.AutoSelect) },
                            // IA regroup 2026-12-05: Wi-Fi rules and the
                            // quick-settings tile rows moved from Advanced
                            // to General (connection behaviour / system
                            // integration); same destinations as before.
                            onOpenWifiRules = { navigateSecondary(AppScreen.WifiRules) },
                            onAddQuickSettingsTile = ::requestQuickSettingsTile,
                            onDelayTestChange = ::updateDelayTestSettings,
                            onAutoConnectChange = { enabled -> AppController.edit { StateOps.setAutoConnectOnLaunch(it, enabled) } },
                            onOpenSpeedTest = { showSettingsSpeedTestDialog = true },
                            onHideTimeoutChange = { hide -> AppController.edit { StateOps.setHideTimeoutProxies(it, hide) } },
                            scrollToItemKey = settingsGeneralScrollTarget,
                            onScrollTargetConsumed = { settingsGeneralScrollTarget = null },
                        )

                        AppScreen.SettingsAdvanced -> AdvancedSettingsScreen(
                            padding = padding,
                            settings = appSettings,
                            coreVersion = xraySnapshot.version,
                            coreAbi = xraySnapshot.abi,
                            coreStatus = xraySnapshot.status,
                            systemVersion = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                            appVersion = APP_DISPLAY_VERSION,
                            syncInFlight = syncInFlight,
                            mcpRunning = mcpStatus.running,
                            message = settingsMessage,
                            onBack = ::onBack,
                            onSyncNow = ::syncAllResources,
                            onOpenRules = { navigateSecondary(AppScreen.Rules) },
                            onOpenPerApp = { navigateSecondary(AppScreen.PerApp) },
                            onDnsChange = ::updateDnsSettings,
                            onOpenDiagnostics = { navigateSecondary(AppScreen.Diagnostics) },
                            onOpenPermission = { navigateSecondary(AppScreen.Permission) },
                            onOpenTailscale = { navigateSecondary(AppScreen.Tailscale) },
                            onOpenMcp = { navigateSecondary(AppScreen.Mcp) },
                            onExportBackup = {
                                runCatching { backupExportLauncher.launch(com.mallocgfw.app.model.ConfigBackup.fileName(System.currentTimeMillis())) }
                                    .onFailure { settingsMessage = tr("无法打开文件选择器。", "Couldn't open the file picker.", "Не удалось открыть выбор файла.") }
                            },
                            onImportBackup = { pickBackupFile() },
                            onSaveWebDavConfig = ::saveWebDavConfig,
                            onClearWebDav = ::clearWebDavConfig,
                            onToggleWebDavAutoBackup = ::setWebDavAutoBackup,
                            onTestWebDav = ::testWebDavConnection,
                            onBackupToWebDav = ::backupToWebDav,
                            onRestoreFromWebDav = ::restoreFromWebDav,
                            manualNodeCount = servers.count { it.groupId == ImportParser.LOCAL_GROUP_ID },
                            onOpenManualNodes = { navigateSecondary(AppScreen.ManualNodes) },
                            onOpenCustomConfig = { navigateSecondary(AppScreen.CustomConfig) },
                            onOpenConfigPreview = { navigateSecondary(AppScreen.ConfigPreview) },
                            onOpenDeveloper = { navigateSecondary(AppScreen.Developer) },
                            proxyMode = proxyMode,
                            onSelectProxyMode = ::updateProxyMode,
                            // KeepTop moved here from the Nodes page footer
                            // (user decision 2026-12-04): the same StateOps
                            // value the footer switch wrote — no second
                            // copy. updateKeepTop reconnects a running VPN
                            // so the new pool applies at once.
                            keepTopCount = appSettings.keepTopCount,
                            keepTopPoolSize = keepTopPoolSize,
                            vpnConnected = connectionStatus == ConnectionStatus.Connected,
                            // Retest is the footer's path: a batch latency
                            // run over all subscription nodes (a manual run
                            // always tests the full set — 问题四);
                            // Local/manual nodes are excluded, as on the
                            // Nodes page. No results panel arms here — the
                            // panel lives on the Nodes page; the run still
                            // refreshes the pool data for the next connect.
                            // T2-1: a single download test also blocks the
                            // KeepTop retest (it holds the probe lock too);
                            // latency and group downloads were already
                            // covered. See speedTestBlocker.
                            keepTopRetestEnabled = servers.any { it.groupId != ImportParser.LOCAL_GROUP_ID } && latencyTestInFlight.isEmpty() && downloadGroupId == null && downloadTestInFlight.isEmpty(),
                            onRetestKeepTop = {
                                val ids = servers.filter { it.groupId != ImportParser.LOCAL_GROUP_ID }.map { it.id }
                                if (ids.isNotEmpty()) testGroupLatency(ids)
                            },
                            onExportSettingsAnonymized = {
                                runCatching { settingsExportLauncher.launch(com.mallocgfw.app.model.ConfigBackup.settingsFileName(System.currentTimeMillis())) }
                                    .onFailure { settingsMessage = tr("无法打开文件选择器。", "Couldn't open the file picker.", "Не удалось открыть выбор файла.") }
                            },
                            onImportSettingsAnonymized = { pickSettingsImportFile() },
                        )

                        AppScreen.SettingsBackup -> BackupSettingsScreen(
                            padding = padding,
                            onBack = ::onBack,
                            // The full-backup export the Settings root
                            // used to fire inline (same runCatching block,
                            // moved verbatim); restore reuses pickBackupFile.
                            onExportBackup = {
                                runCatching { backupExportLauncher.launch(com.mallocgfw.app.model.ConfigBackup.fileName(System.currentTimeMillis())) }
                                    .onFailure { settingsMessage = tr("无法打开文件选择器。", "Couldn't open the file picker.", "Не удалось открыть выбор файла.") }
                            },
                            onImportBackup = { pickBackupFile() },
                        )

                        AppScreen.SettingsReset -> ResetSettingsScreen(
                            padding = padding,
                            onBack = ::onBack,
                            onResetSettings = ::resetAllSettings,
                        )

                        AppScreen.CustomConfig -> CustomConfigScreen(
                            padding = padding,
                            settings = appSettings,
                            connected = connectionStatus == ConnectionStatus.Connected,
                            onBack = ::onBack,
                            onSave = ::updateCustomConfig,
                            onRestoreGenerated = ::restoreGeneratedConfig,
                        )

                        AppScreen.ConfigPreview -> ConfigPreviewScreen(
                            padding = padding,
                            onBack = ::onBack,
                        )

                        // b4: Developer screen — the mode switch and the log
                        // level selector, the level's only entry since the
                        // settings subtraction (#14); see updateLogLevel
                        // for the reconnect behaviour.
                        AppScreen.Developer -> DeveloperScreen(
                            padding = padding,
                            developerMode = appSettings.developerMode,
                            logLevel = appSettings.logLevel,
                            onBack = ::onBack,
                            onToggleDeveloperMode = { enabled ->
                                AppController.edit { StateOps.setDeveloperMode(it, enabled) }
                            },
                            onSelectLogLevel = ::updateLogLevel,
                        )

                        AppScreen.About -> AboutScreen(
                            padding = padding,
                            appVersion = APP_DISPLAY_VERSION,
                            coreVersion = xraySnapshot.version,
                            systemVersion = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                            updateBadge = updateBadge,
                            onBack = ::onBack,
                            onOpenUpdates = ::openUpdateScreen,
                            onOpenLicenses = { navigateSecondary(AppScreen.OpenSourceLicenses) },
                            onOpenFailed = {
                                runtimeMessage = tr("没有可以打开链接的浏览器。", "No browser available to open the link.", "Нет браузера, чтобы открыть ссылку.")
                            },
                            onDeveloperModeEnabled = ::enableDeveloperMode,
                        )

                        AppScreen.Tailscale -> TailscaleScreen(
                            padding = padding,
                            settings = appSettings,
                            snapshot = tailscaleSnapshot,
                            onBack = ::onBack,
                            onEnabledChange = { enabled ->
                                val next = StateOps.setTailscaleEnabled(currentPersistedState(), enabled).settings
                                if (!enabled) {
                                    appSettings = next
                                    scope.launch {
                                        TailscaleRuntimeManager.stopNow(context)
                                        runtimeMessage = "Tailscale 已关闭。"
                                        reconnectForTailscaleChange("Tailscale 已关闭，正在重新加载分流…")
                                    }
                                } else {
                                    appSettings = next
                                    connectTailscale(next.tailscaleAuthKey)
                                }
                            },
                            onAuthKeyChange = { authKey ->
                                appSettings = appSettings.copy(tailscaleAuthKey = authKey)
                            },
                            onConnect = ::connectTailscale,
                            onRefresh = {
                                scope.launch {
                                    TailscaleRuntimeManager.refresh(context)
                                        .onFailure { error -> runtimeMessage = error.message ?: "无法刷新 Tailscale 状态。" }
                                }
                            },
                            onSubnetRoutesChange = { routes ->
                                val normalizedRoutes = routes
                                    .mapNotNull(::normalizePrivateTailscaleSubnet)
                                    .distinct()
                                val advertisedRoutes = tailscaleSnapshot.peers
                                    .flatMap { it.routes }
                                    .mapNotNull(::normalizePrivateTailscaleSubnet)
                                    .toSet()
                                val previousEffectiveRoutes = appSettings.tailscaleSubnetRoutes
                                    .mapNotNull(::normalizePrivateTailscaleSubnet)
                                    .filter { it in advertisedRoutes }
                                    .toSet()
                                val nextEffectiveRoutes = normalizedRoutes
                                    .filter { it in advertisedRoutes }
                                    .toSet()
                                AppController.edit { StateOps.setTailscaleSubnets(it, normalizedRoutes) }
                                val message = when {
                                    normalizedRoutes.isEmpty() -> "已关闭 Tailscale 子网访问。"
                                    nextEffectiveRoutes.isEmpty() -> "子网设置已保存，当前 Tailnet 尚未公布对应路由。"
                                    else -> tr("已启用子网：${nextEffectiveRoutes.joinToString()}", "Subnets enabled: ${nextEffectiveRoutes.joinToString()}", "Включены подсети: ${nextEffectiveRoutes.joinToString()}")
                                }
                                runtimeMessage = message
                                if (previousEffectiveRoutes != nextEffectiveRoutes) {
                                    reconnectForTailscaleChange("Tailscale 子网设置已变更，正在重新加载分流…")
                                }
                            },
                            onExitNodeChange = { nodeId ->
                                val previousNodeId = appSettings.tailscaleExitNodeId
                                val targetNodeName = tailscaleSnapshot.peers
                                    .firstOrNull { it.id == nodeId }
                                    ?.let { peer -> peer.name.ifBlank { peer.dnsName } }
                                AppController.edit { StateOps.setTailscaleExitNode(it, nodeId) }
                                scope.launch {
                                    TailscaleRuntimeManager.setExitNode(context, nodeId)
                                        .onSuccess {
                                            val successMessage = if (nodeId.isBlank()) {
                                                "已取消 Tailscale 出口节点。"
                                            } else {
                                                tr("已切换出口节点：${targetNodeName ?: "所选设备"}", "Exit node: ${targetNodeName ?: "the selected device"}", "Выходной узел: ${targetNodeName ?: "выбранное устройство"}")
                                            }
                                            runtimeMessage = successMessage
                                            // Xray only needs a config reload when
                                            // the fallback changes between normal
                                            // proxy and Tailscale. Switching from
                                            // one exit node to another is handled
                                            // entirely inside the live bridge.
                                            if (previousNodeId.isBlank() != nodeId.isBlank()) {
                                                reconnectForTailscaleChange("出口路由模式已变更，正在重新加载分流…")
                                            }
                                        }
                                        .onFailure { error ->
                                            AppController.edit { StateOps.setTailscaleExitNode(it, previousNodeId) }
                                            val failureMessage = error.message ?: "无法切换 Tailscale 出口节点。"
                                            runtimeMessage = failureMessage
                                        }
                                }
                            },
                            onLogout = {
                                scope.launch {
                                    TailscaleRuntimeManager.logout(context)
                                        .onSuccess {
                                            // D5: the device is gone
                                            // server-side, so the stored
                                            // auth key is dead — clear it,
                                            // or the next connect retries
                                            // with it and fails.
                                            appSettings = appSettings.copy(
                                                tailscaleEnabled = false,
                                                tailscaleExitNodeId = "",
                                                tailscaleAuthKey = "",
                                            )
                                            runtimeMessage = "已从 Tailscale 退出并移除此设备。"
                                            reconnectForTailscaleChange("Tailscale 已退出，正在重新加载分流…")
                                        }
                                        .onFailure { error -> runtimeMessage = error.message ?: "退出 Tailscale 失败。" }
                                }
                            },
                        )

                        AppScreen.OpenSourceLicenses -> OpenSourceLicensesScreen(
                            padding = padding,
                            onBack = ::onBack,
                        )

                        AppScreen.Mcp -> McpScreen(
                            padding = padding,
                            onBack = ::onBack,
                        )

                        AppScreen.Stats -> StatsScreen(
                            padding = padding,
                            onBack = ::onBack,
                            // P3 merge wiring: matches the HomeStatsCard shared element
                            // ("stats-home") so the card flies into this header.
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                        )

                        AppScreen.WifiRules -> WifiRulesScreen(
                            padding = padding,
                            onBack = ::onBack,
                        )

                        AppScreen.Update -> UpdateScreen(
                            padding = padding,
                            state = updateState,
                            currentVersionName = AppUpdateManager.currentVersionName(context),
                            currentVersionCode = AppUpdateManager.currentVersionCode(context),
                            onBack = ::onBack,
                            onCheck = { checkForUpdates(promptIfLatest = true) },
                            onDownload = ::downloadUpdateApk,
                            onInstall = ::installDownloadedUpdate,
                        )

                        AppScreen.LogViewer -> LogViewerScreen(
                            padding = padding,
                            logs = logViewerText,
                            onBack = ::onBack,
                            onRefresh = ::openLogViewer,
                        )

                        AppScreen.RequestLog -> RequestLogScreen(
                            padding = padding,
                            connectionStatus = connectionStatus,
                            accessLoggingEnabled = AppLogManager.recordsAccessLog(appSettings.logLevel),
                            onBack = ::onBack,
                        )

                        AppScreen.LocalNodeBuilder -> LocalNodeBuilderScreen(
                            padding = padding,
                            draft = localNodeDraft,
                            compatibilityWarning = localNodeCompatibilityWarning,
                            message = localNodeBuilderMessage,
                            editing = editingLocalNodeId != null,
                            onBack = ::onBack,
                            onDraftChange = {
                                localNodeDraft = it
                                localNodeBuilderMessage = null
                            },
                            onSave = ::saveLocalNodeDraft,
                        )

                        // Manual nodes (Local group), managed from Settings →
                        // 高级 → 手动节点. The Nodes page no longer renders
                        // Local; this list is the only place manual nodes
                        // are listed. Tap a row for the detail screen,
                        // which already owns edit/delete for Local nodes.
                        AppScreen.ManualNodes -> ManualNodesScreen(
                            padding = padding,
                            nodes = servers.filter { it.groupId == ImportParser.LOCAL_GROUP_ID },
                            selectedServerId = selectedServerId,
                            latencyTestingIds = latencyTestInFlight.keys,
                            downloadTestingIds = downloadTestInFlight.keys,
                            onBack = ::onBack,
                            onAdd = ::openLocalNodeBuilder,
                            onOpenDetail = ::openNodeDetailForServer,
                            onTestLatency = ::testServerLatency,
                        )

                        AppScreen.QrScanner -> QrScannerScreen(
                            padding = padding,
                            onBack = ::onBack,
                            onDetected = { rawValue ->
                                importScannedCode(rawValue)
                            },
                            onScanError = { message ->
                                runtimeMessage = message
                            },
                            scanFailureNonce = qrScanFailureNonce,
                            scanFailureMessage = qrScanFailureMessage,
                        )

                        // Me is dismantled (simplify/nav, research §7.2):
                        // its rows now live under Settings (W2 wires the
                        // rows) and on the Nodes page (subscriptions entry).
                        AppScreen.MediaRouting -> MediaRoutingScreen(
                            padding = padding,
                            enabled = appSettings.streamingRoutingEnabled,
                            connectionStatus = connectionStatus,
                            hasPendingChanges = pendingStreamingRoutingApply,
                            services = StreamingMediaManager.services,
                            selections = appSettings.streamingSelections,
                            currentServer = mediaRoutingDefaultServer,
                            servers = servers.toList(),
                            onBack = ::onBack,
                            onEnabledChange = ::updateStreamingRoutingEnabled,
                            onApplyChanges = ::applyStreamingRoutingChanges,
                            onOpenService = { serviceId ->
                                selectedStreamingServiceId = serviceId
                                navigateSecondary(AppScreen.MediaRoutingNodePicker)
                            },
                            unappliedServiceIds = unappliedStreamingServices,
                        )

                        AppScreen.MediaRoutingNodePicker -> MediaRoutingNodePickerScreen(
                            padding = padding,
                            service = selectedStreamingService,
                            currentServer = mediaRoutingDefaultServer,
                            groups = serverGroups.filter { it.type == ServerGroupType.Local || it.type == ServerGroupType.Subscription },
                            servers = servers.toList(),
                            selectedServerId = appSettings.streamingSelections
                                .firstOrNull { it.serviceId == selectedStreamingService?.id }
                                ?.serverId
                                ?.takeIf { serverId -> serverId == StreamingMediaManager.DIRECT || servers.any { it.id == serverId } }
                                .orEmpty(),
                            onBack = ::onBack,
                            onSelect = { serverId ->
                                selectedStreamingService?.id?.let { serviceId ->
                                    updateStreamingServiceSelection(serviceId, serverId)
                                }
                                onBack()
                            },
                        )

                        AppScreen.PreProxyNodePicker -> PreProxyNodePickerScreen(
                            padding = padding,
                            mode = nodeLinkPickerMode,
                            autoSelectEnabled = appSettings.autoSelect.enabled,
                            server = servers.firstOrNull { it.id == preProxyPickerOwnerNodeId }
                                ?: selectedServer,
                            group = selectedServerGroup,
                            candidates = servers.filter { candidate ->
                                val ownerNodeId = preProxyPickerOwnerNodeId ?: selectedServerId
                                val ownerNode = servers.firstOrNull { it.id == ownerNodeId } ?: selectedServer
                                val ownerSupportsCurrentMode = when (nodeLinkPickerMode) {
                                    NodeLinkPickerMode.PreProxy -> ownerNode?.let(ManualNodeFactory::supportsPreProxy) == true
                                    NodeLinkPickerMode.Fallback -> ownerNode?.let { owner ->
                                        ManualNodeFactory.isRunnable(owner) &&
                                            NodeLatencyTester.supportsHeartbeatFallback(owner)
                                    } == true
                                }
                                // Any runnable node can be a hop or a fallback, compatibility-core ones included.
                                candidate.id != ownerNodeId &&
                                    ownerSupportsCurrentMode &&
                                    ManualNodeFactory.isRunnable(candidate)
                            },
                            selectedServerId = (
                                servers.firstOrNull { it.id == preProxyPickerOwnerNodeId }
                                    ?: selectedServer
                                )?.let { owner ->
                                    when (nodeLinkPickerMode) {
                                        NodeLinkPickerMode.PreProxy -> owner.preProxyNodeId
                                        NodeLinkPickerMode.Fallback -> owner.fallbackNodeId
                                    }
                                }.orEmpty(),
                            onBack = ::onBack,
                            onSelect = { targetNodeId ->
                                when (nodeLinkPickerMode) {
                                    NodeLinkPickerMode.PreProxy -> updateNodePreProxy(preProxyPickerOwnerNodeId ?: selectedServerId, targetNodeId)
                                    NodeLinkPickerMode.Fallback -> updateNodeFallback(preProxyPickerOwnerNodeId ?: selectedServerId, targetNodeId)
                                }
                                onBack()
                            },
                        )

                        AppScreen.CustomRules -> CustomRulesScreen(
                            padding = padding,
                            sources = ruleSources.filterNot { it.systemDefault || RuleSourceManager.isTopRule(it) },
                            selectedRuleSourceId = selectedRuleSourceId,
                            updatingIds = ruleUpdateInFlight.keys,
                            globalProxyEnabled = appSettings.globalProxyEnabled,
                            onBack = ::onBack,
                            // W4 item 7: tap goes straight to the editor
                            // (research §7.7: "点一条进编辑器"). The detail
                            // screen's refresh already lives on the card.
                            onSelectSource = { sourceId ->
                                selectedRuleSourceId = sourceId
                                ruleEditorSourceId = sourceId
                                ruleEditorKind = ruleSources.firstOrNull { it.id == sourceId }?.sourceKind
                                    ?: RuleSourceKind.RemoteUrl
                                navigateSecondary(AppScreen.AddRuleSource)
                            },
                            onToggleEnabled = ::toggleRuleSourceEnabled,
                            onRefreshSource = ::refreshRuleSource,
                            onAddTextSource = {
                                ruleEditorSourceId = null
                                ruleEditorKind = RuleSourceKind.LocalText
                                navigateSecondary(AppScreen.AddRuleSource)
                            },
                            onAddSource = {
                                ruleEditorSourceId = null
                                ruleEditorKind = RuleSourceKind.RemoteUrl
                                navigateSecondary(AppScreen.AddRuleSource)
                            },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            sharedKeyPrefix = "custom",
                        )

                        AppScreen.DefaultRules -> DefaultRulesScreen(
                            padding = padding,
                            sources = ruleSources.filter { it.systemDefault },
                            selectedRuleSourceId = selectedRuleSourceId,
                            updatingIds = ruleUpdateInFlight.keys,
                            region = appSettings.geoRoutingRegion,
                            globalProxyEnabled = appSettings.globalProxyEnabled,
                            onBack = ::onBack,
                            onSelectSource = { sourceId ->
                                selectedRuleSourceId = sourceId
                                ruleEditorSourceId = sourceId
                                ruleEditorKind = ruleSources.firstOrNull { it.id == sourceId }?.sourceKind
                                    ?: RuleSourceKind.RemoteUrl
                                navigateSecondary(AppScreen.AddRuleSource)
                            },
                            onToggleEnabled = ::toggleRuleSourceEnabled,
                            onRefreshSource = ::refreshRuleSource,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            sharedKeyPrefix = "default",
                        )

                        AppScreen.RuleSourceDetail -> RuleSourceDetailScreen(
                            padding = padding,
                            summary = ruleDetailSummary,
                            updating = selectedRuleSource?.id?.let { ruleUpdateInFlight[it] == true } == true,
                            message = ruleMessage,
                            onBack = ::onBack,
                            onRefresh = { selectedRuleSource?.id?.let(::refreshRuleSource) },
                            onEdit = {
                                ruleEditorSourceId = selectedRuleSource?.id
                                ruleEditorKind = selectedRuleSource?.sourceKind ?: RuleSourceKind.RemoteUrl
                                navigateSecondary(AppScreen.AddRuleSource)
                            },
                            onDelete = { selectedRuleSource?.id?.let(::deleteRuleSource) },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            sharedKeyPrefix = ruleDetailSharedPrefix,
                        )

                        AppScreen.AddRuleSource -> AddRuleSourceScreen(
                            padding = padding,
                            editingSource = ruleSources.firstOrNull { it.id == ruleEditorSourceId },
                            sourceKind = ruleEditorKind,
                            servers = servers,
                            onBack = ::onBack,
                            onSubmit = { name, content, type, sourceKind, policy ->
                                saveRuleSourceEdits(ruleEditorSourceId, name, content, type, sourceKind, policy)
                            },
                            // W4 item 7: onSubmit is now only reached by an
                            // exit auto-save (Hiddify autoSave.success); the
                            // confirmation is page state (runtimeMessage),
                            // never a floating notice.
                            onAutoSaved = {
                                runtimeMessage = tr("已自动保存", "Auto-saved", "Автосохранено")
                            },
                            // W4 item 7: delete moved into the editor — the
                            // detail screen is no longer on the list's path.
                            onDelete = {
                                val id = ruleEditorSourceId
                                val doomed = ruleSources.firstOrNull { source -> source.id == id }
                                if (id != null && doomed != null) {
                                    val backToRules = RuleSourceManager.isTopRule(doomed) || doomed.systemDefault
                                    deleteRuleSource(id)
                                    if (backToRules) navigateSecondary(AppScreen.Rules) else showCustomRulesAfterSave()
                                }
                            },
                            topPriority = ruleEditorSourceId == RuleSourceManager.TOP_RULE_ID,
                        )

                        else -> Unit
                    }
                    }
                    } // SharedTransitionLayout
                }
                }
            }

                ruleAnalysisReport?.takeIf { screen == AppScreen.Rules }?.let { report ->
                    RuleAnalysisReportOverlay(report = report, onDismiss = { ruleAnalysisReport = null })
                }

                if (blockingReconnectInFlight) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ModalScrimColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = Radius.XXLargeShape,
                        color = ModalSurfaceColor,
                        tonalElevation = 0.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 28.dp, vertical = Spacing.XXXLarge)
                                .widthIn(min = 220.dp, max = 280.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(
                                color = Primary,
                                strokeWidth = 3.dp,
                            )
                            Text(
                                text = uiText("正在重新连接"),
                                color = TextPrimary,
                                fontSize = TypeScale.SectionTitle,
                                lineHeight = TypeScale.SectionTitleLine,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = blockingReconnectMessage?.let { uiText(it) }
                                    ?: uiText(
                                        "正在重新连接 VPN 并应用新的流媒体分流设置，请稍候…",
                                        "Reconnecting VPN to apply changes. Please wait...",
                                    ),
                                color = TextSecondary,
                                fontSize = TypeScale.Body,
                                lineHeight = TypeScale.BodyLine,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            }
        }
    }
    }
}

/** How long a confirmation notice stays at the top of Settings / Rules. */
private const val NOTICE_VISIBLE_MS = 4_000L
private const val BLOCKING_RECONNECT_TIMEOUT_MS = 20_000L

/** D8: what saving a hand-written config did — the refusal reason (null when the save landed) and whether a reconnect actually started, so the screen's copy is decided by the real reconnect. */
internal data class CustomConfigSaveOutcome(val error: String?, val reconnected: Boolean)

/**
 * Tests running at once for a whole group. The probe process works through
 * one batch at a time anyway; more callers only make the queue longer, and
 * direct TCP probes are already capped inside the tester.
 */
private const val GROUP_LATENCY_WORKERS = 6

/** S1: the first sweep's timeout. Dead nodes burn only this long each;
 * nodes that time out get one retry at the settings timeout. */
private const val FIRST_PASS_TIMEOUT_SECONDS = 2

/**
 * 问题四 (2026-12-06, user decision): the node set for a MANUAL group
 * latency test is the full requested set — tapping 测延迟 tests every
 * node, like other clients. There is no 15-minute freshness window and
 * no "retest tested nodes" switch anymore (the S8 skip was removed):
 * how long ago a node was measured, or a future-dated stamp (B-F4),
 * never removes it from a manual run. This is a pure identity over the
 * resolved nodes so the unit test can pin the contract. In-flight and
 * requires-disconnect rejection still happen per node in
 * beginLatencyTest; the auto-select freshness window
 * (AutoSelectEngine.isFresh / freshMs) is a separate mechanism for the
 * automatic path and is deliberately not touched here.
 */
internal fun manualLatencyTestTargets(nodes: List<ServerNode>): List<ServerNode> = nodes.toList()

/**
 * F-LOCKOUT (2026-12-05): what a latency run does about a download run
 * already in progress. The old behaviour was REFUSE — the guard in
 * testGroupLatency turned the tap away with a toast — which left both
 * speed-test buttons dead for the whole serial download run (up to
 * ~11 min for 20 nodes) and read as "speed test can never be tapped
 * again". Latency is the fast check, so it preempts: the download is
 * stopped and the latency run starts once the download's current node
 * finishes. Pure decision — no state, no I/O — so the unit test pins
 * the behaviour.
 */
internal enum class LatencyStartAction {
    /** No download running: start the latency run at once. */
    START,

    /** A download run is in progress: stop it, wait for it to end, then start. */
    PREEMPT_DOWNLOAD,
}

internal fun latencyStartAction(downloadJobActive: Boolean): LatencyStartAction =
    if (downloadJobActive) LatencyStartAction.PREEMPT_DOWNLOAD else LatencyStartAction.START

/**
 * How long a preempting latency run waits for the download run to end
 * before its probes start. One node finishes within ~20 s (the Go
 * download context: 8 s header + 10 s duration + 2 s); past that the
 * probe is wedged and the wait gives up — the latency probes fall back
 * to the direct test, which needs no probe lock.
 */
internal const val DOWNLOAD_PREEMPT_WAIT_MS = 25_000L

/**
 * T2-1: which speed test is being started (mutual exclusion). The probe
 * lock (coreServerMu) is shared, so two tests at once contend and the
 * loser times out (33 s client timeout) into a false failure. Before this
 * fix the guards only covered batch-vs-batch (B3/B6): a single test could
 * start under a batch run (and vice versa).
 */
internal enum class SpeedTestKind {
    /** One node's download test (node detail page). */
    SingleDownload,

    /** One node's latency test (node detail page). */
    SingleLatency,

    /** A whole group's download test (speed-test dialog / top bar). */
    GroupDownload,

    /** A whole group's latency test (lightning button / dialog). */
    GroupLatency,
}

/** What blocks a speed test from starting (T2-1), or [None]. */
internal enum class SpeedTestBlocker {
    None,
    Latency,
    SingleDownload,
    GroupDownload,
}

/**
 * T2-1: the mutual-exclusion policy. Returns the blocker for starting
 * [kind] given the tests already running, or [SpeedTestBlocker.None].
 * Group latency is the one exception to "refuse": it preempts a group
 * download (F-LOCKOUT) instead of being blocked by it, so a running
 * group download does not block it — but a single download does (it has
 * no Job to join, and it finishes within ~33 s, so waiting is right).
 * A single download on another node does not block a single download
 * (out of scope: only the same-node check in beginDownloadTest covers
 * that, as before).
 */
internal fun speedTestBlocker(
    kind: SpeedTestKind,
    latencyRunning: Boolean,
    singleDownloadRunning: Boolean,
    groupDownloadRunning: Boolean,
): SpeedTestBlocker = when (kind) {
    SpeedTestKind.SingleDownload -> when {
        latencyRunning -> SpeedTestBlocker.Latency
        groupDownloadRunning -> SpeedTestBlocker.GroupDownload
        else -> SpeedTestBlocker.None
    }
    SpeedTestKind.SingleLatency -> when {
        singleDownloadRunning -> SpeedTestBlocker.SingleDownload
        groupDownloadRunning -> SpeedTestBlocker.GroupDownload
        else -> SpeedTestBlocker.None
    }
    SpeedTestKind.GroupDownload -> when {
        latencyRunning -> SpeedTestBlocker.Latency
        singleDownloadRunning -> SpeedTestBlocker.SingleDownload
        groupDownloadRunning -> SpeedTestBlocker.GroupDownload
        else -> SpeedTestBlocker.None
    }
    SpeedTestKind.GroupLatency -> when {
        singleDownloadRunning -> SpeedTestBlocker.SingleDownload
        else -> SpeedTestBlocker.None
    }
}

/**
 * T2-2: whether tapping a node may change the selection right now. While
 * the connection is transitioning (Connecting or Disconnecting) the tap
 * must be a no-op: the in-flight connection still completes for the old
 * node, so a selection change would only move the highlight and set a
 * spurious manual pause (via stopAutoSelectForManualChoice), then snap
 * back when the connection lands.
 */
internal fun canSelectServerNow(status: ConnectionStatus): Boolean =
    status != ConnectionStatus.Connecting && status != ConnectionStatus.Disconnecting

/**
 * T2-3: the end-of-run summary for a group latency test. A node that
 * requires disconnect to test (UDP-like protocols, gRPC/KCP, Hysteria /
 * QUIC while connected) is rejected by beginLatencyTest before it ever
 * reaches the run, so without [requiresDisconnectCount] it vanished from
 * the summary entirely — the user saw "检测完成：N 个节点" with no hint
 * that M more nodes were skipped for this reason.
 */
internal fun latencySummaryMessage(tested: Int, failed: Int, requiresDisconnectCount: Int): String = buildString {
    append(
        if (failed > 0) {
            tr("检测完成：$tested 个节点，$failed 个失败。", "Test done: $tested nodes, $failed failed.", "Проверка завершена: узлов — $tested, неудач — $failed.")
        } else {
            tr("检测完成：$tested 个节点。", "Test done: $tested nodes.", "Проверка завершена: узлов — $tested.")
        },
    )
    // 问题四: there is no freshness-skip count anymore — a manual run
    // tests the full set, so the summary only reports the tested /
    // failed counts and the requires-disconnect skips below.
    if (requiresDisconnectCount > 0) {
        append(tr("另跳过 $requiresDisconnectCount 个（连接中无法检测，断开 VPN 后再测）。", " Skipped $requiresDisconnectCount more (cannot test while connected; disconnect the VPN and test again).", " Пропущено ещё $requiresDisconnectCount (нельзя проверить при подключении; отключите VPN и повторите)."))
    }
}

/**
 * What a runtimeMessage becomes as a floating notice. Always null: the
 * user ordered every black bar removed (twice; the second time on
 * 2026-12-06 after the 1.0.3 real-device build still showed them), so
 * runtimeMessage is page state only and no message — real, blank, the
 * core-ready notice, the "preparing official Xray assets" progress line,
 * or a speed-test summary — ever becomes a Snackbar. The root host is
 * gone, so there is nothing to post to; this seam stays as the pinned
 * decision the invariant test checks, mirroring
 * [snackbarMessageForSnapshotMessage].
 */
internal fun snackbarMessageForRuntimeMessage(message: String?): String? = null

/**
 * What a successful core-init status becomes as a runtimeMessage.
 * Always null: initialize() can return the stale "正在准备官方 Xray
 * 资产…" Preparing text (the status flow lags the Ready snapshot), and
 * forwarding it put that progress line on the launch screen's black bar
 * in the 1.0.3 real-device build. Core-init success needs no message at
 * all — the launch screen proceeds on its own; failures still land in
 * runtimeMessage through the onFailure branch as page state.
 */
internal fun runtimeMessageForCoreInitSuccess(statusMessage: String?): String? = null

/**
 * B-F1 (2026-12-06): how confirming an import preview lands. Before this
 * fix the subscription branch pushed the Subscriptions page with
 * navigateSecondary (leaving ConfirmImport underneath on the back stack)
 * and never cleared pendingImport, so Back from the landing page returned
 * to the already-consumed confirm page — preview still present, import
 * button live — which the user read as "stuck on the config page".
 *
 * The resolution is pure data so the unit test pins all three parts:
 * the pending preview is consumed (cleared), the landing is a main tab
 * root (goToMain clears the back stack, so Back can never re-enter
 * ConfirmImport), and only a Local import detours to the manual-nodes
 * page under Settings.
 */
internal data class ImportConfirmResolution(
    /** Always true: onConfirm consumes (clears) pendingImport first. */
    val pendingImportCleared: Boolean,
    /** The main tab the confirm lands on (a tab root, not a pushed page). */
    val landingTab: MainTab,
    /** The screen shown right after confirming. */
    val landingScreen: AppScreen,
    /** Back stack after landing: never contains ConfirmImport. */
    val backStackAfterLanding: List<AppScreen>,
    /** Local imports only: open Settings → 手动节点 on top of the tab root. */
    val openManualNodes: Boolean,
)

internal fun resolveImportConfirm(groupType: ServerGroupType): ImportConfirmResolution =
    if (groupType == ServerGroupType.Local) {
        ImportConfirmResolution(
            pendingImportCleared = true,
            landingTab = MainTab.Settings,
            landingScreen = AppScreen.ManualNodes,
            // goToMain(Settings) clears the stack; navigateSecondary then
            // pushes Settings itself, so Back from 手动节点 goes to the
            // Settings tab root — never back to ConfirmImport.
            backStackAfterLanding = listOf(AppScreen.Settings),
            openManualNodes = true,
        )
    } else {
        ImportConfirmResolution(
            pendingImportCleared = true,
            landingTab = MainTab.Subscriptions,
            landingScreen = AppScreen.Subscriptions,
            // goToMain makes Subscriptions the root: empty back stack.
            backStackAfterLanding = emptyList(),
            openManualNodes = false,
        )
    }

/**
 * A-F8 (2026-12-06): what a core/VPN snapshot message becomes as a
 * runtimeMessage. Always null: snapshot
 * messages are page state, not transient notices. The core snapshot's
 * message can be raw libXray English text and the VPN snapshot's can be
 * a stale progress line; forwarding either to the Snackbar produced the
 * "black toast" the user ordered removed. Failures still reach the user
 * through the independent channel that already exists — the VPN service
 * writes the user-facing failure into VpnRuntimeStore and HomeScreen
 * renders it in the home status area from that snapshot.
 *
 * This seam is what the two snapshot LaunchedEffects call, so a future
 * change that re-connects snapshot messages to the Snackbar fails the
 * unit test instead of silently returning.
 */
internal fun snackbarMessageForSnapshotMessage(snapshotMessage: String?): String? = null

/**
 * S5: fastest-first test order, from the cached latencies already in the
 * node store (no S2 needed: latencyMs/latencyTestedAtMs persist with the
 * node). Tested nodes go fastest-first; untested nodes are interleaved
 * evenly through them instead of all piling up at the end; failed nodes
 * go last. Pure function — no state, no I/O.
 */
private fun orderNodesForLatencyTest(nodes: List<ServerNode>): List<ServerNode> {
    val tested = nodes.filter { it.latencyMs > 0 && it.latencyError == null }.sortedBy { it.latencyMs }
    val untested = nodes.filter { it.latencyTestedAtMs == 0L && it.latencyError == null }
    val failed = nodes.filter { (it.latencyMs <= 0 || it.latencyError != null) && it.latencyTestedAtMs > 0L }
    if (untested.isEmpty()) return tested + failed
    if (tested.isEmpty()) return untested + failed
    val total = tested.size + untested.size
    // The k-th untested node lands at index ((k+1) * (total+1) /
    // (untested+1)) - 1, so untested nodes spread evenly through the
    // tested order instead of bunching at either end. The step
    // (total+1)/(untested+1) is > 1 while any node is tested, so the
    // slots are distinct and inside [0, total).
    val untestedSlots = untested.indices
        .map { k -> ((k + 1) * (total + 1) / (untested.size + 1)) - 1 }
        .toSet()
    val merged = ArrayList<ServerNode>(total)
    var testedIndex = 0
    var untestedIndex = 0
    for (index in 0 until total) {
        if (index in untestedSlots) merged += untested[untestedIndex++] else merged += tested[testedIndex++]
    }
    return merged + failed
}

/**
 * The group latency run's flush cadence: landed verdicts are written back
 * to state at most this often while a run is in flight. S6: 500 ms ->
 * 200 ms. Still batched (one state edit per flush, at most five a second),
 * so the 12:46 result-storm fix still holds. Since the single-source
 * latency rework (2026-12-06) this is purely a WRITE-back rhythm: the
 * nodes page derives its sections from live state, so a flush landing is
 * visible immediately and nothing needs a separate UI refresh.
 */
private const val LATENCY_FLUSH_INTERVAL_MS = 200L
