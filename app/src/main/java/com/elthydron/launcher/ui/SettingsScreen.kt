package com.elthydron.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.BuildConfigInfo
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.HomePage
import com.elthydron.launcher.data.IconPacks
import com.elthydron.launcher.data.PageStyle
import com.elthydron.launcher.data.ThemeId
import com.elthydron.launcher.ui.theme.LocalPalette

@Composable
fun SettingsScreen(act: MainActivity, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val s = act.store.state
    var renaming by remember { mutableStateOf<HomePage?>(null) }
    var deleting by remember { mutableStateOf<HomePage?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bgTop)
            .blockTouches()
            .systemBarsPadding()
    ) {
        OverlayHeader("Settings", onDismiss)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (!act.isDefaultHome) {
                Button(onClick = { act.requestDefaultHome() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Make Elthydron my home screen")
                }
                Spacer(Modifier.height(16.dp))
            }

            SectionTitle("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChoice(
                    name = "Faedhros",
                    subtitle = "magic · violet & gold",
                    selected = s.theme == ThemeId.FAEDHROS,
                    modifier = Modifier.weight(1f),
                ) { act.store.setTheme(ThemeId.FAEDHROS) }
                ThemeChoice(
                    name = "Varxarion",
                    subtitle = "steam · brass & circuitry",
                    selected = s.theme == ThemeId.VARXARION,
                    modifier = Modifier.weight(1f),
                ) { act.store.setTheme(ThemeId.VARXARION) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use my phone's wallpaper", color = p.text, modifier = Modifier.weight(1f))
                Switch(checked = s.useWallpaper, onCheckedChange = { act.store.setUseWallpaper(it) })
            }

            SectionTitle("Icons")
            val packs = remember { IconPacks.installed(act) }
            IconPackRow("Original icons", selected = s.iconPack.isEmpty()) { act.setIconPack("") }
            for (pack in packs) {
                IconPackRow(pack.label, selected = s.iconPack == pack.pkg) { act.setIconPack(pack.pkg) }
            }
            if (packs.isEmpty()) {
                Text("No icon packs found on this phone.", color = p.textDim, fontSize = 12.sp)
            }

            SectionTitle("Grid")
            Stepper("Columns", s.columns, 3..7) {
                if (!act.store.setGrid(it, s.rows)) act.toast("Some items wouldn't fit. Move them first.")
            }
            Stepper("Rows", s.rows, 4..12) {
                if (!act.store.setGrid(s.columns, it)) act.toast("Some items wouldn't fit. Move them first.")
            }

            SectionTitle("Pages")
            Text(
                "★ marks the page Home takes you to. Tap a name to rename it.",
                color = p.textDim,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(6.dp))
            s.pages.forEachIndexed { i, page ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.surface)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallButton(if (i == s.homeIndex) "★" else "☆") { act.store.setHome(page.id) }
                    Column(Modifier.weight(1f).clickable { renaming = page }.padding(horizontal = 6.dp)) {
                        Text(page.title, color = p.text)
                        Text(
                            if (page.style == PageStyle.TEXT) "Minimal · names only" else "Icons",
                            color = p.textDim,
                            fontSize = 12.sp,
                        )
                    }
                    SmallButton("⇄") {
                        act.store.setPageStyle(
                            page.id,
                            if (page.style == PageStyle.TEXT) PageStyle.ICONS else PageStyle.TEXT,
                        )
                    }
                    SmallButton("↑", enabled = i > 0) { act.store.movePage(page.id, -1) }
                    SmallButton("↓", enabled = i < s.pages.lastIndex) { act.store.movePage(page.id, 1) }
                    SmallButton("✕", enabled = s.pages.size > 1) { deleting = page }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { act.store.addPage(PageStyle.ICONS) }) { Text("+ Icon page") }
                OutlinedButton(onClick = { act.store.addPage(PageStyle.TEXT) }) { Text("+ Minimal page") }
            }

            Spacer(Modifier.height(28.dp))
            Text("Elthydron Launcher · ${BuildConfigInfo.version(act)}", color = p.textDim, fontSize = 12.sp)
            Spacer(Modifier.height(24.dp))
        }
    }

    val toRename = renaming
    if (toRename != null) {
        var text by remember(toRename.id) { mutableStateOf(toRename.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename page") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    act.store.renamePage(toRename.id, text.trim().ifBlank { toRename.title })
                    renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    val toDelete = deleting
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${toDelete.title}\"?") },
            text = { Text("Everything on this page goes with it. Your apps stay installed.") },
            confirmButton = {
                TextButton(onClick = {
                    act.deletePage(toDelete.id)
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun IconPackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (selected) "◉" else "○", color = if (selected) p.accent else p.textDim, fontSize = 18.sp)
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) p.accent else p.text)
    }
}

@Composable
private fun SectionTitle(text: String) {
    val p = LocalPalette.current
    Text(
        text,
        color = p.accent,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun ThemeChoice(
    name: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(p.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.textDim.copy(alpha = 0.3f), shape)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(name, color = if (selected) p.accent else p.text, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, color = p.textDim, fontSize = 12.sp)
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, modifier = Modifier.weight(1f))
        SmallButton("−", enabled = value > range.first) { onChange(value - 1) }
        Text("$value", color = p.text, modifier = Modifier.width(32.dp), fontSize = 16.sp)
        SmallButton("+", enabled = value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun SmallButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(text, fontSize = 18.sp, color = if (enabled) LocalPalette.current.text else Color.Gray)
    }
}
