package com.scryhat.portaloutposts;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.BlockUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Builds a guarded outpost around each portal the game creates in the Nether for a ruined portal in the Overworld.
 * Only on natural ground: one player's portal must not carve up what another has built, and a portal rebuilt in its
 * old outpost must not restock it.
 */
public final class Outposts {
	/** The highest level of outpost around new portals in the Nether that lead from a ruined portal. 0 turns them off. */
	public static final GameRule<Integer> MAX_LEVEL = new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.INT,
			new IntegerArgument(MinMaxBounds.Bounds.between(0, OutpostDesign.MAX_LEVEL)), GameRuleTypeVisitor::visitInteger,
			Codec.intRange(0, OutpostDesign.MAX_LEVEL), value -> value, OutpostDesign.MAX_LEVEL, FeatureFlagSet.of());

	/** Bigger outposts have to wait until the world is older. */
	public static final GameRule<Boolean> GROW_WITH_AGE = new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.BOOL,
			BooleanArgument.INSTANCE, GameRuleTypeVisitor::visitBoolean, Codec.BOOL, value -> value ? 1 : 0, true,
			FeatureFlagSet.of());

	/** What an outpost may replace, besides air. */
	public static final TagKey<Block> NATURAL = TagKey.create(Registries.BLOCK, PortalOutposts.id("natural"));

	/** Blocks every design has, and the Nether's own ground doesn't. */
	private static final Set<Block> REMAINS = Set.of(Blocks.POLISHED_BLACKSTONE_BRICKS,
			Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
	/** How far from a new portal those mean that it's in or next to an outpost that is already there. */
	private static final int REMAINS_RANGE = 12;

	/** The entity tag of guards in the design. They would soon wander off through the portal without it. */
	public static final String GUARD_TAG = "portaloutposts.guard";

	/** How far the ground under the floor is filled in, so that it doesn't look paper-thin over a drop. */
	private static final int FOUNDATION_DEPTH = 3;
	/** The corners stand on pillars that reach further down. */
	private static final int PILLAR_DEPTH = 32;
	private static final int PILLAR_WIDTH = 3;
	private static final int TICKS_PER_DAY = 24000;

	private Outposts() {
	}

	/** Each loader calls this when its game rule registry is open. */
	public static void register(BiConsumer<Identifier, GameRule<?>> registry) {
		registry.accept(PortalOutposts.id("max_level"), MAX_LEVEL);
		registry.accept(PortalOutposts.id("grow_with_age"), GROW_WITH_AGE);
	}

	/**
	 * Called when the game has created a portal, before anything arrives through it.
	 *
	 * @param from the level the trip started in
	 * @param entry a block of the portal it started at
	 * @param corner the new portal's lowest portal block, on the negative side
	 * @param axis the horizontal direction it's wide in
	 */
	public static void onPortalCreated(ServerLevel from, BlockPos entry, ServerLevel level, BlockPos corner,
			Direction.Axis axis) {
		if (from.dimension() != Level.OVERWORLD || level.dimension() != Level.NETHER
				|| level.getGameRules().get(MAX_LEVEL) == 0 || !isRuinedPortal(from, entry)) {
			return;
		}
		int maxLevel = level.getGameRules().get(MAX_LEVEL);
		if (level.getGameRules().get(GROW_WITH_AGE)) {
			maxLevel = Math.min(maxLevel, OutpostDesign.maxLevel(from.getOverworldClockTime() / TICKS_PER_DAY));
		}
		buildLargest(level, OutpostDesign.roll(level.getRandom(), maxLevel), corner, axis);
	}

	/**
	 * Builds this design around a portal, or if there is no room, something smaller.
	 *
	 * @return what was built
	 */
	public static OutpostDesign buildLargest(ServerLevel level, OutpostDesign design, BlockPos corner,
			Direction.Axis axis) {
		// Something small would often fit next to an outpost whose portal broke, and restock it.
		if (design != OutpostDesign.NONE && hasRemains(level, corner)) {
			return OutpostDesign.NONE;
		}
		while (design != OutpostDesign.NONE && build(level, design, corner, axis) == null) {
			design = design.smaller(level.getRandom());
		}
		return design;
	}

	/**
	 * Builds this design around a portal, unless something is in the way. Its Nether portal blocks mark where the real
	 * portal goes; they and any obsidian are not placed, as the game has already built those.
	 *
	 * @return where it is, or null if it wasn't built
	 */
	@Nullable
	public static BoundingBox build(ServerLevel level, OutpostDesign design, BlockPos corner, Direction.Axis axis) {
		StructureTemplate template = level.getStructureTemplateManager().get(design.structure()).orElse(null);
		if (template == null) {
			PortalOutposts.LOGGER.error("Structure {} is missing or broken", design.structure());
			return null;
		}

		// The design's portal is wide along x. Either side may face either way.
		boolean flipped = level.getRandom().nextBoolean();
		Rotation rotation = axis == Direction.Axis.X
				? (flipped ? Rotation.CLOCKWISE_180 : Rotation.NONE)
				: (flipped ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90);
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setFinalizeEntities(true)
				.addProcessor(new BlockIgnoreProcessor(
						List.of(Blocks.NETHER_PORTAL, Blocks.OBSIDIAN, Blocks.STRUCTURE_BLOCK, Blocks.STRUCTURE_VOID)));
		BoundingBox marked = BoundingBox.encapsulatingPositions(
				template.filterBlocks(BlockPos.ZERO, settings, Blocks.NETHER_PORTAL).stream()
						.map(StructureTemplate.StructureBlockInfo::pos).toList()).orElse(null);
		if (marked == null) {
			PortalOutposts.LOGGER.error("Structure {} has no Nether portal blocks to mark where the portal goes",
					design.structure());
			return null;
		}

		BlockPos origin = corner.offset(-marked.minX(), -marked.minY(), -marked.minZ());
		BoundingBox box = template.getBoundingBox(settings, origin);
		BoundingBox portal = marked.moved(origin.getX(), origin.getY(), origin.getZ());
		// The game may also have made a platform, one block to each side of the portal.
		if (!canBuild(level, box, portal.inflatedBy(1))) {
			PortalOutposts.LOGGER.debug("No room for {} at {}", design.name(), corner);
			return null;
		}
		sealFluids(level, box);
		template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
		Set<BlockPos> ground = template.filterBlocks(origin, settings, Blocks.STRUCTURE_VOID).stream()
				.map(StructureTemplate.StructureBlockInfo::pos).collect(Collectors.toSet());
		buildFoundation(level, box, ground);
		return box;
	}

	private static boolean hasRemains(ServerLevel level, BlockPos corner) {
		for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-REMAINS_RANGE, -2, -REMAINS_RANGE),
				corner.offset(REMAINS_RANGE, 4, REMAINS_RANGE))) {
			if (REMAINS.contains(level.getBlockState(pos).getBlock())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether the portal stands in a ruined portal. Goes by its lowest corner, as Travel Restrictions does, which also
	 * decides whether it can be lit there.
	 */
	private static boolean isRuinedPortal(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!state.is(Blocks.NETHER_PORTAL)) {
			return false;
		}
		BlockPos corner = BlockUtil.getLargestRectangleAround(pos, state.getValue(NetherPortalBlock.AXIS),
				PortalShape.MAX_WIDTH, Direction.Axis.Y, PortalShape.MAX_HEIGHT,
				other -> level.getBlockState(other) == state).minCorner;
		return level.structureManager().getStructureWithPieceAt(corner, StructureTags.RUINED_PORTAL) != null;
	}

	private static boolean canBuild(ServerLevel level, BoundingBox box, BoundingBox madeByGame) {
		AABB area = AABB.of(box);
		if (!level.getWorldBorder().isWithinBounds(area) || box.minY() < level.getMinY() || box.maxY() > level.getMaxY()) {
			return false;
		}
		for (BlockPos pos : positions(box)) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && !state.is(NATURAL) && !madeByGame.isInside(pos)) {
				return false;
			}
		}
		// Nobody gets walled in.
		return level.getEntitiesOfClass(Player.class, area).isEmpty();
	}

	/** Walls off lava next to and above the outpost, which would otherwise pour in. */
	private static void sealFluids(ServerLevel level, BoundingBox box) {
		BoundingBox around = new BoundingBox(box.minX() - 1, box.minY(), box.minZ() - 1,
				box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
		for (BlockPos pos : positions(around)) {
			if (!box.isInside(pos) && !level.getFluidState(pos).isEmpty()) {
				level.setBlock(pos, Blocks.BLACKSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
	}

	/**
	 * Fills in what is under the outpost.
	 *
	 * @param ground where the design leaves the ground as it is (structure voids): only holes in it are filled
	 */
	private static void buildFoundation(ServerLevel level, BoundingBox box, Set<BlockPos> ground) {
		for (int x = box.minX(); x <= box.maxX(); x++) {
			for (int z = box.minZ(); z <= box.maxZ(); z++) {
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, box.minY(), z);
				boolean natural = ground.contains(pos);
				boolean pillar = !natural && Math.min(x - box.minX(), box.maxX() - x) < PILLAR_WIDTH
						&& Math.min(z - box.minZ(), box.maxZ() - z) < PILLAR_WIDTH;
				Block block = natural ? Blocks.NETHERRACK
						: pillar ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.BLACKSTONE;
				if (natural && level.getBlockState(pos).canBeReplaced()) {
					level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				for (int depth = pillar ? PILLAR_DEPTH : FOUNDATION_DEPTH; depth > 0; depth--) {
					pos.move(Direction.DOWN);
					// Air, lava, fire and plants. Stops at the ground.
					if (pos.getY() < level.getMinY() || !level.getBlockState(pos).canBeReplaced()) {
						break;
					}
					level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	private static Iterable<BlockPos> positions(BoundingBox box) {
		return BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
	}
}
