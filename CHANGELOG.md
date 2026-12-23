# Portal Outposts releases

Each release needs a `## <version>` section here before it is published: CI copies it into the
changelog in scryhat-mc-mods. Newest first.

## 0.2.0

Ruined portals now lead to anything from some rubble to a citadel.

- 24 outposts on 10 levels, picked at random with bigger ones a bit less likely, or sometimes just the portal. The
  original outpost is roomier, so its guards start further from the portal.
- Four modes for how big they get, with the game rule `portaloutposts:mode`:
  - `1`, world age (default): none for the first five days, then up to level 1, and up to level 10 from day 100.
    `portaloutposts:days_to_max_level` (default `100`) changes how long that takes.
  - `2`, distance: one level per 500 blocks between the ruined portal and the world spawn.
    `portaloutposts:blocks_per_level` (default `500`) changes that.
  - `3`, outposts found: each one a player finds raises the highest level by one for them.
  - `4`, chaos: any of them from the start, all equally likely.
- Where an outpost doesn't fit, a smaller one is built.
- Guards of a new outpost don't react until 4 seconds after you arrive and finish loading, unless you attack one.
- Better loot from level 5, and again from level 8.
- `portaloutposts:max_level` (default `10`) replaces the game rule `portaloutposts:outposts`. **If you had turned
  outposts off, set it to `0`**: the old setting is not carried over. Minecraft logs one error about the old rule the
  first time it loads a world that has it; other game rules are kept.
- Data packs: the structure `portaloutposts:outpost` is now `portaloutposts:outpost/outpost`.

## 0.1.0

First release: repaired ruined portals lead to a fight.

- The first trip through a ruined portal in the Overworld builds a blackstone outpost around the portal the game creates
  in the Nether, guarded by four piglins and a piglin brute, with a loot chest in its keep.
- Outposts are only built on natural ground, never over a player's build, a fortress or an earlier outpost.
- `portaloutposts:outposts` (default `true`): game rule to turn this off.
- On Fabric, players need the mod too to join a server that has it. On NeoForge only the server needs it.
- Works on its own or with Travel Restrictions, whose default settings make ruined portals the only way to the Nether.

## 0.0.0

In development. Never published.
