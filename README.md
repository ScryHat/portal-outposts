# Portal Outposts

A mod for Minecraft 26.1 to 26.4, patches included, on **Fabric** and **NeoForge**, built from one codebase with
[Architectury](https://docs.architectury.dev/) (build tooling only: players don't need Architectury API).

## What it does
Repair a ruined portal in the Overworld, light it and step through: on the other side, piglins may have built an outpost
around your way home. It can be anything from some rubble with a single guard to a citadel with 22 of them.

- **24 outposts on 10 levels:** camps, watchposts, a ring fort, a hoglin pen, a ziggurat and more. Which one you get is
  random. If a big one doesn't fit the terrain, a smaller one is built.
- **Guards:** gold armor calms the piglins, but not the brutes that join them from level 4. They hold still for the
  first 4 seconds after you arrive, unless you attack, and they don't follow you home through the portal.
- **Loot:** outposts from level 3 up have chests, with better loot in the bigger ones.
- **It gets harder over time:** by default there are no outposts for the first five days, and the biggest ones can show
  up from day 100. Three other [modes](https://github.com/ScryHat/portal-outposts#modes) change that.
- **Yours to adjust:** game rules set the mode, the highest level and the pace, and a config file sets the guards,
  chests and loot of each design.

Only new portals get an outpost, and only on natural Nether ground, so your builds and the fortresses are safe.

### Modes
The mode decides the highest level a new portal can get. Set it with `/gamerule portaloutposts:mode <number>`:

| Mode | | Highest level |
|---|---|---|
| `1` | World age (default) | No outposts until day 5. Then level 1, rising evenly to 10 on day 100. |
| `2` | Distance | One level per 500 blocks between the ruined portal and the world spawn, up to 10 from 5,000 blocks. |
| `3` | Outposts found | 1 for your first outpost, and one more for each you find. Every player has their own count. |
| `4` | Chaos | 10 from the start. |

### Chances
Each new portal gets a random design up to that highest level, or sometimes none. Bigger ones are a bit less likely,
except in chaos mode, where every design has the same chance:

| Highest level | Just the portal | Levels 1–3 | Levels 4–6 | Levels 7–10 |
|---|---|---|---|---|
| 1 (day 5 in mode 1) | 50% | 50% | | |
| 3 (day 30) | 10% | 90% | | |
| 5 (day 50) | 6% | 56% | 38% | |
| 10 (day 100) | 5% | 45% | 37.5% | 12.5% |
| Chaos | 4% | 36% | 40% | 20% |

At level 10, that makes a citadel 2.5% of new portals, or 4% in chaos mode. These are the chances before checking the
terrain, so in practice small ones are a bit more common.

### Commands
The mod is controlled with game rules. Changing them needs cheats or operator rights, and only affects new portals.

| Command | Default | |
|---|---|---|
| `/gamerule portaloutposts:mode` | `1` | The mode, from `1` to `4`. |
| `/gamerule portaloutposts:max_level` | `10` | The highest level in any mode. `0` turns outposts off. |
| `/gamerule portaloutposts:days_to_max_level` | `100` | Mode 1: the day level 10 is added. The first 5% of that time has no outposts. |
| `/gamerule portaloutposts:blocks_per_level` | `500` | Mode 2: how many blocks further away each level starts. |
| `/gamerule portaloutposts:ruined_portals_only` | `true` | `false` lets any portal lit in the Overworld lead to an outpost. |

Add a value to change a rule, such as `/gamerule portaloutposts:max_level 6`, or leave it out to see the current one.

### Optional mods
It goes well with two other mods: [Travel](https://github.com/ScryHat/travel) makes ruined
portals the only ones that can be lit by default, and with
[Lockbox](https://github.com/ScryHat/scryhat-mc-mods/tree/main/mods/lockbox) some of the chests are locked.

The [full README](https://github.com/ScryHat/portal-outposts#what-it-changes) has every design, game rule and setting.

## What it changes
Repaired ruined portals in the Overworld lead to a hostile outpost. In vanilla, the first trip through a portal creates
one in the Nether, if there is none nearby to lead to. When that trip starts at a ruined portal, this mod builds a
random outpost around the new portal at that moment, guarded by piglins. Gold armor calms the piglins, but not the
brutes. The guards don't follow anyone through the portal.

The guards of a new outpost stand still until 4 seconds after the first player has arrived and finished loading, unless
one of them is attacked first.

| Level | Designs | Size | Piglins | Brutes | Chests |
|---|---|---|---|---|---|
| 0 | Just the portal | | | | |
| 1 | Rubble | 10x9 | 1 | | |
| 2 | 4 camps | up to 14x12 | 2 | | |
| 3 | 4 watchposts | up to 15x14 | 3 | | 1 |
| 4 | Outpost, ring fort, longhouse, trench | 20x20 | 4 | 1 | 1 |
| 5 | Walled yard, smelting yard, hoglin pen, terraced yard | 24x24 | 6 | 2 | 2 |
| 6 | Stronghold, twin towers | 24x24 | 8 | 2 | 2 |
| 7 | Corner stronghold, ziggurat | up to 24x26 | 10 | 3 | 3 |
| 8 | Fort | 32x32 | 14 | 4 | 4 |
| 9 | Full fort | 36x36 | 15 | 5 | 6 |
| 10 | Citadel | 48x48 | 16 | 6 | 6 |

In the hoglin pen, two of the six are hoglins. Loot gets better at levels 5 and 8.

Which designs can come up depends on the game rule `portaloutposts:mode`:

| Mode | | Highest level |
|---|---|---|
| `1` | World age (default) | Only plain portals until day 5. Then level 1, rising evenly to 10 on day 100. |
| `2` | Distance | One level per 500 blocks between the ruined portal and the world spawn: none closer than 500, 10 from 5,000. |
| `3` | Outposts found | 1 for a player's first outpost, and one more for each they find. Plain portals don't count. Each player has their own count, and whoever goes through a ruined portal first decides. |
| `4` | Chaos | 10 from the start, and every design is equally likely. |

In the first three modes bigger ones are a bit less likely: each design has 4 tickets up to level 3, 3 up to level 6
and 2 above that. A portal keeps what it got when it was created. The chance of each level by the world's age, in
mode 1:

| Level | Day 0–4 | 5–15 | 16–26 | 27–36 | 37–47 | 48–57 | 58–68 | 69–78 | 79–89 | 90–99 | 100+ |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 0 | 100% | 50% | 17% | 10% | 8% | 6% | 6% | 5% | 5% | 5% | 5% |
| 1 |  | 50% | 17% | 10% | 8% | 6% | 6% | 5% | 5% | 5% | 5% |
| 2 |  |  | 67% | 40% | 31% | 25% | 23% | 22% | 21% | 21% | 20% |
| 3 |  |  |  | 40% | 31% | 25% | 23% | 22% | 21% | 21% | 20% |
| 4 |  |  |  |  | 23% | 19% | 17% | 16% | 16% | 15% | 15% |
| 5 |  |  |  |  |  | 19% | 17% | 16% | 16% | 15% | 15% |
| 6 |  |  |  |  |  |  | 9% | 8% | 8% | 8% | 8% |
| 7 |  |  |  |  |  |  |  | 5% | 5% | 5% | 5% |
| 8 |  |  |  |  |  |  |  |  | 3% | 3% | 2% |
| 9 |  |  |  |  |  |  |  |  |  | 3% | 2% |
| 10 |  |  |  |  |  |  |  |  |  |  | 2% |

An outpost is only built on natural Nether ground. If there is anything else in the way, such as a player's build or a
fortress, it tries a design one level down, and so on until one fits or only the portal is left. Next to what's left of
an earlier outpost there is never a new one. Portals built anywhere but in a ruined portal don't lead to one, unless
`portaloutposts:ruined_portals_only` is off. Portals lit in the Nether never do.

| Game rule | Default | |
|---|---|---|
| `portaloutposts:mode` | `1` | See above. |
| `portaloutposts:max_level` | `10` | The highest level in any mode. `0`: ruined portals lead to a plain portal, as in vanilla. |
| `portaloutposts:days_to_max_level` | `100` | Mode 1: the day level 10 is added. The first 5% of that time has no outposts. |
| `portaloutposts:blocks_per_level` | `500` | Mode 2: how many blocks further away each level starts. |
| `portaloutposts:ruined_portals_only` | `true` | `false`: any portal lit in the Overworld can lead to an outpost. No effect while [Travel](#with-travel) limits lighting to ruined portals. |

On Fabric, both the server and every player need the mod: Fabric turns away clients that don't know a game rule the
server has. On NeoForge only the server needs it.

### Guards and treasure
`config/portaloutposts.json` has settings for each design, by name. It's written the first time the game starts with the
mod, with every design and what it has by default. For example:
```json
"citadel": {
  "piglins": 16,
  "brutes": 6,
  "chests": 6,
  "loot_table": "portaloutposts:chests/fort",
  "loot_amount": 1,
  "locked_chest_percent": 25,
  "lock": "master"
}
```

| Setting | |
|---|---|
| `piglins`, `brutes` | How many there are, from `0` to `100`. Extra ones stand near the others. Hoglins don't count. |
| `chests` | How many chests there are, up to what the design has. |
| `loot_table` | What is in them. The mod has `portaloutposts:chests/outpost`, `stronghold` and `fort`, from worst to best. Loot tables of the game or a data pack work too. |
| `loot_amount` | How much is in them, from `0` to `10`: `2` is twice as much. What doesn't fit in a chest is left out. |
| `locked_chest_percent`, `lock` | Only with [Lockbox](#with-lockbox). |

Changes apply to the next outpost that is built, without a restart. Existing outposts stay as they are. A setting that is
left out or wrong is as by default; the log says what is wrong. On a server, only the server's file counts. The file is
for all worlds.

### With Travel
Neither mod needs the other, but they are made to be used together. By default
[Travel](https://github.com/ScryHat/travel) only lets ruined portals be lit, so every new way
into the Nether can lead to an outpost.
- `travel:nether_portals_anywhere` off (default): `portaloutposts:ruined_portals_only` has no effect, because
  only ruined portals can be lit anyway. The exceptions are portals lit before Travel was installed, and with
  `travel:nether_exits_move` on, portals the game itself created in the Overworld.
- `travel:nether_portals_anywhere` on: portals can be lit elsewhere, but those only lead to an outpost if
  `portaloutposts:ruined_portals_only` is off.
- `travel:nether_exits_move` off: a ruined portal always leads back to its own outpost. If the portal there is
  destroyed it's rebuilt in place, without new guards or loot.

### With Lockbox
If [Lockbox](https://github.com/ScryHat/scryhat-mc-mods/tree/main/mods/lockbox) is installed too, each chest in a new
outpost has a 25% chance to be locked. For each design, `locked_chest_percent` in the [settings](#guards-and-treasure)
changes that, from `0` (none) to `100` (all), and `lock` how hard the locks are: `novice`, `apprentice`, `journeyman`,
`expert` or `master`. Without Lockbox they do nothing. By default:

| Outpost level | 3–4 | 5–6 | 7 | 8–9 | 10 |
|---|---|---|---|---|---|
| Lock | Novice | Apprentice | Journeyman | Expert | Master |

Lockpicks and keys come from Lockbox, not from outposts. Chests of existing outposts don't change.

## Changing the outposts
The designs are data, in `common/src/main/resources/data/portaloutposts/`, so a data pack can replace them too:
- `structure/outpost/<name>.nbt`: the designs. To edit one in-game, load for example `portaloutposts:outpost/longhouse`
  with a structure block, change it, save it with entities included, and copy the file from the world's `generated`
  folder. A structure block goes up to 48x48x48.
  - Nether portal blocks (2x3, wide along x) mark where the real portal goes; those and obsidian are never placed, so
    don't use obsidian elsewhere.
  - Include the air: it clears the space. Structure voids in the lowest layer keep the ground there as it is.
  - Give mobs the tag `portaloutposts.guard` (`/tag`), or they wander off through the portal.
  - Keep some polished blackstone bricks near the portal: that's how the mod knows not to build there again.
- `loot_table/chests/`: `outpost.json` for levels 3 and 4, `stronghold.json` for 5 to 7, `fort.json` for 8 to 10.
- `tags/block/natural.json`: the blocks an outpost may replace.

Which designs there are, their levels and how likely they are is in `OutpostDesign.java`.

`/place template portaloutposts:outpost/<name>` puts a design in a world to look at.

`scripts/build-outposts.py` wrote the designs. Running it again overwrites changes made in-game, so name the ones to
write: `python scripts/build-outposts.py longhouse`. It refuses to write one where a guard, a chest or the way out can't
be reached on foot.

If your version of a design has other guards or chests, take `piglins`, `brutes` and `loot_table` out of its
[settings](#guards-and-treasure), or those replace them.

## Requirements
- JDK 25 (Eclipse Temurin)

## Layout
- `common/`: the mod itself. Plain Minecraft code only. `src/main` is for every Minecraft version; `src/26.2` (also
  for 26.1), `src/26.3` and `src/26.4` have the little that differs.
- `versions/`: what to build with for Minecraft versions other than the one in `gradle.properties`.
- `fabric/`: the Fabric entrypoint, `fabric.mod.json` and the game tests.
- `scripts/`: writes the outpost designs.
- `neoforge/`: the NeoForge entrypoint, `META-INF/neoforge.mods.toml` and what runs the same game tests there.

## Build & run
```
./gradlew build releaseJars    # release jars, staged in build/release/<MC version>:
                               #   portaloutposts_<MC version>_fabric_<version>.jar
                               #   portaloutposts_<MC version>_neoforge_<version>.jar
./gradlew :fabric:runClient    # launch Minecraft with the mod on Fabric
./gradlew :neoforge:runClient  # ... or on NeoForge
./gradlew :fabric:runServer    # dedicated dev server (also :neoforge:runServer)
./gradlew :fabric:runGametest  # headless check that the mod loads and its game tests pass (also :neoforge:runGametest)
```

These use Minecraft 26.4. Add `-Pmc=26.1`, `-Pmc=26.2` or `-Pmc=26.3` to any of them for another major version. Each has
its own jars, as Minecraft changes too much between them for one jar.

Each jar is built for the first release of a major Minecraft version and also runs on its patches (such as 26.4.1). Add
`-Pnewest_patch` to any run command to use the newest patch instead; CI tests both. When a new patch comes out, update
the `newest_*` versions in `gradle.properties` or `versions/`. Only if a patch breaks the mod does it need jars of its
own.

The loot tables and structures are in 26.4's format. The build converts them for 26.1 and 26.2
(`gradle/old-data-format.gradle`), so edit them in 26.4.

Versions (Minecraft, Fabric Loader, Fabric API, NeoForge, Architectury Loom) live in `gradle.properties`, and
those for the other Minecraft versions in `versions/`.
On a Minecraft update, check https://docs.architectury.dev/api/getting-started/setup/ for the matching
Loom and plugin versions.

## Releasing
CI (`.github/workflows/portaloutposts.yml`) builds and checks the jars for each Minecraft version and runs the game tests on both loaders on every
push and pull request that touches the mod; nothing is published if a test fails. To release, bump `mod_version` in `gradle.properties`, add a `## <version>` section to
`CHANGELOG.md`, and push to `main`: CI publishes the jars to
[scryhat-mc-mods](https://github.com/ScryHat/scryhat-mc-mods) and updates its READMEs and `mod.json` there
(`.github/catalog.py`), creating the mod's page on the first release. The [What it does](#what-it-does) section above is
copied to that page, which the download site shows under **Details**: edit it here, not there, and use full URLs for
links in it. Pushes that don't bump the version publish
nothing, and neither does `0.0.0`, the placeholder until the first release. Publishing needs the
`SCRYHAT_MODS_TOKEN` secret, a token with Contents write on scryhat-mc-mods only.
