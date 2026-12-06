package com.wyutools.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wyutools.app.auth.AuthViewModel
import com.wyutools.app.schedule.ScheduleCourse
import com.wyutools.app.schedule.ScheduleData
import com.wyutools.app.schedule.ScheduleSection
import com.wyutools.app.schedule.ScheduleSections
import com.wyutools.app.schedule.ScheduleUiState
import com.wyutools.app.schedule.ScheduleViewModel
import com.wyutools.app.schedule.scheduleWeekdayLabels
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme

// The bar never expands here, so the date capsule hangs 8dp under it and the
// grid starts right below the capsule.
private val ScheduleDateCapsuleTop = 56.dp + 8.dp
private val ScheduleDateCapsuleHeight = 40.dp
// Distance from the capsule's bottom edge to the first course row.
private val ScheduleDateCapsuleGap = 10.dp
// 顶栏渐进模糊的起点与渐入距离：网格向上滑过栏高才开始模糊，再用这一段
// 距离把模糊量从 0 推到满，避免课程块一到栏下就整块糊掉。
private val ScheduleTopBlurOnset = 56.dp
private val ScheduleTopBlurRamp = 36.dp
// The inset handed to the content already carries the status bar and the
// collapsed bar (56dp); only the capsule band is left to add.
private val ScheduleGridTop =
    ScheduleDateCapsuleTop + ScheduleDateCapsuleHeight + ScheduleDateCapsuleGap
private val ScheduleWeeklyTopSpacer = ScheduleGridTop
// The bottom edge carries the week slider and the 返回本周 pill on one line.
// This band plus the nav-bar inset has to stay clear under the grid.
private val ScheduleBottomControlHeight = 30.dp
// The control band sits just above the gesture area: the navigation-bar inset
// is added on top of this gap.
private val ScheduleBottomControlGap = 3.dp
// 滑条和「返回本周」胶囊左右各留 56dp，整条明显内收，浮在网格上方。
private val ScheduleBottomBarInset = 56.dp
// Breathing room between the slider track and the pill; the track's own thumb
// inset already eats a few dp at each end.
private val ScheduleBottomBarPillGap = 12.dp
// Fixed pill size: 本周 and 返回本周 are different lengths, and a control that
// resizes under the finger reads as a layout jump.
private val ScheduleWeekPillWidth = 86.dp
// Control band plus breathing room; the navigation-bar inset is added by the tab.
private val ScheduleBottomSpacer = ScheduleBottomControlHeight + 10.dp
// The grid runs edge to edge apart from the right gutter. The time axis is
// flush to the left edge, so only a hairline inset keeps its digits off the
// rounded screen corner; the capsule pads itself by the same values.
private val ScheduleAxisLeftInset = 2.dp
private val SchedulePageGutter = 8.dp
private val ScheduleWeekRowHeight = 64.dp
// 42dp was wide enough for a card wrapper. Without glass the digits only need
// their own width, and the 10dp reclaimed here goes straight to the columns.
private val ScheduleAxisWidth = 32.dp
// Date columns slide between five and seven by animating only the weekend
// weight, so the weekday cells narrow smoothly instead of snapping.
private val ScheduleWeekendTween =
    tween<Float>(durationMillis = (260 / WyuMotionSpeed).toInt(), easing = FastOutSlowInEasing)
private const val CourseBlurRadius = 26f
internal const val ScheduleEmptyText = "好好休息吧！( ˘ω˘ )"

private val LightCourseColors = listOf(
    Color(0xFFDCE9FF) to Color(0xFF173A6B),
    Color(0xFFD9F2DE) to Color(0xFF14522A),
    Color(0xFFFFE8C7) to Color(0xFF7A3D00),
    Color(0xFFEADFFF) to Color(0xFF4A2578),
    Color(0xFFD2F2EE) to Color(0xFF0D4F47),
    Color(0xFFFFDEE8) to Color(0xFF7A1F3D),
)

private val DarkCourseColors = listOf(
    Color(0xFF233A5C) to Color(0xFFD6E6FF),
    Color(0xFF1E4431) to Color(0xFFC7F0D3),
    Color(0xFF4A3417) to Color(0xFFFFDFA8),
    Color(0xFF3A2A52) to Color(0xFFEAD9FF),
    Color(0xFF17453F) to Color(0xFFC6F3E9),
    Color(0xFF4B2333) to Color(0xFFFFD6E2),
)

/**
 * 课程色条。底色（LightCourseColors/DarkCourseColors）是给整块课程卡用的淡色，
 * 单独抽一条 4dp 的竖线时太不明显，所以另配一组饱和色：索引与 courseColors
 * 用同一套哈希，同一门课在课表和今日页里颜色保持一致。
 */
private val CourseStripeColors = listOf(
    Color(0xFF4F78E6),
    Color(0xFF34A853),
    Color(0xFFF5A623),
    Color(0xFF9B59D0),
    Color(0xFF17A2A2),
    Color(0xFFE2566F),
)

