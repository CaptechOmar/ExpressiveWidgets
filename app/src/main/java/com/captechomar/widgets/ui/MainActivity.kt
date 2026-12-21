package com.captechomar.widgets.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import com.captechomar.widgets.R
import com.captechomar.widgets.ui.tools.ToolsTab
import com.captechomar.widgets.ui.tools.smoothShape
import com.captechomar.widgets.ui.tools.Choice
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.graphics.shapes.RoundedPolygon
import kotlin.random.Random
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import com.captechomar.widgets.widgets.BatteryKind
import com.captechomar.widgets.widgets.MusicKind
import com.captechomar.widgets.widgets.DrawingKind
import com.captechomar.widgets.widgets.CounterKind
import com.captechomar.widgets.widgets.SavingsKind
import com.captechomar.widgets.widgets.ShortcutsKind
import com.captechomar.widgets.widgets.FolderKind
import com.captechomar.widgets.widgets.FolderWidgets
import com.captechomar.widgets.widgets.WeatherKind
import com.captechomar.widgets.widgets.WidgetKind
import com.captechomar.widgets.widgets.WidgetKinds
import com.captechomar.widgets.widgets.WidgetUpdater

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    private var pendingTool by mutableStateOf<String?>(null)
    // true when the app is opened, false when the activity is only recreated (rotation): the opening animation plays once
    private var openedFresh = false

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        pendingTool = intent.getStringExtra("open_tool")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openedFresh = savedInstanceState == null
        enableEdgeToEdge()
        requestHighRefreshRate()
        if (savedInstanceState == null) pendingTool = intent?.getStringExtra("open_tool")
        setContent {
            AppTheme {
                var tab by rememberSaveable { mutableIntStateOf(1) }
                // what the Tools tab has open: 0 nothing, 1 a tool, 2 a full-screen tool (the ruler)
                var toolMode by remember { mutableIntStateOf(0) }
                val inTool = tab == 1 && toolMode != 0
                LaunchedEffect(pendingTool) { if (pendingTool != null) tab = 1 }
                // each tab animates on its own, so the page that leaves and the page that arrives overlap (a crossfade)
                val anims = remember { arrayOf(PageAnim(), PageAnim(intro = openedFresh)) }
                var shownTab by remember { mutableIntStateOf(tab) }
                var outgoingTab by remember { mutableStateOf<Int?>(null) }
                LaunchedEffect(tab) {
                    val arriving = tab
                    val stale = outgoingTab
                    outgoingTab = null
                    stale?.let { anims[it].reset() }
                    if (arriving == shownTab) {
                        // opening the app, or the tab was switched back before the change finished
                        anims[arriving].introOrSettle()
                        return@LaunchedEffect
                    }
                    val leaving = shownTab
                    anims[arriving].hide()
                    outgoingTab = leaving
                    shownTab = arriving
                    coroutineScope {
                        launch { anims[leaving].leave(); outgoingTab = null; anims[leaving].reset() }
                        launch { anims[arriving].reveal(baseDelayMs = PageAnim.TAB_ENTER_DELAY_MS) }
                    }
                }
                var searching by remember { mutableStateOf(false) }
                var toolsReset by remember { mutableIntStateOf(0) }
                val cfg = LocalConfiguration.current
                // tablets get a side rail; phones keep the floating bar even when rotated
                val railMode = cfg.smallestScreenWidthDp >= 600
                // only a tablet in landscape gets the wide layouts; in portrait everything is as on a phone
                val landscapeWide = railMode && cfg.screenWidthDp > cfg.screenHeightDp && cfg.screenWidthDp >= 720
                val pageFor: @Composable (Int) -> Unit = { t ->
                    CompositionLocalProvider(LocalPageAnim provides anims[t]) {
                        if (t == 0) WidgetsTab(refresh, wide = landscapeWide)
                        else ToolsTab(pendingTool, { pendingTool = null }, resetKey = toolsReset, wideLayout = landscapeWide) { toolMode = it }
                    }
                }
                // the page that is leaving stays on top, and blocks taps, until it has faded out
                val pages: @Composable () -> Unit = {
                    key(shownTab) { pageFor(shownTab) }
                    outgoingTab?.let { o -> key(o) { Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { pageFor(o) } } }
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                  Box(Modifier.fillMaxSize()) {
                    if (railMode) {
                        val fullScreen = tab == 1 && toolMode == 2
                        Row(Modifier.fillMaxSize()) {
                            if (!fullScreen) {
                                Column(
                                    Modifier.fillMaxHeight()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Top + WindowInsetsSides.Bottom))
                                        .width(88.dp).padding(top = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    RailItem("Tools", R.drawable.tab_tools, R.drawable.tab_tools_fill, tab == 1) { if (tab == 1) toolsReset++ else tab = 1 }
                                    RailItem("Widgets", R.drawable.kind_shortcuts, R.drawable.kind_shortcuts, tab == 0) { tab = 0 }
                                    RailItem("Search", R.drawable.sci_lucide_search, R.drawable.sci_lucide_search, false) { searching = true }
                                }
                            }
                            Box(
                                Modifier.weight(1f).fillMaxHeight().then(
                                    if (fullScreen) Modifier
                                    else Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom))
                                ),
                            ) {
                                pages()
                            }
                        }
                    } else {
                    // The page runs behind the floating bar (nothing solid under it); lists add the bar's height to
                    // their bottom padding instead. With a tool open there is no bar, only the system navigation.
                    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    Box(
                        if (tab == 1 && toolMode == 2) Modifier
                        else Modifier
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                            .padding(bottom = if (inTool) navInset else 0.dp),
                    ) {
                        CompositionLocalProvider(LocalBottomBarPad provides (if (inTool) 0.dp else navInset + 84.dp)) { pages() }
                    }
                    if (!inTool) {
                        // floating navigation, styled like the ruler's cm/in and calibrate bar
                        Row(
                            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = RoundedCornerShape(40.dp), color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 8.dp) {
                                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // tapping Tools while already there goes back to the main tools page
                                    NavItem("Tools", R.drawable.tab_tools, R.drawable.tab_tools_fill, tab == 1) { if (tab == 1) toolsReset++ else tab = 1 }
                                    NavItem("Widgets", R.drawable.kind_shortcuts, R.drawable.kind_shortcuts, tab == 0) { tab = 0 }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 8.dp,
                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).clickable { searching = true },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(painterResource(R.drawable.sci_lucide_search), contentDescription = "Search tools", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                        }
                    }
                    }
                    if (searching) ToolSearch(onDismiss = { searching = false }) { key -> searching = false; pendingTool = key }
                  }
                }
            }
        }
    }

    /** Asks for the display's fastest mode (120 Hz where there is one); the system or battery saver can still lower it. */
    private fun requestHighRefreshRate() {
        try {
            @Suppress("DEPRECATION")
            val d = if (android.os.Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
            if (d != null) {
                val cur = d.mode
                val best = d.supportedModes
                    .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                    .maxByOrNull { it.refreshRate }
                if (best != null) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = best.modeId
                        preferredRefreshRate = best.refreshRate
                    }
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= 35) window.decorView.setRequestedFrameRate(android.view.View.REQUESTED_FRAME_RATE_CATEGORY_HIGH)
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        refresh++
        com.captechomar.widgets.music.ArtFallback.refreshWallpaper(this)
        com.captechomar.widgets.music.MediaAccess.requestRebind(this)
        WidgetUpdater.updateAll(this)
        com.captechomar.widgets.widgets.WidgetPreviews.clearGenerated(this)
    }
}

