package com.summy.threat.scaling;

import com.summy.threat.Config;
import com.summy.threat.api.ThreatConfigApi;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThreatLevelTablesTest {
	private static final double[] NORMAL_HEALTH = {
			1.0000, 1.4007, 1.8759, 2.4394, 3.1076, 3.9000, 4.8396, 5.9539, 7.2752, 8.8420,
			10.7000, 12.7645, 14.9806, 17.4444, 20.2521, 23.5000, 27.0000, 30.5000, 34.0000, 37.5000, 41.0000
	};
	private static final double[] NORMAL_ATTACK = {
			1.0000, 1.0000, 1.0878, 1.1916, 1.3145, 1.4600, 1.6321, 1.8359, 2.0770, 2.3623,
			2.7000, 3.1012, 3.6234, 4.3449, 5.3443, 6.7000, 8.2600, 9.8200, 11.3800, 12.9400, 14.5000
	};
	private static final double[] ARMOR = {
			0, 0, 1, 2, 3, 4, 5, 6, 8, 10, 12, 14, 16, 18, 20, 22, 25, 28, 31, 34, 38
	};
	private static final double[] TOUGHNESS = {
			0, 0, 0, 0, 1, 2, 3, 4, 5, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28
	};
	private static final double[] NORMAL_MAGIC_RESISTANCE = {
			0, 0, 0, 1, 2, 3, 5, 7, 9, 11, 14, 17, 20, 23, 26, 30, 34, 39, 44, 49, 55
	};
	private static final double[] EXIMUS_MAGIC_RESISTANCE = {
			5, 5, 5, 6, 7, 8, 10, 12, 14, 16, 19, 22, 25, 28, 31, 35, 39, 44, 49, 54, 60
	};
	private static final double[] LEADER_BOSS_MAGIC_RESISTANCE = {
			40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60
	};
	private static final double[] EXIMUS_HEALTH = {
			1.20, 1.21, 1.22, 1.24, 1.26, 1.30, 1.33, 1.36, 1.40, 1.45, 1.50,
			1.55, 1.60, 1.65, 1.70, 1.75, 1.85, 1.95, 2.05, 2.12, 2.20
	};

	@Test
	void ordinaryCurvesMatchApprovedTwentyOneLevelValuesAndAreMonotonic() {
		double previousHealth = 0.0D;
		double previousAttack = 0.0D;
		for (int tl = 0; tl <= 20; tl++) {
			double health = ThreatLevelTables.normalHealthMultiplier(tl);
			double attack = ThreatLevelTables.normalAttackMultiplier(tl);
			assertEquals(NORMAL_HEALTH[tl], health, 5.0E-5D, "生命 TL" + tl);
			assertEquals(NORMAL_ATTACK[tl], attack, 5.0E-5D, "攻击 TL" + tl);
			assertTrue(health >= previousHealth, "生命曲线在 TL" + tl + " 不得下降");
			assertTrue(attack >= previousAttack, "攻击曲线在 TL" + tl + " 不得下降");
			previousHealth = health;
			previousAttack = attack;
		}
	}

	@Test
	void formulaTablesPreserveEveryExistingDefaultPoint() {
		for (int tl = 0; tl <= 20; tl++) {
			assertEquals(ARMOR[tl], ThreatLevelTables.armor(tl), 1.0E-9D, "护甲 TL" + tl);
			assertEquals(TOUGHNESS[tl], ThreatLevelTables.toughness(tl), 1.0E-9D, "韧性 TL" + tl);
			assertEquals(NORMAL_MAGIC_RESISTANCE[tl], ThreatLevelTables.normalMagicResistance(tl),
					1.0E-9D, "普通法抗 TL" + tl);
			assertEquals(EXIMUS_MAGIC_RESISTANCE[tl], ThreatLevelTables.eximusMagicResistance(tl),
					1.0E-9D, "卓越法抗 TL" + tl);
			assertEquals(LEADER_BOSS_MAGIC_RESISTANCE[tl], ThreatLevelTables.leaderBossMagicResistance(tl),
					1.0E-9D, "首领/Boss 法抗 TL" + tl);
			assertEquals(EXIMUS_HEALTH[tl], ThreatLevelTables.eximusHealthMultiplier(tl),
					1.0E-9D, "卓越额外生命 TL" + tl);
		}
	}

	@Test
	void formulaDefaultsAreRegisteredAsIndependentServerConfigEntries() {
		for (int tl = 0; tl <= 20; tl++) {
			assertEquals(NORMAL_HEALTH[tl], Config.NORMAL_HEALTH_MULTIPLIER_PER_TL[tl].getDefault(),
					0.0051D, "普通生命配置 TL" + tl);
			assertEquals(NORMAL_ATTACK[tl], Config.NORMAL_ATTACK_MULTIPLIER_PER_TL[tl].getDefault(),
					0.0051D, "普通攻击配置 TL" + tl);
			assertEquals(ARMOR[tl], Config.MONSTER_ARMOR_PER_TL[tl].getDefault(), 1.0E-9D, "护甲配置 TL" + tl);
			assertEquals(TOUGHNESS[tl], Config.MONSTER_TOUGHNESS_PER_TL[tl].getDefault(),
					1.0E-9D, "韧性配置 TL" + tl);
			assertEquals(EXIMUS_HEALTH[tl], Config.EXIMUS_HEALTH_MULTIPLIER_PER_TL[tl].getDefault(),
					1.0E-9D, "卓越生命配置 TL" + tl);
		}
		assertEquals(21, ThreatConfigApi.keys("normal_health_multiplier_per_tl").size());
		assertEquals(21, ThreatConfigApi.keys("normal_attack_multiplier_per_tl").size());
		assertEquals(21, ThreatConfigApi.keys("monster_armor_per_tl").size());
		assertEquals(21, ThreatConfigApi.keys("monster_toughness_per_tl").size());
		assertEquals(48.0D, Config.HEALTH_MULTIPLIER_PER_TL[20].getDefault(), 1.0E-9D,
				"Boss 等现有共享生命 TL20 锚点保持不变");
		assertEquals(16.44D, Config.ATTACK_MULTIPLIER_PER_TL[20].getDefault(), 1.0E-9D,
				"Boss 与共享技能 TL20 攻击锚点保持不变");
		assertTrue(ThreatConfigApi.keys("magic_resistance").contains("magic_resistance.normal_tl0"));
		assertTrue(ThreatConfigApi.keys("magic_resistance").contains("magic_resistance.eximus_tl20"));
		assertTrue(ThreatConfigApi.keys("magic_resistance").contains("magic_resistance.leader_boss_tl20"));
	}

	@Test
	void generatedGrowthAndRewardDefaultsHaveAtMostTwoDecimalPlaces() {
		for (String group : List.of("growth.normal.health", "growth.normal.attack", "growth.shared.armor",
				"growth.shared.toughness", "growth.eximus.health", "defense.magic_resistance.normal",
				"defense.magic_resistance.eximus", "defense.magic_resistance.leader_boss",
				"rewards.threat_rewards.materials", "rewards.threat_rewards.rare_chance",
				"rewards.threat_rewards.experience")) {
			for (String path : ThreatConfigApi.keys(group)) {
				var value = BigDecimal.valueOf(((Number) ThreatConfigApi.defaultValue(path)).doubleValue());
				assertTrue(value.stripTrailingZeros().scale() <= 2, path + " = " + value);
			}
		}
	}
}
