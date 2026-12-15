// 拖拽形变与弹簧链移植自 COUI-Kit（com.itos.coui.motion：CouiTouchMotion /
// CouiPressMotion / CouiSpring，MPL-2.0）。手势语义对齐 coui 的 Button：
// Initial 阶段观察触摸，越过触摸阈值后接管移动并消费事件（取消本次点击、不带动父滚动）。

package com.wyutools.app.ui

import android.view.animation.PathInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * COUI 弹簧通道：response（周期，秒）+ bounce（回弹）映射到
 * dampingRatio = 1 - bounce、stiffness = (2π / response)²。
 * 运行中再次 animateTo 会从当前值与速度续接，不跳变；snapTo 才硬重置。
 */
@Stable
internal class WyuSpring(
    initial: Float,
    private val minimumChange: Float = 1f,
) {
    private val holder = FloatValueHolder(initial)
    private var position by mutableFloatStateOf(initial)
    private var needsReset = false
    private var animation = newAnimation()

    var velocity: Float = 0f
        private set

    val value: Float get() = position
    val isRunning: Boolean get() = animation.isRunning

    fun animateTo(
        target: Float,
        response: Float,
        bounce: Float = 0f,
        minimumChange: Float = this.minimumChange,
        velocity: Float? = null,
    ) {
        needsReset = true
        animation.spring.dampingRatio = 1f - bounce
        animation.spring.stiffness = ((2.0 * PI / response) * (2.0 * PI / response)).toFloat()
        animation.setMinimumVisibleChange(minimumChange)
        if (!animation.isRunning) animation.setStartValue(value)
        if (velocity != null) {
            this.velocity = velocity
            animation.setStartVelocity(velocity)
        }
        animation.animateToFinalPosition(target)
    }

    fun snapTo(next: Float) {
        cancelComplete()
        holder.value = next
        position = next
    }

    fun cancel() {
        animation.cancel()
    }

    fun cancelComplete() {
        cancel()
        if (needsReset) {
            animation = newAnimation()
            needsReset = false
        }
        velocity = 0f
    }

    private fun newAnimation(): SpringAnimation = SpringAnimation(holder).apply {
        spring = SpringForce(holder.value)
        setMinimumVisibleChange(minimumChange)
        addUpdateListener { _, next, speed ->
            position = next
            velocity = speed
            // SpringAnimation 在 Choreographer 帧回调里直接写 Compose 状态，
            // 主动刷出快照通知，避免 120Hz 下拖到隔帧才刷新图层。
            Snapshot.sendApplyNotifications()
        }
    }
}

/**
 * 拖拽形变单元（CouiTouchMotion）：
 * - 位移：橡皮筋衰减，最多跟手平移 28dp；
 * - 缩放：最多 1.2 倍（大控件按面积/宽高比递减），沿拖拽方向拉伸、垂直方向
 *   按面积守恒反向压缩，两个轴按拖拽分量加权；
 * - 跟手弹簧 response 0.15s / bounce 0.15；抬手按面积取 0.42~0.45s，
 *   并把抬手速度换算成初速度与回弹。
 */
