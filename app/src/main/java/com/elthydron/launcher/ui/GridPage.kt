package com.elthydron.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.GridItem
import com.elthydron.launcher.data.HomePage
import com.elthydron.launcher.data.ItemKind
import com.elthydron.launcher.data.PageStyle
import com.elthydron.launcher.ui.theme.LabelShadow
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlin.math.roundToInt

/** One home screen page: a grid where apps and widgets can sit anywhere. */
@Composable
fun GridPage(
    act: MainActivity,
    page: HomePage,
    cols: Int,
    rows: Int,
    editMode: Boolean,
    onEnterEdit: () -> Unit,
) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        val cellW = maxWidth / cols
        val cellH = maxHeight / rows
        val cellWpx = with(density) { cellW.toPx() }
        val cellHpx = with(density) { cellH.toPx() }
        SideEffect { act.cellSizePx = cellWpx to cellHpx }

        // Long-press on empty space → edit mode.
        Box(
            Modifier.fillMaxSize().pointerInput(editMode) {
                detectTapGestures(onLongPress = { if (!editMode) onEnterEdit() })
            }
        )

        if (editMode) {
            Canvas(Modifier.fillMaxSize()) {
                val c = p.accent.copy(alpha = 0.14f)
                for (i in 1 until cols) drawLine(c, Offset(cellWpx * i, 0f), Offset(cellWpx * i, size.height), 1f)
                for (j in 1 until rows) drawLine(c, Offset(0f, cellHpx * j), Offset(size.width, cellHpx * j), 1f)
            }
        }

        if (page.items.isEmpty() && !editMode) {
            Text(
                "This page is empty.\nLong-press anywhere to edit it.",
                modifier = Modifier.align(Alignment.Center),
                color = p.textDim,
                textAlign = TextAlign.Center,
            )
        }

        for (item in page.items) {
            key(item.id) {
                GridCell(act, page, item, cellW, cellH, cellWpx, cellHpx, editMode, onEnterEdit)
            }
        }
    }
}