internal fun courseStripe(course: ScheduleCourse): Color =
    CourseStripeColors[abs(course.name.hashCode()) % CourseStripeColors.size]

/**
 * 时间轴和日期轴不再有玻璃底，文字直接落在壁纸上。取色只看「文字底下那块壁纸」
 * 的亮度：亮底用近黑，暗底用近白；再配一圈反色柔光描边，壁纸明暗交界处也不会糊。
 */
private data class ScheduleCanvasTone(
    val light: Boolean,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val halo: Color,
    val grid: Color,
)

private fun scheduleTone(
    underlay: WyuGlassUnderlay?,
    darkTheme: Boolean,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
): ScheduleCanvasTone {
    val luminance = underlay?.meanLuminance(left, top, right, bottom)
    val light = luminance?.let { it >= 0.56f } ?: !darkTheme
    return if (light) {
        ScheduleCanvasTone(
            light = true,
            primary = Color(0xFF0E1015),
            secondary = Color(0xFF22262D),
            tertiary = Color(0xFF3D424C),
            halo = Color.White.copy(alpha = 0.72f),
            grid = Color.Black.copy(alpha = 0.13f),
        )
    } else {
        ScheduleCanvasTone(
            light = false,
            primary = Color(0xFFF8F9FB),
            secondary = Color(0xFFE4E7ED),
            tertiary = Color(0xFFC6CBD6),
            halo = Color.Black.copy(alpha = 0.62f),
            grid = Color.White.copy(alpha = 0.16f),
        )
    }
}

private fun WyuGlassUnderlay.meanLuminance(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
): Float? {
    val source = bitmap
    if (source.width <= 0 || source.height <= 0) return null
    return runCatching {
        val x0 = (source.width * left).toInt().coerceIn(0, source.width - 1)
        val x1 = (source.width * right).toInt().coerceIn(x0, source.width - 1)
        val y0 = (source.height * top).toInt().coerceIn(0, source.height - 1)
        val y1 = (source.height * bottom).toInt().coerceIn(y0, source.height - 1)
        val stepX = ((x1 - x0) / 6).coerceAtLeast(1)
        val stepY = ((y1 - y0) / 6).coerceAtLeast(1)
        var sum = 0f
        var count = 0
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                val color = source.getPixel(x, y)
                val red = (color shr 16 and 0xFF) / 255f
                val green = (color shr 8 and 0xFF) / 255f
                val blue = (color and 0xFF) / 255f
                sum += 0.2126f * red + 0.7152f * green + 0.0722f * blue
                count++
                x += stepX
            }
            y += stepY
        }
        if (count == 0) null else sum / count
    }.getOrNull()
}

@Composable
private fun rememberScheduleAxisTone(): ScheduleCanvasTone {
    val dark = LocalWyuDarkTheme.current
    val underlay = LocalWyuGlassUnderlay.current
    return remember(underlay, dark) {
        scheduleTone(underlay, dark, left = 0f, top = 0.2f, right = 0.13f, bottom = 0.94f)
    }
}

@Composable
private fun rememberScheduleGridTone(): ScheduleCanvasTone {
    val dark = LocalWyuDarkTheme.current
    val underlay = LocalWyuGlassUnderlay.current
    return remember(underlay, dark) {
        scheduleTone(underlay, dark, left = 0.03f, top = 0.2f, right = 0.97f, bottom = 0.94f)
    }
}

@Composable
private fun scheduleAccent(tone: ScheduleCanvasTone): Color {
    val primary = MiuixTheme.colorScheme.primary
    return remember(primary, tone.light) {
        if (tone.light) primary else lerp(primary, Color.White, 0.5f)
    }
}

private fun scheduleShadow(tone: ScheduleCanvasTone): Shadow =
    Shadow(color = tone.halo, blurRadius = 2.5f)

internal data class SelectedCourse(
    val course: ScheduleCourse,
    val date: LocalDate,
    val week: Int,
)

@Composable
fun ScheduleScreen(
    vm: ScheduleViewModel,
    authVm: AuthViewModel,
    onLogin: () -> Unit,
    onBack: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val authUi by authVm.ui.collectAsState()

    LaunchedEffect(Unit) { vm.onEnter() }
    LaunchedEffect(authUi.loggedIn, authUi.restoring) {
        if (!authUi.restoring && authUi.loggedIn) vm.onAuthReady()
    }
    OnResumeEffect { vm.syncCurrentWeek() }

    val data = ui.data
    when {
        // Cached timetable wins over everything: a missing session must never
        // replace data that is already on this device with a login prompt.
        data != null -> ScheduleContent(
            vm = vm,
            ui = ui,
            data = data,
            authLoggedIn = authUi.loggedIn,
            onBack = onBack,
            onLogin = onLogin,
        )

        // A silent re-login is still running; ask for a login only once it has
        // actually failed.
        authUi.restoring || authUi.autoLoggingIn || authUi.loggingOut ->
            ScheduleLoadingScreen(onBack = onBack)

        !authUi.loggedIn -> ScheduleLoginScreen(
            error = ui.error,
            onLogin = onLogin,
            onBack = onBack,
        )

        ui.loading || ui.error == null -> ScheduleLoadingScreen(onBack = onBack)

        else -> ScheduleErrorScreen(
            message = ui.error.orEmpty(),
            onRetry = { vm.refresh(showNotice = true) },
            onBack = onBack,
        )
    }
}

