# Read this first if you are an agent working on NYX

This file gives the context an AI agent needs before it changes the code.
Read it fully, then read `README.md` for the user facing docs.

## What this project is

- **NYX** is a Minecraft **1.21.11** Fabric client mod. Old code is Java. **New code is written in Kotlin** in `src/main/kotlin/`.
- It adds a pixel style **Click GUI** in purple and black. The GUI opens with **Right Alt**.
- Repo: `notdeathlyatall/Client`. Default branch: `main`.
- The mod id is `nyx`. The jar is `build/libs/nyx-1.0.0.jar`.
- Gradle runs on Java 25 (Temurin). The mod targets Java 21 bytecode.

## Hard rules (do not break these)

1. **Keep the Click GUI look the same by default.** The layout, sizes, spacing, font and clicks must stay as they are. The **Default** theme must stay pixel identical to the old GUI. New looks go in themes only.
2. **Use the theme palette.** `ClickGuiScreen` must read colors from `ThemeManager.pal.*` (the active `Palette`). Do not hard code new colors in the GUI.
3. **No fake data.** No placeholder numbers, no made up ping/FPS, no invented map data or map positions. Show `--` or `N/A` when a value does not exist.
4. **No made up packets.** Auto actions use normal game calls. For example, BlockHit sends a real right-button press and release through the vanilla mouse handler.
5. **Words for the GUI and docs:** short and simple English. New options need a clear label and a short description.
6. **Save new settings** in the existing config (`config/nyx.json`, through `NyxConfig` and `ConfigManager`). Add the key to load, save and normalize.
7. **Update `README.md`** when you add or change a user facing option or feature.
8. **Do not add a library** unless the project already uses it.
9. **Write new code in Kotlin.** Put new files in `src/main/kotlin/com/nyx/client/...`. Keep old Java files as Java unless the owner asks to convert them. Kotlin modules are `object`s with `@JvmStatic` on every method that Java calls. Kotlin mixin classes must be `open` (Mixin rejects final classes). Kotlin needs the `fabric-language-kotlin` dependency (`fabric.mod.json` `depends`) and the Kotlin plugin in `build.gradle`.
10. **Ask the owner about the array list value of every new module.** Before you finish a new module, ask the owner what the array list must show for it (the value, its format, or "nothing"). Do not pick one silently. Write the answer in this file under "Array list values". The owner chose **nothing** for Triggerbot.

## Project map

