package com.summy.threat.scaling;

import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;

import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScriptedThreatRulesTest {
	@Test
	void 技能参数按字段继承且不影响抽取() {
		var draft = new ScriptedThreatRules.Draft();
		draft.category("leader", Map.of("skills", Map.of("leader", Map.of("params", Map.of(
				"hunt_ray", Map.of("damage_base", 48, "windup_ticks", 45, "range", 12),
				"phase_lunge", Map.of("damage_base", 36))))));
		draft.entity("minecraft:husk", Map.of("when", Map.of("dimension", "minecraft:overworld"), "skills",
				Map.of("leader", Map.of("params", Map.of("hunt_ray", Map.of("damage_base", 0, "cooldown_ticks", 200))))));
		var rules = draft.finish();
		var policy = rules.skills(rules.entity(mob("minecraft:husk", "minecraft:overworld", "natural", 0)),
				ScriptedThreatRules.Role.LEADER).get(ScriptedSkillRules.Family.LEADER);
		assertEquals(Map.of("damage_base", 0.0, "windup_ticks", 45.0, "range", 12.0, "cooldown_ticks", 200.0),
				policy.params().get("hunt_ray"));
		assertEquals(Map.of("damage_base", 36.0), policy.params().get("phase_lunge"));
		assertEquals(ScriptedSkillRules.Policy.EMPTY, policy.selection());
		var elsewhere = rules.skills(rules.entity(mob("minecraft:husk", "minecraft:the_nether", "natural", 0)),
				ScriptedThreatRules.Role.LEADER).get(ScriptedSkillRules.Family.LEADER);
		assertEquals(48.0, elsewhere.params().get("hunt_ray").get("damage_base"));
	}

	@Test
	void 非法技能参数使整份草稿不可提交() {
		for (var params : List.of(Map.of("hunt_ray", Map.of("cooldown_ticks", 12.5)),
				Map.of("hunt_ray", Map.of("windup_ticks", 10)), Map.of("hunt_ray", Map.of("range", 120)),
				Map.of("hunt_ray", Map.of("damage_base", Double.NaN)), Map.of("hunt_ray", Map.of("damage", 40)),
				Map.of("not_a_skill", Map.of("damage_base", 40)))) {
			var draft = new ScriptedThreatRules.Draft();
			draft.category("leader", Map.of("health", Map.of(20, 42)));
			assertThrows(IllegalArgumentException.class,
					() -> draft.category("leader", Map.of("skills", Map.of("leader", Map.of("params", params)))));
			assertThrows(IllegalArgumentException.class, draft::finish);
		}
	}
	@Test
	void 零权重保留已有选择而禁用停止并在撤销后恢复() {
		var data = new CompoundTag();
		var family = ScriptedSkillRules.Family.TL;
		var empty = ScriptedSkillRules.Policy.EMPTY;
		var weighted = new ScriptedSkillRules.Policy(null, null, Map.of("swift", 0.0), Map.of());
		var disabled = new ScriptedSkillRules.Policy(null, List.of("swift"), Map.of("swift", 0.0), Map.of("swift", false));
		assertEquals("swift", ScriptedSkillSelection.resolve(data, family, weighted, "swift", false,
				id -> true, policy -> fail("不应重抽已选技能")).csv());
		assertEquals("", ScriptedSkillSelection.resolve(data, family, disabled, "swift", false,
				id -> true, policy -> fail("固定技能不抽签")).csv());
		assertEquals("swift", ScriptedSkillSelection.resolve(data.copy(), family, empty, "", false,
				id -> true, policy -> fail("读档后仍应恢复原选择")).csv());
	}
	@Test
	void 手动技能在仍有规则时恢复解禁项() {
		var data = new CompoundTag();
		var family = ScriptedSkillRules.Family.TL;
		var disabled = new ScriptedSkillRules.Policy(null, null, Map.of("swift", 0.0), Map.of("swift", false));
		var enabled = new ScriptedSkillRules.Policy(null, null, Map.of("swift", 0.0), Map.of("swift", true));
		assertEquals("regeneration", ScriptedSkillSelection.resolve(data, family, disabled, "swift,regeneration", true,
				id -> true, policy -> fail("手动能力不抽签")).csv());
		assertEquals("swift,regeneration", ScriptedSkillSelection.resolve(data, family, enabled, "regeneration", true,
				id -> true, policy -> fail("手动能力不抽签")).csv());
	}
	@Test
	void 技能规则覆盖单个字段而空池清除继承() {
		var draft = new ScriptedThreatRules.Draft();
		draft.category("normal", Map.of("skills", Map.of("tl", Map.of("pool", List.of("swift"),
				"weights", Map.of("swift", 0, "strength", 1.5), "enabled", Map.of("strength", false)))));
		draft.entity("minecraft:zombie", Map.of("skills", Map.of("tl", Map.of("pool", List.of(),
				"fixed", List.of("swift", "strength"), "weights", Map.of("strength", 3)))));
		var rules = draft.finish();
		var normal = rules.skills(rules.entity(mob("minecraft:zombie", "minecraft:overworld", "natural", 0)),
				ScriptedThreatRules.Role.NORMAL).get(ScriptedSkillRules.Family.TL);
		assertEquals(List.of(), normal.pool());
		assertEquals(List.of("swift", "strength"), normal.fixed());
		assertEquals(0, normal.weight("swift", 1));
		assertEquals(3.0, normal.weights().get("strength"));
		assertFalse(normal.enabled("strength"));
		assertTrue(normal.enabled("swift"));
	}

	@Test
	void 拒绝不存在的技能和多于一个槽位的固定传奇动作() {
		var draft = new ScriptedThreatRules.Draft();
		assertThrows(IllegalArgumentException.class, () -> draft.category("boss", Map.of("skills",
				Map.of("action", Map.of("fixed", List.of("jade_light", "legendary_riposte"))))));
		var other = new ScriptedThreatRules.Draft();
		other.category("normal", Map.of("skills", Map.of("tl", Map.of("pool", List.of("made_up")))));
		assertThrows(IllegalArgumentException.class, other::finish);
		var twoActive = new ScriptedThreatRules.Draft();
		twoActive.category("leader", Map.of("skills", Map.of("leader", Map.of("fixed", List.of("hunt_ray", "gravity_pulse")))));
		assertThrows(IllegalArgumentException.class, twoActive::finish);
	}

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
