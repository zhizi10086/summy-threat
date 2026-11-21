package com.summy.threat.boss;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BossAbilityRulesTest {
	@Test
	void selectionRejectsCorruptionAndRetainsAnExplicitClear() {
		assertEquals(List.of(), BossAbilityId.decode(""));
		assertNull(BossAbilityId.decode("verdict_ray,verdict_ray,spell_eater"));
		assertNull(BossAbilityId.decode("verdict_ray,missing,spell_eater"));
		assertEquals(3, BossAbilityId.decode("verdict_ray,collapse_mark,spell_eater").size());
	}

	@Test
	void cooldownUsesAbsoluteTimeAfterNbtCopy() {
		CompoundTag saved = new CompoundTag();
		BossAbilityId.VERDICT_RAY.startCooldown(saved, 1000, 180);
		assertFalse(BossAbilityId.VERDICT_RAY.ready(saved.copy(), 1179));
		assertTrue(BossAbilityId.VERDICT_RAY.ready(saved.copy(), 1180));
	}

	@Test
	void aRayCannotHitBehindTheClippedEndpoint() {
		Vec3 origin = Vec3.ZERO;
		Vec3 end = new Vec3(6, 0, 0);
		assertTrue(BossCombatRules.inRay(new Vec3(5.9, 0.75, 0), origin, end));
		assertFalse(BossCombatRules.inRay(new Vec3(5.9, 0.751, 0), origin, end));
		assertFalse(BossCombatRules.inRay(new Vec3(6.01, 0, 0), origin, end));
	}

	@Test
	void fractureUsesOnlyExcessAfterRegularDefenseAndHonorsTheSharedCap() {
		assertEquals(2100, BossCombatRules.damageAfterDefense(2100, 35000, 0, 35, 6, 50), 0.01);
		assertEquals(3550, BossCombatRules.damageAfterDefense(5000, 35000, 0, 35, 6, 50), 0.01);
		assertEquals(3250, BossCombatRules.damageAfterDefense(5000, 35000, 18, 35, 6, 50), 0.01);
		assertEquals(1000, BossCombatRules.damageAfterDefense(1000, 35000, 18, 0, 6, 50), 0.01);
	}

	@Test
	void pressureKeepsItsPreviousStateBetweenTheTwoHealthThresholds() {
		assertTrue(BossCombatRules.pressured(false, 50, 100, 50, 55));
		assertFalse(BossCombatRules.pressured(false, 52, 100, 50, 55));
		assertTrue(BossCombatRules.pressured(true, 55, 100, 50, 55));
		assertFalse(BossCombatRules.pressured(true, 55.01, 100, 50, 55));
	}

	@Test
	void distantBastionUsesStrictRangeAndAnInclusiveRecoveryTick() {
		assertFalse(BossCombatRules.distantBastion(144, 100, 100));
		assertFalse(BossCombatRules.distantBastion(145, 99, 100));
		assertTrue(BossCombatRules.distantBastion(145, 100, 100));
		assertEquals(650, BossCombatRules.damageAfterDefense(1000, 35000, 10, 35, 6, 0, 25), 0.01);
		assertEquals(650, BossCombatRules.damageAfterDefense(1000, 35000, 18, 35, 6, 0, 25), 0.01);
	}

	@Test
	void aegisUsesTheOriginalRecoveryDeadlineAfterMoreHitsAndCatchesUpAfterUnload() {
		var ready = new BossCombatRules.Charges(3, 0);
		var first = ready.spend(1000, 160);
		var second = first.spend(1022, 160);
		assertEquals(1, second.count());
		assertEquals(1160, second.next());
		assertEquals(second, second.restore(1159, 3, 160));
		assertEquals(new BossCombatRules.Charges(2, 1320), second.restore(1160, 3, 160));
		assertEquals(ready, second.restore(1320, 3, 160));
	}
	@Test
	void tempoCountsOnlyDistinctTicksInARollingWindowAndDoesNotBankHitsInCooldown() {
		var first = BossCombatRules.Tempo.EMPTY.hit(20, 60, 3, 60, 120);
		assertEquals(first, first.hit(20, 60, 3, 60, 120));
		var expiredFirst = first.hit(40, 60, 3, 60, 120).hit(80, 60, 3, 60, 120);
		assertFalse(expiredFirst.active(80));
		var activated = expiredFirst.hit(81, 60, 3, 60, 120);
		assertTrue(activated.active(81));
		assertTrue(activated.active(140));
		assertFalse(activated.active(141));
		assertEquals(activated, activated.hit(180, 60, 3, 60, 120));
		assertEquals(activated, activated.hit(200, 60, 3, 60, 120));
		assertFalse(activated.hit(201, 60, 3, 60, 120).active(201));
	}

}