@Stable
internal class WyuTouchMotion(
    private val density: Float,
    private val deformationEnabled: Boolean = true,
) {
    internal var disposed = false
        private set
    private val scaleXSpring = WyuSpring(1f, 0.0005f)
    private val scaleYSpring = WyuSpring(1f, 0.0005f)
    private val translationXSpring = WyuSpring(0f, 0.5f)
    private val translationYSpring = WyuSpring(0f, 0.5f)
    private val stretchDistance = Math.rint((28f * density).toDouble()).toFloat()
    private val deformDistance = 150f * density
    private var rubberOrigin = Offset.Zero
    private var deformOrigin = Offset.Zero
    private var targetSize = IntSize.Zero
    private var maximumScale = 1.2f
    private var dragging = false
    private var moved = false

    val scaleX: Float get() = scaleXSpring.value
    val scaleY: Float get() = scaleYSpring.value
    val translationX: Float get() = translationXSpring.value
    val translationY: Float get() = translationYSpring.value

    fun begin(position: Offset, size: IntSize) {
        if (disposed) return
        cancel()
        targetSize = size
        maximumScale = maximumScale(size)
        rubberOrigin = position - Offset(
            inverseRubber(translationX, 0.05f, stretchDistance),
            inverseRubber(translationY, 0.05f, stretchDistance),
        )
        val xDominant = scaleX >= scaleY
        val currentScale = if (xDominant) scaleX else scaleY
        val distance = inverseRubber(
            min((currentScale - 1f) / (maximumScale - 1f), 1f) * deformDistance,
            0.55f,
            deformDistance,
        )
        deformOrigin = position - if (xDominant) Offset(distance, 0f) else Offset(0f, distance)
        dragging = true
        moved = translationX != 0f || translationY != 0f || scaleX != 1f || scaleY != 1f
    }

    fun switchPointer(previous: Offset?, next: Offset) {
        if (previous == null) return
        val adjustment = next - previous
        rubberOrigin += adjustment
        deformOrigin += adjustment
    }

    fun move(position: Offset) {
        if (!dragging) return
        val rubberDelta = position - rubberOrigin
        if (abs(rubberDelta.x) >= 5f || abs(rubberDelta.y) >= 5f) {
            moved = true
            translationXSpring.animateTo(rubber(rubberDelta.x, 0.05f, stretchDistance), 0.15f, 0.15f)
            translationYSpring.animateTo(rubber(rubberDelta.y, 0.05f, stretchDistance), 0.15f, 0.15f)
        }
        if (!deformationEnabled) return
        val delta = position - deformOrigin
        val x = abs(delta.x)
        val y = abs(delta.y)
        if (x < 5f && y < 5f) return
        moved = true
        val sx = 1f + (maximumScale - 1f) * rubber(x, 0.55f, deformDistance) / deformDistance
        val sy = 1f + (maximumScale - 1f) * rubber(y, 0.55f, deformDistance) / deformDistance
        val xWeight = x / (x + y)
        val yWeight = y / (x + y)
        val targetX = when {
            y == 0f -> sx
            x == 0f -> 1f / sy
            else -> exp(ln(1f / sy) * yWeight + ln(sx) * xWeight)
        }
        val targetY = when {
            y == 0f -> 1f / sx
            x == 0f -> sy
            else -> exp(yWeight * ln(sy) + xWeight * ln(1f / sx))
        }
        scaleXSpring.animateTo(targetX, 0.15f, 0.15f)
        scaleYSpring.animateTo(targetY, 0.15f, 0.15f)
    }

    fun release(velocity: Offset) {
        if (!dragging) return
        dragging = false
        if (!moved) return
        val smallSide = 56f * density
        val largeSide = 100f * density
        val area = targetSize.width.toFloat() * targetSize.height
        val fraction = ((area - smallSide * smallSide) / (largeSide * largeSide - smallSide * smallSide))
            .coerceIn(0f, 1f)
        val response = 0.42f + (0.45f - 0.42f) * HandUpAreaInterpolator.getInterpolation(fraction)
        releaseAxis(translationXSpring, 0f, velocity.x, response)
        releaseAxis(translationYSpring, 0f, velocity.y, response)
        if (!deformationEnabled) return
        releaseAxis(scaleXSpring, 1f, velocity.x, response)
        releaseAxis(scaleYSpring, 1f, velocity.y, response)
    }

    fun cancel() {
        scaleXSpring.cancel()
        scaleYSpring.cancel()
        translationXSpring.cancel()
        translationYSpring.cancel()
        dragging = false
    }

    fun reset() {
        dragging = false
        moved = false
        scaleXSpring.snapTo(1f)
        scaleYSpring.snapTo(1f)
        translationXSpring.snapTo(0f)
        translationYSpring.snapTo(0f)
    }

    internal fun dispose() {
        disposed = true
        cancel()
    }

    private fun releaseAxis(
        axis: WyuSpring,
        target: Float,
        velocity: Float,
        response: Float,
    ) {
        val rest = abs(axis.value - target)
        if (target == 1f && rest < 0.002f) {
            axis.snapTo(1f)
            return
        }
        // 抬手的归一化距离是 maxStretchDistance（28dp），不是形变上限。
        val initialVelocity = (velocity / max(28f * density, 1f) * rest).coerceIn(-1000f, 1000f)
        val bounce = max(0.65f, min(abs(initialVelocity) / 1000f, 1f))
        axis.animateTo(target, response, bounce, velocity = initialVelocity)
    }

    private fun maximumScale(size: IntSize): Float {
        val area = size.width.toFloat() * size.height
        val shortSide = min(size.width, size.height)
        if (shortSide == 0 || area <= 38416f) return 1.2f
        val aspect = max(size.width, size.height).toFloat() / shortSide
        val decay = min(0.015f * (aspect - 1f) + 0.35f * ln(area / 38416f), 1f)
        return max(1.03f, 1.03f + (1.2f - 1.03f) * (1f - decay))
    }

    private fun rubber(distance: Float, ratio: Float, maximum: Float): Float =
        if (maximum <= 0f) {
            0f
        } else {
            sign(distance) * (1f - 1f / (abs(distance) * ratio / maximum + 1f)) * maximum
        }

    private fun inverseRubber(value: Float, ratio: Float, maximum: Float): Float {
        if (maximum <= 0f) return value
        val magnitude = abs(value)
        if (magnitude >= maximum || ratio <= 0f) return sign(value) * maximum
        return sign(value) * magnitude * maximum / (ratio * (maximum - magnitude))
    }

    private companion object {
        val HandUpAreaInterpolator = PathInterpolator(0.55026454f, 0f, 0.8915344f, 0.18783069f)
    }
}

