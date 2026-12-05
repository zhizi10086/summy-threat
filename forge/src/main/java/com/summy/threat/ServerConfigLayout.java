package com.summy.threat;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.summy.threat.equipment.StarPrismAffixes;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** ST 的 TOML 路径迁移和排序；脚本旧路径共用同一张映射表。 */
public final class ServerConfigLayout {
	private static final Map<String, String> OLDEST_GROUPS = Map.of(
			"scaling_debug", "threat_level",
			"regional_boss_health", "regional_boss_scaling",
			"boss_health", "boss_scaling");
	private static final String OLD_HOSTILITY = "directional_skill_hostility";
	private static final List<Route> ROUTES = routes();
	private static final List<Route> SKILL_MOVES = List.of(
			new Route("defense.damage_reduction.corrosion_", "skills.tl_abilities.corrosion.corrosion_", true),
			new Route("skills.tl_abilities.regeneration_percent_per_second",
					"skills.tl_abilities.regeneration.regeneration_percent_per_second", false),
			new Route("skills.tl_abilities.reduced_regeneration_", "skills.tl_abilities.regeneration.reduced_regeneration_", true));

	private record Route(String oldPrefix, String newPrefix, boolean prefix) {
		String forward(String path) {
			return (prefix ? path.startsWith(oldPrefix) : path.equals(oldPrefix)) ? newPrefix + path.substring(oldPrefix.length()) : null;
		}

		String reverse(String path) {
			return (prefix ? path.startsWith(newPrefix) : path.equals(newPrefix)) ? oldPrefix + path.substring(newPrefix.length()) : null;
		}
	}

	private ServerConfigLayout() {
	}

	private static List<Route> routes() {
		var routes = new ArrayList<Route>();
		route(routes, "environment_tier.mode", "difficulty.mode");
		route(routes, "environment_tier.", "growth.environment_scaling.");
		route(routes, "threat_level.global_tl", "difficulty.global_tl");
		for (String key : List.of("armor_", "attack_", "enchant_")) {
			pcf(routes, key, "equipment");
		}
		for (String key : List.of("boss_cap", "boss_score_", "mod_boss_ids")) {
			pcf(routes, key, "boss");
		}
		for (String key : List.of("nether_", "end_", "biome_")) {
			pcf(routes, key, "exploration");
		}
		for (String key : List.of("diamond_", "debris_", "mod_material_")) {
			pcf(routes, key, "resources");
		}
		route(routes, "player_challenge_factor.", "generation.player_challenge_factor.general.");
		for (String group : List.of("chunk_difficulty_factor", "multiplayer", "region_multiplier")) {
			route(routes, group + ".", "generation." + group + ".");
		}
		route(routes, "eximus.natural_spawn_chance", "generation.advanced_spawns.eximus_chance");
		for (String key : List.of("natural_chance", "monument_extra_chance", "bastion_extra_chance")) {
			route(routes, "leader_spawn." + key, "generation.advanced_spawns." + key);
		}
		route(routes, "eximus.eximus_shield_tl20_ratio", "defense.eximus_shield.eximus_shield_tl20_ratio");
		route(routes, "eximus.", "growth.eximus.attributes.");
		route(routes, "normal_health_multiplier_per_tl.", "growth.normal.health.");
		route(routes, "normal_attack_multiplier_per_tl.", "growth.normal.attack.");
		route(routes, "monster_armor_per_tl.", "growth.shared.armor.");
		route(routes, "monster_toughness_per_tl.", "growth.shared.toughness.");
		route(routes, "eximus_health_multiplier_per_tl.", "growth.eximus.health.");
		route(routes, "regional_boss_scaling.", "growth.regional_leader.");
		route(routes, "boss_scaling.", "growth.boss.");
		route(routes, "health_multiplier_per_tl.", "growth.shared.health.");
		route(routes, "attack_multiplier_per_tl.", "growth.shared.attack.");
		route(routes, "attribute_caps.", "growth.attribute_caps.");
		for (String group : List.of("damage_reduction", "player_armor")) {
			route(routes, group + ".", "defense." + group + ".");
		}
		for (String group : List.of("normal", "eximus", "leader_boss")) {
			routes.add(new Route("magic_resistance." + group + "_tl", "defense.magic_resistance." + group + ".tl", true));
		}
		route(routes, "magic_resistance.", "defense.magic_resistance.general.");
		for (String key : List.of("enable", "exclusive_weight_multiplier")) {
			route(routes, "boss_abilities." + key, "skills.boss_abilities.general." + key);
		}
		for (String key : List.of("enable", "exclusive_weight_multiplier", "combined_reduction_cap_percent")) {
			route(routes, "boss_legendary_resistance." + key, "skills.boss_legendary_resistance.general." + key);
		}
		for (String group : List.of("skill_targeting", "tl_abilities", "boss_abilities",
				"legendary_resistance", "boss_legendary_resistance")) {
			route(routes, group + ".", "skills." + group + ".");
		}
		route(routes, "threat_rewards.merge_battle_orbs", "rewards.threat_rewards.experience_settings.merge_battle_orbs");
		for (String group : List.of("threat_rewards", "equipment_drops")) {
			route(routes, group + ".", "rewards." + group + ".");
		}
		for (var affix : StarPrismAffixes.all()) {
			route(routes, "star_prism.weights." + affix.id(),
					"equipment.star_prism.weights." + affix.category().id() + "." + affix.id());
		}
		for (String group : List.of("eximus_equipment", "star_prism")) {
			route(routes, group + ".", "equipment." + group + ".");
		}
		for (String group : List.of("cataclysm_boss_intake", "combat_log")) {
			route(routes, group + ".", "compatibility." + group + ".");
		}
		return List.copyOf(routes);
	}

