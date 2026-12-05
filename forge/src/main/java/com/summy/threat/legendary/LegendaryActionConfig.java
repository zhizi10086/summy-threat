package com.summy.threat.legendary;

import com.summy.threat.scaling.SkillConfigValues;
import com.summy.threat.scaling.ScriptedSkillParameters.Values;
import net.minecraftforge.common.ForgeConfigSpec;

/** 传奇动作的自然权重与结算数值。 */
public final class LegendaryActionConfig {
	private static final SkillConfigValues VALUES = new SkillConfigValues();

	private LegendaryActionConfig() { }

	public static void define(ForgeConfigSpec.Builder builder) {
		builder.comment("Boss 传奇动作。").push("legendary_actions");
		builder.push("general");
		VALUES.define(builder, "general", "combat_ticks", "首次起手前须连续交战的时间（刻）。", 200, 0, 12000);
		builder.pop();
		builder.push("jade_light");
		VALUES.define(builder, "jade_light", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "jade_light", "damage_base", "TL20 基础伤害（点）。", 12.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "jade_light", "windup_ticks", "预警时长（刻）。", 30, 20, 200);
		VALUES.define(builder, "jade_light", "duration_ticks", "生效时长（刻）。", 160, 1, 900);
		VALUES.define(builder, "jade_light", "radius", "效果半径（格）。", 0.4D, 0.25D, 4.0D);
		VALUES.define(builder, "jade_light", "tracking_speed_ratio", "相对原版玩家基础步行速度的倍率（倍）。", 0.9D, 0.0D, 4.0D);
		VALUES.define(builder, "jade_light", "hit_interval_ticks", "连续命中的结算间隔（刻）。", 10, 1, 200);
		VALUES.define(builder, "jade_light", "burn_seconds", "命中后的燃烧时长（秒）。", 2, 0, 120);
		VALUES.define(builder, "jade_light", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("jade_light").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("mirror_step");
		VALUES.define(builder, "mirror_step", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "mirror_step", "damage_base", "TL20 基础伤害（点）。", 130.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "mirror_step", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("mirror_step").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("collapsing_horizon");
		VALUES.define(builder, "collapsing_horizon", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "collapsing_horizon", "damage_base", "TL20 基础伤害（点）。", 45.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "collapsing_horizon", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("collapsing_horizon").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("lair_breach");
		VALUES.define(builder, "lair_breach", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "lair_breach", "damage_base", "TL20 基础伤害（点）。", 75.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "lair_breach", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("lair_breach").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("doom_clock");
		VALUES.define(builder, "doom_clock", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "doom_clock", "damage_base", "TL20 基础伤害（点）。", 55.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "doom_clock", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("doom_clock").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("reverse_gravity");
		VALUES.define(builder, "reverse_gravity", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "reverse_gravity", "windup_ticks", "预警时长（刻）。", 30, 20, 200);
		VALUES.define(builder, "reverse_gravity", "duration_ticks", "生效时长（刻）。", 40, 10, 900);
		VALUES.define(builder, "reverse_gravity", "radius", "效果半径（格）。", 12.0D, 0.25D, 48.0D);
		VALUES.define(builder, "reverse_gravity", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("reverse_gravity").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("legendary_riposte");
		VALUES.define(builder, "legendary_riposte", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "legendary_riposte", "damage_base", "TL20 基础伤害（点）。", 110.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "legendary_riposte", "windup_ticks", "预警时长（刻）。", 20, 20, 200);
		VALUES.define(builder, "legendary_riposte", "radius", "效果半径（格）。", 8.0D, 0.25D, 48.0D);
		VALUES.define(builder, "legendary_riposte", "trigger_window_ticks", "累计已结算受击伤害的窗口（刻）。", 40, 1, 1200);
		VALUES.define(builder, "legendary_riposte", "trigger_health_ratio", "触发反击所需伤害占施法者最大生命的比例（0.1 = 10%）。", 0.12D, 0.01D, 4.0D);
		VALUES.define(builder, "legendary_riposte", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("legendary_riposte").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("frightful_presence");
		VALUES.define(builder, "frightful_presence", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "frightful_presence", "duration_ticks", "生效时长（刻）。", 120, 1, 900);
		VALUES.define(builder, "frightful_presence", "immunity_ticks", "结束畏怖后免疫同一施法者的时间（刻）。", 600, 0, 12000);
		VALUES.define(builder, "frightful_presence", "movement_slow_ratio", "移速降低比例（0.1 = 10%）。", 0.15D, 0.0D, 1.0D);
		VALUES.define(builder, "frightful_presence", "damage_reduction", "施法者受到畏怖目标攻击时的减伤（0.2 = 20%）。", 0.2D, 0.0D, 1.0D);
		VALUES.define(builder, "frightful_presence", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("frightful_presence").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("dragon_lair_pulse");
		VALUES.define(builder, "dragon_lair_pulse", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "dragon_lair_pulse", "damage_base", "TL20 基础伤害（点）。", 70.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "dragon_lair_pulse", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("dragon_lair_pulse").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("dragonfall_edict");
		VALUES.define(builder, "dragonfall_edict", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "dragonfall_edict", "damage_base", "TL20 基础伤害（点）。", 45.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "dragonfall_edict", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("dragonfall_edict").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("decay_tide");
		VALUES.define(builder, "decay_tide", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "decay_tide", "damage_base", "TL20 基础伤害（点）。", 70.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "decay_tide", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("decay_tide").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("echo_sentence");
		VALUES.define(builder, "echo_sentence", "cooldown_ticks", "两次起手的最短间隔（刻）。", 600, 0, 12000);
		VALUES.define(builder, "echo_sentence", "damage_base", "TL20 基础伤害（点）。", 65.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "echo_sentence", "weight", "自然抽取权重。0 不参与新抽取。", LegendaryActionId.byId("echo_sentence").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.pop();
	}

	static double weight(LegendaryActionId id) {
		return number(id.id(), "weight");
	}

	static double number(String id, String key) {
		return VALUES.number(id, key);
	}

	static Values parameters(String id, Values overrides) {
		return VALUES.parameters(id, overrides);
	}
}
