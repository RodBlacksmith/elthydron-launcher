package com.elthydron.keys

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The emoji, by kind. Only ones Android 12 can draw (Emoji 13.0 and older), so none shows as a box.
 * The last kind is the old text faces, for the Nokia days.
 */
object EmojiSets {
    data class Kind(val icon: String, val items: List<String>)

    private fun of(s: String) = s.trim().split(Regex("\\s+"))

    val KINDS = listOf(
        Kind("😀", of("""
            😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😙 🥲 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔
            🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 🤯 🤠 🥳 🥸 😎
            🤓 🧐 😕 😟 🙁 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬
            😈 👿 💀 ☠️ 💩 🤡 👹 👺 👻 👽 👾 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾
        """)),
        Kind("👍", of("""
            👍 👎 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 🖕 ✋ 🤚 🖐️ 🖖 👋 👏 🙌 👐 🤲 🤝 🙏 ✊ 👊 🤛
            🤜 ✍️ 💅 🤳 💪 🦾 🧠 👀 👁️ 👅 👄 💋 🙋 🙇 🤦 🤷 💁 🙆 🙅 🧙 🧝 🧛 🧟 🧞 🧜 🧚 👶 👦 👧 🧑
            👨 👩 🧓 👴 👵 💏 💑 👪
        """)),
        Kind("❤️", of("""
            ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ✨ ⭐ 🌟 💫 🔥 💥 💯 💢 💤 💦 💨
            🎉 🎊 ✅ ❌ ❗ ❓ ‼️ ⁉️ ⚠️ 🔔 🎵 🎶 ♻️ ⚔️ 🛡️ 🏹 🗡️ 🔮 🧿 📿 ⚡ ☀️ 🌙 🌛 🌈 ☁️ ⛅ 🌧️ ⛈️ ❄️
            ☃️ 🌊
        """)),
        Kind("🐾", of("""
            🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄
            🐝 🐛 🦋 🐌 🐞 🐜 🕷️ 🦂 🐢 🐍 🦎 🦖 🦕 🐙 🦑 🦀 🐡 🐠 🐟 🐬 🐳 🐋 🦈 🐊 🐅 🐆 🦓 🐘 🦒 🐪
            🦘 🐂 🐄 🐎 🐖 🐑 🐐 🦌 🐕 🐈 🐓 🦚 🦜 🦢 🕊️ 🐇 🦝 🦦 🦥 🐿️ 🦔 🐉 🐲 🌵 🎄 🌲 🌳 🌴 🌱 🌿
            ☘️ 🍀 🍁 🍂 🍃 🍄 🌷 🌹 🥀 🌺 🌸 🌼 🌻
        """)),
        Kind("🍕", of("""
            🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥒 🌶️ 🌽 🥕 🧄 🧅 🥔 🥐 🍞 🥖 🧀
            🥚 🍳 🥞 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍙 🍚 🍥 🍢 🍡 🍧 🍨
            🍦 🥧 🧁 🍰 🎂 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🌰 🥜 🍯 🥛 ☕ 🍵 🧃 🥤 🍺 🍻 🥂 🍷 🥃 🍸 🍹 🍾 🧊
        """)),
        Kind("⚽", of("""
            ⚽ 🏀 🏈 ⚾ 🎾 🏐 🎱 🏓 🏸 🥊 🥋 ⛳ 🎣 🎿 🏆 🥇 🥈 🥉 🏅 🎮 🕹️ 🎲 ♟️ 🎯 🎳 🎭 🎨 🎬 🎤 🎧
            🎸 🎹 🥁 🎺 🎻 📚 📖 ✏️ ✒️ 📝 📜 🗺️ 🧭 ⏰ ⌛ 📱 💻 ⌨️ 🖥️ 💡 🔦 🕯️ 💰 💳 💎 ⚙️ 🔧 🔨 🛠️ ⛏️
            🧲 🧪 🧬 🔭 🔬 💊 💉 🩹 🛏️ 🛋️ 🚪 🧸 🎁 🎈 🎀 🪄 📷 📺 📻 ☎️ 📞 ✉️ 📦 📅 📌 📎 🔑 🗝️ 🔒 🔓
        """)),
        Kind("✈️", of("""
            🚗 🚕 🚙 🚌 🏎️ 🚓 🚑 🚒 🚚 🚜 🏍️ 🚲 🛴 🚂 🚆 🚇 ✈️ 🛫 🛬 🚀 🛸 🚁 ⛵ 🚤 🛳️ ⚓ 🗿 🗽 🏰 🏯
            🏟️ 🎡 🎢 ⛲ 🏖️ 🏝️ 🏜️ 🌋 ⛰️ 🏔️ 🏕️ ⛺ 🏠 🏡 🏢 🏥 🏦 🏨 🏫 ⛪ 🌍 🌎 🌏 🌅 🌄 🌠 🎆 🌃 🌉 🌌
            🇵🇹 🇬🇧 🇺🇸 🇪🇸 🇫🇷 🇩🇪 🇮🇹 🇪🇺 🏁 🚩 🏳️ 🏴 🏳️‍🌈 🏴‍☠️
        """)),
        Kind(":-)", listOf(
            ":)", ":(", ";)", ":D", ":P", "xD", "XD", "xP", ":O", ":/", ":*", ":')", "<3", "</3", "^^",
            "^_^", "-_-", "o_O", "T_T", "B)", ">:(", "lol", "¯\\_(ツ)_/¯", "(╯°□°)╯︵ ┻━┻", "( ͡° ͜ʖ ͡°)",
        )),
    )
}

