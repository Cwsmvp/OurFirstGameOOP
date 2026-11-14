# OurFirstGameOOP

A Java Swing/AWT top-down 2D action game. It uses only the JDK; there is no Gradle, Maven, or game-engine dependency.

## Runtime structure

```text
Main.GamePanel
  ├── fixed-step game loop and input handlers
  ├── entity.Player (movement, facing, character animation)
  ├── map.GameMap (five procedural levels, terrain collision, map art)
  └── state.PlayState
       ├── camera, MapHooks, room monsters, hazards, portals and minimap
       ├── WeaponManager (catalog, selected weapon, input, update, render)
       ├── CombatContext / Wielder adapter
       ├── live monsters as CombatTarget and EffectManager
       └── CombatHud

WeaponCatalog → weapon classes configured in res/data/weapons/*.properties
Weapon → three Skill objects (basic attack, Q, R)
Skill → READY / WINDUP / ACTIVE / RECOVERY / COOLDOWN lifecycle
```

`Player` does not create, select, or draw weapons. `WeaponManager` owns the selected weapon and forwards cast input, held basic attacks, update/render passes, pause, and debug energy fill. Weapon classes receive a read-only `Wielder` and the combat/effect services through `CombatContext`. Skills may be inner classes of their weapon when they need its private state; the shared `Skill` class owns timing and lifecycle transitions.

`src/entity/combat/` contains hitbox shapes, damage/status types, projectiles, effect pooling, the `CombatTarget` interface, and wielder/control interfaces. Live monsters implement `CombatTarget`, so weapon hitboxes and projectiles can damage them. The old `TargetDummy` remains as an unused development class. `CombatHud` uses `res/ui/` sprites for the skill hub, player health, and ultimate energy bars. `WeaponResources` centralizes property parsing and classpath/`res/` image loading. Runtime data and assets are under `res/`; upstream `Ninja Adventure - Asset Pack/` retains its `LICENSE.txt`.

`GamePanel.startGame()` creates a fresh map and places the player's centre at its lobby spawn. `PlayState` follows the player with a camera and supplies map collision and destructible cover to weapons through `CombatContext.Terrain`. Pointer input is converted from screen to world coordinates; `Wielder.aimX/aimY` are world positions. Walking, knockback and skill movement all use the player's movement resolver, and monsters query the same terrain through `GamePanel.isSolidAt`.

Entering a combat room spawns the monster type chosen in settings: one in a small room, two in a medium room, three in a large room, and one boss. Rooms clear only after their monsters die. The last level's boss has three waves, one per phase. Defeating a boss opens its portal to the next level; the final portal completes the run. Map explosions, slow and poison affect the player and monsters through `MapHooks`. Map art is generated in Java and requires no additional image assets.

## Current weapons and controls

Configured slots currently contain Bow, Dagger, Sword, Ruyi Staff, Guan Dao, Calligraphy Brush, and Katana. The game opens with Bow selected.

- WASD or arrow keys: move
- Hold left mouse button: repeat the current weapon's basic attack at its own cooldown
- Q: weapon skill; R: ultimate
- E: tương tác với môi trường (mở Bảo Rương khi dọn phòng, uống Nước Suối Thần, cầu nguyện Đài Chiến Thần)
- 1–7: select weapon
- F3: show hitbox/aim debug
- F4: hồi đầy năng lượng chiêu cuối (Ulti), kỹ năng, máu và giáp
- F5: tiêu diệt toàn bộ quái vật trong phòng hiện tại
- Ctrl + Shift + 1/2/3/4/5: chuyển nhanh sang Màn 1, 2, 3, 4, 5 tương ứng
- M: bật / tắt xem bản đồ toàn cảnh lớn (hiển thị cả vị trí Rương báu và Suối/Đài tế)
- Esc: pause

Monsters in normal rooms feature Danmaku/Bullet-Hell attacks (Soul Knight & Touhou style) scaled across 5 levels (from single aimed orbs to full 360-degree rings, spirals, bouncing ice shards, and chaotic firestorms). Monsters display a charging telegraph ring 0.45s before firing. Melee weapon swings (Sword, Katana, Guan Dao, Ruyi Staff, Brush) slice and destroy enemy bullets on contact.

Monsters in the play state are targetable by weapon attacks, selected by proximity to the cursor. Brush Q fully blocks incoming damage while active, and its ultimate roots the captured target for the cage duration. Player health and shield are shown at the upper left, with ultimate energy directly below.

## Build and run

Run from the repository root in PowerShell with a JDK installed:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1
```

This compiles `src/` into ignored `out/` and starts `Main.Main` with `res/` on the classpath. To compile without starting the window:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1 -BuildOnly
```

If script execution is already allowed, `.\run.ps1` and `.\run.ps1 -BuildOnly` are the short forms. After building, run the plain Java map integration check without opening a window:

```powershell
javac -encoding UTF-8 -cp 'out;res' -d out test/MapIntegrationCheck.java
java '-Djava.awt.headless=true' -cp 'out;res' MapIntegrationCheck
```

It checks spawn/collision, camera aiming, projectiles and cover, room clearing, pause, five-level portal progression, the final boss's three phases, and a fresh restart. Screenshots are saved under ignored `out/map-level-1.png` through `out/map-level-5.png`.

## Adding a weapon or skill

1. Add a class under `src/entity/weapons/` that extends `Weapon`.
2. Create its three `Skill` objects and return them in slot order: basic attack at index 0, Q at index 1, R at index 2. Keep weapon-only animation and combat state inside that weapon/skill.
3. Add `res/data/weapons/<weapon>.properties` with a fully qualified `weapon.class`, a unique `weapon.slot` from 1–9, `weapon.name`, sprite paths, and that weapon's tuning keys. Put images under `res/Weapons/<Name>/`.
4. `WeaponCatalog` loads configured classes at startup. A duplicate or invalid slot is logged and skipped. No `Player` or `GamePanel` weapon branch is needed.

A new skill extends `entity.skill.Skill`, defines its timing/cooldown/energy cost, and implements the lifecycle hooks it needs. Use `Wielder` for position/aim and `CombatContext` for damage, hitboxes, status, effects, and controlled player actions. Add tuning to the weapon properties file and read it with `WeaponResources.number` through the weapon's helper.

## Engineering notes

- `GamePanel` currently updates at a fixed 60 Hz; skill and effect lifetimes use delta time. Preserve the fixed loop and current input bindings during weapon refactors.
- Keep asset reads out of update/render paths. Weapon constructors load their configured images once.
- `CombatContext` caches the target list and is reused by `PlayState`. `EffectManager` reuses alpha composites and pools particles; it creates new particles when the pool is exhausted.
- No broad enemy framework, new weapon, new dependency, or unrelated menu/settings/pause changes are part of the current weapon/skill scope.
