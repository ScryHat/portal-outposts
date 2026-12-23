"""Write the outpost designs to common/src/main/resources/data/portaloutposts/structure/outpost/.

Usage: python scripts/build-outposts.py [name...]
Only needed to change designs in code. Running it replaces the files, along with any edits made in-game with a
structure block; give names to write only those. The same script always writes the same bytes. It fails if a player
couldn't walk from the portal to every guard and chest, and out.
"""

from collections import deque
import gzip
from pathlib import Path
import random
import struct
import sys

OUT = Path(__file__).resolve().parents[1] / "common/src/main/resources/data/portaloutposts/structure/outpost"
DATA_VERSION = 5141  # Minecraft 26.4.1

AIR = A = "air"
GROUND = "structure_void"  # Whatever is there stays; the mod fills holes in it.
BRICKS = B = "polished_blackstone_bricks"
CRACKED = "cracked_polished_blackstone_bricks"
CHISELED = C = "chiseled_polished_blackstone"
POLISHED = P = "polished_blackstone"
SLAB = SL = "polished_blackstone_brick_slab[type=bottom,waterlogged=false]"
WALL = WL = "polished_blackstone_brick_wall"  # Connects to its neighbours when placed.
LANTERN = LN = "lantern[hanging=false,waterlogged=false]"
HANG = "lantern[hanging=true,waterlogged=false]"
BAS = "polished_basalt[axis=y]"
GLOW = "shroomlight"

# The design being made. x, y, z: the portal is wide along x, its frame's lower edge in the floor.
rng = random.Random(1)
size = (0, 0, 0)
loot = ""
blocks = {}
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


def crenel(x0, x1, z0, z1, y):
    for x in range(x0, x1+1):
        for z in (z0, z1): put(B if min(x-x0, x1-x) % 2 == 0 else SL, x, y, z)
    for z in range(z0, z1+1):
        for x in (x0, x1): put(B if min(z-z0, z1-z) % 2 == 0 else SL, x, y, z)


def ring(b, x0, x1, z0, z1, y0, y1, t=1):
    fill(b, (x0, x1), (y0, y1), (z0, z0+t-1)); fill(b, (x0, x1), (y0, y1), (z1-t+1, z1))
    fill(b, (x0, x0+t-1), (y0, y1), (z0, z1)); fill(b, (x1-t+1, x1), (y0, y1), (z0, z1))


def tower(x0, x1, z0, z1, top, base=1):
    fill(B, (x0, x1), (base, top), (z0, z1)); ring(P, x0, x1, z0, z1, top, top)
    for x in (x0, x1):
        for z in (z0, z1): fill(BAS, (x, x), (base, top-1), (z, z)); put(C, x, top, z)
    crenel(x0, x1, z0, z1, top+1)
    cx, cz = (x0+x1)//2, (z0+z1)//2; put(WL, cx, top+1, cz); put(LN, cx, top+2, cz)


def stair(d, x, y, z): put(f"polished_blackstone_brick_stairs[facing={d},half=bottom,shape=straight,waterlogged=false]", x, y, z)


def chest(x, z, d, y=1):
    put(f"chest[facing={d},type=single,waterlogged=false]", x, y, z); block_nbt[x, y, z] = {"id": "minecraft:chest", "LootTable": f"portaloutposts:chests/{loot}"}


def post(x, z): put(WL, x, 1, z); put(LN, x, 2, z)


def ladder(x, z, y0, y1, d): fill(f"ladder[facing={d},waterlogged=false]", (x, x), (y0, y1), (z, z))


def portal(fx, z): fill("obsidian", (fx, fx+3), (0, 4), (z, z)); fill("nether_portal[axis=x]", (fx+1, fx+2), (1, 3), (z, z))


def steps(x, z, n):
    """Stairs going north, up to a walk n high."""
    for i in range(1, n+1):
        if i > 1: fill(B, (x, x), (1, i-1), (z+1-i, z+1-i))
        stair("north", x, i, z+1-i)


def hut(x0, x1, z0, z1, h, door):
    ring(B, x0, x1, z0, z1, 1, h); fill(A, (x0+1, x1-1), (1, h), (z0+1, z1-1)); fill(SL, (x0, x1), (h+1, h+1), (z0, z1))
    cx, cz = (x0+x1)//2, (z0+z1)//2; put(B, cx, h+1, cz); put(HANG, cx, h, cz); fill(A, (door[0],)*2, (1, 2), (door[1],)*2)


def cots(x, zs):
    for z in zs: put("crimson_slab[type=bottom,waterlogged=false]", x, 1, z); put("crimson_slab[type=bottom,waterlogged=false]", x+1, 1, z)


def keep(x0, x1, z0, z1, h1, h2, dx):
    """Two storeys and a roof, joined by a ladder in the back corner. The door is on the south side."""
    fill(A, (x0, x1), (1, h2+3), (z0, z1)); ring(B, x0, x1, z0, z1, 1, h2)
    fill(P, (x0+1, x1-1), (0, 0), (z0+1, z1-1)); fill("red_nether_bricks", (dx, dx+1), (0, 0), (z0+2, z1))
    for y in (h1, h2+1): fill(B, (x0, x1), (y, y), (z0, z1))
    crenel(x0, x1, z0, z1, h2+2)
    for x in (x0, x1):
        for z in (z0, z1): fill(BAS, (x, x), (1, h2+3), (z, z)); put(LN, x, h2+4, z)
    for y in (h1+2, h1+3):
        for x in (x0+2, x1-2): put(GLOW, x, y, z1); put(GLOW, x, y, z0)
        for z in (z0+3, z1-3): put(GLOW, x0, y, z); put(GLOW, x1, y, z)
    for x in (x0+2, x1-2): put(GLOW, x, 3, z1)
    fill(A, (dx, dx+1), (1, 3), (z1, z1)); put(C, dx-1, 3, z1); put(C, dx+2, 3, z1)
    cx, cz = (x0+x1)//2, (z0+z1)//2; put(HANG, cx, h1-1, cz); put(HANG, cx, h2, cz)
    ladder(x0+1, z0+1, 1, h2+1, "east")


def through(e, n, i, y, o=0):
    """Passages through square corner towers of size n, so the wall walk (row i) carries on."""
    for lx in (True, False):
        for lz in (True, False):
            x, z = (i if lx else e-i), (i if lz else e-i)
            fill(A, (x, x), (y, y+1), (z, o+n-1) if lz else (e-o-n+1, z)); fill(A, (x, o+n-1) if lx else (e-o-n+1, x), (y, y+1), (z, z))


def gate(x0, x1, z0, z1, h=4): fill(A, (x0, x1), (1, h), (z0, z1)); fill(P, (x0, x1), (0, 0), (z0, z1))


def ground():
    fill(GROUND, (0, size[0]-1), (0, 0), (0, size[2]-1))
    for x in range(size[0]):
        for z in range(size[2]):
            r = rng.random()
            if r < .4: put("blackstone" if r < .22 else CR if r < .33 else "gravel", x, 0, z)


CR, FIRE = CRACKED, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]"
BARREL = "barrel[facing=up,open=false]"
sword, bow = armed("golden_sword"), armed("crossbow")


def rubble():
    ground(); portal(3, 4)
    for x, z, h in ((1, 1, 3), (1, 2, 1), (2, 1, 1), (8, 7, 2), (8, 6, 1), (1, 7, 1), (9, 2, 1)): fill(B, (x, x), (1, h), (z, z))
    put(SL, 8, 3, 7); put(SL, 7, 1, 7); put(SL, 8, 1, 2); post(2, 6); post(8, 1); mob("piglin", 5, 1, 7, **sword)


def camp_walls():
    ground(); portal(4, 5)
    for x in range(12):
        for z in range(11):
            if (x in (0, 11) or z in (0, 10)) and x not in (5, 6):
                h = rng.choice([0, 1, 1, 2, 2, 3])
                if x in (0, 11) and z in (0, 10): h = 3
                if h: fill(B, (x, x), (1, h), (z, z))
                if h in (1, 2) and rng.random() < .4: put(SL, x, h+1, z)
    put(FIRE, 9, 1, 8); post(2, 2); put(BARREL, 9, 1, 2); mob("piglin", 8, 1, 7, **sword); mob("piglin", 2, 1, 7, **bow)