@Composable
private fun ScheduleContent(
    vm: ScheduleViewModel,
    ui: ScheduleUiState,
    data: ScheduleData,
    authLoggedIn: Boolean,
    onBack: () -> Unit,
    onLogin: () -> Unit,
) {
    val weeklyScrollState = rememberScrollState()
    var showSettings by remember { mutableStateOf(false) }
    var selectedCourse by remember { mutableStateOf<SelectedCourse?>(null) }
    var showCourseDetail by remember { mutableStateOf(false) }
    var showWeekendHint by remember { mutableStateOf(vm.shouldShowWeekendHint()) }
    // 顶栏「更多」的菜单挂在这层的 Box 上：玻璃菜单在父布局内绘制并铺满，
    // 只有放到铺满整页的 Box 里才不会被 48dp 的按钮槽裁掉。
    var showActions by remember { mutableStateOf(false) }
    val actionsAnchor = rememberGlassPopupAnchor()
    val actionsEntries = remember(ui.refreshing, authLoggedIn) {
        listOf(
            wyuMenuGroup(
                DropdownItem(
                    text = if (ui.refreshing) "正在刷新…" else "刷新课表",
                    enabled = !ui.refreshing,
                    onClick = { if (authLoggedIn) vm.refresh(showNotice = true) else onLogin() },
                ),
            ),
            wyuMenuGroup(
                DropdownItem(
                    text = "课表设置",
                    onClick = { showSettings = true },
                ),
            ),
        )
    }
    val now = rememberCurrentMinute()
    val today = now.toLocalDate()
    val currentWeek = data.currentWeek(ui.weekAnchor, today)
    val maxWeek = data.maxWeek.coerceAtLeast(1)
    // One horizontal page per week: the pager owns the drag, the fling and the
    // settle, so swipes chain without waiting for anything.
    val pagerState = rememberPagerState(
        initialPage = (ui.selectedWeek - 1).coerceIn(0, maxWeek - 1),
    ) { maxWeek }
    val liveSelectedWeek = rememberUpdatedState(ui.selectedWeek)
    LaunchedEffect(pagerState, maxWeek) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            val target = (page + 1).coerceIn(1, maxWeek)
            if (target != liveSelectedWeek.value) vm.selectWeek(target)
        }
    }
    // Slider / 返回本周 jump the pager without an animation: the timetable is
    // not what is being dragged, so snapping keeps the two in step.
    LaunchedEffect(ui.selectedWeek, maxWeek) {
        val target = (ui.selectedWeek - 1).coerceIn(0, maxWeek - 1)
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
    }

    WyuNoticeToast(ui.notice?.message) { vm.consumeNotice() }

    // 顶栏渐进模糊只跟课表自己的滚动走：网格还没滑到顶栏时不加模糊，
    // 第一节课的表头压到栏下才开始渐入。日期带是固定的，所以起点用栏高，
    // 而不是内容自己的 padding。
    val blurDensity = LocalDensity.current
    val topBlurProgress = remember(weeklyScrollState, blurDensity) {
        derivedStateOf {
            val onset = with(blurDensity) { ScheduleTopBlurOnset.toPx() }
            val ramp = with(blurDensity) { ScheduleTopBlurRamp.toPx() }
            ((weeklyScrollState.value - onset) / ramp).coerceIn(0f, 1f)
        }
    }

    WyuPageScaffold(
        progress = { topBlurProgress.value },
        topBarBlur = true,
        overlay = {
            ScheduleOverlay(
                data = data,
                ui = ui,
                today = today,
                currentWeek = currentWeek,
                onSelectWeek = vm::selectWeek,
            )
        },
        // 菜单挂在脚手架最顶层：既压得住顶栏，又能拿到页面录制层做玻璃采样。
        popupLayer = { backdrop ->
            WyuTopBarMoreMenu(
                show = showActions,
                onDismiss = { showActions = false },
                anchor = actionsAnchor,
                backdrop = backdrop,
                entries = actionsEntries,
            )
        },
        topBar = {
            WyuActionBar(
                title = "课表",
                collapsedFraction = { 1f },
                largeTitle = false,
                navigationIcon = {
                    WyuTopBarIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                    )
                },
                actions = {
                    WyuTopBarMoreButton(
                        popupAnchor = actionsAnchor,
                        onClick = { showActions = true },
                    )
                },
            )
        },
    ) { padding ->
        WeeklyTab(
            data = data,
            ui = ui,
            today = today,
            scrollState = weeklyScrollState,
            topInset = padding.calculateTopPadding() - 56.dp,
            bottomInset = WindowInsets.navigationBars
                .asPaddingValues()
                .calculateBottomPadding(),
            pagerState = pagerState,
            onCourseClick = { course, date ->
                selectedCourse = SelectedCourse(course, date, ui.selectedWeek)
                showCourseDetail = true
            },
        )
    }

    ScheduleSettingsDialog(
        show = showSettings,
        data = data,
        ui = ui,
        currentWeek = currentWeek,
        onToggleWeekend = vm::setSmartWeekend,
        onCalibrateWeek = vm::calibrateWeek,
        onDismiss = { showSettings = false },
    )

    selectedCourse?.let { selection ->
        ScheduleCourseDialog(
            selection = selection,
            show = showCourseDetail,
            termName = data.termName,
            onDismiss = { showCourseDetail = false },
        )
    }

    WeekendHintDialog(
        show = showWeekendHint,
        onDismiss = {
            showWeekendHint = false
            vm.dismissWeekendHint()
        },
    )
}


