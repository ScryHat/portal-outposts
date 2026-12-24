package com.scryhat.portaloutposts;

import java.nio.file.Path;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The loader-neutral half of the mod. The Fabric and NeoForge entrypoints call {@link #init}. */
public final class PortalOutposts {
	public static final String MOD_ID = "portaloutposts";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private PortalOutposts() {
	}

	/**
	 * Runs while the mod is being constructed.
	 *
	 * @param configFolder where the loader keeps mods' settings
	 */
	public static void init(Path configFolder) {
		OutpostSettings.init(configFolder);
		LOGGER.info("Portal Outposts loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