def camp_tent():
    ground(); portal(7, 5); T = "crimson_stairs[facing=%s,half=bottom,shape=straight,waterlogged=false]"
    for z in range(3, 8):
        put(T % "east", 0, 1, z); put(T % "east", 1, 2, z); put("crimson_planks", 2, 3, z); put(T % "west", 3, 2, z); put(T % "west", 4, 1, z)
    fill("crimson_planks", (1, 3), (1, 1), (3, 3)); put("crimson_planks", 2, 2, 3); cots(1, (4,))
    put(FIRE, 3, 1, 9); put(BARREL, 5, 1, 2); put(BARREL, 6, 1, 1); post(11, 2); post(11, 9)
    mob("piglin", 5, 1, 9, **sword); mob("piglin", 6, 1, 7, **bow)


def camp_supply():
    ground(); portal(4, 5)
    for x, z in ((1, 1), (2, 1), (1, 2), (9, 9), (10, 9), (10, 8)): put(BARREL, x, 1, z)
    put(BARREL, 1, 2, 1); put(BARREL, 10, 2, 9); put("gilded_blackstone", 9, 1, 1); put("gold_block", 10, 1, 1)
    for x0, x1, z in ((2, 4, 9), (7, 9, 2)):
        fill(B, (x0, x1), (1, 1), (z, z)); put(WL, x0, 2, z); put(WL, x1, 2, z); put(LN, x0, 3, z)
    put(FIRE, 2, 1, 7); mob("piglin", 3, 1, 8, **sword); mob("piglin", 8, 1, 1, **bow)


def watch_tower():
    fill(B, (0, 13), (0, 0), (0, 12)); fill(P, (5, 8), (0, 0), (0, 12)); ring(B, 0, 13, 0, 12, 1, 1)
    for x in range(0, 14): 
        for z in (0, 12): put(WL if x % 2 else SL, x, 2, z)
    for z in range(1, 12):
        for x in (0, 13): put(WL if z % 2 else SL, x, 2, z)
    fill(A, (6, 7), (1, 2), (0, 0)); fill(A, (6, 7), (1, 2), (12, 12)); portal(5, 6)
    ring(B, 0, 4, 0, 4, 1, 7); fill(A, (1, 3), (1, 6), (1, 3)); fill(B, (0, 4), (7, 7), (0, 4)); crenel(0, 4, 0, 4, 8)
    for x in (0, 4):
        for z in (0, 4): fill(BAS, (x, x), (1, 7), (z, z))
    ladder(1, 1, 1, 7, "east"); fill(A, (4, 4), (1, 2), (2, 2)); put(GLOW, 2, 5, 4); put(LN, 3, 8, 3); put(HANG, 2, 6, 2); chest(3, 1, "south")
    post(11, 2); post(11, 10); post(2, 10)
    mob("piglin", 2, 8, 2, **bow); mob("piglin", 9, 1, 3, **sword); mob("piglin", 4, 1, 9, **sword)


def watch_lookout():
    ground(); portal(4, 6)
    for x in range(14):
        for z in range(13):
            if (x in (0, 13) or z in (0, 12)) and x not in (5, 6): fill(BAS, (x, x), (1, rng.choice([2, 2, 3, 3, 4])), (z, z))
    for x in (8, 12):
        for z in (7, 11): fill(BAS, (x, x), (1, 8), (z, z))
    fill("crimson_planks", (8, 12), (5, 5), (7, 11)); fill(BAS, (8, 8), (1, 4), (9, 9)); fill("crimson_slab[type=bottom,waterlogged=false]", (8, 12), (9, 9), (7, 11))
    put("crimson_planks", 10, 9, 9); put(HANG, 10, 8, 9)
    for i in (9, 10, 11): put(WL, i, 6, 11); put(WL, i, 6, 7)
    for z in (8, 9, 10): put(WL, 12, 6, z)
    ladder(7, 9, 1, 5, "west"); chest(11, 10, "west"); put(BARREL, 11, 1, 8); put(FIRE, 2, 1, 9); post(2, 2); post(11, 2)
    mob("piglin", 10, 6, 9, **bow); mob("piglin", 3, 1, 8, **sword); mob("piglin", 9, 1, 3, **sword)


def yard():
    fill(B, (0, 23), (0, 0), (0, 23)); fill(P, (10, 13), (0, 0), (0, 23)); fill(P, (5, 18), (0, 0), (10, 13))
    ring(B, 0, 23, 0, 23, 1, 5); crenel(0, 23, 0, 23, 6)
    for x in (0, 19):
        for z in (0, 19): tower(x, x+4, z, z+4, 7)
    gate(10, 13, 0, 0); gate(10, 13, 23, 23); portal(10, 12)
    hut(0, 6, 6, 17, 3, (6, 11)); fill(B, (0, 0), (4, 5), (6, 17)); cots(1, (7, 9, 14, 16))
    hut(17, 23, 6, 13, 3, (17, 9)); fill(B, (23, 23), (4, 5), (6, 13)); chest(22, 8, "west"); chest(22, 11, "west"); put("gold_block", 22, 1, 9); put(BARREL, 22, 1, 7); put(BARREL, 22, 1, 12); put(BARREL, 21, 1, 12)
    put(FIRE, 18, 1, 17); put(BARREL, 21, 1, 16); post(9, 5); post(14, 5); post(9, 18); post(14, 18)
    mob("piglin_brute", 20, 1, 9); mob("piglin_brute", 11, 1, 21)
    for x, z in ((3, 11), (4, 13), (17, 16), (19, 18), (10, 3), (13, 20)): mob("piglin", x, 1, z, **(bow if x in (4, 19) else sword))


def strong_base():
    fill(B, (0, 23), (0, 0), (0, 23)); ring(B, 0, 23, 0, 23, 1, 6, 2); crenel(0, 23, 0, 23, 7)


def stronghold_back():
    strong_base(); fill(P, (9, 14), (0, 0), (9, 23))
    for x in (0, 19):
        for z in (0, 19): tower(x, x+4, z, z+4, 9)
    gate(10, 13, 22, 23); put(C, 9, 5, 23); put(C, 14, 5, 23); keep(6, 17, 0, 8, 5, 10, 11); portal(10, 13)
    steps(2, 18, 6); steps(21, 18, 6); post(8, 11); post(15, 11); post(8, 20); post(15, 20)
    chest(12, 1, "south", 6); chest(15, 1, "south", 6); put("gold_block", 13, 6, 1); put("gold_block", 14, 6, 1)
    mob("piglin_brute", 11, 1, 5); mob("piglin_brute", 13, 6, 4)
    for x, y, z in ((8, 1, 16), (15, 1, 16), (11, 1, 19), (13, 1, 19)): mob("piglin", x, y, z, **sword)
    for x, y, z in ((1, 7, 12), (22, 7, 12), (8, 12, 6), (15, 12, 6)): mob("piglin", x, y, z, **bow)


def stronghold_corner():
    strong_base(); fill(P, (12, 17), (0, 0), (8, 23)); fill(P, (6, 23), (0, 0), (12, 15))
    for x, z in ((19, 0), (0, 19), (19, 19)): tower(x, x+4, z, z+4, 9)
    keep(0, 11, 0, 10, 6, 13, 5); gate(13, 16, 22, 23); gate(22, 23, 12, 15); portal(13, 14)
    through(23, 5, 1, 7); steps(21, 11, 6); keep(0, 11, 0, 10, 6, 13, 5)
    steps(2, 18, 6); post(12, 11); post(18, 11); post(12, 20); post(18, 20); put(FIRE, 7, 1, 17); put(BARREL, 4, 1, 21); put(BARREL, 5, 1, 21); put(BARREL, 17, 1, 2); put(BARREL, 16, 1, 2)
    chest(9, 1, "south"); chest(9, 1, "south", 7); put("gold_block", 8, 7, 1); put("gold_block", 10, 7, 1)
    chest(15, 2, "south"); mob("piglin_brute", 6, 1, 6); mob("piglin_brute", 7, 7, 5); mob("piglin_brute", 16, 1, 4)
    for x, y, z in ((8, 1, 18), (6, 1, 16), (14, 1, 19), (20, 1, 13), (18, 1, 5)): mob("piglin", x, y, z, **sword)
    for x, y, z in ((1, 7, 14), (3, 15, 8), (8, 15, 8), (12, 7, 1), (22, 7, 17)): mob("piglin", x, y, z, **bow)


