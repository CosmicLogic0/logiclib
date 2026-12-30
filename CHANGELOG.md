# LogicLib changelog

## 0.11.0
**New**
- Share your settings as text. Copy in the Presets screen (or Ctrl+Shift+C in any settings screen) puts all settings of that mod on the clipboard as a short text that fits in a chat message. Only what you changed is in it, and a friend who pastes it gets exactly your settings.
- Paste settings with the Paste button or Ctrl+Shift+V. You see what they would change before anything happens. Then use them, or save them as a preset of your own. Using them is one step to undo, and nothing is saved until you press Save.
- Copy a preset the same way: pick it, then press Copy.
- Pasting is forgiving. It finds the settings in the middle of a chat message, takes a whole config file or preset file too, and tells you when the settings are for another mod. A value that doesn't fit its setting is left out, and the screen says how many were.
- For mod makers: `keepPrivate()` on a setting keeps it out of copied text and out of anything pasted. Use it for passwords, tokens and paths. `form.copy()` and `SettingsText.read(...)` do the same from your own code.

## 0.10.0
**New**
- Presets. The settings screens of mods that use LogicLib's screen have a Presets button now. Save all settings of a mod under a name, like "Building" or "Mining", and bring them back with two clicks.
- See before you use one: pick a preset and the screen lists every setting it would change, with the value now and the value in the preset. A green mark shows the preset you're using.
- A preset only fills in the settings. Nothing is saved until you press Save, and using one is a single step to undo.
- What you had before your last Save is kept as a preset too, so you can go back even after the screen was closed.
- Rename and delete your presets, or save over an old one. Replacing and deleting ask first.
- Presets are small files in `config/logiclib-presets`, one folder per mod, so they are easy to back up or copy to another computer. One from an older or newer version of a mod still works: settings that don't exist are left out, and the screen says how many.
- For mod makers: `SettingsForm.preset("simple", "hudEnabled", "false", ...)` adds presets that come with your mod. `form.presets()` lists, saves and deletes them, `LogicPresetScreen.open(...)` opens the list from your own screen, `fill(...)` and `changesTo(...)` set many values at once, and `withoutPresets()` leaves the button out.

## 0.9.0
**New**
- Drag a mod's HUD into place. In the settings screens of mods that use LogicLib's screen, a HUD's corner setting has a "..." button now. It hides the settings and lets you drag the HUD with the mouse, right over your game, instead of guessing numbers.
- It snaps to the edges and to the middle of the screen, with a line that shows what it snapped to. Drag with the right button to place it freely.
- The arrow keys move it one pixel at a time (10 with Shift), and the mouse wheel changes its size if the mod has a size setting.
- The nearest corner is picked for you, so the HUD keeps its place when the window gets bigger or smaller, and it can never end up outside the screen. A frame at the bottom shows where the hotbar, hearts and food are.
- Default puts it back where the mod had it, Cancel puts it back where you had it, and all the dragging together is one step to undo.
- For mod makers: this works by itself for settings called like `hudCorner`, `hudOffsetX` and `hudOffsetY` (or `hudX` and `hudY`), `hudScale` and `hudEnabled`. Other names go in `SettingsForm.hud(...)`, `LogicConfigScreen.hud(...)` draws your real HUD while it is dragged, and `LogicHudScreen.open(...)` opens the same thing from your own screen. `HudSpot` does the math for drawing a HUD at its place.

## 0.8.0
**New**
- Edit a config file while the game runs. An open settings screen shows the new values within a second and says which setting was edited. What you already changed on the screen stays.
- Mods can load edits by themselves now, without a restart or a reload command. A mod turns this on with one line, and its settings are used about two seconds after you save the file.
- A typo doesn't cost you your settings anymore in those mods: the last good ones stay in use, the log says which line the typo is in, and the file loads as soon as it's fixed.
- The settings screen tells you when something in the file wasn't valid. Until now that was only in the log.
- For mod makers: `CONFIG.watch()`, or `watch(check)` to check the new values yourself first, `onChange(...)`, `peek()`, `editedOnDisk()`, and `LogicConfig.watchFile(...)` for files of your own. `SettingsForm.follow(...)` does the same for your own forms.

**Improved**
- Saving in the settings screen keeps lists and other things that were edited in the file meanwhile, instead of writing the old ones back.
- Config files are swapped in one go, so a crash or a full disk while saving can't leave half a file.