/** In place of the keypad: the emoji by kind, with your recent ones first. */
@Composable
fun EmojiPanel(service: KeysService, p: KeysPalette, k: Float, height: androidx.compose.ui.unit.Dp, onClose: () -> Unit, modifier: Modifier) {
    val recent by service.recentEmoji
    var kind by remember { mutableIntStateOf(if (recent.isEmpty()) 1 else 0) }
    val tabs = listOf("🕘") + EmojiSets.KINDS.map { it.icon }
    val items = if (kind == 0) recent else EmojiSets.KINDS[kind - 1].items
    val textFaces = kind == EmojiSets.KINDS.size
    val grid = rememberLazyGridState()
    LaunchedEffect(kind) { grid.scrollToItem(0) }

    Column(modifier.height(height), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(Modifier.fillMaxWidth().height((34 * k).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(tabs) { i, icon ->
                Box(
                    Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (i == kind) p.accent.copy(alpha = 0.22f) else Color.Transparent)
                        .border(1.dp, if (i == kind) p.accent.copy(alpha = 0.7f) else p.keyEdge.copy(alpha = 0.2f), RoundedCornerShape(9.dp))
                        .pointerInput(i) { detectTapGestures(onTap = { kind = i }) }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(icon, fontSize = (17 * k).sp, color = p.text, fontWeight = FontWeight.Bold)
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (items.isEmpty()) {
                Text(
                    "Your recent emoji will gather here.",
                    color = p.textDim,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyVerticalGrid(
                    columns = if (textFaces) GridCells.Adaptive((64 * k).dp) else GridCells.Adaptive((42 * k).dp),
                    state = grid,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(items) { e ->
                        Box(
                            Modifier
                                .height((44 * k).dp)
                                .clip(RoundedCornerShape(8.dp))
                                .pointerInput(e) {
                                    detectTapGestures(onTap = {
                                        service.buzz(KeysService.Buzz.SMALL)
                                        service.emoji(e)
                                    })
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                e,
                                fontSize = if (textFaces) (14 * k).sp else (26 * k).sp,
                                color = p.text,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height((42 * k).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PanelKey("123 abc", p, k, Modifier.weight(1.3f), strong = true) { onClose() }
            PanelKey("␣", p, k, Modifier.weight(2f)) {
                service.buzz(KeysService.Buzz.SPACE)
                service.act { insert(" ") }
            }
            PanelKey("⌫", p, k, Modifier.weight(1f)) {
                service.buzz(KeysService.Buzz.KEY)
                service.act { backspace() }
            }
        }
    }
}

@Composable
private fun PanelKey(label: String, p: KeysPalette, k: Float, modifier: Modifier, strong: Boolean = false, onTap: () -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(if (strong) p.accent2.copy(alpha = 0.2f) else p.key)
            .border(1.dp, if (strong) p.accent2.copy(alpha = 0.6f) else p.keyEdge, RoundedCornerShape(12.dp))
            .pointerInput(label) { detectTapGestures(onTap = { onTap() }) },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (strong) p.accent2 else p.accent, fontSize = (16 * k).sp, fontWeight = FontWeight.Bold)
    }
}
