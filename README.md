# NYX Click GUI

A Fabric client mod for Minecraft **1.21.11** (Java 21). It adds a pixelated purple and black click GUI. New code is written in Kotlin.

## Features

- Opens and closes with **Right Alt** by default. It works while you play, not only in menus.
- Left sidebar with sections: **Combat, Movement, Render, Visuals, Utility, World, Inventory, Network, Minigames, Other, Macro, Donut SMP**, plus **ALL**, **ENABLED** and **FAVORITES**.
- **MACRO** is a new section for macro modules. It is empty for now.
- **Search bar** under the header: type to filter modules in the open section.
- Combat modules: **AimAssist**, **AutoClicker**, **BlockHit**, **Triggerbot**, **HitFlick**. Movement: **Snap Tap**. Utility: **Scaffold** (modes Legit, GodBridge, TellyBridge), **AutoMace**, **SpearLunge**, **PearlCatch**, **Free Look**, **Free Cam**. Network: **BackTrack**. Visuals: **Hand Aura**, **Custom Sky**. Modules have toggles, sliders, mode selectors, multi-select lists and text lists.
- **Settings** tab with a **Menu Key** row: click the key button, then press the new key or click a mouse button. **Reset** sets it back to Right Alt. Esc cancels while it waits for a key.
- Rounded glass window and panels, a profile card at the top of the sidebar, pixel icons for every section, a big page title with the search box on the right, rounded module cards, pill switches, soft sliders and rounded dropdowns. Text uses Minecraft's pixel font.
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

Scaffold has three modes. **LEGIT** (default) sneaks for you when you get close to the edge of a block, in all directions, so you do not fall off. It never places blocks. **GODBRIDGE** places blocks under your next step while you walk, so you can bridge without looking down. **TELLYBRIDGE** jumps for you while you move and places blocks under you in the air, so you can bridge fast. The two bridge modes hold blocks in your main hand or off hand; if neither hand has blocks, they pick the hotbar slot with the most blocks. Each placement is a normal block use on a real neighbour block through Minecraft's interaction manager, at most one block per tick.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Mode | LEGIT / GODBRIDGE / TELLYBRIDGE | LEGIT | LEGIT: sneak near edges. GODBRIDGE: place blocks under your next step while walking. TELLYBRIDGE: jump and place blocks under you. |
| Edge Distance Min | slider 0.01–1.3 | 0.4 | Smallest distance to the edge before Scaffold sneaks. Smaller lets you go further out. |
| Edge Distance Max | slider 0.01–1.3 | 0.6 | Largest distance to the edge before Scaffold sneaks. |
| Conditional | toggle | on | Only sneaks when the conditions below are true. Off = sneak at every edge. |
| Conditions | multi-select | OnGround | All selected conditions must be true: Left, Right, Forwards, Backwards (direction keys), HoldingBlocks (a block in your hand), OnGround (standing on the ground), Sneak (only while you hold sneak, and then stops sneaking away from the edge). Shown when Conditional is on. |
| Pitch Min | slider -90–90 deg | -90 deg | Only sneaks while you look within the Pitch range. Straight down = 90, straight up = -90. Shown when Conditional is on. |
| Pitch Max | slider -90–90 deg | 90 deg | Top of the pitch range. |
| Block Count | toggle | on | Show the block count HUD at the center of the screen. |

Scaffold picks a new random edge distance from the Min..Max range after each sneak. When you release the movement keys (for example S or W), Scaffold keeps the last walking direction, keeps checking the edge and stays crouched while you stand there. It stops crouching once you are away from the edge. The Block Count HUD counts placeable blocks in your inventory and off hand. It shows in HUD settings as **BLOCK COUNT** and can be moved in the HUD editor.

### Movement — Snap Tap

While two opposite keys are held, only the key pressed last moves you. Release it and the older key takes over again in the same frame. Nothing is sent to the server; the older binding is just reported as not pressed while the newer key is held.

| Setting | Type | Default | What it does |
|---------|------|---------|--------------|
| Left Right (A / D) | toggle | on | Snap tap for the A and D keys. |
| Forward Back (W / S) | toggle | off | Snap tap for the W and S keys. |

Sections with no modules show "NO MODULES IN THIS SECTION". MACRO has no modules yet.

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

### Combat — Triggerbot

