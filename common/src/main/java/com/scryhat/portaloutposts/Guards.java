package com.scryhat.portaloutposts;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** Gives players who come through a portal a moment before the guards of a new outpost react. */
public final class Guards {
	/** How long guards wait once a player has arrived and can see them. */
	public static final int GRACE_TICKS = 4 * 20;
	/** They don't wait for a loading screen for longer than this. */
	public static final int MAX_LOADING_TICKS = 30 * 20;

	/** The entity tag of guards that have noticed someone. They never go back to waiting. */
	public static final String AWAKE_TAG = "portaloutposts.awake";

	/** Players this close count. Enough for all of a citadel. */
	private static final double PLAYER_RANGE = 64;

	private Guards() {
	}

	/** Whether this is a guard that doesn't do anything yet. Wakes it up when it's time to. */
	public static boolean isWaiting(Mob mob) {
		if (!mob.entityTags().contains(Outposts.GUARD_TAG) || mob.entityTags().contains(AWAKE_TAG)
				|| !(mob.level() instanceof ServerLevel level)) {
			return false;
		}
		if (mob.getLastHurtByMob() != null) {
			// Attacked, so the others notice too.
			level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(PLAYER_RANGE),
					other -> other.entityTags().contains(Outposts.GUARD_TAG)).forEach(other -> other.addTag(AWAKE_TAG));
			return false;
		}
		boolean anyone = false;
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.distanceToSqr(mob) < PLAYER_RANGE * PLAYER_RANGE) {
				if (((OutpostPlayer) player).portaloutposts$justArrived()) {
					return true;
				}
				anyone = true;
			}
		}
		if (anyone) {
			mob.addTag(AWAKE_TAG);
		}
		return !anyone;
	}
}
