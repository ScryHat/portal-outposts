package com.scryhat.portaloutposts;

import com.mojang.serialization.Codec;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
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

/** What differs between the Minecraft versions the mod is built for. This is the one for 26.4. */
public final class GameVersion {
	private GameVersion() {
	}

	static GameRule<Integer> number(int min, int max, int byDefault) {
		return new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.INT,
				new IntegerArgument(MinMaxBounds.Bounds.between(min, max)), GameRuleTypeVisitor::visitInteger,
				Codec.intRange(min, max), value -> value, byDefault, FeatureFlagSet.of());
	}

	static GameRule<Boolean> toggle(boolean byDefault) {
		return new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.BOOL, BooleanArgument.INSTANCE,
				GameRuleTypeVisitor::visitBoolean, Codec.BOOL, value -> value ? 1 : 0, byDefault, FeatureFlagSet.of());
	}

	public static StructureTemplateManager templates(ServerLevel level) {
		return level.getStructureTemplateManager();
	}

	static StructureTemplate loadTemplate(HolderGetter<Block> blocks, CompoundTag design) {
		return StructureTemplate.load(blocks, design);
	}

	static boolean hasPieceAt(ServerLevel level, BlockPos pos, TagKey<Structure> structures) {
		return level.structureManager().getStructureWithPieceAt(pos, structures) != null;
	}
}
