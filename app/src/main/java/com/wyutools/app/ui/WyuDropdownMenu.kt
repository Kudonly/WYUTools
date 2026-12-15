package com.wyutools.app.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import top.yukonga.miuix.kmp.blur.Backdrop
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * 贴着触发控件弹出的选项菜单。
 *
 * 几何与动效照搬 miuix glass 的 `GlassDropdownPopup`（`GlassMotion.arc*` 那一套）：
 *
 * - 面板从 **69% 宽、高宽比 0.2** 的扁胶囊长开——尺寸和中心各跑一条弹簧，
 *   进场时中心比尺寸快、出场对调，所以轨迹是弧线而不是直线拉伸；
 * - 圆角 4dp → 24dp，内容按 0.69 → 1 等比缩放；
 * - 进场 50ms 淡入，尺寸过 10% 之前整块不可见；出场 220ms 淡出，
 *   同时把整块面板（含底色）按 18dp 高斯模糊——收起是「缩回按钮、糊掉、消失」；
 * - 右边缘贴住触发控件右边缘，下方放不下时翻到上方，离屏幕边缘至少 12dp。
 *
 * @param expanded 是否展开。
 * @param onDismissRequest 点外部或返回键时回调，调用方把 [expanded] 置 false。
 * @param anchor 触发控件在宿主窗口坐标里的矩形（`boundsInWindow()`）。
 * @param modifier 作用于面板本身。
 * @param minWidth 菜单最小宽度。
 * @param maxWidth 菜单最大宽度。
 * @param items 选项列表；按住上下滑动会连续选中，松手即选择。
 */
@Composable
internal fun WyuDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchor: Rect,
    modifier: Modifier = Modifier,
    minWidth: Dp = 140.dp,
    maxWidth: Dp = 320.dp,
    items: List<WyuMenuItem>,
) {
    WyuAnchoredMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        anchor = anchor,
        items = items,
        style = WyuMenuStyle.Dropdown,
        modifier = modifier,
        minWidth = minWidth,
        maxWidth = maxWidth,
        placement = WyuMenuPlacement.Dropdown,
    )
}

/** 菜单相对锚点的摆放方式：贴右缘弧线生长，或（顶栏）挂在锚点正下方从锚点长开。 */
internal enum class WyuMenuPlacement { Dropdown, BelowAnchor }

/**
 * 下拉菜单与顶栏玻璃菜单共用的弹出层：同一份量宽、摆放、弹簧形变、玻璃面板、
 * 滑动选择与拖拽形变实现；选项样式（[style]）与形变方式由调用方选。
 *
 * @param fromAnchor 为 true 时面板从锚点控件本身的矩形长开、收起时缩回同一个矩形
 *   （miuix `GlassTransformPopup` 的节奏：尺寸/中心两条反向弹簧，按钮拷贝与内容交叉淡入淡出）；
 *   为 false 时走下拉菜单的弧线胶囊方案。
 * @param anchorContent 顶栏菜单长开/缩回期间叠在面板上的按钮内容（顶栏图标），
 *   仅在 [fromAnchor] 时生效。
 * @param onActiveChange 真实锚点按钮应显示的不透明度（0 隐藏、1 显示）；顶栏菜单收尾时与面板交叉淡入淡出。
 * @param backdrop 面板采样的页面录制层；为 null 时取 [LocalWyuPageBackdrop]。
 */
