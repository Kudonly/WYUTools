package com.wyutools.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Bundle
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.wyutools.app.ui.AuthLoginScreen
import com.wyutools.app.ui.CardMorphOverlay
import com.wyutools.app.ui.activePageMask
import com.wyutools.app.ui.PageMask
import com.wyutools.app.ui.MorphBackdropDriver
import com.wyutools.app.ui.CommonCardsScreen
import com.wyutools.app.ui.CardReturnOverlay
import com.wyutools.app.ui.ElecScreen
import com.wyutools.app.ui.LocalWyuMorphRoute
import com.wyutools.app.ui.EvalScreen
import com.wyutools.app.ui.ExamScreen
import com.wyutools.app.ui.GymScreen
import com.wyutools.app.ui.HomeScreen
import com.wyutools.app.ui.GpaScreen
import com.wyutools.app.ui.GradesScreen
import com.wyutools.app.ui.JxglWebScreen
import com.wyutools.app.ui.PhysicalScreen
import com.wyutools.app.ui.LocalWyuDarkTheme
import com.wyutools.app.ui.ROUTE_COMMON
import com.wyutools.app.ui.ROUTE_EVAL
import com.wyutools.app.ui.CampusAccountsScreen
import com.wyutools.app.ui.CampusScreen
import com.wyutools.app.ui.ROUTE_CAMPUS
import com.wyutools.app.ui.ROUTE_CAMPUS_ACCOUNTS
import com.wyutools.app.ui.ROUTE_EXAM
import com.wyutools.app.ui.ROUTE_GPA
import com.wyutools.app.ui.ROUTE_GRADES
import com.wyutools.app.ui.ROUTE_PHYSICAL
import com.wyutools.app.ui.ROUTE_PHYSICAL_DETAIL
import com.wyutools.app.ui.PhysicalDetailScreen
import com.wyutools.app.ui.ROUTE_TODAY
import com.wyutools.app.lxt.LxtViewModel
import com.wyutools.app.ui.LxtBindScreen
import com.wyutools.app.ui.LxtScreen
import com.wyutools.app.ui.ScheduleScreen
import com.wyutools.app.ui.TodayScreen
import com.wyutools.app.ui.SettingsScreen
import com.wyutools.app.ui.SoftGlassAdvancedScreen
import com.wyutools.app.ui.WyuMorphPageState
import com.wyutools.app.ui.WyuMorphStyle
import com.wyutools.app.ui.WyuNavEasing
import com.wyutools.app.ui.WyuMotion
import com.wyutools.app.ui.WyuNavEnterMillis
import com.wyutools.app.ui.WyuNavExitMillis
import com.wyutools.app.ui.WyuNavParentShiftFraction
import com.wyutools.app.ui.WyuPageCoveredScrim
import com.wyutools.app.ui.WyuPageDimInMillis
import com.wyutools.app.ui.WyuPageDimOutMillis
import com.wyutools.app.ui.WyuPageEffects
import com.wyutools.app.ui.WyuLaunchSplash
import com.wyutools.app.ui.WyuWindowBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import kotlin.coroutines.resume

/** The window that is opening right now is the absolute top layer: no parallel
 *  close and no page-level element may paint over it. A returning window sits
 *  clearly below, so a quick card switch always shows the new window rather
 *  than a leftover from the previous one. */
private const val MorphOpenZ = 100f
private const val MorphReturnZ = 10f

/** Global settings row the shell writes to change [WyuMotion] speed live:
 *  `adb shell settings put global wyu_motion_speed 0.3`. Mirrored into
 *  [WyuMotion.speed] on start and on every change, so pacing can be tuned
 *  without rebuilding the app. */
private const val MotionSpeedSettingKey = "wyu_motion_speed"

class MainActivity : ComponentActivity() {
    private val motionSpeedObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = applyMotionSpeed()
        override fun onChange(selfChange: Boolean, uri: Uri?) = applyMotionSpeed()
    }

    private fun observeMotionSpeed() {
        applyMotionSpeed()
        runCatching {
            contentResolver.registerContentObserver(
                Settings.Global.getUriFor(MotionSpeedSettingKey),
                false,
                motionSpeedObserver,
            )
        }
    }

    private fun applyMotionSpeed() {
        val value = runCatching {
            Settings.Global.getFloat(contentResolver, MotionSpeedSettingKey, 1f)
        }.getOrDefault(1f)
        WyuMotion.speed = if (value in 0.1f..8f) value else 1f
    }

    override fun onDestroy() {
        runCatching { contentResolver.unregisterContentObserver(motionSpeedObserver) }
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        observeMotionSpeed()
        val initialRoute = SharedViewTransition.featureRouteOrNull(
            intent.getStringExtra(SharedViewTransition.EXTRA_START_ROUTE),
        ) ?: "home"
        setContent {
            WyuTheme {
                Box(Modifier.fillMaxSize()) {
                    val dark = LocalWyuDarkTheme.current
                    LaunchedEffect(dark) {
                        // Android 15+ draws its own 90% white contrast scrim behind
                        // the 3-button nav bar for auto styles. An explicit light
                        // style registers transparent protections instead and turns
                        // the system contrast off; icons are themed manually.
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.auto(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            ) { dark },
                            navigationBarStyle = SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            ),
                        )
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = !dark
                            isAppearanceLightNavigationBars = !dark
                        }
                    }
                    WyuApp(
                        initialRoute = initialRoute,
                        onExit = { finish() },
                    )
                    // The page composes and the wallpaper decodes in parallel;
                    // this mask covers the wait and fades out per AOSP.
                    WyuLaunchSplash()
                }
            }
        }
    }
}

