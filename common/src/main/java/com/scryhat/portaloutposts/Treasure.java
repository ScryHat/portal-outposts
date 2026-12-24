package com.scryhat.portaloutposts;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** Sets up the chests of a new outpost. */
public final class Treasure {
	/** Where Lockbox keeps a chest's lock in the chest's data. This mod builds and runs without Lockbox. */
	public static final String LOCK_KEY = "lockbox:tier";
	/** An item of Lockbox, which shows that it is installed. */
	private static final Identifier LOCKPICK = Identifier.fromNamespaceAndPath("lockbox", "lockpick");

	private Treasure() {
	}

	static void apply(ServerLevel level, OutpostSettings settings, List<BlockPos> places) {
		RandomSource random = level.getRandom();
		List<ChestBlockEntity> chests = new ArrayList<>();
		for (BlockPos pos : places) {
			if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
				chests.add(chest);
			}
		}
		while (settings.chests() != null && chests.size() > settings.chests()) {
			ChestBlockEntity chest = chests.remove(random.nextInt(chests.size()));
			// Or its loot would drop.
			chest.setLootTable(null);
			chest.clearContent();
			level.setBlock(chest.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		boolean lockbox = BuiltInRegistries.ITEM.containsKey(LOCKPICK);
		for (ChestBlockEntity chest : chests) {
			setLoot(level, chest, settings);
			// Last, because Lockbox keeps things from being put in locked chests.
			if (lockbox && random.nextInt(100) < settings.lockedChestPercent()) {
				lock(level, chest, settings.lock());
			}
		}
	}

	private static void setLoot(ServerLevel level, ChestBlockEntity chest, OutpostSettings settings) {
		if (settings.lootTable() != null) {
			ResourceKey<LootTable> table = ResourceKey.create(Registries.LOOT_TABLE, settings.lootTable());
			if (level.getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE).get(table).isPresent()) {
				chest.setLootTable(table);
			} else {
				PortalOutposts.LOGGER.error("There is no loot table {}. Using the design's own", settings.lootTable());
			}
		}
		// Rolled when someone opens the chest, as usual, unless there is to be more or less.
		if (settings.lootAmount() != 1 && chest.getLootTable() != null) {
			fill(level, chest, settings.lootAmount());
		}
	}

	private static void fill(ServerLevel level, ChestBlockEntity chest, double amount) {
		RandomSource random = level.getRandom();
		LootTable table = level.getServer().reloadableRegistries().getLootTable(chest.getLootTable());
		LootParams params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(chest.getBlockPos())).create(LootContextParamSets.CHEST);
		// Stacks the same items together. What doesn't fit is left out.
		SimpleContainer loot = new SimpleContainer(chest.getContainerSize());
		for (double left = amount; left > 0; left--) {
			for (ItemStack stack : table.getRandomItems(params)) {
				if (random.nextDouble() < left) {
					loot.addItem(stack);
				}
			}
		}
		chest.setLootTable(null);
		List<Integer> slots = Util.shuffledCopy(IntStream.range(0, chest.getContainerSize()).boxed().toArray(Integer[]::new), random);
		for (int i = 0; i < slots.size(); i++) {
			chest.setItem(slots.get(i), loot.getItem(i));
		}
	}

	private static void lock(ServerLevel level, ChestBlockEntity chest, String lock) {
		CompoundTag data = chest.saveWithoutMetadata(level.registryAccess());
		data.putString(LOCK_KEY, lock);
		chest.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
		chest.setChanged();
		// Players see the padlock.
		level.sendBlockUpdated(chest.getBlockPos(), chest.getBlockState(), chest.getBlockState(), Block.UPDATE_CLIENTS);
	}
}
