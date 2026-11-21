package com.summy.threat.boss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossResistanceRulesTest {
	@Test
	void adaptiveHideRequiresContinuousHitsFromTheSameCategory() {
		assertEquals(1, BossResistanceRules.previousHits("melee", 1, 100, "melee", 159, 60));
		assertEquals(0, BossResistanceRules.previousHits("melee", 2, 100, "melee", 160, 60));
		assertEquals(0, BossResistanceRules.previousHits("melee", 2, 100, "projectile", 101, 60));
	}

	@Test
	void healthThresholdOnlyTriggersWhenDamageCrossesDownward() {
		assertTrue(BossResistanceRules.crossed(51, 50, 100, 50));
		assertTrue(BossResistanceRules.crossed(100, 28, 100, 30));
		assertFalse(BossResistanceRules.crossed(50, 20, 100, 50));
		assertFalse(BossResistanceRules.crossed(49, 51, 100, 50));
	}

	@Test
	void afterglowStartsAtTheIdleBoundaryAndSchedulesSixPulses() {
		assertEquals(0, BossResistanceRules.renewalPulse(159, 160, 280));
		assertEquals(1, BossResistanceRules.renewalPulse(160, 160, 280));
		assertEquals(1, BossResistanceRules.renewalPulse(179, 160, 280));
		assertEquals(6, BossResistanceRules.renewalPulse(279, 160, 280));
		assertEquals(0, BossResistanceRules.renewalPulse(280, 160, 280));
	}
}
