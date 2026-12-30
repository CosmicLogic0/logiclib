# LogicLib

Shared code library for CosmicLogic's Minecraft mods. Adds no gameplay on its own.
You only need it if one of CosmicLogic's mods lists it as required.

- Mod id: `logiclib` · Package: `com.cosmiclogic.logiclib` · License: MIT
- Loaders: Forge, NeoForge · First version: Minecraft 1.21.1

## Building
Needs Java 21. Run `gradlew build` (Windows: `gradlew.bat build`). Jars end up in `forge/build/libs` and `neoforge/build/libs`.
GitHub Actions builds both on every push (see the Actions tab).

## Using it in a mod (for CosmicLogic's mods)
During development: run `gradlew publishToMavenLocal` here, then in the mod:
```groovy
repositories { mavenLocal() }
dependencies {
    // common module: compileOnly against the common jar
    compileOnly "com.cosmiclogic.logiclib:logiclib-common-1.21.1:0.4.0"
    // loader modules: the matching loader jar
    implementation "com.cosmiclogic.logiclib:logiclib-neoforge-1.21.1:0.4.0"   // or -forge-
}
```
After LogicLib is on CurseForge, mods can use Curse Maven instead so GitHub Actions can build them.

### Modules
| Class | What it does |
|---|---|
| `platform.Services.PLATFORM` | Loader name, `isModLoaded`, config folder, `isClient` |
| `config.LogicConfig` | JSON config: `LogicConfig.create(MOD_ID, MyConfig.class, MyConfig::new).get()`. One bad value only resets that setting; `problems()` lists what was wrong; `@LogicConfig.Range(min, max)` limits numbers (0.2.0); `.watch()` loads edits of the file while the game runs, `.onChange(...)` tells you (0.8.0) |
| `client.LogicConfigScreen` | A settings screen for a `LogicConfig` in one line, from client code: `LogicConfigScreen.register(MOD_ID, CONFIG)`. Adds the Config button in the Mods list (Fabric: with Mod Menu), pages, limits, colors, Save, Cancel and Reset. For your own rows build a `config.SettingsForm`; `.preview(...)` draws a live example; `client.LogicDraw` is one drawing API for every version (0.3.0). Forms with more than one page get a search box and a list of changed settings by themselves (0.5.0), and numbers with limits are sliders that also follow the mouse wheel (0.6.0). Undo, redo, "not saved yet" and right-click for the default work by themselves too (0.7.0), and a HUD's corner setting gets a button to drag the HUD into place (0.9.0). A Presets button saves all settings under a name; add your own presets with `form.preset(...)` (0.10.0). Copy and Paste share all settings as a short text; `keepPrivate()` leaves a setting out (0.11.0) |
| `client.LogicHudScreen` | The screen where a player drags a HUD into place, for your own settings screen: `LogicHudScreen.open(parent, title, spot, defaults, change, example)`. `config.HudSpot` keeps the corner, the distance and the size, and says where to draw (0.9.0) |
| `client.LogicColorScreen` | A color picker: sliders, color code, dye colors, before and now. Every color in a `LogicConfigScreen` has a "..." button for it; `LogicColorScreen.open(parent, title, color, change)` opens it from your own screen (0.4.0) |
| `server.CreatorServer` | `CreatorServer.request(MOD_ID, config.addCreatorServer)` adds Logic Survival once across all mods |
| `registry.LogicRegistry` | `LogicRegistry.register(Registries.ITEM, MOD_ID, "name", () -> new Item(...))` |