/**
 * 普通按压弹簧（CouiPressMotion）：小按钮按得深、大块和长条按得浅；
 * 与拖拽形变的缩放增量相加（scale = touchScale + pressScale - 1），不互相替换。
 */
@Stable
internal class WyuPressMotion(
    private val density: Float,
) {
    private val spring = WyuSpring(1f, 0.001f)
    private var disposed = false
    private var candy = false

    val scale: Float get() = spring.value

    fun press(size: IntSize) {
        if (disposed || size.width <= 0 || size.height <= 0) return
        val width = size.width.toFloat()
        val height = size.height.toFloat()
        val minArea = 20f * density * 20f * density
        val maxArea = 150f * density * 150f * density
        val areaProgress = ((width * height - minArea) / (maxArea - minArea)).coerceIn(0f, 1f)
        val areaScale = 0.85f + 0.12f * PressInterpolator.getInterpolation(areaProgress)
        val aspect = max(width, height) / min(width, height)
        candy = aspect > 2f
        val aspectScale = 0.85f + 0.15f * PressInterpolator.getInterpolation(
            ((aspect - 2f) / 13f).coerceIn(0f, 1f),
        )
        val target = (if (candy) (areaScale + aspectScale) * 0.5f else areaScale).coerceIn(0.4f, 1f)
        spring.animateTo(target, if (candy) 0.3f else 0.25f, minimumChange = 0.001f, velocity = 0f)
    }

    fun release() {
        if (disposed) return
        spring.animateTo(1f, 0.5f, if (candy) 0.5f else 0.6f, minimumChange = 0.0001f)
    }

    internal fun dispose() {
        disposed = true
        spring.cancel()
    }

    private companion object {
        val PressInterpolator = PathInterpolator(0f, 0f, 0f, 1f)
    }
}

