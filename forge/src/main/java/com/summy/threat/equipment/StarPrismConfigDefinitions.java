package com.summy.threat.equipment;

import java.util.List;

/** 星渊词条的全部数值配置定义，按固定顺序生成 ForgeConfigSpec 字段。 */
public final class StarPrismConfigDefinitions {
	public record DoubleDef(String key, String comment, double defaultValue, double min, double max) {
	}

	public record IntDef(String key, String comment, int defaultValue, int min, int max) {
	}

	public static final List<DoubleDef> DOUBLE_VALUES = List.of(
			d("armor.astral_plating.armor_value_per_stack", "每份提供的护甲（点）。", 6.0D, 0.0D, 1000.0D),
			d("armor.astral_plating.toughness_value_per_stack", "每份提供的护甲韧性（点）。", 4.0D, 0.0D, 1000.0D),
			d("armor.vital_constellation.max_health_per_stack", "每份增加的最大生命（点）。", 6.0D, 0.0D, 1000.0D),
			d("armor.star_mantle.reduction_percent_per_stack", "每份提供的最终减伤（%）。", 4.0D, 0.0D, 100.0D),
			d("armor.corrosion_baffle.suppression_percent", "抵消的腐蚀削甲比例（%）。", 40.0D, 0.0D, 100.0D),
			d("armor.projectile_ward.reduction_percent", "对投射物伤害的减免（%）。", 12.0D, 0.0D, 100.0D),
			d("armor.spellward_prism.reduction_percent", "对 ST 判定为魔法的伤害减免（%）。", 12.0D, 0.0D, 100.0D),
			d("armor.anchored_stride.knockback_bonus", "击退抗性加成（0.25 = 25%）。", 0.25D, 0.0D, 1.0D),
			d("armor.anchored_stride.fall_reduction_percent", "摔落减伤（%）。", 50.0D, 0.0D, 100.0D),
			d("armor.steady_heart.threshold_percent", "触发定心回响的剩余生命阈值（%）。", 50.0D, 0.0D, 100.0D),
			d("armor.steady_heart.reduction_percent", "定心回响生效时的减伤（%）。", 35.0D, 0.0D, 100.0D),
			d("armor.last_light.health_floor_percent", "触发保命时保留的最大生命比例（%）。", 20.0D, 0.0D, 100.0D),
			d("armor.threat_aegis.reduction_percent", "对 ST 标记的技能伤害减免（%）。", 30.0D, 0.0D, 100.0D),

			d("melee.prism_edge.attack_bonus", "额外攻击力（点）。", 8.5D, 0.0D, 1000.0D),
			d("melee.astral_haste.attack_speed_percent", "攻速加成（%）。", 30.0D, 0.0D, 1000.0D),
			d("melee.weakpoint_prism.crit_chance_percent", "额外暴击的触发概率（%）。接入外部暴击属性时改为概率加成。", 45.0D, 0.0D, 100.0D),
			d("melee.weakpoint_prism.crit_multiplier_bonus", "追加的暴击倍率（倍）。", 0.25D, 0.0D, 100.0D),
			d("melee.concussive_prism.knockback_bonus", "攻击击退加成（点）。", 1.0D, 0.0D, 10.0D),
			d("melee.concussive_prism.damage_per_resistance_percent", "目标击退抗性为 1 时的增伤（%），随抗性等比变化。", 35.0D, 0.0D, 100.0D),
			d("melee.breach_constellation.armor_reduction_points", "降低目标的护甲减伤率（百分点）。", 5.0D, 0.0D, 100.0D),
			d("melee.shield_render.bonus_percent", "命中卓越者或带传奇抗性标记目标时的增伤（%）。", 45.0D, 0.0D, 1000.0D),
			d("melee.void_siphon.lifesteal_percent", "命中伤害转为治疗的比例（%）。", 30.0D, 0.0D, 100.0D),
			d("melee.arcane_edge.magic_percent", "按命中伤害计算的额外魔法伤害（%）。", 20.0D, 0.0D, 1000.0D),
			d("melee.starfire_cycle.magic_percent", "按命中伤害计算的额外魔法伤害（%）。", 100.0D, 0.0D, 1000.0D),
			d("melee.terminal_star.chance_percent", "词条的触发概率（%）。", 10.0D, 0.0D, 100.0D),
			d("melee.terminal_star.multiplier", "终末星落触发时的独立伤害倍率。", 7.0D, 1.0D, 100.0D),
			d("melee.abyssal_pursuit.damage_per_stack_percent", "追猎每层提供的增伤（%）。", 6.0D, 0.0D, 100.0D),
			d("melee.abyssal_pursuit.attack_speed_per_stack_percent", "追猎每层提供的攻速加成（%）。", 5.0D, 0.0D, 100.0D),

			d("ranged.starlit_bowstring.damage_percent", "箭矢的伤害加成（%）。", 30.0D, 0.0D, 1000.0D),
			d("ranged.sidereal_aim.chance_percent", "词条的触发概率（%）。", 45.0D, 0.0D, 100.0D),
			d("ranged.sidereal_aim.multiplier", "星芒准星触发时的伤害倍率。", 1.8D, 1.0D, 100.0D),
			d("ranged.comet_fletching.velocity_percent", "箭矢的速度加成（%）。", 15.0D, 0.0D, 100.0D),
			d("ranged.starlight_dew.heal_flat", "每次触发的固定治疗（点）。", 1.0D, 0.0D, 20.0D),
			d("ranged.starlight_dew.heal_percent", "每次触发的额外治疗，占最大生命的比例（%）。", 2.0D, 0.0D, 100.0D),
			d("ranged.starlight_dew.heal_max", "每次触发的治疗上限（点）。", 4.0D, 0.0D, 20.0D),
			d("ranged.breach_star_arrow.armor_reduction_points", "降低目标的护甲减伤率（百分点）。", 6.0D, 0.0D, 100.0D),
			d("ranged.shield_render_arrow.bonus_percent", "命中卓越者或带传奇抗性标记目标时的增伤（%）。", 60.0D, 0.0D, 1000.0D),
			d("ranged.arcane_arrow.magic_percent", "按命中伤害计算的额外魔法伤害（%）。", 20.0D, 0.0D, 1000.0D),
			d("ranged.void_quiver.lifesteal_percent", "命中伤害转为治疗的比例（%）。", 30.0D, 0.0D, 100.0D),
			d("ranged.starfall_cycle_arrow.magic_percent", "按命中伤害计算的额外魔法伤害（%）。", 75.0D, 0.0D, 1000.0D),
			d("ranged.terminal_star_shot.chance_percent", "词条的触发概率（%）。", 7.5D, 0.0D, 100.0D),
			d("ranged.terminal_star_shot.multiplier", "终末星陨触发时的独立伤害倍率。", 11.0D, 1.0D, 100.0D),
			d("ranged.abyssal_hunt_arrow.damage_per_stack_percent", "追猎每层提供的增伤（%）。", 15.0D,
					0.0D, 100.0D)
	);