@Composable
private fun ScheduleOverlay(
    data: ScheduleData,
    ui: ScheduleUiState,
    today: LocalDate,
    currentWeek: Int,
    onSelectWeek: (Int) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val morph = WyuMorphPageState.contentProgress
                val scale = 1f - WyuMorphPageState.ContentShrink * (1f - morph)
                scaleX = scale
                scaleY = scale
                translationY = (1f - morph) * WyuMorphPageState.ContentLift.toPx()
            },
    ) {
        // The dates get their own capsule right under the bar: they stay put
        // while the grid scrolls under them, and the bar keeps no title.
        ScheduleDateCapsule(
            data = data,
            ui = ui,
            today = today,
            currentWeek = currentWeek,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                // The capsule carries the same hairline and right gutter as
                // the grid, so its dates line up with the columns exactly.
                .padding(top = rememberWyuStatusBarTopInset() + ScheduleDateCapsuleTop),
        )
        // 底部是一条原生 Miuix 滑条：值就是周次，拖动即跳周，右侧仍是
        // 「返回本周」玻璃胶囊，两者共用一条基线。
        val maxWeek = data.maxWeek.coerceAtLeast(1)
        val isCurrentWeek = ui.selectedWeek == currentWeek
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = ScheduleBottomBarInset,
                    end = ScheduleBottomBarInset,
                    bottom = ScheduleBottomControlGap,
                )
                .navigationBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                value = ui.selectedWeek.toFloat(),
                onValueChange = { onSelectWeek(it.roundToInt()) },
                modifier = Modifier
                    .weight(1f)
                    .padding(end = ScheduleBottomBarPillGap),
                valueRange = 1f..maxWeek.toFloat(),
                // 滑条自己只有 28dp，撑到和胶囊同高，两者中线才对得上。
                height = ScheduleBottomControlHeight,
                // 每一周一个档位：steps 是两端之间的档位数，所以是 maxWeek-2。
                steps = (maxWeek - 2).coerceAtLeast(0),
                // 触感交回 Miuix 自带的档位反馈。
                hapticEffect = SliderDefaults.SliderHapticEffect.Step,
            )
            WyuGlassPillButton(
                text = if (isCurrentWeek) "本周" else "返回本周",
                contentDescription = if (isCurrentWeek) "当前是本周" else "返回本周",
                enabled = !isCurrentWeek,
                onClick = { onSelectWeek(currentWeek) },
                width = ScheduleWeekPillWidth,
            )
        }
    }
}

