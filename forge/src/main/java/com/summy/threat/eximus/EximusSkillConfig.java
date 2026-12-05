package com.summy.threat.eximus;

import com.summy.threat.scaling.SkillConfigValues;
import net.minecraftforge.common.ForgeConfigSpec;

/** 卓越原型的自然抽取权重与服务端结算设置。 */
public final class EximusSkillConfig {
	private static final SkillConfigValues VALUES = new SkillConfigValues();

	private EximusSkillConfig() {
	}

	public static void define(ForgeConfigSpec.Builder builder) {
		builder.comment("卓越者专用原型。").push("archetypes");
		builder.comment("烈焰。").push("flame");
		VALUES.define(builder, "flame", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "flame", "damage_base", "TL20 基础伤害（点）。", 70.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "flame", "cooldown_ticks", "两次起手的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "flame", "radius", "火墙扩张的最大半径（格）。", 10.0D, 0.25D, 32.0D);
		VALUES.define(builder, "flame", "windup_ticks", "火墙预警时间（刻）。", 20, 1, 200);
		VALUES.define(builder, "flame", "expansion_ticks", "火墙从中心扩张到边缘的时长（刻）。", 30, 1, 200);
		VALUES.define(builder, "flame", "wave_half_width", "火墙伤害带的半宽（格）。", 0.75D, 0.1D, 4.0D);
		VALUES.define(builder, "flame", "burn_seconds", "命中后的燃烧时长（秒）。", 4, 0, 120);
		VALUES.define(builder, "flame", "push_strength", "命中时的水平击退速度（格/刻）。", 1.2D, 0.0D, 4.0D);
		VALUES.define(builder, "flame", "lift_strength", "命中时的垂直击退速度（格/刻）。", 0.3D, 0.0D, 4.0D);
		builder.pop();
		builder.comment("冰霜。").push("frost");
		VALUES.define(builder, "frost", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "frost", "windup_ticks", "冰场初始预警时间（刻）。", 20, 1, 200);
		VALUES.define(builder, "frost", "shield_radius", "给予冰盾的范围（格）。", 8.0D, 0.25D, 32.0D);
		VALUES.define(builder, "frost", "shield_delay_ticks", "目标入场后获得护盾的等待时间（刻）。", 16, 0, 1200);
		VALUES.define(builder, "frost", "shield_ratio", "冰盾占目标最大生命的比例（0.25 = 25%）。", 0.25D, 0.0D, 10.0D);
		VALUES.define(builder, "frost", "shield_reduction", "持有冰盾时的伤害减免（0.5 = 50%）。", 0.5D, 0.0D, 1.0D);
		VALUES.define(builder, "frost", "radius", "减速光环的半径（格）。", 3.0D, 0.25D, 32.0D);
		VALUES.define(builder, "frost", "slow_duration_ticks", "每次刷新减速的时长（刻）。", 20, 1, 200);
		VALUES.define(builder, "frost", "movement_slow_ratio", "光环降低的移动速度比例（0.5 = 50%）。", 0.5D, 0.0D, 1.0D);
		VALUES.define(builder, "frost", "attack_slow_ratio", "光环降低的攻击速度比例（0.5 = 50%）。", 0.5D, 0.0D, 1.0D);
		builder.pop();
		builder.comment("剧毒。").push("poison");
		VALUES.define(builder, "poison", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "poison", "damage_base", "TL20 每次结算的基础伤害（点）。", 9.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "poison", "radius", "毒雾的伤害半径（格）。", 3.0D, 0.25D, 32.0D);
		VALUES.define(builder, "poison", "hit_interval_ticks", "两次毒雾结算的间隔（刻）。", 20, 1, 1200);
		builder.pop();
		builder.comment("电涌。").push("storm");
		VALUES.define(builder, "storm", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "storm", "damage_base", "TL20 每波落雷的基础伤害（点）。", 40.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "storm", "cooldown_ticks", "两次落雷起手的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "storm", "target_range", "落雷锁定及随机落点的范围（格）。", 14.0D, 0.25D, 48.0D);
		VALUES.define(builder, "storm", "radius", "每处落雷的伤害半径（格）。", 3.0D, 0.25D, 32.0D);
		VALUES.define(builder, "storm", "lock_slots", "每波落雷的落点数（个）。", 3, 1, 12);
		VALUES.define(builder, "storm", "track_ticks", "落点跟随目标的时长（刻）。", 60, 1, 200);
		VALUES.define(builder, "storm", "windup_ticks", "落点固定后到首波落雷的时长（刻）。", 20, 1, 200);
		VALUES.define(builder, "storm", "wave_interval_ticks", "两波落雷之间的间隔（刻）。", 20, 10, 200);
		VALUES.define(builder, "storm", "wave_count", "每次施法的落雷波数（次）。", 3, 1, 12);
		VALUES.define(builder, "storm", "sprint_ticks", "每次电涌冲刺的时长（刻）。", 40, 0, 200);
		VALUES.define(builder, "storm", "sprint_rest_ticks", "两次电涌冲刺之间的休息时间（刻）。", 80, 0, 1200);
		VALUES.define(builder, "storm", "sprint_speed_multiplier", "电涌冲刺的移速倍率（倍）。", 4.0D, 1.0D, 10.0D);
		builder.pop();
		builder.comment("震荡。").push("shock");
		VALUES.define(builder, "shock", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "shock", "damage_base", "TL20 每根冲击柱的基础伤害（点）。", 30.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "shock", "cooldown_ticks", "两次起手的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "shock", "range", "震荡路线长度，也是起手索敌距离（格）。", 14.0D, 0.25D, 48.0D);
		VALUES.define(builder, "shock", "radius", "每根冲击柱的伤害半径（格）。", 1.3D, 0.25D, 16.0D);
		VALUES.define(builder, "shock", "windup_ticks", "整条路径的预警时间（刻）。", 20, 1, 200);
		VALUES.define(builder, "shock", "column_count", "冲击柱的数量（个）。", 8, 1, 16);
		VALUES.define(builder, "shock", "column_interval_ticks", "相邻冲击柱依次启动的间隔（刻）。", 4, 1, 40);
		VALUES.define(builder, "shock", "column_windup_ticks", "单根冲击柱爆发前的预警时间（刻）。", 8, 1, 100);
		VALUES.define(builder, "shock", "column_active_ticks", "单根冲击柱爆发后的伤害窗口（刻）。", 12, 1, 100);
		VALUES.define(builder, "shock", "push_strength", "冲击柱的水平击退速度（格/刻）。", 1.0D, 0.0D, 4.0D);
		VALUES.define(builder, "shock", "lift_strength", "冲击柱的垂直击退速度（格/刻）。", 0.25D, 0.0D, 4.0D);
		builder.pop();
		builder.comment("守护。").push("guardian");
		VALUES.define(builder, "guardian", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "guardian", "radius", "守护者提供分伤的最大距离（格）。", 8.0D, 0.25D, 48.0D);
		VALUES.define(builder, "guardian", "transfer_ratio", "转移给守护者的伤害比例（0.9 = 90%）。", 0.9D, 0.0D, 1.0D);
		VALUES.define(builder, "guardian", "damage_reduction", "守护者自己承伤时的减伤（0.4 = 40%）。", 0.4D, 0.0D, 1.0D);
		builder.pop();
		builder.comment("吸血。").push("vampire");
		VALUES.define(builder, "vampire", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "vampire", "damage_base", "TL20 每次结算的基础伤害（点）。", 18.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "vampire", "cooldown_ticks", "两次布置云团的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "vampire", "target_range", "选择云团中心的范围（格）。", 12.0D, 0.25D, 48.0D);
		VALUES.define(builder, "vampire", "radius", "单个吸血云的伤害半径（格）。", 3.0D, 0.25D, 32.0D);
		VALUES.define(builder, "vampire", "windup_ticks", "云团开始生效前的预警时间（刻）。", 30, 1, 200);
		VALUES.define(builder, "vampire", "duration_ticks", "预警结束后云团的生效时长（刻）。", 200, 1, 1200);
		VALUES.define(builder, "vampire", "cloud_count", "每次布置的云团数量（个）。", 3, 1, 8);
		VALUES.define(builder, "vampire", "heal_percent", "每次命中回复自身最大生命的比例（%）。", 5.0D, 0.0D, 100.0D);
		VALUES.define(builder, "vampire", "movement_slow_ratio", "命中目标的移速降低比例（0.15 = 15%）。", 0.15D, 0.0D, 1.0D);
		VALUES.define(builder, "vampire", "slow_duration_ticks", "命中后减速的时长（刻）。", 30, 1, 200);
		VALUES.define(builder, "vampire", "hit_interval_ticks", "云团伤害结算间隔（刻）。多团重叠时同一目标仍受间隔限制。", 20, 1, 200);
		builder.pop();
		builder.comment("磁力。").push("magnet");
		VALUES.define(builder, "magnet", "weight", "自然抽取权重。0 不参与自然抽取。", 1, 0, 100);
		VALUES.define(builder, "magnet", "damage_base", "TL20 每次结算的基础伤害（点）。", 15.0D, 0.0D, 10000.0D);
		VALUES.define(builder, "magnet", "cooldown_ticks", "两次布置云团的最短间隔（刻）。", 160, 0, 12000);
		VALUES.define(builder, "magnet", "target_range", "选择云团中心的范围（格）。", 12.0D, 0.25D, 48.0D);
		VALUES.define(builder, "magnet", "radius", "单个磁力云的伤害与牵引半径（格）。", 3.0D, 0.25D, 32.0D);
		VALUES.define(builder, "magnet", "windup_ticks", "云团开始生效前的预警时间（刻）。", 30, 1, 200);
		VALUES.define(builder, "magnet", "duration_ticks", "预警结束后云团的生效时长（刻）。", 200, 1, 1200);
		VALUES.define(builder, "magnet", "cloud_count", "每次布置的云团数量（个）。", 3, 1, 8);
		VALUES.define(builder, "magnet", "pull_strength", "无击退抗性目标的牵引速度（格/刻）。", 0.25D, 0.0D, 4.0D);
		VALUES.define(builder, "magnet", "hit_interval_ticks", "云团伤害结算间隔（刻）。多团重叠时同一目标仍受间隔限制。", 20, 1, 200);
		builder.pop();
		builder.pop();
	}

	static int weight(EximusArchetype archetype) {
		return archetype.builtIn() ? intValue(archetype.id(), "weight") : archetype.weight();
	}

	static int intValue(String id, String key) {
		return (int) VALUES.number(id, key);
	}

	static double doubleValue(String id, String key) {
		return VALUES.number(id, key);
	}
}
