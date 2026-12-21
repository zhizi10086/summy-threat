package com.summy.threat.boss;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BossSonicVisualTest {
	@Test
	void stopsAtTheFrozenPlaneEvenInsideTheEndCap() {
		Vec3 origin = new Vec3(3,2,1);
		Vec3 wall = origin.add(1.8,2.4,0);
		assertTrue(BossCombatRules.inRay(wall, origin, wall));
		assertFalse(BossCombatRules.inRay(wall.add(.01,.01,0), origin, wall));
		assertFalse(BossCombatRules.inRay(origin, origin, origin));
		assertTrue(BossCombatRules.inRay(origin.lerp(wall,.5).add(0,0,.75), origin, wall));
		assertFalse(BossCombatRules.inRay(origin.lerp(wall,.5).add(0,0,.751), origin, wall));
	}
}