@Composable
private fun ScheduleDateCapsule(
    data: ScheduleData,
    ui: ScheduleUiState,
    today: LocalDate,
    currentWeek: Int,
    modifier: Modifier = Modifier,
) {
    val selectedWeek = ui.selectedWeek
    val monday = data.mondayOfWeek(ui.weekAnchor, selectedWeek)
    // 智能周末：只放到这一周真正有课的最后一天。周六有课放周六，周日有课才
    // 放到周日；关闭智能显示时固定七天。
    val targetDays = if (ui.smartWeekend) data.weekendColumnCount(selectedWeek) else 7
    // 列宽连续变化，而不是凭空多出一列：周六、周日两列的权重各自从 0 涨到 1，
    // 工作日随之收窄，日期轴看起来就是被自然压紧。两列分开动画，才能在
    // 「只加周六」和「加周一到周日」之间平滑过渡。
    val saturdayWeight by animateFloatAsState(
        targetValue = if (targetDays >= 6) 1f else 0f,
        animationSpec = ScheduleWeekendTween,
        label = "scheduleSaturdayColumn",
    )
    val sundayWeight by animateFloatAsState(
        targetValue = if (targetDays >= 7) 1f else 0f,
        animationSpec = ScheduleWeekendTween,
        label = "scheduleSundayColumn",
    )
    // 日期轴与时间轴用同一个取色源：两栏是同一根轴线，各自按所在区域亮度取样会
    // 出现一栏近黑、一栏近白。统一采时间轴那块区域，两轴永远同色。
    val tone = rememberScheduleAxisTone()
    val accent = scheduleAccent(tone)
    Row(
        modifier = modifier
            .height(ScheduleDateCapsuleHeight)
            .clipToBounds()
            .padding(start = ScheduleAxisLeftInset, end = SchedulePageGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScheduleWeekLabel(
            week = selectedWeek,
            isCurrentWeek = selectedWeek == currentWeek,
            tone = tone,
            accent = accent,
        )
        for (day in 1..5) {
            ScheduleWeekdayHeaderCell(
                day = day,
                date = monday.plusDays((day - 1).toLong()),
                today = today,
                tone = tone,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
        }
        for ((day, weekendWeight) in listOf(6 to saturdayWeight, 7 to sundayWeight)) {
            ScheduleWeekdayHeaderCell(
                day = day,
                date = monday.plusDays((day - 1).toLong()),
                today = today,
                tone = tone,
                accent = accent,
                modifier = Modifier
                    .weight(weekendWeight.coerceAtLeast(0.0001f))
                    .clipToBounds()
                    .graphicsLayer { alpha = weekendWeight },
            )
        }
    }
}

/**
 * Week number sitting in the axis column, so the dates stay over the columns
 * they belong to. The jump back to the current week is the glass pill next to
 * the slider, not this label.
 */
@Composable
private fun ScheduleWeekLabel(
    week: Int,
    isCurrentWeek: Boolean,
    tone: ScheduleCanvasTone,
    accent: Color,
) {
    Box(
        modifier = Modifier.width(ScheduleAxisWidth),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "${week}周",
            style = TextStyle(
                fontSize = 12.sp,
                lineHeight = 15.sp,
                shadow = scheduleShadow(tone),
            ),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = if (isCurrentWeek) accent else tone.primary,
        )
    }
}

@Composable
private fun ScheduleWeekdayHeaderCell(
    day: Int,
    date: LocalDate,
    today: LocalDate,
    tone: ScheduleCanvasTone,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val isToday = date == today
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = scheduleWeekdayLabels[day - 1],
            style = TextStyle(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                shadow = scheduleShadow(tone),
            ),
            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            color = if (isToday) accent else tone.secondary,
        )
        Text(
            text = "${date.monthValue}/${date.dayOfMonth}",
            style = TextStyle(
                fontSize = 9.sp,
                lineHeight = 11.sp,
                shadow = scheduleShadow(tone),
            ),
            maxLines = 1,
            color = if (isToday) accent else tone.tertiary,
        )
    }
}

@Composable
private fun WeeklyTab(
    data: ScheduleData,
    ui: ScheduleUiState,
    today: LocalDate,
    scrollState: androidx.compose.foundation.ScrollState,
    topInset: androidx.compose.ui.unit.Dp,
    bottomInset: androidx.compose.ui.unit.Dp,
    pagerState: PagerState,
    onCourseClick: (ScheduleCourse, LocalDate) -> Unit,
) {
    val sectionCount = data.sections.size.coerceAtLeast(1)
    val totalHeight = ScheduleWeekRowHeight * sectionCount
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        Spacer(Modifier.height(topInset + ScheduleWeeklyTopSpacer))
        Row(Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .height(totalHeight),
                // Neighbouring weeks are laid out before they slide in: a week
                // that grows to seven columns must already be arranged when
                // the date band starts widening.
                beyondViewportPageCount = 1,
            ) { page ->
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(ScheduleAxisLeftInset))
                    // 时间轴搬进每周页：它和这一页的网格同属一层，横滑时整列
                    // 跟着页面一起走，而不是原地冻结。
                    ScheduleTimeAxis(
                        sections = data.sections,
                        totalHeight = totalHeight,
                    )
                    ScheduleWeekColumns(
                        data = data,
                        week = page + 1,
                        monday = data.mondayOfWeek(ui.weekAnchor, page + 1),
                        // 智能周末按页计算：只排到这一页真正有课的最后一天；
                        // 关闭后固定七列。
                        dayCount = if (ui.smartWeekend) {
                            data.weekendColumnCount(page + 1)
                        } else {
                            7
                        },
                        today = today,
                        onCourseClick = onCourseClick,
                        // The page runs to the screen edge so a swipe is never
                        // cut off by the page gutter; the columns keep the gutter.
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SchedulePageGutter),
                    )
                }
            }
        }
        // The week header is drawn over the bottom of the page, so the grid has
        // to be able to scroll clear of it: card + gaps + navigation bar.
        Spacer(Modifier.height(bottomInset + ScheduleBottomSpacer))
    }
}

/** The time column of one week page. It has no glass any more: the labels sit
 *  straight on the wallpaper and pick their own contrast from the tone beneath
 *  them. It lives inside the pager, so it slides with the grid. */
@Composable
private fun ScheduleTimeAxis(
    sections: List<ScheduleSection>,
    totalHeight: androidx.compose.ui.unit.Dp,
) {
    val tone = rememberScheduleAxisTone()
    Box(
        modifier = Modifier
            .width(ScheduleAxisWidth)
            .height(totalHeight),
    ) {
        WeekTimeAxis(
            sections = sections,
            totalHeight = totalHeight,
            tone = tone,
        )
    }
}

