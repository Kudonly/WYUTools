package com.wyutools.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.wyutools.app.auth.AuthViewModel
import com.wyutools.app.exam.ExamData
import com.wyutools.app.exam.ExamEntry
import com.wyutools.app.exam.ExamUiState
import com.wyutools.app.exam.ExamViewModel
// Shared Button from WyuGlass.kt keeps the haptic tick and glass styling.
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 考试安排：数据来自教务系统的「学生考试安排」接口，与课表共用同一个会话，
 * 所以这页只负责把 [ExamData] 排成时间轴 —— 顶部一张总览，下面按日期分组的
 * 考场卡片。
 */
@Composable
fun ExamScreen(
    vm: ExamViewModel,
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
    WyuNoticeToast(ui.notice) { vm.consumeNotice() }

    val data = ui.data
    when {
        // 有缓存就先给缓存：会话掉了也不该把已经查到的考场信息换成登录页。
        data != null -> ExamContent(
            ui = ui,
            data = data,
            onRefresh = { vm.refresh(showNotice = true) },
            onBack = onBack,
        )

        authUi.restoring || authUi.autoLoggingIn || authUi.loggingOut ->
            AcademicLoadingPage("考试", onBack)

        !authUi.loggedIn -> AcademicStatePage("考试", onBack) {
            AcademicLoginPrompt(
                icon = Icons.Outlined.CalendarMonth,
                title = "登录后查看考试",
                body = "登录校园统一身份认证后，会从教务系统读取本学期的考试时间、考场与座位。",
                error = ui.error,
                onLogin = onLogin,
            )
        }

        ui.loading || ui.error == null -> AcademicLoadingPage("考试", onBack)

        else -> AcademicErrorPage(
            title = "考试",
            heading = "考试安排加载失败",
            message = ui.error ?: "考试安排加载失败，请稍后重试。",
            onBack = onBack,
            onRetry = { vm.refresh(showNotice = true) },
        )
    }
}

@Composable
private fun ExamContent(
    ui: ExamUiState,
    data: ExamData,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val upcomingListState = rememberLazyListState()
    val pastListState = rememberLazyListState()
    val upcomingFraction = rememberWyuCollapseFraction(upcomingListState)
    val pastFraction = rememberWyuCollapseFraction(pastListState)
    val fraction = rememberWyuPagerCollapseFraction(
        pagerState = pagerState,
        firstFraction = upcomingFraction,
        secondFraction = pastFraction,
    )
    val today = remember { LocalDate.now() }
    val hasExams = data.entries.isNotEmpty()
    val upcoming = remember(data, today) { data.entries.filterTab(0, today) }
    val past = remember(data, today) { data.entries.filterTab(1, today) }
    val next = remember(data, today) { data.nextFrom(today) }
    // 头部（概览卡 + 胶囊）跟着当前页签的列表一起滚走：两页按分页位置混合，
    // 左右滑页时不会一边滚着一边把头部钉死。
    val headerScroll = remember(pagerState, upcomingListState, pastListState) {
        derivedStateOf {
            val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, 1f)
            val first = listHeaderOffset(upcomingListState)
            val second = listHeaderOffset(pastListState)
            first + (second - first) * position
        }
    }
    val onSelect: (Int) -> Unit = { index ->
        if (index != pagerState.currentPage) {
            scope.launch {
                pagerState.animateScrollToPage(
                    page = index,
                    animationSpec = tween(380, easing = WyuTabEasing),
                )
            }
        }
    }

    WyuPageScaffold(
        progress = { fraction.value },
        maskCollapseHeight = WyuLargeTitleHeight,
        topBar = {
            WyuActionBar(
                title = "考试",
                collapsedFraction = { fraction.value },
                navigationIcon = {
                    WyuTopBarIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                    )
                },
                actions = {
                    WyuTopBarIconButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "刷新",
                        onClick = onRefresh,
                        enabled = !ui.refreshing,
                    )
                },
            )
        },
    ) { padding ->
        val contentTop = padding.calculateTopPadding() + 8.dp
        val bottomInset = padding.calculateBottomPadding() + 28.dp
        val density = LocalDensity.current
        // 概览 + 胶囊是两页共用的头部，浮在分页器上方；下面每页列表的首项
        // 留出同等高度的空白，滚走时头部与列表同速上移。
        SubcomposeLayout(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) { constraints ->
            val headerPlaceables = subcompose("exam-header") {
                ExamHeader(
                    data = data,
                    next = next,
                    today = today,
                    showTabs = hasExams,
                    pagerState = pagerState,
                    contentTop = contentTop,
                    onSelect = onSelect,
                )
            }.map { it.measure(constraints.copy(minHeight = 0)) }
            val headerHeight = headerPlaceables.maxOfOrNull { it.height } ?: 0
            val topSpacePx = headerHeight + with(density) { 16.dp.roundToPx() }
            val contentPlaceables = subcompose("exam-pager") {
                if (!hasExams) {
                    ExamTabList(
                        entries = emptyList(),
                        today = today,
                        fetchedAt = data.fetchedAt,
                        listState = upcomingListState,
                        topSpacePx = topSpacePx,
                        bottomInset = bottomInset,
                        emptySlot = { ExamEmptyCard(onRefresh = onRefresh) },
                    )
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        ExamTabList(
                            entries = if (page == 0) upcoming else past,
                            today = today,
                            fetchedAt = data.fetchedAt,
                            listState = if (page == 0) upcomingListState else pastListState,
                            topSpacePx = topSpacePx,
                            bottomInset = bottomInset,
                            emptySlot = {
                                ExamTabEmpty(if (page == 0) "暂无未考考试" else "暂无已考考试")
                            },
                        )
                    }
                }
            }.map { it.measure(constraints) }
            val scroll = headerScroll.value.roundToInt()
            layout(constraints.maxWidth, constraints.maxHeight) {
                contentPlaceables.forEach { it.placeRelative(0, 0) }
                headerPlaceables.forEach { it.placeRelative(0, -scroll) }
            }
        }
    }
}

