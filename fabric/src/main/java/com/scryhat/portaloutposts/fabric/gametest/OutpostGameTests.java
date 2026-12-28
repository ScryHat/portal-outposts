package com.scryhat.portaloutposts.fabric.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.scryhat.portaloutposts.GameVersion;
import com.scryhat.portaloutposts.Guards;
import com.scryhat.portaloutposts.OutpostDesign;
import com.scryhat.portaloutposts.OutpostMode;
import com.scryhat.portaloutposts.OutpostPlayer;
import com.scryhat.portaloutposts.OutpostSettings;
import com.scryhat.portaloutposts.Outposts;
import com.scryhat.portaloutposts.PortalOutposts;
import com.scryhat.portaloutposts.Treasure;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.RuinedPortalPiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What is built around portals the game creates. Each test has its own spot in the Nether. These also pass with
 * Travel or Lockbox installed: put their jars in {@code fabric/build/gametest/mods}.
 */
public class OutpostGameTests {
	/** Reaches past outposts of up to level 4, the highest that trips in these tests lead to, on every side. */
	private static final int REACH = 15;

	/** By level: guards other than brutes, brutes and chests. */
	private static final List<int[]> GUARDS = List.of(new int[] {0, 0, 0}, new int[] {1, 0, 0}, new int[] {2, 0, 0},
			new int[] {3, 0, 1}, new int[] {4, 1, 1}, new int[] {6, 2, 2}, new int[] {8, 2, 2}, new int[] {10, 3, 3},
			new int[] {14, 4, 4}, new int[] {15, 5, 6}, new int[] {16, 6, 6});

	/** Every design, in ground full of lava and holes, both ways round. */
	@GameTest(maxTicks = 400)
	public void everyDesign(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		int offset = 10000;
		List<Runnable> checks = new ArrayList<>();
		for (OutpostDesign design : OutpostDesign.ALL) {
			if (design == OutpostDesign.NONE) {
				continue;
			}
			Direction.Axis axis = design.name().length() % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z;
			BlockPos portal = netherPos(helper, offset += 200);
			Vec3i size = GameVersion.templates(nether).get(design.structure()).orElseThrow().getSize();
			int reach = Math.max(size.getX(), size.getZ()) - 4;
			makeWilds(nether, portal, reach, size.getY());
			buildPortal(nether, portal, axis);
			force(nether, portal, reach, true);

			BoundingBox box = Outposts.build(nether, design, portal, axis);
			helper.assertTrue(box != null, design + " didn't fit");
			assertPortal(helper, nether, portal, axis);
			// So that they walk around and get into trouble if they can.
			nether.getEntitiesOfClass(Mob.class, AABB.of(box)).forEach(guard -> guard.addTag(Guards.AWAKE_TAG));
			checks.add(() -> checkDesign(helper, nether, design, portal, axis, box, reach));
		}
		helper.runAfterDelay(100, () -> {
			checks.forEach(Runnable::run);
			helper.succeed();
		});
	}

	private static void checkDesign(GameTestHelper helper, ServerLevel nether, OutpostDesign design, BlockPos portal,
			Direction.Axis axis, BoundingBox box, int reach) {
		String name = design.name();
		assertPortal(helper, nether, portal, axis);

		AABB area = AABB.of(box);
		List<Mob> guards = nether.getEntitiesOfClass(Mob.class, area.inflate(2),
				mob -> mob.entityTags().contains(Outposts.GUARD_TAG));
		int[] expected = GUARDS.get(design.level());
		boolean hoglins = name.equals("hoglin_pen");
		helper.assertValueEqual(guards.size(), expected[0] + expected[1], "guards of " + name);
		helper.assertValueEqual(guards.stream().filter(PiglinBrute.class::isInstance).count(), (long) expected[1],
				"brutes of " + name);
		helper.assertValueEqual(guards.stream().filter(Hoglin.class::isInstance).count(), hoglins ? 2L : 0L,
				"hoglins of " + name);
		for (Mob guard : guards) {
			String what = guard + " of " + name;
			helper.assertTrue(guard instanceof Hoglin || !guard.getMainHandItem().isEmpty(), "unarmed: " + what);
			helper.assertTrue(guard.isPersistenceRequired(), "would despawn: " + what);
			helper.assertFalse(guard.canUsePortal(false), "would leave through the portal: " + what);
			helper.assertFalse(guard.isOnFire(), "on fire: " + what);
			helper.assertFalse(guard.isInWall(), "stuck in " + nether.getBlockState(guard.blockPosition().above()) + ": " + what);
			// On 26.2 they now and then brush against the campfire next to them, for half a heart. Lava takes more.
			helper.assertTrue(guard.getHealth() >= guard.getMaxHealth() - 2,
					"hurt by " + guard.getLastDamageSource() + ": " + what);
		}

		int chests = 0;
		int floor = portal.getY() - 1;
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState state = nether.getBlockState(pos);
			helper.assertTrue(state.getFluidState().isEmpty(), "lava in " + name + " at " + pos);
			helper.assertFalse(state.is(Blocks.STRUCTURE_VOID), "structure void in " + name);
			helper.assertTrue(pos.getY() != floor || name.equals("trench") || !state.canBeReplaced(),
					"hole in the floor of " + name + " at " + pos);
			if (nether.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
				chests++;
				String loot = design.level() <= 4 ? "outpost" : design.level() <= 7 ? "stronghold" : "fort";
				helper.assertValueEqual(chest.getLootTable().identifier(), PortalOutposts.id("chests/" + loot),
						"loot table in " + name);
				// Lockbox makes locked ones look empty.
				if (lock(nether, chest).isEmpty()) {
					chest.unpackLootTable(null);
					helper.assertFalse(chest.isEmpty(), "chest is empty in " + name);
				}
			}
		}
		helper.assertValueEqual(chests, expected[2], "chests of " + name);
		helper.assertTrue(nether.getEntitiesOfClass(ItemEntity.class, area).stream()
				.noneMatch(item -> item.getItem().is(Items.LANTERN) || item.getItem().is(Items.LADDER)),
				"something fell off in " + name);

