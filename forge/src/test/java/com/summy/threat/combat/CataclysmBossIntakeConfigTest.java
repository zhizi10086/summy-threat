package com.summy.threat.combat;

import com.summy.threat.Config;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class CataclysmBossIntakeConfigTest {
	@Test
	void specDoesNotExposeFixedIntake() {
		var spec = Config.SPEC.getValues();
		assertFalse(spec.contains("cataclysm_boss_intake.cap_mode"));
		assertFalse(spec.contains("cataclysm_boss_intake.damage_cap"));
	}
}