def twin_towers():
    """Two towers with a bridge between their top floors, which crossbows shoot from."""
    RED = "red_nether_bricks"
    fill(B, (0, 23), (0, 0), (0, 23)); path((10, 13), (6, 23)); path((3, 20), (8, 9))
    ring(B, 0, 23, 0, 23, 1, 4); crenel(0, 23, 0, 23, 5)
    for x in (0, 21): tower(x, x+2, 21, 23, 6)
    for x in (6, 17): fill(BAS, (x, x), (1, 5), (23, 23)); put(LN, x, 6, 23)
    gate(10, 13, 23, 23, 3); put(C, 9, 4, 23); put(C, 14, 4, 23)
    for x0 in (0, 16):
        x1 = x0+7; fill(A, (x0, x1), (1, 17), (0, 7)); ring(B, x0, x1, 0, 7, 1, 12)
        fill(RED, (x0+3, x0+4), (0, 0), (2, 7))
        for y in (5, 9): fill(PL, (x0+1, x1-1), (y, y), (1, 6)); ring(P, x0, x1, 0, 7, y, y)
        for x in (x0, x1):
            for z in (0, 7): fill(BAS, (x, x), (1, 12), (z, z))
        # A steep roof.
        for i in range(4):
            for d, xs, zs in (("east", (x0+i,)*2, (i, 7-i)), ("west", (x1-i,)*2, (i, 7-i)),
                              ("south", (x0+i, x1-i), (i, i)), ("north", (x0+i, x1-i), (7-i, 7-i))):
                fill(f"red_nether_brick_stairs[facing={d},half=bottom,shape=straight,waterlogged=false]", xs, (13+i, 13+i), zs)
            for x in (x0+i, x1-i):
                for z in (i, 7-i): put(RED, x, 13+i, z)
        put(WL, x0+3, 17, 3); put(LN, x0+3, 18, 3)
        fill(A, (x0+3, x0+4), (1, 3), (7, 7)); put(C, x0+2, 3, 7); put(C, x0+5, 3, 7)
        for y in (7, 11):
            for x in (x0+2, x0+5): put(GLOW, x, y, 7)
            for z in (2, 5): put(GLOW, 0 if x0 == 0 else 23, y, z)
        for y in (4, 8): put(HANG, x0+4, y, 4)
    # The bridge.
    fill(B, (8, 15), (9, 9), (2, 5)); fill(B, (8, 8), (7, 8), (2, 5)); fill(B, (15, 15), (7, 8), (2, 5)); fill(B, (9, 9), (8, 8), (2, 5)); fill(B, (14, 14), (8, 8), (2, 5))
    for z in (2, 5):
        for x in range(8, 16): put(WL if x in (8, 11, 12, 15) else FENCE, x, 10, z)
        for x in (8, 15): put(LN, x, 11, z)
    for x in (7, 16): fill(A, (x, x), (10, 11), (3, 4))
    for x in (11, 12): put(HANG, x, 8, 3)
    ladder(1, 1, 1, 9, "east"); ladder(22, 1, 1, 9, "west")
    chest(3, 1, "south", 10); put("gold_block", 4, 10, 1); chest(20, 1, "south", 10); put("gold_block", 19, 10, 1)
    put(BARREL, 5, 6, 1); put(BARREL, 6, 6, 1); put(BARREL, 6, 7, 1); cots(18, (2, 4))
    # A shelter on each side of the yard.
    for x0, x1, xp in ((1, 4, 4), (19, 22, 19)):
        fill(CS, (x0, x1), (4, 4), (11, 17))
        for z in (11, 17): fill(BAS, (xp, xp), (1, 3), (z, z))
    cots(1, (12, 14, 16)); put(BARREL, 22, 1, 12); put(BARREL, 22, 1, 13); put(BARREL, 22, 2, 12); put(BARREL, 22, 1, 16)
    put(FIRE, 17, 1, 20); portal(10, 13)
    for x in (7, 16):
        for z in (11, 18): post(x, z)
    mob("piglin_brute", 4, 1, 4); mob("piglin_brute", 19, 10, 4)
    for x, y, z in ((5, 1, 16), (18, 1, 15), (7, 1, 20), (16, 1, 21), (20, 1, 5)): mob("piglin", x, y, z, **sword)
    for x, y, z in ((10, 10, 4), (13, 10, 4), (5, 10, 4)): mob("piglin", x, y, z, **bow)


def ziggurat():
    """A stepped pyramid with a shrine on top. Two doors beside the stairs lead to a treasury inside."""
    RED = "red_nether_bricks"
    fill(B, (0, 23), (0, 0), (0, 25)); path((9, 14), (15, 25)); path((3, 20), (16, 17))
    ring(B, 0, 23, 15, 25, 1, 3); crenel(0, 23, 15, 25, 4); fill(A, (1, 22), (1, 4), (15, 15))
    fill(B, (0, 23), (1, 3), (0, 14)); fill(RED, (0, 23), (4, 4), (0, 14))
    fill(B, (1, 22), (4, 4), (1, 13)); fill(B, (3, 20), (5, 7), (0, 10)); fill(RED, (3, 20), (8, 8), (0, 10)); fill(B, (4, 19), (8, 8), (0, 9))
    # Parapets with gaps to shoot through.
    for x in range(0, 24):
        if x not in (8, 9, 10, 11, 12, 13, 14, 15): put(WL if x % 3 == 0 or x == 23 else SL, x, 5, 14)
    for z in range(0, 14):
        for x in (0, 23): put(WL if z % 3 == 0 else SL, x, 5, z)
    for z in range(0, 11):
        for x in (3, 20): put(WL if z % 3 == 0 else SL, x, 9, z)
    for x in (4, 5, 6, 7, 16, 17, 18, 19): put(SL, x, 9, 10)
    # The great stair, cut into both steps.
    for i in range(1, 9):
        z = 15-i
        fill(A, (10, 13), (i, 9), (z, z))
        if i > 1: fill(B, (10, 13), (1, i-1), (z, z))
        for x in range(10, 14): stair("north", x, i, z)
    for x in (9, 14):
        fill(C, (x, x), (1, 5), (14, 14)); put(FIRE, x, 6, 14)
        fill(C, (x, x), (5, 9), (10, 10)); put(WL, x, 10, 10); put(LN, x, 11, 10)
    # The shrine.
    fill(A, (6, 17), (9, 12), (0, 5)); ring(B, 6, 17, 0, 5, 9, 12); fill(RED, (6, 17), (13, 13), (0, 5)); fill(B, (8, 15), (14, 14), (1, 4)); fill(RED, (10, 13), (15, 15), (2, 3))
    for x in (11, 12): put(FIRE, x, 16, 2)
    fill(A, (11, 12), (9, 11), (5, 5)); fill(RED, (11, 12), (8, 8), (1, 6))
    for x in (6, 10, 13, 17): fill(BAS, (x, x), (9, 12), (5, 5))
    for x in (6, 17): fill(BAS, (x, x), (9, 12), (0, 0)); put(WL, x, 14, 5); put(LN, x, 15, 5)
    for x in (8, 15): fill(GLOW, (x, x), (10, 11), (5, 5)); put(HANG, x, 12, 3)
    chest(9, 1, "south", 9); put("gold_block", 11, 9, 1); put("gold_block", 12, 9, 1); put("gilded_blackstone", 11, 10, 1); put("gilded_blackstone", 12, 10, 1)
    # The treasury: a room behind each door, and a hall between them.
    for x0, x1, dx in ((2, 7, 5), (16, 21, 18)):
        fill(A, (x0, x1), (1, 3), (2, 12)); fill(P, (x0, x1), (0, 0), (2, 12))
        fill(A, (dx, dx), (1, 2), (13, 14)); put(C, dx-1, 2, 14); put(C, dx+1, 2, 14); put(C, dx, 3, 14)
        for z in (5, 9): put(HANG, x0+3, 3, z)
    fill(A, (8, 15), (1, 3), (2, 5)); fill(RED, (8, 15), (0, 0), (2, 5))
    for x in (8, 15):
        for z in (2, 5): fill(BAS, (x, x), (1, 3), (z, z))
    put(HANG, 11, 3, 4); chest(11, 2, "south"); chest(21, 3, "west"); put("gold_block", 10, 1, 2); put("gold_block", 13, 1, 2); put("gilded_blackstone", 12, 1, 2)
    cots(2, (4, 6, 8)); put(BARREL, 21, 1, 11); put(BARREL, 21, 1, 12); put(BARREL, 20, 1, 12); put(BARREL, 21, 2, 12)
    # The yard.
    gate(10, 13, 25, 25, 3); portal(10, 20)
    for x in (0, 23): fill(BAS, (x, x), (1, 5), (25, 25)); put(LN, x, 6, 25)
    for x in (8, 15): fill(BAS, (x, x), (1, 5), (25, 25)); put(LN, x, 6, 25)
    for x in (7, 16): post(x, 18); post(x, 23)
    put(BARREL, 1, 1, 24); put(BARREL, 2, 1, 24); put(FIRE, 20, 1, 22)
    mob("piglin_brute", 12, 1, 4); mob("piglin_brute", 11, 9, 3); mob("piglin_brute", 18, 1, 7)
    for x, y, z in ((3, 1, 18), (20, 1, 18), (4, 1, 23), (5, 1, 9), (19, 1, 23)): mob("piglin", x, y, z, **sword)
    for x, y, z in ((4, 5, 12), (19, 5, 12), (7, 9, 8), (16, 9, 8), (8, 5, 12)): mob("piglin", x, y, z, **bow)


