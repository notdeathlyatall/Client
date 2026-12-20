# NYX Click GUI

A Fabric client mod for Minecraft **1.21.11** (Java 21). It adds a pixelated purple and black click GUI.

## Features

- Opens and closes with **Right Alt** by default. It works while you play, not only in menus.
- Left sidebar with sections: **Combat, Render, Utility, World, Inventory, Network, Minigames, Other**.
- One module in Combat: **AimAssist**, with toggles, sliders, mode selectors and text lists.
- **Settings** tab with a **Menu Key** row: click the key button, then press the new key. **Reset** sets it back to Right Alt. Esc cancels while it waits for a key.
- Hard pixel edges and Minecraft's pixel font. No blur, no smooth effects.
- Config is saved to `config/nyx.json` (keybind and module values).

## Modules

### Combat — AimAssist

Moves your crosshair onto a target. Left click the card to turn it on. Right click the card to open or close its settings. The settings are saved in `config/nyx.json`.

| Setting | Type | Default | What it does |
|---------|------|---------|--------------|
| Mode | SIMPLE / ADAPTIVE | SIMPLE | SIMPLE: light smooth aim. ADAPTIVE: tracks with adaptive speed. |
| Require Mouse Down | toggle | off | Only works while you hold left mouse button. The first target stays locked until you release it. |
| Strafe Increase | toggle | off | Faster aim while you or the target strafe. |
| Check Block Break | toggle | off | Pauses while you break blocks, unless the held item is in the Break Blocks Whitelist. |
| Break Blocks Whitelist | text | empty | Items that keep AimAssist on while breaking blocks. |
| Aim Vertically | toggle | on | Also moves your pitch. |
| Vertical Speed | slider 0.1–10.0 | 3.0 | Speed of vertical aim adjustment. |
| Horizontal Speed | slider 0.1–10.0 | 3.0 | Speed of horizontal aim adjustment. |
| Max Angle | slider 5–180 deg | 90 | Max angle from your crosshair to a target. |
| Distance | slider 1–8 m | 4.5 | Max distance to a target. |
| Limit to Items | text | empty | Only works while the held item is in this list. |
| Target Area | CENTER / CLOSEST | CENTER | Aim at the hitbox center or the closest point on the hitbox. |
| Target Mode | DISTANCE / YAW / ARMOR / THREAT / HEALTH | DISTANCE | How to pick one target when there are several. |
| Target Players | toggle | on | Allow players as targets. |
| Target Mobs | toggle | on | Allow hostile mobs as targets. |
| Target Animals | toggle | off | Allow peaceful animals as targets. |
| Ignore Invisible | toggle | on | Ignore invisible targets. |
| Ignore Naked | toggle | off | Ignore targets with no armor. |
| Ignore Behind Walls | toggle | on | Ignore targets you cannot see. |

Text fields: click the box to edit. Type the text, then press Enter to save or Esc to cancel. Backspace deletes.

Item lists (Break Blocks Whitelist and Limit to Items) are comma separated. Each entry can be:

- The item display name, for example `Diamond Sword`.
- The item id, for example `diamond_sword` or `minecraft:diamond_sword`.
- A group term: `swords`, `shovels`, `axes`, `pickaxes`, `blocks`, `hand`, `food`.
- A hotbar slot: `slot 1` to `slot 9`.

Legacy numeric item ids (like `35` or `35:14`) are not supported, because Minecraft 1.21.11 has no numeric item ids.

An empty Limit to Items list means no limit. An empty Break Blocks Whitelist means AimAssist pauses on every block break while Check Block Break is on.

The other sections show "NO MODULES IN THIS SECTION".

## Controls

- **Right Alt** (or your bound key): open / close the GUI
- **Esc**: close the GUI, or cancel key binding
- **Left click a module card**: turn the module on or off
- **Right click a module card**: open or close its settings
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
