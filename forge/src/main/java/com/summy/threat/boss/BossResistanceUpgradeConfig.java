package com.summy.threat.boss;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.api.event.ThreatConfigChangedEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** 将新增抗性的配置写入既有 SERVER 规范，供配置桥按原路径枚举。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID)
public final class BossResistanceUpgradeConfig {
	private static final ResourceLocation NAMELESS_GUARDIAN = new ResourceLocation("eeeabsmobs", "nameless_guardian");
	static DoubleValue exclusiveWeight;
	static Dragonheart dragonheart;
	static Crown crown;
	static Resonance resonance;
	static Defense scales;
	static Adaptive adaptive;
	static Afterglow afterglow;
	static Ward ward;
	static Renewal renewal;
	static Phoenix phoenix;
	static Bladebreak bladebreak;
	private static final Thresholds DEFAULT_THRESHOLDS = new Thresholds(60.0D, 30.0D);
	private static Thresholds lastThresholds = DEFAULT_THRESHOLDS;

	private BossResistanceUpgradeConfig() {
	}

	public static ConfigValue<?>[] define(ForgeConfigSpec.Builder builder) {
		var values = new Values(builder);
		exclusiveWeight = values.decimal("exclusive_weight_multiplier", 1.5D, 10.0D);

		DoubleValue weight = values.upgrade("dragonheart_ignition");
		dragonheart = new Dragonheart(weight, values.percent("high_threshold_percent", 60),
				values.percent("low_threshold_percent", 30), values.time("duration_ticks", 120),
				values.percent("damage_reduction_percent", 25), values.decimal("speed_multiplier", 1.15D, 10));
		values.end();

		weight = values.upgrade("crown_of_decay");
		crown = new Crown(weight, values.time("wither_duration_ticks", 100), values.time("attacker_cooldown_ticks", 80),
				values.percent("first_attacker_reduction_percent", 8),
				values.percent("additional_attacker_reduction_percent", 4), values.percent("max_reduction_percent", 16));
		values.end();

		weight = values.upgrade("deepdark_resonance");
		resonance = new Resonance(weight, values.time("stack_window_ticks", 100), values.count("required_stacks", 4),
				values.time("duration_ticks", 60), values.percent("damage_reduction_percent", 20),
				values.decimal("slow_multiplier", 0.75D, 10), values.time("slow_duration_ticks", 40),
				values.time("cooldown_ticks", 120));
		values.end();

		weight = values.upgrade("ancient_dragon_scales");
		scales = new Defense(weight, values.percent("damage_reduction_percent", 18));
		values.end();

		weight = values.upgrade("adaptive_hide");
		adaptive = new Adaptive(weight, values.percent("second_hit_reduction_percent", 10),
				values.percent("third_hit_reduction_percent", 20), values.time("timeout_ticks", 60));
		values.end();

		weight = values.upgrade("afterglow_renewal");
		afterglow = new Afterglow(weight, values.time("idle_ticks", 60), values.percent("heal_percent_per_second", 1.5D),
				values.time("duration_ticks", 120), values.percent("max_heal_percent", 9),
				values.time("nameless_guardian_idle_ticks", 120), values.percent("nameless_guardian_heal_percent_per_second", 0.25D));
		values.end();

		weight = values.upgrade("warding_charges");
		ward = new Ward(weight, values.charges(3, 200), values.percent("absorb_percent", 4));
		values.end();

		weight = values.upgrade("renewal_charges");
		renewal = new Renewal(weight, values.charges(2, 500), values.percent("threshold_percent", 50),
				values.percent("heal_percent", 4), values.percent("damage_reduction_percent", 10),
				values.time("duration_ticks", 40), values.time("trigger_lock_ticks", 30));
		values.end();

		weight = values.upgrade("phoenix_ember");
		phoenix = new Phoenix(weight, values.percent("heal_percent", 10), values.percent("damage_reduction_percent", 25),
				values.time("duration_ticks", 60), values.decimal("push_strength", 0.8D, 10));
		values.end();

		weight = values.upgrade("bladebreak_carapace");
		bladebreak = new Bladebreak(weight, values.percent("damage_reduction_percent", 15),
				values.decimal("slow_multiplier", 0.85D, 10), values.time("slow_duration_ticks", 40));
		values.end();

		return values.entries.toArray(ConfigValue<?>[]::new);
	}