def fort():
    fill(B, (0, 31), (0, 0), (0, 31)); fill(P, (13, 18), (0, 0), (11, 31)); fill(P, (7, 24), (0, 0), (13, 16)); ring(B, 0, 31, 0, 31, 1, 6, 2); crenel(0, 31, 0, 31, 7)
    for x in (0, 26):
        for z in (0, 26): tower(x, x+5, z, z+5, 9)
    tower(8, 12, 27, 31, 10); tower(19, 23, 27, 31, 10); fill(B, (13, 18), (1, 8), (28, 31)); crenel(13, 18, 28, 31, 9); gate(14, 17, 28, 31, 5); put(C, 13, 6, 31); put(C, 18, 6, 31)
    keep(8, 23, 0, 10, 6, 12, 15); portal(14, 18)
    for z in (4, 7):
        for x in (12, 19): fill(BAS, (x, x), (1, 5), (z, z))
    hut(0, 6, 9, 18, 3, (6, 14)); fill(B, (0, 1), (4, 6), (9, 18)); cots(2, (10, 12, 16)); hut(25, 31, 9, 18, 3, (25, 14)); fill(B, (30, 31), (4, 6), (9, 18))
    chest(29, 11, "west"); chest(29, 13, "west"); put(BARREL, 29, 1, 16); put(BARREL, 29, 1, 17); put(BARREL, 28, 1, 17)
    through(31, 6, 1, 7); steps(2, 25, 6); steps(29, 25, 6); post(11, 13); post(20, 13); post(11, 23); post(20, 23); put(FIRE, 23, 1, 22)
    chest(14, 1, "south"); chest(17, 1, "south", 7); put("gold_block", 15, 7, 1); put("gold_block", 16, 7, 1); put("gilded_blackstone", 18, 7, 1)
    for x, y, z in ((15, 1, 6), (16, 7, 5), (12, 1, 21), (16, 1, 29)): mob("piglin_brute", x, y, z)
    for x, y, z in ((4, 1, 14), (22, 1, 20), (24, 1, 23), (14, 1, 25), (17, 1, 25), (27, 1, 14), (10, 1, 24)): mob("piglin", x, y, z, **sword)
    for x, y, z in ((1, 7, 22), (30, 7, 22), (10, 14, 8), (21, 14, 8), (6, 7, 30), (25, 7, 30), (30, 7, 12)): mob("piglin", x, y, z, **bow)


def full_fort():
    fill(B, (0, 35), (0, 0), (0, 35)); fill(P, (15, 20), (0, 0), (0, 35)); fill(P, (9, 26), (0, 0), (18, 28)); ring(B, 0, 35, 0, 35, 1, 7, 3); crenel(0, 35, 0, 35, 8)
    for x in (0, 29):
        for z in (0, 29): tower(x, x+6, z, z+6, 11)
    for z0, z1, zf in ((30, 35, 35), (0, 5, 0)):
        tower(10, 14, z0, z1, 12); tower(21, 25, z0, z1, 12); fill(B, (15, 20), (1, 9), (z0, z1)); crenel(15, 20, z0, z1, 10); gate(16, 19, z0, z1, 5); put(C, 15, 6, zf); put(C, 20, 6, zf)
    keep(10, 25, 8, 17, 6, 13, 17); portal(16, 23)
    for x in (14, 21):
        for z in (11, 14): fill(BAS, (x, x), (1, 5), (z, z)); fill(BAS, (x, x), (7, 13), (z, z))
    hut(2, 8, 8, 17, 3, (8, 13)); fill(B, (2, 2), (4, 7), (8, 17)); cots(3, (9, 11, 14, 16)); hut(27, 33, 8, 17, 3, (27, 13)); fill(B, (33, 33), (4, 7), (8, 17))
    chest(32, 10, "west"); chest(32, 15, "west"); put(BARREL, 32, 1, 9); put(BARREL, 32, 1, 16); put(BARREL, 31, 1, 16)
    through(35, 7, 1, 8); steps(3, 27, 7); steps(32, 27, 7)
    for x in (11, 24):
        for z in (20, 27): post(x, z)
    put(FIRE, 27, 1, 24); put(BARREL, 28, 1, 26)
    chest(13, 9, "south"); chest(22, 9, "south"); chest(16, 9, "south", 7); chest(19, 9, "south", 7); put("gold_block", 17, 7, 9); put("gold_block", 18, 7, 9); fill("gilded_blackstone", (17, 18), (8, 8), (9, 9))
    for x, y, z in ((17, 1, 12), (18, 7, 13), (13, 1, 20), (22, 1, 20), (17, 1, 32)): mob("piglin_brute", x, y, z)
    for x, y, z in ((5, 1, 13), (30, 1, 13), (26, 1, 23), (28, 1, 23), (16, 1, 28), (19, 1, 28), (17, 1, 6)): mob("piglin", x, y, z, **sword)
    for x, y, z in ((1, 8, 22), (34, 8, 22), (8, 8, 34), (27, 8, 34), (12, 15, 15), (23, 15, 15), (1, 8, 10), (34, 8, 10)): mob("piglin", x, y, z, **bow)


