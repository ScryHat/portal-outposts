package com.scryhat.portaloutposts.fabric;

import com.scryhat.portaloutposts.Outposts;
import com.scryhat.portaloutposts.PortalOutposts;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Fabric entrypoint: registers the common mod's game rules. */
public final class PortalOutpostsFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		PortalOutposts.init();
		Outposts.register((id, rule) -> Registry.register(BuiltInRegistries.GAME_RULE, id, rule));
	}
}