| Path | What it does |
| --- | --- |
| `NyxClient.java` | Mod entry. Loads config and modules, registers the HUD render callback. |
| `config/NyxConfig.java` | Config data: menu key, per-module keybinds (`moduleKeys`), option values, theme, `hudPos`, `favorites`. |
| `config/ConfigManager.java` | Load/save `config/nyx.json`, normalize, named profiles in `config/nyx/configs/<name>.json`. |
| `gui/ClickGuiScreen.java` | The whole Click GUI. Sidebar (sections with modules, ALL, ENABLED, FAVORITES, SETTINGS), search bar, module cards, settings pages (GENERAL, THEME, HUD, FRIENDS), text edit modes. |
| `gui/UiSound.java` | Custom UI sounds (hover, click, toggle, favorite, open, close, scroll, slider, type, error, notify). Files: `assets/nyx/sounds/ui/*.ogg` + `assets/nyx/sounds.json`. Toggle key `ui.sounds`. `registerAll()` runs at client start and registers all 12 events in `Registries.SOUND_EVENT` (in a try/catch, so a frozen registry still works). See the sound notes below. |
| `notify/NotificationManager.java` | Notification cards on the HUD (slide in, fade out), notify sound, helpers `info/success/error/warn/moduleToggle`. Settings `hud.notifications.*`. |
| `theme/ThemeManager.java` | Palettes (11 presets + Custom), glass, opacity, blur, HEX colors, `palette()` helper. |
| `hud/HudManager.java` | HUD draw (FPS, Ping, ArrayList, Donut SMP map with position dot), options, positions, reset. The map image is bundled at `assets/nyx/textures/hud/donut_map.png` (9 x 9 region grid, 900 x 900). A file at `config/nyx/donut_map.png` overrides it. Default map bounds `hud.map.cal` = `-225000,225000,-225000,225000`. Zoom above 1 pans to keep the player dot centered. |
| `hud/HudEditorScreen.java` | HUD edit mode: drag, map resize, snap, resets, ESC back to HUD settings. |
| `module/Modules.java` | Module list and every option. Module ids are constants here. |
| `module/Module.java`, `Option.java` | Module and option model (toggle, slider, number, mode, text, multi-select). |
| `module/AimAssist.java`, `AutoClicker.java`, `BlockHit.java`, `Triggerbot.java`, `HitFlick.java`, `AutoMace.java`, `SpearLunge.java`, `SnapTap.java`, `Scaffold.java`, `GodBridge.java`, `TellyBridge.java` (new modules are Kotlin: `BackTrack.kt`, `HandAura.kt`, `CustomSky.kt`, `PearlCatch.kt`) | Module logic. Triggerbot clicks on hover over a valid target. HitFlick turns the camera for a few ticks after an attack and lets the game send the look; Blink holds packets. AutoMace selects and swaps maces, aims per frame, attacks with a click limit, swaps Elytra by equipped stack and counters shields. SpearLunge jabs with a Lunge spear on its bind press. Scaffold manages sneaking at edges, the block count HUD and the GodBridge / TellyBridge modes. `GodBridge.tick` and `TellyBridge.tick` are called by Scaffold when its Mode option is GODBRIDGE or TELLYBRIDGE; they are not separate modules. |
| `module/Blink.java` | Short packet hold for HitFlick Blink; queue and flush only, no invented packets. Mixin: `mixin/ClientConnectionMixin.java`. |
| `module/Category.java` | Sidebar sections: COMBAT, MOVEMENT, RENDER, VISUALS, UTILITY, WORLD, INVENTORY, NETWORK, MINIGAMES, OTHER, MACRO (currently empty), DONUTSMP. |
| `src/main/kotlin/...` | Kotlin code: `module/BackTrack.kt`, `HandAura.kt`, `CustomSky.kt`, `PearlCatch.kt`, `render/NyxDraw.kt`, and the Kotlin mixins `ClientPlayNetworkHandlerMixin.kt`, `HeldItemRendererMixin.kt`, `SkyRenderingMixin.kt`, `WorldRendererMixin.kt`. Kotlin uses the same package as the Java code (`com.nyx.client...`), so Java callers see static methods through `@JvmStatic`. Option fields in Kotlin: `o.value`, `o.mode`, `o.text`, `o.isEnabled`; helpers `BackTrack.bool/num/mode` (internal, same package). A Java method with `$` in the name (`nyx$onMouseButton`) needs backticks in Kotlin: ``accessor.`nyx$onMouseButton`(...)``. |
| `friends/FriendsManager.java` | Friends list in config text `friends.list`. |
| `mixin/*` | Mouse accessor, key binding snap tap, client frame/attack/use hooks for BlockHit, HitFlick and AutoMace, and `ClientConnectionMixin` for Blink packet holding. |

## Build and check

```sh
export JAVA_HOME=/tmp/tools/jdk
export PATH="$JAVA_HOME/bin:$PATH"
export GRADLE_USER_HOME=/workspace/homes/b0ca701ebddc12b86d572193/.gradle
./gradlew --console=plain build -q
```

- If `/tmp/tools/jdk` is missing, download Temurin 25:
  `https://api.adoptium.net/v3/binary/latest/25/ga/linux/x64/jdk/hotspot/normal/eclipse`
- Always set `GRADLE_USER_HOME` to the shared cache, or Gradle downloads everything again.
- Commands stop after 5 minutes. A full compile takes about 2 minutes. A small change is fast.
- **You cannot start Minecraft here.** You can only build. Say clearly in your report that in game look and behavior were not checked.

## Git and push

- Commit only after the user task is complete every time. Use identity `notdeathlyatall <notdeathlyatall@gmail.com>`.
- The commit should be me not no one else like freebuff agent, only by me.
- Push with the `cloud_git` tool (operation `push`, branch `main`). If the push is rejected, fetch and merge. Do not force push.
- Work only in this chat folder and branch.

## 1.21.11 API notes (things that cost time before)

