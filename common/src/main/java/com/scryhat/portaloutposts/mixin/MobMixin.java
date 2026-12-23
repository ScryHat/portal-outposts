package com.scryhat.portaloutposts.mixin;

import com.scryhat.portaloutposts.Guards;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Guards of a new outpost don't notice anything, or move, until a player has had a moment to look around. */
@Mixin(Mob.class)
abstract class MobMixin {
	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void portaloutposts$waitForPlayer(CallbackInfo info) {
		if (Guards.isWaiting((Mob) (Object) this)) {
			info.cancel();
		}
	}
}
