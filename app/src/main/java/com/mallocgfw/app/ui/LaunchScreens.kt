package com.mallocgfw.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.mallocgfw.app.R
import com.mallocgfw.app.ui.theme.Success
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.ui.theme.Background
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.PrimaryStrong
import com.mallocgfw.app.ui.theme.Surface as SurfaceTone
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
internal fun LaunchScreen(onSkip: () -> Unit) {
    // No progress bar here, by design (P0 H6): the real launch work
    // (AppController.loadForUi) runs synchronously before the first frame,
    // and MallocGfwApp only holds this screen on a fixed 1200ms delay
    // before routing to Home/Onboarding — there is no real progress
    // signal to bind a bar to, so any bar would be fake. Static brand
    // mark only; tap anywhere to skip.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = Spacing.XLarge)
            .clickable(
                onClickLabel = uiText("跳过", "Skip", "Пропустить"),
                role = Role.Button,
                onClick = onSkip,
            ),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandLogo(size = 96.dp)
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = APP_BRAND_NAME,
                fontSize = TypeScale.Hero,
                lineHeight = TypeScale.HeroLine,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Text(
                text = uiText("挑一个快的节点，一键连接", "Pick a fast node. One tap.", "Выберите быстрый узел — одно касание."),
                color = TextSecondary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                modifier = Modifier.padding(top = Spacing.Small),
            )
        }
        Text(
            text = "v$APP_VERSION_BADGE",
            color = TextSecondary,
            fontSize = TypeScale.Tiny,
            lineHeight = TypeScale.TinyLine,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Spacing.XXXLarge),
        )
    }
}

@Composable
internal fun BrandLogo(size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(Elevation.Raised, RoundedCornerShape(size * 0.28f), ambientColor = Primary, spotColor = Primary)
            .clip(RoundedCornerShape(size * 0.28f))
            // Same near-black green the launcher icon sits on, so the mark reads
            // the same in-app as it does on the home screen.
            // TODO(P1): these two stops want a UiTokens BrandLogoGradient
            // token; no such token exists yet, so the literals stay here
            // rather than being duplicated somewhere else.
            .background(Brush.linearGradient(listOf(Color(0xFF17251F), Color(0xFF0E1A16))))
            .border(1.dp, Primary.copy(alpha = 0.18f), RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            // Decorative: the brand name text below it carries the meaning.
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // The vector keeps the adaptive-icon safe margin; zoom past it so the
            // mark fills the badge.
            modifier = Modifier
                .fillMaxSize()
                .scale(1.55f),
        )
    }
}

private class OnboardingPage(
    val title: String,
    val subtitle: String,
    val illustration: @Composable () -> Unit,
)

