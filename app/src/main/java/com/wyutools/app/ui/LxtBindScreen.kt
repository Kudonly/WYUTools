package com.wyutools.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wyutools.app.lxt.LxtApi
import com.wyutools.app.lxt.LxtViewModel
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/** 绑定的四级选择，每一级是独立路由，点击后由 NavHost 的二级转场推入下一级。 */
private const val BindLevelCampus = 0
private const val BindLevelBuilding = 1
private const val BindLevelFloor = 2
private const val BindLevelRoom = 3

@Composable
fun LxtBindScreen(
    vm: LxtViewModel,
    onBack: () -> Unit,
    forValve: Boolean = false,
    level: Int = BindLevelCampus,
    onNext: (Int) -> Unit = {},
    onDone: () -> Unit = onBack,
) {
    val ui by vm.ui.collectAsState()
    val listState = rememberLazyListState()
    val collapseFraction = rememberWyuCollapseFraction(listState)

    // 上一级 / 系统返回统一退回上一级，而不是直接退出整个绑定流程。
    BackHandler(enabled = level > BindLevelCampus) { onBack() }
    LaunchedEffect(level, forValve) { vm.ensureBindLevel(level, forValve) }
    WyuNoticeToast(ui.message) { vm.consumeMessage() }

    // 标题显示上一级已选内容：楼栋页显示校区名，楼层页显示楼栋名，宿舍页显示楼层名。
    val title = when (level) {
        BindLevelCampus -> "选择校区"
        BindLevelBuilding -> ui.bindPath.getOrNull(0)?.name ?: "选择楼栋"
        BindLevelFloor -> ui.bindPath.getOrNull(1)?.name ?: "选择楼层"
        else -> ui.bindPath.getOrNull(2)?.name ?: "选择宿舍"
    }
    val caption = when (level) {
        BindLevelBuilding -> "选择楼栋"
        BindLevelFloor -> "选择楼层"
        BindLevelRoom -> if (forValve) {
            "选择宿舍后将自动查询房间热水机"
        } else {
            "选择宿舍后将自动查询房间冷水表"
        }
        else -> null
    }

    WyuPageScaffold(
        progress = { collapseFraction.value },
        maskCollapseHeight = WyuLargeTitleHeight,
        topBar = {
            WyuActionBar(
                title = title,
                collapsedFraction = { collapseFraction.value },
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
                .padding(top = padding.calculateTopPadding()),
        ) {
            if (caption != null) {
                Text(
                    text = caption,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .padding(start = 32.dp, end = 20.dp)
                        .padding(top = 2.dp, bottom = 8.dp),
                )
            }

            val stateReady = ui.bindLevel == level && ui.bindPath.size == level
            val selectedId = when (level) {
                BindLevelCampus -> ui.bindPath.getOrNull(0)?.id
                BindLevelBuilding -> ui.bindPath.getOrNull(1)?.id
                BindLevelFloor -> ui.bindPath.getOrNull(2)?.id
                else -> ui.bindRoom?.id
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    !stateReady || ui.bindLoading -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                    )

                    ui.bindItems.isEmpty() -> Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = ui.bindError ?: "该层级暂无可选内容",
                            style = MiuixTheme.textStyles.body2,
                            color = if (ui.bindError != null) {
                                MiuixTheme.colorScheme.error
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            text = "重新加载",
                            onClick = { vm.goBindLevel(level) },
                        )
                    }

                    // 校区：每项是一张独立的圆角玻璃卡片，不再包一层整页玻璃卡。
                    level == BindLevelCampus -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(ui.bindItems, key = { it.id }) { node ->
                            BindCampusCard(
                                name = node.name,
                                selected = node.id == selectedId,
                                onClick = {
                                    if (vm.chooseBindItem(node)) {
                                        onNext(BindLevelBuilding)
                                    }
                                },
                            )
                        }
                    }

                    // 楼栋 / 楼层 / 宿舍：无玻璃卡片底，直接排在页面背景上。
                    // 左右各让出 16dp，和校区卡片的页边距对齐；BasicComponent
                    // 自带 16dp 内边距，文字落点与校区卡片内文字基本齐平。
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 2.dp,
                            bottom = 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(ui.bindItems, key = { it.id }) { node ->
                            BasicComponent(
                                title = node.name,
                                endActions = {
                                    if (node.id == selectedId) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                        )
                                    }
                                },
                                onClick = hapticClick {
                                    if (vm.chooseBindItem(node) && level < BindLevelRoom) {
                                        onNext(level + 1)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (level == BindLevelRoom) {
                ui.bindRoom?.let { room ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        val machine = ui.bindMachine
                        val valveUnsupported = forValve && machine != null &&
                            LxtApi.channelWay(machine.deviceVer) == 0
                        val valveIncomplete = forValve && machine != null &&
                            machine.deviceVer.isBlank()
                        Text(
                            text = "已选宿舍：${room.name}",
                            style = MiuixTheme.textStyles.title4,
                        )
                        Spacer(Modifier.height(4.dp))
                        when {
                            !ui.bindMachineChecked -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    size = 16.dp,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (forValve) "正在查询房间热水机…" else "正在查询房间水表…",
                                    style = MiuixTheme.textStyles.footnote1,
                                )
                            }

                            machine != null -> Text(
                                text = buildString {
                                    append(if (forValve) "热水机：" else "冷水表：").append(machine.machineId)
                                    if (machine.deviceMac.isNotEmpty()) {
                                        append("  ·  ").append(machine.deviceMac)
                                    }
                                },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )

                            else -> Text(
                                text = ui.bindError ?: if (forValve) {
                                    "该房间未查询到热水机，无法绑定"
                                } else {
                                    "该房间未查询到冷水表，无法绑定"
                                },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                        if (ui.bindError != null && machine != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ui.bindError.orEmpty(),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                        if (valveUnsupported || valveIncomplete) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (valveIncomplete) {
                                    "设备信息不完整，无法绑定"
                                } else {
                                    "该设备不支持远程开阀，请现场操作"
                                },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { vm.confirmBind(onDone = onDone) },
                            enabled = ui.bindMachineChecked && machine != null &&
                                !valveUnsupported && !valveIncomplete,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text("确认绑定")
                        }
                    }
                }
            }
        }
    }
}

/** 校区选择项：独立圆角矩形玻璃卡片。 */
@Composable
private fun BindCampusCard(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
