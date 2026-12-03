package com.summy.threat.combat;

import com.summy.threat.Config;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CataclysmBossIntakeConfigTest {
	@Test
	void specDoesNotExposeFixedIntake() {
		var spec = Config.SPEC.getValues();
		assertTrue(spec.contains("compatibility.cataclysm_boss_intake.enabled"));
		assertFalse(spec.contains("compatibility.cataclysm_boss_intake.cap_mode"));
		assertFalse(spec.contains("compatibility.cataclysm_boss_intake.damage_cap"));
	}
}
