package com.scryhat.portaloutposts.mixin;

import com.scryhat.portaloutposts.Guards;
import com.scryhat.portaloutposts.OutpostPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers when the player came to this dimension, and how many outposts they have found. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements OutpostPlayer {
	@Unique
	private static final String FOUND_KEY = "portaloutposts.found";

	@Unique
	private long portaloutposts$arrivedAt;
	@Unique
	private int portaloutposts$found;

	@Shadow
	public abstract ServerLevel level();

	@Override
	public boolean portaloutposts$justArrived() {
		return level().getGameTime() < portaloutposts$arrivedAt;
	}

	@Override
	public void portaloutposts$arrive(int ticks) {
		portaloutposts$arrivedAt = level().getGameTime() + ticks;
	}

	@Override
	public int portaloutposts$found() {
		return portaloutposts$found;
	}

	@Override
	public void portaloutposts$setFound(int found) {
		portaloutposts$found = found;
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void portaloutposts$save(ValueOutput output, CallbackInfo info) {
		if (portaloutposts$found > 0) {
			output.putInt(FOUND_KEY, portaloutposts$found);
		}
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void portaloutposts$load(ValueInput input, CallbackInfo info) {
		portaloutposts$found = Math.max(0, input.getIntOr(FOUND_KEY, 0));
	}

	/** After death, and when leaving the End. */
	@Inject(method = "restoreFrom", at = @At("TAIL"))
	private void portaloutposts$copy(ServerPlayer old, boolean keepEverything, CallbackInfo info) {
		portaloutposts$found = ((OutpostPlayer) old).portaloutposts$found();
	}

	@Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;",
			at = @At("HEAD"))
	private void portaloutposts$startLoading(TeleportTransition transition, CallbackInfoReturnable<ServerPlayer> info) {
		if (transition.newLevel().dimension() != level().dimension()) {
			portaloutposts$arrive(Guards.MAX_LOADING_TICKS);
		}
	}
}
