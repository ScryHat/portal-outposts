package com.scryhat.portaloutposts;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

/**
 * One thing a ruined portal can lead to, from nothing extra at level 0 to a citadel at level 10. Its structure is
 * {@code outpost/<name>}, which a data pack can replace.
 */
public record OutpostDesign(int level, String name) {
	public static final int MAX_LEVEL = 10;

	/** Just the portal. */
	public static final OutpostDesign NONE = new OutpostDesign(0, "none");

	public static final List<OutpostDesign> ALL = List.of(
			NONE,
			new OutpostDesign(1, "rubble"),
			new OutpostDesign(2, "camp_walls"),
			new OutpostDesign(2, "camp_tent"),
			new OutpostDesign(2, "camp_stash"),
			new OutpostDesign(2, "camp_outcrop"),
			new OutpostDesign(3, "watchpost_tower"),
			new OutpostDesign(3, "watchpost_lookout"),
			new OutpostDesign(3, "watchpost_bridge"),
			new OutpostDesign(3, "watchpost_ruin"),
			new OutpostDesign(4, "outpost"),
			new OutpostDesign(4, "ring_fort"),
			new OutpostDesign(4, "longhouse"),
			new OutpostDesign(4, "trench"),
			new OutpostDesign(5, "walled_yard"),
			new OutpostDesign(5, "smelting_yard"),
			new OutpostDesign(5, "hoglin_pen"),
			new OutpostDesign(5, "terraced_yard"),
			new OutpostDesign(6, "stronghold"),
			new OutpostDesign(6, "twin_towers"),
			new OutpostDesign(7, "corner_stronghold"),
			new OutpostDesign(7, "ziggurat"),
			new OutpostDesign(8, "fort"),
			new OutpostDesign(9, "full_fort"),
			new OutpostDesign(10, "citadel"));

	/** Until this day there are only plain portals. Then level 1 is added. */
	private static final int FIRST_DAY = 5;
	/** The day the highest level is added. The others are spread evenly in between. */
	private static final int LAST_DAY = 100;

	public Identifier structure() {
		return PortalOutposts.id("outpost/" + name);
	}

	/** How likely this is compared to the others: a bit less for bigger ones. */
	public int tickets() {
		return level <= 3 ? 4 : level <= 6 ? 3 : 2;
	}

	/** The highest level in a world this many days old. */
	public static int maxLevel(long days) {
		if (days < FIRST_DAY) {
			return 0;
		}
		return (int) Math.min(MAX_LEVEL, 1 + (days - FIRST_DAY) * (MAX_LEVEL - 1) / (LAST_DAY - FIRST_DAY));
	}

	/** Any design up to this level. */
	public static OutpostDesign roll(RandomSource random, int maxLevel) {
		return roll(random, design -> design.level <= maxLevel);
	}

	/** A design one level down, for when this one doesn't fit. */
	public OutpostDesign smaller(RandomSource random) {
		return level <= 1 ? NONE : roll(random, design -> design.level == level - 1);
	}

	private static OutpostDesign roll(RandomSource random, Predicate<OutpostDesign> allowed) {
		List<OutpostDesign> designs = ALL.stream().filter(allowed).toList();
		int ticket = random.nextInt(designs.stream().mapToInt(OutpostDesign::tickets).sum());
		for (OutpostDesign design : designs) {
			ticket -= design.tickets();
			if (ticket < 0) {
				return design;
			}
		}
		throw new AssertionError();
	}
}
