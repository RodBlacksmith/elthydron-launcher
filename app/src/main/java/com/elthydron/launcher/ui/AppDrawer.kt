package com.elthydron.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.ui.theme.LocalPalette

/**
 * All apps, alphabetical, with search.
 * In pick mode (from "+ App" in edit mode) tapping an app places it on the page instead of opening it.
 */
@Composable
fun AppDrawer(
    act: MainActivity,
    pickMode: Boolean,
    onPick: (AppEntry) -> Unit,
    onAddToHome: (AppEntry) -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val all = act.apps.apps
    val filtered = remember(all, query) {
        val q = query.trim()
        if (q.isEmpty()) all else all.filter { it.label.contains(q, ignoreCase = true) }
    }

    fun open(app: AppEntry) {
        if (pickMode) {
            onPick(app)
        } else {
            act.apps.launch(app)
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
        OverlayHeader(if (pickMode) "Choose an app for this page" else "The Archive", onClose)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { open(it) } }),
        )
        if (all.isEmpty()) {
            Text("Gathering your apps…", color = p.textDim, modifier = Modifier.padding(16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(act.store.state.columns.coerceIn(4, 5)),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(8.dp),
        ) {
            items(filtered, key = { it.key }) { app ->
                DrawerApp(act, app, pickMode, onOpen = { open(app) }, onAddToHome = { onAddToHome(app) })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerApp(
    act: MainActivity,
    app: AppEntry,
    pickMode: Boolean,
    onOpen: () -> Unit,
    onAddToHome: () -> Unit,
) {
    val p = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onOpen, onLongClick = { if (!pickMode) menu = true })
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(app.icon, contentDescription = app.label, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                app.label,
                color = p.text,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Add to this page") }, onClick = { menu = false; onAddToHome() })
            DropdownMenuItem(
                text = { Text("App info") },
                onClick = { menu = false; act.apps.appInfo(app.pkg, app.cls, app.userSerial) },
            )
            DropdownMenuItem(
                text = { Text("Uninstall") },
                onClick = { menu = false; act.apps.uninstall(app.pkg) },
            )
        }
    }
}
