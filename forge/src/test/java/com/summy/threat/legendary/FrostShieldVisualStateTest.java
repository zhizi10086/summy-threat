package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrostShieldVisualStateTest {

	private static final FrostShieldVisualState.Orbit START =
			new FrostShieldVisualState.Orbit(new Vec3(1, 2, 3), 0.75F, 0.4F);
	private static final FrostShieldVisualState.Orbit MOVED =
			new FrostShieldVisualState.Orbit(new Vec3(9, 2, 3), 0.75F, 0.4F);

	@Test
	void shieldThresholdsAlwaysLeaveOnePlateWhileShieldRemains() {
		assertEquals(3, FrostShieldVisualState.plates(1.0F));
		assertEquals(3, FrostShieldVisualState.plates(Math.nextUp(2.0F / 3.0F)));
		assertEquals(2, FrostShieldVisualState.plates(2.0F / 3.0F));
		assertEquals(2, FrostShieldVisualState.plates(Math.nextUp(1.0F / 3.0F)));
		assertEquals(1, FrostShieldVisualState.plates(1.0F / 3.0F));
		assertEquals(1, FrostShieldVisualState.plates(Float.MIN_VALUE));
		assertEquals(0, FrostShieldVisualState.plates(0));
	}

	@Test
	void trackingExistingDamageStartsWithTheCurrentStockAndNoBrokenPlates() {
		var state = new FrostShieldVisualState();
		state.sample(0.3F, START, 20);
		assertEquals(1, state.count());
		assertNull(state.shatter(0));
		assertNull(state.shatter(1));
		assertNull(state.shatter(2));
	}

	@Test
	void realDepletionCanCrossTwoSlotsAndKeepsTheOldShardsAtTheirOwnImpact() {
		var state = new FrostShieldVisualState();
		state.sample(1.0F, START, 20);
		state.sample(0.91F, START, 21);
		assertEquals(3, state.count());
		assertNull(state.shatter(2));
		state.sample(0.30F, START, 22);
		assertEquals(1, state.count());
		assertNull(state.shatter(0));
		assertEquals(START, state.shatter(1).orbit());
		assertEquals(START, state.shatter(2).orbit());
		assertEquals(22, state.shatter(2).tick());
		state.sample(0.30F, MOVED, 23);
		assertEquals(22, state.shatter(2).tick());
		state.sample(0.0F, MOVED, 24);
		assertEquals(0, state.count());
		assertEquals(MOVED, state.shatter(0).orbit());
		assertEquals(START, state.shatter(2).orbit());
		state.sample(0.0F, MOVED, 40);
		assertNull(state.shatter(0));
		assertNull(state.shatter(2));
	}
}
