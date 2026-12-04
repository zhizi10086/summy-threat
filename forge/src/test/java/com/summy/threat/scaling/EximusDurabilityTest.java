package com.summy.threat.scaling;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.summy.threat.Config;
import com.summy.threat.eximus.EximusShield;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EximusDurabilityTest {

	@AfterEach
	void resetConfig() {
		Config.SPEC.acceptConfig(null);
		ScalingState.refresh();
	}

	@Test
	void seKeepsLowTlAndReducesHighTlBodyAndShield() {
		loadTier(Config.TierMode.SE, 0.75D);
		assertEquals(22.2D, zombieHealth(0), 0.02D);
		assertEquals(161.54D, zombieHealth(10), 0.02D);
		assertEquals(283.38D, zombieHealth(15), 0.02D);
		assertEquals(445.71D, zombieHealth(20), 0.02D);
		assertEquals(222.86D, zombieHealth(20) * EximusShield.ratio(20), 0.02D);
	}

	@Test
	void otherTiersKeepTheirExistingBodyAndConfiguredShield() {
		for (Config.TierMode tier : new Config.TierMode[]{Config.TierMode.SR, Config.TierMode.FULL}) {
			loadTier(tier, 0.65D);
			double existing = ScalingState.healthMultiplier(20)
					* ScalingState.scale(Config.EXIMUS_HEALTH_MULTIPLIER_PER_TL[20].get(), ScalingState.rHp());
			assertEquals(existing * 20.0D, zombieHealth(20), 0.001D);
			assertEquals(0.65D, EximusShield.ratio(20), 0.001D);
		}
	}

	private static double zombieHealth(int tl) {
		return 20.0D * ScalingState.healthMultiplier(tl) * ScalingState.eximusMultiplier(tl);
	}

	private static void loadTier(Config.TierMode tier, double shield) {
		var values = CommentedConfig.inMemory();
		values.set("difficulty.mode", tier.name());
		values.set("defense.eximus_shield.eximus_shield_tl20_ratio", shield);
		Config.SPEC.acceptConfig(values);
		ScalingState.refresh();
	}
}
