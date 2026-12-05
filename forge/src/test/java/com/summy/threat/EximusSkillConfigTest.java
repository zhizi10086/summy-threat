package com.summy.threat;

import com.summy.threat.api.ThreatConfigApi;
import com.summy.threat.eximus.EximusArchetype;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EximusSkillConfigTest {
	@TempDir
	Path directory;

	@Test
	void keepsExistingSkillDefaultsWhileLoadingStormAndFrostOverrides() throws Exception {
		Path path = directory.resolve("summy-threat-server.toml");
		Files.writeString(path, """
				[skills.archetypes.storm]
				weight = 0
				track_ticks = 30
				wave_interval_ticks = 40
				[skills.archetypes.frost]
				shield_ratio = 0.4
				""");
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(0, ThreatConfigApi.get("skills.archetypes.storm.weight"));
			assertEquals(30, ThreatConfigApi.get("skills.archetypes.storm.track_ticks"));
			assertEquals(40, ThreatConfigApi.get("skills.archetypes.storm.wave_interval_ticks"));
			assertEquals(0.4D, ThreatConfigApi.get("skills.archetypes.frost.shield_ratio"));
			assertEquals(20, ThreatConfigApi.defaultValue("skills.archetypes.storm.wave_interval_ticks"));
			assertEquals(70.0D, ThreatConfigApi.get("skills.archetypes.flame.damage_base"));
			assertEquals(0.9D, ThreatConfigApi.get("skills.archetypes.guardian.transfer_ratio"));
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}

	@Test
	void naturalRollSkipsZeroWeightsAndAllowsAnEmptyPool() throws Exception {
		Path path = directory.resolve("archetype-pool.toml");
		var toml = new StringBuilder();
		for (var archetype : EximusArchetype.values()) {
			toml.append("[skills.archetypes.").append(archetype.id()).append("]").append(System.lineSeparator())
					.append("weight = ").append(archetype == EximusArchetype.POISON ? 1 : 0).append(System.lineSeparator());
		}
		Files.writeString(path, toml.toString());
		try (var file = new ServerConfigFile.OrderedFile(path)) {
			file.load();
			Config.SPEC.acceptConfig(file);
			assertEquals(EximusArchetype.POISON, EximusArchetype.random(RandomSource.create(129L)));
			Files.writeString(path, toml.toString().replace("weight = 1", "weight = 0"));
			file.load();
			Config.SPEC.acceptConfig(file);
			assertNull(EximusArchetype.random(RandomSource.create(129L)));
		} finally {
			Config.SPEC.acceptConfig(null);
		}
	}
}
