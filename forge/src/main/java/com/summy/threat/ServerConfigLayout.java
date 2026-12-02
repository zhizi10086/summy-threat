package com.summy.threat;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** ST 的 TOML 路径迁移和排序。 */
public final class ServerConfigLayout {
	private static final Map<String, String> LEGACY_GROUPS = Map.of(
			"scaling_debug", "threat_level",
			"regional_boss_health", "regional_boss_scaling",
			"boss_health", "boss_scaling");
	private static final String OLD_HOSTILITY = "directional_skill_hostility";
	private static final String HOSTILITY_GROUP = "skill_targeting";

	private ServerConfigLayout() {
	}

	public static String canonicalGroup(String group) {
		return group == null ? null : LEGACY_GROUPS.getOrDefault(group, group);
	}

	public static String canonicalPath(String path) {
		if (OLD_HOSTILITY.equals(path)) {
			return HOSTILITY_GROUP + "." + OLD_HOSTILITY;
		}
		int separator = path.indexOf('.');
		return separator < 0 ? path : canonicalGroup(path.substring(0, separator)) + path.substring(separator);
	}

	static boolean normalize(CommentedConfig data, ForgeConfigSpec spec) {
		boolean incorrect = !spec.isCorrect(data);
		if (incorrect) {
			migrate(data, spec.getSpec());
			spec.correct(data);
		}
		return sort(data, spec.getSpec()) || incorrect;
	}

	private static void migrate(CommentedConfig data, UnmodifiableConfig spec) {
		var root = data.valueMap();
		for (var alias : LEGACY_GROUPS.entrySet()) {
			if (root.get(alias.getKey()) instanceof CommentedConfig oldGroup) {
				String group = alias.getValue();
				var allowed = (UnmodifiableConfig) spec.get(group);
				for (var entry : oldGroup.valueMap().entrySet()) {
					if (allowed.valueMap().containsKey(entry.getKey())) {
						copyIfMissing(data, group, entry.getKey(), entry.getValue());
					}
				}
			}
		}
		if (root.containsKey(OLD_HOSTILITY)) {
			copyIfMissing(data, HOSTILITY_GROUP, OLD_HOSTILITY, root.get(OLD_HOSTILITY));
		}
		// 旧键留给 Forge 校正删除，同时沿用它对无效值和注释的处理。
	}

	private static void copyIfMissing(CommentedConfig root, String group, String key, Object value) {
		var groups = root.valueMap();
		if (!groups.containsKey(group)) {
			groups.put(group, root.createSubConfig());
		}
		if (groups.get(group) instanceof CommentedConfig target) {
			// 即使新值无效也由 Forge 按原规范校正，不能让旧值覆盖已写的新值。
			target.valueMap().putIfAbsent(key, value);
		}
	}

	private static boolean sort(CommentedConfig data, UnmodifiableConfig spec) {
		boolean changed = !sameOrder(data, spec);
		var values = data.valueMap();
		if (changed) {
			var ordered = new LinkedHashMap<String, Object>();
			for (String key : spec.valueMap().keySet()) {
				ordered.put(key, values.get(key));
			}
			// 只调整键的顺序，不替换配置对象或它的注释映射。
			values.clear();
			values.putAll(ordered);
		}
		for (var entry : spec.valueMap().entrySet()) {
			if (entry.getValue() instanceof UnmodifiableConfig childSpec) {
				changed |= sort(data.get(entry.getKey()), childSpec);
			}
		}
		return changed;
	}

	private static boolean sameOrder(CommentedConfig data, UnmodifiableConfig spec) {
		return new ArrayList<>(data.valueMap().keySet()).equals(new ArrayList<>(spec.valueMap().keySet()));
	}
}