- `net.minecraft.item.SwordItem` does not exist. Check swords by item id path: `Registries.ITEM.getId(item).getPath().endsWith("_sword")`.
- `SoundEvents.UI_BUTTON_CLICK` is a `RegistryEntry.Reference<SoundEvent>`. Use `PositionedSoundInstance.ui(entry, pitch)`.
- Custom sounds: `UiSound.play` passes a `SoundEvent` to `PositionedSoundInstance.ui(SoundEvent, pitch)`. `SoundManager` builds its sound map from `assets/nyx/sounds.json` per namespace and drops an entry when `sound getId()`'s file is missing (`File <id> does not exist, cannot add it to event`). **In `sounds.json` the sound path needs the `nyx:` prefix** (for example `"nyx:ui/hover"`), because a path without a namespace (`"ui/hover"`) becomes `minecraft:ui/hover` and the game looks for `minecraft:sounds/ui/hover.ogg`. That was the bug that made the UI sounds silent. Never drop the prefix. The OGG files must be Vorbis (`assets/nyx/sounds/ui/*.ogg`), not Opus. Registering the events in `Registries.SOUND_EVENT` is only for the registry; the sound manager does not need it.
- `MinecraftClient.doAttack()Z` and `doItemUse()V` are private. BlockHit hooks them with mixins. `doAttack` RETURN covers manual clicks and AutoClicker clicks.
- `ctx.getMatrices()` is a `Matrix3x2fStack` (`pushMatrix`, `translate`, `scale`, `popMatrix`).
- GUI textures: `ctx.drawGuiTexture(RenderPipeline, Identifier, x, y, w, h)`.
- Glass blur uses vanilla `Screen.applyBlur(ctx)`. It needs the video setting *Menu Background Blurriness* at 1 or more. The theme Blur slider only turns blur on or off.
- Ping: `mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid()).getLatency()`.
- The Donut SMP map has a bundled image at `assets/nyx/textures/hud/donut_map.png` (9 x 9 region grid from public DonutSMP region data: region size 50,000, offset 225,000, 900 x 900 px, 100 px per cell). `loadMapIfNeeded` uses `config/nyx/donut_map.png` when it exists, else the bundled stream. Texture id `nyx:donut_map`. Default `hud.map.cal` = `-225000,225000,-225000,225000`. Zoom > 1 pans to keep the player centered. `HudManager.worldToMap` converts world X/Z to 0..1.
- HitFlick turns the real camera yaw in `beforeAttack` (HEAD of `doAttack`) and never builds or sends a movement packet. Do NOT call `sendMovementPackets()` yourself and do NOT set `p.lastYaw` / `p.lastPitch`: extra movement packets break Matrix's timer check (BADPACKETS), and a rotation packet sent before the attack packet makes Matrix fail HITBOX (attack while the server's last look points away from the target). The attack packet goes out first with the old on-target look; vanilla `sendMovementPackets` sends the flicked look at the end of the tick. `HitFlick.onFrame`/`onTick` restore the view after the `flick_ticks` option (Flick Ticks, 1..20, default 2) client ticks, and vanilla sends the way back in the next tick. AutoMace aim also leaves `lastYaw`/`lastPitch` to vanilla for the same reason.
- On 1.21.11 `MinecraftClient.doAttack()Z` returns **false** for entity hits (only a block break returns true). So `HitFlick.afterAttack` must not end the flick when the return value is false; on 1.21.11 that would remove the flick in the same call and the camera would never move. Only `onFrame`/`onTick` end the flick after `HOLD_TICKS`.
- SpearLunge is a TOGGLE module whose bind is a jab key while it is enabled: `NyxClient.handleModuleKeys` calls `SpearLunge.trigger(client)` instead of `m.toggle()` for `spear_lunge` (no toggle sound, no save). `SpearLunge.onFrame` runs from `MinecraftClientMixin.nyx$onFrame` and swaps back after `return_delay` ticks. Array list value `lunge` = `LUNGE` for 12 ticks after a jab, else empty (empty values are skipped by `arraySuffix`).
- Scaffold has an option `mode` with choices LEGIT, GODBRIDGE, TELLYBRIDGE. `Scaffold.modeText()` returns the selected mode for array list value `mode`. In the bridge modes Scaffold turns off forced sneak and calls `GodBridge.tick` / `TellyBridge.tick`.
- `DonutRegions` holds the real DonutSMP 9 x 9 region grid (region number + region name per square, 50,000 blocks per square, bounds -225000..225000) and `regionLabel(x, z)` for HUD text. The HUD map draws a red dot, a facing arrow from the player yaw and a region label strip at the bottom.
- BlockHit "Lag" only extends the block hold time. It is not real network lag. Do not describe it as packet lag.
- Module keybinds live in config map `moduleKeys` (module id to a key code). `NyxClient.handleModuleKeys` polls the bound keys each client tick and toggles the module on press edge only when no screen is open and the window is focused. The KEYBIND row is drawn at the bottom of every expanded module card in `ClickGuiScreen`.
- Keybinds can be keyboard keys or mouse buttons. `config/Keybind.java` defines `MOUSE_BASE = 1000`; a mouse button uses `1000 + GLFW button` (left=1000, right=1001, middle=1002, side buttons 1003..1007). `Keybind.isDown(Window, code)` checks `glfwGetMouseButton` for mouse codes and `InputUtil.isKeyPressed` for keyboard codes. `Keybind.name(code)` returns `MOUSE LEFT`, `MOUSE RIGHT`, `MOUSE MIDDLE`, `MOUSE 4`..`MOUSE 8`. Both the menu key (`NyxConfig.menuKey`) and module keys use this format. In `ClickGuiScreen.mouseClicked`, when `keybindListening != null || listening`, the next click binds that mouse button; ESC cancels, Backspace/Delete clears.
- `LivingEntity.isGliding()` / `stopGliding()` replaced the old fall-flying names. Mace smash check: in air, not climbing, not in water, not gliding, `fallDistance > 1.5`.
- Mace item id ends with `mace` (1.21.11 has `mace`). Mace enchants: read `EnchantmentHelper.getEnchantments(stack).getEnchantmentEntries()` and match `getIdAsString()` ending in `:density` / `:breach`. Chestplates end with `_chestplate`, Elytra id is `elytra`.
- Armor swaps for AutoMace use `client.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, hotbar, SlotActionType.SWAP, player)`. Chest armor slot in the player handler is 6. Main inventory indices 9..35 map to handler slots 9..35; hotbar 0..8 maps to handler slots 36..44. Send at most one click per tick (revision check on the server), so AutoMace queues swap steps.
- Blink holds packets in `ClientConnection.send(Packet, ChannelFutureListener, boolean)`. Flush with `connection.send(packet, listener)` while a flushing flag skips the hold.
- AutoClicker generated clicks use `Mouse.onMouseButton` press/release pairs. Vanilla queues each press in `KeyBinding` and the client tick processes all of them with `doAttack()` / `doItemUse()` loops, so more than one click per tick works. `MinecraftClientMixin` clears the vanilla attack cooldown for each generated attack. Do not add a one-click-per-tick cap; the CPS range is 1 to 150.

