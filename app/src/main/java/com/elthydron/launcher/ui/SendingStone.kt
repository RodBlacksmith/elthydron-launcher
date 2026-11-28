package com.elthydron.launcher.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.Party
import com.elthydron.launcher.data.Stone
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** What the naming dialog is naming. */
private sealed class Naming {
    object NewParty : Naming()
    data class RenameParty(val id: Long, val current: String) : Naming()
    data class RenameStone(val id: Long, val current: String) : Naming()
}

/**
 * The Sending Stone: your parties of companions, each one a stone.
 * Touch a stone and its twin answers: the phone calls them straight away.
 */
@Composable
fun SendingStoneOverlay(act: MainActivity, onClose: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val parties = act.vault.state.parties
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val pulse by rememberInfiniteTransition(label = "stones").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    var naming by remember { mutableStateOf<Naming?>(null) }
    var dissolving by remember { mutableStateOf<Party?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f * min(1f, appear.value * 2f)))
            .pointerInput(Unit) { detectTapGestures { onClose() } }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(28.dp))
            Text(
                "Sending Stone",
                color = p.accent,
                fontFamily = fonts.lore,
                fontSize = 34.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).alpha(appear.value),
            )
            DimText(
                "Touch a stone and its twin answers.",
                Modifier.align(Alignment.CenterHorizontally).alpha(appear.value),
            )
            Spacer(Modifier.height(14.dp))

            parties.forEachIndexed { i, party ->
                key(party.id) {
                    // Each party rises a moment after the one above it.
                    val local = ((appear.value * 1.4f) - i * 0.12f).coerceIn(0f, 1f)
                    PartyCairn(
                        act = act,
                        party = party,
                        others = parties.filter { it.id != party.id },
                        pulse = pulse,
                        onRenameParty = { naming = Naming.RenameParty(party.id, party.name) },
                        onDissolve = { dissolving = party },
                        onRenameStone = { s -> naming = Naming.RenameStone(s.id, s.name) },
                        modifier = Modifier.graphicsLayer {
                            alpha = local
                            translationY = (1f - local) * 40.dp.toPx()
                        },
                    )
                }
            }

            if (parties.isEmpty()) {
                DimText("No parties yet.", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 20.dp))
            }

            Text(
                "+ Add Party",
                color = p.accent,
                fontFamily = fonts.lore,
                fontSize = 18.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp)
                    .alpha(appear.value)
                    .clickable { naming = Naming.NewParty }
                    .padding(10.dp),
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    naming?.let { n ->
        NameDialog(
            title = when (n) {
                Naming.NewParty -> "A new party"
                is Naming.RenameParty -> "Rename the party"
                is Naming.RenameStone -> "Rename the stone"
            },
            start = when (n) {
                Naming.NewParty -> ""
                is Naming.RenameParty -> n.current
                is Naming.RenameStone -> n.current
            },
            confirm = if (n == Naming.NewParty) "Gather" else "Keep",
            onDone = { name ->
                when (n) {
                    Naming.NewParty -> act.vault.addParty(name)
                    is Naming.RenameParty -> act.vault.renameParty(n.id, name)
                    is Naming.RenameStone -> act.vault.updateStone(n.id) { it.copy(name = name.trim()) }
                }
                naming = null
            },
            onDismiss = { naming = null },
        )
    }

    dissolving?.let { party ->
        AlertDialog(
            onDismissRequest = { dissolving = null },
            title = { Text("Dissolve ${party.name}?") },
            text = {
                Text(
                    if (party.stones.isEmpty()) "The party is empty." else "Its ${party.stones.size} stones go with it. Your contacts stay as they are.",
                    fontFamily = FontFamily.Default,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    act.dissolveParty(party)
                    dissolving = null
                }) { Text("Dissolve", color = p.accent) }
            },
            dismissButton = {
                TextButton(onClick = { dissolving = null }) { Text("Keep it", color = p.textDim) }
            },
        )
    }
}