@Composable
fun WyuApp(
    initialRoute: String = "home",
    onExit: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as WyuApplication
    val activity = context.findActivity()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val currentRoute = route ?: initialRoute
    // A page that is no longer in the back stack is playing its exit
    // transition; a page still in it but not on top is covered by a pushed
    // page. WyuPageEffects renders the two cases differently.
    val stackEntries by nav.currentBackStack.collectAsState()
    val stackRoutes = stackEntries.mapNotNull { it.destination.route }
    // A destination revealed by a pop composes anew underneath the leaving
    // sheet; it must appear square instead of replaying the pushed-sheet
    // corners, so pages revealed by a shrunk back stack start sharp.
    val navCount = remember { intArrayOf(stackRoutes.size) }
    val pageRevealSharp = stackRoutes.size < navCount[0]
    navCount[0] = stackRoutes.size
    // A pushed page leaves the one below it hit-testable for the whole slide,
    // so a double tap used to push a second copy and replay the same entrance.
    // One open per route per travel: a different subpage is not held back by the
    // one just opened, and a route already on top is never pushed onto itself.
    val subpageOpens = remember { HashMap<String, Long>() }
    LaunchedEffect(pageRevealSharp) {
        // Coming back is a fresh intent: a pop hands the entry back at once
        // instead of leaving the button dead for the rest of the window.
        if (pageRevealSharp) subpageOpens.clear()
    }
    fun openSubpage(route: String, prepare: () -> Unit = {}) {
        if (nav.currentBackStackEntry?.destination?.route == route) return
        val now = android.os.SystemClock.elapsedRealtime()
        val last = subpageOpens[route]
        if (last != null && now - last < WyuNavEnterMillis.toLong()) return
        subpageOpens[route] = now
        // Whatever the destination reads has to change only when the push really
        // happens, otherwise a dropped tap would leave the open page showing the
        // second tap's term.
        prepare()
        nav.navigate(route)
    }
    // Backdrop scrim for the strips a receded page bares around itself: the
    // page's own scrim is clipped to its shape, so without this the wallpaper
    // edges stay bright while the page under a push dims.
    val childPageOnTop = stackRoutes.size > 1
    val backdropDim = remember { Animatable(0f) }
    LaunchedEffect(childPageOnTop) {
        backdropDim.animateTo(
            targetValue = if (childPageOnTop) WyuPageCoveredScrim else 0f,
            animationSpec = tween(
                durationMillis = if (childPageOnTop) WyuPageDimInMillis else WyuPageDimOutMillis,
                easing = WyuNavEasing,
            ),
        )
    }
    val authVm = app.authViewModel
    // Pages that can be opened by a card or an icon on home and must return to
    // it with the same morph. 考试 is not part of the system shared-view set
    // (it is never launched from a shortcut), but it still opens in-app.
    val morphRoutes = remember {
        SharedViewTransition.featureRoutes + ROUTE_TODAY + ROUTE_EXAM + ROUTE_COMMON +
            ROUTE_GRADES + ROUTE_GPA + ROUTE_EVAL + ROUTE_PHYSICAL + ROUTE_CAMPUS
    }

    val cardSnapshots = remember { mutableMapOf<String, SharedCardSnapshot>() }
    // Which pipeline each open window belongs to, remembered per route so the
    // return uses exactly the same one. Cards and tiles are separate on purpose:
    // retuning the tile morph must leave the 常用卡片 alone.
    val morphStyles = remember { mutableMapOf<String, WyuMorphStyle>() }
    // Home split into the two layers the morph moves apart: the wallpaper and
    // the content on top of it. Captured once per open and reused by the return.
    val homeLayers = remember { mutableMapOf<String, SharedHomeLayers>() }
    var cardMorph by remember { mutableStateOf<CardMorph?>(null) }
    // Activity-level ghost: the tapped card's own pixels, drawn OUTSIDE the
    // wyu-content capture layer. It covers the source slot from the tap
    // frame on, so hiding the live card for the capture can never leave a
    // visible hole: every frame until the morph window lands has card
    // pixels exactly where the user tapped.
    var ghostSnapshot by remember { mutableStateOf<SharedCardSnapshot?>(null) }
    var returnMorph by remember { mutableStateOf<CardReturn?>(null) }
    // Windows left behind by a rapid switch while the parallel slot was already
    // taken. Each keeps its own Animatable and plays its close to the end; none
    // of them owns navigation, input or the shared backdrop clocks.
    val retiringLayers = remember { mutableStateListOf<CardReturn>() }
    val returnRunning = remember { mutableStateOf(false) }
    val openPending = remember { mutableStateOf(false) }
    val openCancel = remember { mutableStateOf(false) }
    val returnReopen = remember { mutableStateOf(false) }
    // The page capture that starts a return. A press cancels it so the new
    // morph's own capture is the only one writing the shared capture flags.
    var closeCaptureJob by remember { mutableStateOf<Job?>(null) }
    // The snapshot taken when BACK interrupts an opening. It is cancelled as
    // soon as a new card is tapped, so it can never pop the stack afterwards.
    var cancelCaptureJob by remember { mutableStateOf<Job?>(null) }
    // The in-flight open capture. A second tap supersedes it instead of being
    // dropped while these few frames are being recorded.
    var openJob by remember { mutableStateOf<Job?>(null) }
    // The page snapshot of an opening, taken while the window is still growing.
    //
    // An interrupt used to be the first moment anyone asked for the page's
    // pixels, which meant the hole had nothing to show for its first frames and
    // fell back to the card's own colour — the flash at the start of every
    // reversal. With the snapshot already in hand, the interrupt paints the page
    // from its very first frame and can still pop the stack on that same frame,
    // so rapid open/interrupt chains keep their pace.
    var pagePrimeJob by remember { mutableStateOf<Job?>(null) }
    val openGen = remember { intArrayOf(0) }
    val scope = rememberCoroutineScope()
    fun settleMorphState() {
        // A retiring window is a parallel visual layer only: it must not claim
        // the source slot or the settled state of the new morph.
        val liveReturn = returnMorph?.takeUnless { it.retiring }
        if (cardMorph == null && liveReturn == null) {
            WyuMorphPageState.contentProgress = 1f
        }
        WyuMorphPageState.morphSettled = cardMorph == null
        // The source slot stays empty for exactly as long as one of its copies
        // is in flight, and is handed back the frame the overlay comes off — the
        // window covers the slot at that instant, so the swap has nothing to show.
        WyuMorphPageState.flyingRoute = cardMorph?.route ?: liveReturn?.route
        // NavHost transitions still treat a parallel close as "no slide".
        returnRunning.value = returnMorph != null
    }
    // The global press hook must outrank opening, cancelling AND returning,
    // not just the exit. Keeping this in sync makes interruptMorph() a no-op
    // when the screen is idle.
    LaunchedEffect(cardMorph, returnMorph, openPending.value, openCancel.value) {
        WyuMorphPageState.morphActive =
            cardMorph != null || returnMorph != null || openPending.value
        // Only a pure opening ignores stray presses. A parallel (retiring)
        // close is irrelevant here — it owns no navigation and no input.
        // As soon as BACK starts the interrupt, the screen must be ready for
        // the very next operation.
        WyuMorphPageState.openingOnly =
            cardMorph != null && !openCancel.value
    }
    // Exit snapshots are recorded from the NavHost layer while the live page
    // hides its title, so no title pixels have to be painted out afterwards.
    val pageLayer = rememberGraphicsLayer()
    var pageCaptureRequested by remember { mutableStateOf(false) }
    val pageCaptureDone = remember { booleanArrayOf(false) }
    // Which route the requested snapshot is allowed to contain. A capture is
    // raised right after `navigate()`, and the frame the hook answers can still
    // be the one *before* the NavHost swapped its content — recording that
    // frame bakes the previous destination (home) into the "page" snapshot,
    // which then shows up as the level above flashing inside the window. The
    // hook skips such frames and waits for the requested destination instead.
    var pageCaptureRoute by remember { mutableStateOf<String?>(null) }
    // The wallpaper is recorded from the window backdrop: it paints the
    // wallpaper for every page and is not part of the NavHost.
    val wallpaperLayer = rememberGraphicsLayer()
    var wallpaperCaptureRequested by remember { mutableStateOf(false) }
    val wallpaperCaptureDone = remember { booleanArrayOf(false) }
    // Pages first composed during the cold start appear without a slide, so
    // the page-card corners must not play for them. Pages composed underneath
    // a card morph are covered by the overlay and must start square too.
    val coldStart = remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        coldStart.value = false
    }
    val pageStartsSharp = coldStart.value || cardMorph != null || returnMorph != null

    /**
     * [startImmediately] skips the leading frame wait. Used by an interrupt,
     * where the page is about to be popped and every frame counts: the request
     * is raised while the frame is still open, so the draw hook answers on the
     * next one instead of the one after.
     *
     * [expectedRoute] only accepts a frame in which the NavHost is already
     * drawing that destination. Without it a request raised immediately after
     * `navigate()` can be answered a frame early, recording home instead of the
     * page being opened.
     */
    suspend fun recordNavHostPage(
        startImmediately: Boolean = false,
        expectedRoute: String? = null,
    ): PageShot? {
        if (!startImmediately) withFrameNanos { }
        WyuMorphPageState.pageMaskAtCapture = null
        pageCaptureRoute = expectedRoute
        pageCaptureRequested = true
        var frames = 0
        // The draw hook normally answers on the next frame. If the page is not
        // repainting at all, waiting the old 100 frames (~1.6s) left a
        // full-screen touch blocker and a disabled BackHandler on screen, which
        // is what made "open the same tool, then return" feel stuck. Give up
        // quickly and let the caller fall back to a plain pop instead.
        while (!pageCaptureDone[0] && frames < 24) {
            withFrameNanos { }
            frames++
        }
        pageCaptureRequested = false
        pageCaptureRoute = null
        val recorded = pageCaptureDone[0]
        pageCaptureDone[0] = false
        return if (recorded) {
            val bitmap = runCatching { pageLayer.toImageBitmap().asAndroidBitmap() }.getOrNull()
            // The mask is read from the very frame the hook recorded, so the
            // pixels and the transform they were baked with can never come from
            // two different frames.
            if (bitmap != null) PageShot(bitmap, WyuMorphPageState.pageMaskAtCapture) else null
        } else {
            null
        }
    }

    /**
     * Reverses an opening window from the frame it is on — what BACK has always
     * done here, now shared with the page's own 返回 button.
     *
     * The window hands hit-testing over to the live page at 85% of its spring,
     * so a 返回 tap in that tail really reaches the page. It used to be dropped
     * there: [closeTool] bailed out whenever [cardMorph] was on screen, so the
     * button read as dead for the rest of every open. Tapping 返回 on a page
     * that has not finished opening means "abort", which is exactly BACK's
     * reverse: no window is restarted, nothing is waited out.
     */
    fun interruptOpening() {
        val current = cardMorph
        if (current == null) {
            val liveReturn = returnMorph?.takeUnless { it.retiring }
            if (liveReturn != null) {
                // The window is already on its way home and the user tapped the
                // card again, so it is reversing. A second 返回 must not be
                // swallowed for the length of that reversal: the very same
                // window turns around once more from the frame it is on.
                if (returnReopen.value) {
                    returnReopen.value = false
                    WyuMorphPageState.returnSettling = true
                }
            } else if (openPending.value) {
                // No window exists yet: the home layers are still being
                // recorded. Drop the pending open at once instead of leaving
                // the button dead until the capture finishes.
                openGen[0]++
                openJob?.cancel()
                openJob = null
                openPending.value = false
                WyuMorphPageState.flyingRoute = null
                ghostSnapshot = null
                WyuMorphPageState.openingOnly = false
                WyuMorphPageState.morphSettled = true
                settleMorphState()
            }
            return
        }
        if (openCancel.value) return
        openCancel.value = true
        returnRunning.value = true
        // The interrupt is now the only thing that has happened, and every
        // later press must be able to open another card.
        WyuMorphPageState.openingOnly = false
        cancelCaptureJob = scope.launch {
            // Capture the destination before it leaves the host: the reverse
            // window is painted from these pixels afterwards.
            if (cardMorph !== current) return@launch
            // The opening primed a snapshot already, so the reverse has pixels
            // from its very first frame and never shows the card's own colour
            // inside the hole. That primed frame, though, was recorded while
            // the page was still shrunk to a sliver: `drawPageInMask` has to
            // scale it back up by `mask.scale / baked.scale`, and a bitmap
            // recorded at a fraction of its size comes back blurred — the whole
            // reverse looked soft.
            //
            // So record one more, this time with the mask the window is wearing
            // *now*: the compensation collapses to ~1 and the window carries the
            // page's own sharp pixels. It costs a single frame, and the primed
            // snapshot covers that frame, so nothing flashes.
            //
            // The priming job shares the capture flags; stop it before asking
            // for this frame.
            pagePrimeJob?.cancel()
            pagePrimeJob = null
            val sharp = recordNavHostPage(
                startImmediately = true,
                expectedRoute = current.route,
            )
            if (cardMorph !== current) return@launch
            // Null means the page never answered the draw hook; keep whatever
            // the opening primed rather than dropping the only pixels we have.
            //
            // Pixels and mask always move as one pair: the mask is what the
            // window needs to know to undo the shrink baked into them. Replacing
            // one without the other is what put a small, off-centre page inside
            // a large window with the level above showing around it.
            if (sharp != null) {
                cardMorph = cardMorph?.copy(page = sharp.bitmap, pageMask = sharp.mask)
            } else if (current.page == null) {
                // Nothing was primed and this frame could not be recorded: fall
                // back to a plain capture so the reverse is not left without
                // page pixels at all.
                val late = recordNavHostPage(expectedRoute = current.route)
                if (cardMorph !== current) return@launch
                if (late != null) {
                    cardMorph = cardMorph?.copy(page = late.bitmap, pageMask = late.mask)
                }
            }
            // Home becomes the live destination while the reverse is still
            // playing, so its cards are real, hit-testable composables from
            // this point on. The overlay paints the whole screen from
            // snapshots, so the swap is invisible.
            //
            // This must stay as early as possible: the whole point of the
            // interrupt is that another card can be opened on the next press.
            // Only the one frame the sharp capture needs sits here, and it is
            // answered while the page is still drawing.
            if (nav.currentBackStackEntry?.destination?.route == current.route) {
                nav.popBackStack()
            }
        }
    }

    /**
     * Captures home as the two layers an iOS-style zoom needs, in one frame: the
     * window backdrop records the wallpaper, while the NavHost records the page
     * with its own wallpaper switched off, so the content comes out on a
     * transparent background. The backdrop keeps painting that same wallpaper
     * underneath the suppressed page, so the frame looks unchanged on screen.
     *
     * [hideRoute] blanks one card only for the frame that is actually recorded.
     * Keeping it hidden for the whole await used to make the tapped card vanish
     * for a few frames before the morph window appeared — the "flash" on open.
     */
    suspend fun recordHomeLayers(hideRoute: String? = null): SharedHomeLayers? {
        withFrameNanos { }
        val previousFlying = WyuMorphPageState.flyingRoute
        var hiding = hideRoute != null
        if (hideRoute != null) WyuMorphPageState.flyingRoute = hideRoute
        WyuMorphPageState.suppressPageBackground = true
        pageCaptureRequested = true
        wallpaperCaptureRequested = true
        pageCaptureDone[0] = false
        wallpaperCaptureDone[0] = false
        var content: Bitmap? = null
        var wallpaper: Bitmap? = null
        try {
            var frames = 0
            while ((!pageCaptureDone[0] || !wallpaperCaptureDone[0]) && frames < 100) {
                // The page layer owns the card pixels. As soon as it has been
                // recorded the live card can come back; the wallpaper layer
                // does not contain it and can keep recording without it.
                if (hiding && pageCaptureDone[0]) {
                    WyuMorphPageState.flyingRoute = previousFlying
                    hiding = false
                }
                withFrameNanos { }
                frames++
            }
            if (pageCaptureDone[0]) {
                content = runCatching {
                    pageLayer.toImageBitmap().asAndroidBitmap()
                }.getOrNull()
            }
            if (wallpaperCaptureDone[0]) {
                wallpaper = runCatching {
                    wallpaperLayer.toImageBitmap().asAndroidBitmap()
                }.getOrNull()
            }
        } finally {
            // A second tap may cancel this capture mid-frame. Leaving the
            // request flags set would freeze the next capture or strip the
            // wallpaper off the live home page for good.
            if (hiding) WyuMorphPageState.flyingRoute = previousFlying
            WyuMorphPageState.suppressPageBackground = false
            pageCaptureRequested = false
            wallpaperCaptureRequested = false
            pageCaptureDone[0] = false
            wallpaperCaptureDone[0] = false
        }
        if (content == null || wallpaper == null) {
            Log.w("WyuMorph", "home capture incomplete, content=" + (content != null) +
                " wallpaper=" + (wallpaper != null))
            return null
        }
        return SharedHomeLayers(wallpaper = wallpaper, content = content)
    }

    val goBack: () -> Unit = {
        if (!nav.popBackStack()) onExit()
    }
    val closeTool: (String) -> Unit = close@{ toolRoute ->
        // A parallel (retiring) close owns no navigation; it must not swallow
        // an immediate back on the page the user just switched to.
        val busyReturn = returnMorph?.takeUnless { it.retiring }
        // The window lets presses through to the live page before its spring
        // ends, so 返回 can be tapped while the page is still opening. Abort it
        // the way BACK does instead of dropping the tap: silently returning
        // here left the button dead for the whole tail of every open.
        if (cardMorph != null || openPending.value) {
            interruptOpening()
            return@close
        }
        if (busyReturn != null) {
            // While the page snapshot is still being recorded no window exists
            // yet: there is only a full-screen touch blocker and a disabled
            // BackHandler. A second BACK is unambiguous — drop the pending
            // morph and leave at once instead of waiting for the capture. The
            // first BACK never lands here (it is what created the return), so
            // this can only ever mean "the user pressed again".
            if (busyReturn.page == null) {
                closeCaptureJob?.cancel()
                closeCaptureJob = null
                returnMorph = null
                returnRunning.value = false
                WyuMorphPageState.returnSettling = false
                settleMorphState()
                goBack()
            }
            return@close
        }
        val snapshot = cardSnapshots[toolRoute]
        if (snapshot != null &&
            nav.previousBackStackEntry?.destination?.route == "home" &&
            activity != null
        ) {
            returnReopen.value = false
            // The page keeps its own title through the whole close now: it rides
            // the page mask back into the card, so there is no flight to hand
            // it to and nothing to hide.
            returnRunning.value = true
            WyuMorphPageState.returnSettling = true
            // Same rule on the way home: home is about to compose underneath the
            // overlay with its own copy of this card, and the window shrinks past
            // the card's rect before it settles — so the slot has to stay empty
            // until the window has landed on it.
            WyuMorphPageState.flyingRoute = toolRoute
            returnMorph = CardReturn(
                toolRoute,
                snapshot,
                null,
                homeLayers[toolRoute],
                style = morphStyles[toolRoute] ?: WyuMorphStyle.Tile,
            )
            closeCaptureJob = scope.launch {
                val page = recordNavHostPage()
                if (page != null) {
                    // The overlay paints the window from this snapshot from the
                    // first animation frame on, so the real page can leave the
                    // host right away: home composes and lays out during the
                    // whole return and is interactive the instant the window
                    // lands. Its state is saved so an interrupted return can
                    // re-navigate straight back into the same page.
                    returnMorph = returnMorph?.copy(page = page.bitmap, pageMask = page.mask)
                    if (nav.currentBackStackEntry?.destination?.route == toolRoute) {
                        nav.popBackStack(toolRoute, inclusive = true, saveState = true)
                    }
                } else {
                    returnMorph = null
                    returnRunning.value = false
                    WyuMorphPageState.returnSettling = false
                    if (nav.currentBackStackEntry?.destination?.route == toolRoute) {
                        nav.popBackStack()
                    }
                }
            }
        } else {
            goBack()
        }
    }
    /**
     * A press outranks every morph on screen. Nothing is stopped and nothing
     * is waited out: the current window is moved to the parallel-closing slot,
     * where it keeps animating from its exact current value on its own
     * Animatable, while [cardMorph] is freed for the new window that starts in
     * the same frame. Both windows therefore fly at the same time.
     */
    fun preemptForInput(): Boolean {
        // Resets run even when there is no window left to hand over: a
        // superseded capture coroutine may have been cancelled mid-frame.
        closeCaptureJob?.cancel()
        closeCaptureJob = null
        cancelCaptureJob?.cancel()
        cancelCaptureJob = null
        // The primed page belongs to the window being superseded; the new one
        // primes its own. Left running it would write the shared capture flags
        // under the new window.
        pagePrimeJob?.cancel()
        pagePrimeJob = null
        pageCaptureRequested = false
        wallpaperCaptureRequested = false
        pageCaptureDone[0] = false
        wallpaperCaptureDone[0] = false
        WyuMorphPageState.suppressPageBackground = false
        ghostSnapshot = null
        val opening = cardMorph
        val returning = returnMorph
        if (opening == null && returning == null) return false
        var retiring = returning?.copy(retiring = true)
        // No snapshot means nothing was drawn yet; the overlay's own effect
        // detaches such a parallel close immediately.
        if (retiring?.page == null) retiring = null
        if (opening != null) {
            cardMorph = null
            openCancel.value = false
            if (opening.page != null) {
                val abandoned = CardReturn(
                    route = opening.route,
                    snapshot = opening.snapshot,
                    page = opening.page,
                    pageMask = opening.pageMask,
                    home = opening.home,
                    style = opening.style,
                    retiring = true,
                    // The open's 0 -> 1 is the close's 1 -> 0: resume from the
                    // very frame on screen instead of snapping back to full.
                    initialFraction =
                        (1f - WyuMorphPageState.morphWindowProgress).coerceIn(0f, 1f),
                )
                if (retiring == null) {
                    retiring = abandoned
                } else {
                    // The parallel slot is already taken by a window that is
                    // still on its way home. Give this one its own layer
                    // instead of dropping it: no window on screen may freeze
                    // mid-move just because a newer one was tapped.
                    retiringLayers.add(abandoned)
                    Log.d("WyuMorph", "abandoned open " + abandoned.route +
                        " frac=" + abandoned.initialFraction + " layers=" + retiringLayers.size)
                    // The leftovers are only ever a few frames of motion; keep
                    // the stack bounded so a manic tap spree cannot pile up.
                    while (retiringLayers.size > 3) retiringLayers.removeAt(0)
                }
            }
            // Home has to be the current destination so the new morph can
            // freeze its layers. This is a stack change, not an animation wait.
            if (nav.currentBackStackEntry?.destination?.route == opening.route) {
                nav.popBackStack(opening.route, inclusive = true, saveState = true)
            }
        }
        // A new morph always starts from home. If a return's page capture was
        // cancelled before it popped, the destination would still be on top;
        // fix the stack now so the home layers are captured from the real home.
        if (nav.currentBackStackEntry?.destination?.route != "home") {
            nav.popBackStack("home", inclusive = false)
        }
        returnReopen.value = false
        returnMorph = retiring
        // The page mask belongs to the window that is being handed over, and
        // that window is now only a parallel visual layer. Drop the mask here,
        // synchronously: until the new window publishes its own rect and
        // progress, the page that is leaving the stack must not keep wearing
        // the old window's mask — it would sit at the old window's geometry
        // while the parallel close keeps shrinking its own, and the seam
        // between the two shows the home straight through. The new overlay
        // claims the token again on its first frame.
        WyuMorphPageState.invalidateWindows()
        WyuMorphPageState.contentProgress = 1f
        WyuMorphPageState.returnSettling = false
        // Synchronous, so the very next DOWN is not mistaken for a press on a
        // pure opening (which must ignore everything except BACK).
        WyuMorphPageState.openingOnly = false
        settleMorphState()
        return true
    }

    val openTool: (String, SharedCardSnapshot?, WyuMorphStyle) -> Unit =
        { toolRoute, card, style ->
        // No "cardMorph == null" / "openPending" guard any more: a tap that
        // arrives while a snapshot is being recorded supersedes that job
        // instead of being silently dropped.
        val ghost = card?.takeIf { !it.bounds.isEmpty && !it.bitmap.isRecycled }
        ghostSnapshot = ghost
        if (SharedViewTransition.launchTool(activity, toolRoute, card)) {
            // The vendor transition owns the pixels from here; drop the ghost
            // once the new activity has drawn its first frames.
            if (ghost != null) {
                scope.launch {
                    withFrameNanos { }
                    withFrameNanos { }
                    if (ghostSnapshot === ghost) ghostSnapshot = null
                }
            }
        } else if (card != null && activity != null) {
                // Whether a live morph was on screen when this tap arrived.
                // Read *before* cancelling anything, so the new window knows
                // it must not sink and shrink the page a second time.
                val interrupted = cardMorph != null ||
                    returnMorph?.retiring == false || openJob?.isActive == true
                val gen = ++openGen[0]
                openJob?.cancel()
                openPending.value = false
                val preempted = preemptForInput()
                // preemptForInput cleared the ghost of the open it superseded;
                // this tap owns the screen now, so put its own ghost back.
                ghostSnapshot = ghost
                openPending.value = true
                openJob = scope.launch {
                    // Only layout frames when a window was handed over,
                    // never animation frames. The retiring close keeps
                    // playing in parallel while these are captured.
                    if (preempted) {
                        withFrameNanos { }
                        withFrameNanos { }
                    }
                    if (openGen[0] != gen) return@launch
                    // Blank the source card for the capture frame only: the
                    // home layers become the morph's backdrop for the whole
                    // flight, and a card baked into them would sit frozen under
                    // the window — and, with the close's landing rebound,
                    // visibly doubled beside the copy that is still moving.
                    // recordHomeLayers restores it the moment the page layer
                    // has been read, so the live card never blinks out.
                    val layers = recordHomeLayers(hideRoute = toolRoute)
                    if (openGen[0] != gen) return@launch
                    openPending.value = false
                    cardSnapshots[toolRoute] = card
                    morphStyles[toolRoute] = style
                    if (layers != null) {
                        homeLayers[toolRoute] = layers
                        openCancel.value = false
                        cardMorph = CardMorph(
                            toolRoute,
                            card,
                            layers,
                            style = style,
                            // A morph born from an interrupt starts on a
                            // page that is already at rest; sinking it a
                            // second time is the "drops and shrinks" bug.
                            suppressPageSettle = interrupted,
                        )
                        // From here until BACK, this opening accepts no other
                        // operation. Set synchronously so the first frame is
                        // already guarded, not one LaunchedEffect later.
                        WyuMorphPageState.openingOnly = true
                        // one LaunchedEffect later. The destination is live from
                        // the very first morph frame, so its content is readable
                        // while the window is still growing instead of only
                        // appearing once the animation has finished.
                        val top = nav.currentBackStackEntry?.destination?.route
                        if (top != toolRoute) {
                            if (top == "home") {
                                nav.navigate(toolRoute)
                            } else {
                                nav.navigate(toolRoute) { popUpTo("home") }
                            }
                        }
                        // Tool data must load at once. Previously this stayed
                        // false until onFinished, so the whole secondary page
                        // looked empty for the entire animation.
                        WyuMorphPageState.morphSettled = true
                        // Take the page's pixels now, while the destination is
                        // composing, so a BACK in the middle of this opening has
                        // them in hand. Nothing waits on it: the open plays
                        // exactly as before, and the interrupt simply finds the
                        // page already there instead of capturing it first.
                        //
                        // The wait before the request is what keeps home out of
                        // this snapshot: `navigate()` has already updated the
                        // back stack, but the NavHost only swaps its content on
                        // a later composition, so a request raised on the next
                        // frame can still be answered with the destination *it
                        // came from*. Those few frames are the ones this waits
                        // out — they cost nothing, the open does not wait on
                        // this job at all.
                        pagePrimeJob?.cancel()
                        pagePrimeJob = scope.launch {
                            withFrameNanos { }
                            withFrameNanos { }
                            withFrameNanos { }
                            val page = recordNavHostPage(expectedRoute = toolRoute)
                            // A shot without a mask was taken on a frame the
                            // window did not own the page yet — that is the
                            // level above, not the destination. Drop it rather
                            // than paint home inside the reverse window.
                            if (page == null || page.mask == null) return@launch
                            val current = cardMorph ?: return@launch
                            if (current.snapshot === card && current.page == null) {
                                cardMorph = current.copy(page = page.bitmap, pageMask = page.mask)
                            }
                        }
                        // The morph window now covers the ghost; release it
                        // once the overlay has drawn.
                        withFrameNanos { }
                        withFrameNanos { }
                        if (ghostSnapshot === ghost) ghostSnapshot = null
                    } else {
                        // No capture, no morph: hand the slot back at once.
                        WyuMorphPageState.flyingRoute = null
                        WyuMorphPageState.morphSettled = true
                        if (ghostSnapshot === ghost) ghostSnapshot = null
                        nav.navigate(toolRoute)
                    }
                }
        } else {
            nav.navigate(toolRoute)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            // User input has the highest priority. The first DOWN of any
            // gesture stops a running return morph at its current frame
            // instead of making the tap wait for the exit animation. This is
            // deliberately non-consuming: the element under the finger keeps
            // its own click / drag behaviour and only the morph is interrupted.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    WyuMorphPageState.interruptMorph()
                }
            },
    ) {
        // The wallpaper zoom, element shrink and defocus are driven here, at
        // activity scope, so no window teardown can cut them short or reseed
        // them. A quick switch only changes the target: the three clocks turn
        // around from the value on screen instead of replaying from rest.
        MorphBackdropDriver()
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (wallpaperCaptureRequested && !wallpaperCaptureDone[0]) {
                        wallpaperLayer.record { this@drawWithContent.drawContent() }
                        wallpaperCaptureDone[0] = true
                    }
                    drawContent()
                },
        ) {
            WyuWindowBackdrop()
        }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val alpha = backdropDim.value
                    if (alpha > 0.001f) drawRect(Color.Black, alpha = alpha)
                },
        )
        NavHost(
            navController = nav,
            startDestination = initialRoute,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (pageCaptureRequested && !pageCaptureDone[0]) {
                        // Only accept a frame in which the NavHost is already
                        // showing the destination the caller asked for. The
                        // frame right after `navigate()` can still lay out the
                        // previous destination, and recording that one puts
                        // home inside the "page" snapshot.
                        val wanted = pageCaptureRoute
                        val showing = nav.currentBackStackEntry?.destination?.route
                        if (wanted == null || wanted == showing) {
                            // Record the mask that is on the page in this very
                            // frame, together with its pixels: they are already
                            // shrunk and moved by it, so the window that paints
                            // this snapshot has to compensate, not scale again.
                            WyuMorphPageState.pageMaskAtCapture =
                                activePageMask(size.width, size.height)
                            pageLayer.record { this@drawWithContent.drawContent() }
                            pageCaptureDone[0] = true
                        }
                    }
                    drawContent()
                },
            enterTransition = {
                // Only the page the morph window is growing into arrives
                // without a slide: that window is what reveals it. A page
                // pushed on top of it (体测 → 单项成绩, and the like) still
                // slides, even when the tap lands in the tail of the opening
                // morph — those taps already pass through to the live page,
                // so losing the transition there is the only thing the user
                // sees.
                val morphRoute = cardMorph?.route
                val revealedByMorph = morphRoute != null &&
                    targetState.destination.route == morphRoute
                if (revealedByMorph || returnRunning.value) {
                    EnterTransition.None
                } else {
                    // The pushed page is a full-width sheet sliding in from
                    // the right, corners and all.
                    slideInHorizontally(
                        animationSpec = tween(WyuNavEnterMillis, easing = WyuNavEasing),
                    ) { it }
                }
            },
            exitTransition = {
                val morphRoute = cardMorph?.route
                val revealedByMorph = morphRoute != null &&
                    targetState.destination.route == morphRoute
                if (revealedByMorph || returnRunning.value) {
                    ExitTransition.None
                } else {
                    // The page underneath only travels sideways under the sheet.
                    // It used to shrink as well, but a scale reads as the page
                    // being pressed down / pushed back — this transition keeps it
                    // at full size and lets it slide instead.
                    slideOutHorizontally(
                        animationSpec = tween(WyuNavEnterMillis, easing = WyuNavEasing),
                    ) { -(it * WyuNavParentShiftFraction).roundToInt() }
                }
            },
            popEnterTransition = {
                if (returnRunning.value) {
                    EnterTransition.None
                } else {
                    // The revealed page slides back in from the left at its own
                    // size while its dim scrim brightens.
                    slideInHorizontally(
                        animationSpec = tween(WyuNavExitMillis, easing = WyuNavEasing),
                    ) { -(it * WyuNavParentShiftFraction).roundToInt() }
                }
            },
            popExitTransition = {
                if (returnRunning.value) {
                    ExitTransition.None
                } else {
                    // The sheet slides back off to the right over the page it
                    // was covering.
                    slideOutHorizontally(
                        animationSpec = tween(WyuNavExitMillis, easing = WyuNavEasing),
                    ) { it }
                }
            },
        ) {
            composable("home") {
                // Stay sharp while a morph is on screen: the return overlay
                // already crossfades to a sharp home, so the live page under it
                // must not be mid-unblur when the overlay comes off.
                WyuRoutePage(
                    route = "home",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                    activeOverride = cardMorph != null || returnMorph != null,
                ) {
                    HomeScreen(
                        authVm = authVm,
                        scheduleVm = app.scheduleViewModel,
                        onOpenCard = { tool, card ->
                            // 常用卡片 keep their own, frozen morph.
                            openTool(tool.route, card, WyuMorphStyle.Card)
                        },
                        onOpenIcon = { tool, card ->
                            openTool(tool.route, card, WyuMorphStyle.Tile)
                        },
                        onLogin = { openSubpage("me/login") },
                        onOpenJxgl = { openSubpage("me/jxgl") },
                        onOpenSettings = { card ->
                            openTool(
                                SharedViewTransition.ROUTE_SETTINGS,
                                card,
                                WyuMorphStyle.Tile,
                            )
                        },
                        onOpenCommon = { card ->
                            // Same morph as 更多 icons: the page grows out of the
                            // top bar control.
                            openTool(ROUTE_COMMON, card, WyuMorphStyle.Tile)
                        },
                    )
                }
            }
            composable(ROUTE_TODAY) {
                WyuRoutePage(
                    route = ROUTE_TODAY,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    TodayScreen(
                        vm = app.scheduleViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { closeTool(ROUTE_TODAY) },
                    )
                }
            }
            composable("schedule") {
                WyuRoutePage(
                    route = "schedule",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    ScheduleScreen(
                        vm = app.scheduleViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { closeTool(SharedViewTransition.ROUTE_SCHEDULE) },
                    )
                }
            }
            composable("settings") {
                WyuRoutePage(
                    route = "settings",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    SettingsScreen(
                        authVm = authVm,
                        onBack = { closeTool(SharedViewTransition.ROUTE_SETTINGS) },
                        onOpenAdvanced = { openSubpage("settings/advanced") },
                    )
                }
            }
            composable(ROUTE_COMMON) {
                WyuRoutePage(
                    route = ROUTE_COMMON,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    CommonCardsScreen(onBack = { closeTool(ROUTE_COMMON) })
                }
            }
            composable(ROUTE_CAMPUS) {
                WyuRoutePage(
                    route = ROUTE_CAMPUS,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    CampusScreen(
                        vm = app.campusViewModel,
                        onBack = { closeTool(ROUTE_CAMPUS) },
                        onOpenAccounts = { openSubpage(ROUTE_CAMPUS_ACCOUNTS) },
                    )
                }
            }
            composable(ROUTE_CAMPUS_ACCOUNTS) {
                WyuRoutePage(
                    route = ROUTE_CAMPUS_ACCOUNTS,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                ) {
                    CampusAccountsScreen(
                        vm = app.campusViewModel,
                        onBack = goBack,
                    )
                }
            }
            composable(ROUTE_EXAM) {
                WyuRoutePage(
                    route = ROUTE_EXAM,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    ExamScreen(
                        vm = app.examViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { closeTool(ROUTE_EXAM) },
                    )
                }
            }
            composable(ROUTE_GRADES) {
                WyuRoutePage(
                    route = ROUTE_GRADES,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    GradesScreen(
                        vm = app.academicsViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { closeTool(ROUTE_GRADES) },
                    )
                }
            }
            composable(ROUTE_GPA) {
                WyuRoutePage(
                    route = ROUTE_GPA,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    GpaScreen(
                        vm = app.academicsViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { nav.popBackStack() },
                    )
                }
            }
            composable(ROUTE_EVAL) {
                WyuRoutePage(
                    route = ROUTE_EVAL,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    EvalScreen(
                        vm = app.academicsViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { closeTool(ROUTE_EVAL) },
                    )
                }
            }
            composable(ROUTE_PHYSICAL) {
                WyuRoutePage(
                    route = ROUTE_PHYSICAL,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    PhysicalScreen(
                        vm = app.academicsViewModel,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onOpenDetail = { term ->
                            openSubpage(ROUTE_PHYSICAL_DETAIL) {
                                app.academicsViewModel.openPhysicalDetail(term)
                            }
                        },
                        onBack = { closeTool(ROUTE_PHYSICAL) },
                    )
                }
            }
            composable(ROUTE_PHYSICAL_DETAIL) {
                WyuRoutePage(
                    route = ROUTE_PHYSICAL_DETAIL,
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                ) {
                    PhysicalDetailScreen(
                        vm = app.academicsViewModel,
                        onBack = goBack,
                    )
                }
            }
            composable("settings/advanced") {
                WyuRoutePage(
                    route = "settings/advanced",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                ) {
                    SoftGlassAdvancedScreen(onBack = goBack)
                }
            }
            composable("me/login") {
                WyuRoutePage(
                    route = "me/login",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                ) {
                    AuthLoginScreen(
                        vm = authVm,
                        onBack = goBack,
                    )
                }
            }
            composable("me/jxgl") {
                WyuRoutePage(
                    route = "me/jxgl",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                ) {
                    JxglWebScreen(
                        vm = authVm,
                        onBack = goBack,
                        onLogin = { openSubpage("me/login") },
                    )
                }
            }
            composable("lxt") {
                val lxtVm = remember { app.lxtViewModel }
                WyuRoutePage(
                    route = "lxt",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    LxtScreen(
                        vm = lxtVm,
                        onBack = { closeTool(SharedViewTransition.ROUTE_LXT) },
                        onBind = { openSubpage("lxt/bind") },
                        onBindValve = { openSubpage("lxt/valve") },
                    )
                }
            }
            composable("lxt/bind") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/bind",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 0,
                    forValve = false,
                    onBack = goBack,
                    onNext = { openSubpage("lxt/bind/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/bind/1") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/bind/1",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 1,
                    forValve = false,
                    onBack = {
                        lxtVm.goBindLevel(0)
                        goBack()
                    },
                    onNext = { openSubpage("lxt/bind/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/bind/2") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/bind/2",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 2,
                    forValve = false,
                    onBack = {
                        lxtVm.goBindLevel(1)
                        goBack()
                    },
                    onNext = { openSubpage("lxt/bind/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/bind/3") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/bind/3",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 3,
                    forValve = false,
                    onBack = {
                        lxtVm.goBindLevel(2)
                        goBack()
                    },
                    onNext = { openSubpage("lxt/bind/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/valve") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/valve",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 0,
                    forValve = true,
                    onBack = goBack,
                    onNext = { openSubpage("lxt/valve/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/valve/1") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/valve/1",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 1,
                    forValve = true,
                    onBack = {
                        lxtVm.goBindLevel(0)
                        goBack()
                    },
                    onNext = { openSubpage("lxt/valve/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/valve/2") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/valve/2",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 2,
                    forValve = true,
                    onBack = {
                        lxtVm.goBindLevel(1)
                        goBack()
                    },
                    onNext = { openSubpage("lxt/valve/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("lxt/valve/3") {
                val lxtVm = remember { app.lxtViewModel }
                LxtBindDestination(
                    route = "lxt/valve/3",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    reveal = pageRevealSharp,
                    vm = lxtVm,
                    level = 3,
                    forValve = true,
                    onBack = {
                        lxtVm.goBindLevel(2)
                        goBack()
                    },
                    onNext = { openSubpage("lxt/valve/$it") },
                    onDone = { nav.popBackStack("lxt", inclusive = false) },
                )
            }
            composable("elec") {
                val elecVm = remember { app.elecViewModel }
                WyuRoutePage(
                    route = "elec",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    ElecScreen(
                        vm = elecVm,
                        onBack = { closeTool(SharedViewTransition.ROUTE_ELEC) },
                    )
                }
            }
            composable("gym") {
                val gymVm = remember { app.gymViewModel }
                WyuRoutePage(
                    route = "gym",
                    currentRoute = currentRoute,
                    stackRoutes = stackRoutes,
                    startSharp = pageStartsSharp,
                    reveal = pageRevealSharp,
                ) {
                    GymScreen(
                        vm = gymVm,
                        authVm = authVm,
                        onLogin = { openSubpage("me/login") },
                        onBack = { closeTool(SharedViewTransition.ROUTE_GYM) },
                    )
                }
            }
        }
        // A retiring close is only a parallel visual layer; for navigation and
        // input purposes the screen belongs to the new morph or the live page.
        val liveReturn = returnMorph?.takeUnless { it.retiring }
        BackHandler(
            enabled = currentRoute in morphRoutes &&
                cardMorph == null &&
                // A return that has not painted a window yet (its page snapshot
                // is still being recorded) must not swallow BACK: that window
                // is invisible, so there is nothing to interrupt.
                (liveReturn == null || liveReturn.page == null),
        ) {
            closeTool(currentRoute)
        }
        BackHandler(
            enabled = openPending.value || cardMorph != null || liveReturn != null,
        ) {
            // Back is the *only* operation accepted while a window is opening,
            // and it reverses the morph — putting the live home back in the
            // NavHost from the first frames of the interrupt, so its cards are
            // tappable while the reverse plays. The page's own 返回 button
            // reaches the same path (see [interruptOpening]).
            interruptOpening()
        }
        ghostSnapshot?.let { ghost ->
            val density = LocalDensity.current
            Box(
                Modifier
                    .zIndex(MorphOpenZ - 1f)
                    .offset { IntOffset(ghost.bounds.left, ghost.bounds.top) }
                    .size(
                        with(density) { ghost.bounds.width().toFloat().toDp() },
                        with(density) { ghost.bounds.height().toFloat().toDp() },
                    )
                    .clip(
                        RoundedCornerShape(with(density) { ghost.radiusPx.toDp() })
                    ),
            ) {
                Image(
                    bitmap = ghost.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        cardMorph?.let { morph ->
            CardMorphOverlay(
                snapshot = morph.snapshot,
                home = morph.home,
                page = morph.page,
                pageMask = morph.pageMask,
                cancelRequested = openCancel.value,
                style = morph.style,
                route = morph.route,
                modifier = Modifier.zIndex(MorphOpenZ),
                suppressPageSettle = morph.suppressPageSettle,
                onCovered = {
                    // Fallback only: openTool already navigates in the same
                    // frame the window is created, so the destination page is
                    // live before this overlay draws its first frame.
                    val top = nav.currentBackStackEntry?.destination?.route
                    if (top != morph.route) {
                        if (top == "home") {
                            nav.navigate(morph.route)
                        } else {
                            // A returning page is still on the stack; end the
                            // stack at home -> new route.
                            nav.navigate(morph.route) { popUpTo("home") }
                        }
                    }
                    WyuMorphPageState.morphSettled = true
                },
                onFinished = {
                    openCancel.value = false
                    cardMorph = null
                    WyuMorphPageState.openingOnly = false
                    WyuMorphPageState.morphSettled = true
                    settleMorphState()
                },
                onCancelled = {
                    // BACK already popped when the interrupt began; this is a
                    // fallback for the rare case its snapshot capture failed.
                    val popped = if (nav.currentBackStackEntry?.destination?.route == morph.route) {
                        returnRunning.value = true
                        nav.popBackStack()
                    } else {
                        false
                    }
                    // Keep the overlay up until the page has actually left the
                    // NavHost. Dropping it on a fixed frame count lifts it a
                    // frame before home is composed, so the tool page shows up
                    // once after the cancel animation has finished.
                    scope.launch {
                        if (popped) {
                            val settled = withTimeoutOrNull(400) {
                                nav.visibleEntries.first { entries ->
                                    entries.none { it.destination.route == morph.route }
                                }
                            }
                            if (settled == null) Log.w("WyuMorph", "cancel settle timed out")
                        }
                        withFrameNanos { }
                        withFrameNanos { }
                        // This coroutine outlives the overlay. Compare the
                        // snapshot (stable across copy(page = ...)) instead of
                        // the input epoch: an incidental press during the
                        // interrupt must not strand the overlay forever, while
                        // a newer morph must never be cleared by this one.
                        if (cardMorph?.snapshot !== morph.snapshot ||
                            openPending.value
                        ) return@launch
                        cardMorph = null
                        openCancel.value = false
                        WyuMorphPageState.openingOnly = false
                        WyuMorphPageState.morphSettled = true
                        settleMorphState()
                        homeLayers.remove(morph.route)
                    }
                },
                onHandedOff = {
                    // The reverse has landed back on the source slot and the
                    // overlay is dissolving: let the live element show through
                    // underneath, with the shadow it draws itself.
                    if (cardMorph?.snapshot === morph.snapshot) {
                        WyuMorphPageState.flyingRoute = null
                    }
                },
            )
        }
        returnMorph?.let { morph ->
            CardReturnOverlay(
                snapshot = morph.snapshot,
                page = morph.page,
                pageMask = morph.pageMask,
                home = morph.home,
                reopenRequested = returnReopen.value,
                style = morph.style,
                // A leftover window keeps playing its exit, but it is
                // background: it sits *under* the new container's blurred
                // backdrop instead of floating sharp on top of it. It owns no
                // input at that layer (see CardReturnOverlay); only its moving
                // window is painted, and only where the new window is not.
                modifier = Modifier.zIndex(MorphReturnZ),
                retiring = morph.retiring,
                // While the next window is being captured there is no other
                // layer painting the backdrop. Let this retiring close keep
                // doing it until the new morph exists, so the wallpaper never
                // flashes back to its default zoom between two cards.
                drawBackdrop = { cardMorph == null },
                initialFraction = morph.initialFraction,
                onTap = { returnReopen.value = true },
                onHandedOff = {
                    // The window has landed pixel-for-pixel on the live home and
                    // is about to dissolve: hand the source slot back so the
                    // card (and the shadow it draws itself) eases in under it.
                    val live = returnMorph
                    if (cardMorph == null && live?.retiring != true &&
                        live?.snapshot === morph.snapshot
                    ) {
                        WyuMorphPageState.flyingRoute = null
                    }
                },
                onSwap = {
                    // Read the live state, not the captured `morph`: a running
                    // LaunchedEffect keeps the lambda it started with, and the
                    // overlay may have been marked retiring afterwards.
                    if (returnMorph?.retiring == true) {
                        // Parallel close finished. Detach only this overlay:
                        // the new morph owns the navigation, the title and the
                        // source slot, so none of them may be touched here.
                        returnMorph = null
                        returnReopen.value = false
                        if (cardMorph == null) settleMorphState()
                    } else {
                        // Normally already popped when the return started; this is
                        // only a fallback. Home has had the full animation to
                        // compose, so the overlay can come off immediately.
                        if (nav.currentBackStackEntry?.destination?.route == morph.route) {
                            nav.popBackStack()
                        }
                        // The return finished without being reopened; its saved
                        // page state would otherwise pile up, so drop it.
                        nav.clearBackStack(morph.route)
                        returnMorph = null
                        returnReopen.value = false
                        settleMorphState()
                        cardSnapshots.remove(morph.route)
                        homeLayers.remove(morph.route)
                        // Keep card taps waiting for a 50ms margin after the window
                        // lands, so the next snapshot comes from the settled home.
                        scope.launch {
                            delay(50)
                            WyuMorphPageState.returnSettling = false
                        }
                    }
                },
                onReopened = {
                    if (returnMorph?.retiring == true) {
                        returnMorph = null
                        returnReopen.value = false
                    } else {
                        // The page was popped when the return started; bring it
                        // back with its saved state and only then lift the overlay.
                        scope.launch {
                            if (nav.currentBackStackEntry?.destination?.route != morph.route) {
                                nav.navigate(morph.route) { restoreState = true }
                                val restored = withTimeoutOrNull(300) {
                                    nav.visibleEntries.first { entries ->
                                        entries.any { it.destination.route == morph.route }
                                    }
                                }
                                if (restored == null) Log.w("WyuMorph", "reopen settle timed out")
                            }
                            // A second BACK may have turned this very window
                            // around while the page was being restored: it
                            // belongs to the close again. Dropping it here would
                            // put the page back on screen with no animation,
                            // which is exactly the "my back press did nothing"
                            // the reopen interrupt is meant to avoid.
                            if (!returnReopen.value ||
                                returnMorph?.snapshot !== morph.snapshot
                            ) return@launch
                            withFrameNanos { }
                            withFrameNanos { }
                            if (!returnReopen.value ||
                                returnMorph?.snapshot !== morph.snapshot
                            ) return@launch
                            returnMorph = null
                            returnReopen.value = false
                            settleMorphState()
                            delay(50)
                            WyuMorphPageState.returnSettling = false
                        }
                    }
                },
            )
        }
        // Leftover windows from a rapid switch. They sit above the new morph so
        // their move stays visible until it ends, but they own nothing: no
        // navigation, no input, no shared clocks, no backdrop.
        retiringLayers.forEach { layer ->
            key(layer.snapshot) {
                CardReturnOverlay(
                    snapshot = layer.snapshot,
                    page = layer.page,
                    pageMask = layer.pageMask,
                    home = layer.home,
                    reopenRequested = false,
                    style = layer.style,
                    modifier = Modifier.zIndex(MorphReturnZ),
                    retiring = true,
                    initialFraction = layer.initialFraction,
                    onTap = {},
                    onSwap = {
                        retiringLayers.remove(layer)
                        Log.d("WyuMorph", "leftover closed " + layer.route)
                    },
                    onReopened = { retiringLayers.remove(layer) },
                    // Painted only in the frames before the new window exists;
                    // from then on the new morph owns every pixel of the screen.
                    drawBackdrop = { cardMorph == null },
                )
            }
        }
    }
}

/**
 * 绑定宿舍 / 热水设备的一级路由壳。每一级选择是独立 destination，选中后
 * 由 NavHost 的 push 转场推入下一级，返回时再逐级退回。
 */
@Composable
private fun LxtBindDestination(
    route: String,
    currentRoute: String?,
    stackRoutes: List<String>,
    reveal: Boolean,
    vm: LxtViewModel,
    level: Int,
    forValve: Boolean,
    onBack: () -> Unit,
    onNext: (Int) -> Unit,
    onDone: () -> Unit,
) {
    WyuRoutePage(
        route = route,
        currentRoute = currentRoute,
        stackRoutes = stackRoutes,
        reveal = reveal,
    ) {
        LxtBindScreen(
            vm = vm,
            onBack = onBack,
            forValve = forValve,
            level = level,
            onNext = onNext,
            onDone = onDone,
        )
    }
}

/**
 * Wraps a destination with the page transition effects, deriving whether the
 * page is covered by a pushed page or is itself leaving the back stack.
 */
@Composable
private fun WyuRoutePage(
    route: String,
    currentRoute: String?,
    stackRoutes: List<String>,
    startSharp: Boolean = false,
    reveal: Boolean = false,
    activeOverride: Boolean = false,
    content: @Composable () -> Unit,
) {
    val active = activeOverride || currentRoute == route
    WyuPageEffects(
        active = active,
        covered = !active && route in stackRoutes,
        leaving = stackRoutes.isNotEmpty() && route !in stackRoutes,
        // A page revealed by a pop travels too (it slides back in on its own
        // duration), so it keeps the display corner for that travel and only
        // squares off once it has landed — that lives in WyuPageEffects now.
        startSharp = startSharp,
        // A page revealed while the morph overlay is up must arrive bright:
        // the overlay has already faded to the undimmed home, so starting it
        // dimmed would flash the whole screen dark at the hand-off.
        startDimmed = reveal && !activeOverride,
    ) {
        CompositionLocalProvider(LocalWyuMorphRoute provides route) {
            content()
        }
    }
}

/**
 * A recorded page: its pixels plus the mask that was baked into them on that
 * same frame.
 *
 * These two have to travel together. The NavHost records the page inside its own
 * mask, so the shrink and the offset are already in the bitmap; the overlay only
 * applies the *difference* to the mask the window wears now. Keeping the mask in
 * a single global slot meant a failed re-capture could clear it while the
 * previous bitmap stayed in place — the window then scaled that bitmap from 1:1
 * and the page came out as a small off-centre window with the level above
 * showing around it.
 */
private data class PageShot(val bitmap: Bitmap, val mask: PageMask?)

private data class CardMorph(
    val route: String,
    val snapshot: SharedCardSnapshot,
    val home: SharedHomeLayers,
    val page: Bitmap? = null,
    /** The mask baked into [page]'s pixels; always recorded on the same frame as
     *  the bitmap. Compensation in the overlay needs both or neither. */
    val pageMask: PageMask? = null,
    val style: WyuMorphStyle = WyuMorphStyle.Tile,
    /** Born from an interrupt: the page is already at rest, so this morph
     *  must not sink/shrink it again. */
    val suppressPageSettle: Boolean = false,
)

private data class CardReturn(
    val route: String,
    val snapshot: SharedCardSnapshot,
    val page: Bitmap?,
    val home: SharedHomeLayers?,
    /** The mask baked into [page]'s pixels; see [CardMorph.pageMask]. */
    val pageMask: PageMask? = null,
    val style: WyuMorphStyle = WyuMorphStyle.Tile,
    /** Parallel close left behind by a press. Keeps its own animation but
     *  owns no navigation and no global page state. */
    val retiring: Boolean = false,
    /** Close progress to resume from when taking over an interrupted open. */
    val initialFraction: Float = 0f,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
