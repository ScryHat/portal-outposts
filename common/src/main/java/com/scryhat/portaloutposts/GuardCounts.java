package com.scryhat.portaloutposts;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

/** Adds guards to a design, or takes some out, before it is placed. */
final class GuardCounts {
	private static final String PIGLIN = "minecraft:piglin";
	private static final String BRUTE = "minecraft:piglin_brute";

	/** How far from one of the design's own guards an extra one may stand. */
	private static final int SPREAD = 6;
	/** Extra guards don't stand closer to the portal than this. */
	private static final int PORTAL_DISTANCE = 4;

	private final RandomSource random;
	private final Map<BlockPos, BlockState> blocks = new HashMap<>();
	private final List<BlockPos> portal = new ArrayList<>();
	private final List<CompoundTag> entities = new ArrayList<>();
	private final Set<BlockPos> taken = new HashSet<>();

	private GuardCounts(CompoundTag design, HolderGetter<Block> registry, RandomSource random) {
		this.random = random;
		design.getListOrEmpty("entities").compoundStream().forEach(entities::add);
		entities.forEach(entity -> taken.add(pos(entity.getListOrEmpty("blockPos"))));
		List<BlockState> palette = design.getListOrEmpty("palette").compoundStream()
				.map(state -> NbtUtils.readBlockState(registry, state)).toList();
		if (palette.isEmpty()) {
			// Several palettes, which only a data pack's design would have. Extra guards stand where others do.
			return;
		}
		design.getListOrEmpty("blocks").compoundStream().forEach(block -> {
			BlockPos pos = pos(block.getListOrEmpty("pos"));
			BlockState state = palette.get(block.getIntOr("state", 0));
			blocks.put(pos, state);
			if (state.is(Blocks.NETHER_PORTAL)) {
				portal.add(pos);
			}
		});
	}

	/**
	 * This design with that many guards.
	 *
	 * @param piglins how many, or null to leave them
	 * @param brutes the same for piglin brutes
	 */
	static StructureTemplate apply(ServerLevel level, StructureTemplate template, @Nullable Integer piglins,
			@Nullable Integer brutes) {
		if (piglins == null && brutes == null) {
			return template;
		}
		HolderGetter<Block> registry = level.registryAccess().lookupOrThrow(Registries.BLOCK);
		CompoundTag design = template.save(new CompoundTag());
		GuardCounts guards = new GuardCounts(design, registry, level.getRandom());
		// Where extra ones can go, also if the ones there now are taken out.
		List<CompoundTag> posts = guards.entities.stream()
				.filter(entity -> isKind(entity, PIGLIN) || isKind(entity, BRUTE)).toList();
		boolean changed = guards.set(PIGLIN, piglins, posts) | guards.set(BRUTE, brutes, posts);
		if (!changed) {
			return template;
		}
		ListTag entities = new ListTag();
		entities.addAll(guards.entities);
		design.put("entities", entities);
		return GameVersion.loadTemplate(registry, design);
	}

	private boolean set(String kind, @Nullable Integer count, List<CompoundTag> posts) {
		List<CompoundTag> present = new ArrayList<>(entities.stream().filter(entity -> isKind(entity, kind)).toList());
		if (count == null || count == present.size() || posts.isEmpty()) {
			return false;
		}
		List<CompoundTag> examples = List.copyOf(present);
		for (int i = present.size(); i > count; i--) {
			CompoundTag removed = present.remove(random.nextInt(present.size()));
			entities.remove(removed);
			taken.remove(pos(removed.getListOrEmpty("blockPos")));
		}
		for (int i = present.size(); i < count; i++) {
			CompoundTag guard = examples.isEmpty() ? newGuard(kind)
					: Util.getRandom(examples, random).getCompoundOrEmpty("nbt").copy();
			entities.add(at(findPlace(posts), guard));
		}
		return true;
	}

	private static boolean isKind(CompoundTag entity, String kind) {
		return entity.getCompoundOrEmpty("nbt").getStringOr("id", "").equals(kind);
	}

	/** For designs that have none of this kind. */
	private static CompoundTag newGuard(String kind) {
		CompoundTag guard = new CompoundTag();
		guard.putString("id", kind);
		guard.putBoolean("PersistenceRequired", true);
		ListTag tags = new ListTag();
		tags.add(StringTag.valueOf(Outposts.GUARD_TAG));
		guard.put("Tags", tags);
		if (kind.equals(PIGLIN)) {
			// Brutes bring their own axe.
			CompoundTag sword = new CompoundTag();
			sword.putString("id", "minecraft:golden_sword");
			sword.putInt("count", 1);
			CompoundTag equipment = new CompoundTag();
			equipment.put("mainhand", sword);
			guard.put("equipment", equipment);
		}
		return guard;
	}

	private static CompoundTag at(BlockPos pos, CompoundTag guard) {
		CompoundTag entity = new CompoundTag();
		ListTag exact = new ListTag();
		exact.add(DoubleTag.valueOf(pos.getX() + 0.5));
		exact.add(DoubleTag.valueOf(pos.getY()));
		exact.add(DoubleTag.valueOf(pos.getZ() + 0.5));
		entity.put("pos", exact);
		ListTag block = new ListTag();
		block.add(IntTag.valueOf(pos.getX()));
		block.add(IntTag.valueOf(pos.getY()));
		block.add(IntTag.valueOf(pos.getZ()));
		entity.put("blockPos", block);
		entity.put("nbt", guard);
		return entity;
	}

	/** Somewhere to stand that can be walked to from one of these guards, or if it's all full, where that one is. */
	private BlockPos findPlace(List<CompoundTag> posts) {
		List<CompoundTag> order = Util.shuffledCopy(posts.toArray(CompoundTag[]::new), random);
		for (CompoundTag post : order) {
			List<BlockPos> free = around(pos(post.getListOrEmpty("blockPos"))).stream()
					.filter(pos -> !taken.contains(pos) && portal.stream().noneMatch(block ->
							Math.max(Math.abs(block.getX() - pos.getX()), Math.abs(block.getZ() - pos.getZ())) < PORTAL_DISTANCE))
					.toList();
			if (!free.isEmpty()) {
				BlockPos place = Util.getRandom(free, random);
				taken.add(place);
				return place;
			}
		}
		return pos(order.getFirst().getListOrEmpty("blockPos"));
	}

	/** Where a guard can walk to from here without going up or down. */
	private List<BlockPos> around(BlockPos start) {
		Map<BlockPos, Integer> steps = new HashMap<>(Map.of(start, 0));
		List<BlockPos> found = new ArrayList<>();
		Deque<BlockPos> queue = new ArrayDeque<>(List.of(start));
		while (!queue.isEmpty()) {
			BlockPos pos = queue.remove();
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				BlockPos next = pos.relative(direction);
				if (steps.get(pos) < SPREAD && !steps.containsKey(next) && canStand(next)) {
					steps.put(next, steps.get(pos) + 1);
					found.add(next);
					queue.add(next);
				}
			}
		}
		return found;
	}

	private boolean canStand(BlockPos pos) {
		BlockState floor = blocks.get(pos.below());
		// A structure void is natural ground.
		return isAir(pos) && isAir(pos.above()) && floor != null && !floor.is(Blocks.MAGMA_BLOCK)
				&& (floor.is(Blocks.STRUCTURE_VOID) || floor.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	private boolean isAir(BlockPos pos) {
		BlockState state = blocks.get(pos);
		return state != null && state.isAir();
	}

	private static BlockPos pos(ListTag list) {
		return new BlockPos(list.getIntOr(0, 0), list.getIntOr(1, 0), list.getIntOr(2, 0));
	}
}
