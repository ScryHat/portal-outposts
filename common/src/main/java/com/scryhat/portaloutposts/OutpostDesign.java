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
			new OutpostDesign(7, "corner_stronghold"),
			new OutpostDesign(8, "fort"),
			new OutpostDesign(9, "full_fort"),
			new OutpostDesign(10, "citadel"));

	/** The highest level in a new world. */
	private static final int FIRST_MAX_LEVEL = 4;
	/** The highest level goes up by one every this many days, once the first days have passed. */
	private static final int DAYS_PER_LEVEL = 10;
	/** With these, everything is possible from day 63, when regional difficulty stops rising with age too. */
	private static final int FIRST_DAYS = 3;

	public Identifier structure() {
		return PortalOutposts.id("outpost/" + name);
	}

	/** How likely this is compared to the others: a bit less for bigger ones. */
	public int tickets() {
		return level <= 3 ? 4 : level <= 6 ? 3 : 2;
	}

	/** The highest level in a world this many days old. */
	public static int maxLevel(long days) {
		return (int) Math.clamp(FIRST_MAX_LEVEL + Math.floorDiv(days - FIRST_DAYS, DAYS_PER_LEVEL), FIRST_MAX_LEVEL,
				MAX_LEVEL);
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