	static Thresholds thresholds() {
		return lastThresholds;
	}

	@SubscribeEvent
	public static void onConfigApplied(ThreatConfigChangedEvent event) {
		if (!Config.SPEC.isLoaded()) {
			return;
		}
		double high = dragonheart.high().get();
		double low = dragonheart.low().get();
		if (high > low) {
			lastThresholds = new Thresholds(high, low);
		}
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		lastThresholds = DEFAULT_THRESHOLDS;
	}

	record Thresholds(double high, double low) {
	}

	record Dragonheart(DoubleValue weight, DoubleValue high, DoubleValue low, IntValue duration,
			DoubleValue reduction, DoubleValue speed) {
	}

	record Crown(DoubleValue weight, IntValue wither, IntValue cooldown, DoubleValue first, DoubleValue additional,
			DoubleValue cap) {
	}

	record Resonance(DoubleValue weight, IntValue window, IntValue stacks, IntValue duration, DoubleValue reduction,
			DoubleValue slow, IntValue slowDuration, IntValue cooldown) {
	}

	record Defense(DoubleValue weight, DoubleValue reduction) {
	}

	record Adaptive(DoubleValue weight, DoubleValue second, DoubleValue third, IntValue timeout) {
	}

	record Afterglow(DoubleValue weight, IntValue idle, DoubleValue heal, IntValue duration, DoubleValue cap,
			IntValue guardianIdle, DoubleValue guardianHeal) {
		int idleTicks(LivingEntity owner) {
			return (isNamelessGuardian(owner) ? guardianIdle : idle).get();
		}

		double healPerSecond(LivingEntity owner) {
			return (isNamelessGuardian(owner) ? guardianHeal : heal).get();
		}

		private static boolean isNamelessGuardian(LivingEntity owner) {
			return NAMELESS_GUARDIAN.equals(EntityType.getKey(owner.getType()));
		}
	}

	record Ward(DoubleValue weight, Charges charges, DoubleValue absorb) {
	}

	record Renewal(DoubleValue weight, Charges charges, DoubleValue threshold, DoubleValue heal, DoubleValue reduction,
			IntValue duration, IntValue lock) {
	}

	record Phoenix(DoubleValue weight, DoubleValue heal, DoubleValue reduction, IntValue duration, DoubleValue push) {
	}

	record Bladebreak(DoubleValue weight, DoubleValue reduction, DoubleValue slow, IntValue slowDuration) {
	}

	record Charges(IntValue initial, IntValue maximum, IntValue restore) {
	}

	private static final class Values {
		private final ForgeConfigSpec.Builder builder;
		private final List<ConfigValue<?>> entries = new ArrayList<>();

		private Values(ForgeConfigSpec.Builder builder) {
			this.builder = builder;
		}

		DoubleValue upgrade(String id) {
			builder.push(id);
			return decimal("weight", 1, 100);
		}

		void end() {
			builder.pop();
		}

		DoubleValue decimal(String key, double initial, double maximum) {
			DoubleValue value = builder.defineInRange(key, initial, 0.0D, maximum);
			entries.add(value);
			return value;
		}

		DoubleValue percent(String key, double initial) {
			return decimal(key, initial, 100);
		}

		IntValue integer(String key, int initial, int maximum) {
			IntValue value = builder.defineInRange(key, initial, 0, maximum);
			entries.add(value);
			return value;
		}

		IntValue time(String key, int initial) {
			return integer(key, initial, 12000);
		}

		IntValue count(String key, int initial) {
			return integer(key, initial, 64);
		}

		Charges charges(int initial, int restore) {
			return new Charges(count("initial_charges", initial), count("max_charges", initial),
					time("restore_ticks", restore));
		}
	}
}
