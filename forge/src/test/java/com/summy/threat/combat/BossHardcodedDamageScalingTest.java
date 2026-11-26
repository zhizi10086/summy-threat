package com.summy.threat.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossHardcodedDamageScalingTest {
	@Test
	void cataclysmLaserDoesNotRecognizeBuffOrMeleeWithSameCaster() {
		assertTrue(CataclysmLeaderDamage.isBossFixedHit("death_laser_beam", "cataclysm:deathlaser"));
		assertTrue(CataclysmLeaderDamage.isBossFixedHit("void_rune", "minecraft:indirect_magic"));
		assertFalse(CataclysmLeaderDamage.isBossFixedHit("death_laser_beam", "cataclysm:abyssal_burn"));
		assertFalse(CataclysmLeaderDamage.isBossFixedHit("ignis", "minecraft:mob_attack"));
		assertFalse(CataclysmLeaderDamage.isBossFixedHit("the_leviathan", "cataclysm:deathlaser"));
	}
}