Attacks for you when your crosshair is over a valid target. The click is a normal left-button press and release given to the vanilla mouse handler, so Minecraft handles reach, cooldown and packets as for a real click.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Target Players | toggle | on | Treat players as valid targets. |
| Target Mobs | toggle | on | Treat hostile mobs as valid targets. |
| Target Animals | toggle | off | Treat peaceful animals as valid targets. |
| Ignore Invisible | toggle | on | Ignore invisible targets. |
| Ignore Naked | toggle | off | Ignore targets with no armor. |
| Ignore Behind Walls | toggle | on | Ignore targets you cannot see. |
| Randomization | mode | NORMAL | NORMAL: uses the timing settings below. EXTRA+: adds a random wait of 0 to 2 ticks before each attack. |
| Extra Delay | slider -10–10 t | 0 t | Extra delay after the attack cooldown. Negative values attack before the cooldown is complete. A valid mace smash skips the cooldown and this delay. |
| Mouse Over Delay | slider 0–20 t | 0 t | How long your crosshair must stay over a valid target before attacking. |
| Require Mouse Down | toggle | off | Only works while you hold the attack button. |
| Ignore Activation Click | toggle | on | Ignores the click that turned Triggerbot on. |
| Air Crits | toggle | off | In the air, attack only when the hit will be a crit (you are falling). |
| Shield Check | toggle | on | Does not attack players who are blocking with a shield. |
| Select First Hit | toggle | off | Waits for the opponent to hit you before you attack them. |
| Target Miss Chance | slider 0–100 % | 0 % | Chance to attack when the attack is ready with no valid target, on purpose, so the attack misses. |
| Early Hit Chance | slider 0–100 % | 0 % | Chance to attack earlier than the cooldown is ready. |
| Limit to Items | toggle | off | Only attacks while you hold a listed item. Empty list = any item in hand. |
| Limit Items List | text | empty | Items Triggerbot attacks with. Same format as the AimAssist list above. |

### Combat — HitFlick

Flicks your real camera off the target and back during an attack. Works for manual clicks and for clicks from AutoClicker, Triggerbot or AutoMace, because all clicks go through the vanilla attack. The flick turns your camera by the Angle when the attack goes out, so the attack packet is sent with the look that points at the target (the hitbox check passes). The game then sends the flicked look itself in its normal movement packet at the end of the tick. The camera stays flicked for two ticks (about 100 ms), then returns to the old view. On 1.21.11 the vanilla attack returns false for entity hits, so the flick is never dropped by the attack result. The return runs in the frame loop and in the client tick loop, and the way back goes out in the next normal movement packet. HitFlick never sends a movement packet on its own and never sets `lastYaw` or `lastPitch`, so the movement packet rate stays at one per tick (the timer check stays clean).

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Target Players | toggle | on | Treat players as valid targets. |
| Target Mobs | toggle | on | Treat hostile mobs as valid targets. |
| Target Animals | toggle | off | Treat peaceful animals as valid targets. |
| Ignore Invisible | toggle | on | Ignore invisible targets. |
| Ignore Naked | toggle | off | Ignore targets with no armor. |
| Ignore Behind Walls | toggle | on | Ignore targets you cannot see. |
| Angle | slider 0–360 deg | 90 deg | Flick direction: 0 = no offset, 90 = right, 180 = toward the target, 270 = left. |
| Flick Ticks | slider 1–20 t | 2 t | How many client ticks the camera stays at the flick angle. While it stays, the game itself keeps sending the flicked look in its normal movement packets, after the attack packet. |
| Chance | slider 0–100 % | 100 % | Chance that HitFlick starts on a valid attack. |
| Flick Delay | slider 0–1000 ms | 100 ms | Minimum delay between HitFlick attempts. |
| Randomize Offset | toggle | off | Randomizes the Angle for each flick. |
| Randomize Offset | slider 0–180 deg | 10 deg | Max angle range around Angle. 10 means Angle plus or minus 5 degrees. Shown when Randomize Offset is on. |
| Strafe Invert | toggle | off | Flips the flick side when you strafe toward that side. |
| Select Hits | toggle | off | Only starts a flick when the target is vulnerable (not in damage immunity and not blocking). |
| Blink | toggle | off | Holds outgoing packets during the attack and sends them right after. |
| Limit to Items | toggle | off | Only flicks while you hold a listed item. Empty list = any item in hand. |
| Limit Items List | text | empty | Items HitFlick works with. Same format as the AimAssist list above. |

### Utility — AutoMace

