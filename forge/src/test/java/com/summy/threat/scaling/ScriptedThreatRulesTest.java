package com.summy.threat.scaling;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScriptedThreatRulesTest {

	@Test
	void 未指定的档位和属性沿用原值() {
		var draft = new ScriptedThreatRules.Draft();
		draft.category("normal", Map.of("health", Map.of("20", 32), "armor", Map.of(10, 13)));
		var rules = draft.finish();
		var normal = rules.resolve(mob("minecraft:zombie", "minecraft:overworld", "natural", 0),
				ScriptedThreatRules.Role.NORMAL, 20);
		assertEquals(640.0, normal.health().target(20.0, 820.0));
		assertEquals(25.0, normal.armor().target(2.0, 25.0));
		assertEquals(145.0, normal.attack().target(10.0, 145.0));
		var leader = rules.resolve(mob("minecraft:zombie", "minecraft:overworld", "natural", 0),
				ScriptedThreatRules.Role.LEADER, 20);
		assertEquals(1000.0, leader.health().target(20.0, 1000.0));
	}

	@Test
	void 五阶火龙规则不会外溢到低阶或另一维度() {
		var draft = new ScriptedThreatRules.Draft();
		draft.category("boss", Map.of("health", Map.of(20, 12), "toughness", Map.of("20", 45)));
		draft.entity("iceandfire:fire_dragon", Map.of("tl", 12));
		draft.entity("iceandfire:fire_dragon", Map.of("when", Map.of("minDragonStage", 5,
				"dimension", "minecraft:overworld", "source", "natural"), "participation", "scaled", "kind", "boss", "tl", 20,
				"curves", Map.of("attack", Map.of(20, 3)), "attributes", Map.of("health", 7000)));
		var rules = draft.finish();
		var fireDragon = mob("iceandfire:fire_dragon", "minecraft:overworld", "natural", 5);
		var match = rules.entity(fireDragon);
		assertEquals(ScriptedThreatRules.Participation.SCALED, match.participation());
		assertEquals(ScriptedThreatRules.Role.BOSS, match.role());
		assertEquals(20, match.tl());
		var effective = rules.resolve(fireDragon, match.role(), match.tl());
		assertEquals(7000.0, effective.health().target(70.0, 4000.0));
		assertEquals(90.0, effective.attack().target(30.0, 300.0));
		assertEquals(45.0, effective.toughness().target(0.0, 50.0));
		assertEquals(12, rules.entity(mob("iceandfire:fire_dragon", "minecraft:overworld", "natural", 4)).tl());
		assertEquals(12, rules.entity(mob("iceandfire:fire_dragon", "minecraft:the_nether", "natural", 5)).tl());
		assertEquals(12, rules.entity(mob("iceandfire:fire_dragon", "minecraft:overworld", "spawner", 5)).tl());
	}

	@Test
	void 参与关闭与固定零级不同且拒绝半套规则() {
		var draft = new ScriptedThreatRules.Draft();
		draft.entity("minecraft:zombie", Map.of("participation", "native"));
		draft.entity("minecraft:skeleton", Map.of("participation", "scaled", "tl", 0));
		var old = draft.finish();
		assertEquals(ScriptedThreatRules.Participation.NATIVE,
				old.entity(mob("minecraft:zombie", "minecraft:overworld", "natural", 0)).participation());
		assertEquals(0, old.entity(mob("minecraft:skeleton", "minecraft:overworld", "natural", 0)).tl());
		var reload = new ScriptedThreatRules.Draft();
		reload.category("boss", Map.of("health", Map.of(20, 49)));
		assertThrows(IllegalArgumentException.class,
				() -> reload.entity("minecraft:zombie", Map.of("tl", 21)));
		assertThrows(IllegalArgumentException.class, reload::finish);
		assertEquals(ScriptedThreatRules.Participation.NATIVE,
				old.entity(mob("minecraft:zombie", "minecraft:overworld", "natural", 0)).participation());
		assertNull(new ScriptedThreatRules.Draft().finish()
				.entity(mob("minecraft:zombie", "minecraft:overworld", "natural", 0)).participation());
	}

	private static ScriptedThreatRules.Facts mob(String id, String dimension, String source, int stage) {
		return new ScriptedThreatRules.Facts(id, dimension, source, stage);
	}
}
