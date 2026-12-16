package com.summy.threat.pcf;

import com.summy.threat.SummyThreat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/** CDF、PCF 与自动 TL 共享规则快照，分别继承各自的配置。 */
public final class ScriptedDifficultyRules {
	@FunctionalInterface public interface Rise { Object apply(double value, double target, double rate, double fallback); }
	@FunctionalInterface public interface Decay { Object apply(double value, double peak, long ticks, double rate, double floor, double fallback); }
	@FunctionalInterface public interface Kill { Object apply(double bonus, ServerPlayer player, LivingEntity killed, double fallback); }
	@FunctionalInterface public interface Death { Object apply(long remaining, ServerPlayer player, long fallback); }
	@FunctionalInterface public interface Score {
		Object apply(ServerPlayer player, double equipment, double boss, double exploration, double resources, double fallback);
	}
	@FunctionalInterface public interface Group { Object apply(String kind, double[] scores, double min, double max, double fallback); }
	@FunctionalInterface public interface Level {
		Object apply(LivingEntity entity, String kind, String source, String region, double pcf, double cdf, int fallback);
	}

	private enum Hook { RISE, DECAY, KILL, DEATH, SCORE, GROUP, LEVEL }
	private record Callback(Object fn, AtomicBoolean warned) {
		Callback(Object fn) { this(fn, new AtomicBoolean()); }
	}

	private static final int MAX_DEATH_TICKS = 2_000_000;
	public static final ScriptedDifficultyRules DEFAULT = new ScriptedDifficultyRules(true, true, Map.of(), Map.of(), Map.of());
	private final boolean cdfEnabled;
	private final boolean pcfEnabled;
	private final Map<String, Double> cdf;
	private final Map<String, Double> pcf;
	private final Map<Hook, Callback> hooks;

	private ScriptedDifficultyRules(boolean cdfEnabled, boolean pcfEnabled, Map<String, Double> cdf,
			Map<String, Double> pcf, Map<Hook, Callback> hooks) {
		this.cdfEnabled = cdfEnabled;
		this.pcfEnabled = pcfEnabled;
		this.cdf = Map.copyOf(cdf);
		this.pcf = Map.copyOf(pcf);
		this.hooks = Map.copyOf(hooks);
	}

	public boolean cdfEnabled() { return cdfEnabled; }
	public boolean pcfEnabled() { return pcfEnabled; }
	double cdf(String option, double fallback) { return cdf.getOrDefault(option, fallback); }
	double pcf(String option, double fallback) { return pcf.getOrDefault(option, fallback); }
	boolean hasGroup() { return hooks.containsKey(Hook.GROUP); }
	boolean hasDecay() { return hooks.containsKey(Hook.DECAY); }

	static double automaticBase(boolean usePcf, boolean useCdf, double pcf, double cdf) {
		return usePcf ? (useCdf ? Math.min(pcf, cdf) : pcf) : useCdf ? cdf : 0.0D;
	}

	double rise(double value, double target, double rate, double fallback) {
		return evaluate(Hook.RISE, fallback, 20.0D, false, () -> ((Rise)hooks.get(Hook.RISE).fn).apply(value, target, rate, fallback));
	}

	double decay(double value, double peak, long ticks, double rate, double floor, double fallback) {
		return evaluate(Hook.DECAY, fallback, 20.0D, false,
				() -> ((Decay)hooks.get(Hook.DECAY).fn).apply(value, peak, ticks, rate, floor, fallback));
	}

	double kill(double bonus, ServerPlayer player, LivingEntity killed, double fallback) {
		return evaluate(Hook.KILL, fallback, 1.0D, false, () -> ((Kill)hooks.get(Hook.KILL).fn).apply(bonus, player, killed, fallback));
	}

	long death(long remaining, ServerPlayer player, long fallback) {
		return (long)evaluate(Hook.DEATH, fallback, MAX_DEATH_TICKS, true,
				() -> ((Death)hooks.get(Hook.DEATH).fn).apply(remaining, player, fallback));
	}

	double score(ServerPlayer player, double equipment, double boss, double exploration, double resources, double fallback) {
		return evaluate(Hook.SCORE, fallback, 20.0D, false,
				() -> ((Score)hooks.get(Hook.SCORE).fn).apply(player, equipment, boss, exploration, resources, fallback));
	}

	double group(String kind, double[] scores, double min, double max, double fallback) {
		return evaluate(Hook.GROUP, fallback, 20.0D, false,
				() -> ((Group)hooks.get(Hook.GROUP).fn).apply(kind, scores, min, max, fallback));
	}

	int level(LivingEntity entity, String kind, String source, String region, double pcf, double cdf, int fallback) {
		return (int)evaluate(Hook.LEVEL, fallback, com.summy.threat.scaling.ScalingState.maxTl(), true,
				() -> ((Level)hooks.get(Hook.LEVEL).fn).apply(entity, kind, source, region, pcf, cdf, fallback));
	}

