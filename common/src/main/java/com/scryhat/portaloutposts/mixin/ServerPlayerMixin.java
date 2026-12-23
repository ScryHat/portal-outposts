package com.scryhat.portaloutposts.mixin;

import com.scryhat.portaloutposts.Arrival;
import com.scryhat.portaloutposts.Guards;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers when the player came to this dimension. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements Arrival {
	@Unique
	private long portaloutposts$arrivedAt;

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

	@Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;",
			at = @At("HEAD"))
	private void portaloutposts$startLoading(TeleportTransition transition, CallbackInfoReturnable<ServerPlayer> info) {
		if (transition.newLevel().dimension() != level().dimension()) {
			portaloutposts$arrive(Guards.MAX_LOADING_TICKS);
		}
	}
}
