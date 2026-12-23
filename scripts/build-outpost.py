"""Write the starter outpost design to common/src/main/resources/data/portaloutposts/structure/outpost.nbt.

Usage: python scripts/build-outpost.py
Only needed to change the design in code. Running it replaces the file, along with any edits made in-game with a
structure block. The same script always writes the same bytes.
"""

import gzip
from pathlib import Path
import random
import struct

OUT = Path(__file__).resolve().parents[1] / "common/src/main/resources/data/portaloutposts/structure/outpost.nbt"
DATA_VERSION = 5141  # Minecraft 26.4.1
WIDTH, HEIGHT, DEPTH = 16, 8, 15  # x, y, z. The portal is wide along x, its frame's lower edge in the floor.

AIR = "air"
BRICKS = "polished_blackstone_bricks"
CRACKED = "cracked_polished_blackstone_bricks"
CHISELED = "chiseled_polished_blackstone"
POLISHED = "polished_blackstone"
SLAB = "polished_blackstone_brick_slab[type=bottom,waterlogged=false]"
WALL = "polished_blackstone_brick_wall"  # Connects to its neighbours when placed.
LANTERN = "lantern[hanging=false,waterlogged=false]"

rng = random.Random(1)
blocks = {(x, y, z): AIR for y in range(HEIGHT) for z in range(DEPTH) for x in range(WIDTH)}
block_nbt = {}
entities = []


def fill(block, xs, ys, zs):
    """Ranges include both ends. Bricks are randomly cracked."""
    for x in range(xs[0], xs[1] + 1):
        for y in range(ys[0], ys[1] + 1):
            for z in range(zs[0], zs[1] + 1):
                blocks[x, y, z] = CRACKED if block == BRICKS and rng.random() < 0.2 else block


def put(block, x, y, z):
    blocks[x, y, z] = block


def mob(kind, x, y, z, **nbt):
    entities.append((x + 0.5, float(y), z + 0.5, {"id": "minecraft:" + kind, "PersistenceRequired": Byte(1),
                                                      "Tags": ["portaloutposts.guard"], **nbt}))


def armed(weapon):
    """Piglins from structures come without a weapon."""
    return {"equipment": {"mainhand": {"id": "minecraft:" + weapon, "count": 1}}}


class Byte(int):
    """An NBT byte rather than an int."""


def design():
    far_x, far_z = WIDTH - 1, DEPTH - 1

    # Floor, with a polished path from gate to gate.
    fill(BRICKS, (0, far_x), (0, 0), (0, far_z))
    fill(POLISHED, (6, 9), (0, 0), (0, far_z))

    # Outer walls with battlements, and a gate in front of and behind the portal.
    for z in (0, far_z):
        fill(BRICKS, (0, far_x), (1, 4), (z, z))
        for x in range(3, far_x - 2, 2):
            put(SLAB, x, 5, z)
        fill(AIR, (7, 8), (1, 3), (z, z))
        fill(CHISELED, (6, 6), (1, 1), (z, z))
        fill(CHISELED, (9, 9), (1, 1), (z, z))
    for x in (0, far_x):
        fill(BRICKS, (x, x), (1, 4), (0, far_z))
        for z in range(3, far_z - 2, 2):
            put(SLAB, x, 5, z)

    # Corner towers.
    for x in (0, far_x - 2):
        for z in (0, far_z - 2):
            fill(BRICKS, (x, x + 2), (1, 5), (z, z + 2))
            for corner_x in (x, x + 2):
                for corner_z in (z, z + 2):
                    put(WALL, corner_x, 6, corner_z)
            put(LANTERN, x + 1, 6, z + 1)

    # A deck for crossbows on one side, with stairs at both ends.
    fill(BRICKS, (1, 3), (1, 2), (4, 10))
    for z in (4, 10):
        put("polished_blackstone_brick_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]", 5, 1, z)
        fill(BRICKS, (4, 4), (1, 1), (z, z))
        put("polished_blackstone_brick_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]", 4, 2, z)
    for z in (6, 8):
        put(WALL, 3, 3, z)

    # The keep on the other side: roofed, with the chest at its back.
    fill(BRICKS, (11, 14), (1, 3), (4, 4))
    fill(BRICKS, (11, 14), (1, 3), (10, 10))
    fill(SLAB, (11, 14), (4, 4), (4, 10))
    for z in (5, 9):
        fill(BRICKS, (11, 11), (1, 3), (z, z))
    put("gold_block", 14, 1, 6)
    put("gold_block", 14, 1, 8)
    put("lantern[hanging=true,waterlogged=false]", 13, 3, 7)
    fill(BRICKS, (13, 13), (4, 4), (7, 7))
    put("gilded_blackstone", 14, 0, 7)
    put("chest[facing=west,type=single,waterlogged=false]", 14, 1, 7)
    block_nbt[14, 1, 7] = {"id": "minecraft:chest", "LootTable": "portaloutposts:chests/outpost"}

    # Cover for whoever comes out of the portal, and light.
    for z in (3, 11):
        for x in (5, 10):
            put(WALL, x, 1, z)
            put(LANTERN, x, 2, z)

    # Marks where the portal goes. Neither is placed: the game has already built it.
    fill("obsidian", (6, 9), (0, 4), (7, 7))
    fill("nether_portal[axis=x]", (7, 8), (1, 3), (7, 7))

    mob("piglin", 2, 3, 5, **armed("crossbow"))
    mob("piglin", 2, 3, 9, **armed("crossbow"))
    mob("piglin", 7, 1, 2, **armed("golden_sword"))
    mob("piglin", 8, 1, 12, **armed("golden_sword"))
    mob("piglin_brute", 12, 1, 7)


def state(block):
    name, _, rest = block.partition("[")
    tag = {"id": "minecraft:" + name}
    if rest:
        tag["properties"] = dict(pair.split("=") for pair in rest[:-1].split(","))
    return tag


def text(value):
    data = value.encode()
    return struct.pack(">H", len(data)) + data


def nbt(value):
    """(tag type, payload) of a Python value."""
    if isinstance(value, Byte):
        return 1, struct.pack(">b", value)
    if isinstance(value, int):
        return 3, struct.pack(">i", value)
    if isinstance(value, float):
        return 6, struct.pack(">d", value)
    if isinstance(value, str):
        return 8, text(value)
    if isinstance(value, dict):
        parts = [(key, nbt(entry)) for key, entry in value.items()]
        return 10, b"".join(bytes([kind]) + text(key) + data for key, (kind, data) in parts) + b"\0"
    items = [nbt(entry) for entry in value]
    kind = items[0][0] if items else 0
    assert all(item[0] == kind for item in items), "mixed list"
    return 9, bytes([kind]) + struct.pack(">i", len(items)) + b"".join(data for _, data in items)


def main():
    design()
    palette = sorted(set(blocks.values()))
    root = {
        "size": [WIDTH, HEIGHT, DEPTH],
        "palette": [state(block) for block in palette],
        "blocks": [{"pos": list(pos), "state": palette.index(block),
                    **({"nbt": block_nbt[pos]} if pos in block_nbt else {})} for pos, block in blocks.items()],
        "entities": [{"pos": [x, y, z], "blockPos": [int(x), int(y), int(z)], "nbt": tag}
                     for x, y, z, tag in entities],
        "DataVersion": DATA_VERSION,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(gzip.compress(b"\x0a\0\0" + nbt(root)[1], mtime=0))
    print(f"{OUT.name}: {WIDTH}x{HEIGHT}x{DEPTH}, {len(palette)} block states, {len(entities)} mobs")


if __name__ == "__main__":
    main()
