# ModDev Toolkit

A Minecraft mod for mod developers and testers. Press F9 to open a radial menu and save what you see into a folder that AI agents can read: a screenshot, a world area, a mob, an interface, the log and the game state.

Reports go to `<game folder>/moddev_reports/`. Their layout is described in [AGENTS.md](core/src/main/resources/moddev_toolkit/AGENTS.md); the mod puts this file next to the reports.

## Staying out of the way of other mods

The mod is client-only. It has no mixins, blocks, items or network packets. It never writes to the world and never loads extra chunks. If someone else's block or mob fails while it is being saved, the failure is listed under `Not captured` and the rest of the report is still written.

## Layout

| Folder | Contents |
| --- | --- |
| `core/` | the report format in plain Java 8, without Minecraft |
| `versions/<version>/common/` | code for one game version |
| `versions/<version>/<loader>/` | the loader's entry point |
| `skills/mdtl/` | the skill for agents |

Each folder in `versions/` is a separate Gradle build, so a new game version cannot break the older ones. To add a loader, implement `Platform` and call `init`, `tick` and `keyInScreen` from `ModDevToolkit`.

Supported now: Minecraft 1.21.1 on NeoForge and Fabric.

## The skill

Copy `skills/mdtl` into `~/.claude/skills/` or into `.claude/skills/` of your mod project. Then `/mdtl check` handles every open report according to its note and tag, and `/mdtl check cascade_river_fix` handles one tag. The agent marks its work `fixed`; you confirm it in the game.

## Building

JDK 21 is required.

```
cd core && ./gradlew test
cd versions/1.21.1 && ./gradlew build
./gradlew build -Ploaders=neoforge
./gradlew :neoforge:runSmoke
```

`runSmoke` starts a real game, creates a world, presses F9, saves reports and quits. The log must contain `SMOKE RESULT: OK`.

## License

[MIT](LICENSE)
