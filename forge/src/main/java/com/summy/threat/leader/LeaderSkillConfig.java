package com.summy.threat.leader;

import com.summy.threat.scaling.SkillConfigValues;
import com.summy.threat.scaling.ScriptedSkillParameters.Values;
import net.minecraftforge.common.ForgeConfigSpec;

/** 区域首领的自然权重与结算数值。 */
public final class LeaderSkillConfig {
	private static final SkillConfigValues VALUES = new SkillConfigValues();

	private LeaderSkillConfig() { }

	public static void define(ForgeConfigSpec.Builder builder) {
		builder.comment("区域首领专用技能。").push("leader_abilities");
		builder.push("command_aura");
		VALUES.define(builder, "command_aura", "radius", "效果半径（格）。", 8.0D, 0.25D, 48.0D);
		VALUES.define(builder, "command_aura", "attack_bonus", "攻击加成（0.1 = 10%）。", 0.1D, 0.0D, 4.0D);
		VALUES.define(builder, "command_aura", "speed_bonus", "移速加成（0.1 = 10%）。", 0.1D, 0.0D, 4.0D);
		VALUES.define(builder, "command_aura", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("command_aura").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("intimidation_aura");
		VALUES.define(builder, "intimidation_aura", "radius", "效果半径（格）。", 6.0D, 0.25D, 48.0D);
		VALUES.define(builder, "intimidation_aura", "damage_taken_bonus", "敌对目标承受首领阵营伤害的增幅（0.1 = 10%）。", 0.1D, 0.0D, 4.0D);
		VALUES.define(builder, "intimidation_aura", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("intimidation_aura").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("bastion_aura");
		VALUES.define(builder, "bastion_aura", "radius", "效果半径（格）。", 8.0D, 0.25D, 48.0D);
		VALUES.define(builder, "bastion_aura", "damage_reduction", "承伤减免（0.1 = 10%）。", 0.1D, 0.0D, 1.0D);
		VALUES.define(builder, "bastion_aura", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("bastion_aura").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("suppression_aura");
		VALUES.define(builder, "suppression_aura", "radius", "效果半径（格）。", 6.0D, 0.25D, 48.0D);
		VALUES.define(builder, "suppression_aura", "movement_slow_ratio", "移速降低比例（0.1 = 10%）。", 0.15D, 0.0D, 1.0D);
		VALUES.define(builder, "suppression_aura", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("suppression_aura").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("bloodlust_aura");
		VALUES.define(builder, "bloodlust_aura", "radius", "效果半径（格）。", 8.0D, 0.25D, 48.0D);
		VALUES.define(builder, "bloodlust_aura", "attack_bonus", "攻击加成（0.1 = 10%）。", 0.15D, 0.0D, 4.0D);
		VALUES.define(builder, "bloodlust_aura", "speed_bonus", "移速加成（0.1 = 10%）。", 0.1D, 0.0D, 4.0D);
		VALUES.define(builder, "bloodlust_aura", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("bloodlust_aura").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("tectonic_rupture");
		VALUES.define(builder, "tectonic_rupture", "damage_base", "TL20 基础伤害（点）。", 120.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "tectonic_rupture", "cooldown_ticks", "两次起手的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "tectonic_rupture", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("tectonic_rupture").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("armor_breaker");
		VALUES.define(builder, "armor_breaker", "damage_base", "TL20 基础伤害（点）。", 120.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "armor_breaker", "cooldown_ticks", "两次起手的最短间隔（刻）。", 140, 0, 12000);
		VALUES.define(builder, "armor_breaker", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("armor_breaker").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("hunt_ray");
		VALUES.define(builder, "hunt_ray", "damage_base", "TL20 基础伤害（点）。", 75.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "hunt_ray", "cooldown_ticks", "两次起手的最短间隔（刻）。", 180, 0, 12000);
		VALUES.define(builder, "hunt_ray", "range", "最大射程（格）。", 20.0D, 0.25D, 48.0D);
		VALUES.define(builder, "hunt_ray", "windup_ticks", "预警时长（刻）。", 25, 20, 200);
		VALUES.define(builder, "hunt_ray", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("hunt_ray").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("gravity_pulse");
		VALUES.define(builder, "gravity_pulse", "damage_base", "TL20 基础伤害（点）。", 40.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "gravity_pulse", "cooldown_ticks", "两次起手的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "gravity_pulse", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("gravity_pulse").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("phase_lunge");
		VALUES.define(builder, "phase_lunge", "damage_base", "TL20 基础伤害（点）。", 120.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "phase_lunge", "cooldown_ticks", "两次起手的最短间隔（刻）。", 180, 0, 12000);
		VALUES.define(builder, "phase_lunge", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("phase_lunge").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("iron_guard");
		VALUES.define(builder, "iron_guard", "damage_base", "TL20 基础伤害（点）。", 180.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "iron_guard", "cooldown_ticks", "两次起手的最短间隔（刻）。", 220, 0, 12000);
		VALUES.define(builder, "iron_guard", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("iron_guard").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.push("collapse_field");
		VALUES.define(builder, "collapse_field", "damage_base", "TL20 基础伤害（点）。", 12.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "collapse_field", "cooldown_ticks", "两次起手的最短间隔（刻）。", 240, 0, 12000);
		VALUES.define(builder, "collapse_field", "radius", "效果半径（格）。", 5.0D, 0.25D, 48.0D);
		VALUES.define(builder, "collapse_field", "weight", "自然抽取权重。0 不参与新抽取。", LeaderAbilityId.byId("collapse_field").weight(), 0.0D, 100.0D);
		builder.pop();
		builder.pop();
	}

	static double weight(LeaderAbilityId id) {
		return number(id.id(), "weight");
	}

	static double number(String id, String key) {
		return VALUES.number(id, key);
	}

	static Values parameters(String id, Values overrides) {
		return VALUES.parameters(id, overrides);
	}
}
