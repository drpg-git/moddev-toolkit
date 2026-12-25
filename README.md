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
| `plugins/moddev-toolkit/` | the skill for agents, packed as a Claude Code plugin |

Each folder in `versions/` is a separate Gradle build, so a new game version cannot break the older ones. To add a loader, implement `Platform` and call `init`, `tick` and `keyInScreen` from `ModDevToolkit`.

Supported now: Minecraft 1.21.1 and 26.3 on NeoForge and Fabric.

## The skill

The mod works without it: drop the jar into `mods`, and any agent can follow the `AGENTS.md` next to the reports. The skill adds a command that handles every open report according to its note and tag.

**Claude Code**

```
/plugin marketplace add drpg-git/moddev-toolkit
/plugin install moddev-toolkit@moddev-toolkit
```

Then run one of these:

| Command | What it does |
| --- | --- |
| `/mdtl check` | handles all open reports |
| `/mdtl tag cascade_river_fix mob_ai` | handles the open reports of these tags, one tag or several |
| `/mdtl tag` | lists the tags and how many open reports each has |

If another command is already called `mdtl`, use the full name `/moddev-toolkit:mdtl check`.

**Codex**

```
$skill-installer install https://github.com/drpg-git/moddev-toolkit/tree/main/plugins/moddev-toolkit/skills/mdtl
```

Restart Codex, then run `$mdtl check` or `$mdtl tag cascade_river_fix`.

The report list in the game (F9, Reports) can copy a ready prompt for one report, a whole tag or all open reports. Paste it into any agent.

The agent marks its work `fixed`; you confirm it in the game.

## Building

JDK 21 is required for Minecraft 1.21.1 and JDK 25 for 26.3.

```
cd core && ./gradlew test
cd versions/1.21.1   # or versions/26.3
./gradlew build
./gradlew build -Ploaders=neoforge
./gradlew :neoforge:runSmoke
```

`runSmoke` starts a real game, creates a world, presses F9, saves reports and quits. The log must contain `SMOKE RESULT: OK`.

## License

[MIT](LICENSE)