Selects and swaps to an appropriate mace when attacking. While you fall for a mace smash it can aim at the nearest valid target, attack automatically, swap Elytra for a chestplate and counter shields. It needs a mace in your hotbar. Hotbar swaps change your selected slot, and the mace is only selected while you are close to the target (near its head). The aim moves smoothly with the real frame time. Hotbar swaps change your selected slot. Armor swaps use normal inventory clicks on your own inventory, one click per tick. Attacks are normal left-button clicks through the vanilla mouse handler, one click per charged cooldown and at most Max Clicks per fall.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Target Players | toggle | on | Treat players as valid targets. |
| Target Mobs | toggle | on | Treat hostile mobs as valid targets. |
| Target Animals | toggle | off | Treat peaceful animals as valid targets. |
| Ignore Invisible | toggle | on | Ignore invisible targets. |
| Ignore Naked | toggle | off | Ignore targets with no armor. |
| Ignore Behind Walls | toggle | on | Ignore targets you cannot see. |
| Aim | toggle | off | Aims at the nearest valid target while you fall for a smash. |
| Silent Aim | toggle | off | Turns your view only for the attack and puts it back after about two ticks. Your camera does not stay on the target. Shown when Aim is on. |
| Aim Speed | slider 1–100 % | 35 % | How fast the view closes the angle each rendered frame. Low = smooth, high = strong lock. The rate doubles while a smash is ready. Shown when Aim is on. |
| Aim Range | slider 1–6 m | 4.5 m | Max horizontal distance at which AutoMace looks for a target and swaps to a mace. |
| Attack | toggle | on | Attacks a valid mace target automatically while you fall. |
| Catch | toggle | off | Only hits when the hit can land: your crosshair must be on the target right now, like Triggerbot. With Catch on, the mace is only selected when the hit can land. The mace is selected earlier when the target holds up a shield, so the counter is ready. |
| Max Clicks | slider 1–10 | 3 | Most attacks in one fall. Each click waits for the full attack cooldown, so it never spams. |
| Extra Delay | slider -10–10 t | 0 t | Extra delay after the attack cooldown. Negative values attack early. The mace smash does not skip the cooldown. |
| Auto Unequip Elytra | toggle | off | Swaps your Elytra for a chestplate only while you dive at a target that is close and visible, so the fall counts as a mace smash. Swaps are spaced at least 15 ticks apart. |
| Re-equip Elytra | toggle | on | Puts the Elytra back on after you land. Shown when Auto Unequip Elytra is on. |
| Smash Only | toggle | off | Only swaps to a mace when the fall will count as a smash attack. |
| Minimum Fall Distance | slider 0–10 m | 1.5 m | Minimum distance you must fall before AutoMace activates. |
| Mace Selection | MANUAL / AUTO | MANUAL | MANUAL: uses a Density, Breach or normal mace from Mace Type. AUTO: picks the best mace for your fall distance and the target's armor; only Breach maces when you are not falling. |
| Mace Type | DENSITY / BREACH / NORMAL | DENSITY | Mace to use when Mace Selection is MANUAL. DENSITY wants a Density mace and is never selected while you are not falling. BREACH wants a Breach mace. NORMAL wants a plain mace with no Breach and no Density, and works while falling or not falling. |
| Counter Shields | toggle | off | Counters players who block with a shield. |
| Stun Slam | toggle | on | First hits with an axe to stun the shield, then hits with the mace after Stun Slam Delay. Needs the crosshair on the target and an axe in your hotbar. The click timer is cleared before each hit, so both hits go out on time. |
| Stun Slam Chance | slider 0–100 % | 50 % | Chance that the stun slam starts on a shielded target. |
| Stun Slam Delay | slider 0–20 t | 3 t | Delay in ticks between the axe hit and the mace hit. |
| Shield Drain | toggle | off | Repeatedly hits the shield with the mace while you fall. |
| Shield Drain CPS | slider 1–20 | 5 | How many times per second the shield is hit. |
| Notifications | toggle | on | Shows a notification when a smash or stun slam fails. |
| Limit to Items | toggle | off | Only works while you hold a listed item. Empty list = any item in hand. |
| Limit Items List | text | empty | Items AutoMace works with. Same format as the AimAssist list above. |

### Utility — SpearLunge