@Composable
private fun ScheduleWeekColumns(
    data: ScheduleData,
    week: Int,
    monday: LocalDate,
    dayCount: Int,
    today: LocalDate,
    onCourseClick: (ScheduleCourse, LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sectionCount = data.sections.size.coerceAtLeast(1)
    val totalHeight = ScheduleWeekRowHeight * sectionCount
    val tone = rememberScheduleGridTone()
    val gridColor = tone.grid
    // The today marker must not reuse a course-palette colour: a neutral wash
    // plus an accent outline keeps it distinct from every pastel course block.
    val accent = scheduleAccent(tone)
    val todayTint = if (tone.light) {
        Color.Black.copy(alpha = 0.05f)
    } else {
        Color.White.copy(alpha = 0.07f)
    }
    val todayOutline = accent.copy(alpha = 0.5f)

    // No container: the grid is drawn straight on the page and each course
    // block brings its own glass, so the wallpaper keeps showing between the
    // cells instead of sitting behind one big panel.
    Row(
        modifier
            .fillMaxWidth()
            .height(totalHeight),
    ) {
        for (day in 1..dayCount) {
            val date = monday.plusDays((day - 1).toLong())
            WeekDayColumn(
                courses = data.coursesOn(day, week),
                week = week,
                sectionCount = sectionCount,
                totalHeight = totalHeight,
                isToday = date == today,
                isLastDay = day == dayCount,
                gridColor = gridColor,
                todayTint = todayTint,
                todayOutline = todayOutline,
                modifier = Modifier.weight(1f),
                onCourseClick = { course -> onCourseClick(course, date) },
            )
        }
    }
}

@Composable
private fun WeekDayColumn(
    courses: List<ScheduleCourse>,
    week: Int,
    sectionCount: Int,
    totalHeight: androidx.compose.ui.unit.Dp,
    isToday: Boolean,
    isLastDay: Boolean,
    gridColor: Color,
    todayTint: Color,
    todayOutline: Color,
    modifier: Modifier = Modifier,
    onCourseClick: (ScheduleCourse) -> Unit,
) {
    val rowHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        ScheduleWeekRowHeight.toPx()
    }
    val blockShape = remember { RoundedCornerShape(11.dp) }
    Box(
        modifier = modifier
            .height(totalHeight)
            .drawBehind {
                if (isToday) {
                    val corner = CornerRadius(12.dp.toPx())
                    drawRoundRect(color = todayTint, cornerRadius = corner)
                    drawRoundRect(
                        color = todayOutline,
                        cornerRadius = corner,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                val stroke = 0.5.dp.toPx()
                for (index in 1 until sectionCount) {
                    val y = rowHeightPx * index
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = stroke,
                    )
                }
                // The last column ends at the screen edge; a rule there would
                // read as a border around the wallpaper.
                if (!isLastDay) {
                    drawLine(
                        color = gridColor,
                        start = Offset(size.width - stroke / 2f, 0f),
                        end = Offset(size.width - stroke / 2f, size.height),
                        strokeWidth = stroke,
                    )
                }
            },
    ) {
        for (course in courses) {
            val start = course.startSection.coerceIn(1, sectionCount)
            val end = course.endSection.coerceIn(start, sectionCount)
            val span = end - start + 1
            val (background, content) = courseColors(course)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = ScheduleWeekRowHeight * (start - 1) + 2.dp)
                    .height(ScheduleWeekRowHeight * span - 4.dp)
                    .padding(horizontal = 2.dp)
                    .clip(blockShape)
                    .courseGlass(blockShape, background)
                    .clickable { onCourseClick(course) }
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = course.name,
                    style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = if (span >= 2) 4 else 2,
                    overflow = TextOverflow.Clip,
                )
                if (course.roomForWeek(week).isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = course.roomForWeek(week),
                        style = TextStyle(fontSize = 8.sp),
                        color = content.copy(alpha = 0.82f),
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 5.sp,
                            maxFontSize = 8.sp,
                            stepSize = 0.5.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekTimeAxis(
    sections: List<ScheduleSection>,
    totalHeight: androidx.compose.ui.unit.Dp,
    tone: ScheduleCanvasTone,
) {
    val shadow = scheduleShadow(tone)
    // No row rules: there is no card edge left to cut across.
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        sections.forEach { section ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ScheduleWeekRowHeight)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = section.number.toString(),
                    style = TextStyle(
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        shadow = shadow,
                    ),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    color = tone.secondary,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = section.start,
                    style = TextStyle(
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        shadow = shadow,
                    ),
                    maxLines = 1,
                    color = tone.tertiary,
                )
                Text(
                    text = section.end,
                    style = TextStyle(
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        shadow = shadow,
                    ),
                    maxLines = 1,
                    color = tone.tertiary,
                )
            }
        }
    }
}