@Composable
internal fun OnboardingScreen(
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val pages = listOf(
        OnboardingPage("一键开启加密连接", "点一下即可连接，再点一下断开。") { ConnectIllustration() },
        OnboardingPage("节点轻松管理", "订阅、链接、二维码都能导入，自动测速。") { NodesIllustration() },
        OnboardingPage("智能分流", "国内网站直连，其余流量走代理。") { RoutingIllustration() },
    )
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val lastPage = pagerState.currentPage == pages.lastIndex
    // Back steps through the pages; on the first one it leaves the app.
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = Spacing.XXLarge),
        ) {
            if (!lastPage) {
                Text(
                    text = uiText("跳过"),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clip(CircleShape)
                        .clickable(onClick = onSkip)
                        .heightIn(min = TouchTarget.Min)
                        .wrapContentHeight(Alignment.CenterVertically)
                        .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
                )
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { index ->
            val page = pages[index]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // One horizontal inset for the whole screen: the
                    // bottom controls column below already uses
                    // XXXLarge (24); the pages used a one-off 28, so
                    // the two edges never lined up (phase 2 tidy).
                    .padding(horizontal = Spacing.XXXLarge),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Illustrations are drawn at a fixed 300.dp and scaled down
                // on narrow/short screens (adaptive §1) instead of
                // overflowing a 320.dp-wide viewport.
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val illustrationHeight = minOf(320.dp, maxHeight * 0.42f)
                    val illustrationScale = minOf(
                        maxWidth / 320.dp,
                        illustrationHeight / 300.dp,
                    ).coerceAtMost(1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(illustrationHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(300.dp)
                                .scale(illustrationScale),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(300.dp)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(Primary.copy(alpha = 0.16f), Primary.copy(alpha = 0f)),
                                        ),
                                    ),
                            )
                            page.illustration()
                        }
                    }
                }
                Spacer(modifier = Modifier.height(36.dp))
                Text(
                    text = uiText(page.title),
                    fontSize = TypeScale.PageTitle,
                    lineHeight = TypeScale.PageTitleLine,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = uiText(page.subtitle),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = Spacing.Large),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.XXXLarge, vertical = Spacing.XXLarge),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PageDots(count = pages.size, current = pagerState.currentPage)
            Spacer(modifier = Modifier.height(Spacing.XXXLarge))
            PrimaryActionButton(
                text = if (lastPage) "开始使用" else "下一步",
                onClick = {
                    if (lastPage) {
                        onNext()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
            )
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    // uiText is @Composable, so it cannot run inside the semantics block
    // below (a plain lambda); resolve it here and pass the plain String in.
    val dotsDescription = uiText(
        "第 ${current + 1} 页，共 $count 页",
        "Page ${current + 1} of $count",
        "Страница ${current + 1} из $count",
    )
    Row(
        // TalkBack reads the page position from the row; the dots
        // themselves are decorative indicators, not targets.
        modifier = Modifier.semantics {
            contentDescription = dotsDescription
        },
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == current
            val width by animateDpAsState(
                if (active) 22.dp else 6.dp,
                animationSpec = motionSpec(MotionDuration.Icon),
                label = "dot-width",
            )
            Box(
                modifier = Modifier
                    .width(width)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (active) Primary else TextSecondary.copy(alpha = 0.3f)),
            )
        }
    }
}

/** Small floating label used around the illustrations. */
@Composable
private fun IllustrationChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dotColor: Color? = null,
    tint: Color = Primary,
) {
    Row(
        modifier = modifier
            .shadow(Elevation.Card, CircleShape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
            .clip(CircleShape)
            .background(SurfaceTone)
            .padding(horizontal = Spacing.ContentPadding, vertical = Spacing.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        if (dotColor != null) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        }
        if (icon != null) {
            // Decorative: the chip text beside it carries the meaning.
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(IconSize.Small))
        }
        Text(
            text = uiText(text),
            color = TextPrimary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun ConnectIllustration() {
    // Decorative first-run pulse (Explanation/Delight). Under reduced
    // motion it renders its resting frame: the ring at full scale.
    val ring = if (infiniteAnimationsEnabled()) {
        val pulse = rememberInfiniteTransition(label = "connect-pulse")
        pulse.animateFloat(
            initialValue = 0.86f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
            label = "ring",
        ).value
    } else {
        1f
    }
    Box(modifier = Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        // P4-W1: ring is an infinite-transition value; the old .scale(ring)
        // read it in Composition and recomposed this illustration on
        // every frame of the 1600ms pulse for as long as onboarding was
        // visible. The graphicsLayer lambda reads it in the Draw phase
        // only (.scale is graphicsLayer-based, identical visually).
        Box(
            Modifier
                .size(250.dp)
                .graphicsLayer {
                    scaleX = ring
                    scaleY = ring
                }
                .clip(CircleShape)
                .background(Primary.copy(alpha = 0.07f)),
        )
        Box(Modifier.size(190.dp).clip(CircleShape).background(Primary.copy(alpha = 0.10f)))
        Box(
            modifier = Modifier
                .size(124.dp)
                .shadow(Elevation.Modal, CircleShape, ambientColor = Primary, spotColor = Primary)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Primary, PrimaryStrong))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.PowerSettingsNew,
                // Decorative illustration; the "已连接" chip carries the state.
                // Note: white icon on the primary gradient (existing; the
                // P1 light-onPrimary text finding does not add new instances).
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(54.dp),
            )
        }
        IllustrationChip(
            text = "已连接",
            dotColor = Success,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 30.dp),
        )
        IllustrationChip(
            text = "加密传输",
            icon = Icons.Rounded.Lock,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 0.dp, bottom = 36.dp),
        )
    }
}

