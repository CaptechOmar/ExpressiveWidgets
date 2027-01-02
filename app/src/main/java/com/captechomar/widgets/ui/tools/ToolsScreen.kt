package com.captechomar.widgets.ui.tools

import androidx.compose.runtime.CompositionLocalProvider
import com.captechomar.widgets.ui.PageAnim
import com.captechomar.widgets.ui.LocalPageAnim
import com.captechomar.widgets.ui.pageItem
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.captechomar.widgets.R
import com.captechomar.widgets.ui.Container

internal const val FAVORITES = "favorites"

/** A tool together with the category it lives in; [key] is how favorites and navigation refer to it. */
internal class Entry(val tool: Tool, val category: ToolCategory) {
    val key = "${category.id}/${tool.id}"
}

/**
 * The Tools tab: category tiles, then a category's tools, then one tool. Back steps out one level.
 * [onMode] says what is open so the bottom bar can hide: 0 nothing, 1 a tool, 2 a full-screen tool.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolsTab(openTool: String? = null, onOpened: () -> Unit = {}, resetKey: Int = 0, wideLayout: Boolean = false, onMode: (Int) -> Unit) {
    val favorites = rememberFavorites()
    val recents = rememberRecentTools()
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var toolKey by rememberSaveable { mutableStateOf<String?>(null) }

    val everything = ToolCategories.all.flatMap { c -> c.tools.map { Entry(it, c) } }
    val favoriteEntries = everything.filter { it.key in favorites.keys }
    val favoritesCategory = ToolCategory(FAVORITES, "Favorites", "Your starred tools", R.drawable.tool_star_filled, MaterialShapes.Gem, favoriteEntries.map { it.tool })

    // if the last favorite is removed while its page is open, go back to the tiles
    LaunchedEffect(favoriteEntries.isEmpty(), categoryId) {
        if (categoryId == FAVORITES && favoriteEntries.isEmpty()) {
            categoryId = null
            toolKey = null
        }
    }

    val recentEntries = recents.items.mapNotNull { (k, time) -> everything.firstOrNull { it.key == k }?.let { it to time } }
    LaunchedEffect(toolKey) { toolKey?.let { recents.record(it) } }

    val category = if (categoryId == FAVORITES) favoritesCategory.takeIf { favoriteEntries.isNotEmpty() } else ToolCategories.all.firstOrNull { it.id == categoryId }
    val rows = when {
        category == null -> emptyList()
        category.id == FAVORITES -> favoriteEntries
        else -> category.tools.map { Entry(it, category) }
    }
    val open = everything.firstOrNull { it.key == toolKey }?.takeIf { category != null }

    // on a tablet or a wide window the tools show as a list on the left and the open tool on the right
    val wide = wideLayout
    val split = wide && open?.tool?.fullScreen != true
    SideEffect { onMode(if (open == null) 0 else if (open.tool.fullScreen) 2 else if (wide) 0 else 1) }
    DisposableEffect(Unit) { onDispose { onMode(0) } }
    // Pages are layered: the page on top, with the page it returns to always composed beneath it.
    // Opening fades the new page in over the old one; going back (gesture or button) slides the top page away.
    val backP = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // how far the top page has left; unlike [back] it never overshoots, so the page can't fade out and back in
    val leaveP = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var backEdgeRight by remember { mutableStateOf(false) }
    var committing by remember { mutableStateOf(false) }
    // the page that is on its way out; only that page fades, so resetting the animation can never bring it back
    var leavingKey by remember { mutableStateOf<Pair<String?, String?>?>(null) }
    var instant by remember { mutableStateOf(true) }
    // an app-icon shortcut opens a tool straight away, given as "category/tool"
    LaunchedEffect(openTool) {
        val parts = openTool?.split('/')
        if (parts != null && parts.size == 2) {
            instant = true
            categoryId = parts[0]
            toolKey = openTool
        }
        if (openTool != null) onOpened()
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // each category list animates its own items; the tiles page uses the tab's animation
    val rootAnim = LocalPageAnim.current
    val pageAnims = remember { mutableMapOf<Pair<String?, String?>, PageAnim>() }

    suspend fun commitPop() {
        if (committing) return
        val top = if (toolKey != null) Pair<String?, String?>(categoryId, toolKey) else if (categoryId != null) Pair<String?, String?>(categoryId, null) else return
        committing = true
        leavingKey = top
        // the page being returned to clears while the top page leaves, then its items come back one after another
        val under = if (toolKey != null) Pair<String?, String?>(categoryId, null) else Pair<String?, String?>(null, null)
        val underAnim = pageAnims[under] ?: if (under.first == null) rootAnim else null
        underAnim?.hide()
        kotlinx.coroutines.coroutineScope {
            launch { androidx.compose.animation.core.animate(leaveP.floatValue, 1f, animationSpec = androidx.compose.animation.core.tween(170)) { v, _ -> leaveP.floatValue = v } }
            androidx.compose.animation.core.animate(backP.floatValue, 1f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 800f)) { v, _ -> backP.floatValue = v }
        }
        scope.launch { underAnim?.reveal() }
        // take the leaving page out first; it stays invisible until it is gone
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            instant = true
            if (toolKey != null) toolKey = null else categoryId = null
        }
        // and only a few frames later reset the animation, when nothing depends on it any more
        repeat(3) { androidx.compose.runtime.withFrameNanos { } }
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            backP.floatValue = 0f
            leaveP.floatValue = 0f
            leavingKey = null
            committing = false
        }
    }
    // tapping Tools in the navigation bar while a category is open returns to the main tools page
    LaunchedEffect(resetKey) { if (resetKey > 0 && categoryId != null && toolKey == null) commitPop() }
    PredictiveBackHandler(enabled = category != null && !split) { events ->
        try {
            events.collect { e ->
                if (committing) return@collect
                backEdgeRight = e.swipeEdge == androidx.activity.BackEventCompat.EDGE_RIGHT
                backP.floatValue = e.progress
                leaveP.floatValue = e.progress
            }
            // the pop runs in our own scope, so the back handler being cancelled or called twice can't cut it short
            if (!committing) scope.launch { commitPop() }
        } catch (c: CancellationException) {
            if (committing) throw c
            scope.launch {
                launch { androidx.compose.animation.core.animate(leaveP.floatValue, 0f, animationSpec = androidx.compose.animation.core.tween(180)) { v, _ -> leaveP.floatValue = v } }
                androidx.compose.animation.core.animate(backP.floatValue, 0f, animationSpec = androidx.compose.animation.core.tween(180)) { v, _ -> backP.floatValue = v }
            }
            throw c
        }
    }
    LaunchedEffect(categoryId, toolKey) { instant = false }

    @Composable
    fun Page(cid: String?, tid: String?) {
        val cat = if (cid == FAVORITES) favoritesCategory.takeIf { favoriteEntries.isNotEmpty() } else ToolCategories.all.firstOrNull { it.id == cid }
        val pageRows = when {
            cat == null -> emptyList()
            cat.id == FAVORITES -> favoriteEntries
            else -> cat.tools.map { Entry(it, cat) }
        }
        val page = everything.firstOrNull { it.key == tid }?.takeIf { cat != null }
        ToolsPages(
            cat, page, pageRows, favoriteEntries, favoritesCategory, favorites,
            { id -> if (id == null) { if (!committing) scope.launch { commitPop() } } else categoryId = id },
            { id -> if (id == null) { if (!committing) scope.launch { commitPop() } } else toolKey = id },
            recents = recentEntries,
            openRecent = { k -> categoryId = k.substringBefore('/'); toolKey = k },
        )
    }

    // The pages form a stack: tiles, then a category, then a tool. Only the top two are drawn, and each keeps its
    // own composition (scroll position, state) for as long as it is in the stack, so nothing is rebuilt or flashes
    // when the page on top goes away.
    val stack = listOfNotNull(
        Pair<String?, String?>(null, null),
        categoryId?.let { Pair<String?, String?>(it, null) },
        toolKey?.let { Pair<String?, String?>(categoryId, it) },
    )
    val shown = stack.takeLast(2)
    // on a tablet the list stays on screen when the category changes, so its items are cleared and brought back in here
    fun splitGo(cat: String?, tool: String?, replay: Boolean) {
        scope.launch {
            if (replay) rootAnim?.hide()
            categoryId = cat
            toolKey = tool
            if (replay) rootAnim?.reveal()
        }
    }
    if (split) {
        BackHandler(enabled = categoryId != null) { if (toolKey != null) splitGo(categoryId, null, true) else splitGo(null, null, true) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val toolOpen = open != null
            val listWidth by animateDpAsState(if (toolOpen) 380.dp else maxWidth, androidx.compose.animation.core.tween(320), label = "list")
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(listWidth).fillMaxHeight()) {
                    ToolsPages(
                        category, null, rows, favoriteEntries, favoritesCategory, favorites,
                        { id -> splitGo(id, null, true) },
                        { id -> splitGo(categoryId, id, false) },
                        selectedKey = toolKey,
                        recents = recentEntries,
                        openRecent = { k -> splitGo(k.substringBefore('/'), k, true) },
                        adaptive = true,
                        singleColumn = toolOpen,
                    )
                }
                val o = open
                if (o != null) key(o.key) {
                    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) { shown.animateTo(1f, androidx.compose.animation.core.tween(280, delayMillis = 120)) }
                    Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = shown.value }) {
                        val title = if (o.tool.id == "level" && LevelFlip.on) "Flip to Align" else o.tool.title
                        if (o.tool.fill) {
                            Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 16.dp, top = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                PageHeader(title, onBack = null, iconRes = o.tool.iconRes) { FavoriteButton(o.key in favorites.keys) { favorites.toggle(o.key) } }
                                Box(Modifier.weight(1f).fillMaxWidth()) { o.tool.content() }
                            }
                        } else {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(
                                    Modifier.widthIn(max = 860.dp).fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 20.dp, bottom = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    PageHeader(title, onBack = null, iconRes = o.tool.iconRes) { FavoriteButton(o.key in favorites.keys) { favorites.toggle(o.key) } }
                                    o.tool.content()
                                }
                            }
                        }
                    }
                }
            }
        }
    } else Box(Modifier.fillMaxSize()) {
        shown.forEachIndexed { index, pg ->
            val isTop = index == shown.lastIndex
            key(pg) {
                val enter = remember { androidx.compose.animation.core.Animatable(if (instant || !isTop) 1f else 0f) }
                LaunchedEffect(Unit) { if (enter.value < 1f) enter.animateTo(1f, androidx.compose.animation.core.tween(220)) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = backP.floatValue
                            if (isTop) {
                                val leaving = leavingKey == pg
                                val lv = if (committing && !leaving) 0f else leaveP.floatValue.coerceIn(0f, 1f)
                                // the page being left shrinks, slides toward the edge and fades
                                val scale = (0.94f + 0.06f * enter.value) * (1f - 0.1f * lv)
                                scaleX = scale; scaleY = scale
                                translationX = (if (backEdgeRight) -1f else 1f) * size.width * 0.06f * lv
                                alpha = (if (leaving) 1f - lv else enter.value).coerceIn(0f, 1f)
                                shape = RoundedCornerShape(28.dp)
                                clip = lv > 0f || enter.value < 1f
                            } else {
                                // the page underneath waits shrunken and pops up to full size as the top page leaves
                                val scale = 0.92f + 0.08f * p
                                scaleX = scale; scaleY = scale
                                shape = RoundedCornerShape(28.dp)
                                clip = p < 1f
                            }
                        }
                        .background(MaterialTheme.colorScheme.background)
                        // blank space must not let taps through to the page underneath
                        .pointerInput(Unit) { detectTapGestures { } },
                ) {
                    // a category list gets its own animation: it plays when the list opens (not when restored)
                    val parentAnim = LocalPageAnim.current
                    val own = remember {
                        if (pg.first != null && pg.second == null) PageAnim(intro = !instant && isTop, parent = parentAnim).also { pageAnims[pg] = it } else null
                    }
                    DisposableEffect(pg) { onDispose { if (pageAnims[pg] === own) pageAnims.remove(pg) } }
                    LaunchedEffect(Unit) { if (!instant && isTop) own?.reveal() }
                    CompositionLocalProvider(LocalPageAnim provides (own ?: parentAnim)) { Page(pg.first, pg.second) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolsPages(
    category: ToolCategory?,
    open: Entry?,
    rows: List<Entry>,
    favoriteEntries: List<Entry>,
    favoritesCategory: ToolCategory,
    favorites: Favorites,
    setCategory: (String?) -> Unit,
    setTool: (String?) -> Unit,
    selectedKey: String? = null,
    recents: List<Pair<Entry, Long>> = emptyList(),
    openRecent: (String) -> Unit = {},
    adaptive: Boolean = false,
    singleColumn: Boolean = false,
) {

    if (open != null && open.tool.fullScreen) {
        Box(Modifier.fillMaxSize()) {
            open.tool.content()
            // floating back and favorite buttons
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(16.dp),
            ) {
                Row {
                    FavoriteButton(open.key in favorites.keys) { favorites.toggle(open.key) }
                    IconButton(onClick = { setTool(null) }) {
                        Icon(painterResource(R.drawable.tool_back), contentDescription = "Back")
                    }
                }
            }
        }
        return
    }

    if (open != null && open.tool.fill) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PageHeader(if (open.tool.id == "level" && LevelFlip.on) "Flip to Align" else open.tool.title, onBack = { setTool(null) }, iconRes = open.tool.iconRes) {
                FavoriteButton(open.key in favorites.keys) { favorites.toggle(open.key) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { open.tool.content() }
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // phones keep two tiles or one row per line; wide windows fit as many as they comfortably can
    val tileCols = if (adaptive && !singleColumn) (maxWidth / 230.dp).toInt().coerceIn(2, 4) else 2
    val rowCols = if (adaptive && !singleColumn) (maxWidth / 360.dp).toInt().coerceIn(1, 3) else 1
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 20.dp + com.captechomar.widgets.ui.LocalBottomBarPad.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            category == null -> {
                // a wide window (a tablet in landscape) has room for the greeting on one line
                ToolsGreeting(oneLine = adaptive && !singleColumn, Modifier.pageItem(0))
                var slot = 1
                if (recents.isNotEmpty()) {
                    SectionLabel("Recently used", Modifier.pageItem(slot++))
                    RecentRow(recents, { openRecent(it.key) }, Modifier.pageItem(slot++))
                }
                SectionLabel("Categories", Modifier.pageItem(slot++))
                val base = slot
                val tiles = (if (favoriteEntries.isNotEmpty()) listOf(favoritesCategory) else emptyList()) + ToolCategories.all
                // with an odd number of categories the first one is wide and lists some of its tools
                val wideFirst = tiles.size % 2 == 1
                val rowsOfTiles = mutableListOf<List<Int>>()
                var next = 0
                if (wideFirst) { val n = (tileCols - 2).coerceAtLeast(0); rowsOfTiles += (0..n).toList(); next = n + 1 }
                while (next < tiles.size) { val e = minOf(next + tileCols, tiles.size); rowsOfTiles += (next until e).toList(); next = e }
                rowsOfTiles.forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        group.forEach { idx ->
                            val isWide = wideFirst && idx == 0
                            CategoryCard(tiles[idx], idx, isWide, Modifier.weight(if (isWide) 2f.coerceAtMost(tileCols.toFloat()) else 1f).pageItem(base + idx)) { setCategory(tiles[idx].id) }
                        }
                        val used = group.size + (if (wideFirst && 0 in group) 1 else 0)
                        repeat((tileCols - used).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            open == null -> {
                Box(Modifier.pageItem(0)) { PageHeader(category.title, onBack = { setCategory(null) }) }
                rows.chunked(rowCols).forEachIndexed { r, group ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        group.forEachIndexed { c, e ->
                            val i = r * rowCols + c
                            Container(
                                Modifier
                                    .weight(1f).fillMaxHeight()
                                    .pageItem(1 + i)
                                    .then(if (e.key == selectedKey) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp)) else Modifier)
                                    .clip(RoundedCornerShape(28.dp)).clickable { setTool(e.key) },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    ToolShape(e.tool.iconRes, i, ROW_SHAPES[i % ROW_SHAPES.size], 56)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(e.tool.title, style = MaterialTheme.typography.titleLarge)
                                        Text(e.tool.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        repeat(rowCols - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            else -> {
                PageHeader(if (open.tool.id == "level" && LevelFlip.on) "Flip to Align" else open.tool.title, onBack = { setTool(null) }, iconRes = open.tool.iconRes) {
                    FavoriteButton(open.key in favorites.keys) { favorites.toggle(open.key) }
                }
                open.tool.content()
            }
        }
    }
    }
}

private val MrsSheppards = FontFamily(Font(R.font.mrs_sheppards))

/** The greeting in handwriting with the robot beside it: two lines, or one on a wide window. */
@Composable
private fun ToolsGreeting(oneLine: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (oneLine) {
            Text("Hello, What are you up to today?", fontFamily = MrsSheppards, fontSize = 30.sp, color = MaterialTheme.colorScheme.onSurface)
        } else {
            Column {
                Text("Hello,", fontFamily = MrsSheppards, fontSize = 44.sp, lineHeight = 46.sp, color = MaterialTheme.colorScheme.onSurface)
                Text("What are you up to today?", fontFamily = MrsSheppards, fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ToolsRobot(Modifier.size(84.dp))
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(start = 8.dp, top = 4.dp))
}

@Composable
private fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painterResource(if (favorite) R.drawable.tool_star_filled else R.drawable.tool_star),
            contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PageHeader(title: String, onBack: (() -> Unit)?, iconRes: Int? = null, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(painterResource(R.drawable.tool_back), contentDescription = "Back") }
        if (iconRes != null) Icon(painterResource(iconRes), null, Modifier.padding(start = if (onBack != null) 2.dp else 12.dp).size(28.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp).weight(1f))
        trailing()
    }
}

