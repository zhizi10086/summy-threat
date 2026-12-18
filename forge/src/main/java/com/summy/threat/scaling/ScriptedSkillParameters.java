package com.summy.threat.scaling;

import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** 只列出执行器实际读取的数值；原生默认值仍由执行器或 TOML 提供。 */
public final class ScriptedSkillParameters {
	public static final String DAMAGE = "damage_base";
	public static final String WINDUP = "windup_ticks";
	public static final String COOLDOWN = "cooldown_ticks";
	public static final String DURATION = "duration_ticks";
	public static final String RADIUS = "radius";
	public static final String RANGE = "range";
	public static final String DAMAGE_RATIO = "damage_ratio";
	public static final String HEAL_PERCENT = "heal_percent";
	public static final String WAVE_INTERVAL = "wave_interval_ticks";
	private static final Set<String> BOSS_DAMAGE = Set.of("verdict_ray", "collapse_mark", "sundering_ring", "gravity_tether",
			"chain_punishment", "wing_gale", "sculk_sonic", "skull_barrage");
	private static final Set<String> BOSS_GUARDS = Set.of("reactive_carapace", "dominion_roar", "prismatic_scale",
			"withering_shroud", "sculk_carapace");
	private static final Set<String> LEADER_ACTIVE = Set.of("tectonic_rupture", "armor_breaker", "hunt_ray", "gravity_pulse",
			"phase_lunge", "iron_guard", "collapse_field");
	private static final Set<String> EXIMUS_DAMAGE = Set.of("flame", "poison", "storm", "shock", "vampire", "magnet");

	private ScriptedSkillParameters() { }

	public record Values(Map<String, Double> fields) {
		public static final Values EMPTY = new Values(Map.of());
		public double get(String key, double fallback) { return fields.getOrDefault(key, fallback); }
		public int ticks(String key, int fallback) { return (int) get(key, fallback); }
	}

	public static Values forOwner(LivingEntity owner, ScriptedSkillRules.Family family, String id) {
		var fields = ScriptedSkillSelection.fullPolicy(owner, family).params().get(id);
		return fields == null ? Values.EMPTY : new Values(fields);
	}

	static Map<String, Map<String, Double>> parse(ScriptedSkillRules.Family family, Object raw) {
		if (!(raw instanceof Map<?, ?> input)) throw new IllegalArgumentException("params 应为以技能 ID 为键的对象");
		var result = new HashMap<String, Map<String, Double>>();
		input.forEach((key, row) -> {
			if (!(key instanceof String id) || !(row instanceof Map<?, ?> values) || !family.knows(id)) {
				throw new IllegalArgumentException("无效的技能参数组：" + family + " / " + key);
			}
			var fields = new HashMap<String, Double>();
			values.forEach((field, value) -> {
				if (!(field instanceof String name) || !supports(family, id, name)) {
					throw new IllegalArgumentException("不支持的技能参数：" + id + "." + field);
				}
				fields.put(name, validate(family, id, name, value));
			});
			if (!fields.isEmpty()) result.put(id, Map.copyOf(fields));
		});
		return Map.copyOf(result);
	}

	private static boolean supports(ScriptedSkillRules.Family family, String id, String key) {
		return switch (family) {
			case TL -> switch (id) {
				case "ember", "death_burst" -> key.equals(DAMAGE_RATIO);
				case "thorns" -> key.equals(DAMAGE_RATIO) || key.equals(COOLDOWN);
				case "regeneration" -> key.equals(HEAL_PERCENT);
				case "necro_reinforcement" -> key.equals("trigger_chance");
				default -> false;
			};
			case ARCHETYPE -> key.equals(DAMAGE) && EXIMUS_DAMAGE.contains(id)
					|| key.equals(COOLDOWN) && EXIMUS_DAMAGE.contains(id) && !id.equals("poison")
					|| key.equals(RADIUS) && Set.of("flame", "storm", "poison", "vampire", "magnet").contains(id)
					|| id.equals("storm") && key.equals(WAVE_INTERVAL);
			case LEADER -> LEADER_ACTIVE.contains(id) && (key.equals(DAMAGE) || key.equals(COOLDOWN)
					|| id.equals("hunt_ray") && (key.equals(WINDUP) || key.equals(RANGE)));
			case BOSS -> (BOSS_DAMAGE.contains(id) || BOSS_GUARDS.contains(id)) && (key.equals(WINDUP) || key.equals(COOLDOWN))
					|| BOSS_DAMAGE.contains(id) && key.equals(DAMAGE)
					|| BOSS_GUARDS.contains(id) && key.equals(DURATION);
			case ACTION -> (id.equals("magnetic_field") || id.equals("binding_seal"))
                    ? key.equals(COOLDOWN) || key.equals(RANGE) || key.equals(RADIUS) || key.equals(DURATION)
                    || id.equals("magnetic_field") && key.equals(WINDUP)
                    : key.equals(COOLDOWN) || key.equals(DAMAGE)
					&& !id.equals("reverse_gravity") && !id.equals("frightful_presence")
					|| id.equals("jade_light") && (key.equals(WINDUP) || key.equals(DURATION) || key.equals(RADIUS));
			case RESISTANCE -> key.equals(DURATION) && (id.equals("dragonheart_ignition") || id.equals("deepdark_resonance"))
					|| key.equals(COOLDOWN) && id.equals("deepdark_resonance");
			case BASE_RESISTANCE -> key.equals("knockback_resistance");
		};
	}

	private static double validate(ScriptedSkillRules.Family family, String id, String key, Object raw) {
		boolean ticks = key.endsWith("_ticks");
		int minimum = key.equals(WAVE_INTERVAL) ? 10 : key.equals(WINDUP) ? 20
				: family == ScriptedSkillRules.Family.ACTION && key.equals(DURATION) ? 1 : 0;
		double min = key.equals(RADIUS) || key.equals(RANGE) ? 0.25 : minimum;
		double max = switch (key) {
			case DAMAGE -> 10000;
			case WINDUP -> 200;
			case WAVE_INTERVAL -> 200;
			case DURATION -> family == ScriptedSkillRules.Family.ACTION ? 900 : 12000;
			case COOLDOWN -> 12000;
			case RADIUS -> family == ScriptedSkillRules.Family.ACTION ? (id.equals("magnetic_field") ? 16 : 4) : 32;
			case RANGE -> 48;
			case DAMAGE_RATIO -> 10;
			case HEAL_PERCENT -> 100;
			default -> 1;
		};
		if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
				|| number.doubleValue() < min || number.doubleValue() > max
				|| ticks && number.doubleValue() != Math.rint(number.doubleValue())) {
			throw new IllegalArgumentException(id + "." + key + " 需为 " + min + "～" + max + (ticks ? " 的整数" : " 的有限数值"));
		}
		return number.doubleValue();
	}
}
