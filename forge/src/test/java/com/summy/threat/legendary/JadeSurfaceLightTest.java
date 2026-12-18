package com.summy.threat.legendary;

import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JadeSurfaceLightTest {
	@Test
	void groundHistoryNeverDragsOldSparksOrFillsMissingTicks() {
		var trail = new JadeGroundTrail();
		var p = new Vec3(3, 4, 5);
		trail.sample(6, p);
		trail.sample(7, p.add(2, 0, 0));
		trail.sample(8, null);
		assertEquals(p, trail.at(6));
		org.junit.jupiter.api.Assertions.assertNull(trail.at(8));
		trail.sample(16, p.add(3, 0, 0));
		org.junit.jupiter.api.Assertions.assertNull(trail.at(6));
	}

	@Test
	void impactOnlyLightsTheFiveTicksFollowingSettlement() {
		assertEquals(0F, JadeVfxFrame.pulse(-.01F));
		assertEquals(1F, JadeVfxFrame.pulse(0F));
		assertTrue(JadeVfxFrame.pulse(2F) > JadeVfxFrame.pulse(4F));
		assertEquals(0F, JadeVfxFrame.pulse(5F));
	}

	@Test
	void lightFalloffKeepsFacingSurfacesBrightAndBlocksBackfaces() {
		float atSource = JadeSurfaceLight.attenuation(0.0D, 1.0D);
		float halfway = JadeSurfaceLight.attenuation(1.75D, 1.0D);
		float backface = JadeSurfaceLight.attenuation(1.0D, -1.0D);
		float outside = JadeSurfaceLight.attenuation(4.5D, 1.0D);

		assertEquals(JadeSurfaceLight.MAX_ALPHA, atSource, 1.0E-6F);
		assertTrue(halfway > 0.0F && halfway < atSource);
		assertEquals(0.0F, backface);
		assertEquals(0.0F, outside);
	}

	@Test
	void shaftLightsWallAboveFootAndOrbOnlyAddsLightNearTop() {
		Vec3 foot = new Vec3(10, 100, 20), normal = new Vec3(-1, 0, 0);
		Vec3 middle = foot.add(2, 6, 0), upper = foot.add(2, 12, 0);
		assertEquals(0F, JadeSurfaceLight.sourceAt(foot.add(0, .56, 0), middle, normal));
		assertTrue(JadeSurfaceLight.sourceAt(JadeSurfaceLight.axisSource(foot, middle), middle, normal) > .25F);
		assertEquals(0F, JadeSurfaceLight.sourceAt(JadeSurfaceLight.orbSource(foot), middle, normal));
		assertTrue(JadeSurfaceLight.sourceAt(JadeSurfaceLight.orbSource(foot), upper, normal) > .25F);
		assertEquals(0F, JadeSurfaceLight.sourceAt(JadeSurfaceLight.axisSource(foot, middle), middle, normal.reverse()));
	}
}
