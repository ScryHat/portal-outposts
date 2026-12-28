package com.scryhat.portaloutposts;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** What differs between the Minecraft versions the mod is built for. This is the one for 26.1 and 26.2. */
public final class GameVersion {
	private GameVersion() {
	}

	static GameRule<Integer> number(int min, int max, int byDefault) {
		return new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.INT, IntegerArgumentType.integer(min, max),
				GameRuleTypeVisitor::visitInteger, Codec.intRange(min, max), value -> value, byDefault, FeatureFlagSet.of());
	}

	static GameRule<Boolean> toggle(boolean byDefault) {
		return new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.BOOL, BoolArgumentType.bool(),
				GameRuleTypeVisitor::visitBoolean, Codec.BOOL, value -> value ? 1 : 0, byDefault, FeatureFlagSet.of());
	}

	public static StructureTemplateManager templates(ServerLevel level) {
		return level.getServer().getStructureManager();
	}

	static StructureTemplate loadTemplate(HolderGetter<Block> blocks, CompoundTag design) {
		StructureTemplate template = new StructureTemplate();
		template.load(blocks, design);
		return template;
	}

	static boolean hasPieceAt(ServerLevel level, BlockPos pos, TagKey<Structure> structures) {
		// If there is none this is a start that isn't valid, rather than null.
		return level.structureManager().getStructureWithPieceAt(pos, structures).isValid();
	}
}
