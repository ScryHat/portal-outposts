package com.scryhat.portaloutposts;

/** What decides the highest level a ruined portal can lead to. */
public enum OutpostMode {
	/** Rises as the world gets older. */
	WORLD_AGE,
	/** Rises with the ruined portal's distance from the world spawn. */
	DISTANCE,
	/** Rises with every outpost the player has found. */
	OUTPOSTS_FOUND,
	/** Anything from the start, and every design is as likely as any other. */
	CHAOS;

	/** The number that stands for this mode in the game rule, as game rules can't be words. */
	public int number() {
		return ordinal() + 1;
	}

	public static OutpostMode byNumber(int number) {
		return values()[number - 1];
	}

	/**
	 * Nothing for the first 5% of the time, then level 1. The other levels are spread evenly after that.
	 *
	 * @param days the world's age
	 * @param lastDay the day the highest level is added
	 */
	public static int levelByAge(long days, int lastDay) {
		// In twentieths of a day, so that there is nothing to round.
		long since = days * 20 - lastDay;
		return since < 0 ? 0 : limit(1 + since * (OutpostDesign.MAX_LEVEL - 1) / (lastDay * 19L));
	}

	/** One level for every so many blocks, and nothing closer than that. */
	public static int levelByDistance(double blocks, int blocksPerLevel) {
		return limit((long) (blocks / blocksPerLevel));
	}

	/** The first one is level 1, and each raises it by one for the next. */
	public static int levelByFound(int found) {
		return limit(1L + found);
	}

	private static int limit(long level) {
		return (int) Math.clamp(level, 0, OutpostDesign.MAX_LEVEL);
	}
}
