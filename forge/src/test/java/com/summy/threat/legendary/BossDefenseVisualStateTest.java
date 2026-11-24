package com.summy.threat.legendary;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossDefenseVisualStateTest {
	@Test
	void keepsExactStockAndDoesNotConfuseStockWithActiveReduction() {
		for (int stock : new int[]{0, 1, 2, 3, 15, 16, 64}) {
			int passive = BossDefenseVisualState.encodeCharges(stock, false);
			int active = BossDefenseVisualState.encodeCharges(stock, true);
			assertEquals(stock, BossDefenseVisualState.charges(passive));
			assertEquals(stock, BossDefenseVisualState.charges(active));
			assertFalse(BossDefenseVisualState.reducing(passive));
			assertTrue(BossDefenseVisualState.reducing(active));
		}
	}

	@Test
	void showsNoTokensAtZeroAndUsesOneTokenWithTheExactNumberForLargeStocks() {
		assertEquals(0, BossDefenseVisualState.tokens(0, 3));
		assertEquals(2, BossDefenseVisualState.tokens(2, 3));
		assertEquals(3, BossDefenseVisualState.tokens(3, 3));
		assertEquals(1, BossDefenseVisualState.tokens(4, 3));
		assertEquals(1, BossDefenseVisualState.tokens(64, 2));
		assertFalse(BossDefenseVisualState.numbered(2, 2));
		assertTrue(BossDefenseVisualState.numbered(3, 2));
	}
}
