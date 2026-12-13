# Elthydron Launcher

A personal Android home screen set in Elthydron. Nothing to arrange: every screen has its job.

## The screens (swipe left and right)
- **Hero** — level and XP, your last rest (Make camp and Break camp by hand, or the Dreamvow when you passed out: it finds the stretch the phone went untouched, using Usage access, and asks if that was your rest. All rests go into the Moonwake Logs, three months back. Rules: under 30 minutes is ignored; from 30 minutes a new day begins and your step count starts again; 5 hours earns 10 XP; the full 8 earns 15 XP and the Blessing), and the Grand Tour of Faedhros, walked with your real steps: 13 stages from Kur-Taulë through Dalvenor, Grentarûn, Khalgrym, Moram and Mîrrhasa, and home again. At sea your steps go 60% further.
- **Hearth** (home) — your picture or GIF with the clock placed where it covers no faces, Vyr's briefing, and your paths (apps by name). Long-press for settings.
- **Vyr** — today's events, quests (with XP), reminders, and ravens: the emails that matter from Gmail and Proton, sorted by your rules. Tell Vyr things in the box at the bottom. Notes go to Google Keep.
- **The Observatory** — real widgets from the apps themselves (Clock, Sleep as Android, weather, Gmail), stacked full width. **Arrange** changes height and order.
- **The Halls** — five doors, and **Bardic Inspiration** (Spotify) at the bottom:
  - **Technomancy**: a holo window with Tapo and Smart Life.
  - **The Weave**: Elthydron's development tools, unwinding in a spiral.
  - **The Multitude**: every game on the phone, gathering from the edges.
  - **Across Polnen**: Facebook, Instagram, TikTok, Messenger and WhatsApp, as holograms on a net.
  - **Sending Stone**: parties of companions (the Home Party is there from the start). Each companion is a stone: touch it and the phone calls them. **+ Add Party** makes a new party; the empty stone in a party adds a contact. Hold a stone to rename it, change its picture, move it or take it out.
- **The Archive** (swipe up on the Hearth) — every app by name, A to Z, with search.

## Themes
- **Faedhros**: violet and gold, in Drakkinborn.
- **Varxarion**: brass and circuitry, in Oxanium (SIL Open Font Licence, see `assets/fonts/oxanium-OFL.txt`).

## Installing on the phone
1. Open the repository's **Releases** page on the phone and download the newest `.apk`.
2. Open it and allow installs from your browser (one time). On the Black Shark, let JOYUI's security scan finish, then tap **Install**.
3. Open Elthydron and make it your home screen.
4. On Vyr's page, go through **Waking Vyr**: calendar, mail notifications, steps, battery and Autostart.

Every new build installs over the old one and keeps everything.

## Web shortcuts
Chrome's **Add to Home screen** now lands in the Archive. Shortcuts named like Elthydron, Azgaar or Armoria join The Weave on their own.


## Elthydron Keys

A one-handed T9 keyboard, as on the old Nokias, in the `keys` module. It's a separate app
(`elthydron-keys-N.apk` on each release page) so it works in every app, whatever the launcher.

- 2–9 type a word with one press per letter; `*` shows the next word for the same keys; `0` is a space;
  `1` gives . , ? ! between words and ' or - inside one (don't, diz-me); `#` switches Portuguese ⇄ English.
- Two quick rows: `. , ! ? : ' - @` and ↵.
- Hold a key for its number; hold ⌫ to clear the word before. "Spell it" teaches it a new word by multi-tap.
- It remembers the word you last chose for the same keys. Nothing is learnt in password boxes or incognito.
- Narrowed to your thumb's side (swap with ⇆), Faedhros or Varxarion look, a buzz on every key (harder on 5).

Word lists: [FrequencyWords](https://github.com/hermitdave/FrequencyWords) by Hermit Dave
(OpenSubtitles 2018), CC BY-SA 4.0, cleaned with `tools/make_dicts.py`.