/** One party: its name, its stones, and a place for one more. */
@Composable
private fun PartyCairn(
    act: MainActivity,
    party: Party,
    others: List<Party>,
    pulse: Float,
    onRenameParty: () -> Unit,
    onDissolve: () -> Unit,
    onRenameStone: (Stone) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    var menu by remember { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .glass()
            .blockTouches()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable { act.vault.toggleParty(party.id) }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (party.folded) "▸" else "▾",
                    color = p.accent2,
                    fontFamily = FontFamily.Default,
                    fontSize = 14.sp,
                )
                Text(
                    party.name,
                    color = p.accent2,
                    fontFamily = fonts.lore,
                    fontSize = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                )
                DimText(
                    if (party.stones.size == 1) "  1 stone" else "  ${party.stones.size} stones",
                )
            }
            Box {
                Text(
                    "⋯",
                    color = p.textDim,
                    fontFamily = FontFamily.Default,
                    fontSize = 20.sp,
                    modifier = Modifier.clickable { menu = true }.padding(horizontal = 10.dp, vertical = 2.dp),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Add a companion") }, onClick = {
                        menu = false
                        act.addCompanion(party.id)
                    })
                    DropdownMenuItem(text = { Text("Rename the party") }, onClick = {
                        menu = false
                        onRenameParty()
                    })
                    DropdownMenuItem(text = { Text("Dissolve the party") }, onClick = {
                        menu = false
                        onDissolve()
                    })
                }
            }
        }

        if (!party.folded) {
            Spacer(Modifier.height(6.dp))
            // Stones three to a row, with the empty one for adding at the end.
            val cells: List<Stone?> = party.stones + listOf(null)
            for (row in cells.chunked(3)) {
                Row(Modifier.fillMaxWidth()) {
                    for (stone in row) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            if (stone == null) {
                                AddStone(onClick = { act.addCompanion(party.id) })
                            } else {
                                key(stone.id) {
                                    StoneButton(
                                        stone = stone,
                                        party = party,
                                        others = others,
                                        pulse = pulse,
                                        act = act,
                                        onRename = { onRenameStone(stone) },
                                    )
                                }
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (party.stones.isEmpty()) {
                DimText("No companions yet. Add one from your contacts.", Modifier.padding(start = 4.dp, bottom = 4.dp))
            }
        }
    }
}

/** A companion's stone. Touch: call. Hold: rename, picture, move, take out. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StoneButton(
    stone: Stone,
    party: Party,
    others: List<Party>,
    pulse: Float,
    act: MainActivity,
    onRename: () -> Unit,
) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    var menu by remember { mutableStateOf(false) }
    val picture = remember(stone.photo) {
        if (stone.photo.isEmpty()) {
            null
        } else {
            try {
                BitmapFactory.decodeFile(stone.photo)?.asImageBitmap()
            } catch (e: Throwable) {
                null
            }
        }
    }
    Box {
        Column(
            Modifier
                .width88()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .combinedClickable(onClick = { act.call(stone) }, onLongClick = { menu = true })
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) { drawStone(stone.id, p.accent, p.surfaceSolid, pulse, p.gears, dashed = false) }
                if (picture != null) {
                    Image(
                        picture,
                        contentDescription = stone.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .border(1.dp, p.accent.copy(alpha = 0.55f + 0.45f * pulse), CircleShape),
                    )
                } else {
                    Text(
                        stone.name.trim().firstOrNull()?.uppercase() ?: "?",
                        color = p.accent,
                        fontFamily = fonts.lore,
                        fontSize = 28.sp,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                stone.name,
                color = p.text,
                fontFamily = fonts.lore,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Rename") }, onClick = {
                menu = false
                onRename()
            })
            DropdownMenuItem(text = { Text("Change picture") }, onClick = {
                menu = false
                act.changeStonePicture(stone)
            })
            for (other in others) {
                DropdownMenuItem(text = { Text("Move to ${other.name}") }, onClick = {
                    menu = false
                    act.vault.moveStone(stone.id, other.id)
                })
            }
            DropdownMenuItem(text = { Text("Take out of ${party.name}") }, onClick = {
                menu = false
                act.removeStone(stone)
            })
        }
    }
}

/** The empty stone at the end of a party: touch it to choose a contact. */
@Composable
private fun AddStone(onClick: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    Column(
        Modifier
            .width88()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawStone(0L, p.textDim, Color.Transparent, 0f, p.gears, dashed = true) }
            Text("+", color = p.textDim, fontFamily = FontFamily.Default, fontSize = 26.sp)
        }
        Spacer(Modifier.height(2.dp))
        Text("Add companion", color = p.textDim, fontFamily = FontFamily.Default, fontSize = 11.sp, maxLines = 1)
    }
}

private fun Modifier.width88(): Modifier = this.then(Modifier.size(width = 88.dp, height = 104.dp))