@Composable
private fun WidgetsTab(refresh: Int, wide: Boolean = false) {
    if (wide) {
        WidgetsTabWide(refresh)
        return
    }
    AddPane(refresh, listBelow = true, Modifier.fillMaxSize())
}

/** Tablet layout: the widgets that can be added on the left, the ones already placed on the right. */
@Composable
private fun WidgetsTabWide(refresh: Int) {
    AddPane(refresh, listBelow = false, Modifier.fillMaxSize(), sideList = true)
}

/**
 * The widgets that can be added, one card each. The Music card opens a page of its own with the shapes the music
 * widget comes in: that page lies over the cards, its items come in with the page animation (like the tool
 * categories) and Back takes it away again. With [listBelow] the widgets already placed follow the cards.
 */
@Composable
private fun AddPane(refresh: Int, listBelow: Boolean, modifier: Modifier = Modifier, horizontalPadding: Dp = 16.dp, sideList: Boolean = false) {
    // a new random shape for every widget each time the app is opened
    val seed = rememberSaveable { Random.nextInt() }
    val shapes = remember(seed) { SHAPES.shuffled(Random(seed)) }
    val rootScroll = rememberScrollState()
    val bottomPad = LocalBottomBarPad.current

    // which widget's picker page is open (an index into WidgetKinds.all), or -1 for none
    var picker by rememberSaveable { mutableIntStateOf(-1) }
    // the folder widget whose apps are being picked, before it is added
    var folderPicking by remember { mutableStateOf<com.captechomar.widgets.widgets.AppPickKind?>(null) }
    val context = LocalContext.current
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val rootAnim = LocalPageAnim.current
    // the picker page animates its own items; it still leaves together with the tab
    val pickerAnim = remember { PageAnim(parent = rootAnim) }
    val enter = remember { Animatable(1f) }
    val leave = remember { Animatable(0f) }

    val open: (Int) -> Unit = { which ->
        if (picker < 0 && !closing) scope.launch {
            pickerAnim.hide()
            enter.snapTo(0f)
            picker = which
            launch { enter.animateTo(1f, tween(220)) }
            pickerAnim.reveal()
        }
    }
    val close: () -> Unit = {
        if (picker >= 0 && !closing) scope.launch {
            closing = true
            // the cards clear while the page leaves, then come back one after another
            if (listBelow || sideList) rootAnim?.hide()
            leave.animateTo(1f, tween(170))
            // the page is taken out first; only a few frames later, once it is really gone, is the animation reset,
            // so the page can't pop back for a frame (the flash on older Android versions)
            picker = -1
            repeat(3) { androidx.compose.runtime.withFrameNanos { } }
            leave.snapTo(0f)
            closing = false
            if (listBelow || sideList) rootAnim?.reveal()
        }
    }
    BackHandler(enabled = picker >= 0 && !closing) { close() }

    Box(modifier) {
        val cardsColumn: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod
                .fillMaxSize()
                // the cards fade out as the picker comes in and back in as it leaves
                .graphicsLayer { alpha = if (picker >= 0) 1f - enter.value * (1f - leave.value) else 1f }
                .verticalScroll(rootScroll)
                .padding(start = horizontalPadding, end = horizontalPadding, top = 20.dp, bottom = 20.dp + bottomPad),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // the position of each card from the top, for the page animation
            var slot = 0
            WidgetKinds.all.forEachIndexed { i, kind ->
                val shape = shapes[i % shapes.size]
                when {
                    kind === MusicKind -> MusicCard(kind, i, shape, Modifier.pageItem(slot++)) { open(i) }
                    kind === BatteryKind -> BatteryCard(kind, i, shape, Modifier.pageItem(slot++)) { open(i) }
                    // the counter has no card of its own: it is on the page of the Goals (savings) card
                    kind === SavingsKind -> SavingsCard(kind, i, shape, Modifier.pageItem(slot++)) { open(i) }
                    kind === CounterKind -> Unit
                    kind === DrawingKind -> DrawingCard(kind, i, shape, Modifier.pageItem(slot++)) { open(i) }
                    kind === WeatherKind -> WeatherCard(kind, i, shape, Modifier.pageItem(slot++)) { open(i) }
                    kind === ShortcutsKind -> ShortcutsCard(kind, i, shape, Modifier.pageItem(slot++)) { open(i) }
                    // the folders are on the Shortcuts page
                    kind is com.captechomar.widgets.widgets.AppPickKind || kind is com.captechomar.widgets.widgets.SlotKind -> Unit
                    else -> AddWidgetCard(kind, i, shape, Modifier.pageItem(slot++))
                }
            }
            if (listBelow) WidgetList(refresh, firstSlot = slot)
        }
        }
        if (sideList) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                cardsColumn(Modifier.weight(1f))
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .graphicsLayer { alpha = if (picker >= 0) 1f - enter.value * (1f - leave.value) else 1f }
                        .verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    WidgetList(refresh, firstSlot = 0)
                }
            }
        } else cardsColumn(Modifier)
        if (picker >= 0) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val lv = leave.value
                        val scale = (0.94f + 0.06f * enter.value) * (1f - 0.1f * lv)
                        scaleX = scale
                        scaleY = scale
                        alpha = (enter.value * (1f - lv)).coerceIn(0f, 1f)
                        shape = RoundedCornerShape(28.dp)
                        clip = lv > 0f || enter.value < 1f
                    }
                    // blank space must not let taps through to the cards underneath
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                CompositionLocalProvider(LocalPageAnim provides pickerAnim) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(start = horizontalPadding, end = horizontalPadding, top = 20.dp, bottom = 20.dp + bottomPad),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // fullscreen on a tablet in landscape: cards sit in columns like the tools lists
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val cols = if (sideList) (maxWidth / 360.dp).toInt().coerceIn(1, 3) else 1
                            Column(
                                (if (sideList) Modifier.padding(horizontal = 16.dp) else Modifier).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // the Shortcuts page has its own wide layout, so it keeps a phone-like width
                                if (sideList && WidgetKinds.all[picker] === com.captechomar.widgets.widgets.ShortcutsKind) {
                                    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        WidgetPickerContent(WidgetKinds.all[picker], onBack = close, onPickFolder = { folderPicking = it })
                                    }
                                } else WidgetPickerContent(WidgetKinds.all[picker], onBack = close, columns = cols, onPickFolder = { folderPicking = it })
                            }
                        }
                    }
                }
            }
        }
        folderPicking?.let { kind ->
            AppPickerDialog(
                title = kind.title, confirmLabel = "Add widget", single = kind.maxApps == 1,
                onConfirm = { apps ->
                    folderPicking = null
                    FolderWidgets.requestAdd(context, kind, apps)
                },
                onDismiss = { folderPicking = null },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val SHAPES: List<RoundedPolygon> = listOf(
    MaterialShapes.Arch, MaterialShapes.Fan, MaterialShapes.Slanted, MaterialShapes.Pill, MaterialShapes.Bun,
    MaterialShapes.Ghostish, MaterialShapes.Gem, MaterialShapes.Pentagon, MaterialShapes.Cookie6Sided,
)

/** The shape behind a widget's icon: backgrounds alternate primary, secondary and tertiary. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShapeIcon(iconRes: Int, index: Int, polygon: RoundedPolygon, size: Dp = 72.dp) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (index % 3) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        else -> c.tertiary to c.onTertiary
    }
    Box(Modifier.size(size).smoothShape(polygon.toShape(), bg), contentAlignment = Alignment.Center) {
        Icon(painterResource(iconRes), contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.45f))
    }
}

@Composable
private fun AddWidgetCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val awm = AppWidgetManager.getInstance(context)
    Container(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ShapeIcon(kind.iconRes, index, polygon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(kind.title, style = MaterialTheme.typography.titleLarge)
                Text(kind.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (awm.isRequestPinAppWidgetSupported) {
                FilledTonalButton(
                    onClick = { awm.requestPinAppWidget(ComponentName(context, kind.providerClass), null, null) },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) { Text("Add", style = MaterialTheme.typography.titleMedium) }
            }
        }
        if (!awm.isRequestPinAppWidgetSupported) {
            Text("Long-press your home screen, open Widgets and pick Warsha.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WidgetList(refresh: Int, firstSlot: Int) {
    val context = LocalContext.current
    val awm = AppWidgetManager.getInstance(context)
    val placed = if (refresh >= 0) {
        (WidgetKinds.all + WidgetKinds.extra).flatMap { kind ->
            awm.getAppWidgetIds(ComponentName(context, kind.providerClass)).mapIndexed { i, id -> Triple(kind, i + 1, id) }
        }
    } else emptyList()

    Text("Your widgets", style = MaterialTheme.typography.titleMedium, modifier = Modifier.pageItem(firstSlot).padding(start = 6.dp, top = 8.dp))
    if (placed.isEmpty()) {
        Container(Modifier.pageItem(firstSlot + 1)) { Text("No widgets placed yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    placed.forEachIndexed { n, (kind, number, id) ->
        Container(Modifier.pageItem(firstSlot + 1 + n)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${kind.title} #$number", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    context.startActivity(
                        Intent(context, WidgetConfigActivity::class.java)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    )
                }) { Text("Customize", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

/**
 * One destination in the floating bar: an icon, and when selected a filled pill that also shows the name. The pill is
 * rounded all the way through the change: its colour fades in while its width grows by the width of the name (which
 * slides in behind the icon), so it expands out of the icon instead of being cut off at the edge.
 */
@Composable
private fun NavItem(
    label: String, icon: Int, iconFilled: Int, selected: Boolean,
    labelAlways: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val f by androidx.compose.animation.core.animateFloatAsState(
        if (selected) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f),
        label = "navPill",
    )
    val t = f.coerceIn(0f, 1f)
    val show = if (labelAlways) 1f else t
    val ink = androidx.compose.ui.graphics.lerp(scheme.onSurfaceVariant, scheme.onPrimaryContainer, t)
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.primaryContainer.copy(alpha = scheme.primaryContainer.alpha * t))
            .clickable(onClick = onClick)
            .padding(horizontal = (20f + 2f * t).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (selected) iconFilled else icon), contentDescription = label, tint = ink)
        Text(
            label, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, softWrap = false,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
                    layout(((p.width + gap) * show).toInt(), p.height) { p.placeRelative(gap.toInt(), 0) }
                }
                .graphicsLayer { alpha = show },
        )
    }
}

/** A destination in the side rail: the icon over its name, with a filled pill behind the icon when selected. */
@Composable
private fun RailItem(label: String, icon: Int, iconFilled: Int, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(width = 56.dp, height = 32.dp).clip(RoundedCornerShape(16.dp))
                .background(if (selected) scheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (selected) iconFilled else icon), contentDescription = null,
                tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) scheme.onSurface else scheme.onSurfaceVariant)
    }
}