Swaps to a spear with the Lunge enchantment and jabs with it when the module bind is pressed and your attack cooldown is charged. The bind does not turn the module off while it is on: it is the jab key. Turn SpearLunge on and off in the Click GUI. The jab is a normal left-button click through the vanilla mouse handler, so Minecraft sends the real spear stab. SpearLunge is available on Minecraft 1.21.11 and later.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Return to Last Slot | toggle | on | Swaps back to the slot you were holding before the lunge. |
| Return Delay | slider 0–40 t | 10 t | Delay before swapping back, in ticks. Shown when Return to Last Slot is on. |

The module picks the spear with the highest Lunge level in your hotbar. A plain spear without Lunge is ignored. If the cooldown is not charged, the bind press does nothing. Array list value **SPEARLUNGE // LUNGE** shows `LUNGE` right after a lunge.

### Utility — PearlCatch

Throws an ender pearl first, then a wind charge that meets the pearl in the air and gets caught by it, so the pearl is redirected. Press the module bind while PearlCatch is on to start. The bind does not turn the module off while it is on: it is the start key, like SpearLunge. Turn PearlCatch on and off in the Click GUI. An ender pearl and a wind charge must both be in your hotbar. Nothing is thrown if a catch is unlikely. After the sequence, PearlCatch restores your original hotbar slot and stays on. Press the bind again to run it again. Each throw is a normal right click through the vanilla mouse handler.

Pearl first, wind charge second. The pearl flies with the real game physics (speed 1.5, drag 0.99, gravity 0.03). After Charge Delay ticks PearlCatch predicts where the pearl will be (wind charge: speed 1.5, drag 0.95, no gravity) and aims the wind charge at that point, so the wind charge catches the pearl from behind. The path is checked for blocks before the pearl is thrown.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Aim Mode | UPWARD / CURRENT | UPWARD | UPWARD: throws the pearl straight up, then aims the wind charge at the pearl. CURRENT: throws the pearl in the direction you are looking, then aims the wind charge at the pearl. |
| Aim Speed | slider 1–100 % | 35 % | How quickly PearlCatch turns your view to the throw. Low = slow, high = fast. |
| Silent Aim | toggle | off | Turns your view only for the throw and puts it back after. Your camera does not stay on the aim. |
| Charge Delay | slider 0–20 t | 6 t | How many ticks PearlCatch waits after throwing the pearl before throwing the wind charge. |
| Notifications | toggle | on | Shows a notification when a catch fails. |

Array list value **PEARLCATCH // STATE** shows `PEARL`, `CHARGE`, `AIM` or `DONE` while the sequence runs.

### Utility — Free Look

Lets you look around with the mouse while your body keeps the look it had when you turned Free Look on. Movement still follows the body. The mouse look goes to the camera angles of the module, so your real yaw and pitch do not change and the server sees the same look. Turn Free Look off to look with your body again. Attacks and item use follow the camera direction, so turn Free Look off to fight. Array list value **FREE LOOK // ACTIVE** shows `ACTIVE` while the module runs.

### Utility — Free Cam

Detaches the camera from your body. The movement keys, Space and Shift move the camera and the mouse turns it. Your body stays still: the movement keys are reported as not pressed, and the mouse look goes to the camera. Attacks and item use are blocked while the camera is away from your body. The camera stays within 64 blocks of your body. Turn Free Cam off to go back to your body.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Speed | slider 1–40 m/s | 12 m/s | Camera move speed in blocks per second. |

Array list value **FREE CAM // DISTANCE** shows the distance from your body to the camera, for example `4.2m`.

### Network — BackTrack

Delays the position updates of a player you attack while they move away, so your client keeps seeing the older server-side position. The hold starts by itself when you attack a target: the target must be inside Target Distance, moving away from you and attacked recently. The held position packets are applied after Latency, so the game goes on normally. A Cooldown blocks a new hold for a while after the last hold ended. BackTrack sends nothing to the server.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Latency | slider 0–1000 ms | 100 ms | How long the position updates are delayed. |
| Target Distance | slider 1–20 m | 8 m | Maximum distance to the target for the hold to start. |
| Cooldown | slider 0–30 s | 5 s | Seconds to wait before BackTrack can hold again after the last hold ended. |
| Render Server Pos | toggle | on | Draws a box at the delayed server-side position while updates are held. |
| Color | text | #55FFFF | Box color as hex. `#RRGGBB` or `#AARRGGBB`. |

### Visuals — Hand Aura

