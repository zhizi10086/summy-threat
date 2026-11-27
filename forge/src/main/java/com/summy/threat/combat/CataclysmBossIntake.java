package com.summy.threat.combat;

import com.summy.threat.Config;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.function.Predicate;

/** 灾变主 Boss 的入伤规则。未安装或未适配的版本没有对应父类桥接。 */
public interface CataclysmBossIntake {
	TagKey<EntityType<?>> LIMITED = TagKey.create(Registries.ENTITY_TYPE,
			new ResourceLocation("summy_threat", "damage_limited_bosses"));
	String LAST_HIT = "summy_threat:cataclysm_last_limited_hit";
	TagKey<DamageType> DYNAMIC_BYPASS = TagKey.create(
			Registries.DAMAGE_TYPE, new ResourceLocation("cataclysm", "bypasses_hurt_time"));

	Map<String, Integer> RECOVERY = Map.of(
			"ender_guardian", 30, "maledictus", 30,
			"ancient_remnant", 12, "the_harbinger", 12,
			"ignis", 15, "the_leviathan", 15, "netherite_monstrosity", 10, "scylla", 25);

	record Profile(double healthMultiplier, double absoluteHealth, float cap, float peak, int recovery) {
		public double anchor(double normalAnchor, double base) {
			return Math.max(base, absoluteHealth > 0 ? absoluteHealth : normalAnchor * healthMultiplier);
		}
	}

	record Override(ResourceLocation id, double multiplier, double absolute, double cap, double peak, int recovery) {
		private Profile apply(Profile defaults) {
			return new Profile(multiplier > 0 ? multiplier : defaults.healthMultiplier, absolute,
					cap > 0 ? (float) cap : defaults.cap, peak >= 0 ? (float) peak : defaults.peak,
					recovery > 0 ? recovery : defaults.recovery);
		}
	}

	static Override parseOverride(Object raw) {
		if (!(raw instanceof String line)) return null;
		String[] fields = line.strip().split("\\s*,\\s*", -1);
		if (fields.length != 6) return null;
		ResourceLocation id = ResourceLocation.tryParse(fields[0]);
		if (id == null || !fields[0].contains(":")) return null;
		try {
			double multiplier = optional(fields[1], 0);
			double absolute = optional(fields[2], 0);
			double cap = optional(fields[3], 0);
			double peak = optional(fields[4], -1);
			int recovery = fields[5].isEmpty() ? 0 : Integer.parseInt(fields[5]);
			if (!(fields[1].isEmpty() || inRange(multiplier, 0.01, 10))
					|| !(fields[2].isEmpty() || inRange(absolute, 1, 1_000_000))
					|| multiplier > 0 && absolute > 0 || !(fields[3].isEmpty() || inRange(cap, 1, 1_000_000))
					|| !(fields[4].isEmpty() || inRange(peak, 0, 1))
					|| !(fields[5].isEmpty() || recovery >= 1 && recovery <= 1200)) return null;
			return new Override(id, multiplier, absolute, cap, peak, recovery);
		} catch (NumberFormatException ignored) {
			return null;
		}
	}

	private static double optional(String raw, double fallback) {
		return raw.isEmpty() ? fallback : Double.parseDouble(raw);
	}

	private static boolean inRange(double value, double min, double max) {
		return Double.isFinite(value) && value >= min && value <= max;
	}

	static Profile profile(LivingEntity boss) {
		if (!(boss instanceof CataclysmBossIntake) || boss.level().isClientSide || !ScalingState.enabled()
				|| !Config.CATACLYSM_INTAKE_ENABLED.get() || !boss.getType().is(LIMITED)
				|| !boss.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| boss.getPersistentData().getInt(MonsterScaler.TAG_TL) <= 0
				|| MonsterScaler.kindOf(boss) != MonsterScaler.Kind.BOSS) return null;
		ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(boss.getType());
		if (id == null) return null;
		boolean cataclysm = id.getNamespace().equals("cataclysm");
		Profile defaults = new Profile(cataclysm && id.getPath().equals("the_harbinger") ? 1.0 : Config.CATACLYSM_HEALTH.get(),
				0, Config.CATACLYSM_CAP_MODE.get() == Config.CataclysmCapMode.FIXED
						? Config.CATACLYSM_CAP.get().floatValue() : 0.0F, Config.CATACLYSM_PEAK.get().floatValue(),
				cataclysm ? RECOVERY.getOrDefault(id.getPath(), 20) : 20);
		for (String line : Config.CATACLYSM_OVERRIDES.get()) {
			Override rule = parseOverride(line);
			if (rule != null && rule.id.equals(id)) return rule.apply(defaults);
		}
		return defaults;
	}

	static float cap(LivingEntity boss, float nativeCap) {
		Profile profile = profile(boss);
		if (profile == null) return nativeCap;
		if (profile.cap > 0) return profile.cap;
		// 用与生命调整相同的设计值。外部属性修饰和当前血量都不参与。
		return (float) Math.min(Float.MAX_VALUE, nativeCap * MonsterScaler.cataclysmHealthMultiplier(boss, profile));
	}

	/** 在原生拒伤与距离逻辑之后，进入 Minecraft 受伤链之前折算。 */
	static boolean settle(LivingEntity boss, DamageSource source, float amount, Predicate<Float> original) {
		Profile profile = profile(boss);
		if (profile == null || source.is(DYNAMIC_BYPASS)) return original.test(amount);
		var data = boss.getPersistentData();
		long now = boss.level().getGameTime();
		if (data.contains(LAST_HIT)) {
			long last = data.getLong(LAST_HIT);
			if (last >= 0 && last <= now) {
				long elapsed = now - last;
				if (elapsed < profile.recovery) {
					amount *= 1.0F - profile.peak * (profile.recovery - elapsed) / profile.recovery;
				}
			}
		}
		boolean accepted = original.test(amount);
		// 取消、拒伤和动态旁路均不能刷新窗口；同一 Boss 的不同攻击者共用该窗口。
		if (accepted && amount > 0) data.putLong(LAST_HIT, now);
		return accepted;
	}
}
