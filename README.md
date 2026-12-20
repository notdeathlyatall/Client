# NYX Click GUI

A Fabric client mod for Minecraft **1.21.11** (Java 21). It adds a pixelated purple and black click GUI.

## Features

- Opens and closes with **Right Alt** by default. It works while you play, not only in menus.
- Left sidebar with sections: **Combat, Movement, Player, Render, Misc**.
- Module cards with toggles, sliders and mode selectors.
- **Settings** tab with a **Menu Key** row: click the key button, then press the new key. **Reset** sets it back to Right Alt. Esc cancels while it waits for a key.
- Hard pixel edges and Minecraft's pixel font. No blur, no smooth effects.
- Config is saved to `config/nyx.json` (keybind and module values).

## Modules

| Section  | Modules |
|----------|---------|
| Combat   | Kill Aura, Reach (slider), Criticals, Auto Clicker (slider) |
| Movement | Sprint, Flight, Speed (slider), No Fall |
| Player   | Auto Tool, Fast Place, Inventory Walk |
| Render   | Fullbright, ESP, Tracers, HUD Style (MINIMAL / FULL / OFF) |
| Misc     | Anti AFK, Spammer, Fake Player |

Working effects in this build:

- **Fullbright** raises gamma while it is on. It does not change your saved options.
- **HUD Style** draws the active modules in the top right corner (MINIMAL: names only, FULL: names with section, OFF: hidden).

The other modules only keep their on/off state and values. They are placeholders for you to add logic to.

## Controls

- **Right Alt** (or your bound key): open / close the GUI
- **Esc**: close the GUI, or cancel key binding
- **Click outside the window**: close the GUI
- **Scroll wheel**: scroll the module list

## Build

Needs Java 21 or newer (Loom runs on Java 25).

```sh
./gradlew build
```

The mod jar is `build/libs/nyx-1.0.0.jar`.

## Install

1. Install Fabric Loader 0.20.1 or newer for Minecraft 1.21.11.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.11 in your `mods` folder.
3. Put `nyx-1.0.0.jar` in your `mods` folder.
4. Start the game and press **Right Alt**.