@Composable
private fun GridCell(
    act: MainActivity,
    page: HomePage,
    item: GridItem,
    cellW: Dp,
    cellH: Dp,
    cellWpx: Float,
    cellHpx: Float,
    editMode: Boolean,
    onEnterEdit: () -> Unit,
) {
    val p = LocalPalette.current
    val density = LocalDensity.current
    val current by rememberUpdatedState(item)
    var drag by remember { mutableStateOf(Offset.Zero) }
    var grow by remember { mutableStateOf(Offset.Zero) }
    val active = drag != Offset.Zero || grow != Offset.Zero

    val wPx = (cellWpx * item.w + grow.x).coerceAtLeast(cellWpx * 0.6f)
    val hPx = (cellHpx * item.h + grow.y).coerceAtLeast(cellHpx * 0.6f)
    val wDp = with(density) { wPx.toDp() }
    val hDp = with(density) { hPx.toDp() }
    val onRemove: () -> Unit = { act.removeItem(page.id, item.id) }

    Box(
        Modifier
            .zIndex(if (active) 1f else 0f)
            .offset { IntOffset((cellWpx * item.col + drag.x).roundToInt(), (cellHpx * item.row + drag.y).roundToInt()) }
            .size(wDp, hDp)
            .padding(3.dp)
    ) {
        when (item.kind) {
            ItemKind.APP -> AppItem(act, item, page.style, cellH, editMode, onEnterEdit, onRemove)
            ItemKind.WIDGET -> WidgetItem(act, item, cellW * item.w, cellH * item.h)
            ItemKind.ELTH_CLOCK -> ClockWidget(cellH * item.h, editMode)
            ItemKind.PHOTO_FRAME -> PhotoFrame(item.extra)
        }

        if (editMode) {
            val shape = RoundedCornerShape(12.dp)
            // Drag the body to move it.
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(p.accent.copy(alpha = 0.10f))
                    .border(1.dp, p.accent.copy(alpha = 0.8f), shape)
                    .pointerInput(page.id, cellWpx, cellHpx) {
                        detectDragGestures(
                            onDragEnd = {
                                val it0 = current
                                val dc = (drag.x / cellWpx).roundToInt()
                                val dr = (drag.y / cellHpx).roundToInt()
                                drag = Offset.Zero
                                if ((dc != 0 || dr != 0) &&
                                    !act.store.moveResize(page.id, it0.id, it0.col + dc, it0.row + dr, it0.w, it0.h)
                                ) {
                                    act.toast("That spot is taken")
                                }
                            },
                            onDragCancel = { drag = Offset.Zero },
                        ) { change, amount ->
                            change.consume()
                            drag += amount
                        }
                    }
            )
            // ✕ removes it.
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(p.surfaceSolid)
                    .clickable { onRemove() },
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", color = p.text, fontSize = 13.sp)
            }
            // Drag the corner to resize.
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(p.accent)
                    .pointerInput(page.id, cellWpx, cellHpx) {
                        detectDragGestures(
                            onDragEnd = {
                                val it0 = current
                                val nw = ((cellWpx * it0.w + grow.x) / cellWpx).roundToInt().coerceAtLeast(1)
                                val nh = ((cellHpx * it0.h + grow.y) / cellHpx).roundToInt().coerceAtLeast(1)
                                grow = Offset.Zero
                                if ((nw != it0.w || nh != it0.h) &&
                                    !act.store.moveResize(page.id, it0.id, it0.col, it0.row, nw, nh)
                                ) {
                                    act.toast("Not enough room to resize")
                                }
                            },
                            onDragCancel = { grow = Offset.Zero },
                        ) { change, amount ->
                            change.consume()
                            grow += amount
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("⤡", color = Color.Black, fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppItem(
    act: MainActivity,
    item: GridItem,
    style: PageStyle,
    cellH: Dp,
    editMode: Boolean,
    onEnterEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val p = LocalPalette.current
    val entry = act.apps.find(item.pkg, item.cls, item.userSerial)
    val label = entry?.label ?: item.pkg.substringAfterLast('.')
    var menu by remember { mutableStateOf(false) }
    val shadowed = LocalTextStyle.current.copy(shadow = LabelShadow)

    Box(
        Modifier
            .fillMaxSize()
            .combinedClickable(
                enabled = !editMode,
                onClick = { act.apps.launch(item.pkg, item.cls, item.userSerial) },
                onLongClick = { menu = true },
            ),
        contentAlignment = if (style == PageStyle.TEXT) Alignment.CenterStart else Alignment.Center,
    ) {
        if (style == PageStyle.TEXT) {
            Text(
                label,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                style = MaterialTheme.typography.headlineSmall.copy(shadow = LabelShadow),
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            val iconSize = min(52.dp, cellH * 0.6f)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (entry != null) {
                    Image(entry.icon, contentDescription = label, modifier = Modifier.size(iconSize))
                } else {
                    Box(Modifier.size(iconSize).clip(CircleShape).background(p.surfaceSolid))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    color = p.text,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = shadowed,
                )
            }
        }

        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Edit home screen") }, onClick = { menu = false; onEnterEdit() })
            DropdownMenuItem(
                text = { Text("App info") },
                onClick = { menu = false; act.apps.appInfo(item.pkg, item.cls, item.userSerial) },
            )
            DropdownMenuItem(text = { Text("Remove from page") }, onClick = { menu = false; onRemove() })
        }
    }
}

@Composable
private fun WidgetItem(act: MainActivity, item: GridItem, wDp: Dp, hDp: Dp) {
    val p = LocalPalette.current
    val view = remember(item.widgetId) { act.widgets.viewFor(item.widgetId) }
    if (view == null) {
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(p.surface),
            contentAlignment = Alignment.Center,
        ) {
            Text("Widget unavailable", color = p.textDim)
        }
        return
    }
    AndroidView(
        factory = {
            act.widgets.detach(view)
            view
        },
        modifier = Modifier.fillMaxSize(),
        update = { v -> act.widgets.updateSize(v, item.widgetId, wDp.value.toInt(), hDp.value.toInt()) },
    )
}