/**
 * The course block's own glass: the wallpaper's pre-blurred copy sits behind
 * the tint, so the block frosts whatever the page is showing without needing a
 * card container. Soft glass uses its underlay, plain mode the Gaussian one;
 * with a stock (gradient) wallpaper there is no bitmap to sample and only the
 * tint remains.
 */
@Composable
private fun Modifier.courseGlass(shape: Shape, tint: Color): Modifier {
    val glassStyle = rememberWyuGlassStyle()
    val underlay = LocalWyuGlassUnderlay.current
    val gaussian = LocalWyuGaussianUnderlay.current
    val wallpaper = LocalWyuGlassBackdrop.current
    val dark = glassStyle.dark
    val blur = when {
        // 课程块很小，液态玻璃用收窄的边缘参数，避免 rim 吃掉整块高度。
        // 烘焙底图可用时直接采样静态位图，与液态玻璃卡片的烘焙层一致。
        glassStyle.liquidGlass && underlay != null ->
            wyuLiquidGlass(
                backdrop = null,
                underlay = underlay,
                shape = shape,
                cornerRadius = 11.dp,
                tuning = glassStyle.liquidTuning,
                dark = dark,
                baseTint = Color.Transparent,
                shapeEdgePx = 40f,
                shapeEdgePow = 2.2f,
                refractionThicknessPx = 56f,
                reflectionThicknessPx = 800f,
            )
        glassStyle.liquidGlass && wallpaper != null ->
            wyuLiquidGlass(
                backdrop = wallpaper,
                shape = shape,
                cornerRadius = 11.dp,
                tuning = glassStyle.liquidTuning,
                dark = dark,
                baseTint = Color.Transparent,
                blurPercent = glassStyle.liquidBlur,
                shapeEdgePx = 40f,
                shapeEdgePow = 2.2f,
                refractionThicknessPx = 56f,
                reflectionThicknessPx = 800f,
            )
        glassStyle.softGlass && !glassStyle.liquid && underlay != null ->
            wyuCardGlass(
                underlay = underlay,
                shape = shape,
                cornerRadius = 11.dp,
                style = wyuUpstreamGlassStyle(glassStyle.tuning, dark, glassStyle.blur),
                tint = Color.Transparent,
            )
        glassStyle.softGlass && !glassStyle.liquid && wallpaper != null && LocalWyuGlassReady.current ->
            wyuUpstreamCardGlass(
                backdrop = wallpaper,
                cornerRadius = 11.dp,
                tuning = glassStyle.tuning,
                dark = dark,
                blurPercent = glassStyle.blur,
                tint = Color.Transparent,
            )
        // 兜底两档不判设备支持：开关打开且只有底图时，能模糊就先模糊。
        glassStyle.softGlassOn && underlay != null -> wyuWallpaperBlur(underlay, shape)
        !glassStyle.softGlassOn && gaussian != null -> wyuWallpaperBlur(gaussian, shape)
        wallpaper != null ->
            textureBlur(backdrop = wallpaper, shape = shape, blurRadius = CourseBlurRadius)
        else -> this
    }
    val rim = Color.White.copy(alpha = if (dark) 0.10f else 0.32f)
    return blur
        .background(tint.copy(alpha = if (dark) 0.70f else 0.68f), shape)
        .border(
            width = 0.7.dp,
            brush = Brush.verticalGradient(
                listOf(rim, rim.copy(alpha = rim.alpha * 0.2f)),
            ),
            shape = shape,
        )
}

@Composable
private fun courseColors(course: ScheduleCourse): Pair<Color, Color> {
    val palette = if (LocalWyuDarkTheme.current) DarkCourseColors else LightCourseColors
    val seed = course.name
    return palette[abs(seed.hashCode()) % palette.size]
}

@Composable
private fun WeekendHintDialog(show: Boolean, onDismiss: () -> Unit) {
    WyuOverlayDialog(
        show = show,
        title = "小提示",
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "周末课表",
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "智能显示默认开启：周六有课就显示周六，周日也有课才显示到周日；整周都没有周末课时只显示周一到周五。关闭后固定显示七天。",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(20.dp))
            WyuDialogButton(text = "知道了", onClick = onDismiss)
        }
    }
}

@Composable
internal fun ScheduleCourseDialog(
    selection: SelectedCourse,
    show: Boolean,
    termName: String,
    onDismiss: () -> Unit,
) {
    val course = selection.course
    WyuOverlayDialog(
        show = show,
        title = "课程详情",
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = course.name,
                style = MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${weekdayLabel(selection.date, short = false)} · " +
                    "${selection.date.monthValue}月${selection.date.dayOfMonth}日 · " +
                    "第 ${selection.week} 周",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(14.dp))
            CourseDetailRow(label = "时间", value = courseTimeText(course))
            CourseDetailDivider()
            CourseDetailRow(
                label = "地点",
                value = course.roomSummary().ifBlank { "未填写" },
            )
            CourseDetailDivider()
            CourseDetailRow(label = "教师", value = course.teacher.ifBlank { "未填写" })
            if (course.className.isNotBlank()) {
                CourseDetailDivider()
                CourseDetailRow(label = "班级", value = course.className)
            }
            CourseDetailDivider()
            CourseDetailRow(label = "周次", value = formatCourseWeeks(course.weeks))
            CourseDetailDivider()
            CourseDetailRow(label = "学期", value = termName)
            Spacer(Modifier.height(20.dp))
            WyuDialogButton(text = "知道了", onClick = onDismiss)
        }
    }
}