@Composable
internal fun WyuAnchoredMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchor: Rect,
    items: List<WyuMenuItem>,
    style: WyuMenuStyle,
    modifier: Modifier = Modifier,
    minWidth: Dp = 140.dp,
    maxWidth: Dp = 320.dp,
    placement: WyuMenuPlacement = WyuMenuPlacement.Dropdown,
    fromAnchor: Boolean = false,
    anchorContent: (@Composable () -> Unit)? = null,
    onActiveChange: (Float) -> Unit = {},
    backdrop: Backdrop? = null,
) {
    val currentOnActiveChange by rememberUpdatedState(onActiveChange)
    val transition = updateTransition(targetState = expanded, label = "wyuAnchoredMenu")
    // ---- 下拉菜单：弧线胶囊（尺寸/中心/淡入淡出/收起模糊）----
    // 尺寸：进场 response 0.35、出场 0.22。
    val size by transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = ArcSpringDamping,
                stiffness = arcStiffness(if (targetState) 0.35f else 0.22f),
                visibilityThreshold = ArcVisibilityThreshold,
            )
        },
        label = "wyuDropdownSize",
    ) { if (it) 1f else 0f }
    // 中心：和尺寸对调，两条速度不同的弹簧才凑出那条弧线。
    // 出场要比进场快一点（0.28 而不是 0.35）：收起的路程更长——要一路缩回按钮，
    // 太慢就会在还没到位时先淡没了。
    val position by transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = ArcSpringDamping,
                stiffness = arcStiffness(if (targetState) 0.22f else 0.28f),
                visibilityThreshold = ArcVisibilityThreshold,
            )
        },
        label = "wyuDropdownPosition",
    ) { if (it) 1f else 0f }
    // 淡入 50ms 线性、淡出 220ms 先快后慢。淡出比参考实现的 200ms 长一点，
    // 因为面板要先缩回按钮再消失，太短会在半路上没影。
    val fade by transition.animateFloat(
        transitionSpec = {
            tween(
                durationMillis = if (targetState) 50 else 220,
                easing = if (targetState) LinearEasing else FastOutLinearInEasing,
            )
        },
        label = "wyuDropdownFade",
    ) { if (it) 1f else 0f }
    // 模糊是单向的：进场直接吸附到清晰，只有出场才线性涨到 18dp（240ms 窗口）。
    val sharpness by transition.animateFloat(
        transitionSpec = {
            if (targetState) snap() else tween(durationMillis = 240, easing = LinearEasing)
        },
        label = "wyuDropdownBlur",
    ) { if (it) 1f else 0f }
    // ---- 顶栏菜单：从按钮矩形长成面板（miuix GlassTransformPopup 同款节奏）----
    // 尺寸进场 response 0.4、出场 0.28；中心进场 0.25、出场 0.4 —— 两条方向相反的弹簧
    // 让面板先甩到位再长满（进场）/先收尺寸再归位（出场），动的是同一条曲线。
    val bounds by transition.animateFloat(
        transitionSpec = { morphSpring(if (targetState) 0.4f else 0.28f) },
        label = "wyuMorphBounds",
    ) { if (it) 1f else 0f }
    val centerProgress by transition.animateFloat(
        transitionSpec = { morphSpring(if (targetState) 0.25f else 0.4f) },
        label = "wyuMorphCenter",
    ) { if (it) 1f else 0f }
    // 按钮拷贝 80ms 淡出（进场立刻开始），缩回时延后 50ms 淡入。
    val iconMaterial by transition.animateFloat(
        transitionSpec = {
            tween(
                durationMillis = MorphMaterialMillis,
                delayMillis = if (targetState) 0 else MorphMaterialDelayMillis,
                easing = LinearEasing,
            )
        },
        label = "wyuMorphIconFade",
    ) { if (it) 1f else 0f }
    // 菜单内容 80ms 淡入（进场延后 50ms 等按钮拷贝先散），缩回时立刻淡出。
    val contentMaterial by transition.animateFloat(
        transitionSpec = {
            tween(
                durationMillis = MorphMaterialMillis,
                delayMillis = if (targetState) MorphMaterialDelayMillis else 0,
                easing = LinearEasing,
            )
        },
        label = "wyuMorphContentFade",
    ) { if (it) 1f else 0f }

    // 收起动画停稳之前都要继续挂载 Popup（播完才拆，否则会「啪」地消失）。
    val morphProgress = maxOf(bounds, centerProgress)
    val active = expanded || if (fromAnchor) {
        morphProgress > ArcVisibilityThreshold
    } else {
        size > 0.0001f
    }
    // 顶栏菜单收尾交接：面板缩到几乎与按钮重合时，真实按钮与面板做一段极短的交叉淡入淡出，
    // 两条曲线之和恒为 1（面板淡出多少、按钮就显出来多少），不会两层同时可见叠出重影；
    // 等 Popup 真正拆掉时按钮已经完全显示，不会出现「面板没了、按钮还没出来」的空帧。
    val handoff = if (fromAnchor && !expanded) {
        ((MorphHandoffReveal - morphProgress) / MorphHandoffReveal).coerceIn(0f, 1f)
    } else {
        0f
    }
    val anchorAlpha = if (!fromAnchor || !active) 1f else handoff
    SideEffect { currentOnActiveChange(anchorAlpha) }
    DisposableEffect(anchor) {
        onDispose { currentOnActiveChange(1f) }
    }
    if (!active) return

    val density = LocalDensity.current
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    // 宿主是 edge-to-edge，窗口原点在屏幕左上；而弹出窗口会被系统栏内缩，原点比宿主低一截，
    // 直接把 boundsInWindow() 的坐标丢进去就会整体偏下（实测偏一个状态栏高）。
    // 两边各取一次「根视图在屏幕上的位置」，把锚点换算到弹出窗口自己的坐标系里。
    var hostOrigin by remember { mutableStateOf<Offset?>(null) }
    var popupOrigin by remember { mutableStateOf<Offset?>(null) }
    val hostView = LocalView.current
    LaunchedEffect(hostView) { hostOrigin = hostView.rootView.screenOrigin() }
    val glassStyle = rememberWyuGlassStyle()
    val dark = glassStyle.dark
    // 玻璃面板：模糊身后的页面内容，再压一层卡片同档的容器色。
    val glassBackdrop = backdrop ?: LocalWyuPageBackdrop.current
    val gaussianUnderlay = LocalWyuGaussianUnderlay.current
    val panelColor = when {
        // 没有可模糊的底时（不支持模糊的机器）退回不透明容器色，
        // 否则半透明面板会直接透出下面的页面。
        glassBackdrop == null -> MiuixTheme.colorScheme.surfaceContainer
        else -> MiuixTheme.colorScheme.surfaceContainer.copy(
            alpha = glassStyle.tuning.cardTintAlpha(dark),
        )
    }
    // 接入 miuix-glass：面板改为官方 GlassStyle 渲染，保留同样的容器色
    // 作为 tint，视觉上仍是原来的菜单，只是边缘折射与高光交给上游着色器。
    val useUpstreamGlass = glassBackdrop != null && !glassStyle.liquid &&
        glassStyle.cardTheme == WyuCardTheme.SoftGlass
    val useLiquidGlass = glassBackdrop != null && glassStyle.liquid && wyuSoftGlassSupported
    val strokeColor = if (dark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }
    // 面板宽度按最宽的选项收窄：写死 164dp 时两个字的选项会在文字和勾之间
    // 留出一大片空白。
    val widths = remember { DropdownWidths() }
    val itemChrome = if (style == WyuMenuStyle.Glass) GlassItemChrome else DropdownItemChrome
    val panelWidth = if (widths.widest <= 0) {
        minWidth
    } else {
        // 量宽之外再垫一点余量：测量与渲染的字体度量偶有出入，
        // 贴着下限收窄时最后一个字可能被省略号吞掉。
        with(density) { widths.widest.toDp() + itemChrome + WidthMeasureSlack }
            .coerceIn(minWidth, maxWidth)
    }
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    // 菜单面板的拖拽形变（coui 菜单同款）：按住拖动时面板橡皮筋跟手并沿拖拽方向拉伸。
    val panelTouch = rememberWyuTouchMotion(expanded)

    // 面板宽度是由每一项量出来的，选项通过这个 local 上报自己的文字宽度。
    CompositionLocalProvider(LocalDropdownWidths provides widths) {
        Popup(
            popupPositionProvider = WindowOriginPositionProvider,
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true),
        ) {
            val popupView = LocalView.current
            // 铺满整窗的透明层：既当「点外部关闭」的响应区，也给面板一个和窗口一致的坐标系。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { rootSize = it }
                    .onGloballyPositioned { popupOrigin = popupView.rootView.screenOrigin() }
                    .clickable(interactionSource = scrimInteraction, indication = null) {
                        onDismissRequest()
                    },
            ) {
                // 0 尺寸的测量副本：先量出菜单的最终尺寸，面板才知道要长到多大。
                // 不画（drawWithContent 空实现）也不吃触摸（clipToBounds）。
                Box(modifier = Modifier.size(0.dp).clipToBounds()) {
                    Box(modifier = Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)) {
                        DropdownPanelContent(
                            width = panelWidth,
                            items = items,
                            style = style,
                            interactive = false,
                            modifier = Modifier
                                .drawWithContent { }
                                .onSizeChanged { panelSize = it },
                        )
                    }
                }

                val host = hostOrigin
                val popup = popupOrigin
                if (panelSize != IntSize.Zero && rootSize != IntSize.Zero && host != null && popup != null) {
                    val end = Size(panelSize.width.toFloat(), panelSize.height.toFloat())
                    // anchor 是宿主窗口坐标，先加上宿主窗口在屏幕上的位置，再减掉弹出窗口的位置。
                    val shift = Offset(host.x - popup.x, host.y - popup.y)
                    // Default cards blur a baked, pre-Gaussian wallpaper copy.
                    // Reuse that exact bitmap here; only its origin is rebased
                    // into the popup window so the panel samples what is really
                    // behind it instead of the host-window coordinates.
                    val popupGaussian = gaussianUnderlay?.let { u ->
                        WyuGlassUnderlay(
                            bitmap = u.bitmap,
                            scale = u.scale,
                            origin = u.origin + shift,
                            source = u.source,
                            dim = u.dim,
                            blurSigmaPx = u.blurSigmaPx,
                            widthPx = u.widthPx,
                            heightPx = u.heightPx,
                        )
                    }
                    // The popup lives in a different window; its LayoutCoordinates report
                    // positions relative to that window while the page layer was recorded
                    // in the host window. Apply the same screen-space shift used for the
                    // anchor so the glass samples the pixels actually behind the panel.
                    val sampledBackdrop = remember(glassBackdrop, shift) {
                        glassBackdrop?.let { ShiftedBackdrop(it, shift) }
                    }
                    val anchorInPopup = anchor.translate(shift)
                    // 顶栏按钮外盒 48dp，真正的玻璃圆面是居中的 44dp 圆；
                    // 形变起点用这个 44dp 矩形，缩回到位时才能和真按钮严丝合缝。
                    val anchorInset = with(density) { TopBarAnchorInset.toPx() }
                    val morphAnchor = if (fromAnchor) {
                        Rect(
                            anchorInPopup.left + anchorInset,
                            anchorInPopup.top + anchorInset,
                            anchorInPopup.right - anchorInset,
                            anchorInPopup.bottom - anchorInset,
                        )
                    } else {
                        anchorInPopup
                    }
                    val window = Rect(
                        left = 0f,
                        top = 0f,
                        right = rootSize.width.toFloat(),
                        bottom = rootSize.height.toFloat(),
                    )
                    val margin = with(density) { 12.dp.toPx() }
                    val placed = when (placement) {
                        WyuMenuPlacement.Dropdown ->
                            placeDropdownPopup(anchorInPopup, end, margin, window)
                        WyuMenuPlacement.BelowAnchor ->
                            placeBelowAnchorPopup(anchorInPopup, end, margin, window)
                    }
                    // 面板矩形与圆角：下拉菜单从右上角小胶囊长开（收回一路缩回按钮）；
                    // 顶栏菜单两个方向都在按钮矩形与面板矩形之间插值。
                    val frame = if (fromAnchor) {
                        morphFrame(placed, morphAnchor, end, bounds, centerProgress, density)
                    } else {
                        arcFrame(placed, anchorInPopup, end, expanded, size, position, density)
                    }

                    val shape = RoundedCornerShape(with(density) { frame.cornerRadius.toDp() })
                    // 与卡片同一份 tint 参数，但模糊固定在 PopupGlassBlurPercent：
                    // 菜单盖在内容上要保证背后文字不透出来，不随设置变化。
                    val panelGlassStyle = wyuUpstreamGlassStyle(glassStyle.tuning, dark, PopupGlassBlurPercent)
                    // 内容按面板宽度比例等比缩放，缩放中心就是面板中心。
                    val contentScale = if (fromAnchor) {
                        if (end.width > 0f) (frame.width / end.width).coerceAtLeast(0f) else 1f
                    } else {
                        ArcStartWidth + (1f - ArcStartWidth) * size.coerceAtLeast(0f)
                    }
                    // 下拉菜单：尺寸还没过 10% 时整块不可见（出现在眼前的是清晰小胶囊而不是碎点）；
                    // 顶栏菜单：面板全程不透明，是按钮自己长成菜单，只有内容交叉淡入淡出。
                    val panelAlpha = if (fromAnchor) {
                        1f - handoff
                    } else if (expanded && size <= ArcVisibleFraction) {
                        0f
                    } else {
                        fade
                    }
                    val blurPx = if (fromAnchor) {
                        0f
                    } else {
                        with(density) { ArcExitBlurDp.dp.toPx() } * (1f - sharpness)
                    }
                    val contentAlpha = if (fromAnchor) contentMaterial.coerceIn(0f, 1f) else 1f
                    val contentBlurPx = if (fromAnchor) {
                        MorphBlurPx * (1f - contentMaterial)
                    } else {
                        0f
                    }

                    Box(
                        modifier = modifier
                            .offset {
                                IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
                            }
                            .size(
                                width = with(density) { frame.width.toDp() },
                                height = with(density) { frame.height.toDp() },
                            )
                            .graphicsLayer { alpha = panelAlpha }
                            .wyuTouchDeform(panelTouch, expanded)
                            .graphicsLayer {
                                scaleX = panelTouch.scaleX
                                scaleY = panelTouch.scaleY
                                translationX = panelTouch.translationX
                                translationY = panelTouch.translationY
                            }
                            .clip(shape)
                            // 模糊层必须排在 clip 内侧：否则圆角之外的透明区域也被糊成
                            // 一圈矩形光晕，收起时看起来就是一块方形模糊突然消失。
                            .graphicsLayer {
                                if (MorphBlurSupported) {
                                    renderEffect = if (blurPx > 0.5f) {
                                        backdropBlurEffect(blurPx)
                                    } else {
                                        null
                                    }
                                }
                            }
                            .then(
                                if (useLiquidGlass) {
                                    Modifier.wyuLiquidGlass(
                                        backdrop = sampledBackdrop ?: glassBackdrop,
                                        shape = shape,
                                        cornerRadius = with(density) { frame.cornerRadius.toDp() },
                                        tuning = glassStyle.liquidTuning,
                                        dark = dark,
                                        baseTint = wyuLiquidControlTint(),
                                        blurPercent = PopupGlassBlurPercent,
                                        // 边缘高光/折射/反射与顶栏玻璃按钮同一套参数，
                                        // 菜单缩回按钮时材质不会跳一下。
                                        shapeEdgePx = TopBarGlassEdgePx,
                                        shapeEdgePow = TopBarGlassEdgePow,
                                        refractionThicknessPx = TopBarGlassRefractionPx,
                                        reflectionThicknessPx = TopBarGlassReflectionPx,
                                    )
                                } else if (popupGaussian != null) {
                                    Modifier.wyuWallpaperBlur(
                                        underlay = popupGaussian,
                                        shape = shape,
                                        // 面板在弹出窗口里，底图原点已按窗口位移重定，
                                        // 只有窗口坐标能对上。
                                        pageSpace = false,
                                    )
                                } else if (useUpstreamGlass) {
                                    Modifier.glass(
                                        backdrop = sampledBackdrop ?: glassBackdrop,
                                        shape = GlassShape(
                                            with(density) { frame.cornerRadius.toDp() },
                                        ),
                                        style = panelGlassStyle,
                                        tint = wyuUpstreamGlassTint(
                                            wyuSoftGlassSurfaceTint(),
                                            panelGlassStyle,
                                        ),
                                        shading = true,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (useUpstreamGlass || useLiquidGlass) {
                                    // 两种 shader 路径都自带 tint，实底色只留给回退。
                                    Modifier
                                } else {
                                    Modifier
                                        .background(panelColor)
                                        .border(width = 0.5.dp, color = strokeColor, shape = shape)
                                },
                            )
                            // 吃掉落在面板空白处的点击，免得误触到背景的关闭区。
                            .clickable(interactionSource = panelInteraction, indication = null) {},
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (contentAlpha > 0.001f) {
                                Box(
                                    modifier = Modifier
                                        .requiredSize(
                                            width = with(density) { end.width.toDp() },
                                            height = with(density) { end.height.toDp() },
                                        )
                                        .graphicsLayer {
                                            scaleX = contentScale
                                            scaleY = contentScale
                                            alpha = contentAlpha
                                            if (MorphBlurSupported && contentBlurPx > 0.5f) {
                                                renderEffect = backdropBlurEffect(contentBlurPx)
                                            }
                                        },
                                ) {
                                    DropdownPanelContent(
                                        width = panelWidth,
                                        items = items,
                                        style = style,
                                    )
                                }
                            }
                            // 顶栏菜单从按钮长开：把按钮内容按同一几何放大并快速散掉，
                            // 缩回时反过来淡回来，收尾与真实按钮无缝交接。
                            if (fromAnchor && anchorContent != null && iconMaterial < 0.999f) {
                                val growth = if (morphAnchor.width > 0f) {
                                    frame.width / morphAnchor.width
                                } else {
                                    1f
                                }
                                val iconBlurPx = MorphBlurPx * iconMaterial
                                Box(
                                    modifier = Modifier
                                        .requiredSize(
                                            width = with(density) { morphAnchor.width.toDp() },
                                            height = with(density) { morphAnchor.height.toDp() },
                                        )
                                        .graphicsLayer {
                                            scaleX = growth
                                            scaleY = growth
                                            alpha = (1f - iconMaterial).coerceIn(0f, 1f)
                                            if (MorphBlurSupported && iconBlurPx > 0.5f) {
                                                renderEffect = backdropBlurEffect(iconBlurPx)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    anchorContent()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 弹簧阻尼，整套弧线运动共用。 */
private const val ArcSpringDamping = 0.8f

/** 和 `GlassMotion` 一致的停稳阈值。 */
private const val ArcVisibilityThreshold = 0.0015f

/** 面板展开时的宽度占最终宽度的比例。 */
private const val ArcStartWidth = 0.69f

/** 展开那一刻的高度占自身宽度的比例（很扁的胶囊）。 */
private const val ArcStartRatio = 0.2f

/** 尺寸走到这个比例之前整块不可见。 */
private const val ArcVisibleFraction = 0.1f

/** 收起时的模糊半径，dp。 */
private const val ArcExitBlurDp = 18f

/** 起点与展开后的圆角。 */
private val ArcStartCorner = 4.dp
private val ArcExpandedCorner = 24.dp

/**
 * folme 的 `response` 换算成 Compose 弹簧的 `stiffness`：`(2π / response)²`。
 *
 * 参考实现写的 `springOf(0.8f, 0.35f)` 就是 folmeSpring(阻尼, response)，
 * 换算过来约等于 stiffness 322；response 0.22 约等于 815。
 */
private fun arcStiffness(response: Float): Float {
    val omega = 2f * PI.toFloat() / response
    return omega * omega
}

/** 面板矩形与圆角。 */
private class DropdownFrame(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadius: Float,
)

/** 摆放结果。 */
private class DropdownPlacement(val rect: Rect, val alignTop: Boolean)

/**
 * 摆放规则照搬 `placeGlassPopup`：右边缘贴住触发控件右边缘（并夹在窗口安全边距内），
 * 优先把面板上边缘对齐到触发控件上边缘，放不下时翻到上方。
 */
private fun placeDropdownPopup(
    anchor: Rect,
    size: Size,
    margin: Float,
    window: Rect,
): DropdownPlacement {
    val minLeft = window.left + margin
    val left = (anchor.right - size.width)
        .coerceIn(minLeft, (window.right - size.width - margin).coerceAtLeast(minLeft))
    val minTop = minOf(window.top + margin, anchor.top).coerceAtLeast(window.top)
    val below = window.bottom - margin - anchor.top
    val above = anchor.bottom - minTop
    val alignTop = size.height <= below || below >= above
    val wanted = if (alignTop) anchor.top else anchor.bottom - size.height
    val top = wanted.coerceIn(minTop, (window.bottom - size.height - margin).coerceAtLeast(minTop))
    return DropdownPlacement(Rect(left, top, left + size.width, top + size.height), alignTop)
}

/**
 * 弧形生长与收回。
 *
 * 进场照 `arcFrame`：尺寸和中心各跑一条弹簧，起点是贴着摆放位置右上角的一枚小胶囊
 * （宽 = 最终宽 × 0.69、高 = 起点宽 × 0.2），圆角 4dp → 24dp。
 *
 * 收回改走按钮：起点换成触发控件的矩形（[anchor]），面板顺着两条弹簧缩回按钮里，
 * 缩到底正好落在按钮上，而不是原地缩成一小块再消失。
 * 两个方向在 t = 1 处都等于展开后的面板矩形，所以方向切换的那一帧不会跳。
 */
private fun arcFrame(
    placement: DropdownPlacement,
    anchor: Rect,
    end: Size,
    entering: Boolean,
    sizeFraction: Float,
    positionFraction: Float,
    density: Density,
): DropdownFrame {
    val t = sizeFraction.coerceAtLeast(0f)
    val startWidth: Float
    val startHeight: Float
    val startCenterX: Float
    val startCenterY: Float
    if (entering) {
        startWidth = end.width * ArcStartWidth
        startHeight = startWidth * ArcStartRatio
        startCenterX = placement.rect.right - startWidth / 2f
        startCenterY = if (placement.alignTop) {
            placement.rect.top + startHeight / 2f
        } else {
            placement.rect.bottom - startHeight / 2f
        }
    } else {
        // 收回的终点就是按钮，缩到底时面板和按钮完全重合。
        startWidth = anchor.width
        startHeight = anchor.height
        startCenterX = anchor.center.x
        startCenterY = anchor.center.y
    }
    val width = startWidth + (end.width - startWidth) * t
    val height = startHeight + (end.height - startHeight) * t
    val centerX = startCenterX + (placement.rect.center.x - startCenterX) * positionFraction
    val centerY = startCenterY + (placement.rect.center.y - startCenterY) * positionFraction
    val radius = with(density) {
        val start = if (entering) ArcStartCorner.toPx() else anchor.height / 2f
        start + (ArcExpandedCorner.toPx() - start) * t
    }
    return DropdownFrame(
        left = centerX - width / 2f,
        top = centerY - height / 2f,
        width = width,
        height = height,
        cornerRadius = radius,
    )
}

/** 顶栏菜单起始圆角：顶栏玻璃圆钮的半径（22dp），开场是一颗圆钮慢慢抽成菜单。 */
private val TopBarAnchorCorner = 22.dp

/** 顶栏圆钮外盒 48dp 与内部 44dp 玻璃圆面的单边差。 */
private val TopBarAnchorInset = 2.dp

/** 顶栏菜单收尾时提前放出真实按钮的阈值（形变剩余比例）。 */
private const val MorphHandoffReveal = 0.02f

/** miuix GlassTransformPopup 的内容淡入淡出时长与间隔。 */
private const val MorphMaterialMillis = 80
private const val MorphMaterialDelayMillis = 50

/** 内容/按钮拷贝交叉淡入淡出时的模糊半径，像素（与 miuix `TRANSFORM_BLUR_PX` 一致）。 */
private const val MorphBlurPx = 50f

/** 顶栏菜单形变的弹簧：`springOf(damping = 0.8, response)`，与下拉菜单同一套阈值。 */
private fun morphSpring(response: Float) = spring<Float>(
    dampingRatio = 0.8f,
    stiffness = arcStiffness(response),
    visibilityThreshold = ArcVisibilityThreshold,
)

/**
 * 顶栏菜单摆放：右缘贴住锚点右缘（夹在 12dp 安全边距内），面板顶边与锚点顶边对齐
 * （与 miuix `placeGlassPopup` / 原来的 GlassTransformPopup 一致，面板从按钮原位长开）。
 */
private fun placeBelowAnchorPopup(
    anchor: Rect,
    size: Size,
    margin: Float,
    window: Rect,
): DropdownPlacement {
    val left = (anchor.right - size.width)
        .coerceIn(margin, (window.right - size.width - margin).coerceAtLeast(margin))
    val top = anchor.top
        .coerceIn(margin, (window.bottom - size.height - margin).coerceAtLeast(margin))
    return DropdownPlacement(Rect(left, top, left + size.width, top + size.height), alignTop = true)
}

/**
 * 顶栏菜单的「按钮长成菜单」几何：尺寸在按钮矩形与面板矩形之间按 [sizeFraction] 插值，
 * 中心按 [positionFraction] 单独插值（两条速度不同的弹簧才凑出弧线），圆角从按钮半径收到菜单圆角。
 */
private fun morphFrame(
    placement: DropdownPlacement,
    anchor: Rect,
    end: Size,
    sizeFraction: Float,
    positionFraction: Float,
    density: Density,
): DropdownFrame {
    val width = anchor.width + (end.width - anchor.width) * sizeFraction
    val height = anchor.height + (end.height - anchor.height) * sizeFraction
    val centerX = anchor.center.x + (placement.rect.center.x - anchor.center.x) * positionFraction
    val centerY = anchor.center.y + (placement.rect.center.y - anchor.center.y) * positionFraction
    val (startRadius, endRadius) = with(density) {
        TopBarAnchorCorner.toPx() to ArcExpandedCorner.toPx()
    }
    return DropdownFrame(
        left = centerX - width / 2f,
        top = centerY - height / 2f,
        width = width,
        height = height,
        cornerRadius = startRadius + (endRadius - startRadius) * sizeFraction,
    )
}

/** 面板内容：宽度就是量出来的那一条，左右不再留多余的空白。 */
@Composable
private fun DropdownPanelContent(
    width: Dp,
    items: List<WyuMenuItem>,
    style: WyuMenuStyle = WyuMenuStyle.Dropdown,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // 上下 8dp 留白放在列表外层：列表自己的触点坐标系、行位置与高亮胶囊必须共用同一个原点。
    Box(modifier = modifier.width(width).padding(vertical = 8.dp)) {
        WyuMenuList(
            items = items,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            interactive = interactive,
        )
    }
}

/**
 * 选项文字宽度的汇总处。每行量一次正文宽度报上来，面板取最大值再收窄，
 * 所以「本周」这种短选项不会再被撑成一条长条。
 */
private class DropdownWidths {
    var widest by mutableIntStateOf(0)
        private set

    fun record(width: Int) {
        if (width > widest) widest = width
    }
}

private val LocalDropdownWidths = staticCompositionLocalOf<DropdownWidths?> { null }

/** 一行的固定开销：左右各 7dp 外边距 + 13dp 内边距 + 勾选图标的 8dp + 24dp。 */
private val DropdownItemChrome = 72.dp

/** 顶栏玻璃菜单一行的固定开销：同上，但勾选图标是 16dp。 */
private val GlassItemChrome = 64.dp

/** 测量宽与渲染宽之间的安全余量。 */
private val WidthMeasureSlack = 8.dp

/**
 * [WyuDropdownMenu] 的触发控件：当前值 + 右侧上下双箭头。
 *
 * 不垫胶囊底色，直接裁成 [CircleShape] 让点按高光变成胶囊；点按范围靠内边距撑出来，
 * 与旁边文字基线对齐。带触感反馈。
 */
@Composable
internal fun WyuDropdownTrigger(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val open = hapticClick(enabled = enabled, action = onClick)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = open)
            .padding(start = 6.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = if (enabled) {
                MiuixTheme.colorScheme.onSurface
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
        )
        Icon(
            imageVector = Icons.Filled.UnfoldMore,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 菜单行数据，下拉菜单与顶栏玻璃菜单共用同一套滑动选择与拖拽形变。 */
internal data class WyuMenuItem(
    val text: String,
    val summary: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit,
)

/** [WyuMenuStyle.Dropdown] 为下拉菜单，[WyuMenuStyle.Glass] 为顶栏玻璃菜单。 */
internal enum class WyuMenuStyle { Dropdown, Glass }

/** 高亮条在选项之间滑动的弹簧：response 0.15、bounce 0（coui 菜单高亮同款）。 */
private val MenuIndicatorSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = 1754.5962f,
    visibilityThreshold = 0.001f,
)

/**
 * 可滑动选择的菜单列表：
 * - 按下某行出现高亮胶囊，手指拖到别的行时高亮用弹簧连续滑过去（不瞬跳、不闪断）；
 * - 松手选择手指下的那一项（轻点仍由行自身点击处理），滑出菜单则不选；
 * - 每行同时保留无障碍/键盘点击语义。
 */
@Composable
internal fun WyuMenuList(
    items: List<WyuMenuItem>,
    modifier: Modifier = Modifier,
    style: WyuMenuStyle = WyuMenuStyle.Dropdown,
    interactive: Boolean = true,
) {
    val dark = LocalWyuDarkTheme.current
    val view = LocalView.current
    val density = LocalDensity.current
    val itemCoordinates = remember { mutableMapOf<Int, LayoutCoordinates>() }
    var containerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    var pressedRect by remember { mutableStateOf<Rect?>(null) }
    val currentItems by rememberUpdatedState(items)

    val indicatorTop = remember { Animatable(0f) }
    val indicatorHeight = remember { Animatable(0f) }
    var indicatorSnapped by remember { mutableStateOf(false) }
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (pressedIndex >= 0) 1f else 0f,
        animationSpec = tween(durationMillis = if (pressedIndex >= 0) 90 else 150),
        label = "wyuMenuItemIndicatorAlpha",
    )
    val pressColor = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)

    fun rectOf(index: Int): Rect? {
        val container = containerCoordinates?.takeIf { it.isAttached } ?: return null
        val item = itemCoordinates[index]?.takeIf { it.isAttached } ?: return null
        val topLeft = container.localPositionOf(item, Offset.Zero)
        return Rect(topLeft, Size(item.size.width.toFloat(), item.size.height.toFloat()))
    }

    fun indexAt(position: Offset): Int? {
        for (i in currentItems.indices) {
            val rect = rectOf(i) ?: continue
            if (rect.contains(position)) return i
        }
        return null
    }

    LaunchedEffect(pressedRect) {
        val rect = pressedRect ?: return@LaunchedEffect
        if (!indicatorSnapped) {
            indicatorTop.snapTo(rect.top)
            indicatorHeight.snapTo(rect.height)
            indicatorSnapped = true
        } else {
            launch { indicatorTop.animateTo(rect.top, MenuIndicatorSpring) }
            launch { indicatorHeight.animateTo(rect.height, MenuIndicatorSpring) }
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { containerCoordinates = it }
            .then(
                if (interactive && items.isNotEmpty()) {
                    Modifier.pointerInput(interactive) {
                        val slop = viewConfiguration.touchSlop
                        awaitPointerEventScope {
                            while (true) {
                                val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                                if (downEvent.changes.count { it.pressed } != 1) continue
                                val down = downEvent.changes.firstOrNull {
                                    it.pressed && !it.previousPressed && !it.isConsumed
                                } ?: continue
                                val downIndex = indexAt(down.position)
                                    ?.takeIf { currentItems[it].enabled } ?: continue
                                pressedIndex = downIndex
                                pressedRect = rectOf(downIndex)
                                var current = downIndex
                                var moved = false
                                try {
                                    dragLoop@ while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.changes.count { it.pressed } > 1) {
                                            event.changes.forEach { if (it.id == down.id) it.consume() }
                                            break@dragLoop
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break@dragLoop
                                        if (!change.pressed) {
                                            if (moved) {
                                                change.consume()
                                                if (current >= 0 && currentItems[current].enabled) {
                                                    val action = currentItems[current]
                                                    WyuHaptics.tap(view)
                                                    action.onClick()
                                                }
                                            }
                                            break@dragLoop
                                        }
                                        val position = change.position
                                        val next = indexAt(position)
                                            ?.takeIf { currentItems[it].enabled } ?: -1
                                        if (!moved && ((position - down.position).getDistance() > slop ||
                                                next != downIndex)
                                        ) {
                                            moved = true
                                        }
                                        if (next != current) {
                                            if (next >= 0) {
                                                view.performHapticFeedback(
                                                    HapticFeedbackConstants.CLOCK_TICK,
                                                )
                                            }
                                            current = next
                                            pressedIndex = next
                                            pressedRect = if (next >= 0) rectOf(next) else null
                                        }
                                        if (moved) change.consume()
                                    }
                                } finally {
                                    pressedIndex = -1
                                    pressedRect = null
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // 高亮胶囊垫在行下面，位置/高度随选中项弹簧滑动。
        if (pressedIndex >= 0 || indicatorAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, indicatorTop.value.roundToInt()) }
                    .padding(horizontal = 7.dp)
                    .fillMaxWidth()
                    .height(with(density) { indicatorHeight.value.toDp() })
                    .graphicsLayer { alpha = indicatorAlpha }
                    .clip(RoundedCornerShape(15.dp))
                    .background(pressColor),
            )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                if (item.dividerBefore && style == WyuMenuStyle.Glass) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 7.75.dp)
                            .height(0.5.dp)
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    )
                }
                WyuMenuRow(
                    item = item,
                    style = style,
                    modifier = Modifier.onGloballyPositioned { itemCoordinates[index] = it },
                )
            }
        }
    }
}

/** 菜单里的一行：视觉与 miuix 玻璃菜单项一致（7dp 按压缩进、15dp 圆角、20dp 文字起点）。 */
@Composable
private fun WyuMenuRow(
    item: WyuMenuItem,
    style: WyuMenuStyle,
    modifier: Modifier = Modifier,
) {
    val widths = LocalDropdownWidths.current
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium)
    val density = LocalDensity.current
    LaunchedEffect(widths, item.text, textStyle, density) {
        if (widths == null) return@LaunchedEffect
        widths.record(
            textMeasurer.measure(
                text = AnnotatedString(item.text),
                style = textStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width,
        )
    }
    val contentColor = when {
        !item.enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        item.selected -> MiuixTheme.colorScheme.primary
        else -> MiuixTheme.colorScheme.onSurface
    }
    val tickColor = if (item.selected && item.enabled) contentColor else Color.Transparent
    val hapticOnClick = hapticClick(enabled = item.enabled, action = item.onClick)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 7.dp)
            .clip(RoundedCornerShape(15.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = item.enabled,
                onClick = hapticOnClick,
            )
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.summary != null) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.text,
                    style = textStyle,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.summary,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = item.text,
                modifier = Modifier.weight(1f),
                style = textStyle,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = tickColor,
            modifier = Modifier
                .padding(start = 8.dp)
                .size(if (style == WyuMenuStyle.Glass) 16.dp else 24.dp),
        )
    }
}

/**
 * 根视图（DecorView / 弹出窗口本身）在屏幕上的左上角。
 *
 * 宿主窗口和弹出窗口的坐标原点不一定重合，两者的差就是 [WyuDropdownMenu] 里要补的偏移。
 */
private fun View.screenOrigin(): Offset {
    val location = IntArray(2)
    rootView.getLocationOnScreen(location)
    return Offset(location[0].toFloat(), location[1].toFloat())
}

/**
 * 让弹出窗口铺满整个宿主窗口：面板自己按窗口坐标摆放，
 * 不需要再把锚点换算到弹出窗口里。
 */
private object WindowOriginPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/** Rebases a host-window backdrop into the popup window coordinate system. */
private class ShiftedBackdrop(
    private val delegate: Backdrop,
    private val shift: Offset,
) : Backdrop {
    override val isCoordinatesDependent: Boolean get() = delegate.isCoordinatesDependent
    override val offsetResidualX: Float get() = delegate.offsetResidualX
    override val offsetResidualY: Float get() = delegate.offsetResidualY

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        // LayerBackdrop maps the surface offset into the reduced sampling
        // buffer with 1/downscaleFactor. The host-vs-popup window shift is in
        // full pixels, so it needs the same reduction — otherwise a 4x blur
        // downscale lands the sample 4 windows apart.
        val sampled = if (downscaleFactor > 1f) 1f / downscaleFactor else 1f
        withTransform({ translate(shift.x * sampled, shift.y * sampled) }) {
            with(delegate) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor) }
        }
    }
}