## 0.7.0
**New**
- Undo and Redo in every settings screen, with buttons and with Ctrl+Z and Ctrl+Y. Dragging a slider, typing a word, trying colors or pressing a theme button is one step each, and even "Reset to defaults" can be undone. If the setting is on another page, that page opens.
- Put one setting back to its default: right-click it, or click its yellow mark.
- See what isn't saved yet: the Save button shows how many settings you changed, and pointing at one shows the value it had before.
- Cancel and Escape ask once before they throw away your changes. Press again to drop them.
- For mod makers: `SettingsForm` has `undo()`, `redo()`, `reset(key)`, `unsaved()` and `saved(key)`. Put `begin()` and `end()` around changes that belong together, and use `askBeforeClosing(false)` if your screen shouldn't ask.

**Improved**
- Every text of the search box, the "Changed" list and the sliders' descriptions is in the language file now, so it can be translated.
- "Reset to defaults" is shortened on small windows instead of running out of its button.

## 0.6.0
**New**
- Sliders for numbers. Every number that has a lowest and highest value is now a slider in the settings screens. The # button next to it switches to typing an exact number, and back.
- The mouse wheel changes settings. Point at a number and scroll to go up or down one step; it works on choices and on/off buttons too. Scroll over the page's name to turn the page.
- Numbers never go past their limits with the slider or the wheel, and numbers with decimals move in handy steps like 0.1 or 0.5.
- For mod makers: this works by itself for every number with limits. `SettingsForm.number(...).step(5)` sets how far one step goes, and `nudge`, `at` and `position` are there for your own sliders.

**Fixed**
- Minecraft 1.12.2: the mod list said 0.4.0 for LogicLib 0.5.0. It shows the right version again.

## 0.5.0
**New**
- A search box in the settings screens. Press Search (or Ctrl+F), type part of a name, and settings from every page show up in one list. It also looks through descriptions, page names and choices, and you can change a setting right where you found it.
- See what you changed: settings that aren't on their default have a yellow mark, and the Changed button lists only those, with how many there are.
- Point at a setting to see its limits and default, like "1 to 64. Default: 16", after its description.
- For mod makers: all of this works by itself for every screen made with `LogicConfigScreen` that has more than one page. `SettingsForm.find(...)`, `changed(key)`, `changed()` and `Row.limits()` are there for your own screens.

## 0.4.0
**New**
- A color picker. Every color in a mod's settings screen now has a "..." button that opens sliders for hue, saturation and brightness, a box for the color code and Minecraft's 16 dye colors. The mod's preview changes while you try colors, Done keeps the color and Cancel brings the old one back.
- For mod makers: `LogicColorScreen.open(parent, title, color, change)` opens the picker from your own screen (with a live example next to it if you like), and `LogicColor` turns #RRGGBB colors into hue, saturation and brightness and back.

## 0.3.0
**New**
- A shared settings screen for every mod that uses LogicLib: pages, on/off and choice buttons, number and color boxes with their limits, Save, Cancel and Reset to defaults. A bad value is named and nothing is saved until it is fixed.
- One line of code gives a mod its Config button in the Mods list on Forge, NeoForge and Forge 1.12.2, and in Mod Menu on Fabric.
- For mod makers: `LogicConfigScreen.register(MOD_ID, CONFIG)` makes the screen from the config itself. `SettingsForm` builds your own pages, `.preview(...)` draws a live example next to the settings, and `LogicDraw` is one drawing API for every Minecraft version.

**Fixed**
- No more "Error reading optional pack metadata for mod/logiclib" warning when NeoForge 26.1 or newer starts.

## 0.2.0
**Improved**
- One bad value in a config file no longer resets the whole file. Only that setting goes back to its default, and the log says which one it was and what was wrong. This helps every mod that keeps its settings with LogicLib.
- Values written as text are understood: `"20"` for a number, `"on"` or `"off"` for true and false, and choices in any upper or lower case.
- For mod makers: `LogicConfig.problems()` lists what was wrong, so a mod can tell the player, and `@LogicConfig.Range` sets the lowest and highest number a setting accepts.

**Fixed**
- When a mod update adds a setting inside a group of settings, it now gets its default and is written to the file.
- No more "missing mandatory fields min_format" warning when Minecraft 1.21.11 starts.

## 0.1.0 for Minecraft 26.4 and 26.4.1 (Forge, NeoForge, Fabric)
- Ported to 26.4 and 26.4.1. No other changes.

## 0.1.0 (Minecraft 1.21.1, Forge + NeoForge)
- First version.
- Platform helpers: loader name, mod checks, config folder, client check.
- LogicConfig: simple JSON config files that add new fields automatically.
- CreatorServer: adds Logic Survival to the server list once across all CosmicLogic mods (shared marker `config/cosmiclogic/creator_server.json`).
- LogicRegistry: one way to register items/blocks/etc. on Forge and NeoForge.
