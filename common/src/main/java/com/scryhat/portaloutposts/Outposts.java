package com.scryhat.portaloutposts;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.commands.arguments.BooleanArgument;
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

/**
 * Builds a guarded outpost around each portal the game creates in the Nether for a ruined portal in the Overworld.
 * Only on natural ground: one player's portal must not carve up what another has built, and a portal rebuilt in its
 * old outpost must not restock it.
 */
public final class Outposts {
	/** New portals in the Nether get an outpost, if they lead from a ruined portal. */
	public static final GameRule<Boolean> ENABLED = new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.BOOL,
			BooleanArgument.INSTANCE, GameRuleTypeVisitor::visitBoolean, Codec.BOOL, value -> value ? 1 : 0, true,
			FeatureFlagSet.of());

	/** What an outpost may replace, besides air. */
	public static final TagKey<Block> NATURAL = TagKey.create(Registries.BLOCK, PortalOutposts.id("natural"));

	/**
	 * The design. Its Nether portal blocks mark where the real portal goes; they and any obsidian are not placed, as
	 * the game has already built those.
	 */
	public static final Identifier TEMPLATE = PortalOutposts.id("outpost");

	/** The entity tag of guards in the design. They would soon wander off through the portal without it. */
	public static final String GUARD_TAG = "portaloutposts.guard";

	/** How far the ground under the floor is filled in, so that it doesn't look paper-thin over a drop. */
	private static final int FOUNDATION_DEPTH = 3;
	/** The corners stand on pillars that reach further down. */
	private static final int PILLAR_DEPTH = 32;
	private static final int PILLAR_WIDTH = 3;

	private Outposts() {
	}

	/** Each loader calls this when its game rule registry is open. */
	public static void register(BiConsumer<Identifier, GameRule<Boolean>> registry) {
		registry.accept(PortalOutposts.id("outposts"), ENABLED);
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
				|| !level.getGameRules().get(ENABLED) || !isRuinedPortal(from, entry)) {
			return;
		}
		StructureTemplate template = level.getStructureTemplateManager().get(TEMPLATE).orElse(null);
		if (template == null) {
			PortalOutposts.LOGGER.error("Structure {} is missing or broken", TEMPLATE);
			return;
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
			PortalOutposts.LOGGER.error("Structure {} has no Nether portal blocks to mark where the portal goes", TEMPLATE);
			return;
		}

		BlockPos origin = corner.offset(-marked.minX(), -marked.minY(), -marked.minZ());
		BoundingBox box = template.getBoundingBox(settings, origin);
		BoundingBox portal = marked.moved(origin.getX(), origin.getY(), origin.getZ());
		// The game may also have made a platform, one block to each side of the portal.
		if (!canBuild(level, box, portal.inflatedBy(1))) {
			PortalOutposts.LOGGER.debug("No room for an outpost at {}", corner);
			return;
		}
		sealFluids(level, box);
		template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
		buildFoundation(level, box);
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

	private static void buildFoundation(ServerLevel level, BoundingBox box) {
		for (int x = box.minX(); x <= box.maxX(); x++) {
			for (int z = box.minZ(); z <= box.maxZ(); z++) {
				boolean pillar = Math.min(x - box.minX(), box.maxX() - x) < PILLAR_WIDTH
						&& Math.min(z - box.minZ(), box.maxZ() - z) < PILLAR_WIDTH;
				Block block = pillar ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.BLACKSTONE;
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, box.minY(), z);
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
