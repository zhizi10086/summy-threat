package com.summy.threat.legendary;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegendaryActionPoolTest {
	@Test
	void bossProfilesExposeExpectedPools() {
		assertTrue(LegendaryActionPool.eligible(LegendaryBossProfile.none()).isEmpty());
		assertEquals(9, LegendaryActionPool.eligible(LegendaryBossProfile.genericBoss()).size());
		assertEquals(12, LegendaryActionPool.eligible(LegendaryBossProfile.enderDragon()).size());
		assertEquals(10, LegendaryActionPool.eligible(LegendaryBossProfile.wither()).size());
		assertEquals(10, LegendaryActionPool.eligible(LegendaryBossProfile.warden()).size());
		assertEquals(11, LegendaryActionPool.eligible(LegendaryBossProfile.dragonBoss()).size());
	}

	@Test
	void targetedLegendaryActionsAreNaturallyEligibleForBosses() {
		for (LegendaryBossProfile profile : List.of(
				LegendaryBossProfile.genericBoss(), LegendaryBossProfile.enderDragon(),
				LegendaryBossProfile.wither(), LegendaryBossProfile.warden(),
				LegendaryBossProfile.dragonBoss())) {
			List<LegendaryActionId> eligible = LegendaryActionPool.eligible(profile);
			assertTrue(eligible.contains(LegendaryActionId.MAGNETIC_FIELD));
			assertTrue(eligible.contains(LegendaryActionId.BINDING_SEAL));
		}
		assertFalse(LegendaryActionPool.eligible(LegendaryBossProfile.none())
				.contains(LegendaryActionId.MAGNETIC_FIELD));
	}

	@Test
	void exclusiveAndDragonActionsOnlyAppearInAllowedPools() {
		List<LegendaryActionId> generic = LegendaryActionPool.eligible(
				LegendaryBossProfile.genericBoss());
		assertFalse(generic.contains(LegendaryActionId.DRAGONFALL_EDICT));
		assertFalse(generic.contains(LegendaryActionId.FRIGHTFUL_PRESENCE));

		List<LegendaryActionId> ender = LegendaryActionPool.eligible(
				LegendaryBossProfile.enderDragon());
		assertTrue(ender.contains(LegendaryActionId.DRAGONFALL_EDICT));
		assertTrue(ender.contains(LegendaryActionId.FRIGHTFUL_PRESENCE));
		assertTrue(ender.contains(LegendaryActionId.DRAGON_LAIR_PULSE));

		List<LegendaryActionId> dragon = LegendaryActionPool.eligible(
				LegendaryBossProfile.dragonBoss());
		assertFalse(dragon.contains(LegendaryActionId.DRAGONFALL_EDICT));
		assertTrue(dragon.contains(LegendaryActionId.FRIGHTFUL_PRESENCE));
		assertTrue(dragon.contains(LegendaryActionId.DRAGON_LAIR_PULSE));
	}

	@Test
	void weightedRollAlwaysReturnsEligibleAction() {
		LegendaryBossProfile profile = LegendaryBossProfile.enderDragon();
		List<LegendaryActionId> eligible = LegendaryActionPool.eligible(profile);
		RandomSource random = RandomSource.create(42L);
		boolean magneticDrawn = false;
		boolean bindingDrawn = false;
		for (int i = 0; i < 1000; i++) {
			LegendaryActionId rolled = LegendaryActionPool.roll(profile, random);
			assertTrue(eligible.contains(rolled));
			magneticDrawn |= rolled == LegendaryActionId.MAGNETIC_FIELD;
			bindingDrawn |= rolled == LegendaryActionId.BINDING_SEAL;
		}
		assertTrue(magneticDrawn, "Magnetic Field should be reachable through the natural weighted roll");
		assertTrue(bindingDrawn, "Fourfold Seal should be reachable through the natural weighted roll");
	}
}
