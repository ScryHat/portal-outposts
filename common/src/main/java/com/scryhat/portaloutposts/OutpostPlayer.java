package com.scryhat.portaloutposts;

/** Added to every {@code ServerPlayer}. */
public interface OutpostPlayer {
	/** Whether the player has only just come to this dimension, or is still looking at the loading screen. */
	boolean portaloutposts$justArrived();

	/** Counts as just arrived for this many ticks from now. */
	void portaloutposts$arrive(int ticks);

	/** How many outposts were built for this player. Saved with the player, and kept after death. */
	int portaloutposts$found();

	void portaloutposts$setFound(int found);
}