def citadel():
    S = 48
    E = S-1
    fill(B, (0, E), (0, 0), (0, E)); fill(P, (21, 26), (0, 0), (22, E)); fill(P, (3, 44), (0, 0), (32, 33)); fill(P, (16, 31), (0, 0), (24, 32))
    # Outer wall with a walk on top, corner and side towers.
    ring(B, 0, E, 0, E, 1, 6, 3); crenel(0, E, 0, E, 7)
    for x in (0, E-6):
        for z in (0, E-6): tower(x, x+6, z, z+6, 10)
    for x in (0, E-4): tower(x, x+4, 20, 26, 9)
    # Gatehouse, and a small gate at the back.
    tower(15, 20, 42, E, 12); tower(27, 32, 42, E, 12); fill(B, (21, 26), (1, 9), (43, E)); crenel(21, 26, 43, E, 10)
    fill(A, (22, 25), (1, 5), (43, E)); fill(C, (21, 21), (6, 6), (E, E)); fill(C, (26, 26), (6, 6), (E, E))
    fill(A, (23, 24), (1, 3), (0, 2)); fill(P, (23, 24), (0, 0), (0, 9))
    for i in range(1, 7):
        for x, d in ((15-i, "west"), (32+i, "east")):
            if i > 1: fill(B, (x, x), (1, i-1), (44, 44))
            stair(d, x, i, 44)
    # Inner wall, higher, with its own towers and three gates.
    ring(B, 10, 37, 10, 37, 1, 9, 2); crenel(10, 37, 10, 37, 10)
    for x in (9, 34):
        for z in (9, 34): tower(x, x+4, z, z+4, 13)
    for x in (20, 26): fill(B, (x, x+1), (1, 11), (36, 38)); put(LN, x, 12, 38); put(LN, x+1, 12, 38)
    fill(B, (22, 25), (10, 10), (36, 37)); fill(A, (22, 25), (1, 5), (36, 37))
    for x in (10, 36): fill(A, (x, x+1), (1, 4), (32, 33))
    for i in range(1, 10):
        for x in (12, 35):
            if i > 1: fill(B, (x, x), (1, i-1), (31-i, 31-i))
            stair("north", x, i, 31-i)
    # Great hall, with the keep rising from it.
    ring(B, 14, 33, 12, 21, 1, 8); fill(A, (15, 32), (1, 8), (13, 20)); fill(B, (14, 33), (9, 9), (12, 21)); crenel(14, 33, 12, 21, 10)
    fill(P, (15, 32), (0, 0), (13, 20)); fill("red_nether_bricks", (22, 25), (0, 0), (14, 22))
    for x in (17, 20, 27, 30):
        for z in (15, 18): fill(BAS, (x, x), (1, 8), (z, z))
        for y in (4, 5): put(GLOW, x, y, 21)
    fill(A, (22, 25), (1, 5), (21, 21)); put(C, 21, 6, 21); put(C, 26, 6, 21)
    for x in (18, 23, 29): put(HANG, x, 8, 16)
    fill(P, (21, 26), (1, 1), (13, 13)); put("gold_block", 22, 1, 13); put("gold_block", 25, 1, 13); fill("gilded_blackstone", (23, 24), (1, 3), (13, 13))
    chest(16, 13, "south"); chest(19, 13, "south"); chest(28, 13, "south"); chest(31, 13, "south")
    ring(B, 18, 29, 11, 20, 10, 18); fill(A, (19, 28), (10, 18), (12, 19)); fill(B, (18, 29), (19, 19), (11, 20)); fill(B, (19, 28), (14, 14), (12, 19)); crenel(18, 29, 11, 20, 20)
    fill(A, (23, 24), (10, 12), (20, 20)); put(HANG, 23, 13, 15); put(HANG, 23, 18, 15)
    for x in (20, 27):
        for y in (12, 13, 16, 17): put(GLOW, x, y, 20); put(GLOW, x, y, 11)
    for z in (14, 17):
        for y in (12, 13, 16, 17): put(GLOW, 18, y, z); put(GLOW, 29, y, z)
    for x in (18, 28):
        for z in (11, 19): fill(BAS, (x, x+1), (10, 21), (z, z+1)); fill(P, (x, x+1), (22, 22), (z, z+1)); put(LN, x, 23, z)
    ladder(19, 13, 10, 19, 'east')
    through(47, 7, 1, 7); through(47, 5, 11, 10, 9)
    for x in (1, 46): fill(A, (x, x), (7, 8), (20, 26))
    fill(B, (12, 13), (9, 9), (20, 21)); fill(B, (34, 35), (9, 9), (20, 21)); fill(A, (17, 30), (10, 10), (21, 21))
    # Barracks and stores between the walls.
    for x0, x1, door in ((4, 8, 8), (39, 43, 39)):
        ring(B, x0, x1, 34, 40, 1, 3); fill(SL, (x0, x1), (4, 4), (34, 40)); fill(A, (door, door), (1, 2), (39, 39)); put(HANG, x0+2, 3, 37) ; fill(B, (x0+2, x0+2), (4, 4), (37, 37))
        ring(B, x0, x1, 10, 18, 1, 3); fill(SL, (x0, x1), (4, 4), (10, 18)); fill(A, (door, door), (1, 2), (14, 14)); put(HANG, x0+2, 3, 14); fill(B, (x0+2, x0+2), (4, 4), (14, 14))
    chest(5, 11, "south"); chest(42, 11, "south")
    for x in (16, 31):
        for z in (24, 33): post(x, z)
    for x in (20, 27): post(x, 40)
    for x in (6, 41): post(x, 30)
    # Portal.
    fill("obsidian", (22, 25), (0, 4), (28, 28)); fill("nether_portal[axis=x]", (23, 24), (1, 3), (28, 28))
    for x, z in ((24, 16), (21, 23), (26, 23), (23, 39), (23, 12), (23, 5)):
        mob("piglin_brute", x, 10 if z == 12 else 1, z)
    for x, y, z in ((12, 7, 46), (35, 7, 46), (1, 7, 14), (46, 7, 14), (1, 7, 32), (46, 7, 32), (15, 10, 36), (32, 10, 36)): mob("piglin", x, y, z, **armed("crossbow"))
    for x, z in ((18, 30), (29, 30), (6, 36), (41, 36), (6, 15), (41, 15), (22, 41), (25, 41)): mob("piglin", x, 1, z, **armed("golden_sword"))


def outpost():
    """The outpost the mod has now, with more room around the portal."""
    E, F = 19, 18
    fill(B, (0, E), (0, 0), (0, F)); fill(P, (8, 11), (0, 0), (0, F)); ring(B, 0, E, 0, F, 1, 4)
    for x in range(3, E-2):
        if min(x, E-x) % 2: put(SL, x, 5, 0); put(SL, x, 5, F)
    for z in range(3, F-2, 2): put(SL, 0, 5, z); put(SL, E, 5, z)
    for z in (0, F): fill(A, (9, 10), (1, 3), (z, z)); put(C, 8, 1, z); put(C, 11, 1, z)
    for x in (0, E-2):
        for z in (0, F-2):
            fill(B, (x, x+2), (1, 5), (z, z+2)); put(LN, x+1, 6, z+1)
            for a in (x, x+2):
                for b in (z, z+2): put(WL, a, 6, b)
    # Deck for crossbows.
    fill(B, (1, 3), (1, 2), (6, 12))
    for z in (6, 12): stair("west", 5, 1, z); put(B, 4, 1, z); stair("west", 4, 2, z)
    for z in (8, 10): put(WL, 3, 3, z)
    # Keep.
    fill(B, (15, 18), (1, 3), (6, 6)); fill(B, (15, 18), (1, 3), (12, 12)); fill(SL, (15, 18), (4, 4), (6, 12))
    for z in (7, 11): fill(B, (15, 15), (1, 3), (z, z))
    put("gold_block", 18, 1, 8); put("gold_block", 18, 1, 10); put(HANG, 17, 3, 9); put(B, 17, 4, 9); put("gilded_blackstone", 18, 0, 9); chest(18, 9, "west")
    for x in (6, 13):
        for z in (4, 14): post(x, z)
    portal(8, 9)
    mob("piglin", 2, 3, 7, **bow); mob("piglin", 2, 3, 11, **bow); mob("piglin", 9, 1, 2, **sword); mob("piglin", 10, 1, 16, **sword); mob("piglin_brute", 16, 1, 9)


