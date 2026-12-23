package com.scryhat.portaloutposts.fabric.gametest;

import com.scryhat.portaloutposts.Outposts;
import com.scryhat.portaloutposts.PortalOutposts;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.RuinedPortalPiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;

/**
 * What is built around portals the game creates. Each test has its own spot in the Nether. These also pass with
 * Travel Restrictions installed: put its jar in {@code fabric/build/gametest/mods}.
 */
public class OutpostGameTests {
	/** Reaches past the outpost on every side, whichever way it's turned. */
	private static final int REACH = 11;

	/** A trip from the Overworld to a small cave with lava around it, and a second trip after the portal broke. */
	@GameTest(maxTicks = 200)
	public void firstTripBuildsAnOutpost(GameTestHelper helper) {
		ServerLevel overworld = helper.getLevel();
		ServerLevel nether = nether(helper);
		BlockPos cave = netherPos(helper, 6000);
		makeCave(nether, cave);
		force(nether, cave, true);

		BlockPos portal = overworldPos(cave);
		lightRuin(helper, overworld, portal, Direction.Axis.X);
		TeleportTransition trip = enter(overworld, portal);
		helper.assertValueEqual(trip.newLevel().dimension(), Level.NETHER, "destination");
		BlockPos arrival = BlockPos.containing(trip.position());
		helper.assertTrue(nether.getBlockState(arrival).is(Blocks.NETHER_PORTAL), "should arrive in the portal, not at " + arrival);
		assertPortal(helper, nether, arrival, Direction.Axis.X);
		List<BlockPos> chests = chests(nether, arrival);
		helper.assertValueEqual(chests.size(), 1, "chests");

		helper.runAfterDelay(60, () -> {
			assertPortal(helper, nether, arrival, Direction.Axis.X);
			List<AbstractPiglin> guards = guards(nether, arrival);
			helper.assertValueEqual(guards.size(), 5, "guards");
			helper.assertValueEqual(guards.stream().filter(PiglinBrute.class::isInstance).count(), 1L, "brutes");
			for (AbstractPiglin guard : guards) {
				helper.assertFalse(guard.getMainHandItem().isEmpty(), "unarmed " + guard);
				helper.assertTrue(guard.isPersistenceRequired(), "would despawn: " + guard);
				helper.assertFalse(guard.canUsePortal(false), "would leave through the portal: " + guard);
				helper.assertTrue(guard.isAlive() && !guard.isOnFire() && !guard.isInWall(), "in trouble: " + guard);
			}
			helper.assertValueEqual(count(nether, arrival, 5, Blocks.LAVA), 0, "lava in the courtyard");

			ChestBlockEntity chest = (ChestBlockEntity) nether.getBlockEntity(chests.getFirst());
			helper.assertValueEqual(chest.getLootTable().identifier(), PortalOutposts.id("chests/outpost"), "loot table");
			chest.unpackLootTable(null);
			helper.assertFalse(chest.isEmpty(), "chest is empty");
			chest.clearContent();

			// Leads to the same portal, and then to a new one inside the old walls.
			enter(overworld, portal);
			helper.assertValueEqual(guards(nether, arrival).size(), 5, "guards after a second trip");
			nether.setBlockAndUpdate(arrival, Blocks.AIR.defaultBlockState());
			helper.assertFalse(nether.getBlockState(arrival.above()).is(Blocks.NETHER_PORTAL), "portal should be out");
			enter(overworld, portal);
			helper.assertValueEqual(guards(nether, arrival).size(), 5, "guards after the portal was rebuilt");
			helper.assertTrue(chests(nether, arrival).stream().allMatch(pos ->
					((ChestBlockEntity) nether.getBlockEntity(pos)).getLootTable() == null), "chest restocked");

			guards(nether, arrival).forEach(Entity::discard);
			force(nether, cave, false);
			helper.succeed();
		});
	}

	@GameTest
	public void bothDirections(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		int offset = 6100;
		for (Direction.Axis axis : List.of(Direction.Axis.X, Direction.Axis.Z)) {
			// Which way it faces is random, so a few of each.
			for (int i = 0; i < 4; i++) {
				BlockPos cave = netherPos(helper, offset += 100);
				makeCave(nether, cave);
				BlockPos portal = arriveFromRuin(helper, cave, axis);
				assertPortal(helper, nether, portal, axis);
				helper.assertValueEqual(chests(nether, portal).size(), 1, "chests around a portal along " + axis);
				helper.assertValueEqual(count(nether, portal, 6, Blocks.LAVA), 0, "lava around a portal along " + axis);
			}
		}
		helper.succeed();
	}

	@GameTest
	public void buildsAreLeftAlone(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		BlockPos cave = netherPos(helper, 7100);
		makeCave(nether, cave);
		BlockPos torch = cave.offset(-2, 0, -2);
		nether.setBlockAndUpdate(torch, Blocks.TORCH.defaultBlockState());
		BlockPos portal = arriveFromRuin(helper, cave, Direction.Axis.X);
		assertPortal(helper, nether, portal, Direction.Axis.X);
		helper.assertTrue(nether.getBlockState(torch).is(Blocks.TORCH), "torch gone");
		helper.assertValueEqual(count(nether, portal, REACH, Blocks.POLISHED_BLACKSTONE_BRICKS), 0, "bricks near a torch");
		helper.succeed();
	}

