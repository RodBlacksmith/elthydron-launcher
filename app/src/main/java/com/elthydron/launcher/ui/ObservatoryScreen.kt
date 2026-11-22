package com.elthydron.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.WatchWidget
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The Observatory: real widgets from the apps themselves (Clock, Sleep as Android, weather,
 * Gmail), stacked full width. "Arrange" changes heights and order.
 */
@Composable
fun ObservatoryScreen(act: MainActivity, onAddWidget: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    var arranging by remember { mutableStateOf(false) }
    val list = act.vault.state.observatory

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("The Observatory", color = p.accent, fontFamily = fonts.lore, fontSize = 36.sp)
                DimText("Time, sleep, sky and mail, straight from their own apps.")
            }
            if (list.isNotEmpty()) {
                TextButton(onClick = { arranging = !arranging }) {
                    Text(if (arranging) "Done" else "Arrange", color = p.accent)
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val widthDp = (maxWidth - 24.dp).value.toInt()
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                list.forEachIndexed { index, w ->
                    key(w.id) {
                        WatchCard(act, w, widthDp, arranging, isFirst = index == 0, isLast = index == list.lastIndex)
                    }
                }
                if (list.isEmpty()) {
                    DimText(
                        "Nothing in the sky yet. Add your Clock, Sleep as Android, F*ing Weather and Gmail widgets.",
                        Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                    )
                }
                TextButton(onClick = onAddWidget, modifier = Modifier.padding(top = 4.dp)) {
                    Text("+ Add a widget", color = p.accent, fontFamily = fonts.lore, fontSize = 18.sp)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun WatchCard(act: MainActivity, w: WatchWidget, widthDp: Int, arranging: Boolean, isFirst: Boolean, isLast: Boolean) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(w.heightDp.dp)
            .clip(shape)
    ) {
        val view = remember(w.id) { act.widgets.viewFor(w.id) }
        if (view == null) {
            Box(Modifier.fillMaxSize().background(p.surface), contentAlignment = Alignment.Center) {
                DimText("This widget's app is gone.")
            }
        } else {
            AndroidView(
                factory = {
                    act.widgets.detach(view)
                    view
                },
                modifier = Modifier.fillMaxSize(),
                update = { v -> act.widgets.updateSize(v, w.id, widthDp, w.heightDp) },
            )
        }
        if (arranging) {
            // Covers the widget so taps go to these controls, not to the widget.
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xB3000000))
                    .blockTouches()
                    .padding(10.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${w.heightDp} dp tall", color = p.text, fontSize = 13.sp, fontFamily = FontFamily.Default)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArrangeButton("↑", enabled = !isFirst) { act.vault.moveWatch(w.id, -1) }
                    ArrangeButton("↓", enabled = !isLast) { act.vault.moveWatch(w.id, 1) }
                    ArrangeButton("−") { act.vault.resizeWatch(w.id, -40) }
                    ArrangeButton("+") { act.vault.resizeWatch(w.id, 40) }
                    ArrangeButton("✕") { act.removeWidget(w.id) }
                }
            }
        }
    }
}

@Composable
private fun ArrangeButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .size(44.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) p.accent else p.textDim.copy(alpha = 0.3f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color(0xFF1A1208), fontSize = 20.sp, fontFamily = FontFamily.Default)
    }
}

/** Every widget on the phone, grouped by app, with a preview. */
@Composable
fun WidgetPicker(act: MainActivity, onPick: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val groups by produceState<List<Pair<String, List<AppWidgetProviderInfo>>>?>(initialValue = null) {
        value = withContext(Dispatchers.Default) { act.widgets.providerGroups() }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(p.bgTop)
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OverlayHeader("Add a widget", onDismiss)
        val g = groups
        if (g == null) {
            DimText("Gathering widgets…", Modifier.padding(20.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                for ((appLabel, infos) in g) {
                    item { Text(appLabel, color = p.accent, fontFamily = fonts.lore, fontSize = 20.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                    items(infos) { info -> PickerRow(act, info) { onPick(info) } }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(act: MainActivity, info: AppWidgetProviderInfo, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val preview by produceState<ImageBitmap?>(initialValue = null, info) {
        value = withContext(Dispatchers.Default) {
            try {
                val d = info.loadPreviewImage(ctx, 0) ?: info.loadIcon(ctx, 0)
                if (d != null) scaled(d, 420) else null
            } catch (e: Exception) {
                null
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .glass()
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            val bmp = preview
            if (bmp != null) Image(bmp, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Text(info.loadLabel(act.packageManager).orEmpty(), color = p.text, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
    }
}

private fun scaled(d: Drawable, maxPx: Int): ImageBitmap {
    val iw = if (d.intrinsicWidth > 0) d.intrinsicWidth else maxPx
    val ih = if (d.intrinsicHeight > 0) d.intrinsicHeight else maxPx
    val scale = minOf(1f, maxPx.toFloat() / maxOf(iw, ih))
    return d.toBitmap((iw * scale).toInt().coerceAtLeast(1), (ih * scale).toInt().coerceAtLeast(1)).asImageBitmap()
}
