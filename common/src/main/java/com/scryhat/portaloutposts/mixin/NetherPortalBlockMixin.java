package com.scryhat.portaloutposts.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.scryhat.portaloutposts.Outposts;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BlockUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game only creates a portal when the first trip through one finds none to lead to. Travel Restrictions changes
 * the same method, but skips it for exits it has saved, so rebuilding one doesn't get here.
 */
@Mixin(NetherPortalBlock.class)
abstract class NetherPortalBlockMixin {
	@WrapOperation(method = "getExitPortal", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/portal/PortalForcer;createPortal(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction$Axis;)Ljava/util/Optional;"))
	private Optional<BlockUtil.FoundRectangle> portaloutposts$buildOutpost(PortalForcer forcer, BlockPos origin,
			Direction.Axis axis, Operation<Optional<BlockUtil.FoundRectangle>> original,
			@Local(argsOnly = true) ServerLevel newLevel, @Local(argsOnly = true) Entity entity,
			@Local(argsOnly = true, ordinal = 0) BlockPos portalEntryPos) {
		Optional<BlockUtil.FoundRectangle> created = original.call(forcer, origin, axis);
		if (entity.level() instanceof ServerLevel from) {
			created.ifPresent(portal ->
					Outposts.onPortalCreated(entity, from, portalEntryPos, newLevel, portal.minCorner, axis));
		}
		return created;
	}
}
