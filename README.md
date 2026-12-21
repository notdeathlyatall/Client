# NYX Click GUI

A Fabric client mod for Minecraft **1.21.11** (Java 21). It adds a pixelated purple and black click GUI.

## Features

- Opens and closes with **Right Alt** by default. It works while you play, not only in menus.
- Left sidebar with sections: **Combat, Movement, Render, Utility, World, Inventory, Network, Minigames, Other**, plus **ALL**, **ENABLED** and **FAVORITES**.
- **Search bar** under the header: type to filter modules in the open section.
- Combat modules: **AimAssist** and **AutoClicker**, one Movement module: **Snap Tap**, with toggles, sliders, mode selectors and text lists.
- **Settings** tab with a **Menu Key** row: click the key button, then press the new key. **Reset** sets it back to Right Alt. Esc cancels while it waits for a key.
- Hard pixel edges and Minecraft's pixel font. No blur, no smooth effects.
- Config is saved to `config/nyx.json` (keybind and module values).

## Modules

### Combat — AimAssist

Moves your crosshair onto a target. Left click the card to turn it on. Right click the card to open or close its settings. The settings are saved in `config/nyx.json`.

| Setting | Type | Default | What it does |
|---------|------|---------|--------------|
| Mode | SMOOTH / AIMBOT | SMOOTH | SMOOTH: eases the view to the target, slows down when close. AIMBOT: snaps straight onto the target. |
| Require Mouse Down | toggle | off | Only works while you hold left mouse button. The first target stays locked until you release it. |
| Strafe Increase | toggle | off | Faster aim while you or the target strafe. |
| Check Block Break | toggle | off | Pauses while you break blocks, unless the held item is in the Break Blocks Whitelist. |
| Break Blocks Whitelist | text | empty | Items that keep AimAssist on while breaking blocks. |
| Aim Vertically | toggle | on | Also moves your pitch. |
| Smoothness | slider 1–100 | 40 | How fast the view closes the angle. Low = slow and smooth, high = fast. |
| Max Angle | slider 5–180 deg | 90 | Max angle from your crosshair to a target. |
| Distance | slider 1–8 m | 4.5 | Max distance to a target. |
| Limit to Items | toggle | off | On: only aims while you hold an item in your hand. |
| Target Area | HEAD / BODY / FEET / CLOSEST | HEAD | Where the view aims on the target. |
| Target Mode | DISTANCE / YAW / ARMOR / THREAT / HEALTH | DISTANCE | How to pick one target when there are several. |
| Target Players | toggle | on | Allow players as targets. |
| Target Mobs | toggle | on | Allow hostile mobs as targets. |
| Target Animals | toggle | off | Allow peaceful animals as targets. |
| Ignore Invisible | toggle | on | Ignore invisible targets. |
| Ignore Naked | toggle | off | Ignore targets with no armor. |
| Ignore Behind Walls | toggle | on | Ignore targets you cannot see. |

Text fields: click the box to edit. Type the text, then press Enter to save or Esc to cancel. Backspace deletes.

The Break Blocks Whitelist is comma separated. Each entry can be:

- The item display name, for example `Diamond Sword`.
- The item id, for example `diamond_sword` or `minecraft:diamond_sword`.
- A group term: `swords`, `shovels`, `axes`, `pickaxes`, `blocks`, `hand`, `food`.
- A hotbar slot: `slot 1` to `slot 9`.

Legacy numeric item ids (like `35` or `35:14`) are not supported, because Minecraft 1.21.11 has no numeric item ids.

An empty Break Blocks Whitelist means AimAssist pauses on every block break while Check Block Break is on.

### Combat — AutoClicker

Generates clicks while you hold a mouse button. The rate stays between the Min CPS and Max CPS of that button (left and right have their own settings) and follows a ladder: it climbs one CPS per step to the max, then eases back down, with small random timing noise on every click. The card shows the live click rate of the last second.

