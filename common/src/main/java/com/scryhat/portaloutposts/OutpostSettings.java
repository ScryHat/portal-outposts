package com.scryhat.portaloutposts;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * What {@code config/portaloutposts.json} says about one design. The file is read again for each new outpost, so
 * changes don't need a restart.
 *
 * @param piglins how many there are, or null for as many as the design has
 * @param brutes the same for piglin brutes
 * @param chests how many of the design's chests there are at most, or null for all
 * @param lootTable what is in the chests, or null for what the design says
 * @param lootAmount how many times the loot table is rolled for each chest. For 1.5, half of the second roll is kept
 * @param lockedChestPercent how likely each chest is to be locked, if Lockbox is installed
 * @param lock Lockbox's name for how hard the locks are
 */
public record OutpostSettings(@Nullable Integer piglins, @Nullable Integer brutes, @Nullable Integer chests,
		@Nullable Identifier lootTable, double lootAmount, int lockedChestPercent, String lock) {
	public static final int MAX_GUARDS = 100;
	public static final int MAX_CHESTS = 100;
	public static final int MAX_LOOT_AMOUNT = 10;
	public static final List<String> LOCKS = List.of("novice", "apprentice", "journeyman", "expert", "master");

	private static final int DEFAULT_LOCKED_CHEST_PERCENT = 25;
	private static final Set<String> KEYS = Set.of("piglins", "brutes", "chests", "loot_table", "loot_amount",
			"locked_chest_percent", "lock");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	@Nullable
	private static Path file;

	/** Writes the file if there is none yet, and logs what is wrong with it otherwise. */
	static void init(Path configFolder) {
		file = configFolder.resolve(PortalOutposts.MOD_ID + ".json");
		try {
			if (Files.notExists(file)) {
				Files.createDirectories(configFolder);
				Files.writeString(file, GSON.toJson(defaults()) + "\n");
			}
		} catch (IOException e) {
			PortalOutposts.LOGGER.error("Can't write {}", file, e);
		}
		JsonObject designs = read(file);
		for (String name : designs.keySet()) {
			OutpostDesign.ALL.stream().filter(design -> design != OutpostDesign.NONE && design.name().equals(name)).findFirst()
					.ifPresentOrElse(design -> parse(design, designs),
							() -> PortalOutposts.LOGGER.warn("{}: there is no outpost called {}", file, name));
		}
	}

	/** The current settings of this design. */
	public static OutpostSettings of(OutpostDesign design) {
		return parse(design, file == null ? new JsonObject() : read(file));
	}

	/** Every design with what it has by default. */
	public static JsonObject defaults() {
		JsonObject designs = new JsonObject();
		for (OutpostDesign design : OutpostDesign.ALL) {
			if (design == OutpostDesign.NONE) {
				continue;
			}
			JsonObject json = new JsonObject();
			json.addProperty("piglins", design.piglins());
			json.addProperty("brutes", design.brutes());
			if (design.chests() > 0) {
				json.addProperty("chests", design.chests());
				json.addProperty("loot_table", design.lootTable().toString());
				json.addProperty("loot_amount", 1);
				json.addProperty("locked_chest_percent", DEFAULT_LOCKED_CHEST_PERCENT);
				json.addProperty("lock", defaultLock(design));
			}
			designs.add(design.name(), json);
		}
		return designs;
	}

	/** Anything that is missing or wrong is as if the file didn't mention it. */
	public static OutpostSettings parse(OutpostDesign design, JsonObject designs) {
		String name = design.name();
		JsonObject json = new JsonObject();
		if (designs.get(name) instanceof JsonObject object) {
			json = object;
		} else if (designs.has(name)) {
			complain(name, designs.get(name), "settings in braces");
		}
		for (String key : json.keySet()) {
			if (!KEYS.contains(key)) {
				PortalOutposts.LOGGER.warn("Outpost settings: {} has an unknown setting {}", name, key);
			}
		}

		Identifier lootTable = null;
		if (json.has("loot_table")) {
			lootTable = isString(json.get("loot_table")) ? Identifier.tryParse(json.get("loot_table").getAsString()) : null;
			if (lootTable == null) {
				complain(name + ".loot_table", json.get("loot_table"), "the name of a loot table");
			}
		}
		String lock = defaultLock(design);
		if (json.has("lock")) {
			if (isString(json.get("lock")) && LOCKS.contains(json.get("lock").getAsString())) {
				lock = json.get("lock").getAsString();
			} else {
				complain(name + ".lock", json.get("lock"), "one of " + LOCKS);
			}
		}
		Double lootAmount = number(name, json, "loot_amount", MAX_LOOT_AMOUNT, false);
		Integer percent = whole(name, json, "locked_chest_percent", 100);
		return new OutpostSettings(whole(name, json, "piglins", MAX_GUARDS), whole(name, json, "brutes", MAX_GUARDS),
				whole(name, json, "chests", MAX_CHESTS), lootTable, lootAmount == null ? 1 : lootAmount,
				percent == null ? DEFAULT_LOCKED_CHEST_PERCENT : percent, lock);
	}

	private static String defaultLock(OutpostDesign design) {
		int level = design.level();
		return LOCKS.get(level <= 4 ? 0 : level <= 6 ? 1 : level == 7 ? 2 : level <= 9 ? 3 : 4);
	}

	private static JsonObject read(Path file) {
		try {
			JsonObject json = GSON.fromJson(Files.readString(file), JsonObject.class);
			return json == null ? new JsonObject() : json;
		} catch (IOException | JsonParseException e) {
			PortalOutposts.LOGGER.error("Can't read {}. Outposts are as by default", file, e);
			return new JsonObject();
		}
	}

	@Nullable
	private static Integer whole(String name, JsonObject json, String key, int max) {
		Double value = number(name, json, key, max, true);
		return value == null ? null : value.intValue();
	}

	@Nullable
	private static Double number(String name, JsonObject json, String key, int max, boolean whole) {
		if (!json.has(key)) {
			return null;
		}
		JsonElement element = json.get(key);
		if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
			double value = element.getAsDouble();
			if (value >= 0 && value <= max && (!whole || value == Math.rint(value))) {
				return value;
			}
		}
		complain(name + "." + key, element, "a " + (whole ? "whole " : "") + "number from 0 to " + max);
		return null;
	}

	private static boolean isString(JsonElement element) {
		return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
	}

	private static void complain(String what, JsonElement value, String expected) {
		PortalOutposts.LOGGER.error("Outpost settings: {} is {}, but should be {}. Using the default", what, value, expected);
	}
}
