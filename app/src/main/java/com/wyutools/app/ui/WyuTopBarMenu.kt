package com.wyutools.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/*
 * 顶栏「更多」：把原本并排的两颗玻璃圆钮收成一颗，点开是一张玻璃菜单。
 *
 * 菜单本体和下拉菜单共用 [WyuAnchoredMenuPopup]（同一个弹层、滑动选择、拖拽形变与玻璃面板），
 * 只把形变改成「从按钮矩形长开、收起缩回按钮」并挂在按钮正下方：展开时按钮隐身，面板从同一个
 * 矩形、同一个 22dp 圆角长成菜单，图标先散开、菜单内容再淡入（与 miuix GlassTransformPopup
 * 同一条弹簧曲线和改道节奏）；收起时反过来，面板一路缩回按钮再交接回真实按钮。
 */

/** 记录每颗「更多」按钮在窗口里的矩形：弹出层的锚点摆放、形变起点都靠它。 */
private val WyuTopBarAnchorBounds = mutableStateMapOf<GlassPopupAnchor, Rect>()

/** 弹层打开（含收起动画）期间底下的真实按钮应显示的不透明度；在 draw 阶段读取，与面板同帧交接。 */
private val WyuTopBarAnchorAlpha = mutableStateMapOf<GlassPopupAnchor, Float>()

/**
 * 顶栏的「更多」按钮：与其它顶栏圆钮同一块玻璃，矩形登记给弹出层当锚点。
 */
@Composable
internal fun WyuTopBarMoreButton(
    popupAnchor: GlassPopupAnchor,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .onGloballyPositioned { WyuTopBarAnchorBounds[popupAnchor] = it.boundsInWindow() }
            .graphicsLayer { alpha = WyuTopBarAnchorAlpha[popupAnchor] ?: 1f },
    ) {
        WyuTopBarIconButton(
            icon = Icons.Filled.MoreVert,
            contentDescription = "更多",
            onClick = onClick,
            popupAnchor = popupAnchor,
        )
    }
}

/** 菜单里的一组项（组间是玻璃分隔线）。只有一个动作时直接包一层。 */
internal fun wyuMenuGroup(vararg items: DropdownItem): DropdownEntry =
    DropdownEntry(items = items.toList())

/**
 * 顶栏「更多」弹出的玻璃菜单。
 *
 * 用法：页面里持有 `rememberGlassPopupAnchor()` 与展开状态，按钮交给 [WyuTopBarMoreButton]，
 * 菜单从 `WyuPageScaffold(popupLayer = ...)` 挂出来——那一层压得住顶栏，也能拿到页面录制层
 * 做玻璃采样。
 */
@Composable
internal fun WyuTopBarMoreMenu(
    show: Boolean,
    onDismiss: () -> Unit,
    anchor: GlassPopupAnchor,
    backdrop: Backdrop?,
    entries: List<DropdownEntry>,
) {
    val anchorRect = WyuTopBarAnchorBounds[anchor] ?: Rect.Zero
    val menuItems = remember(entries) {
        buildList {
            var first = true
            entries.forEach { entry ->
                entry.items.forEachIndexed { index, item ->
                    add(
                        WyuMenuItem(
                            text = item.text,
                            summary = item.summary,
                            selected = item.selected,
                            enabled = entry.enabled && item.enabled,
                            dividerBefore = !first && index == 0,
                            onClick = {
                                item.onClick?.invoke()
                                onDismiss()
                            },
                        ),
                    )
                    first = false
                }
            }
        }
    }
    if (anchorRect.isEmpty) return
    WyuAnchoredMenuPopup(
        expanded = show,
        onDismissRequest = onDismiss,
        anchor = anchorRect,
        items = menuItems,
        style = WyuMenuStyle.Glass,
        minWidth = 112.dp,
        maxWidth = 280.dp,
        placement = WyuMenuPlacement.BelowAnchor,
        fromAnchor = true,
        anchorContent = {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                modifier = Modifier.size(24.dp),
            )
        },
        onActiveChange = { alpha -> WyuTopBarAnchorAlpha[anchor] = alpha },
        backdrop = backdrop,
    )
    DisposableEffect(anchor) {
        onDispose { WyuTopBarAnchorAlpha.remove(anchor) }
    }
}
