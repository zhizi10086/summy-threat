package com.summy.threat.scaling;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.summy.threat.Config;
import com.summy.threat.scaling.MonsterScaler.Kind;
import org.junit.jupiter.api.Test;

import static com.summy.threat.scaling.NoMercy.*;
import static org.junit.jupiter.api.Assertions.*;

class NoMercyTest {
	@Test void manualAndAutomaticLevelsStayIndependent() {
		assertEquals(20, OFF.maximum(20));
		assertEquals(9999, CONQUEST.maximum(20));
		assertEquals(140, CONQUEST.automatic(20));
		assertEquals(40, SHARED_DOOM.automatic(0));
		assertEquals(40, CATACLYSM.automatic(20));
		assertEquals(20, CATACLYSM.health(Kind.NORMAL, 20, 0, 6));
		assertEquals(0, CATACLYSM.shield(0, 6));
		assertEquals(2.5, CONQUEST.multiplier(20));
		assertEquals(2.5, SHARED_DOOM.multiplier(0));
		assertEquals(4, SHARED_DOOM.multiplier(5));
		assertEquals(4, CATACLYSM.multiplier(1));
		assertEquals(9, CATACLYSM.multiplier(7));
	}

	@Test void allLevelsRemainOrderedAndWritable() {
		for (var rule : new NoMercy[]{CONQUEST, SHARED_DOOM, CATACLYSM}) {
			for (int players = 1; players <= rule.partyLimit(); players++) {
				double[] last = new double[4];
				double shield = 0;
				for (int tl = 1; tl <= 9999; tl++) {
					double previous = 0;
					for (Kind kind : Kind.values()) {
						double hp = rule.health(kind, kind == Kind.BOSS ? 500 : 20, tl, players);
						assertTrue(hp >= previous && hp >= last[kind.ordinal()] && hp < HEALTH_CAP);
						assertEquals(hp - 1, (float) hp - 1F);
						last[kind.ordinal()] = previous = hp;
					}
					double next = rule.shield(tl, players);
					assertTrue(next >= shield && next < HEALTH_CAP);
					shield = next;
				}
			}
		}
	}

	@Test void compressionAndPeakMatchApprovedExamples() {
		assertEquals(10000, compress(10000, 10000));
		assertEquals(1550000, compress(50000 * Math.pow(8.5, 4), 50000), 1e-6);
		assertEquals(15750000, CATACLYSM.health(Kind.BOSS, 1e40, 9999, 6));
		assertEquals(147308, CONQUEST.health(Kind.NORMAL, 20, 9999, 1));
		assertEquals(905152, SHARED_DOOM.health(Kind.EXIMUS, 20, 9999, 4));
		assertEquals(5240301, CATACLYSM.health(Kind.LEADER, 20, 9999, 6));
		assertEquals(13183984, CATACLYSM.health(Kind.BOSS, 500, 9999, 6));
		assertEquals(1867085, Math.round(CATACLYSM.shield(9999, 6)));
		assertEquals(213903.26, attack(9999) * 3, 0.01);
		for (var kind : Kind.values()) {
			double f = armorFactor(kind, 9999);
			assertEquals(100, armor(kind, f) * f, 1e-9);
			assertEquals(90, magic(kind, 9999));
		}
	}

	@Test void disabledModesStillWin() {
		try {
			for (String mode : new String[]{"none", "full"}) {
				var config = CommentedConfig.inMemory();
				config.set("difficulty.mode", mode);
				config.set("difficulty.no_mercy", "cataclysm");
				config.set("difficulty.global_tl", mode.equals("none") ? -1 : -2);
				Config.SPEC.acceptConfig(config);
				ScalingState.refresh();
				assertEquals(CATACLYSM, ScalingState.preset());
				assertFalse(ScalingState.noMercy(9999));
			}
		} finally {
			Config.SPEC.acceptConfig(null);
			ScalingState.refresh();
		}
	}
}