		// If the portal broke, a new one next to it wouldn't bring more guards.
		helper.assertValueEqual(Outposts.buildLargest(nether, design, portal.offset(3, 0, 3), axis), OutpostDesign.NONE,
				"built again next to " + name);

		guards.forEach(Entity::discard);
		force(nether, portal, reach, false);
	}

	/** Lava falls onto outposts and next to them, some running for a while and some that only just started. */
	@GameTest(maxTicks = 800)
	public void lavaFallsStayOut(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		List<Runnable> builds = new ArrayList<>();
		List<Runnable> checks = new ArrayList<>();
		int offset = 30000;
		for (String name : List.of("camp_outcrop", "outpost", "trench", "stronghold")) {
			OutpostDesign design = OutpostDesign.ALL.stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow();
			Vec3i size = GameVersion.templates(nether).get(design.structure()).orElseThrow().getSize();
			int reach = Math.max(size.getX(), size.getZ()) + 10;
			for (boolean running : new boolean[] {true, false}) {
				BlockPos portal = netherPos(helper, offset += 200);
				for (BlockPos pos : BlockPos.betweenClosed(portal.offset(-reach, -4, -reach), portal.offset(reach, -1, reach))) {
					nether.setBlock(pos, Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
				force(nether, portal, reach, true);
				Runnable lava = () -> {
					for (int x = -reach + 2; x < reach; x += 6) {
						for (int z = -reach + 2; z < reach; z += 6) {
							// Not on the portal, which has to be there before the outpost.
							if (Math.abs(x) > 3 || Math.abs(z) > 3) {
								nether.setBlockAndUpdate(portal.offset(x, size.getY() + 3, z), Blocks.LAVA.defaultBlockState());
							}
						}
					}
				};
				if (running) {
					lava.run();
				}
				builds.add(() -> {
					if (!running) {
						lava.run();
					}
					buildPortal(nether, portal, Direction.Axis.X);
					BoundingBox box = Outposts.build(nether, design, portal, Direction.Axis.X);
					helper.assertTrue(box != null, name + " didn't fit");
					checks.add(() -> {
						for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
							helper.assertTrue(nether.getFluidState(pos).isEmpty(),
									"lava " + (running ? "that was running" : "that just started") + " in " + name + " at " + pos);
						}
						nether.getEntitiesOfClass(Mob.class, AABB.of(box).inflate(2)).forEach(Entity::discard);
						force(nether, portal, reach, false);
					});
				});
			}
		}
		helper.runAfterDelay(350, () -> builds.forEach(Runnable::run));
		helper.runAfterDelay(700, () -> {
			checks.forEach(Runnable::run);
			helper.succeed();
		});
	}

	/** Real trips from the Overworld to small caves with lava around them, and second trips after the portals broke. */
	@GameTest(maxTicks = 200)
	public void firstTripBuildsAnOutpost(GameTestHelper helper) {
		ServerLevel overworld = helper.getLevel();
		ServerLevel nether = nether(helper);
		int offset = 6000;
		int built = 0;
		for (int i = 0; i < 8; i++) {
			Direction.Axis axis = i % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z;
			BlockPos cave = netherPos(helper, offset += 100);
			makeCave(nether, cave);
			BlockPos arrival = arriveFromRuin(helper, cave, axis);
			helper.assertTrue(nether.getBlockState(arrival).is(Blocks.NETHER_PORTAL), "should arrive in the portal, not at " + arrival);
			assertPortal(helper, nether, arrival, axis);
			int guards = guards(nether, arrival);
			built += guards > 0 ? 1 : 0;

			// Leads to the same portal, and then to a new one next to it.
			BlockPos portal = overworldPos(cave);
			enter(overworld, portal);
			helper.assertValueEqual(guards(nether, arrival), guards, "guards after a second trip");
			if (guards > 0) {
				nether.setBlockAndUpdate(arrival, Blocks.AIR.defaultBlockState());
				helper.assertFalse(nether.getBlockState(arrival.above()).is(Blocks.NETHER_PORTAL), "portal should be out");
				enter(overworld, portal);
				helper.assertValueEqual(guards(nether, arrival), guards, "guards after the portal was rebuilt");
			}
		}
		// Each has a 1 in 14 chance to be just a portal.
		helper.assertTrue(built > 0, "no outposts");
		helper.succeed();
	}

	/** They wait for a player's loading screen, and then a bit longer. */
	@GameTest(maxTicks = 800)
	public void guardsWaitForPlayers(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		BlockPos portal = netherPos(helper, 8000);
		List<Mob> guards = waitingGuards(helper, nether, portal);
		List<Vec3> places = new ArrayList<>();
		ServerPlayer[] player = new ServerPlayer[1];
		helper.startSequence().thenWaitUntil(() -> assertTicking(helper, nether, guards)).thenExecuteAfter(10, () -> {
			guards.forEach(guard -> places.add(guard.position()));
			assertAwake(helper, guards, 0, "with nobody there");
			player[0] = joinPlayer(helper);
			player[0].teleport(new TeleportTransition(nether, Vec3.atBottomCenterOf(portal.offset(1, 0, 1)), Vec3.ZERO, 0, 0,
					TeleportTransition.DO_NOTHING));
		}).thenExecuteAfter(110, () -> {
			helper.assertTrue(player[0].level() == nether, "player should be in the Nether");
			assertAwake(helper, guards, 0, "during the loading screen");
			player[0].connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		}).thenExecuteAfter(Guards.GRACE_TICKS - 5, () -> {
			assertAwake(helper, guards, 0, "too early");
			for (int i = 0; i < guards.size(); i++) {
				helper.assertTrue(guards.get(i).position().distanceTo(places.get(i)) < 0.1, "moved: " + guards.get(i));
			}
		}).thenExecuteAfter(10, () -> {
			nether.getServer().getPlayerList().remove(player[0]);
			assertAwake(helper, guards, guards.size(), "after the wait");
			guards.forEach(Entity::discard);
			force(nether, portal, REACH, false);
		}).thenSucceed();
	}

	@GameTest(maxTicks = 400)
	public void attackWakesGuards(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		BlockPos portal = netherPos(helper, 8300);
		List<Mob> guards = waitingGuards(helper, nether, portal);
		Mob attacker = (Mob) pig(nether);
		attacker.setPos(Vec3.atBottomCenterOf(portal));
		helper.startSequence().thenWaitUntil(() -> assertTicking(helper, nether, guards)).thenExecuteAfter(10, () -> {
			assertAwake(helper, guards, 0, "before the attack");
			guards.getFirst().hurtServer(nether, nether.damageSources().mobAttack(attacker), 1);
		}).thenExecuteAfter(5, () -> {
			assertAwake(helper, guards, guards.size(), "after the attack");
			guards.forEach(Entity::discard);
			force(nether, portal, REACH, false);
		}).thenSucceed();
	}

	/** The guards of a new outpost. Empty for the first 20 ticks: some can't be found until their chunk is ready. */
	private static List<Mob> waitingGuards(GameTestHelper helper, ServerLevel nether, BlockPos portal) {
		OutpostDesign design = OutpostDesign.ALL.stream().filter(d -> d.name().equals("outpost")).findFirst().orElseThrow();
		makeWilds(nether, portal, REACH, 8);
		buildPortal(nether, portal, Direction.Axis.X);
		force(nether, portal, REACH, true);
		BoundingBox box = Outposts.build(nether, design, portal, Direction.Axis.X);
		List<Mob> guards = new ArrayList<>();
		helper.runAfterDelay(20, () -> {
			guards.addAll(nether.getEntitiesOfClass(Mob.class, AABB.of(box),
					mob -> mob.entityTags().contains(Outposts.GUARD_TAG)));
			helper.assertValueEqual(guards.size(), 5, "guards");
		});
		return guards;
	}

	/** Guards can be found a little before their chunks tick them. Until then they notice nothing. */
	private static void assertTicking(GameTestHelper helper, ServerLevel nether, List<Mob> guards) {
		helper.assertFalse(guards.isEmpty(), "guards not found yet");
		for (Mob guard : guards) {
			helper.assertTrue(nether.isPositionEntityTicking(guard.blockPosition()), "not ticking yet: " + guard);
		}
	}

	private static void assertAwake(GameTestHelper helper, List<Mob> guards, int expected, String when) {
		helper.assertValueEqual((int) guards.stream().filter(guard -> guard.entityTags().contains(Guards.AWAKE_TAG)).count(),
				expected, "guards awake " + when);
	}

	/** With Lockbox installed. Without it nothing is locked. The chunks aren't forced, as on a real trip. */
	@GameTest
	public void lockedChests(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		boolean lockbox = BuiltInRegistries.ITEM.keySet().stream().anyMatch(id -> id.getNamespace().equals("lockbox"));
		ServerPlayer player = joinPlayer(helper);
		int offset = 16000;
		for (String name : List.of("watchpost_tower", "hoglin_pen", "ziggurat", "fort", "citadel")) {
			for (int percent : new int[] {0, 100}) {
				OutpostDesign design = OutpostDesign.ALL.stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow();
				BlockPos portal = netherPos(helper, offset += 200);
				makeWilds(nether, portal, 48, 28);
				buildPortal(nether, portal, Direction.Axis.X);
				// By default for one, and rolled in advance for others.
				double amount = name.equals("fort") ? 1 : 2;
				String tier = OutpostSettings.parse(design, new JsonObject()).lock();
				BoundingBox box = Outposts.build(nether, design, portal, Direction.Axis.X,
						new OutpostSettings(null, null, null, null, amount, percent, tier));
				helper.assertTrue(box != null, name + " didn't fit");

				String what = " in " + name + " at " + percent + "%";
				int expected = lockbox && percent == 100 ? GUARDS.get(design.level())[2] : 0;
				List<ChestBlockEntity> locked = new ArrayList<>();
				for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
					if (nether.getBlockEntity(pos) instanceof ChestBlockEntity chest && !lock(nether, chest).isEmpty()) {
						helper.assertValueEqual(lock(nether, chest), tier, "lock" + what);
						locked.add(chest);
					}
				}
				helper.assertValueEqual(locked.size(), expected, "locked chests" + what);

				if (expected > 0) {
					// Lockbox takes it as one of its own, and the loot is still there.
					ChestBlockEntity chest = locked.getFirst();
					BlockPos pos = chest.getBlockPos();
					Item key = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("lockbox", "master_skeleton_key"));
					player.teleport(new TeleportTransition(nether, Vec3.atBottomCenterOf(pos.above()), Vec3.ZERO, 0, 0,
							TeleportTransition.DO_NOTHING));
					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(key));
					player.gameMode.useItemOn(player, nether, player.getMainHandItem(), InteractionHand.MAIN_HAND,
							new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
					helper.assertValueEqual(lock(nether, chest), "", "lock after using a key" + what);
					chest.unpackLootTable(null);
					helper.assertFalse(chest.isEmpty(), "unlocked chest is empty" + what);
				}
				nether.getEntitiesOfClass(Mob.class, AABB.of(box).inflate(2)).forEach(Entity::discard);
			}
		}
		nether.getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	/** More and fewer guards and less treasure than the designs have. Extra guards must have somewhere to stand. */
	@GameTest(maxTicks = 200)
	public void customGuardsAndTreasure(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		Identifier bastion = Identifier.withDefaultNamespace("chests/bastion_treasure");
		int offset = 19000;
		List<Runnable> checks = new ArrayList<>();
		for (OutpostDesign design : OutpostDesign.ALL) {
			if (design == OutpostDesign.NONE) {
				continue;
			}
			// Twice as many piglins and some brutes in every other design, and only brutes in the rest.
			boolean more = offset % 400 == 0;
			int piglins = more ? design.piglins() * 2 : 0;
			int brutes = more ? design.brutes() + 2 : 1;
			int chests = design.chests() / 2;
			BlockPos portal = netherPos(helper, offset += 200);
			Vec3i size = GameVersion.templates(nether).get(design.structure()).orElseThrow().getSize();
			int reach = Math.max(size.getX(), size.getZ()) - 4;
			makeWilds(nether, portal, reach, size.getY());
			buildPortal(nether, portal, Direction.Axis.X);
			force(nether, portal, reach, true);
			BoundingBox box = Outposts.build(nether, design, portal, Direction.Axis.X,
					new OutpostSettings(piglins, brutes, chests, bastion, more ? 2.5 : 1, 0, "novice"));
			helper.assertTrue(box != null, design + " didn't fit");

			checks.add(() -> {
				List<Mob> guards = nether.getEntitiesOfClass(Mob.class, AABB.of(box).inflate(2),
						mob -> mob.entityTags().contains(Outposts.GUARD_TAG));
				String name = design.name();
				helper.assertValueEqual((int) guards.stream().filter(Piglin.class::isInstance).count(), piglins, "piglins of " + name);
				helper.assertValueEqual((int) guards.stream().filter(PiglinBrute.class::isInstance).count(), brutes, "brutes of " + name);
				helper.assertValueEqual((int) guards.stream().filter(Hoglin.class::isInstance).count(),
						name.equals("hoglin_pen") ? 2 : 0, "hoglins of " + name);
				for (Mob guard : guards) {
					helper.assertTrue(guard instanceof Hoglin || !guard.getMainHandItem().isEmpty(), "unarmed: " + guard + " of " + name);
					helper.assertTrue(guard.isPersistenceRequired(), "would despawn: " + guard + " of " + name);
					helper.assertFalse(guard.isInWall(), "stuck: " + guard + " of " + name);
				}
				helper.assertValueEqual(guards.stream().map(Mob::blockPosition).distinct().count(), (long) guards.size(),
						"places of the guards of " + name);
				int found = 0;
				for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
					if (nether.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
						found++;
						if (more) {
							helper.assertTrue(chest.getLootTable() == null && !chest.isEmpty(), "not filled in " + name);
						} else {
							helper.assertValueEqual(chest.getLootTable().identifier(), bastion, "loot table in " + name);
						}
					}
				}
				helper.assertValueEqual(found, chests, "chests of " + name);
				helper.assertTrue(nether.getEntitiesOfClass(ItemEntity.class, AABB.of(box)).stream()
						.noneMatch(item -> item.getItem().is(Items.GOLD_INGOT)), "loot dropped in " + name);
				guards.forEach(Entity::discard);
				force(nether, portal, reach, false);
			});
		}
		helper.runAfterDelay(5, () -> {
			checks.forEach(Runnable::run);
			helper.succeed();
		});
	}

	@GameTest
	public void settingsFile(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		JsonObject defaults = OutpostSettings.defaults();
		helper.assertValueEqual(defaults.size(), OutpostDesign.ALL.size() - 1, "designs in the file");
		for (OutpostDesign design : OutpostDesign.ALL) {
			if (design == OutpostDesign.NONE) {
				continue;
			}
			OutpostSettings settings = OutpostSettings.parse(design, defaults);
			StructureTemplate template = GameVersion.templates(nether).get(design.structure()).orElseThrow();
			List<String> mobs = template.save(new CompoundTag()).getListOrEmpty("entities").compoundStream()
					.map(entity -> entity.getCompoundOrEmpty("nbt").getStringOr("id", "")).toList();
			helper.assertValueEqual(settings.piglins(), Collections.frequency(mobs, "minecraft:piglin"), "piglins of " + design);
			helper.assertValueEqual(settings.brutes(), Collections.frequency(mobs, "minecraft:piglin_brute"), "brutes of " + design);
		}

		OutpostDesign citadel = OutpostDesign.ALL.getLast();
		OutpostSettings some = OutpostSettings.parse(citadel, JsonParser.parseString(
				"{citadel: {piglins: 3, loot_amount: 1.5, lock: 'expert'}}").getAsJsonObject());
		helper.assertValueEqual(some, new OutpostSettings(3, null, null, null, 1.5, 25, "expert"), "with some left out");
		OutpostSettings wrong = OutpostSettings.parse(citadel, JsonParser.parseString("{citadel: {piglins: -1, brutes: 2.5, "
				+ "chests: 'x', loot_table: 'A b', loot_amount: 11, locked_chest_percent: 101, lock: 'none', other: 1}}").getAsJsonObject());
		helper.assertValueEqual(wrong, new OutpostSettings(null, null, null, null, 1, 25, "master"), "with mistakes");
		helper.succeed();
	}

	private static String lock(ServerLevel level, ChestBlockEntity chest) {
		return chest.saveWithoutMetadata(level.registryAccess()).getStringOr(Treasure.LOCK_KEY, "");
	}

	/** Something further away stops only what would reach it. */
	@GameTest
	public void smallerWhereThereIsLessRoom(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		OutpostDesign citadel = OutpostDesign.ALL.getLast();
		BlockPos portal = netherPos(helper, 7000);
		makeWilds(nether, portal, 48, 26);
		buildPortal(nether, portal, Direction.Axis.X);
		List<BlockPos> torches = new ArrayList<>();
		for (int i = -13; i <= 14; i++) {
			torches.addAll(List.of(portal.offset(i, 0, -13), portal.offset(i, 0, 13), portal.offset(-13, 0, i), portal.offset(14, 0, i)));
		}
		torches.forEach(pos -> nether.setBlock(pos, Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS));
		OutpostDesign built = Outposts.buildLargest(nether, citadel, portal, Direction.Axis.X);
		helper.assertTrue(built.level() >= 3 && built.level() <= 7, "built " + built);
		helper.assertTrue(torches.stream().allMatch(pos -> nether.getBlockState(pos).is(Blocks.GLASS)), "glass gone");
		helper.succeed();
	}

	@GameTest
	public void biggerOnesAreRarerAndComeLater(GameTestHelper helper) {
		int[] days = {0, 4, 5, 15, 16, 27, 37, 48, 58, 69, 79, 90, 99, 100, 10000};
		int[] levels = {0, 0, 1, 1, 2, 3, 4, 5, 6, 7, 8, 9, 9, 10, 10};
		for (int i = 0; i < days.length; i++) {
			helper.assertValueEqual(OutpostMode.levelByAge(days[i], 100), levels[i], "highest level on day " + days[i]);
		}
		helper.assertValueEqual(OutpostMode.levelByAge(0, 10), 0, "first day of 10");
		helper.assertValueEqual(OutpostMode.levelByAge(9, 10), 9, "last day but one of 10");
		helper.assertValueEqual(OutpostMode.levelByAge(10, 10), 10, "last day of 10");
		helper.assertValueEqual(OutpostMode.levelByAge(1, 1), 10, "last day of 1");
		helper.assertValueEqual(OutpostMode.levelByAge(1_000_000, 100_000), 10, "after the slowest rise");

		int[] blocks = {0, 499, 500, 999, 1000, 4999, 5000, 40_000_000};
		int[] byDistance = {0, 0, 1, 1, 2, 9, 10, 10};
		for (int i = 0; i < blocks.length; i++) {
			helper.assertValueEqual(OutpostMode.levelByDistance(blocks[i], 500), byDistance[i],
					"highest level at " + blocks[i] + " blocks");
		}
		helper.assertValueEqual(OutpostMode.levelByFound(0), 1, "highest level for the first outpost");
		helper.assertValueEqual(OutpostMode.levelByFound(9), 10, "highest level for the tenth outpost");
		helper.assertValueEqual(OutpostMode.levelByFound(Integer.MAX_VALUE), 10, "highest level after many");

		RandomSource random = RandomSource.create(1);
		int rolls = 80000;
		int[] rolled = new int[OutpostDesign.MAX_LEVEL + 1];
		Map<OutpostDesign, Integer> evenly = new HashMap<>();
		for (int i = 0; i < rolls; i++) {
			rolled[OutpostDesign.roll(random, OutpostDesign.MAX_LEVEL, false).level()]++;
			evenly.merge(OutpostDesign.roll(random, OutpostDesign.MAX_LEVEL, true), 1, Integer::sum);
			helper.assertTrue(OutpostDesign.roll(random, 4, i % 2 == 0).level() <= 4, "over the limit");
		}
		// Out of 80 tickets.
		int[] tickets = {4, 4, 16, 16, 12, 12, 6, 4, 2, 2, 2};
		for (int level = 0; level < tickets.length; level++) {
			helper.assertTrue(Math.abs(rolled[level] - tickets[level] * 1000) < 500,
					"level " + level + " came up " + rolled[level] + " times in " + rolls);
		}
		// All 25 designs, 3200 times each.
		helper.assertValueEqual(evenly.size(), 25, "designs in chaos mode");
		evenly.forEach((design, times) -> helper.assertTrue(Math.abs(times - 3200) < 400, design + " came up " + times + " times"));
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
		helper.assertValueEqual(bricks(nether, portal), 0, "bricks near a torch");
		helper.succeed();
	}

	@GameTest
	public void gameRules(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		helper.assertValueEqual(Outposts.MAX_LEVEL.defaultValue(), 10, "default");
		helper.assertValueEqual(Outposts.MODE.defaultValue(), OutpostMode.WORLD_AGE.number(), "default");
		helper.assertValueEqual(Outposts.DAYS_TO_MAX_LEVEL.defaultValue(), 100, "default");
		helper.assertValueEqual(Outposts.BLOCKS_PER_LEVEL.defaultValue(), 500, "default");
		for (int i = 0; i < 6; i++) {
			BlockPos cave = netherPos(helper, 25500 + 100 * i);
			makeCave(nether, cave);
			int maxLevel = i < 3 ? 0 : 1;
			BlockPos portal = arriveFromRuin(helper, cave, Direction.Axis.X, maxLevel, OutpostMode.CHAOS);
			helper.assertTrue(guards(nether, portal) <= maxLevel, "too many guards for level " + maxLevel);
			helper.assertTrue(maxLevel > 0 || bricks(nether, portal) == 0, "bricks");
		}

		// The test world never gets old.
		BlockPos newCave = netherPos(helper, 7500);
		makeCave(nether, newCave);
		BlockPos portal = arriveFromRuin(helper, newCave, Direction.Axis.X, 10, OutpostMode.WORLD_AGE);
		helper.assertValueEqual(bricks(nether, portal), 0, "bricks in a new world");
		helper.succeed();
	}

	@GameTest
	public void modes(GameTestHelper helper) {
		ServerLevel overworld = helper.getLevel();
		GameRules rules = overworld.getGameRules();
		MinecraftServer server = overworld.getServer();
		BlockPos spawn = overworld.getRespawnData().pos();
		ServerPlayer player = joinPlayer(helper);
		try {
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn.offset(9000, 0, 0)), 0, "by age");

			rules.set(Outposts.MODE, OutpostMode.DISTANCE.number(), server);
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn.offset(0, 90, 400)), 0, "at 400 blocks");
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn.offset(-300, 0, 400)), 1, "at 500 blocks");
			helper.assertValueEqual(Outposts.highestLevel(null, overworld, spawn.offset(0, 0, -5000)), 10, "at 5000 blocks");
			rules.set(Outposts.BLOCKS_PER_LEVEL, 1000, server);
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn.offset(0, 0, -5000)), 5, "with 1000 a level");

			rules.set(Outposts.MODE, OutpostMode.OUTPOSTS_FOUND.number(), server);
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn), 1, "for the first");
			((OutpostPlayer) player).portaloutposts$setFound(6);
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn), 7, "after finding 6");
			helper.assertValueEqual(Outposts.highestLevel(null, overworld, spawn), 1, "for a mob");

			rules.set(Outposts.MODE, OutpostMode.CHAOS.number(), server);
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn), 10, "in chaos");
			rules.set(Outposts.MAX_LEVEL, 3, server);
			helper.assertValueEqual(Outposts.highestLevel(player, overworld, spawn), 3, "with a limit");
		} finally {
			for (GameRule<Integer> rule : List.of(Outposts.MODE, Outposts.BLOCKS_PER_LEVEL, Outposts.MAX_LEVEL)) {
				rules.set(rule, rule.defaultValue(), server);
			}
			server.getPlayerList().remove(player);
		}
		helper.succeed();
	}

	/** Only outposts count, not plain portals or second trips, and the count is kept. */
	@GameTest(maxTicks = 200)
	public void foundOutpostsAreCounted(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		ServerPlayer player = joinPlayer(helper);
		int found = 0;
		for (int i = 0; i < 8; i++) {
			BlockPos cave = netherPos(helper, 8600 + 100 * i);
			makeCave(nether, cave);
			BlockPos entry = overworldPos(cave);
			lightRuin(helper, helper.getLevel(), entry, Direction.Axis.X);
			BlockPos portal = BlockPos.containing(
					enter(helper.getLevel(), player, entry, 4, OutpostMode.OUTPOSTS_FOUND).position());
			found += bricks(nether, portal) > 0 ? 1 : 0;
			helper.assertValueEqual(((OutpostPlayer) player).portaloutposts$found(), found, "found after trip " + i);
			enter(helper.getLevel(), player, entry, 4, OutpostMode.OUTPOSTS_FOUND);
			helper.assertValueEqual(((OutpostPlayer) player).portaloutposts$found(), found, "found after a second trip");
		}
		helper.assertTrue(found > 0, "no outposts");

		TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, nether.registryAccess());
		player.saveWithoutId(saved);
		ServerPlayer other = joinPlayer(helper);
		other.restoreFrom(player, false);
		helper.assertValueEqual(((OutpostPlayer) other).portaloutposts$found(), found, "found after death");
		((OutpostPlayer) player).portaloutposts$setFound(0);
		player.load(TagValueInput.create(ProblemReporter.DISCARDING, nether.registryAccess(), saved.buildResult()));
		helper.assertValueEqual(((OutpostPlayer) player).portaloutposts$found(), found, "found after loading");
		nether.getServer().getPlayerList().remove(player);
		nether.getServer().getPlayerList().remove(other);
		helper.succeed();
	}

	/** Portals built elsewhere, as Travel allows with a game rule and vanilla always does. */
	@GameTest
	public void otherPortalsLeadToNone(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		BlockPos cave = netherPos(helper, 7300);
		makeCave(nether, cave);
		BlockPos portal = overworldPos(cave);
		buildPortal(helper.getLevel(), portal, Direction.Axis.X);
		BlockPos arrival = BlockPos.containing(enter(helper.getLevel(), portal).position());
		assertPortal(helper, nether, arrival, Direction.Axis.X);
		helper.assertValueEqual(bricks(nether, arrival), 0, "bricks");
		helper.succeed();
	}

	/** Unless the game rule is off. */
	@GameTest(maxTicks = 200)
	public void otherPortalsLeadToOutpostsIfAllowed(GameTestHelper helper) {
		ServerLevel nether = nether(helper);
		GameRules rules = nether.getGameRules();
		helper.assertTrue(Outposts.RUINED_PORTALS_ONLY.defaultValue(), "default");
		int built = 0;
		rules.set(Outposts.RUINED_PORTALS_ONLY, false, nether.getServer());
		try {
			for (int i = 0; i < 4; i++) {
				BlockPos cave = netherPos(helper, 24500 + 100 * i);
				makeCave(nether, cave);
				BlockPos portal = overworldPos(cave);
				buildPortal(helper.getLevel(), portal, Direction.Axis.X);
				BlockPos arrival = BlockPos.containing(enter(helper.getLevel(), portal).position());
				assertPortal(helper, nether, arrival, Direction.Axis.X);
				built += bricks(nether, arrival) > 0 ? 1 : 0;
			}
		} finally {
			rules.set(Outposts.RUINED_PORTALS_ONLY, true, nether.getServer());
		}
		// Each has a 1 in 14 chance to be just a portal.
		helper.assertTrue(built > 0, "no outposts");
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
		helper.assertValueEqual(bricks(overworld, arrival), 0, "bricks");
		helper.succeed();
	}

	/** Joins the server in creative mode, with a connection that leads nowhere. Remove the player when done. */
	private static ServerPlayer joinPlayer(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(
				new GameProfile(UUID.randomUUID(), "test-player"), false);
		ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public GameType gameMode() {
				return GameType.CREATIVE;
			}
		};
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		// Opens the connection, so it has to stay even though nothing uses the channel itself.
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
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
		for (BlockPos pos : BlockPos.betweenClosed(cave.offset(-REACH, -4, -REACH), cave.offset(REACH, 14, REACH))) {
			int side = Math.max(Math.abs(pos.getX() - cave.getX()), Math.abs(pos.getZ() - cave.getZ()));
			boolean lava = pos.getY() == cave.getY() + 9 || side == 12 && pos.getY() > cave.getY();
			Block block = room.isInside(pos) ? Blocks.AIR : lava ? Blocks.LAVA : Blocks.NETHERRACK;
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	/** Netherrack with lava all through it, and holes too from the floor down. Higher up those would let lava flow in. */
	private static void makeWilds(ServerLevel level, BlockPos center, int reach, int height) {
		RandomSource random = RandomSource.create(1);
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -8, -reach), center.offset(reach, height + 3, reach))) {
			int roll = random.nextInt(10);
			Block block = roll == 0 ? Blocks.LAVA : roll <= 3 && pos.getY() < center.getY() ? Blocks.AIR : Blocks.NETHERRACK;
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	/**
	 * Keeps the chunks here ticking, or stops that. They only tick once all chunks up to two away are generated, so this
	 * waits for those: on a slow computer hundreds of ticks can go by before they are done in the background.
	 */
	private static void force(ServerLevel level, BlockPos center, int reach, boolean forced) {
		chunks(center, reach).forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), forced));
		if (forced) {
			chunks(center, reach + 2 * 16).forEach(chunk -> level.getChunk(chunk.x(), chunk.z()));
		}
	}

	private static Stream<ChunkPos> chunks(BlockPos center, int reach) {
		return BoundingBox.fromCorners(center.offset(-reach, 0, -reach), center.offset(reach, 0, reach)).intersectingChunks();
	}

	private static BlockPos overworldPos(BlockPos nether) {
		return new BlockPos(nether.getX() * 8, nether.getY(), nether.getZ() * 8);
	}

	/** Makes the first trip from a ruined portal to this place. Returns a block of the portal it arrives in. */
	private static BlockPos arriveFromRuin(GameTestHelper helper, BlockPos cave, Direction.Axis axis) {
		return arriveFromRuin(helper, cave, axis, 4, OutpostMode.CHAOS);
	}

	private static BlockPos arriveFromRuin(GameTestHelper helper, BlockPos cave, Direction.Axis axis, int maxLevel,
			OutpostMode mode) {
		BlockPos portal = overworldPos(cave);
		lightRuin(helper, helper.getLevel(), portal, axis);
		return BlockPos.containing(enter(helper.getLevel(), pig(helper.getLevel()), portal, maxLevel, mode).position());
	}

	/** Repairs and lights a ruined portal, recorded as world generation would. Its lowest portal block is here. */
	private static void lightRuin(GameTestHelper helper, ServerLevel level, BlockPos portal, Direction.Axis axis) {
		Identifier design = Identifier.withDefaultNamespace("ruined_portal/portal_1");
		StructureTemplate template = GameVersion.templates(level).get(design).orElseThrow();
		RuinedPortalPiece piece = newPiece(level.registryAccess(), GameVersion.templates(level), portal,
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

	/** Calls the constructor. The one in 26.1 doesn't have the first parameter. */
	private static RuinedPortalPiece newPiece(Object... arguments) {
		for (Constructor<?> constructor : RuinedPortalPiece.class.getConstructors()) {
			int left = arguments.length - constructor.getParameterCount();
			if (left == 0 || left == 1) {
				try {
					return (RuinedPortalPiece) constructor.newInstance(Arrays.copyOfRange(arguments, left, arguments.length));
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		throw new IllegalStateException("No constructor for a ruined portal");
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

	/** Puts the portal in without lighting it, which Travel wouldn't allow. */
	private static void buildPortal(ServerLevel level, BlockPos portal, Direction.Axis axis) {
		buildFrame(level, portal, axis);
		Direction right = Direction.get(Direction.AxisDirection.POSITIVE, axis);
		for (BlockPos pos : BlockPos.betweenClosed(portal, portal.relative(right).above(2))) {
			level.setBlock(pos, Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis),
					Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static TeleportTransition enter(ServerLevel level, BlockPos portal) {
		return enter(level, pig(level), portal, 4, OutpostMode.CHAOS);
	}

	private static Entity pig(ServerLevel level) {
		// Entity types moved to another class in 26.2.
		return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("pig")).create(level, EntitySpawnReason.COMMAND);
	}

	private static TeleportTransition enter(ServerLevel level, Entity traveler, BlockPos portal, int maxLevel,
			OutpostMode mode) {
		traveler.setPos(portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.5);
		GameRules rules = level.getGameRules();
		rules.set(Outposts.MAX_LEVEL, maxLevel, level.getServer());
		rules.set(Outposts.MODE, mode.number(), level.getServer());
		try {
			return ((NetherPortalBlock) Blocks.NETHER_PORTAL).getPortalDestination(level, traveler, portal);
		} finally {
			rules.set(Outposts.MAX_LEVEL, Outposts.MAX_LEVEL.defaultValue(), level.getServer());
			rules.set(Outposts.MODE, Outposts.MODE.defaultValue(), level.getServer());
		}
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

	private static int guards(ServerLevel level, BlockPos portal) {
		return level.getEntitiesOfClass(Mob.class, new AABB(portal).inflate(REACH),
				mob -> mob.entityTags().contains(Outposts.GUARD_TAG)).size();
	}

	/** Every outpost has these. */
	private static int bricks(ServerLevel level, BlockPos portal) {
		return (int) BlockPos.betweenClosedStream(portal.offset(-REACH, -1, -REACH), portal.offset(REACH, 6, REACH))
				.filter(pos -> level.getBlockState(pos).is(Blocks.POLISHED_BLACKSTONE_BRICKS)
						|| level.getBlockState(pos).is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)).count();
	}
}
