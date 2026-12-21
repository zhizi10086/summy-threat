package com.summy.threat.ability;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 原生 TL 能力的自然权重与结算参数。 */
public final class TlSkillConfig {
	private static final Map<AbilityId, ForgeConfigSpec.IntValue> WEIGHTS = new LinkedHashMap<>();
	static ForgeConfigSpec.DoubleValue SWIFT_SPEED_BONUS;
	static ForgeConfigSpec.DoubleValue TOUGHNESS_DAMAGE_REDUCTION;
	static ForgeConfigSpec.DoubleValue STRENGTH_ATTACK_BONUS;
	static ForgeConfigSpec.DoubleValue STRENGTH_ATTACK_BONUS_PER_TL;
	static ForgeConfigSpec.DoubleValue FRENZY_HEALTH_THRESHOLD;
	static ForgeConfigSpec.DoubleValue FRENZY_ATTACK_BONUS;
	static ForgeConfigSpec.DoubleValue THICK_HIDE_PROJECTILE_REDUCTION;
	static ForgeConfigSpec.DoubleValue LIFESTEAL_DAMAGE_HEAL_RATIO;
	static ForgeConfigSpec.DoubleValue LIFESTEAL_MIN_HEALTH_HEAL_RATIO;
	static ForgeConfigSpec.DoubleValue THORNS_DAMAGE_RATIO;
	static ForgeConfigSpec.IntValue THORNS_COOLDOWN_TICKS;
	static ForgeConfigSpec.DoubleValue EMBER_DAMAGE_RATIO;
	static ForgeConfigSpec.IntValue NECRO_REINFORCEMENT_UNLOCK_TL;
	static ForgeConfigSpec.DoubleValue NECRO_REINFORCEMENT_BASE_CHANCE;
	static ForgeConfigSpec.DoubleValue NECRO_REINFORCEMENT_CHANCE_PER_TL;
	static ForgeConfigSpec.DoubleValue NECRO_REINFORCEMENT_MAX_CHANCE;
	static ForgeConfigSpec.IntValue NECRO_REINFORCEMENT_MAX_SUMMONS;
	static ForgeConfigSpec.DoubleValue NECRO_REINFORCEMENT_RADIUS;
	static ForgeConfigSpec.DoubleValue DEATH_BURST_DAMAGE_RATIO;
	static ForgeConfigSpec.DoubleValue DEATH_BURST_PLAYER_DAMAGE_CAP;
	static ForgeConfigSpec.DoubleValue DEATH_BURST_RADIUS;
	static ForgeConfigSpec.DoubleValue PHASE_HEALTH_THRESHOLD;
	static ForgeConfigSpec.IntValue PHASE_DURATION_TICKS;
	static ForgeConfigSpec.IntValue PHASE_COOLDOWN_TICKS;

	private TlSkillConfig() { }

	public record SharedSettings(ForgeConfigSpec.DoubleValue regeneration, ForgeConfigSpec.DoubleValue reducedRegeneration,
			ForgeConfigSpec.ConfigValue<List<? extends String>> reducedEntities,
			ForgeConfigSpec.DoubleValue corrosionPercent, ForgeConfigSpec.IntValue corrosionStacks,
			ForgeConfigSpec.IntValue corrosionSeconds) {}

