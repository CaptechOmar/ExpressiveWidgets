package com.captechomar.widgets.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.captechomar.widgets.R
import com.captechomar.widgets.widgets.MusicRenderer
import com.captechomar.widgets.widgets.MusicVariant
import com.captechomar.widgets.widgets.MusicVariants
import kotlin.math.ceil

// colours of the picture of the widget on the Music card, taken from the reference screenshot
private val PreviewPlay = Color(0xFF5CBBA7)
private val PreviewSkip = Color(0xFF72B6C1)
private val PreviewPlayIcon = Color(0xFF004B3D)
private val PreviewSkipIcon = Color(0xFF004141)

/**
 * The Music card on the Widgets tab. There is no Add button: the card shows a picture of a widget, and tapping it
 * opens the page with the shapes to choose from. [polygon] and [index] give the note its shape and colour like the
 * other cards.
 */
@Composable
internal fun MusicCard(index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Container(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(181.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            // the title sits at the top and the note below it
            Column(Modifier.padding(start = 10.dp, top = 9.dp)) {
                Text("Music", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(25.dp))
                ShapeIcon(R.drawable.kind_music, index, polygon, 70.dp)
            }
            MusicWidgetPicture(Modifier.padding(top = 13.dp).size(147.dp))
        }
    }
}

/** A picture of the 2 x 2 music widget: album art, play, previous and next, each in its own shape. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MusicWidgetPicture(modifier: Modifier = Modifier) {
    val cookie = MaterialShapes.Cookie12Sided.toShape()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Image(
                painterResource(R.drawable.music_preview_art), contentDescription = null,
                modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape), contentScale = ContentScale.Crop,
            )
            Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(PreviewPlay), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(28.dp), tint = PreviewPlayIcon)
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.weight(1f).aspectRatio(1f).clip(cookie).background(PreviewSkip), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_skip_previous), null, Modifier.size(28.dp), tint = PreviewSkipIcon)
            }
            Box(Modifier.weight(1f).aspectRatio(1f).clip(cookie).background(PreviewSkip), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_skip_next), null, Modifier.size(28.dp), tint = PreviewSkipIcon)
            }
        }
    }
}

/**
 * The page behind the Music card: the shapes the music widget comes in. Its items take part in the page animation
 * (the header first, then one card per shape), so they come in like the tool categories do. Tapping a shape asks
 * the launcher to add it to the home screen.
 */
@Composable
internal fun MusicPickerContent(onBack: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.pageItem(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.tool_back), contentDescription = "Back") }
            Text("Music", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))
        }
    }
    MusicVariants.all.forEachIndexed { i, variant ->
        Container(Modifier.pageItem(1 + i).clip(RoundedCornerShape(28.dp)).clickable { MusicVariants.requestAdd(context, variant) }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(variant.title, style = MaterialTheme.typography.titleLarge)
                Text(variant.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            VariantPreview(variant)
        }
    }
}

/** What the shape looks like on the home screen, drawn by the widget's own renderer with the album art playing now. */
@Composable
private fun VariantPreview(variant: MusicVariant) {
    val context = LocalContext.current
    val w = 960
    val h = ceil(w * MusicRenderer.HEIGHT_RATIO * variant.config.heightScale).toInt()
    val bitmap: Bitmap = remember(variant.id) { MusicRenderer.render(context, variant.config, w, h) }
    Image(
        bitmap.asImageBitmap(), contentDescription = "${variant.title} music widget",
        modifier = Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h),
        contentScale = ContentScale.FillWidth,
    )
}
