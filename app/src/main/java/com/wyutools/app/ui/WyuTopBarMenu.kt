package com.wyutools.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.theme.MiuixTheme

/*
 * 顶栏「更多」：把原本并排的两颗玻璃圆钮收成一颗，点开是一张玻璃菜单。
 *
 * 视觉与动效全交给 miuix 的 OS4 [GlassIconDropdownMenu]：按钮通过 [Modifier.glassPopupAnchor]
 * 把自身矩形与圆角登记进锚点，展开时按钮隐身，菜单从同一个矩形长到菜单尺寸、圆角从 22dp
 * 收到菜单圆角，图标在原地缩放淡出；收起时原路缩回并带一点回弹。所以是按钮自己变成菜单，
 * 而不是旁边另弹一块。
 */

/**
 * 顶栏的「更多」按钮：与其它顶栏圆钮同一块玻璃，用 [popupAnchor] 把矩形和圆角登记给菜单。
 */
@Composable
internal fun WyuTopBarMoreButton(
    popupAnchor: GlassPopupAnchor,
    onClick: () -> Unit,
) {
    WyuTopBarIconButton(
        icon = Icons.Filled.MoreVert,
        contentDescription = "更多",
        onClick = onClick,
        popupAnchor = popupAnchor,
    )
}

/** 菜单里的一组项（组间是玻璃分隔线）。只有一个动作时直接包一层。 */
internal fun wyuMenuGroup(vararg items: DropdownItem): DropdownEntry =
    DropdownEntry(items = items.toList())

/**
 * 顶栏「更多」弹出的 OS4 玻璃菜单。
 *
 * 用法：页面里持有 `rememberGlassPopupAnchor()` 与展开状态，按钮交给 [WyuTopBarMoreButton]，
 * 菜单从 `WyuPageScaffold(popupLayer = ...)` 挂出来——只有那一层压得住顶栏，并且能拿到
 * 页面录制层做玻璃采样。
 */
@Composable
internal fun WyuTopBarMoreMenu(
    show: Boolean,
    onDismiss: () -> Unit,
    anchor: GlassPopupAnchor,
    backdrop: Backdrop?,
    entries: List<DropdownEntry>,
) {
    // 面板采「页面录制层」：菜单盖在页面内容上，采只含壁纸的那层会让面板读起来像一块
    // 没有内容的实心板。页面层里没有菜单自己（菜单在 popup 槽，不在 wyu-content 内），
    // 所以采样它不会自引用。
    val menuBackdrop = backdrop ?: LocalWyuGlassBackdrop.current
    // 材质沿用项目卡片/顶栏圆钮那一套：样式走 wyuUpstreamGlassStyle，洗色走
    // wyuSoftGlassSurfaceTint，模糊固定 40% 档（和已有的下拉菜单一致，太透会看不清字）。
    //
    // 玻璃只能交给 miuix 在面板轮廓内画：它的面板节点是整个宿主尺寸（再把内容挪到
    // 按钮下方），谁往那个 modifier 上贴玻璃，画出来的就是铺满整页的一块——页面内容
    // 会被整块糊掉，看起来就是"背景消失了"。
    val glassStyle = rememberWyuGlassStyle()
    val panelStyle = wyuUpstreamGlassStyle(
        tuning = glassStyle.tuning,
        dark = glassStyle.dark,
        blurPercent = PopupGlassBlurPercent,
    )
    val panelTint = wyuUpstreamGlassTint(wyuSoftGlassSurfaceTint(), panelStyle)
    val panelMaterial = remember(panelStyle, panelTint) {
        GlassMaterial(
            blurRadius = panelStyle.blur.small.dp,
            first = GlassColorLayer(panelTint, GlassColorBlendMode.SrcOver),
        )
    }
    val visuals = GlassPopupDefaults.visuals(
        style = panelStyle,
        material = panelMaterial,
        containerColor = Color.Transparent,
    )
    Box(Modifier.fillMaxSize()) {
        GlassIconDropdownMenu(
            show = show,
            onDismissRequest = onDismiss,
            anchor = anchor,
            // 收起端点上的这份拷贝必须是一整颗玻璃钮（玻璃圆 + 图标），不能只有图标：
            // miuix 收起时把这个拷贝叠在按钮的原位、跟着面板一起缩小，玻璃一路缩回
            // 48dp 才算「菜单变回按钮」；只拷图标的话，面板先淡没、按钮再出现，看着
            // 就是闪一下。所以按钮侧也不再用 glassPopupAnchorContent 把拷贝限制在图标上。
            anchorContent = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    WyuChromeGlassSurface(
                        modifier = Modifier.size(44.dp),
                        cornerRadius = 22.dp,
                        // 拷贝贴着顶栏，真按钮那颗的投影在弹层里再画一遍会糊到栏线上。
                        elevation = 0.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            },
            entries = entries,
            backdrop = menuBackdrop,
            visuals = visuals,
            collapseOnSelection = true,
        )
    }
}