@Composable
private fun CourseDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            modifier = Modifier
                .width(42.dp)
                .padding(top = 2.dp),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CourseDetailDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.16f)),
    )
}

internal fun courseTimeText(course: ScheduleCourse): String {
    val start = course.startTime.ifBlank {
        ScheduleSections.defaultStart(course.startSection).orEmpty()
    }
    val end = course.endTime.ifBlank {
        ScheduleSections.defaultEnd(course.endSection).orEmpty()
    }
    val sections = if (course.startSection == course.endSection) {
        "第 ${course.startSection} 节"
    } else {
        "第 ${course.startSection}-${course.endSection} 节"
    }
    return if (start.isBlank() && end.isBlank()) {
        sections
    } else {
        "$sections\n${start.ifBlank { "—" }} – ${end.ifBlank { "—" }}"
    }
}

internal fun formatCourseWeeks(weeks: Set<Int>): String {
    val sorted = weeks.sorted()
    if (sorted.isEmpty()) return "未填写"
    val arithmeticByTwo = sorted.size >= 3 &&
        (sorted.first()..sorted.last() step 2).toList() == sorted
    if (arithmeticByTwo) {
        val parity = if (sorted.first() % 2 == 1) "单周" else "双周"
        return "${sorted.first()}-${sorted.last()}$parity"
    }
    val ranges = mutableListOf<IntRange>()
    var rangeStart = sorted.first()
    var previous = rangeStart
    for (week in sorted.drop(1)) {
        if (week == previous + 1) {
            previous = week
        } else {
            ranges += rangeStart..previous
            rangeStart = week
            previous = week
        }
    }
    ranges += rangeStart..previous
    val label = ranges.joinToString("、") { range ->
        if (range.first == range.last) "${range.first}" else "${range.first}-${range.last}"
    }
    return "${label}周"
}

@Composable
private fun ScheduleSettingsDialog(
    show: Boolean,
    data: ScheduleData,
    ui: ScheduleUiState,
    currentWeek: Int,
    onToggleWeekend: (Boolean) -> Unit,
    onCalibrateWeek: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    WyuOverlayDialog(
        show = show,
        title = "课表设置",
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "智能显示周六日",
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "关闭时始终显示七天；开启后按周判断，只在周末有课时多显示周六、周日",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.width(16.dp))
            Switch(
                checked = ui.smartWeekend,
                onCheckedChange = onToggleWeekend,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.24f)),
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "当前周次",
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "把本周设为第 $currentWeek 周",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            WeekStepperButton(
                text = "−",
                enabled = currentWeek > 1,
                onClick = { onCalibrateWeek(currentWeek - 1) },
            )
            Text(
                text = currentWeek.toString(),
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(40.dp),
            )
            WeekStepperButton(
                text = "+",
                enabled = currentWeek < data.maxWeek,
                onClick = { onCalibrateWeek(currentWeek + 1) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "教务系统不返回当前周次，日期与今日课程会按这里的设置推算。",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "学期：${data.termName}",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = "更新于 ${formatClockStamp(data.fetchedAt)}",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(18.dp))
        WyuDialogButton(
            text = "完成",
            onClick = onDismiss,
        )
    }
}

@Composable
private fun WeekStepperButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        minWidth = 36.dp,
        minHeight = 36.dp,
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(0.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.headline2,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun ScheduleLoginScreen(
    error: String?,
    onLogin: () -> Unit,
    onBack: () -> Unit,
    title: String = "课表",
) {
    ScheduleStatePage(title = title, onBack = onBack) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "登录后导入课表",
            style = MiuixTheme.textStyles.title2,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "登录校园统一身份认证后，会从教务系统读取本学期课表。",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        if (error != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = error,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(28.dp))
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = "登录统一身份认证",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "课表只缓存在本机；不会上传到其他服务。",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ScheduleLoadingScreen(onBack: () -> Unit, title: String = "课表") {
    ScheduleStatePage(title = title, onBack = onBack) {
        CircularProgressIndicator()
    }
}

@Composable
internal fun ScheduleErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    title: String = "课表",
) {
    ScheduleStatePage(title = title, onBack = onBack) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "课表加载失败",
            style = MiuixTheme.textStyles.title2,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(
                text = "重试",
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
internal fun ScheduleStatePage(
    onBack: () -> Unit,
    title: String = "课表",
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    WyuPageScaffold(
        progress = { 0f },
        topBarBlur = false,
        topBar = {
            WyuActionBar(
                title = title,
                collapsedFraction = { 1f },
                largeTitle = false,
                navigationIcon = {
                    WyuTopBarIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

