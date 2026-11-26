package com.summy.threat.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThreatGrowthTest {
	private static final double[] ATTACK = {1.0, 1.0, 1.08, 1.15, 1.31, 1.46, 1.62, 1.85, 2.08, 2.39,
			2.70, 3.16, 3.86, 4.71, 5.63, 6.79, 8.26, 9.88, 11.81, 14.12, 16.44};

	@Test
	void regionalLeaderKeepsItsOwnAnchorAndDoesNotJumpToFullPowerAtTl10() {
		for (double anchor : new double[]{8.0, 9.4, 21.93}) {
			double previous = ATTACK[9];
			for (int tl = 10; tl <= 20; tl++) {
				double current = ThreatGrowth.interpolate(ATTACK[9], anchor, ATTACK[tl], ATTACK[9], ATTACK[20]);
				assertTrue(current > previous);
				previous = current;
			}
			assertEquals(anchor, previous, 1.0E-9);
		}
		assertEquals(2.51378, ThreatGrowth.interpolate(2.39, 8.0, 2.70, 2.39, 16.44), 1.0E-5);
	}

	@Test
	void customRegionalLifeAnchorUsesExistingRegionalProgress() {
		assertEquals(35.65, ThreatGrowth.interpolate(1, 100, ThreatGrowth.regionalHealthProgress(10), 0.0, 1.0), 1.0E-9);
		assertEquals(100.0, ThreatGrowth.interpolate(1, 100, ThreatGrowth.regionalHealthProgress(20), 0.0, 1.0), 1.0E-9);
	}
}