def ring_fort():
    """A round wall with a drum tower at the back. The brute is on its ground floor, the chest upstairs."""
    RED = "red_nether_bricks"; dist = lambda x, z, cx, cz: ((x-cx)**2 + (z-cz)**2)**.5
    fill(GROUND, (0, 19), (0, 0), (0, 19))
    for x in range(20):
        for z in range(20):
            d = dist(x, z, 9.5, 9.5)
            if d > 10: continue
            fill(B, (x, x), (0, 0), (z, z))
            if d > 8.6:
                fill(B, (x, x), (1, 3), (z, z)); put(RED, x, 4, z)
                if d > 9.2 and (min(x, 19-x)+min(z, 19-z)) % 2: put(SL, x, 5, z)
    fill(P, (8, 11), (0, 0), (6, 19)); fill(P, (12, 19), (0, 0), (9, 10))
    for x in (3, 16):
        for z in (3, 16): fill(BAS, (x, x), (1, 5), (z, z)); put(LN, x, 6, z)
    for x in (8, 11): fill(BAS, (x, x), (1, 5), (19, 19)); put(LN, x, 6, 19)
    fill(A, (9, 10), (1, 3), (18, 19)); fill(A, (18, 19), (1, 3), (9, 10))
    # Drum tower.
    for x in range(6, 14):
        for z in range(0, 7):
            d = dist(x, z, 9.5, 3)
            if d > 3.7: continue
            fill(A, (x, x), (1, 12), (z, z)); put(P, x, 0, z); put("crimson_planks", x, 5, z); put(RED, x, 10, z)
            if d > 2.6:
                fill(B, (x, x), (1, 8), (z, z)); fill(RED, (x, x), (9, 10), (z, z))
                if d > 3: put(B if (min(x, 19-x)+z) % 2 else SL, x, 11, z)
    fill(A, (9, 10), (1, 3), (6, 6)); put(C, 8, 3, 6); put(C, 11, 3, 6)
    for x in (8, 11): fill(GLOW, (x, x), (7, 8), (6, 6))
    fill(GLOW, (13, 13), (7, 8), (3, 3)); fill(GLOW, (6, 6), (7, 8), (3, 3))
    ladder(7, 3, 1, 10, "east"); put(HANG, 10, 4, 3); put(HANG, 10, 9, 3); put(WL, 11, 11, 2); put(LN, 11, 12, 2)
    chest(9, 1, "south", 6); put("gold_block", 10, 6, 1); put("gilded_blackstone", 8, 6, 1)
    for x in (6, 13):
        for z in (9, 15): post(x, z)
    put(FIRE, 15, 1, 6); put(BARREL, 5, 1, 4); put(BARREL, 4, 1, 5); portal(8, 12)
    mob("piglin_brute", 10, 1, 3); mob("piglin", 9, 11, 4, **bow); mob("piglin", 14, 1, 6, **bow); mob("piglin", 3, 1, 9, **sword); mob("piglin", 17, 1, 10, **sword)


FENCE, PL, CS = "nether_brick_fence", "crimson_planks", "crimson_slab[type=bottom,waterlogged=false]"


def path(xs, zs, y=0): fill(P, xs, (y, y), zs)


def camp_outcrop():
    ground(); portal(9, 5)
    for x in range(8):
        for z in range(10):
            h = int(5.6 - 1.15*((x-3)**2 + (z-4)**2)**.5 + rng.random())
            for y in range(1, min(h, 5)+1): put(rng.choice(["basalt[axis=y]", "basalt[axis=y]", "blackstone"]), x, y, z)
    fill(A, (3, 7), (1, 2), (4, 5)); put(LN, 3, 1, 4); put(CS, 3, 1, 5); put(CS, 4, 1, 5)
    put(FIRE, 7, 1, 9); put(BARREL, 8, 1, 2); post(12, 9); mob("piglin", 6, 1, 9, **sword); mob("piglin", 6, 1, 4, **bow)


def watch_bridge():
    ground(); path((6, 7), (0, 13)); portal(5, 6)
    for x in (0, 10):
        ring(B, x, x+3, 5, 8, 1, 5); fill(A, (x+1, x+2), (1, 5), (6, 7)); fill(B, (x, x+3), (6, 6), (5, 8)); crenel(x, x+3, 5, 8, 7)
        for a in (x, x+3):
            for z in (5, 8): fill(BAS, (a, a), (1, 7), (z, z)); put(LN, a, 8, z)
        fill(A, (x+2, x+2), (1, 2), (8, 8))
    fill(PL, (4, 9), (6, 6), (5, 8)); fill(FENCE, (4, 9), (7, 7), (5, 5)); fill(FENCE, (4, 9), (7, 7), (8, 8))
    fill(A, (3, 3), (7, 7), (6, 7)); fill(A, (10, 10), (7, 7), (6, 7))
    ladder(1, 6, 1, 6, "east"); chest(12, 6, "south"); put(HANG, 11, 5, 6); put(HANG, 2, 5, 6)
    post(1, 12); post(12, 1); post(12, 12); mob("piglin", 6, 7, 6, **bow); mob("piglin", 3, 1, 11, **sword); mob("piglin", 10, 1, 2, **sword)


def watch_ruin():
    ground(); portal(8, 7)
    for x in range(6):
        for z in range(6):
            put(B, x, 0, z)
            if x in (0, 5) or z in (0, 5):
                h = 9 - (x+z)*.8 + (rng.random()*1.5 if x+z > 5 else 0); fill(B, (x, x), (1, max(1, int(h))), (z, z))
            elif x+z <= 5: put(PL, x, 4, z)
    fill(A, (5, 5), (1, 4), (2, 3)); ladder(1, 4, 1, 4, "east"); chest(2, 1, "south", 5); put(HANG, 2, 3, 2)
    for x, z, h in ((6, 4, 2), (7, 4, 1), (6, 5, 1), (4, 6, 2), (5, 6, 1), (3, 7, 1), (7, 2, 1), (2, 6, 1), (6, 7, 1)): fill(B, (x, x), (1, h), (z, z))
    for x, z in ((8, 3), (5, 7), (1, 7)): put(SL, x, 1, z)
    put(FIRE, 3, 1, 10); post(13, 11); post(13, 2); post(6, 11)
    mob("piglin", 1, 5, 1, **bow); mob("piglin", 4, 1, 10, **sword); mob("piglin", 13, 1, 4, **sword)


def longhouse():
    ground(); path((9, 10), (7, 19)); path((11, 19), (13, 14)); portal(8, 13)
    fill(P, (2, 17), (0, 0), (1, 6)); fill("red_nether_bricks", (4, 15), (0, 0), (3, 4))
    ring(PL, 2, 17, 1, 6, 1, 4)
    for x in (2, 17): fill(PL, (x, x), (5, 5), (2, 5)); fill(PL, (x, x), (6, 6), (3, 4)); put(GLOW, x, 5, 3); put(GLOW, x, 5, 4)
    for x in (2, 7, 12, 17):
        for z in (1, 6): fill(BAS, (x, x), (1, 4), (z, z))
    T = "crimson_stairs[facing=%s,half=bottom,shape=straight,waterlogged=false]"
    for i in range(3): fill(T % "south", (1, 18), (4+i, 4+i), (i, i)); fill(T % "north", (1, 18), (4+i, 4+i), (7-i, 7-i))
    fill(PL, (1, 18), (7, 7), (3, 4)); fill(A, (9, 10), (1, 3), (6, 6))
    for x in (5, 14): fill(GLOW, (x, x), (2, 3), (6, 6)); put(HANG, x, 6, 3)
    cots(3, (2, 5)); chest(16, 3, "west"); put("gold_block", 16, 1, 2); put(BARREL, 16, 1, 5)
    for x in (0, 19): fill(FENCE, (x, x), (1, 1), (4, 19))
    fill(FENCE, (0, 19), (1, 1), (19, 19)); fill(FENCE, (0, 1), (1, 1), (4, 4)); fill(FENCE, (18, 19), (1, 1), (4, 4))
    for x, z in ((0, 4), (19, 4), (0, 19), (19, 19), (0, 12), (8, 19), (11, 19), (19, 12), (19, 15)): fill(BAS, (x, x), (1, 2), (z, z)); put(LN, x, 3, z)
    fill(A, (9, 10), (1, 1), (19, 19)); fill(A, (19, 19), (1, 1), (13, 14))
    put(FIRE, 16, 1, 10); put(BARREL, 2, 1, 17); put(BARREL, 1, 1, 17)
    for x in (6, 13):
        for z in (10, 16): post(x, z)
    mob("piglin_brute", 14, 1, 3); mob("piglin", 2, 1, 16, **bow); mob("piglin", 17, 1, 9, **bow); mob("piglin", 3, 1, 9, **sword); mob("piglin", 16, 1, 18, **sword)


