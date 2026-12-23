package com.scryhat.portaloutposts.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.scryhat.portaloutposts.Outposts;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Guards stay at their outpost. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	public abstract Set<String> entityTags();

	@ModifyReturnValue(method = "canUsePortal", at = @At("RETURN"))
	private boolean portaloutposts$keepGuards(boolean canUse) {
		return canUse && !entityTags().contains(Outposts.GUARD_TAG);
	}
}
