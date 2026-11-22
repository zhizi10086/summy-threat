package com.summy.threat.boss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BossShellDimensionsTest {
	@Test
	void enderDragonUsesCoreBodyDimensionsInsteadOfItsWingSpan() {
		var size = BossCombatRules.shellDimensions("minecraft:ender_dragon", 16.0D, 8.32D);

		assertEquals(1.8D, size.horizontalRadius(), 1.0E-6D);
		assertEquals(6.0D, size.verticalOffset(), 1.0E-6D);
	}

	@Test
	void iceAndFireShellScalesWithBothDragonDimensions() {
		var young = BossCombatRules.shellDimensions("iceandfire:fire_dragon", 7.0D, 15.0D);
		var adult = BossCombatRules.shellDimensions("iceandfire:lightning_dragon", 12.0D, 28.0D);

		assertEquals(7.7D, young.horizontalRadius(), 1.0E-6D);
		assertEquals(16.5D, young.verticalOffset(), 1.0E-6D);
		assertEquals(13.2D, adult.horizontalRadius(), 1.0E-6D);
		assertEquals(30.8D, adult.verticalOffset(), 1.0E-6D);
	}

	@Test
	void nonDragonShellDimensionsRemainUnchanged() {
		var size = BossCombatRules.shellDimensions("minecraft:wither", 3.5D, 5.32D);

		assertEquals(3.5D, size.horizontalRadius(), 1.0E-6D);
		assertEquals(5.32D, size.verticalOffset(), 1.0E-6D);
	}
}
