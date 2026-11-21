package com.summy.threat.boss;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BossSonicVisualTest {
	@Test
	void samplesOnlyTheUnobstructedPartOfTheFrozenRay() {
		Vec3 origin = new Vec3(3, 2, 1);
		Vec3 wall = origin.add(1.8, 2.4, 0);
		var points = BossCombatRules.sonicWavePoints(origin, wall);
		assertEquals(3, points.size());
		assertEquals(1.0, origin.distanceTo(points.get(0)), 1e-7);
		assertTrue(points.stream().allMatch(point -> BossCombatRules.inRay(point, origin, wall)));
		assertTrue(points.get(2).distanceTo(wall) >= 0.1 - 1e-7);
		assertTrue(BossCombatRules.sonicWavePoints(origin, origin).isEmpty());
		assertTrue(BossCombatRules.sonicWavePoints(origin, origin.add(0.2, 0, 0)).isEmpty());
	}
}
