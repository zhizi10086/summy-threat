package com.summy.threat.scaling;

import com.summy.threat.Config;
import com.summy.threat.scaling.ScriptedSkillParameters.Values;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** 注册技能数值；施法快照以脚本覆写服务端配置。 */
public final class SkillConfigValues {
	private final Map<String, Map<String, ForgeConfigSpec.ConfigValue<? extends Number>>> groups = new LinkedHashMap<>();

	public void define(ForgeConfigSpec.Builder builder, String id, String key,
			String comment, int fallback, int min, int max) {
		groups.computeIfAbsent(id, ignored -> new LinkedHashMap<>()).put(key,
				builder.comment(comment).defineInRange(key, fallback, min, max));
	}

	public void define(ForgeConfigSpec.Builder builder, String id, String key,
			String comment, double fallback, double min, double max) {
		groups.computeIfAbsent(id, ignored -> new LinkedHashMap<>()).put(key,
				builder.comment(comment).defineInRange(key, fallback, min, max));
	}

	public double number(String id, String key) {
		return read(groups.get(id).get(key), Config.SPEC.isLoaded());
	}

	public Values parameters(String id, Values overrides) {
		boolean loaded = Config.SPEC.isLoaded();
		var fields = new HashMap<String, Double>();
		groups.get(id).forEach((key, value) -> {
			if (!key.equals("weight")) fields.put(key, read(value, loaded));
		});
		fields.putAll(overrides.fields());
		return new Values(Map.copyOf(fields));
	}

	private static double read(ForgeConfigSpec.ConfigValue<? extends Number> value, boolean loaded) {
		return (loaded ? value.get() : value.getDefault()).doubleValue();
	}
}