@Composable
private fun NameDialog(
    title: String,
    start: String,
    confirm: String,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Name", fontFamily = FontFamily.Default) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onDone(text) }) { Text(confirm, color = p.accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = p.textDim) }
        },
    )
}

/**
 * A stone: a river pebble in Faedhros, a riveted brass plate in Varxarion.
 * The shape is uneven, but always the same for the same companion.
 */
private fun DrawScope.drawStone(seed: Long, edge: Color, fill: Color, pulse: Float, plate: Boolean, dashed: Boolean) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = min(size.width, size.height) * 0.42f
    if (!dashed) {
        // Its resonance: a slow glow, as if the twin were near.
        drawCircle(
            Brush.radialGradient(
                listOf(edge.copy(alpha = 0.30f * pulse), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.25f,
            ),
            radius = r * 1.25f,
            center = Offset(cx, cy),
        )
    }
    val path = if (plate) platePath(cx, cy, r) else pebblePath(seed, cx, cy, r)
    if (!dashed) {
        drawPath(
            path,
            Brush.radialGradient(
                listOf(fill.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.85f)),
                center = Offset(cx - r * 0.3f, cy - r * 0.35f),
                radius = r * 1.6f,
            ),
        )
    }
    val stroke = if (dashed) {
        Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
    } else {
        Stroke(width = 1.6.dp.toPx())
    }
    drawPath(path, edge.copy(alpha = if (dashed) 0.7f else 0.55f + 0.45f * pulse), style = stroke)
    if (plate && !dashed) {
        // Rivets.
        for (i in 0 until 4) {
            val a = (PI / 4 + PI / 2 * i).toFloat()
            drawCircle(edge.copy(alpha = 0.8f), 1.6.dp.toPx(), Offset(cx + r * 0.78f * cos(a), cy + r * 0.78f * sin(a)))
        }
    }
}

/** A smooth, slightly lopsided pebble. */
private fun pebblePath(seed: Long, cx: Float, cy: Float, r: Float): Path {
    val rnd = java.util.Random(seed xor 0x5EADL)
    val n = 9
    val pts = List(n) { i ->
        val a = (2 * PI * i / n).toFloat()
        val k = 0.88f + rnd.nextFloat() * 0.16f
        // A little wider than tall, like a stone lying flat.
        Offset(cx + r * 1.06f * k * cos(a), cy + r * 0.94f * k * sin(a))
    }
    val path = Path()
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
    val start = mid(pts[n - 1], pts[0])
    path.moveTo(start.x, start.y)
    for (i in 0 until n) {
        val c = pts[i]
        val m = mid(pts[i], pts[(i + 1) % n])
        path.quadraticBezierTo(c.x, c.y, m.x, m.y)
    }
    path.close()
    return path
}

/** An octagonal brass plate. */
private fun platePath(cx: Float, cy: Float, r: Float): Path {
    val path = Path()
    for (i in 0..8) {
        val a = (PI / 8 + PI / 4 * i).toFloat()
        val x = cx + r * cos(a)
        val y = cy + r * sin(a)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** The Halls door: two stones, and the words passing between them. */
fun DrawScope.sendingSigil(c: Color) {
    val w = size.width
    val h = size.height
    val r = min(w, h) * 0.17f
    val left = Offset(w * 0.22f, h * 0.58f)
    val right = Offset(w * 0.78f, h * 0.42f)
    for (centre in listOf(left, right)) {
        drawPath(pebblePath(if (centre == left) 3L else 7L, centre.x, centre.y, r), c.copy(alpha = 0.22f))
        drawPath(pebblePath(if (centre == left) 3L else 7L, centre.x, centre.y, r), c, style = Stroke(width = 1.8.dp.toPx()))
    }
    // Ripples leaving one stone towards its twin.
    val towards = Math.toDegrees(kotlin.math.atan2((right.y - left.y).toDouble(), (right.x - left.x).toDouble())).toFloat()
    for ((i, scale) in listOf(1.5f, 1.95f, 2.4f).withIndex()) {
        val rr = r * scale
        drawArc(
            c.copy(alpha = 0.9f - i * 0.25f),
            startAngle = towards - 28f,
            sweepAngle = 56f,
            useCenter = false,
            topLeft = Offset(left.x - rr, left.y - rr),
            size = androidx.compose.ui.geometry.Size(rr * 2, rr * 2),
            style = Stroke(width = 1.4.dp.toPx()),
        )
    }
}
