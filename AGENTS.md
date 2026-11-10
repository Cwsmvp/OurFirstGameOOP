# Repository Guidelines

## Project Structure & Module Organization

This is a pure Java Swing/AWT game with no build tool. `src/Main/` contains the launcher, fixed-step game loop, and input handlers. `src/entity/Player.java` owns movement, facing, and character animation; it must not instantiate or render weapons. `src/state/PlayState.java` connects player/combat state to `entity.weapons.WeaponManager` and connects `map.GameMap` through `MapHooks`. `src/map/` owns procedural levels, terrain collision, map rendering, fog, minimap, and map hazards; camera and room monster lifecycle belong to `PlayState`. `src/entity/weapons/` contains `Weapon`, `WeaponManager`, `WeaponCatalog`, `WeaponResources`, and per-weapon classes. `src/entity/skill/Skill.java` owns shared skill timing/state; weapon-specific skills may remain inner classes when they use their weapon's private state. `src/entity/combat/` contains hitboxes, damage/status, projectile, effect, wielder interfaces, and the target dummy. `res/data/weapons/*.properties` configures weapon class/slot/name and tuning; sprites and effects live under `res/Weapons/`. Plain Java integration checks live under `test/`. `Ninja Adventure - Asset Pack/` is upstream art/audio; retain its `LICENSE.txt`.

## Build, Test, and Development Commands

Run from the repository root with a JDK installed. `run.ps1` compiles all Java sources and starts the game; `-BuildOnly` compiles without opening the window:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1 -BuildOnly
```

If the local PowerShell execution policy permits it, `.\run.ps1` is equivalent to the first command. Builds go to ignored `out/`; launch from the repository root so `res/` can load sprites and weapon properties.

## Coding Style & Naming Conventions

Use four spaces for indentation and follow the existing Java brace style. Name classes in `PascalCase`, methods and fields in `camelCase`, and constants in `UPPER_SNAKE_CASE`. Match package names exactly, including capitalized `Main`. Use explicit imports and match `res/` path casing. Keep weapon input/update/draw flow in `WeaponManager`; weapons should consume `Wielder` and `CombatContext`, not reach into `Player` or `GamePanel`. Add a weapon by implementing `Weapon` and adding a `res/data/weapons/*.properties` entry with a unique slot; do not add another per-weapon branch to `Player` or `GamePanel`. Preserve existing controls and timing unless a behavior change is explicitly requested or fixes a documented bug. No formatter or linter is configured.

## Testing Guidelines

No test framework is configured. Verify source changes by running `run.ps1`. Run the plain Java map integration check after building:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1 -BuildOnly
javac -encoding UTF-8 -cp 'out;res' -d out test/MapIntegrationCheck.java
java '-Djava.awt.headless=true' -cp 'out;res' MapIntegrationCheck
```

The check runs on the Swing thread without opening a window. It covers player spawn and collision, camera aim, fast projectiles hitting cover, room combat and pause, all five levels, final boss phases, portals, and restarting. It writes gameplay screenshots to ignored `out/map-level-1.png` through `out/map-level-5.png`.

## Commit & Pull Request Guidelines

Recent commits use short Vietnamese descriptions of the change, without a formal prefix. Keep commit subjects concise and specific. In pull requests, summarize the behavior changed, list manual checks performed, and link any relevant issue. Include a screenshot or short recording for visible gameplay or asset changes, and note any new asset license requirements.
