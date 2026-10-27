# Repository Guidelines

## Project Structure & Module Organization

This is a Java Swing game. `src/Main/` contains the entry point (`Main.java`), game loop, and input handlers. `src/entity/Player.java` contains the player; `src/entity/weapons/` contains `Bow` and its `Weapon` base class. Keep each class in the directory matching its declared package. `res/` holds game sprites; `test/` holds plain Java checks. `Ninja Adventure - Asset Pack/` is the upstream art and audio collection; keep its `LICENSE.txt` with those assets. `fileloi/` contains project notes. No build tool is configured.

## Build, Test, and Development Commands

Run these PowerShell commands from the repository root with a JDK installed:

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem src -Recurse -Filter *.java).FullName
java -cp "out;res" Main.Main
javac -encoding UTF-8 -cp "out;res" -d out (Get-ChildItem test -Recurse -Filter *.java).FullName
java -cp "out;res" S2GameTest
```

The first command compiles sources into the ignored `out/` directory; the second launches the game. The last two compile and run the S2 checks. Run from the root with `res/` on the classpath so sprites load.

## Coding Style & Naming Conventions

Use four spaces for indentation and follow the existing Java brace style. Name classes in `PascalCase`, methods and fields in `camelCase`, and constants in `UPPER_SNAKE_CASE`. Match the existing package names exactly, including the capitalized `Main` package. Use explicit imports and keep image paths consistent with the case of files in `res/`. No formatter or linter is configured; keep changes consistent with nearby code.

## Testing Guidelines

No test framework or coverage threshold is configured. `test/S2GameTest.java` checks movement, animation, focus handling, and bow facing. Compile and run it before submitting changes, then launch the game to inspect affected visuals and input manually. Name new test classes `*Test.java`.

## Commit & Pull Request Guidelines

Recent commits use short Vietnamese descriptions of the change, without a formal prefix. Keep commit subjects concise and specific. In pull requests, summarize the behavior changed, list manual checks performed, and link any relevant issue. Include a screenshot or short recording for visible gameplay or asset changes, and note any new asset license requirements.
