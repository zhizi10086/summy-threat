package com.summy.threat.scaling;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.summy.threat.Config;
import com.summy.threat.eximus.EximusShield;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExtendedThreatLevelTest {
	private static void load(String tier, int maximum) {
		var config = CommentedConfig.inMemory();
		config.set("difficulty.mode", tier);
		config.set("difficulty.max_tl", maximum);
		Config.SPEC.acceptConfig(config);
		ScalingState.refresh();
	}

	@AfterEach void reset() {
		Config.SPEC.acceptConfig(null);
		ScalingState.refresh();
	}

	private static double[] sample(int tl) {
		return new double[]{ScalingState.normalHealthMultiplier(tl), ScalingState.normalAttackMultiplier(tl),
				ScalingState.healthMultiplier(tl), ScalingState.attackMultiplier(tl), ScalingState.relativeAttackMultiplier(tl),
				ScalingState.armorValue(tl), ScalingState.toughnessValue(tl), ScalingState.eximusMultiplier(tl), EximusShield.ratio(tl)};
	}

	@Test void 低段逐级不变且技能分母不随最高等级移动() {
		load("FULL", 20);
		var old = java.util.stream.IntStream.rangeClosed(0, 20).mapToObj(ExtendedThreatLevelTest::sample).toList();
		load("FULL", 9999);
		for (int i = 0; i <= 20; i++) assertArrayEquals(old.get(i), sample(i));
		for (double[] row : new double[][]{{21,44.5,16.06,52.9,18.37}, {25,58.5,22.3,72.5,26.09},
				{30,76,30.1,97,35.74}, {50,146,61.3,195,74.34}}) {
			var actual = sample((int)row[0]);
			for (int i = 0; i < 4; i++) assertEquals(row[i+1], actual[i], 1e-8);
			assertEquals(row[4]/16.44, actual[4], 1e-8);
		}
		assertEquals(699350, 20 * ScalingState.normalHealthMultiplier(9999), 1e-6);
		for (double x : sample(9999)) assertTrue(Double.isFinite(x));
		load("SE", 50);
		assertTrue(ScalingState.eximusMultiplier(30) > 0);
		assertEquals(0.5, EximusShield.ratio(50));
	}

	@Test void 高段继承标定点且单点不改变后续斜率() {
		var draft = new ScriptedThreatRules.Draft(9999);
		draft.category("normal", Map.of("health", Map.of(25,70), "segments", Map.of("health", List.of(
				Map.of("from",21,"to",30,"type","linear","slope",4), Map.of("from",31,"type","linear","slope",2)))));
		draft.entity("minecraft:zombie",Map.of("tl",25,"curves",Map.of("health",Map.of(25,65))));
		var rules = draft.finish(50);
		var role = ScriptedThreatRules.Role.NORMAL;
		var other = new ScriptedThreatRules.Facts("minecraft:husk", "", "", 0);
		var zombie = new ScriptedThreatRules.Facts("minecraft:zombie", "", "", 0);
		for (int[] row : new int[][]{{24,57},{25,70},{26,65},{30,81},{31,83}})
			assertEquals(row[1], rules.resolve(other, role, row[0]).health().value(), 1e-8);
		assertEquals(65, rules.resolve(zombie, role, 25).health().value(), 1e-8);
		assertThrows(IllegalArgumentException.class, () -> draft.finish(20));
	}

	@Test void 有限末段沿末级差续接而开放段保留指数() {
		var finite = LevelSegments.parse(List.of(Map.of("from",21,"to",22,"type","exponential","ratio",2)), 50, 0);
		assertEquals(8, finite.evaluate(24,1,0));
		var open = LevelSegments.parse(List.of(Map.of("from",21,"type","exponential","ratio",2)), 22, 0);
		assertEquals(16, open.evaluate(24,1,0));
		var flat = LevelSegments.parse(List.of(Map.of("from",21,"type","constant","base",7)), 50, 0);
		assertEquals(7, flat.evaluate(50,1,0));
	}

	@Test void 跨界断档和溢出不可发布() {
		for (var row : List.of(Map.of("from",22,"type","constant"), Map.of("from",21,"to",51,"type","constant"),
				Map.of("from",21,"type","exponential","ratio",100), Map.of("from",21,"type","linear","slope",Double.NaN),
				Map.of("from",21,"type","linear","slope",-1,"base",10))) {
			var draft = new ScriptedThreatRules.Draft(50);
			assertThrows(IllegalArgumentException.class, () -> {
				draft.category("boss",Map.of("segments",Map.of("health",List.of(row))));
				draft.finish();
			});
			assertThrows(IllegalArgumentException.class, draft::finish);
		}
	}
}
