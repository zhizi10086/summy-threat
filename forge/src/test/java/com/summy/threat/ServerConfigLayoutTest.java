package com.summy.threat;

import com.summy.threat.api.ThreatConfigApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerConfigLayoutTest {
	@TempDir
	Path directory;

	@Test
	void specUsesApprovedLayoutAndCanonicalPaths() {
		var spec = Config.SPEC.getSpec();
		assertEquals(List.of("environment_tier", "threat_level", "player_challenge_factor",
				"chunk_difficulty_factor", "multiplayer", "region_multiplier", "leader_spawn",
				"normal_health_multiplier_per_tl", "normal_attack_multiplier_per_tl",
				"monster_armor_per_tl", "monster_toughness_per_tl", "eximus_health_multiplier_per_tl",
				"eximus", "regional_boss_scaling", "boss_scaling", "health_multiplier_per_tl",
				"attack_multiplier_per_tl", "attribute_caps", "damage_reduction", "magic_resistance",
				"player_armor", "skill_targeting", "tl_abilities", "boss_abilities", "legendary_resistance",
				"boss_legendary_resistance", "threat_rewards", "equipment_drops", "eximus_equipment",
				"star_prism", "cataclysm_boss_intake", "combat_log"), List.copyOf(spec.valueMap().keySet()));
		assertTrue(spec.contains("skill_targeting.directional_skill_hostility"));
		assertFalse(spec.contains("directional_skill_hostility"));
	}

	@Test
	void loadsOldFileBeforeForgeCanRemoveCustomValues() throws Exception {
		Path path = directory.resolve("server.toml");
		Files.writeString(path, """
				directional_skill_hostility = false
				[boss_health]
				default_mod_boss_attack = 9.0
				warden = 60.0
				[boss_scaling]
				warden = 42.0
				[regional_boss_health]
				pcf_scale_divisor = 39.0
				[scaling_debug]
				global_tl = 6
				""");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(6, Config.SCALING_GLOBAL_TL.get());
			assertFalse(Config.DIRECTIONAL_SKILL_HOSTILITY.get());
			assertEquals(39.0, Config.LEADER_PCF_SCALE_DIVISOR.get());
			assertEquals(42.0, Config.BOSS_WARDEN_MULTIPLIER.get());
			assertEquals(9.0, ThreatConfigApi.get("boss_health.default_mod_boss_attack"));
			assertEquals(ThreatConfigApi.get("boss_scaling.warden"), ThreatConfigApi.get("boss_health.warden"));
			assertTrue(ThreatConfigApi.keys("boss_health").contains("boss_health.default_mod_boss_attack"));
			assertFalse(file.contains("boss_health"));
			assertTrue(Config.SPEC.isCorrect(file));
			var ordered = Files.readString(path);
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(ordered, Files.readString(path));
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}
}