Glowing particles around your first person hands. They are drawn in the hand's own matrix space at the end of the vanilla first person item render, so they follow the hands through swings and use animations.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Style | DEFAULT / FLAME / ELECTRIC / MAGIC / PULSE / NEBULA | DEFAULT | DEFAULT: soft orbit. FLAME: fast rising warm sparks. ELECTRIC: jittering blue white. MAGIC: slow purple spiral. PULSE: breathing light. NEBULA: slow drifting mixed hues. |
| Hands | BOTH / LEFT / RIGHT | BOTH | Which hands get the aura. |
| Count | slider 1–64 | 24 | How many particles orbit each hand. |
| Spread | slider 0.05–1 | 0.5 | How far the particles float from the hand. |
| Size | slider 0.01–1 | 0.2 | Particle size. |
| Speed | slider 1–100 % | 35 % | How fast the particles move. |
| Opacity | slider 0–100 % | 80 % | Particle brightness. 0 = invisible. |
| Rainbow | toggle | on | Cycles the hue over time instead of using Color. |
| Color | text | #7F5FFF | Particle color as hex, used when Rainbow is off. |

### Visuals — Custom Sky

Recolors the sky dome and the horizon, hides the sun or the moon, and draws a texture from `config/nyx/sky/` over the sky. The overlay is sky aligned: it turns with the sky like the vanilla sun. Put PNG files in `config/nyx/sky/`. With an empty Overlay Texture name, the first PNG in the folder is used.

| Setting | type | default | Meaning |
| --- | --- | --- | --- |
| Sky Mode | OFF / COLOR / GRADIENT / SUNSET / NIGHT / NEBULA / GALAXY | OFF | OFF: vanilla sky. COLOR: one color. GRADIENT: Sky Color towards Horizon Color. SUNSET: warm colors that follow the day. NIGHT: dark night sky. NEBULA and GALAXY: slow hue cycles. |
| Sky Color | text | #3C6EF0 | Sky color as hex. |
| Horizon Color | text | #BFD8FF | Horizon color for GRADIENT mode, as hex. |
| Hide Sun | toggle | off | The vanilla sun does not draw. |
| Hide Moon | toggle | off | The vanilla moon does not draw. |
| Sky Overlay | toggle | off | Draws a texture from `config/nyx/sky/` over the sky. |
| Overlay Texture | text | empty | File name in `config/nyx/sky/`, for example `sky.png`. Empty = the first PNG in the folder. |
| Overlay Opacity | slider 0–100 % | 100 % | How visible the overlay is. |
| Overlay Size | slider 1–100 | 10 | How large the overlay is, in blocks. |
| Overlay Spin | slider 0–360 | 30 | Degrees per minute that the overlay turns with the sky. 0 = fixed. |

### Other GUI additions

- **Module keybinds**: right-click a module card to open its settings. The **KEYBIND** row is at the bottom of the card. Click it, then press a key to bind. You can also click a mouse button: left, right, middle (the scroll wheel click) and side buttons 4 to 8. Click the row again or press Esc to cancel on the binding screen. Right-click the row or press Backspace/Delete while listening to clear it. Bound keys and mouse buttons turn the module on and off in game. Keybinds save in `config/nyx.json` under `moduleKeys`.
- **Search bar**: click the box under the header and type to filter modules. Esc clears the text, Enter leaves the box. Click the X to clear.
- **ALL** sidebar section: shows every module (header **ALL MODULES**). **ENABLED** shows the modules that are on. Both work with the search bar.
- **MACRO** sidebar section: for macro modules. It has no modules yet and shows **NO MODULES IN THIS SECTION**.
- **DONUT SMP** sidebar section.
- **FAVORITES** sidebar section: middle-click a module card to add or remove it. A favorite card shows a small accent dot.
- **UI SOUNDS** toggle in Settings > GENERAL (on by default): custom NYX sounds for hover, click, toggle on/off, favorite, menu open/close, scroll, slider, typing, wrong input and notifications. The sound files are `assets/nyx/sounds/ui/*.ogg` and `assets/nyx/sounds.json`. The sound events are registered when the client starts, so the game can resolve every sound.
- **Notifications**: NYX shows a HUD notification card with the custom notify chime. Notifications appear for module on/off (click or keybind), config save/load, friend add/remove, wrong input and AutoMace smash or stun slam failures. Settings are in **Settings > HUD > NOTIFICATIONS**: show, show time in seconds, notification sound, background, border and title color HEX. All notices play the notify sound when the notification sound is on and UI SOUNDS is on. The `NOTIFICATIONS` HUD element can be moved in the HUD editor.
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
- The Default preset keeps the NYX purple and dark colors on top of the rounded glass layout.

