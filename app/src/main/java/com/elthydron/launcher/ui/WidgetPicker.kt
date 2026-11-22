package com.elthydron.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lists every widget on the phone, grouped by app. */
@Composable
fun WidgetPicker(
    act: MainActivity,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val groups by produceState<List<Pair<String, List<AppWidgetProviderInfo>>>?>(initialValue = null) {
        value = withContext(Dispatchers.Default) { act.widgets.providerGroups() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bgTop)
            .blockTouches()
            .systemBarsPadding()
    ) {
        OverlayHeader("Add a widget", onDismiss)
        val g = groups
        if (g == null) {
            Text("Gathering widgets…", color = p.textDim, modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                for ((appLabel, list) in g) {
                    item {
                        Text(
                            appLabel,
                            color = p.accent,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                        )
                    }
                    items(list) { info ->
                        WidgetRow(act, info) { onPick(info) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetRow(act: MainActivity, info: AppWidgetProviderInfo, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val preview by produceState<ImageBitmap?>(initialValue = null, info) {
        value = withContext(Dispatchers.Default) {
            try {
                val d = info.loadPreviewImage(ctx, 0) ?: info.loadIcon(ctx, 0)
                if (d != null) scaled(d, 480) else null
            } catch (e: Exception) {
                null
            }
        }
    }
    val s = act.store.state
    val (w, h) = act.widgets.defaultCells(info, act.cellSizePx.first, act.cellSizePx.second, s.columns, s.rows)

    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            val bmp = preview
            if (bmp != null) {
                Image(bmp, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(info.loadLabel(ctx.packageManager).orEmpty(), color = p.text)
            Text("$w × $h", color = p.textDim, fontSize = 12.sp)
        }
    }
}

private fun scaled(d: Drawable, maxPx: Int): ImageBitmap {
    val iw = if (d.intrinsicWidth > 0) d.intrinsicWidth else maxPx
    val ih = if (d.intrinsicHeight > 0) d.intrinsicHeight else maxPx
    val scale = minOf(1f, maxPx.toFloat() / maxOf(iw, ih))
    val w = (iw * scale).toInt().coerceAtLeast(1)
    val h = (ih * scale).toInt().coerceAtLeast(1)
    return d.toBitmap(w, h).asImageBitmap()
}
