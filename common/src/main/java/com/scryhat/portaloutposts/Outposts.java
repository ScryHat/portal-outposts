package com.scryhat.portaloutposts;

import com.mojang.serialization.Codec;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.BlockUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TraceableEntity;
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
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Builds a guarded outpost around each portal the game creates in the Nether for a ruined portal in the Overworld,
 * or for any portal there if {@link #RUINED_PORTALS_ONLY} is off.
 * Only on natural ground: one player's portal must not carve up what another has built, and a portal rebuilt in its
 * old outpost must not restock it.
 */
public final class Outposts {
	/** The highest level of outpost around new portals in the Nether. 0 turns them off. */
	public static final GameRule<Integer> MAX_LEVEL = number(0, OutpostDesign.MAX_LEVEL, OutpostDesign.MAX_LEVEL);

	/** The {@link OutpostMode}. */
	public static final GameRule<Integer> MODE = number(1, OutpostMode.values().length, OutpostMode.WORLD_AGE.number());

	/** When every level is possible with {@link OutpostMode#WORLD_AGE}. */
	public static final GameRule<Integer> DAYS_TO_MAX_LEVEL = number(1, 100_000, 100);

	/** How much further away each level starts with {@link OutpostMode#DISTANCE}. */
	public static final GameRule<Integer> BLOCKS_PER_LEVEL = number(1, 1_000_000, 500);

	/** Only ruined portals lead to outposts. If off, every portal in the Overworld can. */
	public static final GameRule<Boolean> RUINED_PORTALS_ONLY = new GameRule<>(GameRuleCategory.SPAWNING,
			GameRuleType.BOOL, BooleanArgument.INSTANCE, GameRuleTypeVisitor::visitBoolean, Codec.BOOL,
			value -> value ? 1 : 0, true, FeatureFlagSet.of());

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
	/** How far around an outpost to look for lava. In the Nether it spreads 7 blocks from where it lands. */
	private static final int LAVA_RANGE = 9;
	/** The corners stand on pillars that reach further down. */
	private static final int PILLAR_DEPTH = 32;
	private static final int PILLAR_WIDTH = 3;
	private static final int TICKS_PER_DAY = 24000;

	private Outposts() {
	}

	/** Each loader calls this when its game rule registry is open. */
	public static void register(BiConsumer<Identifier, GameRule<?>> registry) {
		registry.accept(PortalOutposts.id("max_level"), MAX_LEVEL);
		registry.accept(PortalOutposts.id("mode"), MODE);
		registry.accept(PortalOutposts.id("days_to_max_level"), DAYS_TO_MAX_LEVEL);
		registry.accept(PortalOutposts.id("blocks_per_level"), BLOCKS_PER_LEVEL);
		registry.accept(PortalOutposts.id("ruined_portals_only"), RUINED_PORTALS_ONLY);
	}

	private static GameRule<Integer> number(int min, int max, int byDefault) {
		return new GameRule<>(GameRuleCategory.SPAWNING, GameRuleType.INT,
				new IntegerArgument(MinMaxBounds.Bounds.between(min, max)), GameRuleTypeVisitor::visitInteger,
				Codec.intRange(min, max), value -> value, byDefault, FeatureFlagSet.of());
	}

	/**
	 * Called when the game has created a portal, before anything arrives through it.
	 *
	 * @param traveler what goes through the portal
	 * @param from the level the trip started in
	 * @param entry a block of the portal it started at
	 * @param corner the new portal's lowest portal block, on the negative side
	 * @param axis the horizontal direction it's wide in
	 */
	public static void onPortalCreated(Entity traveler, ServerLevel from, BlockPos entry, ServerLevel level,
			BlockPos corner, Direction.Axis axis) {
		if (from.dimension() != Level.OVERWORLD || level.dimension() != Level.NETHER
				|| level.getGameRules().get(MAX_LEVEL) == 0
				|| level.getGameRules().get(RUINED_PORTALS_ONLY) && !isRuinedPortal(from, entry)) {
			return;
		}
		ServerPlayer player = playerBehind(traveler);
		boolean even = OutpostMode.byNumber(level.getGameRules().get(MODE)) == OutpostMode.CHAOS;
		OutpostDesign design = OutpostDesign.roll(level.getRandom(), highestLevel(player, from, entry), even);
		if (buildLargest(level, design, corner, axis) != OutpostDesign.NONE && player != null) {
			OutpostPlayer finder = (OutpostPlayer) player;
			finder.portaloutposts$setFound(finder.portaloutposts$found() + 1);
		}
	}

	/**
	 * The highest level that a portal can lead to now.
	 *
	 * @param player who goes through it, or null if it's a mob or a thing on its own
	 * @param level the level the portal is in
	 * @param entry where it is
	 */
	public static int highestLevel(@Nullable ServerPlayer player, ServerLevel level, BlockPos entry) {
		GameRules rules = level.getGameRules();
		int highest = switch (OutpostMode.byNumber(rules.get(MODE))) {
			case WORLD_AGE -> OutpostMode.levelByAge(level.getOverworldClockTime() / TICKS_PER_DAY,
					rules.get(DAYS_TO_MAX_LEVEL));
			case DISTANCE -> {
				BlockPos spawn = level.getRespawnData().pos();
				yield OutpostMode.levelByDistance(Math.hypot(entry.getX() - spawn.getX(), entry.getZ() - spawn.getZ()),
						rules.get(BLOCKS_PER_LEVEL));
			}
			case OUTPOSTS_FOUND -> OutpostMode.levelByFound(
					player == null ? 0 : ((OutpostPlayer) player).portaloutposts$found());
			case CHAOS -> OutpostDesign.MAX_LEVEL;
		};
		return Math.min(highest, rules.get(MAX_LEVEL));
	}

	/** The player itself, or who rides, threw or dropped this. */
	@Nullable
	private static ServerPlayer playerBehind(Entity traveler) {
		if (traveler instanceof ServerPlayer player) {
			return player;
		}
		if (traveler instanceof TraceableEntity thing && thing.getOwner() instanceof ServerPlayer owner) {
			return owner;
		}
		for (Entity passenger : traveler.getPassengers()) {
			if (passenger instanceof ServerPlayer player) {
				return player;
			}
		}
		return null;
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
		return build(level, design, corner, axis, OutpostSettings.of(design));
	}

	/** The same with other settings than those in the config file. */
	@Nullable
	public static BoundingBox build(ServerLevel level, OutpostDesign design, BlockPos corner, Direction.Axis axis,
			OutpostSettings outpost) {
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
		GuardCounts.apply(level, template, outpost.piglins(), outpost.brutes()).placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
		Set<BlockPos> ground = template.filterBlocks(origin, settings, Blocks.STRUCTURE_VOID).stream()
				.map(StructureTemplate.StructureBlockInfo::pos).collect(Collectors.toSet());
		buildFoundation(level, box, ground);
		Treasure.apply(level, outpost, template.filterBlocks(origin, settings, Blocks.CHEST).stream()
				.map(StructureTemplate.StructureBlockInfo::pos).toList());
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

	/**
	 * Walls off lava that would otherwise pour in: what is next to or above the outpost now, and wherever lava from
	 * nearby can flow to, as it finds a new way around blocks in its path.
	 */
	private static void sealFluids(ServerLevel level, BoundingBox box) {
		BoundingBox wall = new BoundingBox(box.minX() - 1, box.minY(), box.minZ() - 1,
				box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
		BoundingBox area = new BoundingBox(box.minX() - LAVA_RANGE, box.minY(), box.minZ() - LAVA_RANGE,
				box.maxX() + LAVA_RANGE, Math.min(box.maxY() + LAVA_RANGE, level.getMaxY()), box.maxZ() + LAVA_RANGE);
		Set<BlockPos> plugs = new HashSet<>();
		// How far lava can still spread from each place it gets to. 8 is a source or falling lava.
		Map<BlockPos, Integer> flow = new HashMap<>();
		Deque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos pos : positions(area)) {
			FluidState fluid = level.getFluidState(pos);
			if (fluid.isEmpty() || box.isInside(pos)) {
				continue;
			}
			if (wall.isInside(pos)) {
				plugs.add(pos.immutable());
			} else {
				flow.put(pos.immutable(), fluid.getAmount());
				queue.add(pos.immutable());
			}
		}
		while (!queue.isEmpty()) {
			BlockPos pos = queue.remove();
			int amount = flow.get(pos);
			BlockPos below = pos.below();
			boolean falls = !wall.isInside(below) && canFlowInto(level, below);
			flowTo(level, below, 8, area, wall, plugs, flow, queue);
			if (amount > 1 && (!falls || level.getFluidState(pos).isSource())) {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					flowTo(level, pos.relative(side), amount - 1, area, wall, plugs, flow, queue);
				}
			}
		}
		plugs.forEach(pos -> level.setBlock(pos, Blocks.BLACKSTONE.defaultBlockState(), Block.UPDATE_CLIENTS));
	}

	private static void flowTo(ServerLevel level, BlockPos pos, int amount, BoundingBox area, BoundingBox wall,
			Set<BlockPos> plugs, Map<BlockPos, Integer> flow, Deque<BlockPos> queue) {
		if (!area.isInside(pos) || flow.getOrDefault(pos, 0) >= amount || !canFlowInto(level, pos)) {
			return;
		}
		if (wall.isInside(pos)) {
			plugs.add(pos);
		} else {
			flow.put(pos, amount);
			queue.add(pos);
		}
	}

	private static boolean canFlowInto(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.canBeReplaced() || state.is(NATURAL) && state.getCollisionShape(level, pos).isEmpty();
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