## HUD

Open **Settings > HUD**. All HUD state saves in `config/nyx.json`.

- **HUD ENABLED**, **GLOBAL SCALE**, **GLOBAL OPACITY**, **ELEMENT SPACING**.
- Expandable sections: **FPS COUNTER** (show, format `FPS: 240` / `240 FPS` / `240`, update interval in frames, background, border, HEX color override), **PING COUNTER** (show, label, background, border, HEX color override), **ARRAY LIST** (show, alignment, text size, item gap, padding, animation speed, background, border, suffix, per-module values, category colors, HEX color override), **DONUT SMP REGION MAP** (show, size, zoom, opacity, rounded corners, border, HEX color), **BLOCK COUNT** (show, background, border, HEX color), **NOTIFICATIONS** (show, show time in seconds, notification sound, background, border, title HEX color).
- **ARRAY LIST VALUES**: click a module value toggle to add it to that module's array list row. Add several values and they show together as `value1, value2`. Values save in config text `hud.arraylist.values.<module>`. Available values: `AIMASSIST // STRENGTH` (the Smoothness value), `AUTOCLICKER // CPS` (live rate), `AUTOCLICKER // LEFT CPS` and `RIGHT CPS` (the min-max range, for example `10-20`), `BLOCKHIT // CHANCE`, `SCAFFOLD // BLOCKS`, `SCAFFOLD // MODE` (shows `LEGIT`, `GODBRIDGE` or `TELLYBRIDGE`), `SNAP TAP // ACTIVE` (shows `ACTIVE` or `INACTIVE`), `HITFLICK // DEGREES` (the Angle, for example `90°`), `AUTOMACE // HIT` (last mace smash result: `HIT` or `MISS`), `SPEARLUNGE // LUNGE` (shows `LUNGE` right after a lunge), `PEARLCATCH // STATE` (shows `PEARL`, `CHARGE`, `AIM` or `DONE`), `FREE LOOK // ACTIVE` (shows `ACTIVE` while it runs), `FREE CAM // DISTANCE` (distance from your body to the camera, for example `4.2m`). Triggerbot, BackTrack, Hand Aura and Custom Sky have no array list value.
- **HUD EDITOR** button opens grid edit mode: drag any element on the grid (including NOTIFICATIONS), drag the map corner handle to resize, right click an element to reset its position, click **GRID SNAP** in the header or press **G** to toggle snap to grid, **R** resets all positions, **F5** reloads the map image, **Esc** returns to Settings > HUD. Positions clamp to the screen and snap to the screen center when close.
- FPS comes from Minecraft's own FPS counter. Ping comes from the server player list entry; singleplayer shows `--` and a missing connection shows `N/A`.
- **Donut SMP region map**: NYX includes a built-in region map image (`assets/nyx/textures/hud/donut_map.png`). It shows the 9 x 9 DonutSMP region grid (region numbers, 50,000 blocks per region) for the Overworld border from -225,000 to 225,000 on X and Z. A red dot marks where you are, and a red arrow with a white edge shows which way you are facing (north is up). A label at the bottom of the map shows your region, for example `REGION 14 - NA WEST`. The region numbers and names are the real DonutSMP Overworld regions, the same 9 x 9 shard grid used by the server's region map. The default world bounds are `-225000,225000,-225000,225000`; config text `hud.map.cal` as `minX,maxX,minZ,maxZ` overrides them for another image. When zoom is above 1, the map pans so your dot stays in the middle. Put your own map at `config/nyx/donut_map.png` to override the built-in image.

## Controls

- **Right Alt** (or your bound key or mouse button): open / close the GUI
- **Esc**: close the GUI, or cancel key binding
- **Left click a module card**: turn the module on or off
- **Right click a module card**: open or close its settings
- **Module keybind**: click the KEYBIND row in an expanded module card, then press a key or click a mouse button (left, right, middle, side buttons 4 to 8). It toggles the module in game. For SpearLunge it is the jab button while the module is on.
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
3. Put [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) for 1.21.11 in your `mods` folder. NYX needs it to run.
4. Put `nyx-1.0.0.jar` in your `mods` folder.
5. Start the game and press **Right Alt**.
