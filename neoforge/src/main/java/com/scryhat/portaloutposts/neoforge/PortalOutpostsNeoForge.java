package com.scryhat.portaloutposts.neoforge;

import com.scryhat.portaloutposts.Outposts;
import com.scryhat.portaloutposts.PortalOutposts;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.RegisterEvent;

/** NeoForge entrypoint: registers the common mod's game rules. */
@Mod(PortalOutposts.MOD_ID)
public final class PortalOutpostsNeoForge {
	public PortalOutpostsNeoForge(IEventBus modBus) {
		PortalOutposts.init(FMLPaths.CONFIGDIR.get());
		modBus.addListener((RegisterEvent event) -> event.register(Registries.GAME_RULE,
				helper -> Outposts.register(helper::register)));
	}
}