def trench():
    """The ground is at y 3, so that the trench has somewhere to go."""
    G = 3; fill("blackstone", (0, 19), (0, 2), (0, 19)); fill(B, (0, 19), (G, G), (0, 19)); path((8, 11), (8, 19), G); path((8, 19), (12, 13), G)
    ring(B, 0, 19, 0, 19, 4, 7); crenel(0, 19, 0, 19, 8)
    for x in (0, 17):
        for z in (0, 17): fill(B, (x, x+2), (4, 8), (z, z+2)); put(WL, x+1, 9, z+1); put(LN, x+1, 10, z+1)
    fill(A, (1, 18), (1, G), (5, 7)); fill("magma_block", (1, 18), (0, 0), (6, 6)); fill(PL, (9, 10), (G, G), (5, 7)); fill(PL, (3, 3), (G, G), (5, 7)); fill(PL, (16, 16), (G, G), (5, 7))
    ladder(6, 7, 1, G, "north"); ladder(13, 7, 1, G, "north"); put(LN, 5, 1, 5); put(LN, 14, 1, 5)
    for x in (4, 5, 7, 12, 14, 15): put(WL, x, 4, 4)
    for x in (7, 12): fill(BAS, (x, x), (4, 8), (1, 1)); put(LN, x, 9, 1)
    fill("red_nether_bricks", (9, 10), (G, G), (1, 4)); chest(10, 1, "south", 4); put("gold_block", 9, 4, 1); put("gold_block", 11, 4, 1); put(BARREL, 4, 4, 1)
    fill(A, (9, 10), (4, 6), (19, 19)); fill(A, (19, 19), (4, 6), (12, 13)); portal(8, 13)
    for x, y, z, b in list((x, y, z, b) for (x, y, z), b in blocks.items() if b == "obsidian" or "nether_portal" in b): put(A if y > G else B if y == G else "blackstone", x, y, z)
    fill("obsidian", (8, 11), (G, G+4), (13, 13)); fill("nether_portal[axis=x]", (9, 10), (G+1, G+3), (13, 13))
    for x in (6, 13):
        for z in (10, 16): put(WL, x, 4, z); put(LN, x, 5, z)
    mob("piglin_brute", 10, 4, 3); mob("piglin", 5, 4, 3, **bow); mob("piglin", 14, 4, 3, **bow); mob("piglin", 2, 4, 14, **sword); mob("piglin", 17, 4, 15, **sword)


def smelter():
    fill(B, (0, 23), (0, 0), (0, 23)); path((10, 13), (6, 23)); path((14, 23), (12, 15)); ring(B, 0, 23, 0, 23, 1, 4); crenel(0, 23, 0, 23, 5)
    for i in (0, 4, 8, 15, 19, 23):
        for a, b in ((i, 0), (i, 23), (0, i), (23, i)): fill(BAS, (a, a), (1, 5), (b, b)); put(LN, a, 6, b)
    gate(10, 13, 23, 23); gate(23, 23, 12, 15); portal(10, 14)
    for x in (4, 17):
        ring("red_nether_bricks", x, x+2, 2, 4, 1, 11); fill("magma_block", (x+1, x+1), (1, 11), (3, 3)); fill(B, (x, x+2), (12, 12), (2, 4)); put(FIRE, x+1, 13, 3)
        put("magma_block", x+1, 2, 4); put("magma_block", x+1, 3, 4)
    fill(B, (7, 16), (5, 5), (2, 5)); fill(BAS, (7, 7), (1, 4), (5, 5)); fill(BAS, (16, 16), (1, 4), (5, 5)); fill(B, (7, 16), (1, 4), (2, 2))
    fill("blast_furnace[facing=south,lit=true]", (8, 15), (1, 1), (3, 3)); fill("blast_furnace[facing=south,lit=true]", (10, 13), (2, 2), (3, 3)); fill(FENCE, (8, 15), (6, 6), (5, 5))
    put(HANG, 9, 4, 4); put(HANG, 14, 4, 4); ladder(16, 4, 1, 5, "west")
    for x, y, z, b in ((19, 1, 8, "gold_block"), (20, 1, 8, "gold_block"), (19, 2, 8, "gold_block"), (20, 1, 7, "raw_gold_block"), (3, 1, 9, "raw_gold_block"), (4, 1, 9, "raw_gold_block"), (3, 1, 10, "raw_gold_block"), (3, 2, 9, "raw_gold_block")): put(b, x, y, z)
    chest(21, 8, "south"); chest(2, 20, "east"); put(BARREL, 2, 1, 21); put(BARREL, 3, 1, 21); post(8, 11); post(15, 11); post(8, 18); post(15, 18)
    mob("piglin_brute", 11, 1, 6); mob("piglin_brute", 20, 1, 10)
    for x, y, z, w in ((9, 6, 4, bow), (14, 6, 4, bow), (4, 1, 14, sword), (4, 1, 19, sword), (8, 1, 21, sword), (17, 1, 20, sword)): mob("piglin", x, y, z, **w)


def hoglin_pen():
    fill(B, (0, 23), (0, 0), (0, 23)); path((8, 11), (0, 23)); ring(B, 0, 23, 0, 23, 1, 4); crenel(0, 23, 0, 23, 5)
    for x in (0, 21):
        for z in (0, 21): tower(x, x+2, z, z+2, 6)
    gate(9, 10, 0, 0, 3); gate(9, 10, 23, 23, 3); portal(8, 15)
    fill("crimson_nylium", (14, 22), (0, 0), (1, 8)); fill(FENCE, (14, 14), (1, 1), (1, 8)); fill(FENCE, (14, 22), (1, 1), (8, 8))
    put("crimson_fence_gate[facing=south,in_wall=false,open=false,powered=false]", 18, 1, 8)
    for x in (15, 20): fill(BAS, (x, x), (1, 4), (3, 3)); put(HANG, x-1 if x > 15 else x+1, 4, 2)
    fill(CS, (15, 20), (5, 5), (1, 3)); put(PL, 16, 5, 2); put(PL, 19, 5, 2)
    hut(0, 6, 4, 13, 3, (6, 9)); cots(1, (8, 10, 12)); chest(1, 6, "east"); hut(17, 23, 13, 19, 3, (17, 16)); chest(22, 16, "west"); put(BARREL, 22, 1, 15); put(BARREL, 22, 1, 17); put("gold_block", 22, 1, 14)
    put(FIRE, 14, 1, 21); post(7, 4); post(12, 4); post(7, 19); post(12, 19); post(13, 11)
    mob("hoglin", 17, 1, 5); mob("hoglin", 19, 1, 6); mob("piglin_brute", 4, 1, 9); mob("piglin_brute", 20, 1, 16)
    for x, z, w in ((12, 6, sword), (16, 10, bow), (3, 19, sword), (15, 21, bow)): mob("piglin", x, 1, z, CannotHunt=Byte(1), **w)


