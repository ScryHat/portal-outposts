package net.fabricmc.fabric.api.gametest.v1;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Stands in for Fabric API's annotation of this name, so that the game tests in {@code fabric/} compile and run on
 * NeoForge as they are. Has only what they use, with the same defaults. Never in a release jar.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
	int maxTicks() default 20;
}