/** 按钮形变组合：按压弹簧 + 四路拖拽弹簧，按 coui 的方式相加合成。 */
@Stable
internal class WyuButtonMotion(density: Float) {
    internal val touch = WyuTouchMotion(density)
    internal val press = WyuPressMotion(density)
    internal var disposed = false
        private set

    val scaleX: Float get() = touch.scaleX + press.scale - 1f
    val scaleY: Float get() = touch.scaleY + press.scale - 1f
    val translationX: Float get() = touch.translationX
    val translationY: Float get() = touch.translationY

    internal fun release() {
        touch.release(Offset.Zero)
        press.release()
    }

    internal fun dispose() {
        disposed = true
        touch.dispose()
        press.dispose()
    }
}

@Composable
internal fun rememberWyuButtonMotion(enabled: Boolean): WyuButtonMotion {
    val density = LocalDensity.current.density
    val motion = remember(density) { WyuButtonMotion(density) }
    LaunchedEffect(enabled, motion) {
        if (!enabled) motion.release()
    }
    DisposableEffect(motion) {
        onDispose { motion.dispose() }
    }
    return motion
}

/**
 * 给按钮挂上 coui 同款触摸接管：观察按下、拖拽与抬手速度，不接管点击本身。
 * 拖拽越过 touchSlop 后在 Initial 阶段消费移动，点击随之取消，父容器也不滚动。
 * 放在 graphicsLayer 外层，触点坐标不随形变自身漂移。
 */
internal fun Modifier.wyuButtonMotion(
    motion: WyuButtonMotion,
    enabled: Boolean,
    consumeDrag: Boolean = true,
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(motion) {
        val touchSlop = viewConfiguration.touchSlop
        val blockSize = size
        val trackers = mutableMapOf<PointerId, WyuPointerTracker>()
        var active: PointerId? = null
        var velocityPointer: PointerId? = null
        var dragOrigin = Offset.Zero
        var ownsDrag = false
        var pressed = false
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (motion.disposed) break
                    val newPointer = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                    val oldPointer = event.changes.firstOrNull { it.id == active }
                    val pointer = newPointer ?: if (oldPointer?.pressed == false) {
                        event.changes.firstOrNull { it.pressed } ?: oldPointer
                    } else {
                        oldPointer ?: continue
                    }
                    if (active == null) velocityPointer = pointer.id
                    for (change in event.changes) {
                        trackers.getOrPut(change.id) { WyuPointerTracker() }.add(change)
                    }
                    val position = pointer.position
                    if (active == null) {
                        dragOrigin = position
                        ownsDrag = false
                        motion.touch.begin(position, blockSize)
                        if (!pressed) {
                            motion.press.press(blockSize)
                            pressed = true
                        }
                    } else if (pointer.id != active) {
                        val previous = oldPointer?.position
                        if (previous != null) {
                            dragOrigin += position - previous
                            motion.touch.switchPointer(previous, position)
                        }
                    }
                    if (consumeDrag && pointer.pressed &&
                        (ownsDrag || (position - dragOrigin).getDistance() > touchSlop)
                    ) {
                        ownsDrag = true
                        for (change in event.changes) {
                            if (change.pressed && change.position != change.previousPosition) {
                                change.consume()
                            }
                        }
                    }
                    if (newPointer != null) velocityPointer = newPointer.id
                    if (event.changes.any { it.id == velocityPointer && !it.pressed } &&
                        event.changes.any { it.pressed }
                    ) {
                        velocityPointer = event.changes.lastOrNull { it.pressed }?.id
                    }
                    active = pointer.id
                    if (pointer.pressed) {
                        if (newPointer == null && oldPointer?.pressed == true) {
                            motion.touch.move(position)
                        }
                    } else {
                        val velocity = trackers[velocityPointer]?.releaseVelocity() ?: Offset.Zero
                        trackers.values.forEach { it.recycle() }
                        trackers.clear()
                        motion.touch.release(velocity)
                        motion.press.release()
                        pressed = false
                        active = null
                        velocityPointer = null
                        ownsDrag = false
                    }
                }
            }
        } finally {
            trackers.values.forEach { it.recycle() }
            trackers.clear()
            motion.touch.release(Offset.Zero)
            if (pressed) motion.press.release()
        }
    }
}