@Composable
private fun NodesIllustration() {
    Box(modifier = Modifier.size(width = 300.dp, height = 280.dp), contentAlignment = Alignment.Center) {
        // Two cards peeking out below the front one read as a stack.
        Box(
            modifier = Modifier
                .offset(y = 26.dp)
                .width(200.dp)
                .height(170.dp)
                .clip(Radius.XLargeShape)
                .background(Primary.copy(alpha = 0.12f)),
        )
        Box(
            modifier = Modifier
                .offset(y = 13.dp)
                .width(226.dp)
                .height(172.dp)
                .clip(Radius.XLargeShape)
                .background(Primary.copy(alpha = 0.22f)),
        )
        Column(
            modifier = Modifier
                .width(250.dp)
                .shadow(Elevation.Raised, Radius.XLargeShape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
                .clip(Radius.XLargeShape)
                .background(SurfaceTone)
                .padding(vertical = Spacing.Small),
        ) {
            // Neutral placeholder bars, not node data: no names, no
            // protocols, no latencies (P0 H6) — the stack reads as a list
            // without ever rendering fake nodes.
            IllustrationPlaceholderRow(nameWidthFraction = 0.55f)
            IllustrationDivider()
            IllustrationPlaceholderRow(nameWidthFraction = 0.45f)
            IllustrationDivider()
            IllustrationPlaceholderRow(nameWidthFraction = 0.6f)
        }
        IllustrationChip(
            text = "扫码导入",
            icon = Icons.Rounded.QrCodeScanner,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp),
        )
        IllustrationChip(
            text = "自动测速",
            icon = Icons.Rounded.Speed,
            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = Spacing.Large),
        )
    }
}

@Composable
private fun IllustrationDivider() {
    Box(
        modifier = Modifier
            .padding(start = 60.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(DividerColor),
    )
}

/** One neutral row of the onboarding node-stack illustration: an avatar dot
 * plus two text bars in the accent tint. Deliberately carries no name,
 * protocol or latency, so it can never be read as node data. */
@Composable
private fun IllustrationPlaceholderRow(nameWidthFraction: Float) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.ContentPadding, vertical = Spacing.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Primary.copy(alpha = 0.12f)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(nameWidthFraction)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(Primary.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Primary.copy(alpha = 0.12f)),
            )
        }
    }
}