## Instructions: what to do next

These are the open requests from the project owner. Do them in this order.

1. **"Limit to Items" must be a toggle for every module that can limit items.**
   - AimAssist and AutoClicker already have a `limit_items` toggle. BlockHit does not. Add it to BlockHit with the same pattern: a toggle option `limit_items` plus a text option `limit_items_list` for the allowed items.
   - Use the same list format as the other modules: display name, item id, group term (`swords`, `shovels`, `axes`, `pickaxes`, `blocks`, `hand`, `food`) or `slot 1` to `slot 9`. Reuse the existing item matching code if you can.
   - The toggle label must be `Limit to Items`. Its description must say what "on" and "off" mean.
   - Keep the default behavior close to the current behavior. BlockHit still needs a sword to block when the toggle is on.
2. **Decide and state what a module does when nothing is held (empty hand).**
   - Each module that has the item limit must have a clear rule for an empty hand: with `Limit to Items` **off**, the module must still work with an empty hand unless the module itself needs an item (BlockHit needs a sword to raise a block in vanilla, so it cannot block with an empty hand).
   - Write the empty hand rule in the option description and in `README.md`.
   - Add a separate toggle only if the owner asks for it. Do not invent extra options.
3. Keep the BlockHit rules: real right-button press/release, no custom packets, friends are ignored by Predict.
4. After the change: build, update `README.md`, commit, push to `main`, and report what you checked. State that in game behavior was not verified.

## Module roadmap

- `ROADMAP.md` is the master module roadmap. Read it before you add a module.
- Every module in `ROADMAP.md` starts with the `[INCOMPLETE]` tag. Never remove the tag on your own. The owner must ask for it.
- The current modules **Aim Assist, Block Hit, Triggerbot, Scaffold, Auto Clicker, Snap Tap** are already implemented. They have no `[INCOMPLETE]` tag. Do not add the tag to them.
- Do not delete modules from `ROADMAP.md`. Do not duplicate module entries. Keep module names and categories.
- **Do not add a Right Clicker module.** Right click is the `Right Click` option inside AutoClicker.
- After a new module is implemented, keep its `[INCOMPLETE]` tag until the owner says to remove it.

## Search bar and module views

- The Click GUI has a search bar under the header. Click it and type to filter the current view by module name or id. Esc clears the text, Enter leaves the search box.
- Sidebar views: category tabs, **ALL** (all modules, header `ALL MODULES`), **ENABLED** (enabled toggle modules), **FAVORITES**, and **SETTINGS**. The search text filters the active view.