| Setting | Type | Default | What it does |
|---------|------|---------|--------------|
| Left Click | toggle | on | Generates left clicks while you hold the attack button. |
| Right Click | toggle | off | Also generates right clicks while you hold the use button. |
| Hold to Click | toggle | on | Only clicks while you hold down the mouse button. |
| Trigger Mode | toggle | off | Clicks only when your cursor is hovering over an entity. |
| Left Min CPS | number 1–150 | 8 | Slowest left click rate. Click the box and type a number. |
| Left Max CPS | number 1–150 | 12 | Fastest left click rate. |
| Right Min CPS | number 1–150 | 8 | Slowest right click rate. |
| Right Max CPS | number 1–150 | 12 | Fastest right click rate. Minecraft only uses items about 20 times a second, so higher right CPS sends clicks the game cannot all use. |
| Randomization | NORMAL / EXTRA / EXTRA+ | NORMAL | NORMAL: small random timing noise. EXTRA: more noise plus short human-like pauses. EXTRA+: the strongest noise and longer pauses. |
| Jitter | toggle | off | Moves your view a little on every click, like human jitter clicking. |
| Break Blocks | toggle | on | Pauses clicking while you break a block. |
| Break Blocks Delay | slider 0–20 | 4 | Random delay in ticks before clicking pauses on a block break. |
| Break Blocks Whitelist | text | empty | Items that keep clicking while breaking blocks. Same format as the AimAssist list below. |
| Limit to Items | toggle | off | Only clicks while you hold a listed item. Empty list = any item in hand. |
| Limit Items List | text | empty | Items AutoClicker clicks with. Same format as the AimAssist list below. |

Both buttons can run up to the selected CPS, from 1 to 150. Left clicks are not slowed by the vanilla miss timer. Generated clicks go into the game's normal key-press queue, so the game handles each one. At the highest CPS Minecraft still decides how many item uses and hits it can process in a tick.

### Utility — Scaffold

Assists with bridging techniques. The module never places blocks; it manages the sneak key at block edges. It needs a placeable block in your hand.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Mode | mode | LEGIT | LEGIT: auto sneak at edges while moving backwards. GODBRIDGE: auto sneak for diagonal bridging after manual blocks. TELLYBRIDGE: auto sneak at edges while jumping backwards. |
| Pitch Check | toggle | on | Only works when you look down at least the Pitch Angle. |
| Pitch Angle | slider 0–90 deg | 60 deg | Minimum downward look angle. Straight down = 90. Shown when Pitch Check is on. |
| Block Count | toggle | on | Show the block count HUD at the center of the screen. |
| Sneak Delay | slider 0–20 t | 2 t | LEGIT: ticks to stay sneaking after a block placement. |
| Require Sneak | toggle | off | LEGIT: only works while you hold the sneak key yourself. |
| Prevent Double Shift | toggle | on | LEGIT: keeps one sneak state for both blocks of a diagonal step. |
| Activation Blocks | slider 0–20 | 2 | GODBRIDGE / TELLYBRIDGE: manual blocks needed before assist starts. |
| Require Right Click | toggle | on | TELLYBRIDGE: only works while you hold right click and the back key. |
| Y Increase | slider 0–5 m | 1 m | TELLYBRIDGE: max upward movement from the start height. |

Only the settings of the selected mode are shown. The Block Count HUD counts placeable blocks in your inventory and off hand. It shows in HUD settings as **BLOCK COUNT** and can be moved in the HUD editor.

### Movement — Snap Tap

While two opposite keys are held, only the key pressed last moves you. Release it and the older key takes over again in the same frame. Nothing is sent to the server; the older binding is just reported as not pressed while the newer key is held.

| Setting | Type | Default | What it does |
|---------|------|---------|--------------|
| Left Right (A / D) | toggle | on | Snap tap for the A and D keys. |
| Forward Back (W / S) | toggle | off | Snap tap for the W and S keys. |

The other sections show "NO MODULES IN THIS SECTION".

### Combat — BlockHit

Automatically raises a sword block for a short moment. Works with real clicks and with AutoClicker clicks.

| Option | type | default | Meaning |
| --- | --- | --- | --- |
| Mode | mode | MANUAL | MANUAL: each attack has a chance to block hit. PREDICT: blocks before a nearby target's swing lands. AUTO: legacy mode, blocks on every attack. |
| Chance | slider | 100 % | MANUAL: chance that an attack triggers a block hit. |
| Distance | slider | 4.5 m | Maximum distance to the target. |
| Max Hurt Time | slider | 10 t | PREDICT: how early to block before the next hit. Your ping (in ticks) is added. |
| Max Hold Time | slider | 5 t | Maximum duration of each block. |
| Require Attack Down | toggle | off | Only activates while the attack key is held. |
| Recently Damaged | toggle | off | Only blocks within 3 seconds after you take damage. |
| Lag | toggle | off | AUTO: keeps the block up longer after blocking. This extends block time; it is not network lag. |
| Delay | slider | 250 ms | AUTO: how long the extra block hold lasts. |
| Angle | slider | 90 deg | PREDICT: maximum angle to the target. |
| Require Mouse Down | toggle | off | Only activates while right click is held. |
| Ignore Manual Block | toggle | off | Cancels your own right-click use while holding a sword, so holding right click activates BlockHit. |