	public static SharedSettings define(ForgeConfigSpec.Builder builder, List<String> reducedIds) {
		builder.push("swift");
		WEIGHTS.put(AbilityId.SWIFT, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		SWIFT_SPEED_BONUS = builder.comment("移速加成（0.1 = 10%）。").defineInRange("speed_bonus", 0.15D, 0.0D, 4.0D);
		builder.pop();
		builder.push("toughness");
		WEIGHTS.put(AbilityId.TOUGHNESS, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		TOUGHNESS_DAMAGE_REDUCTION = builder.comment("受到的伤害减免（0.1 = 10%）。").defineInRange("damage_reduction", 0.1D, 0.0D, 1.0D);
		builder.pop();
		builder.push("regeneration");
		WEIGHTS.put(AbilityId.REGENERATION, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		var regeneration = builder.comment("每秒恢复的最大生命比例（%）。")
				.defineInRange("regeneration_percent_per_second", 1.0D, 0.0D, 100.0D);
		var reducedRegeneration = builder.comment("低恢复名单内的生物每秒恢复的最大生命比例（%）。")
				.defineInRange("reduced_regeneration_percent_per_second", 0.25D, 0.0D, 100.0D);
		var reducedEntities = builder.comment("使用低恢复比例的实体 ID。")
				.defineListAllowEmpty("reduced_regeneration_entity_ids", reducedIds, element -> element instanceof String);
		builder.pop();
		builder.push("strength");
		WEIGHTS.put(AbilityId.STRENGTH, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		STRENGTH_ATTACK_BONUS = builder.comment("攻击基础加成（0.1 = 10%）。").defineInRange("attack_bonus", 0.1D, 0.0D, 4.0D);
		STRENGTH_ATTACK_BONUS_PER_TL = builder.comment("每级 TL 另加的攻击比例（0.01 = 1%）。").defineInRange("attack_bonus_per_tl", 0.01D, 0.0D, 1.0D);
		builder.pop();
		builder.push("fireproof");
		WEIGHTS.put(AbilityId.FIREPROOF, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		builder.pop();
		builder.push("frenzy");
		WEIGHTS.put(AbilityId.FRENZY, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		FRENZY_HEALTH_THRESHOLD = builder.comment("生命低于此比例时狂怒（0.4 = 40%）。").defineInRange("health_threshold", 0.4D, 0.0D, 1.0D);
		FRENZY_ATTACK_BONUS = builder.comment("狂怒攻击加成（0.3 = 30%）。").defineInRange("attack_bonus", 0.3D, 0.0D, 4.0D);
		builder.pop();
		builder.push("thick_hide");
		WEIGHTS.put(AbilityId.THICK_HIDE, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		THICK_HIDE_PROJECTILE_REDUCTION = builder.comment("投射物伤害减免（0.3 = 30%）。").defineInRange("projectile_reduction", 0.3D, 0.0D, 1.0D);
		builder.pop();
		builder.push("lifesteal");
		WEIGHTS.put(AbilityId.LIFESTEAL, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		LIFESTEAL_DAMAGE_HEAL_RATIO = builder.comment("按名义伤害回复的比例（0.15 = 15%）。").defineInRange("damage_heal_ratio", 0.15D, 0.0D, 10.0D);
		LIFESTEAL_MIN_HEALTH_HEAL_RATIO = builder.comment("每次最少回复的最大生命比例（0.005 = 0.5%）。").defineInRange("min_health_heal_ratio", 0.005D, 0.0D, 1.0D);
		builder.pop();
		builder.push("thorns");
		WEIGHTS.put(AbilityId.THORNS, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		THORNS_DAMAGE_RATIO = builder.comment("TL20 反伤占名义承伤的比例（0.1 = 10%）。").defineInRange("damage_ratio", 0.1D, 0.0D, 10.0D);
		THORNS_COOLDOWN_TICKS = builder.comment("同一攻击者触发反伤的间隔（刻）。").defineInRange("cooldown_ticks", 5, 0, 12000);
		builder.pop();
		builder.push("ember");
		WEIGHTS.put(AbilityId.EMBER, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		EMBER_DAMAGE_RATIO = builder.comment("追加火焰伤害占名义伤害的比例（0.1 = 10%）。").defineInRange("damage_ratio", 0.1D, 0.0D, 10.0D);
		builder.pop();
		builder.push("necro_reinforcement");
		WEIGHTS.put(AbilityId.NECRO_REINFORCEMENT, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		NECRO_REINFORCEMENT_UNLOCK_TL = builder.comment("自然抽取与触发的最低 TL（级）。").defineInRange("unlock_tl", 16, 0, com.summy.threat.scaling.ThreatLevelTables.LIMIT);
		NECRO_REINFORCEMENT_BASE_CHANCE = builder.comment("达到最低 TL 时的召唤概率（0.05 = 5%）。").defineInRange("base_chance", 0.05D, 0.0D, 1.0D);
		NECRO_REINFORCEMENT_CHANCE_PER_TL = builder.comment("每高一级 TL 增加的概率（0.02 = 2%）。").defineInRange("chance_per_tl", 0.02D, 0.0D, 1.0D);
		NECRO_REINFORCEMENT_MAX_CHANCE = builder.comment("召唤概率上限（0.6 = 60%）。").defineInRange("max_chance", 0.6D, 0.0D, 1.0D);
		NECRO_REINFORCEMENT_MAX_SUMMONS = builder.comment("同一施法者可同时维持的援军（个）。").defineInRange("max_summons", 2, 0, 16);
		NECRO_REINFORCEMENT_RADIUS = builder.comment("安定召唤点距施法者的水平半径（格）。").defineInRange("radius", 8.0D, 0.25D, 32.0D);
		builder.pop();
		builder.push("corrosion");
		WEIGHTS.put(AbilityId.CORROSION, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		var corrosionPercent = builder.comment("每层削减的护甲比例（%）。多层相加；普通腐蚀、首领破甲和 API 共用。")
				.defineInRange("corrosion_per_stack_percent", 10.0D, 0.0D, 100.0D);
		var corrosionStacks = builder.comment("腐蚀的叠加上限（层）。")
				.defineInRange("corrosion_max_stacks", 3, 1, 10);
		var corrosionSeconds = builder.comment("每层腐蚀的持续时间（秒）。")
				.defineInRange("corrosion_duration_seconds", 6, 1, 60);
		builder.pop();
		builder.push("death_burst");
		WEIGHTS.put(AbilityId.DEATH_BURST, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		DEATH_BURST_DAMAGE_RATIO = builder.comment("伤害占施法者最大生命的比例（1 = 100%）。").defineInRange("damage_ratio", 1.0D, 0.0D, 10.0D);
		DEATH_BURST_PLAYER_DAMAGE_CAP = builder.comment("难度缩放后、减伤前的单次上限，按玩家最大生命计算（0.85 = 85%）。").defineInRange("player_damage_cap", 0.85D, 0.0D, 10.0D);
		DEATH_BURST_RADIUS = builder.comment("死亡 20 刻后按脚下圆形范围爆发，尸体上下各延伸 3 格。水平半径（格）。").defineInRange("horizontal_radius", 3.75D, 0.25D, 16.0D);
		builder.pop();
		builder.push("phase");
		WEIGHTS.put(AbilityId.PHASE, builder.comment("自然抽取权重。0 不参与自然抽取。").defineInRange("weight", 1, 0, 100));
		PHASE_HEALTH_THRESHOLD = builder.comment("生命低于此比例时进入相位（0.25 = 25%）。").defineInRange("health_threshold", 0.25D, 0.0D, 1.0D);
		PHASE_DURATION_TICKS = builder.comment("相位隐身持续时间（刻）。").defineInRange("duration_ticks", 30, 0, 12000);
		PHASE_COOLDOWN_TICKS = builder.comment("相位冷却（刻）。").defineInRange("cooldown_ticks", 400, 0, 12000);
		builder.pop();
		return new SharedSettings(regeneration, reducedRegeneration, reducedEntities, corrosionPercent, corrosionStacks, corrosionSeconds);
	}

	static int weight(AbilityId id) {
		var configured = WEIGHTS.get(id);
		return configured == null ? id.weight() : number(configured);
	}

	static int necroUnlockTl() {
		return com.summy.threat.Config.SPEC.isLoaded() ? NECRO_REINFORCEMENT_UNLOCK_TL.get() : 16;
	}

	static <T> T number(ForgeConfigSpec.ConfigValue<T> value) {
		return com.summy.threat.Config.SPEC.isLoaded() ? value.get() : value.getDefault();
	}
}