/** The shapes behind the tool rows, in the order they are handed out: angular and soft ones, with few cookies. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val ROW_SHAPES: List<RoundedPolygon> = listOf(
    MaterialShapes.Slanted, MaterialShapes.Pill, MaterialShapes.Bun, MaterialShapes.Pentagon, MaterialShapes.Arch,
    MaterialShapes.Gem, MaterialShapes.Ghostish, MaterialShapes.Cookie6Sided,
)

/** Six colour pairs so neighbouring tiles never match. */
@Composable
internal fun pair(index: Int): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (index % 6) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.tertiaryContainer to c.onTertiaryContainer
        2 -> c.secondaryContainer to c.onSecondaryContainer
        3 -> c.primary to c.onPrimary
        4 -> c.tertiary to c.onTertiary
        else -> c.secondary to c.onSecondary
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolShape(iconRes: Int, index: Int, polygon: RoundedPolygon, size: Int) {
    val (bg, fg) = pair(index + 1)
    Box(Modifier.size(size.dp).smoothShape(polygon.toShape(), bg), contentAlignment = Alignment.Center) {
        Icon(painterResource(iconRes), contentDescription = null, tint = fg, modifier = Modifier.size((size * 0.45f).dp))
    }
}

/**
 * Fills [shape] with [color]. Clipping to a polygon is not anti-aliased on some devices and leaves jagged edges;
 * drawing the outline is, so the colour is painted this way and the clip is left to the content inside.
 */
internal fun Modifier.smoothShape(shape: Shape, color: Color): Modifier = drawBehind {
    drawOutline(shape.createOutline(size, layoutDirection, this), color)
}
