package com.summy.threat.combat;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CataclysmLeaderRulesTest {
	@Test
	void onlyTheNineSelectedMinibossesUseTheirOwnAttackAnchors() {
		Map<String, Double> anchors = Map.of("ender_golem", 11.50, "ignited_revenant", 14.00,
				"amethyst_crab", 7.20, "the_prowler", 3.20, "coralssus", 10.50, "kobolediator", 7.80,
				"wadjet", 8.80, "aptrgangr", 4.00, "clawdian", 5.80);
		anchors.forEach((id, anchor) -> {
			assertTrue(CataclysmLeaderRules.isLeader("cataclysm:" + id));
			assertEquals(anchor, CataclysmLeaderRules.attributeAnchor("cataclysm:" + id));
		});
		for (String id : new String[]{"cataclysm:coral_golem", "cataclysm:hippocamtus",
				"cataclysm:ender_guardian", "minecraft:elder_guardian", "other:ender_golem"}) {
			assertFalse(CataclysmLeaderRules.isLeader(id), id);
		}
	}

	@Test
	void fixedDamageOnlyMatchesTheActualNativeSourceAndCaster() {
		var projectile = "minecraft:mob_projectile";
		var missile = "cataclysm:wither_homing_missile";
		var prowler = "cataclysm:the_prowler";
		assertEquals(3.0, CataclysmLeaderRules.hitAnchor(prowler, missile, projectile));
		assertEquals(1.35, CataclysmLeaderRules.hitAnchor(prowler, missile, "minecraft:explosion"));
		assertEquals(1.35, CataclysmLeaderRules.hitAnchor(prowler, missile, "minecraft:player_explosion"));
		assertEquals(1.8, CataclysmLeaderRules.hitAnchor(prowler, "cataclysm:death_laser_beam", "cataclysm:deathlaser"));
		assertEquals(1.0, CataclysmLeaderRules.hitAnchor(prowler, prowler, "cataclysm:shredder"));
		assertEquals(1.0, CataclysmLeaderRules.hitAnchor("cataclysm:clawdian", "cataclysm:clawdian", "minecraft:mob_attack"));
		assertEquals(1.0, CataclysmLeaderRules.hitAnchor("minecraft:player", missile, projectile));
		assertEquals(1.0, CataclysmLeaderRules.hitAnchor("cataclysm:the_harbinger", missile, projectile));
		assertEquals(1.0, CataclysmLeaderRules.hitAnchor("", missile, "minecraft:magic"));
		assertEquals(1.0, CataclysmLeaderRules.hitAnchor("cataclysm:ender_golem", "", "minecraft:indirect_magic"));
	}

	@Test
	void onlyTheIncreaseIsCompressedAndItUsesTheConfiguredTable() {
		assertEquals(1.0, CataclysmLeaderRules.multiplier(11.5, CataclysmLeaderRules.progress(1.0, 16.44, 1.0)));
		assertEquals(11.5, CataclysmLeaderRules.multiplier(11.5, CataclysmLeaderRules.progress(16.44, 16.44, 1.0)));
		assertEquals(1.735, CataclysmLeaderRules.multiplier(3.1, CataclysmLeaderRules.progress(20.0, 20.0, 0.35)), 1e-9);
		assertEquals(0.375, CataclysmLeaderRules.progress(6.79, 16.44, 1.0), 1e-4);
		assertEquals(0.0, CataclysmLeaderRules.progress(2.7, 1.0, 1.0));
	}
}
