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

/** 将新增抗性的配置写入既有 SERVER 规范，供配置桥统一枚举。 */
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
		builder.push("general");
		exclusiveWeight = values.decimal("exclusive_weight_multiplier", "专属传奇抗性的抽取权重倍率。", 1.5D, 10.0D);
		builder.pop();

		DoubleValue weight = values.upgrade("dragonheart_ignition", "龙心灼燃");
		dragonheart = new Dragonheart(weight,
				values.percent("high_threshold_percent", "龙心灼燃的较高触发生命线（%）。", 60),
				values.percent("low_threshold_percent", "龙心灼燃的较低触发生命线（%）。须低于高阈值。", 30),
				values.time("duration_ticks", "龙心灼燃的持续时间（刻）。", 120),
				values.percent("damage_reduction_percent", "龙心灼燃生效时的减伤（%）。", 25),
				values.decimal("speed_multiplier", "龙心灼燃生效时的移速倍率。", 1.15D, 10));
		values.end();

		weight = values.upgrade("crown_of_decay", "凋朽王冠");
		crown = new Crown(weight,
				values.time("wither_duration_ticks", "反击施加凋零的时长（刻）。", 100),
				values.time("attacker_cooldown_ticks", "同一攻击者再次被施加凋零的冷却（刻）。", 80),
				values.percent("first_attacker_reduction_percent", "首名符合条件的凋零攻击者提供的减伤（%）。", 8),
				values.percent("additional_attacker_reduction_percent", "每多一名符合条件的凋零攻击者增加的减伤（百分点）。", 4),
				values.percent("max_reduction_percent", "凋朽王冠的减伤上限（%）。", 16));
		values.end();

		weight = values.upgrade("deepdark_resonance", "深暗共鸣");
		resonance = new Resonance(weight,
				values.time("stack_window_ticks", "深暗共鸣累计受击层数的窗口（刻）。", 100),
				values.count("required_stacks", "触发深暗共鸣所需的层数（层）；0 不触发。", 4),
				values.time("duration_ticks", "深暗共鸣的持续时间（刻）。", 60),
				values.percent("damage_reduction_percent", "深暗共鸣生效时的减伤（%）。", 20),
				values.decimal("slow_multiplier", "受影响目标的移速倍率。", 0.75D, 10),
				values.time("slow_duration_ticks", "目标减速的持续时间（刻）。", 40),
				values.time("cooldown_ticks", "深暗共鸣的冷却（刻）。", 120));
		values.end();

		weight = values.upgrade("ancient_dragon_scales", "远古龙鳞");
		scales = new Defense(weight,
				values.percent("damage_reduction_percent", "远古龙鳞对物理伤害的减免（%）。", 18));
		values.end();

		weight = values.upgrade("adaptive_hide", "适性甲壳");
		adaptive = new Adaptive(weight,
				values.percent("second_hit_reduction_percent", "连续受到同类伤害时，第 2 击的减伤（%）。", 10),
				values.percent("third_hit_reduction_percent", "连续受到同类伤害时，第 3 击及之后的减伤（%）。", 20),
				values.time("timeout_ticks", "同类伤害连续计数的保留时间（刻）。", 60));
		values.end();

		weight = values.upgrade("afterglow_renewal", "余烬回生");
		afterglow = new Afterglow(weight,
				values.time("idle_ticks", "受击后开始治疗前须等待的时间（刻）。", 60),
				values.percent("heal_percent_per_second", "每秒恢复的最大生命比例（%）。", 1.5D),
				values.time("duration_ticks", "单次治疗的持续时间（刻）。", 120),
				values.percent("max_heal_percent", "单次累计恢复上限，占最大生命的比例（%）。", 9),
				values.time("nameless_guardian_idle_ticks", "无名守卫者专用的治疗等待时间（刻）。", 120),
				values.percent("nameless_guardian_heal_percent_per_second", "无名守卫者专用的每秒最大生命恢复比例（%）。", 0.25D));
		values.end();

		weight = values.upgrade("warding_charges", "守御层数");
		ward = new Ward(weight,
				values.charges(3, 200),
				values.percent("absorb_percent", "每层可抵消的伤害，占 Boss 最大生命的比例（%）。", 4));
		values.end();

		weight = values.upgrade("renewal_charges", "回生储备");
		renewal = new Renewal(weight,
				values.charges(2, 500),
				values.percent("threshold_percent", "受击跌破此生命比例时触发回生储备（%）。", 50),
				values.percent("heal_percent", "每次回生恢复的最大生命比例（%）。", 4),
				values.percent("damage_reduction_percent", "回生后获得的减伤（%）。", 10),
				values.time("duration_ticks", "回生后减伤的持续时间（刻）。", 40),
				values.time("trigger_lock_ticks", "两次回生之间的最短间隔（刻）。", 30));
		values.end();

		weight = values.upgrade("phoenix_ember", "涅槃余烬");
		phoenix = new Phoenix(weight,
				values.percent("heal_percent", "阻止致死后恢复的最大生命比例（%）。", 10),
				values.percent("damage_reduction_percent", "涅槃后获得的减伤（%）。", 25),
				values.time("duration_ticks", "涅槃后减伤的持续时间（刻）。", 60),
				values.decimal("push_strength", "涅槃触发时推开攻击者的速度增量（格/刻）。", 0.8D, 10));
		values.end();

		weight = values.upgrade("bladebreak_carapace", "断锋甲壳");
		bladebreak = new Bladebreak(weight,
				values.percent("damage_reduction_percent", "对近身近战攻击的减伤（%）。", 15),
				values.decimal("slow_multiplier", "受影响目标的移速倍率。", 0.85D, 10),
				values.time("slow_duration_ticks", "目标减速的持续时间（刻）。", 40));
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

		DoubleValue upgrade(String id, String title) {
			builder.comment(title).push(id);
			return decimal("weight", "该传奇抗性的抽取权重。", 1, 100);
		}

		void end() {
			builder.pop();
		}

		DoubleValue decimal(String key, String comment, double initial, double maximum) {
			DoubleValue value = builder.comment(comment).defineInRange(key, initial, 0.0D, maximum);
			entries.add(value);
			return value;
		}

		DoubleValue percent(String key, String comment, double initial) {
			return decimal(key, comment, initial, 100);
		}

		IntValue integer(String key, String comment, int initial, int maximum) {
			IntValue value = builder.comment(comment).defineInRange(key, initial, 0, maximum);
			entries.add(value);
			return value;
		}

		IntValue time(String key, String comment, int initial) {
			return integer(key, comment, initial, 12000);
		}

		IntValue count(String key, String comment, int initial) {
			return integer(key, comment, initial, 64);
		}

		Charges charges(int initial, int restore) {
			return new Charges(count("initial_charges", "初始层数（层）。", initial),
					count("max_charges", "层数上限（层）。", initial),
					time("restore_ticks", "恢复一层所需时间（刻）。", restore));
		}
	}
}
