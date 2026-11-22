package com.elthydron.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.BuildConfigInfo
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.ClockSpot
import com.elthydron.launcher.data.IconPacks
import com.elthydron.launcher.data.ThemeId
import com.elthydron.launcher.ui.theme.LocalFonts
import com.elthydron.launcher.ui.theme.LocalPalette

@Composable
fun SettingsScreen(act: MainActivity, onClose: () -> Unit, onAddPath: () -> Unit) {
    val p = LocalPalette.current
    val fonts = LocalFonts.current
    val s = act.vault.state
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act.setHearthPicture(uri)
    }
    var name by remember { mutableStateOf(s.heroName) }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bgTop)
            .blockTouches()
            .systemBarsPadding()
            .imePadding()
    ) {
        OverlayHeader("Settings", onClose)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            if (!act.isDefaultHome) {
                Button(onClick = { act.requestDefaultHome() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Make Elthydron my home screen")
                }
            }

            SectionLabel("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChoice("Faedhros", "Drakkinborn · violet and gold", s.theme == ThemeId.FAEDHROS, fonts.drakkinborn, Modifier.weight(1f)) {
                    act.vault.setTheme(ThemeId.FAEDHROS)
                }
                ThemeChoice("Varxarion", "Oxanium · brass and circuitry", s.theme == ThemeId.VARXARION, fonts.tech, Modifier.weight(1f)) {
                    act.vault.setTheme(ThemeId.VARXARION)
                }
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Use my phone's wallpaper", color = p.text, fontFamily = FontFamily.Default, modifier = Modifier.weight(1f))
                Switch(checked = s.useWallpaper, onCheckedChange = { act.vault.setUseWallpaper(it) })
            }

            SectionLabel("The Hearth picture")
            Row {
                TextButton(onClick = { pickPicture.launch("image/*") }) {
                    Text(if (s.hearthPicture.isEmpty()) "Choose a picture or GIF" else "Change picture", color = p.accent)
                }
                if (s.hearthPicture.isNotEmpty()) {
                    TextButton(onClick = { act.removeHearthPicture() }) { Text("Remove", color = p.textDim) }
                }
            }
            if (s.hearthPicture.isNotEmpty()) {
                DimText("Where the clock sits")
                Row(Modifier.padding(vertical = 6.dp)) {
                    Chip("Away from faces", s.clockSpot == ClockSpot.AUTO) { act.vault.setClockSpot(ClockSpot.AUTO) }
                    Chip("Top", s.clockSpot == ClockSpot.TOP) { act.vault.setClockSpot(ClockSpot.TOP) }
                    Chip("Middle", s.clockSpot == ClockSpot.MIDDLE) { act.vault.setClockSpot(ClockSpot.MIDDLE) }
                    Chip("Bottom", s.clockSpot == ClockSpot.BOTTOM) { act.vault.setClockSpot(ClockSpot.BOTTOM) }
                }
                if (s.clockSpot == ClockSpot.AUTO) {
                    val faces = act.hearthScan?.spots?.size
                    DimText(
                        when (faces) {
                            null -> "Looking for faces…"
                            0 -> "No faces found in the picture. If the clock covers anyone, choose a place by hand."
                            1 -> "Found 1 face; the clock stays clear of it."
                            else -> "Found $faces faces; the clock stays clear of them."
                        }
                    )
                }
            }

            SectionLabel("Hearth paths")
            DimText("The apps listed by name on your home screen.")
            for (key in s.paths) {
                val app = act.apps.find(key) ?: continue
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(app.label, color = p.text, fontFamily = fonts.lore, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { act.vault.removePath(key) }) { Text("✕", color = p.textDim, fontFamily = FontFamily.Default) }
                }
            }
            TextButton(onClick = onAddPath) { Text("+ Add a path", color = p.accent) }

            SectionLabel("The hero")
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) act.vault.setHeroName(it.trim())
                },
                singleLine = true,
                label = { Text("Name", fontFamily = FontFamily.Default) },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel("Icons in the Halls")
            val packs = remember { IconPacks.installed(act) }
            PackRow("Original icons", s.iconPack.isEmpty()) { act.setIconPack("") }
            for (pack in packs) PackRow(pack.label, s.iconPack == pack.pkg) { act.setIconPack(pack.pkg) }

            SectionLabel("Waking Vyr")
            WakingVyr(act)

            Spacer(Modifier.height(24.dp))
            DimText("Elthydron Launcher · ${BuildConfigInfo.version(act)}")
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun ThemeChoice(
    name: String,
    subtitle: String,
    selected: Boolean,
    font: FontFamily,
    modifier: Modifier,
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
        Text(name, color = if (selected) p.accent else p.text, fontFamily = font, fontSize = 20.sp)
        Text(subtitle, color = p.textDim, fontSize = 11.sp, fontFamily = FontFamily.Default)
    }
}

@Composable
private fun PackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (selected) "◉" else "○", color = if (selected) p.accent else p.textDim, fontSize = 18.sp, fontFamily = FontFamily.Default)
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) p.accent else p.text, fontFamily = FontFamily.Default)
    }
}