@Composable
private fun RoutingIllustration() {
    val directColor = Success
    val proxyColor = Primary
    // Decorative first-run flow (Explanation). Under reduced motion it
    // renders its final frame: phase 1f, which draws identically to the
    // resting dash offset (the dash period is 2× the dash length).
    val phase = if (infiniteAnimationsEnabled()) {
        val flow = rememberInfiniteTransition(label = "route-flow")
        flow.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
            label = "phase",
        ).value
    } else {
        1f
    }
    Box(modifier = Modifier.size(width = 300.dp, height = 280.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val source = Offset(size.width / 2f, size.height - 62.dp.toPx())
            val left = Offset(size.width * 0.22f, 78.dp.toPx())
            val right = Offset(size.width * 0.78f, 78.dp.toPx())
            val dash = 10.dp.toPx()
            listOf(left to directColor, right to proxyColor).forEach { (target, color) ->
                val path = Path().apply {
                    moveTo(source.x, source.y)
                    cubicTo(source.x, source.y - 70.dp.toPx(), target.x, target.y + 80.dp.toPx(), target.x, target.y)
                }
                drawPath(path, color.copy(alpha = 0.18f), style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round))
                drawPath(
                    path,
                    color,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), -phase * dash * 2),
                    ),
                )
            }
        }
        RouteNode(
            icon = Icons.Rounded.Home,
            title = "直连",
            subtitle = "国内网站",
            color = directColor,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 30.dp),
        )
        RouteNode(
            icon = Icons.Rounded.Public,
            title = "代理",
            subtitle = "其他网站",
            color = proxyColor,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 30.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 30.dp)
                .size(64.dp)
                .shadow(Elevation.Raised, CircleShape, ambientColor = Primary, spotColor = Primary)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Primary, PrimaryStrong))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.PhoneAndroid,
                // Decorative illustration; the "直连"/"代理" nodes carry the meaning.
                // Note: white icon on the primary gradient (existing; the
                // P1 light-onPrimary text finding adds no new instances).
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(IconSize.Large),
            )
        }
    }
}

@Composable
private fun RouteNode(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .shadow(Elevation.Card, Radius.LargeShape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
            .clip(Radius.LargeShape)
            .background(SurfaceTone)
            .padding(start = Spacing.Medium, end = Spacing.ContentPadding, top = Spacing.Medium, bottom = Spacing.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(Radius.MediumShape)
                .background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            // Decorative: the node title beside it carries the meaning.
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(IconSize.Standard))
        }
        Column {
            Text(uiText(title), color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine)
            Text(uiText(subtitle), color = TextSecondary, fontSize = TypeScale.Tiny, lineHeight = TypeScale.TinyLine)
        }
    }
}

@Composable
internal fun PermissionScreen(
    padding: PaddingValues,
    granted: Boolean,
    onGrant: () -> Unit,
    onClose: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.XLarge),
    ) {
        item {
            AppTopBar(
                title = "个人隧道",
                onBack = null,
                onAction = onClose,
                actionIcon = Icons.Rounded.Close,
                actionContentDescription = uiText("关闭", "Close", "Закрыть"),
            )
        }
        item {
            SurfaceCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlassBadge(
                        icon = Icons.Rounded.VpnLock,
                        modifier = Modifier.size(86.dp),
                        innerPadding = 24.dp,
                        gradient = Brush.linearGradient(listOf(Primary, PrimaryStrong)),
                    )
                    Spacer(modifier = Modifier.height(Spacing.XXLarge))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.XLarge)) {
                        MiniIcon(icon = Icons.Rounded.Security)
                        Text("—", color = TextSecondary)
                        MiniIcon(icon = Icons.Rounded.VerifiedUser)
                    }
                    Spacer(modifier = Modifier.height(Spacing.XXLarge))
                    ScreenHeader(
                        title = "建立安全隧道",
                        subtitle = if (granted) "已获得系统 VPN 权限，可以直接连接。" else "需要系统 VPN 权限来建立加密隧道。",
                        align = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(Spacing.XLarge))
                    if (granted) {
                        StatusPill(text = "已授权", color = Success, background = Success.copy(alpha = 0.16f))
                    } else {
                        PrimaryActionButton(text = "授予 VPN 权限", onClick = onGrant)
                    }
                }
            }
        }
        items(
            listOf(
                Triple("端到端加密", "公网传输前加密。", Icons.Rounded.Lock),
                Triple("零日志架构", "不记录访问历史、IP 或 DNS 查询内容。", Icons.Rounded.VisibilityOff),
                Triple("系统级集成", "授权后通过 Android VPN 工作。", Icons.Rounded.Security),
            ),
            key = { it.first },
            contentType = { "permission-info" },
        ) { item ->
            InfoRow(title = item.first, subtitle = item.second, icon = item.third)
        }
    }
}