/** 只做拖拽形变、不按压也不消费事件的观察器（弹出菜单面板用，coui 菜单同款）。 */
@Composable
internal fun rememberWyuTouchMotion(enabled: Boolean): WyuTouchMotion {
    val density = LocalDensity.current.density
    val motion = remember(density) { WyuTouchMotion(density) }
    LaunchedEffect(enabled, motion) {
        if (!enabled) motion.release(Offset.Zero)
    }
    DisposableEffect(motion) {
        onDispose { motion.dispose() }
    }
    return motion
}

/**
 * 把 [WyuTouchMotion] 挂在菜单面板上：Initial 阶段观察触摸喂给形变弹簧，不消费事件，
 * 行点击与滑动选中仍由内容自己处理。放在 graphicsLayer 外层，触点坐标不随形变漂移。
 */
internal fun Modifier.wyuTouchDeform(
    motion: WyuTouchMotion,
    enabled: Boolean,
    targetSize: (() -> IntSize)? = null,
    hitBounds: (() -> Rect?)? = null,
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(motion) {
        val blockSize = size
        val trackers = mutableMapOf<PointerId, WyuPointerTracker>()
        var active: PointerId? = null
        var velocityPointer: PointerId? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (motion.disposed) break
                    val newPointer = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                    if (active == null) {
                        if (newPointer == null) continue
                        val bounds = hitBounds?.invoke()
                        if (bounds != null && bounds.width > 0f && !bounds.contains(newPointer.position)) {
                            continue
                        }
                    }
                    val oldPointer = event.changes.firstOrNull { it.id == active }
                    val pointer = newPointer ?: if (oldPointer?.pressed == false) {
                        event.changes.firstOrNull { it.pressed } ?: oldPointer
                    } else {
                        oldPointer ?: continue
                    }
                    if (active == null) velocityPointer = pointer.id
                    for (change in event.changes) {
                        trackers.getOrPut(change.id) { WyuPointerTracker() }.add(change)
                    }
                    val position = pointer.position
                    if (active == null) {
                        val measured = targetSize?.invoke()
                        motion.begin(
                            position,
                            if (measured != null && measured.width > 0 && measured.height > 0) {
                                measured
                            } else {
                                blockSize
                            },
                        )
                    } else if (pointer.id != active) {
                        val previous = oldPointer?.position
                        if (previous != null) motion.switchPointer(previous, position)
                    }
                    if (newPointer != null) velocityPointer = newPointer.id
                    if (event.changes.any { it.id == velocityPointer && !it.pressed } &&
                        event.changes.any { it.pressed }
                    ) {
                        velocityPointer = event.changes.lastOrNull { it.pressed }?.id
                    }
                    active = pointer.id
                    if (pointer.pressed) {
                        if (newPointer == null && oldPointer?.pressed == true) {
                            motion.move(position)
                        }
                    } else {
                        val velocity = trackers[velocityPointer]?.releaseVelocity() ?: Offset.Zero
                        trackers.values.forEach { it.recycle() }
                        trackers.clear()
                        motion.release(velocity)
                        active = null
                        velocityPointer = null
                    }
                }
            }
        } finally {
            trackers.values.forEach { it.recycle() }
            trackers.clear()
            motion.release(Offset.Zero)
        }
    }
}

private class WyuPointerTracker {
    private val tracker = VelocityTracker()

    fun add(change: PointerInputChange) {
        tracker.addPosition(change.uptimeMillis, change.position)
    }

    fun releaseVelocity(): Offset {
        val velocity = tracker.calculateVelocity()
        return Offset(velocity.x, velocity.y)
    }

    fun recycle() {
        tracker.resetTracking()
    }
}
