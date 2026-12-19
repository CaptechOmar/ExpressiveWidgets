package com.captechomar.widgets.ui

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.R
import com.captechomar.widgets.data.Note
import com.captechomar.widgets.data.NoteItem
import com.captechomar.widgets.data.NoteStore
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.NoteKind
import com.captechomar.widgets.widgets.Palettes
import com.captechomar.widgets.widgets.PlaypenFonts
import com.captechomar.widgets.widgets.WidgetUpdater
import kotlinx.coroutines.delay

/** One line being edited; [id] keeps its text field when lines above it are removed. */
private class EditItem(val id: Int, val text: String, val checked: Boolean, val box: Boolean)

/** What is being edited: lines of text, each with or without a tick box. */
private class NoteState(initial: Note) {
    var nextId = 0
    var focusId by mutableIntStateOf(-1)
    /** The line the cursor was last in; the checklist button acts on it. */
    var currentId by mutableIntStateOf(-1)
    val items = mutableStateListOf<EditItem>()

    init {
        initial.items.forEach { items += EditItem(nextId++, it.text, it.checked, it.box) }
        if (items.isEmpty()) items += EditItem(nextId++, "", false, false)
        focusId = items.last().id
        currentId = focusId
    }

    fun note() = Note(items.map { NoteItem(it.text.trim(), it.checked, it.box) }.filter { it.text.isNotEmpty() })

    private fun indexOfCurrent() = items.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: items.lastIndex

    /** Whether the line the cursor is in has a box. */
    val currentBox get() = items.getOrNull(indexOfCurrent())?.box == true

    /** Gives the current line a box, or takes it away; the other lines keep theirs. */
    fun toggleBox() {
        val i = indexOfCurrent()
        val it = items.getOrNull(i) ?: return
        items[i] = EditItem(it.id, it.text, it.checked, !it.box)
        focusId = it.id
    }

    /** A new checklist line at the end. */
    fun addItem() {
        val id = nextId++
        items += EditItem(id, "", false, true)
        focusId = id
        currentId = id
    }

    /** Text typed into line [index]: a line break splits it, and the new line has a box if this one has. */
    fun edit(index: Int, text: String) {
        val cur = items[index]
        if (!text.contains('\n')) {
            items[index] = EditItem(cur.id, text, cur.checked, cur.box)
            return
        }
        val parts = text.split('\n')
        items[index] = EditItem(cur.id, parts.first(), cur.checked, cur.box)
        var at = index
        var last = cur.id
        parts.drop(1).forEach { part ->
            val id = nextId++
            items.add(++at, EditItem(id, part, false, cur.box))
            last = id
        }
        focusId = last
        currentId = last
    }

    /** Backspace on an empty line: first its box goes, then the line. */
    fun backspaceEmpty(index: Int) {
        val cur = items[index]
        if (cur.box) {
            items[index] = EditItem(cur.id, cur.text, cur.checked, false)
        } else if (items.size > 1) {
            items.removeAt(index)
            val prev = items[(index - 1).coerceAtLeast(0)]
            focusId = prev.id
            currentId = prev.id
        }
    }

    fun clear() {
        items.clear()
        val id = nextId++
        items += EditItem(id, "", false, false)
        focusId = id
        currentId = id
    }
}

/**
 * Opened by tapping a text note widget: a card with a box the shape and colours of the widget to type in (or a
 * checklist to fill in), and a toolbar like the handwriting one. The note is saved and the widget redrawn when it closes.
 */
class NoteActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var state: NoteState? = null

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also {
                it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val cfg = WidgetPrefs.load(this, widgetId, NoteKind.defaultConfig)
        val aspect = WidgetUpdater.aspect(this, widgetId)
        val s = NoteState(NoteStore.load(this, widgetId))
        state = s
        val col = Palettes.resolve(this, cfg.palette)
        val font = FontFamily(PlaypenFonts.typeface(this, cfg.noteWeight))

        setContent {
            AppTheme {
                var shown by remember { mutableStateOf(false) }
                var closing by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { shown = true }
                LaunchedEffect(closing) {
                    if (closing) {
                        shown = false
                        delay(230)
                        finish()
                        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
                    }
                }
                val scrim by animateFloatAsState(if (shown) 0.55f else 0f, tween(260), label = "scrim")
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrim))
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { closing = true }
                        .systemBarsPadding()
                        .imePadding()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // the box has the widget's proportions, as large as fits above the buttons
                    val cardPad = 16.dp
                    val boxW = minOf(maxWidth - cardPad * 2, (maxHeight - cardPad * 2 - 150.dp) / aspect).coerceAtLeast(120.dp)
                    AnimatedVisibility(
                        visible = shown,
                        enter = fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.82f),
                        exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.9f),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                        ) {
                            Column(
                                Modifier.padding(cardPad),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                NoteBox(s, cfg, col.container, col.content, col.accentText, font, Modifier.width(boxW).height(boxW * aspect))
                                NoteToolbar(s)
                                Button(onClick = { closing = true }, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun persist() {
        val s = state ?: return
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        NoteStore.save(this, widgetId, s.note())
        WidgetUpdater.update(this, NoteKind, widgetId)
    }

    override fun onPause() {
        persist()
        super.onPause()
    }
}

/** The box to type in: the widget's card, with its colours, font weight and (in proportion) its text size. */
@Composable
private fun NoteBox(s: NoteState, cfg: WidgetConfig, bg: Int, ink: Int, accent: Int, font: FontFamily, modifier: Modifier) {
    val inkColor = Color(ink)
    BoxWithConstraints(modifier) {
        val side: Dp = minOf(maxWidth, maxHeight)
        val radius = side * (0.14f * (0.2f + 0.8f * cfg.roundness.coerceIn(0f, 1f)) * 1.4f)
        val pad = side * 0.085f
        val fontSize = with(LocalDensity.current) { (side * 0.09f * cfg.noteSize.coerceIn(50, 200) / 100f).toSp() }
        val style = TextStyle(fontFamily = font, fontSize = fontSize, color = inkColor, lineHeight = fontSize * 1.3f)
        val keyboard = LocalSoftwareKeyboardController.current
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(radius)).background(Color(bg))) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad * 0.5f, vertical = pad)) {
                s.items.forEachIndexed { index, item ->
                    val itemFocus = remember(item.id) { FocusRequester() }
                    LaunchedEffect(s.focusId, item.id) {
                        if (s.focusId == item.id) {
                            delay(120)
                            runCatching { itemFocus.requestFocus() }
                            keyboard?.show()
                        }
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        if (item.box) {
                            Checkbox(
                                checked = item.checked, onCheckedChange = { s.items[index] = EditItem(item.id, item.text, it, true) },
                                colors = CheckboxDefaults.colors(checkedColor = Color(accent), checkmarkColor = Color(bg), uncheckedColor = inkColor),
                            )
                        }
                        Box(Modifier.weight(1f).padding(start = if (item.box) 0.dp else pad * 0.5f, top = if (item.box) 12.dp else 6.dp, bottom = 6.dp)) {
                            if (item.text.isEmpty() && s.items.size == 1) Text("Write here", style = style, modifier = Modifier.alpha(0.5f))
                            BasicTextField(
                                value = item.text, onValueChange = { s.edit(index, it) },
                                textStyle = style.copy(color = inkColor.copy(alpha = if (item.checked) 0.55f else 1f)),
                                cursorBrush = SolidColor(inkColor),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.fillMaxWidth().focusRequester(itemFocus)
                                    .onFocusChanged { if (it.isFocused) s.currentId = item.id }
                                    .onPreviewKeyEvent { e ->
                                        if (e.key == Key.Backspace && e.type == KeyEventType.KeyDown && item.text.isEmpty()) {
                                            s.backspaceEmpty(index)
                                            true
                                        } else false
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A tick box on the current line or not, add a checklist item, and wipe the note: buttons like the handwriting ones. */
@Composable
private fun NoteToolbar(s: NoteState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        FilledIconToggleButton(checked = s.currentBox, onCheckedChange = { s.toggleBox() }) {
            Icon(painterResource(R.drawable.dr_checklist), contentDescription = "Checklist")
        }
        IconButton(onClick = { s.addItem() }) {
            Icon(painterResource(R.drawable.dr_add), contentDescription = "Add item")
        }
        IconButton(onClick = { s.clear() }, enabled = !s.note().isEmpty) {
            Icon(painterResource(R.drawable.dr_clear), contentDescription = "Clear")
        }
    }
}
