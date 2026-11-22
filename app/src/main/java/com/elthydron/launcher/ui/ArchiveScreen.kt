package com.elthydron.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.data.AppRepository
import com.elthydron.launcher.data.FolderId
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/** Every app, by name, A to Z. In pick mode, tapping an app chooses it instead of opening it. */
@Composable
fun ArchiveScreen(
    act: MainActivity,
    pick: PickTarget?,
    onPicked: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onSettings: () -> Unit,
) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val all = act.apps.apps
    val filtered = remember(all, query) {
        val q = AppRepository.sortKey(query.trim())
        if (q.isEmpty()) all else all.filter { AppRepository.sortKey(it.label).contains(q) }
    }
    val groups: List<Pair<String, List<AppEntry>>> = remember(filtered) {
        filtered.groupBy { letterOf(it.label) }.toList()
    }
    val headerIndex: Map<String, Int> = remember(groups) {
        val out = HashMap<String, Int>()
        var i = 0
        for ((letter, list) in groups) {
            out[letter] = i
            i += 1 + list.size
        }
        out
    }
    val listState = rememberLazyListState()

    fun choose(app: AppEntry) {
        if (pick != null) {
            onPicked(app)
        } else {
            act.launch(app)
            onClose()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bgTop.copy(alpha = 0.97f))
            .blockTouches()
            .systemBarsPadding()
            .imePadding()
    ) {
        OverlayHeader(
            title = when (pick) {
                null -> "The Archive"
                is PickTarget.Path -> "Choose a path"
                is PickTarget.Folder -> "Add to ${pick.id.title}"
            },
            onClose = onClose,
            extra = {
                if (pick == null) {
                    TextButton(onClick = onSettings) { Text("⚙", fontSize = 20.sp, color = p.textDim, fontFamily = FontFamily.Default) }
                }
            },
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search the Archive", fontFamily = FontFamily.Default) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { choose(it) } }),
        )
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 24.dp, end = 8.dp, bottom = 32.dp),
            ) {
                if (!act.apps.loaded) item { DimText("Gathering your apps…", Modifier.padding(vertical = 12.dp)) }
                for ((letter, list) in groups) {
                    item(key = "h_$letter") {
                        Text(
                            letter,
                            color = p.accent2,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Default,
                            modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
                        )
                    }
                    items(list, key = { it.key }) { app -> ArchiveRow(act, app, pick != null) { choose(app) } }
                }
            }
            if (query.isBlank() && groups.size > 1) {
                LetterRail(groups.map { it.first }) { letter ->
                    scope.launch { listState.scrollToItem(headerIndex[letter] ?: 0) }
                }
            }
        }
    }
}

private fun letterOf(label: String): String {
    val c = AppRepository.sortKey(label).firstOrNull() ?: return "#"
    return if (c.isLetter()) c.uppercaseChar().toString() else "#"
}

@Composable
private fun LetterRail(letters: List<String>, onLetter: (String) -> Unit) {
    val p = LocalPalette.current
    fun at(y: Float, height: Int): String {
        val i = (y / height * letters.size).toInt().coerceIn(0, letters.size - 1)
        return letters[i]
    }
    Column(
        Modifier
            .width(28.dp)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .pointerInput(letters) { detectTapGestures { offset -> onLetter(at(offset.y, size.height)) } }
            .pointerInput(letters) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    onLetter(at(change.position.y, size.height))
                }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (l in letters) {
            Text(l, color = p.textDim, fontSize = 11.sp, fontFamily = FontFamily.Default, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchiveRow(act: MainActivity, app: AppEntry, picking: Boolean, onChoose: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val vault = act.vault
    var menu by remember { mutableStateOf(false) }
    Box {
        Text(
            app.label,
            color = p.text,
            fontSize = 22.sp,
            fontFamily = fonts.lore,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onChoose, onLongClick = { if (!picking) menu = true })
                .padding(vertical = 7.dp),
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val isPath = app.key in vault.state.paths
            DropdownMenuItem(
                text = { Text(if (isPath) "Remove from the Hearth" else "Make it a Hearth path") },
                onClick = {
                    menu = false
                    if (isPath) vault.removePath(app.key) else vault.addPath(app.key)
                },
            )
            for (id in FolderId.values()) {
                val inside = vault.folderApps(id, listOf(app)).isNotEmpty()
                DropdownMenuItem(
                    text = { Text(if (inside) "Take out of ${id.title}" else "Put in ${id.title}") },
                    onClick = {
                        menu = false
                        if (inside) vault.removeFromFolder(id, app.key) else vault.addToFolder(id, app.key)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Change icon") },
                onClick = {
                    menu = false
                    act.changeIcon(app)
                },
            )
            if (vault.state.customIcons.containsKey(app.key)) {
                DropdownMenuItem(
                    text = { Text("Back to the original icon") },
                    onClick = {
                        menu = false
                        act.resetIcon(app)
                    },
                )
            }
            if (!app.isShortcut) {
                DropdownMenuItem(
                    text = { Text("App info") },
                    onClick = {
                        menu = false
                        act.apps.appInfo(app)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(if (app.isShortcut) "Remove shortcut" else "Uninstall") },
                onClick = {
                    menu = false
                    act.apps.remove(app)
                },
            )
        }
    }
}