The block is a normal right-button press and release given to the vanilla mouse handler, so the game sends regular use-item packets.

### Other GUI additions

- **Module keybinds**: right-click a module card to open its settings. The **KEYBIND** row is at the bottom of the card. Click it, then press a key to bind. Click it again or press Esc to cancel on the binding screen. Right-click the row or press Backspace/Delete while listening to clear it. Bound keys turn the module on and off in game. Keybinds save in `config/nyx.json` under `moduleKeys`.
- **Search bar**: click the box under the header and type to filter modules. Esc clears the text, Enter leaves the box. Click the X to clear.
- **ALL** sidebar section: shows every module (header **ALL MODULES**). **ENABLED** shows the modules that are on. Both work with the search bar.
- **DONUT SMP** sidebar section.
- **FAVORITES** sidebar section: middle-click a module card to add or remove it. A favorite card shows a small accent dot.
- **UI SOUNDS** toggle in Settings > GENERAL (on by default): button click sounds for tabs, toggles, mode switches and favorites.
- **Config profiles** in Settings > GENERAL: type a name, then SAVE or LOAD. Files live in `config/nyx/configs/<name>.json`.
- **FRIENDS** settings tab: add or remove player names. Friends are ignored by BlockHit Predict. Names are saved in `config/nyx.json`.
- Scroll wheel works on the module list and on the THEME, HUD and FRIENDS pages.

## Theme system

Open **Settings** in the sidebar, then the **THEME** tab. Every change applies live and saves to `config/nyx.json`.

- Presets: Default, Glass, Dark, Midnight, AMOLED, Light, Purple, Blue, Red, Green, Sunset, plus Custom.
- Custom colors: primary, secondary, accent, background, panel, text, border, hover, selected. Click a color box and type a 6 or 8 digit HEX value. Empty HEX is not allowed; press Esc to cancel, Enter to apply.
- Opacity slider (0-100%) and Blur slider (0-10). Blur is used by the Glass theme and the Custom glass switch.
- **RESET TO DEFAULT** goes back to the original look.
- Glass paints translucent panels over the game's menu blur. If Minecraft's *Menu Background Blurriness* video setting is 0, you get translucency without blur.
- Default preset is pixel-identical to the old GUI.

## HUD

Open **Settings > HUD**. All HUD state saves in `config/nyx.json`.

- **HUD ENABLED**, **GLOBAL SCALE**, **GLOBAL OPACITY**, **ELEMENT SPACING**.
- Expandable sections: **FPS COUNTER** (show, format `FPS: 240` / `240 FPS` / `240`, update interval in frames, background, border, HEX color override), **PING COUNTER** (show, label, background, border, HEX color override), **ARRAY LIST** (show, alignment, text size, item gap, padding, animation speed, background, border, suffix, per-module values, category colors, HEX color override), **DONUT SMP REGION MAP** (show, size, zoom, opacity, rounded corners, border, HEX color), **BLOCK COUNT** (show, background, border, HEX color).
- **ARRAY LIST VALUES**: click a module value toggle (for example `AUTOCLICKER // CPS` or `SCAFFOLD // BLOCKS`) to add it to that module's array list row. Add several values and they show together as `value1, value2`. Values save in config text `hud.arraylist.values.<module>`.
- **HUD EDITOR** button opens grid edit mode: drag any element on the grid, drag the map corner handle to resize, right click an element to reset its position, click **GRID SNAP** in the header or press **G** to toggle snap to grid, **R** resets all positions, **F5** reloads the map image, **Esc** returns to Settings > HUD. Positions clamp to the screen and snap to the screen center when close.
- FPS comes from Minecraft's own FPS counter. Ping comes from the server player list entry; singleplayer shows `--` and a missing connection shows `N/A`.
- **Donut SMP region map**: NYX ships no map data and no invented position. Put your own map image at `config/nyx/donut_map.png` (use the Donut SMP map image you are allowed to use). Without that file the widget shows `NO MAP IMAGE`. The player marker is drawn only when the map is loaded and you set real world bounds in config text `hud.map.cal` as `minX,maxX,minZ,maxZ` for the image; nothing is drawn without that calibration.

## Controls

- **Right Alt** (or your bound key): open / close the GUI
- **Esc**: close the GUI, or cancel key binding
- **Left click a module card**: turn the module on or off
- **Right click a module card**: open or close its settings
- **Module keybind**: click the KEYBIND row in an expanded module card, then press a key. The key toggles the module in game.
- **Click outside the window**: close the GUI
- **Search bar**: click the box and type to filter modules in the open section. Esc clears, Enter leaves.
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