## Array list values and Scaffold

- Modules can add named live values with `Module.value(id, label, supplier)` (for example `auto_clicker` has `cps`). Chosen values save in config text `hud.arraylist.values.<moduleId>` as comma separated value ids. Several values show as `value1, value2` after the module name.
- Current array list values (owner's choices): AimAssist `strength` = the Smoothness value; AutoClicker `cps` = live CPS, `left_cps` and `right_cps` = min-max range like `10-20`; BlockHit `chance` = Chance with `%`; Scaffold `blocks` = block count, `mode` = `LEGIT`; Snap Tap `active` = `ACTIVE` or `INACTIVE`; Triggerbot = **nothing** (owner chose nothing); HitFlick `degrees` = the Angle with the degree sign (for example `90°`); AutoMace `hit` = last mace smash result (`HIT` or `MISS`); SpearLunge `lunge` = `LUNGE` right after a jab; PearlCatch `state` = `PEARL`, `CHARGE`, `AIM` or `DONE` while the sequence runs; Free Look `active` = `ACTIVE` while it runs; Free Cam `distance` = distance from the body to the camera like `4.2m`.
- **When you build a new module, always ask the owner what the array list must show for it (value and format, or nothing), then write the answer here.** Do not add a value on your own.
- Pending owner answer: `BackTrack`, `HandAura` and `CustomSky` have **no array list value** yet. Ask the owner before adding one.
- Sidebar sections come from `Category`. All sections stay listed even when they have no modules (they show `NO MODULES IN THIS SECTION`). `MACRO` is a new section, currently empty. Do not remove a section or add a new one without the owner asking.
- Triggerbot is a Combat module. It attacks via a real left-button press/release through `MouseAccessor` like AutoClicker. Options: Target Settings group, Randomization (NORMAL / EXTRA+), Extra Delay (-10..10 ticks, negative = early), Mouse Over Delay (ticks), Require Mouse Down, Ignore Activation Click, Air Crits, Shield Check, Select First Hit (`PlayerEntity#getLastAttacker`), Target Miss Chance, Early Hit Chance, Limit to Items + list. A valid mace smash (mace in hand, in air, fall distance > 1.5) skips cooldown and extra delay. BlockHit and Triggerbot hooks use the same `MinecraftClientMixin` frame hook; Triggerbot needs no extra mixin.
- Option groups use `Option.group(name)` and option visibility uses `Option.showWhen(optionId, values)`. `ClickGuiScreen` skips hidden options in layout and draw.
- `Option.multi(id, name, description, defaultChoices, choices...)` is a multi-select option. Selected choices are saved as a comma list in config text (`texts` map) like TEXT and NUMBER.
- Scaffold has one mode: legit (same behavior as LiquidBounce Eagle). It sneaks near block edges in all directions. It never places blocks and does not track block placement. Settings: Edge Distance Min/Max (random value after each sneak), Conditional, Conditions multi-select (Left, Right, Forwards, Backwards, HoldingBlocks, OnGround, Sneak), Pitch Min/Max, Block Count HUD (`hud.blockcount.*`). Sneak is forced through `KeyBindingMixin` (`Scaffold.isSneakForced`).

## Status

- HitFlick turns the real camera yaw for `flick_ticks` ticks (Flick Ticks, default 2) per flick and lets vanilla send the look in its normal movement packet, after the attack packet. No manual movement packets, no `lastYaw`/`lastPitch` writes. This keeps Matrix HITBOX and BADPACKETS (timer) clean. AutoMace aim does not write `lastYaw`/`lastPitch` either.
- HUD map texture uses `ctx.drawTexture(RenderPipelines.GUI_TEXTURED, MAP_ID, x, y, u, v, w, h, mapTexW, mapTexH)`; do not use `drawGuiTexture` for the dynamic map texture (it shows the purple-black missing sprite).
- HUD map: the whole picture fits inside the widget at Zoom 1 (shape kept, centred). Zoom above 1 pans to the player. A colour legend under the map shows one colour square and name per region, read from the map image centre of each cell when the map loads. Toggle `hud.map.legend`. The player marker uses the drawn width and height.
- `CameraMixin` (TAIL of `Camera.update`) sets the camera for Free Look and Free Cam through `@Shadow` copies of the protected `setRotation` and `setPos(double,double,double)` methods. Do not use an `@Invoker` with a method descriptor (like `@Invoker("setPos(DDD)V")`): the build tool does not remap that string, and the game crashes at mixin apply because the named method is not found in the intermediary class. `EntityMixin` (HEAD of `Entity.changeLookDirection`) takes mouse look for FreeCam/FreeLook and cancels the player turn. FreeCam suppresses the body movement keys through `KeyBindingMixin` and blocks attack/item use in `MinecraftClientMixin`. Free Cam wins over Free Look when both are on.
- PearlCatch (`module/PearlCatch.kt`) is pearl-first and uses its bind as the start key while it is on (like SpearLunge). Throws are right clicks through `MouseAccessor` (`MouseInput(GLFW_MOUSE_BUTTON_RIGHT, 0)`). Order: the pearl goes first (UPWARD: pitch −89.5 with your yaw; CURRENT: the look direction), then after `charge_delay` ticks the wind charge is aimed at the pearl's predicted position. Prediction: pearl P(t) = spawn + pearlV0 * S99(t) + (0, drop(t), 0) with drop(t) = -2.97 * (t - S99(t)); wind charge thrown at pearl age `delay` covers 1.5 * S95(t - delay) at pearl age t; err = max(0, dist - covered) must be ≤ 0.7. Physics constants (1.21.11 mapped jar): pearl drag 0.99, gravity 0.03, speed 1.5; wind charge drag 0.95, no gravity, speed 1.5. The pearl must never go after the wind charge. After the sequence the module restores the slot and stays on like SpearLunge; never call `m.setEnabled(false)` from DONE.
- BackTrack (`module/BackTrack.kt`) holds incoming position packets of the attacked player in `ClientPlayNetworkHandlerMixin.kt` (entity move, position, position sync) while the target moves away. Held packets apply after Latency in `BackTrack.onFrame`. The server box is drawn at the TAIL of `WorldRenderer.render` (`WorldRendererMixin.kt`) in view space through `NyxDraw.drawQuads`.
- Hand Aura (`module/HandAura.kt`) draws its particles at the TAIL of `HeldItemRenderer.renderFirstPersonItem` (`HeldItemRendererMixin.kt`) in the hand matrix space (transformed to view space with `entry.positionMatrix`). Custom Sky (`module/CustomSky.kt`) recolors `SkyRendering.renderTopSky` / `renderGlowingSky` color args, cancels `renderSun` / `renderMoon`, and draws the overlay at the TAIL of `renderTopSky` (`SkyRenderingMixin.kt`).
- Kotlin: the build uses `org.jetbrains.kotlin.jvm` 2.5.0 and `net.fabricmc:fabric-language-kotlin:1.14.4+kotlin.2.5.0`; `fabric.mod.json` depends on `fabric-language-kotlin`. Kotlin source is `src/main/kotlin/`. `NyxDraw` is the shared immediate draw helper (vertex buffer, render pass, `DEBUG_FILLED_BOX` for colors, `POSITION_TEX_COLOR_CELESTIAL` for textures).
- AutoMace adds `catch` toggle (crosshair must be on the target before a hit, like Triggerbot; with Catch on the mace is selected only when the hit can land, or earlier when the target holds up a shield) and `mace_type` value `NORMAL` (a mace with no Density and no Breach).

- Theme presets, glass blur and opacity.
- HUD rendering, HUD editor dragging and snapping.
- Custom UI sounds, hover sounds and the hover-sound coverage of every GUI element.
- Notifications (cards, sound, settings, HUD editor element) for module on/off, config, friends and errors.
- HitFlick (flick angle, chance, delay, randomize, strafe invert, select hits, Blink) and AutoMace (mace selection, aim, attack, Elytra swap, shield counters, failure notifications). Both keep their `[INCOMPLETE]` roadmap tag until the owner asks to remove it.
- BlockHit blocking.
- Friends and config profiles.
- Scaffold legit mode, Conditions multi-select, block count HUD and array list values.
- Triggerbot clicks, timing, target filters and the new array list values.
- SpearLunge, Scaffold bridge modes, the Scaffold crouch fix, the HitFlick fixing packets and the built-in Donut SMP region map with red dot, facing arrow and region label.
- Kotlin support (Kotlin 2.5.0 + fabric-language-kotlin), BackTrack, Hand Aura, Custom Sky, VISUALS category, PearlCatch pearl-first rewrite, HitFlick Flick Ticks, and the UI sound fix (`nyx:` prefix in `sounds.json`).
- All of these compile and build. None of them has been seen in a running game.
