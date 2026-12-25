# ModDev Toolkit

A Minecraft mod for mod developers and testers. Press F9 to open a radial menu and save what you see into a folder that AI agents can read: a screenshot, a world area, a mob, an interface, the log and the game state.

Reports go to `<game folder>/moddev_reports/`. Their layout is described in [AGENTS.md](core/src/main/resources/moddev_toolkit/AGENTS.md); the mod puts this file next to the reports.

## Staying out of the way of other mods

The mod is client-only. It has no mixins, blocks, items or network packets. It never writes to the world and never loads extra chunks. If someone else's block or mob fails while it is being saved, the failure is listed under `Not captured` and the rest of the report is still written.

## Which file to install

Take the jar whose name ends with the version from the first column. One jar serves every game version in its row.

| Jar | Minecraft | Loaders |
| --- | --- | --- |
| `1.20.1` | 1.20.1 | Forge, Fabric; NeoForge 1.20.1 loads the Forge jar |
| `1.20.2` | 1.20.2 | NeoForge, Forge, Fabric |
| `1.20.4` | 1.20.3, 1.20.4 | NeoForge, Forge, Fabric |
| `1.20.6` | 1.20.5, 1.20.6 | NeoForge, Forge, Fabric |
| `1.21.1` | 1.21, 1.21.1 | NeoForge, Forge, Fabric |
| `1.21.3` | 1.21.2, 1.21.3 | NeoForge, Forge, Fabric |
| `1.21.4` | 1.21.4 | NeoForge, Forge, Fabric |
| `1.21.5` | 1.21.5 | NeoForge, Forge, Fabric |
| `1.21.8` | 1.21.6, 1.21.7, 1.21.8 | NeoForge, Forge, Fabric |
| `1.21.10` | 1.21.9, 1.21.10 | NeoForge, Forge, Fabric |
| `1.21.11` | 1.21.11 | NeoForge, Forge, Fabric |
| `26.1.2` | 26.1, 26.1.1, 26.1.2 | NeoForge, Forge, Fabric |
| `26.2` | 26.2 | NeoForge, Forge, Fabric |
| `26.3` | 26.3 | NeoForge, Forge, Fabric |
| `26.4.1` | 26.4, 26.4.1 | NeoForge, Forge, Fabric |

Fabric also needs Fabric API.

## Layout

| Folder | Contents |
| --- | --- |
| `core/` | the report format in plain Java 8, without Minecraft |
| `versions/src/common/` | the mod itself, one source for all game versions |
| `versions/src/<loader>/` | the loader's entry point |
| `versions/src/smoke*/` | the test that drives a real game |
| `versions/<version>/gradle.properties` | loader versions and the game versions the jar accepts |
| `plugins/moddev-toolkit/` | the skill for agents, packed as a Claude Code plugin |

The source is written for the newest game. The build turns it into the source for an older one in two ways:

- `versions/src/renames.txt` lists plain renames, such as `Identifier` to `ResourceLocation` before 1.21.11.
- Anything bigger sits next to the current code and is switched by comments:

```java
//#if MC >= 1.21.9
return super.keyPressed(event);
//#else
//$$ return super.keyPressed(key, scan, modifiers);
//#endif
```

The result is in `versions/<version>/<loader>/build/sources/`. To add a game version, create its folder with a `gradle.properties`, build it and fix what no longer compiles. To add a loader, implement `Platform` and call `init`, `tick` and `keyInScreen` from `ModDevToolkit`.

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

With **Split chats by tag** turned on (F9, Settings), the prompt for all open reports and `/mdtl check` give every tag its own chat; the original chat only starts and coordinates them. It is off by default. The **Master prompt** next to it holds your instructions for every task: they are added to every copied prompt, and the skill follows them too.

The agent marks its work `fixed`; you confirm it in the game.

## Building

Run Gradle on JDK 25. The games need JDK 17, 21 or 25; Gradle downloads the missing ones.

One Gradle project builds every jar and puts it into `dist/`:

```
cd versions
./gradlew build                                    # all versions and loaders
./gradlew build -Pmc=1.21.1                        # all loaders of one game version
./gradlew build -Pmc=1.21.1,26.3 -Ploaders=neoforge
```

The first full build downloads and prepares 15 games and takes hours. Forge is the slowest, because its games are decompiled.

Tests:

```
cd core && ./gradlew test
cd versions && ./gradlew :1.21.1:neoforge:runSmoke -Pmc=1.21.1 -Ploaders=neoforge
```

`runSmoke` starts a real game, creates a world, presses F9, saves reports and quits. The log must contain `SMOKE RESULT: OK`. It never holds the mouse, but it uses the clipboard; set `SMOKE_NO_CLIPBOARD=1` to leave that alone.

## License

[MIT](LICENSE)
