package com.summy.threat.scaling;

import com.summy.threat.ability.AbilityId;
import com.summy.threat.boss.BossCombat;
import com.summy.threat.eximus.EximusArchetype;
import com.summy.threat.leader.LeaderAbilityId;
import com.summy.threat.legendary.LegendaryActionId;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** 脚本只改变候选与选择；各执行器仍负责载体检查与技能状态。 */
public final class ScriptedSkillRules {
	private ScriptedSkillRules() { }

	public enum Family {
		TL(5), ARCHETYPE(1), LEADER(2), BOSS(3), ACTION(1), RESISTANCE(1), BASE_RESISTANCE(0);

		private final int fixedLimit;
		Family(int fixedLimit) { this.fixedLimit = fixedLimit; }

		boolean knows(String id) {
			return switch (this) {
				case TL -> AbilityId.byId(id) != null;
				case ARCHETYPE -> EximusArchetype.byId(id) != null;
				case LEADER -> LeaderAbilityId.byId(id) != null;
				case BOSS -> BossCombat.knownAbility(id);
				case ACTION -> LegendaryActionId.byId(id) != null;
				case RESISTANCE -> BossCombat.validResistance(id);
				case BASE_RESISTANCE -> id.equals("base");
			};
		}
	}

	public record Policy(List<String> pool, List<String> fixed, Map<String, Double> weights,
			Map<String, Boolean> switches, Map<String, Map<String, Double>> params) {
		public static final Policy EMPTY = new Policy(null, null, Map.of(), Map.of());

		public Policy(List<String> pool, List<String> fixed, Map<String, Double> weights, Map<String, Boolean> switches) {
			this(pool, fixed, weights, switches, Map.of());
		}

		public Policy selection() { return params.isEmpty() ? this : new Policy(pool, fixed, weights, switches); }

		public boolean enabled(String id) { return switches.getOrDefault(id, true); }
		public boolean accepts(String id) { return enabled(id) && (pool == null || pool.contains(id)); }
		public double weight(String id, double fallback) { return accepts(id) ? weights.getOrDefault(id, fallback) : 0; }

		String signature() {
			return pool + ":" + fixed + ":" + new TreeMap<>(weights) + ":" + new TreeMap<>(switches);
		}

		Policy overlay(Policy row) {
			var combinedWeights = new HashMap<>(weights);
			combinedWeights.putAll(row.weights);
			var combinedSwitches = new HashMap<>(switches);
			combinedSwitches.putAll(row.switches);
			var combinedParams = new HashMap<>(params);
			row.params.forEach((id, overrides) -> combinedParams.merge(id, overrides, (base, added) -> {
				var merged = new HashMap<>(base);
				merged.putAll(added);
				return Map.copyOf(merged);
			}));
			return new Policy(row.pool != null ? row.pool : pool, row.fixed != null ? row.fixed : fixed,
					Map.copyOf(combinedWeights), Map.copyOf(combinedSwitches), Map.copyOf(combinedParams));
		}

		void validate(Family family) {
			var ids = new LinkedHashSet<>(weights.keySet());
			ids.addAll(switches.keySet());
			if (pool != null) ids.addAll(pool);
			if (fixed != null) ids.addAll(fixed);
			for (String id : ids) if (!family.knows(id)) throw invalid("未知技能：" + family + " / " + id);
			if (family == Family.LEADER && fixed != null
					&& fixed.stream().map(LeaderAbilityId::byId).filter(id -> !id.aura()).count() > 1) {
				throw invalid("区域首领只能固定一项主动能力");
			}
		}
	}

	static Map<Family, Policy> parse(Map<?, ?> values) {
		var rules = new EnumMap<Family, Policy>(Family.class);
		values.forEach((key, value) -> {
			Family family;
			try { family = Family.valueOf(String.valueOf(key).toUpperCase(Locale.ROOT)); }
			catch (IllegalArgumentException ignored) { throw invalid("未知技能组：" + key); }
			if (!(value instanceof Map<?, ?> options)) throw invalid("技能组需要对象：" + key);
			var allowed = family == Family.BASE_RESISTANCE ? Set.of("enabled", "params") : Set.of("pool", "fixed", "weights", "enabled", "params");
			for (Object field : options.keySet()) if (!allowed.contains(field)) throw invalid("未知技能字段：" + key + "." + field);
			var pool = list(options, "pool", 256);
			var fixed = list(options, "fixed", family.fixedLimit);
			var weights = map(options, "weights", raw -> {
				if (!(raw instanceof Number number) || !Double.isFinite(number.doubleValue())
						|| number.doubleValue() < 0 || number.doubleValue() > 1_000_000) throw invalid("权重需为 0～1000000 的有限数值");
				return number.doubleValue();
			});
			var switches = map(options, "enabled", raw -> {
				if (!(raw instanceof Boolean enabled)) throw invalid("技能开关只能为 true 或 false");
				return enabled;
			});
			var policy = new Policy(pool, fixed, weights, switches,
					ScriptedSkillParameters.parse(family, options.containsKey("params") ? options.get("params") : Map.of()));
			if (!Policy.EMPTY.equals(policy)) rules.put(family, policy);
		});
		return Map.copyOf(rules);
	}

	static void merge(Map<Family, Policy> into, Map<Family, Policy> add) {
		add.forEach((family, policy) -> into.merge(family, policy, Policy::overlay));
	}

	private static String id(Object raw) {
		if (!(raw instanceof String id) || !id.matches("(?:[a-z0-9_.-]+:)?[a-z0-9/._-]+")) throw invalid("无效技能 ID：" + raw);
		return id;
	}

	private static List<String> list(Map<?, ?> options, String field, int limit) {
		if (!options.containsKey(field)) return null;
		if (!(options.get(field) instanceof List<?> list) || list.size() > limit) throw invalid(field + " 应为数组，最多 " + limit + " 项");
		var ordered = new LinkedHashSet<String>();
		for (Object item : list) if (!ordered.add(id(item))) throw invalid(field + " 中的技能重复：" + item);
		return List.copyOf(ordered);
	}

	private static <T> Map<String, T> map(Map<?, ?> options, String field, Function<Object, T> value) {
		if (!options.containsKey(field)) return Map.of();
		if (!(options.get(field) instanceof Map<?, ?> input)) throw invalid(field + " 应为以技能 ID 为键的对象");
		var result = new HashMap<String, T>();
		input.forEach((key, raw) -> result.put(id(key), value.apply(raw)));
		return Map.copyOf(result);
	}

	/** 供有脚本覆盖的池使用；原生池继续沿用原有抽签。 */
	public static <T> List<T> draw(List<T> candidates, int count, ToDoubleFunction<T> weight, RandomSource random) {
		var pool = new ArrayList<>(candidates);
		pool.removeIf(value -> weight.applyAsDouble(value) <= 0);
		var result = new ArrayList<T>();
		while (result.size() < count && !pool.isEmpty()) {
			double pick = random.nextDouble() * pool.stream().mapToDouble(weight).sum();
			int index = 0;
			while (index < pool.size() - 1 && (pick -= weight.applyAsDouble(pool.get(index))) >= 0) index++;
			result.add(pool.remove(index));
		}
		return result;
	}

	private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