	boolean hasLevel() { return hooks.containsKey(Hook.LEVEL); }

	private double evaluate(Hook hook, double fallback, double max, boolean whole, Supplier<Object> calculate) {
		var callback = hooks.get(hook);
		if (callback == null || Boolean.TRUE.equals(invoking.get())) return fallback;
		String error;
		invoking.set(true);
		try {
			if (calculate.get() instanceof Number result) {
				double value = result.doubleValue();
				if (value >= 0.0D && value <= max && (!whole || value == Math.rint(value))) return value;
			}
			error = "应返回 0～" + max + (whole ? " 的整数" : " 的有限数值");
		} catch (RuntimeException exception) {
			error = exception.toString();
		} finally {
			invoking.remove();
		}
		if (callback.warned.compareAndSet(false, true)) {
			SummyThreat.LOGGER.warn("[Summy Threat] 脚本难度公式 {} 失效，本次沿用默认值：{}", hook, error);
		}
		return fallback;
	}

	// 回调间接读取 ST 指标时，内层读取沿用内置算法，避免递归调用脚本。
	private static final ThreadLocal<Boolean> invoking = new ThreadLocal<>();

	public static final class Draft {
		private static final Map<String, Integer> CDF_LIMITS = Map.of("riseRate", 1, "decayRate", 1,
				"decayFloorRatio", 1, "legacyChunkInitRatio", 1, "killRiseBonus", 1, "killRiseMaxBonus", 1,
				"deathRisePenalty", 1, "deathPenaltyDuration", MAX_DEATH_TICKS / 20);
		private static final Map<String, Integer> PCF_LIMITS = Map.of("equipmentWeight", 1, "bossWeight", 1,
				"explorationWeight", 1, "resourceWeight", 1, "smoothing", 1, "normalMinWeight", 1,
				"eximusHighWeight", 1, "playerRadius", 512, "resetLockDays", 1000, "resetLockCap", 20);
		private final Map<String, Double> cdf = new HashMap<>();
		private final Map<String, Double> pcf = new HashMap<>();
		private final Map<Hook, Callback> hooks = new java.util.EnumMap<>(Hook.class);
		private boolean cdfEnabled = true;
		private boolean pcfEnabled = true;

		public void cdf(Map<?, ?> options, Rise rise, Decay decay, Kill kill, Death death) {
			cdfEnabled = read(options, CDF_LIMITS, cdf, cdfEnabled);
			set(Hook.RISE, rise); set(Hook.DECAY, decay); set(Hook.KILL, kill); set(Hook.DEATH, death);
		}

		public void pcf(Map<?, ?> options, Score score, Group group) {
			pcfEnabled = read(options, PCF_LIMITS, pcf, pcfEnabled);
			set(Hook.SCORE, score); set(Hook.GROUP, group);
		}

		public void level(Level level) {
			if (level == null) throw new IllegalArgumentException("需要 TL 计算函数");
			set(Hook.LEVEL, level);
		}

		private void set(Hook hook, Object fn) {
			if (fn != null) hooks.put(hook, new Callback(fn));
		}

		private static boolean read(Map<?, ?> options, Map<String, Integer> limits, Map<String, Double> target,
				boolean enabled) {
			if (options == null) throw new IllegalArgumentException("需要选项对象，可使用 {} 只声明函数");
			for (var entry : options.entrySet()) {
				String key = String.valueOf(entry.getKey());
				Object input = entry.getValue();
				if (key.equals("enabled")) {
					if (!(input instanceof Boolean flag)) throw new IllegalArgumentException("enabled 需要布尔值");
					enabled = flag;
					continue;
				}
				var limit = limits.get(key);
				if (limit == null) throw new IllegalArgumentException("未知选项 " + key);
				boolean whole = key.equals("playerRadius") || key.equals("deathPenaltyDuration") || key.equals("resetLockDays");
				int min = key.equals("playerRadius") ? 1 : 0;
				if (!(input instanceof Number number) || !(number.doubleValue() >= min && number.doubleValue() <= limit)
						|| whole && number.doubleValue() != Math.rint(number.doubleValue())) {
					throw new IllegalArgumentException(key + " 需要 " + min + "～" + limit + (whole ? " 的整数" : " 的有限数值"));
				}
				target.put(key, number.doubleValue());
			}
			return enabled;
		}

		public ScriptedDifficultyRules finish() {
			if (cdfEnabled && pcfEnabled && cdf.isEmpty() && pcf.isEmpty() && hooks.isEmpty()) return DEFAULT;
			return new ScriptedDifficultyRules(cdfEnabled, pcfEnabled, cdf, pcf, hooks);
		}
	}
}