	private static void pcf(List<Route> routes, String keyPrefix, String group) {
		routes.add(new Route("player_challenge_factor." + keyPrefix,
				"generation.player_challenge_factor." + group + "." + keyPrefix, keyPrefix.endsWith("_")));
	}

	private static void route(List<Route> routes, String oldPrefix, String newPrefix) {
		routes.add(new Route(oldPrefix, newPrefix, oldPrefix.endsWith(".")));
	}

	private static String previousPath(String path) {
		if (OLD_HOSTILITY.equals(path)) {
			return "skill_targeting." + OLD_HOSTILITY;
		}
		int dot = path.indexOf('.');
		String alias = dot < 0 ? null : OLDEST_GROUPS.get(path.substring(0, dot));
		return alias == null ? path : alias + path.substring(dot);
	}

	public static String canonicalPath(String path) {
		String previous = previousPath(path);
		return mapForward(mapForward(previous, ROUTES), SKILL_MOVES);
	}

	/** 现行键优先，迁移前的键优先于更老的别名。 */
	public static int pathPriority(String path) {
		String previous = previousPath(path);
		if (!path.equals(previous)) return 0;
		if (!path.equals(mapForward(path, ROUTES))) return 1;
		return path.equals(mapForward(path, SKILL_MOVES)) ? 3 : 2;
	}

	public static String legacyPath(String canonical) {
		String previous = canonical;
		for (var route : SKILL_MOVES) {
			String old = route.reverse(canonical);
			if (old != null) {
				previous = old;
				break;
			}
		}
		for (var route : ROUTES) {
			String old = route.reverse(previous);
			if (old != null && canonicalPath(old).equals(canonical)) return old;
		}
		return previous;
	}

	private static String mapForward(String path, List<Route> routes) {
		for (var route : routes) {
			String mapped = route.forward(path);
			if (mapped != null) return mapped;
		}
		return path;
	}

	public static String legacyGroupPrefix(String group) {
		return OLDEST_GROUPS.getOrDefault(group, group);
	}

	static boolean normalize(CommentedConfig data, ForgeConfigSpec spec) {
		boolean incorrect = !spec.isCorrect(data);
		if (incorrect) {
			migrate(data, spec.getSpec());
			spec.correct(data);
		}
		boolean updatedDefaults = shortenLegacyCurveDefaults(data, spec);
		return sort(data, spec.getSpec()) || incorrect || updatedDefaults;
	}

	private static boolean shortenLegacyCurveDefaults(CommentedConfig data, ForgeConfigSpec spec) {
		boolean changed = false;
		for (var entry : Config.preciseCurveDefaults().entrySet()) {
			List<String> path = entry.getKey();
			if (entry.getValue().equals(data.getRaw(path))) {
				ForgeConfigSpec.ValueSpec point = spec.getSpec().get(path);
				data.set(path, point.getDefault());
				changed = true;
			}
		}
		return changed;
	}

	private static void migrate(CommentedConfig data, UnmodifiableConfig spec) {
		var candidates = new LinkedHashMap<String, Candidate>();
		collect(data, spec, "", candidates);
		candidates.forEach((path, candidate) -> copyIfMissing(data, List.of(path.split("\\.")), candidate.value));
		// 旧键留给 Forge 删除；无效的新值也留给 Forge 按现行约束校正。
	}

	private static void collect(UnmodifiableConfig data, UnmodifiableConfig spec, String prefix,
			Map<String, Candidate> candidates) {
		data.valueMap().forEach((key, value) -> {
			String path = prefix + key;
			if (value instanceof UnmodifiableConfig child) {
				collect(child, spec, path + ".", candidates);
			} else {
				String canonical = canonicalPath(path);
				if (!canonical.equals(path) && spec.get(canonical) instanceof ForgeConfigSpec.ValueSpec) {
					int priority = pathPriority(path);
					var prior = candidates.get(canonical);
					if (prior == null || priority > prior.priority) {
						candidates.put(canonical, new Candidate(priority, value));
					}
				}
			}
		});
	}

	private record Candidate(int priority, Object value) {}

	private static void copyIfMissing(CommentedConfig root, List<String> path, Object value) {
		for (int i = 0; i < path.size() - 1; i++) {
			String key = path.get(i);
			var parent = root;
			Object child = parent.valueMap().computeIfAbsent(key, ignored -> parent.createSubConfig());
			if (!(child instanceof CommentedConfig nested)) {
				return;
			}
			root = nested;
		}
		root.valueMap().putIfAbsent(path.get(path.size() - 1), value);
	}

	private static boolean sort(CommentedConfig data, UnmodifiableConfig spec) {
		var values = data.valueMap();
		boolean changed = !new ArrayList<>(values.keySet()).equals(new ArrayList<>(spec.valueMap().keySet()));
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
}
