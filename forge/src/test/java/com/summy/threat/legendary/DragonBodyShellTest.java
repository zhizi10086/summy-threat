package com.summy.threat.legendary;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DragonBodyShellTest {
	@Test
	void ringCentersOnInterpolatedBodyAndUsesItsLocalExtents() {
		var body = new AABB(33.5D, 21.0D, -12.5D, 38.5D, 24.0D, -7.5D);
		var geometry = DragonBodyShell.fromBounds(body, new Vec3(-0.5D, 1.0D, 2.0D), 5);
		assertEquals(new Vec3(35.5D, 23.5D, -8.0D), geometry.center());
		assertTrue(geometry.radius() > 2.5D && geometry.radius() < 3.2D);
		assertTrue(geometry.halfHeight() > 1.5D && geometry.halfHeight() < 2.1D);
	}
}