	public static final List<IntDef> INT_VALUES = List.of(
			i("armor.basic_stack_limit", "可叠加的基础护甲词条份数上限（层）。", 2, 1, 4),
			i("armor.steady_heart.duration_ticks", "效果持续时间（刻）。", 80, 1, 72000),
			i("armor.steady_heart.cooldown_ticks", "词条冷却（刻）。", 200, 1, 72000),
			i("armor.last_light.guard_ticks", "保命效果的锁血时长（刻）。", 40, 1, 72000),
			i("armor.last_light.cooldown_ticks", "词条冷却（刻）。", 3600, 1, 72000),
			i("armor.phase_anchor.cooldown_ticks", "词条冷却（刻）。", 400, 1, 72000),
			i("melee.starfire_cycle.hits", "触发额外魔法伤害所需的命中次数（次）。", 4, 1, 100),
			i("melee.abyssal_pursuit.max_stacks", "追猎层数上限（层）。", 5, 1, 100),
			i("melee.abyssal_pursuit.reset_ticks", "追猎层数的重置时间（刻）。", 60, 1, 72000),
			i("ranged.comet_fletching.pierce_bonus", "额外穿透等级（级）。", 1, 0, 20),
			i("ranged.starlight_dew.cooldown_ticks", "词条冷却（刻）。", 40, 1, 72000),
			i("ranged.starfall_cycle_arrow.hits", "触发额外魔法伤害所需的命中次数（次）。", 3, 1, 100),
			i("ranged.abyssal_hunt_arrow.max_stacks", "追猎层数上限（层）。", 5, 1, 100),
			i("ranged.abyssal_hunt_arrow.reset_ticks", "追猎层数的重置时间（刻）。", 100, 1, 72000)
	);

	private StarPrismConfigDefinitions() {
	}

	private static DoubleDef d(String key, String comment, double defaultValue, double min, double max) {
		return new DoubleDef(key, comment, defaultValue, min, max);
	}

	private static IntDef i(String key, String comment, int defaultValue, int min, int max) {
		return new IntDef(key, comment, defaultValue, min, max);
	}
}
