package com.summy.threat.reward;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThreatRewardRulesTest {
	@Test void 扩展奖励沿默认末段延续并封顶() {
		for (boolean material : new boolean[]{true, false}) {
			double high = ThreatRewardRules.extend(3, 25, material);
			assertEquals(3, ThreatRewardRules.extend(3, 20, material));
			assertTrue(high > 3 && high < 4);
			assertEquals(64, ThreatRewardRules.extend(3, 9999, material));
		}
		assertEquals(ThreatRewardRules.echoCredit(20), ThreatRewardRules.echoCredit(9999));
	}

	@Test
	void approvedAnchorsAndAllIntermediateLevelsAreMonotone() {
		int[] levels = {0, 1, 5, 10, 15, 20};
		double[] materials = {1.000, 1.182, 1.551, 1.980, 2.465, 3.000};
		double[] experience = {1.000, 1.136, 1.413, 1.735, 2.098, 2.500};
		for (int i = 0; i < levels.length; i++) {
			assertEquals(materials[i], ThreatRewardRules.materialMultiplier(levels[i]), 0.0005);
			assertEquals(experience[i], ThreatRewardRules.experienceMultiplier(levels[i]), 0.0005);
		}
		for (int level = 1; level <= 20; level++) {
			assertTrue(ThreatRewardRules.materialMultiplier(level) > ThreatRewardRules.materialMultiplier(level - 1));
		}
	}

	@Test
	void rarePoolHasOnlyTheProbabilityCeiling() {
		assertEquals(0.1375, ThreatRewardRules.rareChance(0.055, 2.5), 1e-9);
		assertEquals(0.425, ThreatRewardRules.rareChance(0.17, 2.5), 1e-9);
		assertEquals(1, ThreatRewardRules.rareChance(0.50, 2.5));
		assertEquals(0, ThreatRewardRules.rareChance(-0.1, 2.5));
	}

	@Test
	void fractionalRewardIsUnbiasedAndDoesNotCreateAnEmptyDrop() {
		assertEquals(13, ThreatRewardRules.scaleCount(5, 2.5, () -> 0.499));
		assertEquals(12, ThreatRewardRules.scaleCount(5, 2.5, () -> 0.5));
		assertEquals(3, ThreatRewardRules.scaleCount(1, 3.0, () -> fail("整数无需抽取")));
		assertEquals(0, ThreatRewardRules.scaleCount(0, 3.0, () -> fail("零掉落无需抽取")));
		assertEquals(Integer.MAX_VALUE, ThreatRewardRules.scaleCount(Integer.MAX_VALUE, 3.0, () -> 0));
	}

	@Test
	void echoCreditIsZeroBelowTheFirstBandAndRisesByBand() {
		assertEquals(0, ThreatRewardRules.echoCredit(4));
		assertEquals(100, ThreatRewardRules.echoCredit(5));
		assertEquals(100, ThreatRewardRules.echoCredit(9));
		assertEquals(400, ThreatRewardRules.echoCredit(10));
		assertEquals(600, ThreatRewardRules.echoCredit(15));
		assertEquals(800, ThreatRewardRules.echoCredit(20));
	}
}
