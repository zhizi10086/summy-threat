package com.summy.threat.legendary;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DragonSurfaceRulesTest {
	@Test
	void onlyDragonOrEximusOwnersNeedSurfaceProxyLookup() {
		assertTrue(DragonSurfaceRules.needsOwnerVisualLookup(true, false));
		assertTrue(DragonSurfaceRules.needsOwnerVisualLookup(false, true));
		assertFalse(DragonSurfaceRules.needsOwnerVisualLookup(false, false));
	}

	@Test
	void rimStrengthOnlyHighlightsGrazingAngles() {
		assertEquals(1.0F, DragonSurfaceRules.rimStrength(0.0F), 1.0E-6F);
		assertEquals(0.0F, DragonSurfaceRules.rimStrength(1.0F), 1.0E-6F);
		assertEquals(0.0F, DragonSurfaceRules.rimStrength(-1.0F), 1.0E-6F);
		assertTrue(DragonSurfaceRules.rimStrength(0.3F) > DragonSurfaceRules.rimStrength(0.8F));
	}

	@Test
	void dragonScaleAuraUsesHighContrastPinkRim() {
		assertTrue(DragonSurfaceRules.tracksSurfaceOwner(
				ThreatVisualEntity.BOSS, ThreatVisualEntity.AURA, "ancient_dragon_scales"));
		assertEquals(0xFF72C4,
				DragonSurfaceRules.color(ThreatVisualEntity.BOSS, "ancient_dragon_scales", 0xFF72C4));
	}

	@Test
	void eximusShieldAuraUsesLightBlueRim() {
		assertTrue(DragonSurfaceRules.tracksSurfaceOwner(
				ThreatVisualEntity.EXIMUS, ThreatVisualEntity.AURA, "eximus_shield"));
		assertEquals(0x8FD3FF,
				DragonSurfaceRules.color(ThreatVisualEntity.EXIMUS, "eximus_shield", 0x57BFFF));
	}

	@Test
	void unrelatedShellsDoNotBecomeBodyRims() {
		assertFalse(DragonSurfaceRules.tracksSurfaceOwner(
				ThreatVisualEntity.BOSS, ThreatVisualEntity.AURA, "spell_eater"));
		assertFalse(DragonSurfaceRules.tracksSurfaceOwner(
				ThreatVisualEntity.EXIMUS, ThreatVisualEntity.AURA, "magnet"));
		assertEquals(0xB76CFF,
				DragonSurfaceRules.color(ThreatVisualEntity.BOSS, "spell_eater", 0xB76CFF));
	}
}
