package com.summy.threat.legendary;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DragonSurfaceRulesTest {
	@Test
	void regionalAndBossBaseResistanceBindWithoutCapturingOtherAuras() {
		assertEquals(DragonSurfaceRules.Layer.RESISTANCE,
				DragonSurfaceRules.layer(ThreatVisualEntity.LEADER, ThreatVisualEntity.AURA, "legendary_resistance"));
		assertEquals(DragonSurfaceRules.Layer.RESISTANCE,
				DragonSurfaceRules.layer(ThreatVisualEntity.BOSS, ThreatVisualEntity.AURA, "legendary_resistance"));
		assertNull(DragonSurfaceRules.layer(ThreatVisualEntity.BOSS, ThreatVisualEntity.AURA, "spell_eater"));
		assertNull(DragonSurfaceRules.layer(ThreatVisualEntity.EXIMUS, ThreatVisualEntity.AURA, "magnet"));
	}

	@Test
	void aScaleImpactRaisesOnlyRoseAndKeepsTheGoldBand() {
		var layers = new DragonSurfaceRules.Layers();
		layers.add(DragonSurfaceRules.Layer.RESISTANCE, ThreatVisualEntity.ACTIVE, 1.0F);
		layers.add(DragonSurfaceRules.Layer.SCALES, ThreatVisualEntity.ACTIVE, 1.0F);
		float gold = layers.gold();
		float rose = layers.rose();

		layers.add(DragonSurfaceRules.Layer.SCALES, ThreatVisualEntity.IMPACT, 1.0F);
		assertEquals(gold, layers.gold());
		assertTrue(gold > 0.0F && layers.rose() > rose && rose > 0.0F);
		assertEquals(0.0F, layers.cyan());
	}

	@Test
	void eximusCanFadeWithoutAcquiringOtherDefenseBands() {
		var layers = new DragonSurfaceRules.Layers();
		layers.add(DragonSurfaceRules.Layer.SHIELD, ThreatVisualEntity.ACTIVE, 0.25F);
		assertEquals(0.18F, layers.cyan(), 0.00001F);
		assertEquals(0.0F, layers.gold());
		assertEquals(0.0F, layers.rose());
	}
}
