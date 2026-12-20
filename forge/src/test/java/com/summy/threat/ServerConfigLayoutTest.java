package com.summy.threat;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.summy.threat.api.ThreatConfigApi;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerConfigLayoutTest {
	@TempDir
	Path directory;

	@Test void 等级组合一次应用且无效重载保留旧值() throws Exception {
		Path path = directory.resolve("bounds.toml");
		Files.writeString(path, "[difficulty]\nmax_tl=20\nglobal_tl=25\n");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			assertEquals(-1, file.<Integer>get("difficulty.global_tl"));
			var key = List.of("difficulty", "max_tl");
			file.applyEdits(java.util.Map.of(key,50,List.of("difficulty","global_tl"),50));
			String valid = Files.readString(path);
			org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
					() -> file.applyEdits(java.util.Map.of(key,20)));
			assertEquals(valid, Files.readString(path));
			Files.writeString(path, "[difficulty]\nmax_tl=20\nglobal_tl=50\n");
			org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, file::reload);
			assertEquals(50, file.<Integer>get(key));
			assertEquals(50, file.<Integer>get("difficulty.global_tl"));
		}
	}

	@Test
	void movesRegenerationAndCorrosionWithoutLosingPreviousOverrides() throws Exception {
		Path path = directory.resolve("skill-groups.toml");
		Files.writeString(path, """
				[damage_reduction]
				corrosion_per_stack_percent = 16.0
				corrosion_max_stacks = 4
				[defense.damage_reduction]
				corrosion_per_stack_percent = 22.0
				corrosion_max_stacks = 5
				corrosion_duration_seconds = 12
				[skills.tl_abilities]
				regeneration_percent_per_second = 2.25
				reduced_regeneration_percent_per_second = 0.75
				reduced_regeneration_entity_ids = ["minecraft:husk"]
				[skills.tl_abilities.corrosion]
				corrosion_duration_seconds = 9
				""");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			String corrosion = "skills.tl_abilities.corrosion.";
			String regen = "skills.tl_abilities.regeneration.";
			assertEquals(22.0D, file.<Double>get(corrosion + "corrosion_per_stack_percent"));
			assertEquals(5, Config.CORROSION_MAX_STACKS.get());
			assertEquals(9, Config.CORROSION_DURATION_SECONDS.get());
			assertEquals(2.25D, file.<Double>get(regen + "regeneration_percent_per_second"));
			assertEquals(0.75D, Config.REDUCED_REGENERATION_PERCENT_PER_SECOND.get());
			assertEquals(List.of("minecraft:husk"), Config.REDUCED_REGENERATION_ENTITY_IDS.get());
			assertEquals(22.0D, ThreatConfigApi.get("defense.damage_reduction.corrosion_per_stack_percent"));
			assertEquals(22.0D, ThreatConfigApi.get("damage_reduction.corrosion_per_stack_percent"));
			assertEquals(2.25D, ThreatConfigApi.get("skills.tl_abilities.regeneration_percent_per_second"));
			assertFalse(file.contains("defense.damage_reduction.corrosion_per_stack_percent"));
			assertFalse(file.contains("skills.tl_abilities.regeneration_percent_per_second"));

		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}

	@Test
	void specUsesApprovedLayoutAndCanonicalPaths() {
		var spec = Config.SPEC.getSpec();
		var groups = List.of("difficulty", "generation", "growth", "defense", "skills",
				"rewards", "equipment", "compatibility", "potions");
		assertEquals(groups, List.copyOf(spec.valueMap().keySet()));
		assertEquals(groups, ThreatConfigApi.groups());
		assertEquals(974, ThreatConfigApi.snapshot().size());
		assertEquals(8, ThreatConfigApi.keys("skills.legendary_actions.magnetic_field").size());
		assertTrue(ThreatConfigApi.keys("skills.legendary_actions.magnetic_field")
				.contains("skills.legendary_actions.magnetic_field.mod_projectiles"));
        assertEquals(7, ThreatConfigApi.keys("skills.legendary_actions.binding_seal").size());
		assertEquals(1.0D, ThreatConfigApi.defaultValue("skills.legendary_actions.magnetic_field.weight"));
		assertEquals(1.0D, ThreatConfigApi.defaultValue("skills.legendary_actions.binding_seal.weight"));
		assertEquals(List.of("difficulty.mode", "difficulty.no_mercy", "difficulty.max_tl", "difficulty.global_tl"), ThreatConfigApi.keys("difficulty"));
		assertEquals(1.0D, ThreatConfigApi.defaultValue("skills.legendary_actions.magnetic_field.weight"));
		assertEquals(1.0D, ThreatConfigApi.defaultValue("skills.legendary_actions.binding_seal.weight"));
		assertTrue(ThreatConfigApi.keys("generation.player_challenge_factor")
				.contains("generation.player_challenge_factor.boss.mod_boss_ids"));
		assertTrue(ThreatConfigApi.keys("skills.boss_abilities.general")
				.contains("skills.boss_abilities.general.enable"));
		assertEquals(21, ThreatConfigApi.keys("defense.magic_resistance.normal").size());
		assertFalse(spec.contains("skill_targeting"));
	}

	@Test
	void fillsNewGameplayOptionsWithoutResettingAnExistingSave() throws Exception {
		Path path = directory.resolve("before-potion-settings.toml");
		Files.writeString(path, "[difficulty]\nglobal_tl = 13\n[defense.eximus_shield]\neximus_shield_tl20_ratio = 0.65\n");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			assertEquals(13, file.<Integer>get("difficulty.global_tl"));
			assertEquals(0.65D, file.<Double>get("defense.eximus_shield.eximus_shield_tl20_ratio"));
			assertEquals(10, file.<Integer>get("defense.eximus_shield.break_guard_ticks"));
			assertEquals(15, file.<Integer>get("potions.combat.magic_points_per_level"));
			assertEquals(20, file.<Integer>get("potions.combat.healing_percent_per_level"));
			assertEquals(15, file.<Integer>get("potions.combat.shield_damage_percent_per_level"));
			assertEquals(2, file.<Integer>get("potions.quiet_domain.section_radius"));
			assertEquals(8, file.<Integer>get("potions.quiet_domain.dust_samples_per_player"));
			assertEquals(10, file.<Integer>get("potions.quiet_domain.dust_interval_ticks"));
			assertEquals(12.0D, file.<Double>get("potions.quiet_domain.dust_span_blocks"));
		}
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
				[growth.boss]
				warden = 74.0
				[regional_boss_health]
				pcf_scale_divisor = 39.0
				[scaling_debug]
				global_tl = 6
				[eximus]
				natural_spawn_chance = 0.13
				eximus_shield_tl20_ratio = 0.7
				armor_bonus = 5.0
				[player_challenge_factor]
				mod_boss_ids = ["test:boss"]
				[magic_resistance]
				normal_tl9 = 14.0
				""");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(6, Config.SCALING_GLOBAL_TL.get());
			assertFalse(Config.DIRECTIONAL_SKILL_HOSTILITY.get());
			assertEquals(39.0, Config.LEADER_PCF_SCALE_DIVISOR.get());
			assertEquals(74.0, Config.BOSS_WARDEN_MULTIPLIER.get());
			assertEquals(9.0, ThreatConfigApi.get("boss_health.default_mod_boss_attack"));
			assertEquals(ThreatConfigApi.get("boss_scaling.warden"), ThreatConfigApi.get("boss_health.warden"));
			assertTrue(ThreatConfigApi.keys("boss_health").contains("boss_health.default_mod_boss_attack"));
			assertEquals(6, ThreatConfigApi.keys("eximus").size());
			assertEquals(0.13, ThreatConfigApi.get("generation.advanced_spawns.eximus_chance"));
			assertEquals(0.7, ThreatConfigApi.get("defense.eximus_shield.eximus_shield_tl20_ratio"));
			assertEquals(5.0, ThreatConfigApi.get("growth.eximus.attributes.armor_bonus"));
			assertEquals(List.of("test:boss"), ThreatConfigApi.get("generation.player_challenge_factor.boss.mod_boss_ids"));
			assertEquals(14.0, ThreatConfigApi.get("defense.magic_resistance.normal.tl9"));
			assertFalse(file.contains("boss_health"));
			assertFalse(file.contains("eximus"));
			assertTrue(Config.SPEC.isCorrect(file));
			var ordered = Files.readString(path);
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(ordered, Files.readString(path));
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}

	@Test
	void removesRetiredSettingsButKeepsActiveNeighboursAndScriptReads() throws Exception {
		Path path = directory.resolve("retired.toml");
		Files.writeString(path, """
				[eximus]
				xp_multiplier = 3.5
				[growth.boss]
				default_effective_dps = 800.0
				default_target_ttk = 70.0
				default_mod_boss_attack = 2.5
				auto_calculate_mod_boss = false
				[generation.multiplayer]
				normal_pcf_mode = "custom"
				boss_anchor = "lowest"
				weighted_min_weight = 0.65
				""");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			for (String key : List.of("growth.eximus.attributes.xp_multiplier",
					"growth.boss.default_effective_dps", "growth.boss.default_target_ttk",
					"generation.multiplayer.normal_pcf_mode", "generation.multiplayer.boss_anchor")) {
				assertFalse(file.contains(key), key);
				assertFalse(ThreatConfigApi.snapshot().containsKey(key), key);
			}
			assertEquals(2.5, ThreatConfigApi.get("growth.boss.default_mod_boss_attack"));
			assertEquals(false, ThreatConfigApi.get("growth.boss.auto_calculate_mod_boss"));
			assertEquals(0.65, ThreatConfigApi.get("generation.multiplayer.weighted_min_weight"));
			assertEquals("weighted", ThreatConfigApi.get("multiplayer.normal_pcf_mode"));
			assertEquals("highest", ThreatConfigApi.get("generation.multiplayer.boss_anchor"));
			assertEquals("string", ThreatConfigApi.type("multiplayer.boss_anchor"));
			assertEquals("highest", ThreatConfigApi.defaultValue("multiplayer.boss_anchor"));
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}

	@Test
	void shortensGeneratedCurvePointsInExistingFileWithoutRoundingOverrides() throws Exception {
		Path path = directory.resolve("precision.toml");
		Files.writeString(path, """
				[normal_health_multiplier_per_tl]
				tl1 = 1.4007242442483374
				[growth.normal.health]
				tl2 = 1.87625
				[growth.normal.attack]
				tl5 = 1.4600000000000002
				[generation.chunk_difficulty_factor]
				decay_rate = 0.0002
				""");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(1.4, Config.NORMAL_HEALTH_MULTIPLIER_PER_TL[1].get());
			assertEquals(1.87625, Config.NORMAL_HEALTH_MULTIPLIER_PER_TL[2].get());
			assertEquals(1.46, Config.NORMAL_ATTACK_MULTIPLIER_PER_TL[5].get());
			assertEquals(0.0002, Config.CDF_DECAY_RATE.get());
			var edited = CommentedConfig.copy(file);
			edited.set("growth.normal.attack.tl5", 1.46125);
			file.putAll(edited);
			try (var reopened = new ServerConfigFile.OrderedFile(path)) {
				reopened.load();
				assertEquals(1.46125, reopened.<Double>get("growth.normal.attack.tl5"));
			}
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}

	@Test
	void preservesLatestLegacyValueAndCorrectsInvalidCanonicalValue() throws Exception {
		Path path = directory.resolve("conflicts.toml");
		String original = """
				[scaling_debug]
				global_tl = 4
				[threat_level]
				global_tl = 17
				[boss_scaling]
				warden = 74.0
				[growth.boss]
				warden = -99.0
				[player_challenge_factor]
				mod_boss_ids = []
				""";
		Files.writeString(path, original);
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(17, ThreatConfigApi.get("scaling_debug.global_tl"));
			assertEquals(17, ThreatConfigApi.get("difficulty.global_tl"));
			assertEquals(1.0, ThreatConfigApi.get("boss_scaling.warden"));
			assertEquals(List.of(), ThreatConfigApi.get("generation.player_challenge_factor.boss.mod_boss_ids"));
			assertEquals(original, Files.readString(path.resolveSibling("conflicts.toml.before-configured-layout.bak")));
			org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
					() -> ThreatConfigApi.set("generation.multiplayer.boss_anchor", "lowest"));
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}

	@Test
	void bulkUpdatesPersistLikeIndividualEdits() throws Exception {
		Path path = directory.resolve("configured.toml");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			var edited = CommentedConfig.copy(file);
			edited.set("difficulty.global_tl", 9);
			edited.set("skills.skill_targeting.directional_skill_hostility", false);
			edited.set("generation.player_challenge_factor.boss.mod_boss_ids", List.of("minecraft:wither"));
			file.putAll(edited);
			try (var reopened = new ServerConfigFile.OrderedFile(path)) {
				reopened.load();
				assertEquals(9, reopened.<Integer>get("difficulty.global_tl"));
				assertEquals(false, reopened.get("skills.skill_targeting.directional_skill_hostility"));
				assertEquals(List.of("minecraft:wither"),
						reopened.get("generation.player_challenge_factor.boss.mod_boss_ids"));
				assertTrue(Config.SPEC.isCorrect(reopened));
			}
		}
	}

	@Test
	void translatesEveryFolderAndValueAndRoundTripsPreviousPaths() throws Exception {
		var aliases = new HashSet<String>();
		for (String path : ThreatConfigApi.snapshot().keySet()) {
			String old = ServerConfigLayout.legacyPath(path);
			assertTrue(aliases.add(old), old);
			// 重排后新增的键自始使用现路径。
			assertEquals(path.equals("difficulty.max_tl") || path.equals("difficulty.no_mercy")
					|| path.startsWith("potions.") || path.startsWith("skills.archetypes.")
					|| path.startsWith("skills.leader_abilities.") || path.startsWith("skills.legendary_actions.")
					|| path.equals("defense.eximus_shield.break_guard_ticks")
					|| path.equals("defense.eximus_shield.eximus_shield_tl20_ratio_se"), old.equals(path), path);
			assertEquals(path, ServerConfigLayout.canonicalPath(old), old);
		}
		for (String locale : List.of("zh_cn", "en_us")) {
			try (var source = new InputStreamReader(getClass().getResourceAsStream(
					"/assets/summy_threat/lang/" + locale + ".json"), StandardCharsets.UTF_8)) {
				var labels = JsonParser.parseReader(source).getAsJsonObject();
				var used = new HashSet<String>();
				checkLabels(Config.SPEC.getSpec(), List.of(), labels, used);
				assertEquals(labels.keySet().stream().filter(k -> k.startsWith("summy_threat.configuration.") && !k.endsWith(".description")).count(),
						used.size(), locale);
			}
		}
	}

	private void checkLabels(UnmodifiableConfig node, List<String> parent, JsonObject labels,
			HashSet<String> used) {
		node.valueMap().forEach((name, entry) -> {
			List<String> path = new java.util.ArrayList<>(parent);
			path.add(name);
			String expected = "summy_threat.configuration." + String.join(".", path);
			String key;
			if (entry instanceof UnmodifiableConfig child) {
				key = Config.SPEC.getLevelTranslationKey(path);
				checkLabels(child, path, labels, used);
			} else {
				key = ((ForgeConfigSpec.ValueSpec) entry).getTranslationKey();
			}
			assertEquals(expected, key);
			assertTrue(labels.has(key) && !labels.get(key).getAsString().isBlank(), key);
			assertTrue(used.add(key), key);
		});
	}
}