def terrace():
    fill(B, (0, 23), (0, 0), (0, 23)); fill(B, (0, 23), (1, 3), (0, 10)); path((10, 13), (14, 23)); path((0, 9), (17, 18)); path((10, 13), (6, 10), 3)
    ring(B, 0, 23, 0, 23, 1, 5)
    for x in (0, 23): fill(B, (x, x), (6, 7), (0, 10))
    fill(B, (0, 23), (4, 7), (0, 0))
    for i in range(0, 24, 2): put(SL, i, 8, 0); put(SL, 23-i, 6, 23)
    for x in (0, 23):
        for z in range(2, 11, 2): put(SL, x, 8, z)
        for z in range(12, 22, 2): put(SL, x, 6, z)
    for x in (0, 20): tower(x, x+3, 20, 23, 7); tower(x, x+3, 0, 3, 10)
    for i, z in ((1, 13), (2, 12), (3, 11)):
        for x in range(10, 14):
            if i > 1: fill(B, (x, x), (1, i-1), (z, z))
            stair("north", x, i, z)
        for x in (9, 14): fill(B, (x, x), (1, i), (z, z))
    for x in (9, 14): put(WL, x, 2, 13); put(LN, x, 3, 13)
    for x in range(1, 23):
        if x not in (10, 11, 12, 13): put(WL if x % 3 else B, x, 4, 10)
    ring(B, 7, 16, 1, 5, 4, 7); fill(SL, (7, 16), (8, 8), (1, 5)); put(B, 11, 8, 3); put(HANG, 11, 7, 3); fill(A, (11, 12), (4, 6), (5, 5)); fill("red_nether_bricks", (11, 12), (3, 3), (2, 5))
    for x in (9, 14): fill(GLOW, (x, x), (5, 6), (5, 5)); chest(x, 2, "south", 4)
    for x in (7, 16): fill(BAS, (x, x), (4, 8), (5, 5)); put(LN, x, 9, 5)
    put("gold_block", 11, 4, 2); put("gold_block", 12, 4, 2)
    gate(10, 13, 23, 23); gate(0, 0, 17, 18, 3); portal(10, 17); put(FIRE, 19, 1, 15); put(BARREL, 21, 1, 12); put(BARREL, 22, 1, 12); post(7, 15); post(16, 15); post(7, 20); post(16, 20)
    mob("piglin_brute", 11, 4, 4); mob("piglin_brute", 4, 4, 6)
    for x, y, z, w in ((6, 4, 9, bow), (17, 4, 9, bow), (3, 1, 16, sword), (20, 1, 16, sword), (18, 4, 7, sword), (20, 1, 18, sword)): mob("piglin", x, y, z, **w)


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


def full(p):
    return p in blocks and blocks[p] != AIR and not blocks[p].split("[")[0].endswith(
        ("_wall", "_stairs", "_slab", "lantern", "chest", "nether_portal", "campfire", "ladder", "_fence", "_gate"))


def check():
    """What is wrong with the design: things a player can't get to, or that would drop off."""
    def name(p):
        return blocks.get(p, AIR).split("[")[0]

    def free(p):
        return name(p) in (AIR, "ladder", "nether_portal") or name(p).endswith("_gate") or blocks[p] == HANG

    def stand(p):
        x, y, z = p
        under = name((x, y - 1, z))
        if name(p).endswith("_slab"):
            return free((x, y + 1, z)) and free((x, y + 2, z))
        return free(p) and free((x, y + 1, z)) and (name(p) == "ladder" or under not in (
            AIR, "nether_portal", "campfire", "lantern") and not under.endswith(("_wall", "_fence")))

    start = min(p for p in blocks if name(p) == "nether_portal")
    seen, queue, out, wrong = {start}, deque([start]), False, []
    while queue:
        x, y, z = queue.popleft()
        steps = [(x, y + 1, z), (x, y - 1, z)] if "ladder" in (name((x, y, z)), name((x, y - 1, z))) else []
        for a, c in ((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)):
            if not (0 <= a < size[0] and 0 <= c < size[2]):
                out = out or y == start[1]
                continue
            steps.append((a, y, c))
            if free((x, y + 2, z)):
                steps.append((a, y + 1, c))
            for drop in range(1, 4):
                if not all(free((a, y + 1 - i, c)) for i in range(drop + 1)):
                    break
                steps.append((a, y - drop, c))
        for p in steps:
            if p not in seen and stand(p):
                seen.add(p)
                queue.append(p)
    if not out:
        wrong.append("no way out")
    for (x, y, z), block in blocks.items():
        kind = name((x, y, z))
        if kind == "chest" and (full((x, y + 1, z)) or not any(
                (x + a, y + b, z + c) in seen for a, c in ((1, 0), (-1, 0), (0, 1), (0, -1)) for b in (-1, 0, 1))):
            wrong.append(f"chest out of reach at {x, y, z}")
        if kind == "lantern" and name((x, y + (1 if block == HANG else -1), z)) == AIR:
            wrong.append(f"loose lantern at {x, y, z}")
        if kind == "ladder":
            a, c = {"east": (-1, 0), "west": (1, 0), "north": (0, 1), "south": (0, -1)}[block.split("facing=")[1].split(",")[0]]
            if not full((x + a, y, z + c)):
                wrong.append(f"loose ladder at {x, y, z}")
    wrong += [f"guard out of reach at {x, y, z}" for x, y, z, _ in entities if (int(x), int(y), int(z)) not in seen]
    wrong += [f"block outside at {p}" for p in blocks if not all(0 <= p[i] < size[i] for i in range(3))]
    return wrong


# Levels, and how likely each is, are in OutpostDesign.java.
DESIGNS = [
    (1, "rubble", rubble, (10, 6, 9)),
    (2, "camp_walls", camp_walls, (12, 6, 11)),
    (2, "camp_tent", camp_tent, (13, 6, 11)),
    (2, "camp_stash", camp_supply, (12, 6, 11)),
    (2, "camp_outcrop", camp_outcrop, (14, 7, 12)),
    (3, "watchpost_tower", watch_tower, (14, 10, 13)),
    (3, "watchpost_lookout", watch_lookout, (14, 11, 13)),
    (3, "watchpost_bridge", watch_bridge, (14, 10, 14)),
    (3, "watchpost_ruin", watch_ruin, (15, 11, 13)),
    (4, "outpost", outpost, (20, 8, 19)),
    (4, "ring_fort", ring_fort, (20, 13, 20)),
    (4, "longhouse", longhouse, (20, 9, 20)),
    (4, "trench", trench, (20, 12, 20)),
    (5, "walled_yard", yard, (24, 11, 24)),
    (5, "smelting_yard", smelter, (24, 15, 24)),
    (5, "hoglin_pen", hoglin_pen, (24, 10, 24)),
    (5, "terraced_yard", terrace, (24, 14, 24)),
    (6, "stronghold", stronghold_back, (24, 16, 24)),
    (6, "twin_towers", twin_towers, (24, 19, 24)),
    (7, "corner_stronghold", stronghold_corner, (24, 19, 24)),
    (7, "ziggurat", ziggurat, (24, 17, 26)),
    (8, "fort", fort, (32, 18, 32)),
    (9, "full_fort", full_fort, (36, 19, 36)),
    (10, "citadel", citadel, (48, 26, 48)),
]


def main():
    global size, loot
    only = set(sys.argv[1:])
    unknown = only - {name for _, name, _, _ in DESIGNS}
    if unknown:
        sys.exit(f"no such design: {', '.join(sorted(unknown))}")
    OUT.mkdir(parents=True, exist_ok=True)
    failed = False
    for level, name, design, size in DESIGNS:
        if only and name not in only:
            continue
        rng.seed(1)
        loot = "outpost" if level <= 4 else "stronghold" if level <= 7 else "fort"
        blocks.clear()
        block_nbt.clear()
        entities.clear()
        blocks.update({(x, y, z): AIR for y in range(size[1]) for z in range(size[2]) for x in range(size[0])})
        design()
        wrong = check()
        if wrong:
            failed = True
            print(f"{name}: NOT WRITTEN: {'; '.join(wrong)}")
            continue
        palette = sorted(set(blocks.values()))
        index = {block: i for i, block in enumerate(palette)}
        root = {
            "size": list(size),
            "palette": [state(block) for block in palette],
            "blocks": [{"pos": list(pos), "state": index[block],
                        **({"nbt": block_nbt[pos]} if pos in block_nbt else {})} for pos, block in blocks.items()],
            "entities": [{"pos": [x, y, z], "blockPos": [int(x), int(y), int(z)], "nbt": tag}
                         for x, y, z, tag in entities],
            "DataVersion": DATA_VERSION,
        }
        (OUT / f"{name}.nbt").write_bytes(gzip.compress(b"\x0a\0\0" + nbt(root)[1], mtime=0))
        print(f"{name}: level {level}, {'x'.join(map(str, size))}, {len(entities)} mobs, {len(block_nbt)} chests")
    sys.exit(failed)


if __name__ == "__main__":
    main()