	@GameTest
	public void gameRuleTurnsItOff(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		helper.assertValueEqual(Outposts.ENABLED.defaultValue(), true, "default");
		BlockPos cave = netherPos(helper, 7200);
		makeCave(nether, cave);
		var rules = helper.getLevel().getGameRules();
		rules.set(Outposts.ENABLED, false, nether.getServer());
		try {
			BlockPos portal = arriveFromRuin(helper, cave, Direction.Axis.X);
			helper.assertValueEqual(count(nether, portal, REACH, Blocks.POLISHED_BLACKSTONE_BRICKS), 0, "bricks");
		} finally {
			rules.set(Outposts.ENABLED, true, nether.getServer());
		}
		helper.succeed();
	}

	/** Portals built elsewhere, as Travel Restrictions allows with a game rule and vanilla always does. */
	@GameTest
	public void otherPortalsLeadToNone(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		BlockPos cave = netherPos(helper, 7300);
		makeCave(nether, cave);
		BlockPos portal = overworldPos(cave);
		buildPortal(helper.getLevel(), portal, Direction.Axis.X);
		BlockPos arrival = BlockPos.containing(enter(helper.getLevel(), portal).position());
		assertPortal(helper, nether, arrival, Direction.Axis.X);
		helper.assertValueEqual(count(nether, arrival, REACH, Blocks.POLISHED_BLACKSTONE_BRICKS), 0, "bricks");
		helper.succeed();
	}

	/** From a ruined portal in the Nether. */
	@GameTest
	public void notInTheOverworld(GameTestHelper helper) {
		ServerLevel overworld = helper.getLevel();
		ServerLevel nether = nether(helper);
		BlockPos portal = netherPos(helper, 7400);
		makeCave(overworld, overworldPos(portal));
		lightRuin(helper, nether, portal, Direction.Axis.X);
		TeleportTransition trip = enter(nether, portal);
		helper.assertValueEqual(trip.newLevel().dimension(), Level.OVERWORLD, "destination");
		BlockPos arrival = BlockPos.containing(trip.position());
		assertPortal(helper, overworld, arrival, Direction.Axis.X);
		helper.assertValueEqual(count(overworld, arrival, REACH, Blocks.POLISHED_BLACKSTONE_BRICKS), 0, "bricks");
		helper.succeed();
	}

	private static ServerLevel nether(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		helper.assertTrue(nether != null, "no Nether on this server");
		return nether;
	}

	/** Away from other tests, and from earlier runs: the world is kept, but tests run somewhere else each time. */
	private static BlockPos netherPos(GameTestHelper helper, int offset) {
		BlockPos test = helper.absolutePos(BlockPos.ZERO);
		return new BlockPos(Math.floorDiv(test.getX(), 8) + offset, 60, Math.floorDiv(test.getZ(), 8) + offset);
	}

