package com.summy.threat.legendary;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegendaryActionMathTest {
	@Test
	void jadeVisualAnchorFollowsFeetWithoutChangingTheContactVolume() {
		double feet = 8.0D;
		double height = 1.8D;
		double contactTop = LegendaryActionMath.jadeContactAnchorY(feet, height);
		assertEquals(10.15D, contactTop, 1.0E-6D);
		assertEquals(6.15D, LegendaryActionMath.jadeContactMinY(contactTop, 4.0D), 1.0E-6D);
		assertEquals(feet, LegendaryActionMath.jadeVisualAnchorY(contactTop, height), 1.0E-6D);
		assertEquals(feet, LegendaryActionMath.jadeVisualAnchorY(
				LegendaryActionMath.jadeContactAnchorY(feet, 0.6D), 0.6D), 1.0E-6D);
	}

	@Test
	void damageAppliesAttackCurveAndPlayerSideFactor() {
		assertEquals(240.0F, LegendaryActionMath.damage(120.0D, 2.0D, 1.0D, true));
		assertEquals(2_400.0F, LegendaryActionMath.damage(120.0D, 2.0D, 1.0D, false));
	}

	@Test
	void jadeMultiplierDoublesUntilCap() {
		assertEquals(1, LegendaryActionMath.jadeMultiplier(0));
		assertEquals(2, LegendaryActionMath.jadeMultiplier(1));
		assertEquals(4, LegendaryActionMath.jadeMultiplier(2));
		assertEquals(8, LegendaryActionMath.jadeMultiplier(3));
		assertEquals(12, LegendaryActionMath.jadeMultiplier(4));
		assertEquals(12, LegendaryActionMath.jadeMultiplier(20));
	}

	@Test
	void jadeContactVolumeExtendsDownwardFromHeadAnchor() {
		assertEquals(6.0D, LegendaryActionMath.jadeContactMinY(10.0D, 4.0D));
		assertEquals(10.0D, LegendaryActionMath.jadeContactMaxY(10.0D));
	}

	@Test
	void doomClockFirstSectorCentersOnTargetDirection() {
		assertEquals(0.0D, LegendaryActionMath.clockwiseSectorOffset(0), 1.0E-9D);
		assertEquals(Math.PI / 2.0D,
				LegendaryActionMath.clockwiseSectorOffset(1), 1.0E-9D);
	}

	@Test
	void doomClockTelegraphsTheUpcomingSectorAndNeverWrapsAfterTheFourth() {
		int[] bursts = {30, 45, 60, 75};
		for (int sector = 0; sector < bursts.length; sector++) {
			int burst = bursts[sector];
			var warning = DoomClockAction.visualCue(burst - 5, 30, 15);
			int custom = 40 + sector * 11;
			assertEquals(sector, DoomClockAction.detonationAt(custom, 40, 11));
			assertEquals(sector, DoomClockAction.visualCue(custom - 5, 40, 11).sector());
			assertEquals(ThreatVisualEntity.WARNING, DoomClockAction.visualCue(custom - 5, 40, 11).phase());
			assertEquals(sector, warning.sector());
			assertEquals(ThreatVisualEntity.WARNING, warning.phase());
			assertTrue(warning.intensity() > DoomClockAction.visualCue(burst - 6, 30, 15).intensity());
			var impact = DoomClockAction.visualCue(burst, 30, 15);
			assertEquals(sector, impact.sector());
			assertEquals(ThreatVisualEntity.IMPACT, impact.phase());
			assertEquals(sector, DoomClockAction.detonationAt(burst, 30, 15));
			assertEquals(-1, DoomClockAction.detonationAt(burst + 1, 30, 15));
		}
		assertEquals(ThreatVisualEntity.IMPACT, DoomClockAction.visualCue(78, 30, 15).phase());
		assertEquals(0.0F, DoomClockAction.visualCue(79, 30, 15).intensity());
		assertEquals(0.0F, DoomClockAction.visualCue(89, 30, 15).intensity());
	}

	@Test
	void mirrorStepArrivalRingExpandsDuringTheExistingTenTickWarning() {
		assertEquals(0.75F, MirrorStepAction.arrivalRadius(0, 10, 5.0F), 1.0E-6F);
		assertEquals(2.875F, MirrorStepAction.arrivalRadius(5, 10, 5.0F), 1.0E-6F);
		assertEquals(5.0F, MirrorStepAction.arrivalRadius(10, 10, 5.0F), 1.0E-6F);
		assertEquals(5.0F, MirrorStepAction.arrivalRadius(20, 10, 5.0F), 1.0E-6F);
	}

	@Test
	void lairBreachMarksFourVentsInClockwiseTwelveTickIntervals() {
		assertEquals(-1, LairBreachAction.ventIndex(34));
		assertEquals(0, LairBreachAction.ventIndex(35));
		assertEquals(0, LairBreachAction.ventIndex(46));
		assertEquals(1, LairBreachAction.ventIndex(47));
		assertEquals(2, LairBreachAction.ventIndex(59));
		assertEquals(3, LairBreachAction.ventIndex(71));
		assertEquals(-1, LairBreachAction.ventIndex(79));
		assertEquals(1, LairBreachAction.eruptedFlags(35));
		assertEquals(3, LairBreachAction.eruptedFlags(47));
		assertEquals(15, LairBreachAction.eruptedFlags(71));
	}

	@Test
	void eachLairBurstDecaysIndependentlyWhenTheNextVentBursts() {
		assertEquals(35, LairBreachAction.burstTick(0));
		assertEquals(47, LairBreachAction.burstTick(1));
		assertEquals(59, LairBreachAction.burstTick(2));
		assertEquals(71, LairBreachAction.burstTick(3));
		assertEquals(0.375F, LairBreachAction.ventGlow(40, 0));
		assertEquals(1.0F, LairBreachAction.ventGlow(47, 1));
		assertEquals(0.0F, LairBreachAction.ventGlow(43, 0));
		assertEquals(0.125F, LairBreachAction.ventGlow(78, 3));
	}

	@Test
	void legendaryRiposteCrackChargesOnlyDuringItsTwentyTickWarning() {
		assertEquals(0.0F, LegendaryRiposteAction.chargeProgress(0), 1.0E-6F);
		assertEquals(0.5F, LegendaryRiposteAction.chargeProgress(10), 1.0E-6F);
		assertEquals(1.0F, LegendaryRiposteAction.chargeProgress(20), 1.0E-6F);
		assertEquals(1.0F, LegendaryRiposteAction.chargeProgress(30), 1.0E-6F);
	}

	@Test
	void finalWaveKeepsRunningUntilMaximumRadiusIsCleared() {
		assertEquals(78, LegendaryActionMath.waveEndExclusiveAge(45, 18.0D, 0.6D));
	}

	@Test
	void waveGeometryKeepsTheLastWaveAndRotatesTheDragonGap() {
		var dragon = LegendaryWavePattern.DRAGON;
		var decay = LegendaryWavePattern.DECAY;
		assertEquals(233, dragon.endAge(LegendaryWavePattern.MAX_RADIUS));
		assertEquals(124, decay.endAge(LegendaryWavePattern.MAX_RADIUS));
		assertEquals(47, dragon.waveAge(dragon.endAge(LegendaryWavePattern.MAX_RADIUS) - 1, 3));
		assertTrue(dragon.isPresent(dragon.waveAge(dragon.endAge(LegendaryWavePattern.MAX_RADIUS) - 1, 3), LegendaryWavePattern.MAX_RADIUS));
		assertTrue(!dragon.isPresent(dragon.waveAge(dragon.endAge(LegendaryWavePattern.MAX_RADIUS), 3), LegendaryWavePattern.MAX_RADIUS));
		assertEquals(7.2D, dragon.radiusAt(dragon.waveAge(123, 1), LegendaryWavePattern.MAX_RADIUS), 1.0E-9D);
		assertEquals(1.2D, decay.width, 1.0E-9D);
		double base = 2.8D;
		double gap = dragon.gapCenter(base, 1);
		assertTrue(!dragon.inDangerAngle(gap - 2.0D * Math.PI, base, 1));
		assertTrue(!dragon.inDangerAngle(gap + Math.toRadians(45.0D), base, 1));
		assertTrue(dragon.inDangerAngle(gap + Math.toRadians(45.1D), base, 1));
		assertTrue(!dragon.inDangerAngle(gap + Math.PI, base, 1));
		assertEquals(27, decay.lastHit(18));
		assertEquals(28, decay.lastHit(18.5));
		assertEquals(5, dragon.lastHit(1));
		assertEquals(122, dragon.lastHit(48));
		assertTrue(decay.inDangerAngle(base, base, 0));
	}

	@Test
	void reverseGravityProducesNetUpwardMotionAgainstVanillaGravity() {
		double lift = LegendaryActionMath.reverseGravityLiftVelocity();
		assertTrue(lift > 0.08D);
		assertEquals(5.6D, (lift - 0.08D) * 40.0D, 0.2D);
	}
}
