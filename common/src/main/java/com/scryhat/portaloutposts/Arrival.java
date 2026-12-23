package com.scryhat.portaloutposts;

/** Added to every {@code ServerPlayer}. */
public interface Arrival {
	/** Whether the player has only just come to this dimension, or is still looking at the loading screen. */
	boolean portaloutposts$justArrived();

	/** Counts as just arrived for this many ticks from now. */
	void portaloutposts$arrive(int ticks);
}