/** 滚过首项留白后头部已经离开视口，用一个足够大的值把它推到裁切区外。 */
private const val HiddenHeaderOffset = 100_000f

/** 头部随列表滚走的像素：列表首项是等高的留白，滚出首项就视为完全滚走。 */
private fun listHeaderOffset(state: LazyListState): Float =
    if (state.firstVisibleItemIndex > 0) {
        HiddenHeaderOffset
    } else {
        state.firstVisibleItemScrollOffset.toFloat()
    }

@Composable
private fun ExamHeader(
    data: ExamData,
    next: ExamEntry?,
    today: LocalDate,
    showTabs: Boolean,
    pagerState: PagerState,
    contentTop: Dp,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = contentTop, start = 16.dp, end = 16.dp),
    ) {
        ExamOverview(data = data, next = next, today = today)
        if (showTabs) {
            Spacer(Modifier.height(16.dp))
            // 滑块跟分页器的连续位置走，和成绩 / 体育馆同一套联动。
            val selectionFraction = remember(pagerState) {
                { pagerState.currentPage + pagerState.currentPageOffsetFraction }
            }
            CompositionLocalProvider(
                LocalWyuPageBackdrop provides LocalWyuGlassBackdrop.current,
            ) {
                WyuFloatingTabs(
                    options = ExamTabTitles,
                    selectedIndex = pagerState.currentPage,
                    onSelect = onSelect,
                    selectionFraction = selectionFraction,
                    lightThumb = true,
                )
            }
        }
    }
}