	/** Solid netherrack with just enough room for a portal here, and lava where the outpost's walls and roof end. */
	private static void makeCave(ServerLevel level, BlockPos cave) {
		BoundingBox room = BoundingBox.fromCorners(cave.offset(-2, 0, -2), cave.offset(3, 4, 3));
		for (BlockPos pos : BlockPos.betweenClosed(cave.offset(-REACH, -4, -REACH), cave.offset(REACH, 9, REACH))) {
			int side = Math.max(Math.abs(pos.getX() - cave.getX()), Math.abs(pos.getZ() - cave.getZ()));
			boolean lava = pos.getY() == cave.getY() + 7 || side == 9 && pos.getY() > cave.getY();
			Block block = room.isInside(pos) ? Blocks.AIR : lava ? Blocks.LAVA : Blocks.NETHERRACK;
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static void force(ServerLevel level, BlockPos center, boolean forced) {
		BoundingBox.fromCorners(center.offset(-REACH, 0, -REACH), center.offset(REACH, 0, REACH)).intersectingChunks()
				.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), forced));
	}

	private static BlockPos overworldPos(BlockPos nether) {
		return new BlockPos(nether.getX() * 8, nether.getY(), nether.getZ() * 8);
	}

	/** Makes the first trip from a ruined portal to this place. Returns a block of the portal it arrives in. */
	private static BlockPos arriveFromRuin(GameTestHelper helper, BlockPos cave, Direction.Axis axis) {
		BlockPos portal = overworldPos(cave);
		lightRuin(helper, helper.getLevel(), portal, axis);
		return BlockPos.containing(enter(helper.getLevel(), portal).position());
	}

	/** Repairs and lights a ruined portal, recorded as world generation would. Its lowest portal block is here. */
	private static void lightRuin(GameTestHelper helper, ServerLevel level, BlockPos portal, Direction.Axis axis) {
		Identifier design = Identifier.withDefaultNamespace("ruined_portal/portal_1");
		StructureTemplate template = level.getStructureTemplateManager().getOrEmpty(design);
		RuinedPortalPiece piece = new RuinedPortalPiece(level.registryAccess(), level.getStructureTemplateManager(), portal,
				RuinedPortalPiece.VerticalPlacement.ON_LAND_SURFACE,
				new RuinedPortalPiece.Properties(false, 0, false, false, false, false), design, template,
				axis == Direction.Axis.X ? Rotation.CLOCKWISE_90 : Rotation.NONE, Mirror.NONE,
				new BlockPos(template.getSize().getX() / 2, 0, template.getSize().getZ() / 2));
		// Where this design's own portal is, in its file.
		BoundingBox frame = BoundingBox.fromCorners(inWorld(piece, new BlockPos(3, 3, 2)), inWorld(piece, new BlockPos(3, 5, 3)));
		piece.move(portal.getX() - frame.minX(), portal.getY() - frame.minY(), portal.getZ() - frame.minZ());

		Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
				.getOrThrow(BuiltinStructures.RUINED_PORTAL_STANDARD).value();
		ChunkPos chunk = ChunkPos.containing(piece.templatePosition());
		level.getChunk(chunk.x(), chunk.z()).setStartForStructure(structure,
				new StructureStart(structure, chunk, 0, new PiecesContainer(List.of(piece))));
		piece.getBoundingBox().intersectingChunks().forEach(near ->
				level.getChunk(near.x(), near.z()).addReferenceForStructure(structure, chunk.pack()));

		buildFrame(level, portal, axis);
		level.setBlockAndUpdate(portal, Blocks.FIRE.defaultBlockState());
		assertPortal(helper, level, portal, axis);
	}

	private static BlockPos inWorld(RuinedPortalPiece piece, BlockPos pos) {
		return StructureTemplate.calculateRelativePosition(piece.placeSettings(), pos).offset(piece.templatePosition());
	}

	private static void buildFrame(ServerLevel level, BlockPos portal, Direction.Axis axis) {
		Direction right = Direction.get(Direction.AxisDirection.POSITIVE, axis);
		for (int width = -1; width <= 2; width++) {
			for (int height = -1; height <= 3; height++) {
				boolean inside = width >= 0 && width <= 1 && height >= 0 && height <= 2;
				level.setBlockAndUpdate(portal.relative(right, width).above(height),
						(inside ? Blocks.AIR : Blocks.OBSIDIAN).defaultBlockState());
			}
		}
	}

	/** Puts the portal in without lighting it, which Travel Restrictions wouldn't allow. */
	private static void buildPortal(ServerLevel level, BlockPos portal, Direction.Axis axis) {
		buildFrame(level, portal, axis);
		Direction right = Direction.get(Direction.AxisDirection.POSITIVE, axis);
		for (BlockPos pos : BlockPos.betweenClosed(portal, portal.relative(right).above(2))) {
			level.setBlock(pos, Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis),
					Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static TeleportTransition enter(ServerLevel level, BlockPos portal) {
		Entity pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
		pig.setPos(portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.5);
		return ((NetherPortalBlock) Blocks.NETHER_PORTAL).getPortalDestination(level, pig, portal);
	}

	/** Checks the whole portal that this block belongs to, frame included. */
	private static void assertPortal(GameTestHelper helper, ServerLevel level, BlockPos inside, Direction.Axis axis) {
		Direction right = Direction.get(Direction.AxisDirection.POSITIVE, axis);
		BlockPos corner = inside;
		while (level.getBlockState(corner.below()).is(Blocks.NETHER_PORTAL)) {
			corner = corner.below();
		}
		while (level.getBlockState(corner.relative(right, -1)).is(Blocks.NETHER_PORTAL)) {
			corner = corner.relative(right, -1);
		}
		for (int width = -1; width <= 2; width++) {
			for (int height = -1; height <= 3; height++) {
				boolean portal = width >= 0 && width <= 1 && height >= 0 && height <= 2;
				BlockPos pos = corner.relative(right, width).above(height);
				helper.assertTrue(level.getBlockState(pos).is(portal ? Blocks.NETHER_PORTAL : Blocks.OBSIDIAN),
						level.getBlockState(pos) + " in the portal at " + pos);
			}
		}
	}

	private static List<AbstractPiglin> guards(ServerLevel level, BlockPos portal) {
		return level.getEntitiesOfClass(AbstractPiglin.class, new AABB(portal).inflate(REACH));
	}

	private static List<BlockPos> chests(ServerLevel level, BlockPos portal) {
		return BlockPos.betweenClosedStream(portal.offset(-REACH, -1, -REACH), portal.offset(REACH, 7, REACH))
				.filter(pos -> level.getBlockState(pos).is(Blocks.CHEST)).map(BlockPos::immutable).toList();
	}

	/** Blocks of this kind from the floor up. */
	private static int count(ServerLevel level, BlockPos portal, int reach, Block block) {
		return (int) BlockPos.betweenClosedStream(portal.offset(-reach, -1, -reach), portal.offset(reach, 6, reach))
				.filter(pos -> level.getBlockState(pos).is(block)).count();
	}
}
