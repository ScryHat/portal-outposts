package com.scryhat.portaloutposts.mixin;

import com.scryhat.portaloutposts.Guards;
import com.scryhat.portaloutposts.OutpostPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The client says so when the loading screen is gone. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleAcceptPlayerLoad", at = @At("TAIL"))
	private void portaloutposts$loaded(ServerboundPlayerLoadedPacket packet, CallbackInfo info) {
		((OutpostPlayer) player).portaloutposts$arrive(Guards.GRACE_TICKS);
	}
}
