# Portal Outposts

A Minecraft 26.4.1 mod for **Fabric** and **NeoForge**, built from one codebase with
[Architectury](https://docs.architectury.dev/) (build tooling only: players don't need Architectury API).

## What it changes
Repaired ruined portals in the Overworld lead to a hostile outpost. In vanilla, the first trip through a portal creates
one in the Nether, if there is none nearby to lead to. When that trip starts at a ruined portal, this mod builds a
walled outpost around the new portal at that moment, guarded by four piglins and a piglin brute, with a loot chest in
its keep. Gold armor calms the piglins, but not the brute. The guards don't follow anyone through the portal.

An outpost is only built on natural Nether ground. If the area has anything else in it, such as a player's
build, a fortress, or what's left of an earlier outpost, the portal is created as usual without one. Portals built
anywhere but in a ruined portal never lead to a new one, and neither do ruined portals in the Nether.

| Game rule | Default | When `false` |
|---|---|---|
| `portaloutposts:outposts` | `true` | Ruined portals lead to a plain portal, as in vanilla. |

On Fabric, both the server and every player need the mod: Fabric turns away clients that don't know a game rule the
server has. On NeoForge only the server needs it.

### With Travel Restrictions
Neither mod needs the other, but they are made to be used together. By default
[Travel Restrictions](https://github.com/ScryHat/travel-restrictions) only lets ruined portals be lit, so every new way
into the Nether leads to an outpost.
- `travelrestrictions:nether_portals_anywhere` on: portals can be lit elsewhere, but those don't lead to an outpost.
- `travelrestrictions:nether_exits_move` off: a ruined portal always leads back to its own outpost. If the portal there is
  destroyed it's rebuilt in place, without new guards or loot.

## Changing the outpost
All of it is data, in `common/src/main/resources/data/portaloutposts/`, so a data pack can replace it too:
- `structure/outpost.nbt`: the design. To edit it in-game, load `portaloutposts:outpost` with a structure block, change
  it, save it with entities included, and copy the file from the world's `generated` folder. Its Nether portal blocks
  (2x3, wide along x) mark where the real portal goes; those and obsidian are never placed, so don't use obsidian
  elsewhere in it. Include the air: it clears the space. Give mobs the tag `portaloutposts.guard` (`/tag`), or they
  wander off through the portal.
- `loot_table/chests/outpost.json`: what's in the chest.
- `tags/block/natural.json`: the blocks an outpost may replace.

`scripts/build-outpost.py` wrote the starter design. Running it again overwrites changes made in-game.

## Requirements
- JDK 25 (Eclipse Temurin)

## Layout
- `common/`: the mod itself. Plain Minecraft code only.
- `fabric/`: the Fabric entrypoint, `fabric.mod.json` and the game tests.
- `scripts/`: writes the starter outpost design.
- `neoforge/`: the NeoForge entrypoint and `META-INF/neoforge.mods.toml`.

## Build & run
```
./gradlew build releaseJars    # release jars, staged in build/release:
                               #   portaloutposts_<MC version>_fabric_<version>.jar
                               #   portaloutposts_<MC version>_neoforge_<version>.jar
./gradlew :fabric:runClient    # launch Minecraft with the mod on Fabric
./gradlew :neoforge:runClient  # ... or on NeoForge
./gradlew :fabric:runServer    # dedicated dev server (also :neoforge:runServer)
./gradlew :fabric:runGametest  # headless check that the mod loads and its game tests pass
```

Versions (Minecraft, Fabric Loader, Fabric API, NeoForge, Architectury Loom) live in `gradle.properties`.
On a Minecraft update, check https://docs.architectury.dev/api/getting-started/setup/ for the matching
Loom and plugin versions.

## Releasing
CI (`.github/workflows/portaloutposts.yml`) builds and checks both jars on every push and pull request that
touches the mod. To release, bump `mod_version` in `gradle.properties`, add a `## <version>` section to
`CHANGELOG.md`, and push to `main`: CI publishes the jars to
[scryhat-mc-mods](https://github.com/ScryHat/scryhat-mc-mods) and updates its READMEs and `mod.json` there
(`.github/catalog.py`), creating the mod's page on the first release. Pushes that don't bump the version publish
nothing, and neither does `0.0.0`, the placeholder until the first release. Publishing needs the
`SCRYHAT_MODS_TOKEN` secret, a token with Contents write on scryhat-mc-mods only.