@Composable
private fun ExamTabList(
    entries: List<ExamEntry>,
    today: LocalDate,
    fetchedAt: Long,
    listState: LazyListState,
    topSpacePx: Int,
    bottomInset: Dp,
    emptySlot: @Composable () -> Unit,
) {
    // 数据本来就是按日期排好序的，groupBy 保持插入顺序，所以 null 日期（没有
    // 具体考试日、只有周次的安排）自然落在未考的最后。
    val groups = remember(entries) { entries.groupBy { it.date } }
    val topSpace = with(LocalDensity.current) { topSpacePx.toDp() }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomInset),
    ) {
        item(key = "header-space") { Spacer(Modifier.height(topSpace)) }

        if (entries.isEmpty()) {
            item(key = "empty") { emptySlot() }
        }

        groups.forEach { (date, dayEntries) ->
            item(key = "day-${date ?: "unknown"}") {
                DayHeader(date = date, today = today, count = dayEntries.size)
            }
            itemsIndexed(
                items = dayEntries,
                // 同一门课可能有多条安排，key 里带上序号，避免懒加载列表
                // 因为重复 key 抛异常。
                key = { index, entry -> "$index-${entry.key}" },
            ) { _, entry ->
                ExamCard(entry = entry, today = today)
                Spacer(Modifier.height(10.dp))
            }
            item(key = "day-gap-${date ?: "unknown"}") { Spacer(Modifier.height(8.dp)) }
        }

        item(key = "footer") {
            Spacer(Modifier.height(8.dp))
            Text(
                text = buildString {
                    if (fetchedAt > 0) append(updatedStampLabel(fetchedAt))
                    append("数据来自教务系统，考试安排以教务系统为准。")
                },
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

private val ExamTabTitles = listOf("未考", "已考")

/** tab 0 = 未考（今天及以后，含日期待定）；tab 1 = 已考（早于今天，最近的排前面）。 */
private fun List<ExamEntry>.filterTab(tab: Int, today: LocalDate): List<ExamEntry> =
    if (tab == 0) {
        filter { entry ->
            val date = entry.date
            date == null || !date.isBefore(today)
        }
    } else {
        filter { entry ->
            val date = entry.date
            date != null && date.isBefore(today)
        }.reversed()
    }

@Composable
private fun ExamTabEmpty(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = WyuCardCornerRadius,
        samplePageContent = false,
        insideMargin = PaddingValues(24.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ExamOverview(data: ExamData, next: ExamEntry?, today: LocalDate) {
    val primary = MiuixTheme.colorScheme.primary
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = WyuCardCornerRadius,
        samplePageContent = false,
        insideMargin = PaddingValues(20.dp),
    ) {
        Column {
            Text(
                text = data.termName,
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (data.entries.isEmpty()) {
                    "本学期暂无考试安排"
                } else {
                    "共 ${data.entries.size} 场考试"
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        if (next != null) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(rememberWyuSquircle(16.dp))
                    .background(primary.copy(alpha = 0.10f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "下一场",
                            style = MiuixTheme.textStyles.footnote2,
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = countdownLabel(next.date, today),
                            style = MiuixTheme.textStyles.footnote2,
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = next.courseName,
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = listOfNotNull(
                            next.date?.let { dayLabel(it) },
                            next.timeLabel,
                            next.room,
                        ).joinToString(" · "),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else if (data.entries.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "本学期考试已经全部结束。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate?, today: LocalDate, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 列表 16dp 页边距 + 12dp，与顶栏大标题同一条左边线。
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = date?.let(::dayLabel) ?: "时间待定",
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.SemiBold,
        )
        if (date != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = weekdayLabel(date),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            val badge = countdownLabel(date, today)
            if (!date.isBefore(today)) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(rememberWyuSquircle(9.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badge,
                        style = MiuixTheme.textStyles.footnote2.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (count > 1) {
            Text(
                text = "$count 场",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun ExamCard(entry: ExamEntry, today: LocalDate) {
    val primary = MiuixTheme.colorScheme.primary
    val soon = entry.date != null && entry.date == today
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = WyuCardCornerRadius,
        samplePageContent = false,
        insideMargin = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.courseName,
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            entry.kind?.let { kind ->
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(rememberWyuSquircle(9.dp))
                        .background(primary.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = kind,
                        style = MiuixTheme.textStyles.footnote2.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                        maxLines = 1,
                    )
                }
            }
        }
        val time = entry.timeLabel
        val section = entry.sectionLabel
        if (time != null || section != null) {
            Spacer(Modifier.height(10.dp))
            ExamInfoRow(
                text = listOfNotNull(time, section).joinToString(" · "),
                highlight = soon,
            )
        }
        val room = entry.room
        val seat = entry.seat
        if (room != null || seat != null) {
            Spacer(Modifier.height(6.dp))
            ExamInfoRow(
                text = listOfNotNull(
                    room ?: "考场待定",
                    seat?.let { "座位 $it" },
                ).joinToString(" · "),
            )
        }
        entry.methodLabel?.let { method ->
            Spacer(Modifier.height(6.dp))
            ExamInfoRow(text = method)
        }
        entry.invigilators?.let { invigilators ->
            Spacer(Modifier.height(6.dp))
            ExamInfoRow(text = "监考 $invigilators")
        }
        entry.remark?.let { remark ->
            Spacer(Modifier.height(6.dp))
            ExamInfoRow(text = remark)
        }
    }
}

@Composable
private fun ExamInfoRow(text: String, highlight: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (highlight) FontWeight.Medium else FontWeight.Normal,
            color = if (highlight) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExamEmptyCard(onRefresh: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = WyuCardCornerRadius,
        samplePageContent = false,
        insideMargin = PaddingValues(24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "教务系统里还没有本学期的考试安排",
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "考试安排一般在期中、期末前几周由教务处统一发布，发布后下拉刷新就能看到。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(text = "刷新", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private val DayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M 月 d 日", Locale.CHINA)

private fun dayLabel(date: LocalDate): String = date.format(DayFormat).replace(" ", "")

private fun countdownLabel(date: LocalDate?, today: LocalDate): String {
    if (date == null) return "待定"
    val days = ChronoUnit.DAYS.between(today, date)
    return when {
        days < 0L -> "已结束"
        days == 0L -> "今天"
        days == 1L -> "明天"
        days == 2L -> "后天"
        days <= 7L -> "$days 天后"
        else -> "${days / 7} 周后"
    }
}
