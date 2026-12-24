package com.scryhat.portaloutposts.neoforge.gametest;

import com.scryhat.portaloutposts.PortalOutposts;
import com.scryhat.portaloutposts.fabric.gametest.OutpostGameTests;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Run by {@code ./gradlew :neoforge:runGametest}: the game tests in {@code fabric/}, on NeoForge. */
@EventBusSubscriber(modid = PortalOutposts.MOD_ID)
public final class NeoForgeGameTests {
	private static final List<Method> TESTS = Arrays.stream(OutpostGameTests.class.getDeclaredMethods())
			.filter(method -> method.isAnnotationPresent(GameTest.class)).toList();

	private NeoForgeGameTests() {
	}

	@SubscribeEvent
	static void registerFunctions(RegisterEvent event) {
		event.register(Registries.TEST_FUNCTION, functions -> TESTS.forEach(test ->
				functions.register(id(test), helper -> run(test, helper))));
	}

	@SubscribeEvent
	static void registerTests(RegisterGameTestsEvent event) {
		Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
				Identifier.fromNamespaceAndPath(PortalOutposts.MOD_ID, "default"));
		for (Method test : TESTS) {
			event.registerTest(id(test), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id(test)),
					new TestData<>(environment, Identifier.withDefaultNamespace("empty"),
							test.getAnnotation(GameTest.class).maxTicks(), 0, true)));
		}
	}

	private static Identifier id(Method test) {
		String name = test.getName().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
		return Identifier.fromNamespaceAndPath(PortalOutposts.MOD_ID, name);
	}

	private static void run(Method test, GameTestHelper helper) {
		try {
			test.invoke(new OutpostGameTests(), helper);
		} catch (InvocationTargetException e) {
			// As it is, so that a failed assertion counts as one.
			if (e.getCause() instanceof RuntimeException failure) {
				throw failure;
			}
			throw new IllegalStateException(e.getCause());
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
