package com.summy.threat;

import com.summy.threat.ability.TlSkillConfig;
import com.summy.threat.eximus.EximusSkillConfig;
import com.summy.threat.leader.LeaderSkillConfig;
import com.summy.threat.legendary.LegendaryActionConfig;
import com.summy.threat.equipment.StarPrismAffixes;
import com.summy.threat.equipment.StarPrismConfigDefinitions;
import com.summy.threat.scaling.ThreatLevelTables;
import com.summy.threat.reward.ThreatRewardRules;
import net.minecraftforge.common.ForgeConfigSpec;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

/**
 * 模组配置（Forge 原生 SERVER 档）。
 *
 * <p>内容分组：
 * <ul>
 *     <li>{@code attribute_caps}：把被硬编码封顶的属性上限抬起来；下界刻意钉在原版上限上，
 *         配合 {@code AttributeCaps} 里的 {@code Math.max} 形成"只抬不压"的双保险。</li>
 *     <li>{@code damage_reduction}：自定义护甲减伤公式的常量（口径见 docs/护甲公式计算.txt）。</li>
 *     <li>{@code player_armor}：玩家护甲重填总开关（逐件数值在 PlayerArmorRefill 里以常量保存）。</li>
	 *     <li>数值表：普通单位公式表、怪物护甲/韧性表、共享生命/攻击基准、卓越额外生命及法抗表，
	 *         均按 TL0～20 声明独立服务端配置项；区域首领与 Boss 继续使用原有独立锚点。</li>
 *     <li>{@code environment_tier}：生态分档（两维系数 r_hp / r_atk，见交接文档 §5.0）。</li>
 *     <li>{@code threat_level}??????????????? TL?</li>
 * </ul>
 *
 * <p>SERVER 档写在存档的 {@code serverconfig/summy_threat-server.toml}，Forge 会把服务端的值
 * 自动同步给客户端。
 */
public final class Config {
	private static final Map<String, ForgeConfigSpec.DoubleValue> BOSS_REACH = new LinkedHashMap<>();
	public static final ForgeConfigSpec.DoubleValue BOSS_CHAIN_FIRST_RANGE;
	public static final ForgeConfigSpec.IntValue BOSS_CHAIN_MAX_HITS;
	private static final Map<List<String>, Double> PRECISE_CURVE_DEFAULTS = new LinkedHashMap<>();
	// ================= 属性上限 =================
	/** 总开关：关闭时把上限写回原版值（运行期可逆） */
	public static final ForgeConfigSpec.BooleanValue ENABLE_ATTRIBUTE_CAP_OVERRIDE;
	/** generic.armor 的新上限 */
	public static final ForgeConfigSpec.DoubleValue ARMOR_MAX_VALUE;
	/** generic.armor_toughness 的新上限 */
	public static final ForgeConfigSpec.DoubleValue ARMOR_TOUGHNESS_MAX_VALUE;
	/** generic.max_health 的新上限 */
	public static final ForgeConfigSpec.DoubleValue MAX_HEALTH_MAX_VALUE;

	// ================= 减伤公式 =================
	/** 是否用本模组的公式替换原版护甲减伤那一步 */
	public static final ForgeConfigSpec.BooleanValue ENABLE_CUSTOM_ARMOR_FORMULA;
	/** 协同除数 C：EA = A + (A*T)/C */
	public static final ForgeConfigSpec.DoubleValue SYNERGY_DIVISOR;
	/** 玩家侧曲率 K：减伤 = EA/(EA+K) */
	public static final ForgeConfigSpec.DoubleValue PLAYER_K;
	/** 玩家侧减伤上限 */
	public static final ForgeConfigSpec.DoubleValue PLAYER_MAX;
	/** 玩家侧减伤下限（默认 0，仅作负值保护） */
	public static final ForgeConfigSpec.DoubleValue PLAYER_MIN;
	/** 怪物侧减伤上限 */
	public static final ForgeConfigSpec.DoubleValue MONSTER_MAX;
	/** 怪物侧参与减伤计算的有效 EA 上限（属性本身不受这个限制） */
	public static final ForgeConfigSpec.DoubleValue MONSTER_EFFECTIVE_EA_CAP;
	/** TL 腐蚀每层削减的后台护甲百分比 */
	public static final ForgeConfigSpec.DoubleValue CORROSION_PER_STACK_PERCENT;
	/** TL 腐蚀最大层数 */
	public static final ForgeConfigSpec.IntValue CORROSION_MAX_STACKS;
	/** TL 腐蚀持续时间（秒） */
	public static final ForgeConfigSpec.IntValue CORROSION_DURATION_SECONDS;

	// ================= 玩家护甲重填 =================
	/** 是否按交接文档 §3.1 的逐件表重写原版护甲件（皮革 ~ 下界合金基础） */
	public static final ForgeConfigSpec.BooleanValue ENABLE_PLAYER_ARMOR_REFILL;

	// ================= 数值表（索引 = TL） =================
	/** 共享生命基准 M(TL)，供卓越者、首领与 Boss 的既有曲线使用。 */
	public static final ForgeConfigSpec.DoubleValue[] HEALTH_MULTIPLIER_PER_TL = new ForgeConfigSpec.DoubleValue[21];
	/** 共享攻击基准 A(TL)，供首领、Boss 与相对攻击倍率的既有曲线使用。 */
	public static final ForgeConfigSpec.DoubleValue[] ATTACK_MULTIPLIER_PER_TL = new ForgeConfigSpec.DoubleValue[21];
	/** 普通单位生命 A 曲线；逐档配置覆盖内置公式默认值。 */
	public static final ForgeConfigSpec.DoubleValue[] NORMAL_HEALTH_MULTIPLIER_PER_TL;
	/** 普通单位攻击曲线；逐档配置覆盖内置公式默认值。 */
	public static final ForgeConfigSpec.DoubleValue[] NORMAL_ATTACK_MULTIPLIER_PER_TL;
	/** 普通与卓越单位共用的护甲、韧性目标值；逐档配置覆盖内置公式默认值。 */
	public static final ForgeConfigSpec.DoubleValue[] MONSTER_ARMOR_PER_TL;
	public static final ForgeConfigSpec.DoubleValue[] MONSTER_TOUGHNESS_PER_TL;
	/** 卓越者额外生命倍率 E(TL) */
	public static final ForgeConfigSpec.DoubleValue[] EXIMUS_HEALTH_MULTIPLIER_PER_TL;

	/** 卓越者：护甲加成（加法） */
	public static final ForgeConfigSpec.DoubleValue EXIMUS_ARMOR_BONUS;
	/** 卓越者：韧性加成（加法） */
	public static final ForgeConfigSpec.DoubleValue EXIMUS_TOUGHNESS_BONUS;
	/** 卓越者：攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue EXIMUS_DAMAGE_MULTIPLIER;
	/** 卓越者：移速加成（比例） */
	public static final ForgeConfigSpec.DoubleValue EXIMUS_SPEED_BONUS;
	/** 卓越者：卓越护盾在 TL20 时占最大生命的比例（等级曲线 f1 归一化） */
	public static final ForgeConfigSpec.DoubleValue EXIMUS_SHIELD_TL20_RATIO;
	public static final ForgeConfigSpec.DoubleValue EXIMUS_SHIELD_TL20_RATIO_SE;
	/** 卓越者：自然生成概率 */
	public static final ForgeConfigSpec.DoubleValue EXIMUS_NATURAL_SPAWN_CHANCE;

	/** 区域首领：领袖僵尸生命固定倍率 */
	public static final ForgeConfigSpec.DoubleValue LEADER_ZOMBIE_MULTIPLIER;
	/** 区域首领：猪灵蛮兵生命固定倍率 */
	public static final ForgeConfigSpec.DoubleValue LEADER_PIGLIN_BRUTE_MULTIPLIER;
	/** 区域首领：远古守卫者生命固定倍率 */
	public static final ForgeConfigSpec.DoubleValue LEADER_ELDER_GUARDIAN_MULTIPLIER;
	/** 区域首领：领袖僵尸攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue LEADER_ZOMBIE_ATTACK;
	/** 区域首领：猪灵蛮兵攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue LEADER_PIGLIN_BRUTE_ATTACK;
	/** 区域首领：远古守卫者攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue LEADER_ELDER_GUARDIAN_ATTACK;
	/** 区域首领 PCF 缩放：基数 */
	public static final ForgeConfigSpec.DoubleValue LEADER_PCF_BASE_FACTOR;
	/** 区域首领 PCF 缩放：除数 */
	public static final ForgeConfigSpec.DoubleValue LEADER_PCF_SCALE_DIVISOR;

	/** Boss：监守者生命固定倍率 */
	public static final ForgeConfigSpec.DoubleValue BOSS_WARDEN_MULTIPLIER;
	/** Boss：末影龙生命固定倍率 */
	public static final ForgeConfigSpec.DoubleValue BOSS_ENDER_DRAGON_MULTIPLIER;
	/** Boss：凋灵生命固定倍率 */
	public static final ForgeConfigSpec.DoubleValue BOSS_WITHER_MULTIPLIER;
	/** Boss：监守者攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue BOSS_WARDEN_ATTACK;
	/** Boss：末影龙攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue BOSS_ENDER_DRAGON_ATTACK;
	/** Boss：凋灵攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue BOSS_WITHER_ATTACK;
	/** 是否自动把 player_challenge_factor.mod_boss_ids 中的实体识别为 Mod Boss */
	public static final ForgeConfigSpec.BooleanValue AUTO_CALCULATE_MOD_BOSS;
	/** 未单独配置攻击锚点的 Mod Boss 在 TL20 使用的默认攻击倍率 */
	public static final ForgeConfigSpec.DoubleValue DEFAULT_MOD_BOSS_ATTACK;
	public static final ForgeConfigSpec.BooleanValue CATACLYSM_INTAKE_ENABLED;
	public static final ForgeConfigSpec.DoubleValue CATACLYSM_HEALTH, CATACLYSM_PEAK;
	public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CATACLYSM_OVERRIDES;

	/** 生态档位模式；FREE 为手动自由档，AUTO 在无三件套时仍落到 NONE。 */
	public enum TierMode { AUTO, NONE, SR, SE, SR_APOCRYPHA, SE_SR, FULL, FREE }

	/** 生态档位：auto = 自动检测三件套，其余为强制档 */
	public static final ForgeConfigSpec.EnumValue<TierMode> ENVIRONMENT_TIER_MODE;
	/** 档位系数（r_hp / r_atk） */
	public static final ForgeConfigSpec.DoubleValue HP_SCALE_SR;
	public static final ForgeConfigSpec.DoubleValue ATK_SCALE_SR;
	public static final ForgeConfigSpec.DoubleValue HP_SCALE_SE;
	public static final ForgeConfigSpec.DoubleValue ATK_SCALE_SE;
	public static final ForgeConfigSpec.DoubleValue HP_SCALE_SR_APOCRYPHA;
	public static final ForgeConfigSpec.DoubleValue ATK_SCALE_SR_APOCRYPHA;
	public static final ForgeConfigSpec.DoubleValue HP_SCALE_SE_SR;
	public static final ForgeConfigSpec.DoubleValue ATK_SCALE_SE_SR;
	public static final ForgeConfigSpec.DoubleValue HP_SCALE_FULL;
	public static final ForgeConfigSpec.DoubleValue ATK_SCALE_FULL;
	/** 自由档：由玩家自行填写，允许 0~2 以适配其它模组的战力。 */
	public static final ForgeConfigSpec.DoubleValue HP_SCALE_FREE;
	public static final ForgeConfigSpec.DoubleValue ATK_SCALE_FREE;

	/** 调试：全局 TL（-2 = 完全关闭；-1 = 自动 PCF/CDF；0~20 = 手动覆盖） */
	public static final ForgeConfigSpec.IntValue SCALING_GLOBAL_TL;

	// ================= PCF / CDF（v2.34） =================
	/** PCF 四项权重 */
	public static final ForgeConfigSpec.DoubleValue PCF_EQUIPMENT_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue PCF_EXPLORATION_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue PCF_RESOURCE_WEIGHT;
	/** PCF 指数平滑系数 */
	public static final ForgeConfigSpec.DoubleValue PCF_SMOOTHING;
	/** 创世纪重置后的锁定天数与上限 */
	public static final ForgeConfigSpec.IntValue PCF_RESET_LOCK_DAYS;
	public static final ForgeConfigSpec.DoubleValue PCF_RESET_LOCK_CAP;
	/** 装备分细则 */
	public static final ForgeConfigSpec.DoubleValue PCF_ARMOR_PER_POINT;
	public static final ForgeConfigSpec.DoubleValue PCF_ARMOR_CAP;
	public static final ForgeConfigSpec.DoubleValue PCF_ATTACK_PER_POINT;
	public static final ForgeConfigSpec.DoubleValue PCF_ATTACK_CAP;
	public static final ForgeConfigSpec.DoubleValue PCF_ENCHANT_PER_LEVEL;
	public static final ForgeConfigSpec.DoubleValue PCF_ENCHANT_CAP;
	/** Boss 分细则 */
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_CAP;
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_SCORE_ENDER_DRAGON;
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_SCORE_WITHER;
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_SCORE_WARDEN;
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_SCORE_ELDER_GUARDIAN;
	public static final ForgeConfigSpec.DoubleValue PCF_BOSS_SCORE_MOD;
	/** 探索分细则 */
	public static final ForgeConfigSpec.DoubleValue PCF_NETHER_ENTRY_SCORE;
	public static final ForgeConfigSpec.DoubleValue PCF_END_ENTRY_SCORE;
	public static final ForgeConfigSpec.DoubleValue PCF_BIOME_PER_NEW;
	public static final ForgeConfigSpec.DoubleValue PCF_BIOME_CAP;
	/** 资源分细则 */
	public static final ForgeConfigSpec.DoubleValue PCF_DIAMOND_PER_UNIT;
	public static final ForgeConfigSpec.DoubleValue PCF_DIAMOND_CAP;
	public static final ForgeConfigSpec.DoubleValue PCF_DEBRIS_PER_UNIT;
	public static final ForgeConfigSpec.DoubleValue PCF_DEBRIS_CAP;
	public static final ForgeConfigSpec.DoubleValue PCF_MOD_MATERIAL_PER_UNIT;
	public static final ForgeConfigSpec.DoubleValue PCF_MOD_MATERIAL_CAP;
	public static final ForgeConfigSpec.IntValue PCF_DIAMOND_DIMINISH_1;
	public static final ForgeConfigSpec.IntValue PCF_DIAMOND_DIMINISH_2;
	public static final ForgeConfigSpec.IntValue PCF_BIOME_DIMINISH_1;
	public static final ForgeConfigSpec.IntValue PCF_BIOME_DIMINISH_2;
	/** A5 / A6 可编辑 ID 列表 */
	public static final ForgeConfigSpec.ConfigValue<List<? extends String>> PCF_MOD_BOSS_IDS;
	public static final ForgeConfigSpec.ConfigValue<List<? extends String>> PCF_MOD_MATERIAL_IDS;

	/** CDF 每秒上升、击杀加成、死亡惩罚与衰减 */
	public static final ForgeConfigSpec.DoubleValue CDF_RISE_RATE;
	public static final ForgeConfigSpec.DoubleValue CDF_KILL_RISE_BONUS;
	public static final ForgeConfigSpec.DoubleValue CDF_KILL_RISE_MAX_BONUS;
	public static final ForgeConfigSpec.DoubleValue CDF_DEATH_RISE_PENALTY;
	public static final ForgeConfigSpec.IntValue CDF_DEATH_PENALTY_DURATION;
	public static final ForgeConfigSpec.DoubleValue CDF_DECAY_RATE;
	public static final ForgeConfigSpec.DoubleValue CDF_DECAY_FLOOR_RATIO;
	public static final ForgeConfigSpec.DoubleValue CDF_LEGACY_CHUNK_INIT_RATIO;

	/** 多人 PCF 选取 */
	public static final ForgeConfigSpec.DoubleValue MULTIPLAYER_WEIGHTED_MIN_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue MULTIPLAYER_ELITE_HIGH_WEIGHT;
	public static final ForgeConfigSpec.IntValue MULTIPLAYER_PLAYER_DETECTION_RADIUS;

	/** 区域倍率与首领生成概率 */
	public static final ForgeConfigSpec.DoubleValue REGION_MULTIPLIER_SPAWN_PROTECTION;
	public static final ForgeConfigSpec.DoubleValue REGION_MULTIPLIER_NORMAL_BIOME;
	public static final ForgeConfigSpec.DoubleValue REGION_MULTIPLIER_NETHER_END;
	public static final ForgeConfigSpec.DoubleValue REGION_MULTIPLIER_STRUCTURE;
	public static final ForgeConfigSpec.DoubleValue REGION_MULTIPLIER_SPAWNER;
	public static final ForgeConfigSpec.DoubleValue LEADER_GENERAL_NATURAL_CHANCE;
	public static final ForgeConfigSpec.DoubleValue LEADER_MONUMENT_EXTRA_CHANCE;
	public static final ForgeConfigSpec.DoubleValue LEADER_BASTION_EXTRA_CHANCE;

	/** 卓越精华 / 星渊棱晶基础掉落。 */
	public static final ForgeConfigSpec.BooleanValue EQUIPMENT_DROPS_ENABLE;
	public static final ForgeConfigSpec.BooleanValue TL_REWARDS_ENABLED;
	public static final ForgeConfigSpec.BooleanValue BATTLE_ORB_MERGE_ENABLED;
	public static final ForgeConfigSpec.DoubleValue[] TL_MATERIAL_REWARD, TL_RARE_REWARD, TL_XP_REWARD;
	public static final ForgeConfigSpec.BooleanValue ECHO_REWARDS_ENABLED;
	public static final ForgeConfigSpec.IntValue ECHO_CREDIT_TL5, ECHO_CREDIT_TL10, ECHO_CREDIT_TL15, ECHO_CREDIT_TL20;
	public static final ForgeConfigSpec.IntValue ECHO_LEADER, ECHO_LEADER_HIGH, ECHO_BOSS, ECHO_BOSS_HIGH;
	public static final ForgeConfigSpec.BooleanValue EQUIPMENT_DROPS_REQUIRE_PLAYER_KILL;
	public static final ForgeConfigSpec.DoubleValue EXIMUS_ESSENCE_CHANCE_PERCENT;
	public static final ForgeConfigSpec.DoubleValue LEADER_ESSENCE_CHANCE_PERCENT;
	public static final ForgeConfigSpec.IntValue BOSS_ESSENCE_COUNT_LOW_TL;
	public static final ForgeConfigSpec.IntValue BOSS_ESSENCE_COUNT_HIGH_TL;
	public static final ForgeConfigSpec.DoubleValue BOSS_PRISM_CHANCE_LOW_TL_PERCENT;
	public static final ForgeConfigSpec.IntValue BOSS_PRISM_COUNT_HIGH_TL;
	public static final ForgeConfigSpec.IntValue BOSS_PRISM_TL_THRESHOLD;

	// ================= B15 卓越装备与星渊棱晶 =================
	public static final ForgeConfigSpec.BooleanValue EXIMUS_EQUIPMENT_ENABLED;
	public static final ForgeConfigSpec.IntValue EMERGENCY_MENDING_COOLDOWN_TICKS;
	public static final ForgeConfigSpec.DoubleValue EMERGENCY_MENDING_HEAL_PERCENT;
	public static final ForgeConfigSpec.DoubleValue EMERGENCY_MENDING_HEAL_MIN;
	public static final ForgeConfigSpec.DoubleValue EMERGENCY_MENDING_HEAL_MAX;
	public static final ForgeConfigSpec.DoubleValue SLOWNESS_GUARD_FLOOR_PERCENT;
	public static final ForgeConfigSpec.DoubleValue STAR_STRIDE_SPEED_PERCENT;
	public static final ForgeConfigSpec.DoubleValue STAR_STRIDE_STEP_HEIGHT;
	public static final ForgeConfigSpec.IntValue SHARED_MARK_DURATION_TICKS;
	public static final ForgeConfigSpec.DoubleValue SHARED_MARK_DAMAGE_PERCENT;
	public static final ForgeConfigSpec.IntValue ARMOR_DURABILITY_CAP_DIVISOR;
	public static final ForgeConfigSpec.IntValue ARMOR_DURABILITY_CAP_MIN;
	public static final ForgeConfigSpec.IntValue ARMOR_DURABILITY_CAP_MAX;

	public static final ForgeConfigSpec.BooleanValue STAR_PRISM_ENABLED;
	public static final ForgeConfigSpec.DoubleValue STAR_PRISM_STANDARD_TIER_I_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue STAR_PRISM_STANDARD_TIER_II_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue STAR_PRISM_STANDARD_TIER_III_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue STAR_PRISM_ADVANCED_TIER_I_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue STAR_PRISM_ADVANCED_TIER_II_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue STAR_PRISM_ADVANCED_TIER_III_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue[] STAR_PRISM_AFFIX_WEIGHTS =
			new ForgeConfigSpec.DoubleValue[StarPrismAffixes.all().size()];
	public static final ForgeConfigSpec.DoubleValue[] STAR_PRISM_DOUBLE_VALUES =
			new ForgeConfigSpec.DoubleValue[StarPrismConfigDefinitions.DOUBLE_VALUES.size()];
	public static final ForgeConfigSpec.IntValue[] STAR_PRISM_INT_VALUES =
			new ForgeConfigSpec.IntValue[StarPrismConfigDefinitions.INT_VALUES.size()];

	private static final List<String> DEFAULT_MOD_MATERIAL_IDS = List.of(
			"summy_reliquary:sin_fragment_pride",
			"summy_reliquary:sin_fragment_gluttony",
			"summy_reliquary:sin_fragment_wrath",
			"summy_reliquary:sin_fragment_envy",
			"summy_reliquary:sin_fragment_sloth",
			"summy_reliquary:sin_fragment_lust",
			"summy_reliquary:sin_fragment_greed",
			"summy_reliquary_apocrypha:fallen_plume",
			"summy_reliquary_apocrypha:scourged_heart",
			"summy_reliquary_apocrypha:withered_brush",
			"summy_reliquary_apocrypha:final_song");

	private static final List<String> DEFAULT_MOD_BOSS_IDS = List.of(
			"cataclysm:netherite_monstrosity", "cataclysm:ignis", "cataclysm:the_harbinger",
			"cataclysm:ender_guardian", "cataclysm:the_leviathan", "cataclysm:ancient_remnant",
			"cataclysm:maledictus", "cataclysm:scylla",
			"twilightforest:naga", "twilightforest:lich", "twilightforest:minoshroom",
			"twilightforest:hydra", "twilightforest:ur_ghast", "twilightforest:snow_queen",
			"twilightforest:knight_phantom", "twilightforest:alpha_yeti",
			"aether:valkyrie_queen", "lost_aether_content:aerwhale_king",
			"mowziesmobs:ferrous_wroughtnaut", "mowziesmobs:frostmaw", "mowziesmobs:umvuthi",
			"mutantmonsters:mutant_zombie", "mutantmonsters:mutant_skeleton",
			"mutantmonsters:mutant_creeper", "mutantmonsters:mutant_enderman",
			"irons_spellbooks:dead_king", "irons_spellbooks:fire_boss",
			"iceandfire:fire_dragon", "iceandfire:ice_dragon", "iceandfire:lightning_dragon",
			"iceandfire:hydra", "iceandfire:sea_serpent",
			"goety:apostle", "goety:vizier", "goety:minister", "goety:hostile_redstone_monstrosity",
			"goety:ender_keeper", "eeeabsmobs:nameless_guardian",
			"meetyourfight:bellringer", "meetyourfight:dame_fortuna", "meetyourfight:swampjaw",
			"meetyourfight:rosalyne", "bosses_of_mass_destruction:lich",
			"aquamirae:captain_cornelia", "theinkarena:ink_titan");

	private static final List<String> DEFAULT_REDUCED_REGENERATION_ENTITY_IDS =
			List.of("minecraft:ender_dragon");
	private static final List<String> DEFAULT_IMMUNE_NEGATIVE_EFFECTS = List.of(
			"minecraft:blindness", "minecraft:darkness", "minecraft:nausea", "minecraft:levitation");

	/** 玩家承伤日志开关（效仿 SRA 的 log_trigger） */
	public static final ForgeConfigSpec.BooleanValue LOG_PLAYER_TAKEN;

	/** TL 能力总开关（关闭后不抽取、不生效） */
	public static final ForgeConfigSpec.BooleanValue TL_ABILITIES_ENABLED;
	/** 再生能力默认每秒恢复的最大生命百分比 */
	public static final ForgeConfigSpec.DoubleValue REGENERATION_PERCENT_PER_SECOND;
	/** 低恢复名单内实体每秒恢复的最大生命百分比 */
	public static final ForgeConfigSpec.DoubleValue REDUCED_REGENERATION_PERCENT_PER_SECOND;
	/** 使用低恢复比例的实体类型 ID 列表 */
	public static final ForgeConfigSpec.ConfigValue<List<? extends String>> REDUCED_REGENERATION_ENTITY_IDS;

	/** 区域首领与 Boss 基础传奇抗性总开关 */
	public static final ForgeConfigSpec.BooleanValue LEGENDARY_RESISTANCE_ENABLED;
	/** 非免疫负面 MobEffect 的玩家可见等级上限 */
	public static final ForgeConfigSpec.IntValue LEGENDARY_NEGATIVE_EFFECT_LEVEL_CAP;
	/** 基础传奇抗性直接免疫的负面 MobEffect ID */
	public static final ForgeConfigSpec.ConfigValue<List<? extends String>> LEGENDARY_IMMUNE_NEGATIVE_EFFECTS;
	/** 基础传奇抗性的击退抗性加成 */
	public static final ForgeConfigSpec.DoubleValue LEGENDARY_KNOCKBACK_RESISTANCE;
	/** 是否允许基础传奇抗性同时提供 SR 背叛免疫标签 */
	public static final ForgeConfigSpec.BooleanValue LEGENDARY_BETRAYAL_IMMUNE;

	public record BossCastValues(ForgeConfigSpec.DoubleValue weight, ForgeConfigSpec.DoubleValue damage,
			ForgeConfigSpec.IntValue windup, ForgeConfigSpec.IntValue cooldown) {
	}

	public record BossGuardValues(ForgeConfigSpec.DoubleValue weight, ForgeConfigSpec.IntValue windup,
			ForgeConfigSpec.IntValue cooldown, ForgeConfigSpec.IntValue duration, ForgeConfigSpec.DoubleValue reduction) {
	}

	public static final ForgeConfigSpec.BooleanValue BOSS_ABILITIES_ENABLED;
	public static final ForgeConfigSpec.DoubleValue BOSS_ABILITY_EXCLUSIVE_WEIGHT;
	public static final BossCastValues BOSS_WING_GALE;
	public static final ForgeConfigSpec.DoubleValue BOSS_WING_GALE_PUSH;
	public static final ForgeConfigSpec.DoubleValue BOSS_WING_GALE_LIFT;
	public static final BossCastValues BOSS_SKULL_BARRAGE;
	public static final BossCastValues BOSS_SCULK_SONIC;
	public static final BossGuardValues BOSS_PRISMATIC_SCALE;
	public static final BossGuardValues BOSS_WITHERING_SHROUD;
	public static final ForgeConfigSpec.IntValue BOSS_SHROUD_WITHER_DURATION;
	public static final BossGuardValues BOSS_SCULK_CARAPACE;
	public static final ForgeConfigSpec.ConfigValue<?>[] BOSS_CAST_AND_GUARD_VALUES;
	public static final ForgeConfigSpec.ConfigValue<?>[] BOSS_RESISTANCE_UPGRADE_VALUES;
	public static final BossCastValues BOSS_VERDICT_RAY;
	public static final BossCastValues BOSS_COLLAPSE_MARK;
	public static final BossCastValues BOSS_SUNDERING_RING;
	public static final ForgeConfigSpec.DoubleValue BOSS_SUNDERING_PUSH;
	public static final ForgeConfigSpec.DoubleValue BOSS_SUNDERING_LIFT;
	public static final BossCastValues BOSS_GRAVITY_TETHER;
	public static final BossCastValues BOSS_CHAIN_PUNISHMENT;
	public static final ForgeConfigSpec.IntValue BOSS_CHAIN_STEP;
	public static final ForgeConfigSpec.DoubleValue BOSS_CHAIN_DECAY;
	public static final ForgeConfigSpec.DoubleValue BOSS_ROAR_WEIGHT;
	public static final ForgeConfigSpec.IntValue BOSS_ROAR_WINDUP;
	public static final ForgeConfigSpec.IntValue BOSS_ROAR_COOLDOWN;
	public static final ForgeConfigSpec.IntValue BOSS_ROAR_DURATION;
	public static final ForgeConfigSpec.DoubleValue BOSS_ROAR_REDUCTION;
	public static final ForgeConfigSpec.DoubleValue BOSS_ROAR_PUSH;
	public static final ForgeConfigSpec.IntValue BOSS_TETHER_DURATION;
	public static final ForgeConfigSpec.DoubleValue BOSS_TETHER_PULL;
	public static final ForgeConfigSpec.DoubleValue BOSS_CARAPACE_WEIGHT;
	public static final ForgeConfigSpec.IntValue BOSS_CARAPACE_WINDUP;
	public static final ForgeConfigSpec.IntValue BOSS_CARAPACE_COOLDOWN;
	public static final ForgeConfigSpec.IntValue BOSS_CARAPACE_DURATION;
	public static final ForgeConfigSpec.DoubleValue BOSS_CARAPACE_REDUCTION;
	public static final ForgeConfigSpec.DoubleValue BOSS_PRESSURE_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue BOSS_PRESSURE_ENTER;
	public static final ForgeConfigSpec.DoubleValue BOSS_PRESSURE_EXIT;
	public static final ForgeConfigSpec.DoubleValue BOSS_PRESSURE_REDUCTION;
	public static final ForgeConfigSpec.DoubleValue BOSS_PRESSURE_SPEED;
	public static final ForgeConfigSpec.DoubleValue BOSS_SPELL_EATER_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue BOSS_SPELL_EATER_REDUCTION;
	public static final ForgeConfigSpec.BooleanValue BOSS_RESISTANCE_UPGRADES_ENABLED;
	public static final ForgeConfigSpec.DoubleValue BOSS_COMBINED_REDUCTION_CAP;
	public static final ForgeConfigSpec.DoubleValue BOSS_RESISTANCE_BASE_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue BOSS_FRACTURE_GUARD_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue BOSS_FRACTURE_THRESHOLD;
	public static final ForgeConfigSpec.DoubleValue BOSS_FRACTURE_REDUCTION;
	public static final ForgeConfigSpec.DoubleValue BOSS_BASTION_WEIGHT;
	public static final ForgeConfigSpec.DoubleValue BOSS_BASTION_REDUCTION;
	public static final ForgeConfigSpec.IntValue BOSS_BASTION_DISABLE;
	public static final ForgeConfigSpec.DoubleValue BOSS_TEMPO_WEIGHT;
	public static final ForgeConfigSpec.IntValue BOSS_TEMPO_WINDOW;
	public static final ForgeConfigSpec.IntValue BOSS_TEMPO_REQUIRED;
	public static final ForgeConfigSpec.IntValue BOSS_TEMPO_DURATION;
	public static final ForgeConfigSpec.DoubleValue BOSS_TEMPO_REDUCTION;
	public static final ForgeConfigSpec.DoubleValue BOSS_TEMPO_SPEED;
	public static final ForgeConfigSpec.IntValue BOSS_TEMPO_COOLDOWN;
	public static final ForgeConfigSpec.DoubleValue BOSS_AEGIS_WEIGHT;
	public static final ForgeConfigSpec.IntValue BOSS_AEGIS_INITIAL;
	public static final ForgeConfigSpec.IntValue BOSS_AEGIS_MAX;
	public static final ForgeConfigSpec.IntValue BOSS_AEGIS_RESTORE;
	public static final ForgeConfigSpec.DoubleValue BOSS_AEGIS_REDUCTION;

	/** 魔法抗性总开关 */
	public static final ForgeConfigSpec.BooleanValue MAGIC_RESISTANCE_ENABLED;
	/** 法抗表是否乘当前生态档的 r_hp */
	public static final ForgeConfigSpec.BooleanValue MAGIC_RESISTANCE_SCALE_WITH_ENVIRONMENT_HP;
	/** 法抗最终硬上限（百分比） */
	public static final ForgeConfigSpec.DoubleValue MAGIC_RESISTANCE_HARD_CAP_PERCENT;
	/** 普通、卓越者、区域首领/Boss 三套独立 TL 表 */
	public static final ForgeConfigSpec.DoubleValue[] NORMAL_MAGIC_RESISTANCE_PER_TL;
	public static final ForgeConfigSpec.DoubleValue[] EXIMUS_MAGIC_RESISTANCE_PER_TL;
	public static final ForgeConfigSpec.DoubleValue[] LEADER_BOSS_MAGIC_RESISTANCE_PER_TL;

	public static final ForgeConfigSpec.BooleanValue DIRECTIONAL_SKILL_HOSTILITY;
	public static final ForgeConfigSpec.IntValue EXIMUS_SHIELD_BREAK_GUARD_TICKS;
	public static final ForgeConfigSpec.IntValue POTION_MAGIC_POINTS;
	public static final ForgeConfigSpec.IntValue POTION_HEALING_PERCENT;
	public static final ForgeConfigSpec.IntValue POTION_SHIELD_DAMAGE_PERCENT;
	public static final ForgeConfigSpec.IntValue QUIET_DOMAIN_SECTION_RADIUS;
	public static final ForgeConfigSpec.IntValue QUIET_DOMAIN_DUST_SAMPLES;
	public static final ForgeConfigSpec.IntValue QUIET_DOMAIN_DUST_INTERVAL;
	public static final ForgeConfigSpec.DoubleValue QUIET_DOMAIN_DUST_SPAN;

	public static final ForgeConfigSpec SPEC;

	static {
		ForgeConfigSpec.Builder builder = new ServerConfigBuilder();
		builder.comment("先选生态档，再决定如何计算全局 TL。").push("difficulty");
		ENVIRONMENT_TIER_MODE = builder
				.comment("AUTO 按已安装模组选择；NONE 停用怪物侧强化；其余固定选档。")
				.defineEnum("mode", TierMode.AUTO);

		SCALING_GLOBAL_TL = builder
				.comment("-2 关闭 TL 接管；-1 自动；0～20 固定 TL。")
				.defineInRange("global_tl", -1, -2, 20);
		builder.pop();

		builder.comment("玩家与区块难度、区域修正和自然生成。").push("generation");
		builder.comment("玩家挑战因子（PCF）：按装备、击杀、探索和资源计分。").push("player_challenge_factor");
		builder.comment("计分权重、平滑与重置保护。").push("general");
		PCF_EQUIPMENT_WEIGHT = builder
				.comment("总权重、平滑与重置保护", "装备分在 PCF 中的权重。")
				.defineInRange("equipment_weight", 0.30D, 0.0D, 1.0D);
		PCF_BOSS_WEIGHT = builder
				.comment("Boss 击杀分在 PCF 中的权重。")
				.defineInRange("boss_weight", 0.25D, 0.0D, 1.0D);
		PCF_EXPLORATION_WEIGHT = builder
				.comment("探索分在 PCF 中的权重。")
				.defineInRange("exploration_weight", 0.20D, 0.0D, 1.0D);
		PCF_RESOURCE_WEIGHT = builder
				.comment("资源分在 PCF 中的权重。")
				.defineInRange("resource_weight", 0.25D, 0.0D, 1.0D);
		PCF_SMOOTHING = builder
				.comment("每次刷新向新 PCF 靠拢的比例（0.3 = 30%）。")
				.defineInRange("pcf_smoothing", 0.30D, 0.0D, 1.0D);
		PCF_RESET_LOCK_DAYS = builder
				.comment("使用创世纪后，PCF 重置保护的持续时间（游戏日）。")
				.defineInRange("reset_lock_days", 3, 0, 1000);
		PCF_RESET_LOCK_CAP = builder
				.comment("重置保护期间的 PCF 上限。")
				.defineInRange("reset_lock_cap", 3.0D, 0.0D, 20.0D);
		builder.pop();
		builder.comment("护甲、攻击和附魔。").push("equipment");
		PCF_ARMOR_PER_POINT = builder
				.comment("装备：护甲、攻击和附魔", "玩家每点护甲计入的装备分。")
				.defineInRange("armor_per_point", 0.64D, 0.0D, 100.0D);
		PCF_ARMOR_CAP = builder
				.comment("护甲计入的装备分上限。")
				.defineInRange("armor_cap", 12.0D, 0.0D, 100.0D);
		PCF_ATTACK_PER_POINT = builder
				.comment("主手每点攻击力计入的装备分。")
				.defineInRange("attack_per_point", 0.8D, 0.0D, 100.0D);
		PCF_ATTACK_CAP = builder
				.comment("主手攻击计入的装备分上限。")
				.defineInRange("attack_cap", 8.0D, 0.0D, 100.0D);
		PCF_ENCHANT_PER_LEVEL = builder
				.comment("每级计入的附魔装备分。")
				.defineInRange("enchant_per_level", 0.4D, 0.0D, 100.0D);
		PCF_ENCHANT_CAP = builder
				.comment("附魔计入的装备分上限。")
				.defineInRange("enchant_cap", 4.0D, 0.0D, 100.0D);
		builder.pop();
		builder.comment("Boss 击杀分与自动分级共用名单。").push("boss");
		PCF_BOSS_CAP = builder
				.comment("Boss：计分上限、单项分数和 Mod Boss 共用名单", "Boss 击杀分上限。")
				.defineInRange("boss_cap", 20.0D, 0.0D, 100.0D);
		PCF_BOSS_SCORE_ENDER_DRAGON = builder
				.comment("首次击杀末影龙的 Boss 分。")
				.defineInRange("boss_score_ender_dragon", 7.0D, 0.0D, 100.0D);
		PCF_BOSS_SCORE_WITHER = builder
				.comment("首次击杀凋灵的 Boss 分。")
				.defineInRange("boss_score_wither", 7.0D, 0.0D, 100.0D);
		PCF_BOSS_SCORE_WARDEN = builder
				.comment("首次击杀监守者的 Boss 分。")
				.defineInRange("boss_score_warden", 4.0D, 0.0D, 100.0D);
		PCF_BOSS_SCORE_ELDER_GUARDIAN = builder
				.comment("首次击杀远古守卫者的 Boss 分。")
				.defineInRange("boss_score_elder_guardian", 2.0D, 0.0D, 100.0D);
		PCF_BOSS_SCORE_MOD = builder
				.comment("首次击杀每种名单内模组 Boss 的分数。")
				.defineInRange("boss_score_mod", 4.0D, 0.0D, 100.0D);
		PCF_MOD_BOSS_IDS = builder
				.comment("用于击杀计分与自动分级的模组 Boss 实体 ID。")
				.defineListAllowEmpty("mod_boss_ids", DEFAULT_MOD_BOSS_IDS,
				element -> element instanceof String);
		builder.pop();
		builder.comment("维度、群系和边际收益。").push("exploration");
		PCF_NETHER_ENTRY_SCORE = builder
				.comment("探索：维度、群系与边际收益", "首次进入下界的探索分。")
				.defineInRange("nether_entry_score", 4.0D, 0.0D, 100.0D);
		PCF_END_ENTRY_SCORE = builder
				.comment("首次进入末地的探索分。")
				.defineInRange("end_entry_score", 4.0D, 0.0D, 100.0D);
		PCF_BIOME_PER_NEW = builder
				.comment("每个新群系的初始探索分。")
				.defineInRange("biome_per_new", 0.5D, 0.0D, 100.0D);
		PCF_BIOME_CAP = builder
				.comment("群系探索分上限。")
				.defineInRange("biome_cap", 8.0D, 0.0D, 100.0D);
		PCF_BIOME_DIMINISH_1 = builder
				.comment("超过此群系数量（个）后，每个按半分计。")
				.defineInRange("biome_diminish_1", 10, 1, 100000);
		PCF_BIOME_DIMINISH_2 = builder
				.comment("超过此群系数量（个）后，每个按五分之一计。")
				.defineInRange("biome_diminish_2", 20, 1, 100000);
		builder.pop();
		builder.comment("钻石、远古残骸及模组材料。").push("resources");
		PCF_DIAMOND_PER_UNIT = builder
				.comment("资源：钻石、残骸和 Mod 材料", "每个钻石的初始资源分。")
				.defineInRange("diamond_per_unit", 0.3D, 0.0D, 100.0D);
		PCF_DIAMOND_CAP = builder
				.comment("钻石资源分上限。")
				.defineInRange("diamond_cap", 8.0D, 0.0D, 100.0D);
		PCF_DIAMOND_DIMINISH_1 = builder
				.comment("超过此钻石数量（个）后，每个按半分计。")
				.defineInRange("diamond_diminish_1", 10, 1, 100000);
		PCF_DIAMOND_DIMINISH_2 = builder
				.comment("超过此钻石数量（个）后，每个按六分之一计。")
				.defineInRange("diamond_diminish_2", 30, 1, 100000);
		PCF_DEBRIS_PER_UNIT = builder
				.comment("每个远古残骸的资源分。")
				.defineInRange("debris_per_unit", 1.0D, 0.0D, 100.0D);
		PCF_DEBRIS_CAP = builder
				.comment("远古残骸资源分上限。")
				.defineInRange("debris_cap", 8.0D, 0.0D, 100.0D);
		PCF_MOD_MATERIAL_PER_UNIT = builder
				.comment("每种名单内材料首次取得时的资源分。")
				.defineInRange("mod_material_per_unit", 0.5D, 0.0D, 100.0D);
		PCF_MOD_MATERIAL_CAP = builder
				.comment("模组材料资源分上限。")
				.defineInRange("mod_material_cap", 4.0D, 0.0D, 100.0D);
		PCF_MOD_MATERIAL_IDS = builder
				.comment("用于资源计分的物品 ID。")
				.defineListAllowEmpty("mod_material_ids", DEFAULT_MOD_MATERIAL_IDS,
				element -> element instanceof String);
		builder.pop(2);

		builder.comment("区块难度因子（CDF）：有人时增长，空置时衰减。").push("chunk_difficulty_factor");
		CDF_RISE_RATE = builder
				.comment("区块有人：时间、击杀与死亡", "区块有人时，每秒补上与区块内最高 PCF 差值的比例（0.01 = 1%）。")
				.defineInRange("rise_rate", 0.01D, 0.0D, 1.0D);
		CDF_KILL_RISE_BONUS = builder
				.comment("每次有效击杀为本次停留增加的增长比例（0.005 = 0.5%）。")
				.defineInRange("kill_rise_bonus", 0.005D, 0.0D, 1.0D);
		CDF_KILL_RISE_MAX_BONUS = builder
				.comment("本次停留的击杀增长加成上限（0.05 = 5%）。")
				.defineInRange("kill_rise_max_bonus", 0.05D, 0.0D, 1.0D);
		CDF_DEATH_RISE_PENALTY = builder
				.comment("玩家死亡后，从所在区块的增长比例中扣除的量（0.1 = 10%）。")
				.defineInRange("death_rise_penalty", 0.10D, 0.0D, 1.0D);
		CDF_DEATH_PENALTY_DURATION = builder
				.comment("死亡后区块增长减缓的持续时间（秒）。")
				.defineInRange("death_penalty_duration", 60, 0, 100000);
		CDF_DECAY_RATE = builder
				.comment("区块空置：衰减和下限；旧区块另有初始比例", "空置区块每刻衰减的比例（0.0002 = 0.02%）。")
				.defineInRange("decay_rate", 0.0002D, 0.0D, 1.0D);
		CDF_DECAY_FLOOR_RATIO = builder
				.comment("空置衰减的下限，相对于该区块记录的最高 PCF（0.2 = 20%）。")
				.defineInRange("decay_floor_ratio", 0.20D, 0.0D, 1.0D);
		CDF_LEGACY_CHUNK_INIT_RATIO = builder
				.comment("旧区块无 CDF 记录时的初始折算比例（0.5 = 50%）。")
				.defineInRange("legacy_chunk_init_ratio", 0.5D, 0.0D, 1.0D);
		builder.pop();

		builder.comment("按附近玩家的 PCF 确定生成难度。").push("multiplayer");
		MULTIPLAYER_WEIGHTED_MIN_WEIGHT = builder
				.comment("普通怪计算时，最低 PCF 的权重（0.7 = 70%）。")
				.defineInRange("weighted_min_weight", 0.7D, 0.0D, 1.0D);
		MULTIPLAYER_ELITE_HIGH_WEIGHT = builder
				.comment("卓越者计算时，最高 PCF 的权重（0.5 = 50%）。")
				.defineInRange("elite_high_weight", 0.5D, 0.0D, 1.0D);
		MULTIPLAYER_PLAYER_DETECTION_RADIUS = builder
				.comment("生成时计入 PCF 的玩家搜索半径（格）。")
				.defineInRange("player_detection_radius", 128, 1, 512);
		builder.pop();

		builder.comment("区域 TL 倍率。优先级：刷怪笼 > 出生保护区 > 结构 > 下界或末地 > 普通群系。").push("region_multiplier");
		REGION_MULTIPLIER_SPAWN_PROTECTION = builder
				.comment("出生点保护区的 TL 倍率。")
				.defineInRange("spawn_protection", 0.5D, 0.0D, 100.0D);
		REGION_MULTIPLIER_NORMAL_BIOME = builder
				.comment("普通群系的 TL 倍率。")
				.defineInRange("normal_biome", 1.0D, 0.0D, 100.0D);
		REGION_MULTIPLIER_NETHER_END = builder
				.comment("下界与末地的 TL 倍率。")
				.defineInRange("nether_end", 1.2D, 0.0D, 100.0D);
		REGION_MULTIPLIER_STRUCTURE = builder
				.comment("结构内的 TL 倍率。")
				.defineInRange("structure", 1.5D, 0.0D, 100.0D);
		REGION_MULTIPLIER_SPAWNER = builder
				.comment("刷怪笼生成的 TL 倍率。")
				.defineInRange("spawner", 0.3D, 0.0D, 100.0D);
		builder.pop();

		builder.comment("卓越者与区域首领的自然生成概率。").push("advanced_spawns");
		LEADER_GENERAL_NATURAL_CHANCE = builder
				.comment("普通敌对生物自然生成时成为区域首领的概率（0.001 = 0.1%）。")
				.defineInRange("natural_chance", 0.001D, 0.0D, 1.0D);
		LEADER_MONUMENT_EXTRA_CHANCE = builder
				.comment("海底神殿保底首领之外，每只远古守卫者成为首领的概率（0.25 = 25%）。")
				.defineInRange("monument_extra_chance", 0.25D, 0.0D, 1.0D);
		LEADER_BASTION_EXTRA_CHANCE = builder
				.comment("堡垒保底首领之外，每只猪灵蛮兵成为首领的概率（0.1 = 10%）。")
				.defineInRange("bastion_extra_chance", 0.10D, 0.0D, 1.0D);
		EXIMUS_NATURAL_SPAWN_CHANCE = builder
				.comment("符合条件的自然生成单位成为卓越者的概率（0.05 = 5%）。")
				.defineInRange("eximus_chance", 0.05D, 0.0D, 1.0D);
		builder.pop(2);

		builder.comment("生命、攻击、护甲与共享成长基准。").push("growth");
		builder.comment("生态档保留的强化比例。系数 0 不增加，1 保留全部增量。").push("environment_scaling");
		HP_SCALE_SR = builder
				.comment("SR 档保留的生命与护甲强化比例（0.5 = 50%）。")
				.defineInRange("hp_scale_sr", 0.35D, 0.0D, 1.0D);
		ATK_SCALE_SR = builder
				.comment("SR 档保留的攻击强化比例（0.5 = 50%）。")
				.defineInRange("atk_scale_sr", 0.35D, 0.0D, 1.0D);
		HP_SCALE_SE = builder
				.comment("SE 档保留的生命与护甲强化比例（0.5 = 50%）。")
				.defineInRange("hp_scale_se", 0.55D, 0.0D, 1.0D);
		ATK_SCALE_SE = builder
				.comment("SE 档保留的攻击强化比例（0.5 = 50%）。")
				.defineInRange("atk_scale_se", 0.55D, 0.0D, 1.0D);
		HP_SCALE_SR_APOCRYPHA = builder
				.comment("SR + SRA 档保留的生命与护甲强化比例（0.5 = 50%）。")
				.defineInRange("hp_scale_sr_apocrypha", 0.55D, 0.0D, 1.0D);
		ATK_SCALE_SR_APOCRYPHA = builder
				.comment("SR + SRA 档保留的攻击强化比例（0.5 = 50%）。")
				.defineInRange("atk_scale_sr_apocrypha", 0.35D, 0.0D, 1.0D);
		HP_SCALE_SE_SR = builder
				.comment("SE + SR 档保留的生命与护甲强化比例（0.5 = 50%）。")
				.defineInRange("hp_scale_se_sr", 0.75D, 0.0D, 1.0D);
		ATK_SCALE_SE_SR = builder
				.comment("SE + SR 档保留的攻击强化比例（0.5 = 50%）。")
				.defineInRange("atk_scale_se_sr", 0.75D, 0.0D, 1.0D);
		HP_SCALE_FULL = builder
				.comment("全模组档保留的生命与护甲强化比例（0.5 = 50%）。")
				.defineInRange("hp_scale_full", 1.00D, 0.0D, 1.0D);
		ATK_SCALE_FULL = builder
				.comment("全模组档保留的攻击强化比例（0.5 = 50%）。")
				.defineInRange("atk_scale_full", 1.00D, 0.0D, 1.0D);
		HP_SCALE_FREE = builder
				.comment("自由档保留的生命与护甲强化比例（0.5 = 50%）。")
				.defineInRange("hp_scale_free", 0.50D, 0.0D, 2.0D);
		ATK_SCALE_FREE = builder
				.comment("自由档保留的攻击强化比例（0.5 = 50%）。")
				.defineInRange("atk_scale_free", 0.50D, 0.0D, 2.0D);
		builder.pop();

		builder.push("normal");
		NORMAL_HEALTH_MULTIPLIER_PER_TL = defineFormulaTable(builder,
				"health", "普通生物的生命倍率",
				ThreatLevelTables::normalHealthMultiplier, 0.0D, 10_000.0D);

		NORMAL_ATTACK_MULTIPLIER_PER_TL = defineFormulaTable(builder,
				"attack", "普通生物的攻击倍率",
				ThreatLevelTables::normalAttackMultiplier, 0.0D, 10_000.0D);

		builder.pop();
		builder.push("shared");
		MONSTER_ARMOR_PER_TL = defineFormulaTable(builder,
				"armor", "普通生物与卓越者的目标护甲（点）",
				ThreatLevelTables::armor, 0.0D, 10_000.0D);

		MONSTER_TOUGHNESS_PER_TL = defineFormulaTable(builder,
				"toughness", "普通生物与卓越者的目标护甲韧性（点）",
				ThreatLevelTables::toughness, 0.0D, 10_000.0D);

		builder.pop();
		builder.push("eximus");
		EXIMUS_HEALTH_MULTIPLIER_PER_TL = defineFormulaTable(builder,
				"health", "卓越者的额外生命倍率",
				ThreatLevelTables::eximusHealthMultiplier, 0.0D, 10_000.0D);

		builder.comment("卓越者的附加属性。").push("attributes");
		EXIMUS_ARMOR_BONUS = builder
				.comment("卓越者额外护甲（点）。")
				.defineInRange("armor_bonus", 15.0D, 0.0D, 10_000.0D);
		EXIMUS_TOUGHNESS_BONUS = builder
				.comment("卓越者额外护甲韧性（点）。")
				.defineInRange("toughness_bonus", 10.0D, 0.0D, 10_000.0D);
		EXIMUS_DAMAGE_MULTIPLIER = builder
				.comment("卓越者额外攻击倍率。")
				.defineInRange("damage_multiplier", 1.25D, 0.0D, 1000.0D);
		EXIMUS_SPEED_BONUS = builder
				.comment("卓越者移速加成（0.05 = 5%）。")
				.defineInRange("speed_bonus", 0.05D, -1.0D, 10.0D);
		builder.pop(2);

		builder.comment("区域首领的生命和攻击；改动生命或 PCF 参数会启用对应的自定义生命锚点。").push("regional_leader");
		LEADER_ZOMBIE_MULTIPLIER = builder
				.comment("领袖僵尸及其他未单独设定首领的自定义生命倍率基准。")
				.defineInRange("leader_zombie", 1050.0D, 1.0D, 100_000.0D);
		LEADER_PIGLIN_BRUTE_MULTIPLIER = builder
				.comment("猪灵蛮兵首领的自定义生命倍率基准。")
				.defineInRange("piglin_brute", 420.0D, 1.0D, 100_000.0D);
		LEADER_ELDER_GUARDIAN_MULTIPLIER = builder
				.comment("远古守卫者首领的自定义生命倍率基准。")
				.defineInRange("elder_guardian", 263.0D, 1.0D, 100_000.0D);
		LEADER_ZOMBIE_ATTACK = builder
				.comment("领袖僵尸的 TL20 攻击倍率。")
				.defineInRange("leader_zombie_attack", 21.93D, 0.0D, 10_000.0D);
		LEADER_PIGLIN_BRUTE_ATTACK = builder
				.comment("猪灵蛮兵首领的 TL20 攻击倍率。")
				.defineInRange("piglin_brute_attack", 9.40D, 0.0D, 10_000.0D);
		LEADER_ELDER_GUARDIAN_ATTACK = builder
				.comment("远古守卫者首领的 TL20 攻击倍率，含激光与反伤。")
				.defineInRange("elder_guardian_attack", 8.0D, 0.0D, 10_000.0D);
		LEADER_PCF_BASE_FACTOR = builder
				.comment("自定义首领生命公式的 PCF 系数基值。")
				.defineInRange("pcf_base_factor", 0.3D, 0.0D, 10.0D);
		LEADER_PCF_SCALE_DIVISOR = builder
				.comment("自定义首领生命公式的 PCF 除数。")
				.defineInRange("pcf_scale_divisor", 28.0D, 1.0D, 1000.0D);
		builder.pop();

		builder.comment("Boss 的生命、攻击和自动分级；修改自定义生命项才会覆盖默认公式。").push("boss");
		BOSS_WARDEN_MULTIPLIER = builder
				.comment("监守者的自定义 TL20 生命倍率。")
				.defineInRange("warden", 70.0D, 1.0D, 100_000.0D);
		BOSS_ENDER_DRAGON_MULTIPLIER = builder
				.comment("末影龙的自定义 TL20 生命倍率。")
				.defineInRange("ender_dragon", 175.0D, 1.0D, 100_000.0D);
		BOSS_WITHER_MULTIPLIER = builder
				.comment("凋灵的自定义 TL20 生命倍率。")
				.defineInRange("wither", 117.0D, 1.0D, 100_000.0D);
		BOSS_WARDEN_ATTACK = builder
				.comment("监守者的 TL20 攻击倍率，适用于近战和原版音爆。")
				.defineInRange("warden_melee_attack", 3.29D, 0.0D, 1000.0D);
		BOSS_ENDER_DRAGON_ATTACK = builder
				.comment("末影龙的 TL20 攻击倍率，适用于碰撞和有归属的龙息云。")
				.defineInRange("ender_dragon_attack", 4.0D, 0.0D, 1000.0D);
		BOSS_WITHER_ATTACK = builder
				.comment("凋灵的 TL20 攻击倍率，适用于生成爆炸、头颅直击和爆炸。")
				.defineInRange("wither_attack", 3.0D, 0.0D, 1000.0D);
		AUTO_CALCULATE_MOD_BOSS = builder
				.comment("按 mod_boss_ids 自动识别模组 Boss。关闭后仍按标签分级，名单仍用于 PCF。")
				.define("auto_calculate_mod_boss", true);
		DEFAULT_MOD_BOSS_ATTACK = builder
				.comment("未单独配置的模组 Boss 的 TL20 攻击倍率。")
				.defineInRange("default_mod_boss_attack", 3.0D, 0.0D, 1000.0D);
		builder.pop();

		double[] mTable = {1.0, 1.3, 1.6, 2.3, 2.9, 3.9, 4.9, 6.2, 7.4, 9.1, 10.7, 12.6, 14.8, 17.4, 20.3,
				23.5, 27.4, 31.6, 36.4, 41.9, 48.0};
		builder.push("shared");
		builder.comment("卓越者、区域首领和 Boss 共用的生命成长基准。").push("health");
		for (int i = 0; i < 21; i++) {
			HEALTH_MULTIPLIER_PER_TL[i] = builder.comment("TL" + i + " 的共享生命基准倍率。").defineInRange("tl" + i, mTable[i], 0.0D, 10_000.0D);
		}
		builder.pop();

		// 攻击表 v2.8：按"满配一口血 168.5（护甲段减伤 71.5% + 生命 84 + 吸收 84.5）"口径整表重标定，
		// A' = 1 + (v2.6值 − 1) × 0.772；TL20 = 16.44（僵尸对满配 ≈8 次致死）。口径见交接文档 §5.6 / §13。
		double[] aTable = {1.0, 1.0, 1.08, 1.15, 1.31, 1.46, 1.62, 1.85, 2.08, 2.39, 2.70, 3.16, 3.86,
				4.71, 5.63, 6.79, 8.26, 9.88, 11.81, 14.12, 16.44};
		builder.comment("卓越者、区域首领和 Boss 共用的攻击成长基准。").push("attack");
		for (int i = 0; i < 21; i++) {
			ATTACK_MULTIPLIER_PER_TL[i] = builder.comment("TL" + i + " 的共享攻击基准倍率。").defineInRange("tl" + i, aTable[i], 0.0D, 10_000.0D);
		}
		builder.pop(2);

		builder.comment("护甲、韧性与最大生命的属性上限。").push("attribute_caps");
		ENABLE_ATTRIBUTE_CAP_OVERRIDE = builder
				.comment("抬升护甲、韧性和最大生命的属性上限。关闭后恢复原版。")
				.define("enable_attribute_cap_override", true);
		ARMOR_MAX_VALUE = builder
				.comment("护甲属性上限（点）。")
				.defineInRange("armor_max_value", 500.0D, 30.0D, 1_000_000.0D);
		ARMOR_TOUGHNESS_MAX_VALUE = builder
				.comment("护甲韧性属性上限（点）。")
				.defineInRange("armor_toughness_max_value", 100.0D, 20.0D, 1_000_000.0D);
		MAX_HEALTH_MAX_VALUE = builder
				.comment("最大生命属性上限（点）。")
				.defineInRange("max_health_max_value", 1_000_000.0D, 1024.0D, 10_000_000.0D);
		builder.pop(2);

		builder.comment("承伤公式、法抗及卓越护盾。").push("defense");
		builder.comment("护甲减伤与腐蚀。有效护甲 = 护甲 ×（1 + 韧性 ÷ 协同除数）。").push("damage_reduction");
		ENABLE_CUSTOM_ARMOR_FORMULA = builder
				.comment("总开关与共用公式常量", "启用 ST 护甲减伤公式。关闭后使用原版公式。")
				.define("enable_custom_armor_formula", true);
		SYNERGY_DIVISOR = builder
				.comment("韧性协同除数。越小，韧性对有效护甲的提升越大。")
				.defineInRange("synergy_divisor", 15.0D, 1.0D, 1000.0D);
		PLAYER_K = builder
				.comment("玩家减伤参数", "玩家护甲减伤的曲率常数。越大，同护甲下减伤越低。")
				.defineInRange("player_k", 20.0D, 0.0D, 10_000.0D);
		PLAYER_MAX = builder
				.comment("玩家护甲减伤上限（0.85 = 85%）。")
				.defineInRange("player_max", 0.85D, 0.0D, 1.0D);
		PLAYER_MIN = builder
				.comment("玩家护甲减伤下限（0.1 = 10%）。")
				.defineInRange("player_min", 0.0D, 0.0D, 1.0D);
		MONSTER_MAX = builder
				.comment("怪物减伤参数", "怪物护甲减伤上限（0.9 = 90%）。")
				.defineInRange("monster_max", 0.90D, 0.0D, 1.0D);
		MONSTER_EFFECTIVE_EA_CAP = builder
				.comment("怪物参与减伤计算的有效护甲上限（点）。")
				.defineInRange("monster_effective_ea_cap", 100.0D, 0.0D, 10_000.0D);
		CORROSION_PER_STACK_PERCENT = builder
				.comment("共用腐蚀规则：普通能力、区域首领能力和 API 均可使用", "每层腐蚀削减的护甲比例（%）。多层相加。")
				.defineInRange("corrosion_per_stack_percent", 10.0D, 0.0D, 100.0D);
		CORROSION_MAX_STACKS = builder
				.comment("腐蚀层数上限（层）。")
				.defineInRange("corrosion_max_stacks", 3, 1, 10);
		CORROSION_DURATION_SECONDS = builder
				.comment("每层腐蚀的持续时间（秒）。")
				.defineInRange("corrosion_duration_seconds", 6, 1, 60);
		builder.pop();

		builder.comment("ST 法抗作用于符合条件的绕甲伤害。").push("magic_resistance");
		builder.push("general");
		MAGIC_RESISTANCE_ENABLED = builder
				.comment("总开关、生态缩放与上限", "启用 ST 法抗结算，含法障与破法。")
				.define("enable", true);
		MAGIC_RESISTANCE_SCALE_WITH_ENVIRONMENT_HP = builder
				.comment("按当前生态档的生命缩放系数缩放法抗。")
				.define("scale_with_environment_hp", true);
		MAGIC_RESISTANCE_HARD_CAP_PERCENT = builder
				.comment("最终 ST 法抗上限（%）。")
				.defineInRange("hard_cap_percent", 90.0D, 0.0D, 100.0D);
		builder.pop();
		NORMAL_MAGIC_RESISTANCE_PER_TL = defineMagicResistanceTable(builder, "normal", "普通生物", "普通生物与 TL10 以下区域首领",
				ThreatLevelTables::normalMagicResistance);
		EXIMUS_MAGIC_RESISTANCE_PER_TL = defineMagicResistanceTable(builder, "eximus", "卓越者", "卓越者",
				ThreatLevelTables::eximusMagicResistance);
		LEADER_BOSS_MAGIC_RESISTANCE_PER_TL = defineMagicResistanceTable(builder, "leader_boss", "区域首领与 Boss 共用", "Boss 与 TL10+ 区域首领",
				ThreatLevelTables::leaderBossMagicResistance);
		builder.pop();

		builder.comment("重设原版玩家盔甲的基础属性。").push("player_armor");
		ENABLE_PLAYER_ARMOR_REFILL = builder
				.comment("重设原版玩家盔甲的护甲和韧性。")
				.define("enabled", true);
		builder.pop();
		builder.comment("卓越者吸收伤害的护盾。").push("eximus_shield");
		EXIMUS_SHIELD_TL20_RATIO = builder
				.comment("除 SE 档外，TL20 卓越护盾占最大生命的比例（0.75 = 75%）。")
				.defineInRange("eximus_shield_tl20_ratio", 0.75D, 0.0D, 10.0D);
		EXIMUS_SHIELD_TL20_RATIO_SE = builder
				.comment("SE 档 TL20 卓越护盾占最大生命的比例（0.5 = 50%）。")
				.defineInRange("eximus_shield_tl20_ratio_se", 0.50D, 0.0D, 10.0D);
		EXIMUS_SHIELD_BREAK_GUARD_TICKS = builder
				.comment("破盾后的无敌时间（刻）。0 只保护破盾当击。")
				.defineInRange("break_guard_ticks", 10, 0, 200);
		builder.pop(2);

		builder.comment("目标规则与独立技能池。").push("skills");
		builder.comment("怪物技能选择攻击和支援目标的规则。").push("skill_targeting");
		DIRECTIONAL_SKILL_HOSTILITY = builder
				.comment("启用后，攻击只作用于施法者的仇恨目标，支援排除这些目标。创造和旁观玩家始终排除。")
				.define("directional_skill_hostility", true);
		builder.pop();

		builder.comment("普通生物与卓越者的独立能力池；关闭后保留已挂载的记录。").push("tl_abilities");
		TL_ABILITIES_ENABLED = builder
				.comment("启用普通生物与卓越者的 TL 能力抽取和效果。")
				.define("enable_tl_abilities", true);
		REGENERATION_PERCENT_PER_SECOND = builder
				.comment("再生每秒恢复的最大生命比例（%）。")
				.defineInRange("regeneration_percent_per_second", 1.0D, 0.0D, 100.0D);
		REDUCED_REGENERATION_PERCENT_PER_SECOND = builder
				.comment("低恢复名单内的生物每秒恢复的最大生命比例（%）。")
				.defineInRange("reduced_regeneration_percent_per_second", 0.25D, 0.0D, 100.0D);
		REDUCED_REGENERATION_ENTITY_IDS = builder
				.comment("使用低恢复比例的实体 ID。")
				.defineListAllowEmpty("reduced_regeneration_entity_ids",
						DEFAULT_REDUCED_REGENERATION_ENTITY_IDS,
						element -> element instanceof String);
		TlSkillConfig.define(builder);
		builder.pop();

		EximusSkillConfig.define(builder);
		LeaderSkillConfig.define(builder);
		LegendaryActionConfig.define(builder);

		builder.comment("Boss 常规能力；权重为 0 时不参与新抽取。").push("boss_abilities");
		builder.push("general");
		BOSS_ABILITIES_ENABLED = builder
				.comment("启用 Boss 常规能力的抽取和效果。")
				.define("enable", true);
		BOSS_ABILITY_EXCLUSIVE_WEIGHT = builder
				.comment("Boss 专属常规能力的抽取权重倍率。")
				.defineInRange("exclusive_weight_multiplier", 1.5D, 0.0D, 10.0D);
		builder.pop();
		BOSS_VERDICT_RAY = defineBossCast(builder, "verdict_ray", "裁决射线", 145, 22, 180, "range", 24, "裁决射线的最大射程（格）。");
		BOSS_COLLAPSE_MARK = defineBossCast(builder, "collapse_mark", "坍缩印记", 220, 25, 160, "radius", 4, "坍缩印记的伤害半径（格）。");
		builder.comment("裂界环击").push("sundering_ring");
		BOSS_SUNDERING_RING = defineBossCastValues(builder, 130, 20, 160);
		defineBossReach(builder, "sundering_ring", "radius", 7, "裂界环击的伤害半径（格）。");
		BOSS_SUNDERING_PUSH = builder
				.comment("裂界环击的水平击退速度增量（格/刻）。")
				.defineInRange("push_strength", 0.8D, 0.0D, 4.0D);
		BOSS_SUNDERING_LIFT = builder
				.comment("裂界环击的上抛速度增量（格/刻）。")
				.defineInRange("lift_strength", 0.25D, 0.0D, 4.0D);
		builder.pop();
		builder.comment("重力锁链").push("gravity_tether");
		BOSS_GRAVITY_TETHER = defineBossCastValues(builder, 90, 20, 200);
		defineBossReach(builder, "gravity_tether", "radius", 10, "重力锁链的命中与持续牵引半径（格）。");
		BOSS_TETHER_DURATION = builder
				.comment("重力锁链的牵引时长（刻）。")
				.defineInRange("pull_duration_ticks", 20, 1, 200);
		BOSS_TETHER_PULL = builder
				.comment("重力锁链每刻施加的牵引速度增量（格/刻）。")
				.defineInRange("pull_per_tick", 0.12D, 0.0D, 2.0D);
		builder.pop();
		builder.comment("连锁惩戒").push("chain_punishment");
		BOSS_CHAIN_PUNISHMENT = defineBossCastValues(builder, 120, 15, 180);
		defineBossReach(builder, "chain_punishment", "jump_range", 6, "连锁惩戒相邻跳转的最大距离（格）。");
		BOSS_CHAIN_FIRST_RANGE = builder.comment("起手及首个目标结算的最大距离（格）。").defineInRange("first_target_range", 24.0D, 0.25D, 48.0D);
		BOSS_CHAIN_MAX_HITS = builder.comment("含首个目标在内的最大命中目标数（个）。").defineInRange("max_targets", 4, 1, 16);
		BOSS_CHAIN_STEP = builder
				.comment("连锁惩戒两次跳转之间的间隔（刻）。")
				.defineInRange("chain_step_ticks", 2, 1, 200);
		BOSS_CHAIN_DECAY = builder
				.comment("连锁惩戒下一跳相对上一跳的伤害倍率。")
				.defineInRange("chain_decay_multiplier", 0.8D, 0.0D, 10.0D);
		builder.pop();
		builder.comment("镇域怒吼").push("dominion_roar");
		defineBossReach(builder, "dominion_roar", "radius", 8, "镇域怒吼的击退半径（格）。");
		BOSS_ROAR_WEIGHT = builder
				.comment("镇域怒吼的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_ROAR_WINDUP = builder
				.comment("镇域怒吼的起手时间（刻）。")
				.defineInRange("windup_ticks", 18, 0, 200);
		BOSS_ROAR_COOLDOWN = builder
				.comment("镇域怒吼的冷却（刻）。")
				.defineInRange("cooldown_ticks", 180, 0, 12000);
		BOSS_ROAR_DURATION = builder
				.comment("镇域怒吼的减伤时长（刻）。")
				.defineInRange("duration_ticks", 60, 1, 12000);
		BOSS_ROAR_REDUCTION = builder
				.comment("镇域怒吼生效时 Boss 的减伤（%）。")
				.defineInRange("damage_reduction_percent", 12.0D, 0.0D, 100.0D);
		BOSS_ROAR_PUSH = builder
				.comment("镇域怒吼的水平击退速度增量（格/刻）。")
				.defineInRange("push_strength", 0.4D, 0.0D, 4.0D);
		builder.pop();
		builder.comment("应激甲壳").push("reactive_carapace");
		BOSS_CARAPACE_WEIGHT = builder
				.comment("应激甲壳的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_CARAPACE_WINDUP = builder
				.comment("应激甲壳的起手时间（刻）。")
				.defineInRange("windup_ticks", 16, 0, 200);
		BOSS_CARAPACE_COOLDOWN = builder
				.comment("应激甲壳的冷却（刻）。")
				.defineInRange("cooldown_ticks", 180, 0, 12000);
		BOSS_CARAPACE_DURATION = builder
				.comment("应激甲壳的减伤时长（刻）。")
				.defineInRange("duration_ticks", 60, 1, 12000);
		BOSS_CARAPACE_REDUCTION = builder
				.comment("应激甲壳生效时 Boss 的减伤（%）。")
				.defineInRange("damage_reduction_percent", 15.0D, 0.0D, 100.0D);
		builder.pop();
		builder.comment("不屈威压").push("unyielding_pressure");
		BOSS_PRESSURE_WEIGHT = builder
				.comment("不屈威压的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_PRESSURE_ENTER = builder
				.comment("生命降至此比例时进入不屈威压（%）。")
				.defineInRange("enter_threshold_percent", 50.0D, 0.0D, 100.0D);
		BOSS_PRESSURE_EXIT = builder
				.comment("生命恢复到此比例时退出不屈威压（%）。")
				.defineInRange("exit_threshold_percent", 55.0D, 0.0D, 100.0D);
		BOSS_PRESSURE_REDUCTION = builder
				.comment("不屈威压生效时 Boss 的减伤（%）。")
				.defineInRange("damage_reduction_percent", 10.0D, 0.0D, 100.0D);
		BOSS_PRESSURE_SPEED = builder
				.comment("不屈威压生效时 Boss 的移速倍率。")
				.defineInRange("speed_multiplier", 1.10D, 1.0D, 4.0D);
		builder.pop();
		builder.comment("法术吞噬").push("spell_eater");
		BOSS_SPELL_EATER_WEIGHT = builder
				.comment("法术吞噬的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_SPELL_EATER_REDUCTION = builder
				.comment("法术吞噬对原版魔法和间接魔法伤害的减伤（%）。")
				.defineInRange("damage_reduction_percent", 18.0D, 0.0D, 100.0D);
		builder.pop();
		builder.comment("翼压风暴").push("wing_gale");
		BOSS_WING_GALE = defineBossCastValues(builder, 220, 18, 160);
		defineBossReach(builder, "wing_gale", "radius", 12, "翼压风暴的最大距离（格）。");
		BOSS_WING_GALE_PUSH = builder
				.comment("翼压风暴的水平击退速度增量（格/刻）。")
				.defineInRange("push_strength", 0.9D, 0.0D, 10.0D);
		BOSS_WING_GALE_LIFT = builder
				.comment("翼压风暴的上抛速度增量（格/刻）。")
				.defineInRange("lift_strength", 0.25D, 0.0D, 10.0D);
		builder.pop();
		BOSS_SKULL_BARRAGE = defineBossCast(builder, "skull_barrage", "凋亡齐射", 220, 20, 180, "radius", 2.5, "凋亡齐射每处落点的伤害半径（格）。");
		BOSS_SCULK_SONIC = defineBossCast(builder, "sculk_sonic", "幽匿声爆", 50, 25, 200, "range", 24, "幽匿声爆的最大射程（格）。");
		builder.comment("棱光龙鳞").push("prismatic_scale");
		BOSS_PRISMATIC_SCALE = defineBossGuardValues(builder, 200, "projectile_reduction_percent", 20);
		builder.pop();
		builder.comment("凋零幕障").push("withering_shroud");
		BOSS_WITHERING_SHROUD = defineBossGuardValues(builder, 220, "melee_reduction_percent", 15);
		defineBossReach(builder, "withering_shroud", "radius", 4, "触发幕障减伤与反击的近战距离（格）。");
		BOSS_SHROUD_WITHER_DURATION = builder
				.comment("攻击凋零幕障时承受凋零的时长（刻）。")
				.defineInRange("wither_duration_ticks", 80, 0, 12000);
		builder.pop();
		builder.comment("幽匿甲壳").push("sculk_carapace");
		BOSS_SCULK_CARAPACE = defineBossGuardValues(builder, 200, "damage_reduction_percent", 18);
		builder.pop(2);
		var bossValues = new java.util.ArrayList<ForgeConfigSpec.ConfigValue<?>>();
		for (var cast : List.of(BOSS_VERDICT_RAY, BOSS_COLLAPSE_MARK, BOSS_SUNDERING_RING, BOSS_GRAVITY_TETHER,
				BOSS_CHAIN_PUNISHMENT, BOSS_WING_GALE, BOSS_SKULL_BARRAGE, BOSS_SCULK_SONIC)) {
			bossValues.addAll(List.of(cast.weight(), cast.damage(), cast.windup(), cast.cooldown()));
		}
		for (var guard : List.of(BOSS_PRISMATIC_SCALE, BOSS_WITHERING_SHROUD, BOSS_SCULK_CARAPACE)) {
			bossValues.addAll(List.of(guard.weight(), guard.windup(), guard.cooldown(), guard.duration(), guard.reduction()));
		}
		BOSS_CAST_AND_GUARD_VALUES = bossValues.toArray(ForgeConfigSpec.ConfigValue<?>[]::new);

		builder.comment("区域首领与 Boss 的基础传奇抗性。").push("legendary_resistance");
		LEGENDARY_RESISTANCE_ENABLED = builder
				.comment("启用区域首领与 Boss 的基础传奇抗性。")
				.define("enable", true);
		LEGENDARY_NEGATIVE_EFFECT_LEVEL_CAP = builder
				.comment("未免疫负面效果的显示等级上限（级；4 = IV）。")
				.defineInRange("negative_effect_level_cap", 4, 1, 10);
		LEGENDARY_IMMUNE_NEGATIVE_EFFECTS = builder
				.comment("传奇抗性直接免疫的负面效果 ID。")
				.defineListAllowEmpty("immune_negative_effects",
						DEFAULT_IMMUNE_NEGATIVE_EFFECTS,
						element -> element instanceof String);
		LEGENDARY_KNOCKBACK_RESISTANCE = builder
				.comment("传奇抗性的击退抗性加成（0.1 = 10%）。")
				.defineInRange("knockback_resistance_bonus", 1.0D, 0.0D, 1.0D);
		LEGENDARY_BETRAYAL_IMMUNE = builder
				.comment("让传奇抗性提供 SR 背叛免疫。")
				.define("betrayal_immune", true);
		builder.pop();

		builder.comment("Boss 传奇抗性升级；权重为 0 时不参与新抽取。").push("boss_legendary_resistance");
		builder.push("general");
		BOSS_RESISTANCE_UPGRADES_ENABLED = builder
				.comment("启用 Boss 传奇抗性的升级抽取和效果。")
				.define("enable", true);
		BOSS_COMBINED_REDUCTION_CAP = builder
				.comment("Boss 常规能力与传奇抗性的合并减伤上限（%）。")
				.defineInRange("combined_reduction_cap_percent", 35.0D, 0.0D, 100.0D);
		builder.pop();
		builder.comment("基础传奇抗性").push("legendary_resistance");
		BOSS_RESISTANCE_BASE_WEIGHT = builder
				.comment("基础传奇抗性的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		builder.pop();
		builder.comment("裂界守护").push("fracture_guard");
		BOSS_FRACTURE_GUARD_WEIGHT = builder
				.comment("裂界守护的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_FRACTURE_THRESHOLD = builder
				.comment("裂界守护的单次伤害阈值，占最大生命的比例（%）。")
				.defineInRange("threshold_percent", 6.0D, 0.0D, 100.0D);
		BOSS_FRACTURE_REDUCTION = builder
				.comment("裂界守护对超出阈值的伤害减免（%）。")
				.defineInRange("excess_reduction_percent", 50.0D, 0.0D, 100.0D);
		builder.pop();
		builder.comment("远界壁垒").push("distant_bastion");
		BOSS_BASTION_WEIGHT = builder
				.comment("远界壁垒的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_BASTION_REDUCTION = builder
				.comment("远界壁垒对远处攻击者的减伤（%）。")
				.defineInRange("damage_reduction_percent", 25.0D, 0.0D, 100.0D);
		BOSS_BASTION_DISABLE = builder
				.comment("受到近身攻击后，远界壁垒停用的时长（刻）。")
				.defineInRange("melee_disable_ticks", 80, 0, 12000);
		builder.pop();
		builder.comment("连势壁垒").push("tempo_guard");
		BOSS_TEMPO_WEIGHT = builder
				.comment("连势壁垒的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_TEMPO_WINDOW = builder
				.comment("连势壁垒累计受击的时间窗口（刻）。")
				.defineInRange("window_ticks", 60, 1, 12000);
		BOSS_TEMPO_REQUIRED = builder
				.comment("触发连势壁垒所需的受击次数（次）。")
				.defineInRange("required_hits", 3, 1, 64);
		BOSS_TEMPO_DURATION = builder
				.comment("连势壁垒触发后的持续时间（刻）。")
				.defineInRange("duration_ticks", 60, 1, 12000);
		BOSS_TEMPO_REDUCTION = builder
				.comment("连势壁垒生效时 Boss 的减伤（%）。")
				.defineInRange("damage_reduction_percent", 20.0D, 0.0D, 100.0D);
		BOSS_TEMPO_SPEED = builder
				.comment("连势壁垒生效时 Boss 的移速倍率。")
				.defineInRange("speed_multiplier", 1.15D, 1.0D, 4.0D);
		BOSS_TEMPO_COOLDOWN = builder
				.comment("连势壁垒的冷却（刻）。")
				.defineInRange("cooldown_ticks", 120, 1, 12000);
		builder.pop();
		builder.comment("折羽屏障").push("projectile_aegis");
		BOSS_AEGIS_WEIGHT = builder
				.comment("折羽屏障的抽取权重。")
				.defineInRange("weight", 1.0D, 0.0D, 100.0D);
		BOSS_AEGIS_INITIAL = builder
				.comment("折羽屏障的初始层数（层）。")
				.defineInRange("initial_charges", 3, 0, 3);
		BOSS_AEGIS_MAX = builder
				.comment("折羽屏障的层数上限（层）。")
				.defineInRange("max_charges", 3, 1, 3);
		BOSS_AEGIS_RESTORE = builder
				.comment("折羽屏障恢复一层所需时间（刻）。")
				.defineInRange("restore_ticks", 160, 1, 12000);
		BOSS_AEGIS_REDUCTION = builder
				.comment("折羽屏障每消耗一层对本次投射物的减伤（%）。")
				.defineInRange("damage_reduction_percent", 50.0D, 0.0D, 100.0D);
		builder.pop();
		BOSS_RESISTANCE_UPGRADE_VALUES = com.summy.threat.boss.BossResistanceUpgradeConfig.define(builder);
		builder.pop(2);

		builder.comment("普通掉落、经验与专属材料。").push("rewards");
		builder.comment("仅强化过的 TL1 及以上生物获得 TL 奖励。").push("threat_rewards");
		TL_REWARDS_ENABLED = builder
				.comment("启用 TL 掉落与经验加成、回响碎片 TL 档位。")
				.define("enable", true);
		builder.comment("战斗经验球合并选项。").push("experience_settings");
		BATTLE_ORB_MERGE_ENABLED = builder
				.comment("按每次发放合并战斗经验球，保留末影龙分波。安装 Clumps 时不生效。")
				.define("merge_battle_orbs", true);
		builder.pop();
		TL_MATERIAL_REWARD = defineFormulaTable(builder, "materials", "白名单材料的掉落数量倍率",
				ThreatRewardRules::materialMultiplier, 1.0D, 64.0D);
		TL_RARE_REWARD = defineFormulaTable(builder, "rare_chance", "已适配稀有池的掉落概率倍率（含抢夺）",
				ThreatRewardRules::experienceMultiplier, 1.0D, 64.0D);
		TL_XP_REWARD = defineFormulaTable(builder, "experience", "战斗经验倍率（末影龙除外）",
				ThreatRewardRules::experienceMultiplier, 1.0D, 64.0D);
		builder.comment("普通击杀每累计 10000 点发 1 枚；监守者保底 1 枚，与 TL 数量取较大值。").push("echo_shard");
		ECHO_REWARDS_ENABLED = builder
				.comment("启用回响碎片额外掉落，含监守者保底。")
				.define("enable", true);
		ECHO_CREDIT_TL5 = builder
				.comment("击杀非刷怪笼普通生物时，TL5～9 每只给的回响点数（点）。")
				.defineInRange("ordinary_credit_tl5", ThreatRewardRules.echoCredit(5), 0, 10_000);
		ECHO_CREDIT_TL10 = builder
				.comment("击杀非刷怪笼普通生物时，TL10～14 每只给的回响点数（点）。")
				.defineInRange("ordinary_credit_tl10", ThreatRewardRules.echoCredit(10), 0, 10_000);
		ECHO_CREDIT_TL15 = builder
				.comment("击杀非刷怪笼普通生物时，TL15～19 每只给的回响点数（点）。")
				.defineInRange("ordinary_credit_tl15", ThreatRewardRules.echoCredit(15), 0, 10_000);
		ECHO_CREDIT_TL20 = builder
				.comment("击杀非刷怪笼普通生物时，TL20 每只给的回响点数（点）。")
				.defineInRange("ordinary_credit_tl20", ThreatRewardRules.echoCredit(20), 0, 10_000);
		ECHO_LEADER = builder
				.comment("区域首领 TL1～14 的回响碎片掉落数量（个）。")
				.defineInRange("leader_tl1", 1, 0, 64);
		ECHO_LEADER_HIGH = builder
				.comment("区域首领 TL15～20 的回响碎片掉落数量（个）。")
				.defineInRange("leader_tl15", 2, 0, 64);
		ECHO_BOSS = builder
				.comment("Boss TL1～14 的回响碎片掉落数量（个）。")
				.defineInRange("boss_tl1", 2, 0, 64);
		ECHO_BOSS_HIGH = builder
				.comment("Boss TL15～20 的回响碎片掉落数量（个）。")
				.defineInRange("boss_tl15", 3, 0, 64);
		builder.pop(2);

		builder.comment("卓越精华与星渊棱晶的专属掉落。").push("equipment_drops");
		EQUIPMENT_DROPS_ENABLE = builder
				.comment("启用卓越精华与星渊棱晶的专属掉落。")
				.define("enable", true);
		EQUIPMENT_DROPS_REQUIRE_PLAYER_KILL = builder
				.comment("专属材料只在击杀归属玩家时掉落。")
				.define("require_player_kill", true);
		EXIMUS_ESSENCE_CHANCE_PERCENT = builder
				.comment("卓越者掉落 1 个卓越精华的概率（%）。")
				.defineInRange("eximus_essence_chance_percent", 25.0D, 0.0D, 100.0D);
		LEADER_ESSENCE_CHANCE_PERCENT = builder
				.comment("区域首领掉落 1 个卓越精华的概率（%）。")
				.defineInRange("leader_essence_chance_percent", 50.0D, 0.0D, 100.0D);
		BOSS_ESSENCE_COUNT_LOW_TL = builder
				.comment("低于分档阈值时，Boss 固定掉落的卓越精华数量（个）。")
				.defineInRange("boss_essence_count_low_tl", 1, 0, 16);
		BOSS_ESSENCE_COUNT_HIGH_TL = builder
				.comment("达到分档阈值时，Boss 固定掉落的卓越精华数量（个）。")
				.defineInRange("boss_essence_count_high_tl", 2, 0, 16);
		BOSS_PRISM_CHANCE_LOW_TL_PERCENT = builder
				.comment("低于分档阈值时，Boss 掉落 1 个星渊棱晶的概率（%）。")
				.defineInRange("boss_prism_chance_low_tl_percent", 10.0D, 0.0D, 100.0D);
		BOSS_PRISM_COUNT_HIGH_TL = builder
				.comment("达到分档阈值时，Boss 固定掉落的星渊棱晶数量（个）。")
				.defineInRange("boss_prism_count_high_tl", 1, 0, 8);
		BOSS_PRISM_TL_THRESHOLD = builder
				.comment("Boss 卓越精华与星渊棱晶共用的 TL 分档阈值。")
				.defineInRange("boss_prism_tl_threshold", 10, 0, 20);
		builder.pop(2);

		builder.comment("卓越装备、星渊棱晶和词条数值。").push("equipment");
		builder.comment("卓越装备的升级与能力。").push("eximus_equipment");
		EXIMUS_EQUIPMENT_ENABLED = builder
				.comment("启用卓越装备系统。关闭后停用相关配方与效果，保留装备数据。")
				.define("enable", true);
		EMERGENCY_MENDING_COOLDOWN_TICKS = builder
				.comment("应急生息的冷却（刻）。")
				.defineInRange("emergency_mending_cooldown_ticks", 30, 1, 200);
		EMERGENCY_MENDING_HEAL_PERCENT = builder
				.comment("应急生息每次恢复的最大生命比例（%）。")
				.defineInRange("emergency_mending_heal_percent", 3.0D, 0.0D, 10.0D);
		EMERGENCY_MENDING_HEAL_MIN = builder
				.comment("应急生息的治疗下限（点）。")
				.defineInRange("emergency_mending_heal_min", 1.0D, 0.0D, 20.0D);
		EMERGENCY_MENDING_HEAL_MAX = builder
				.comment("应急生息的治疗上限（点）。")
				.defineInRange("emergency_mending_heal_max", 4.0D, 0.0D, 20.0D);
		SLOWNESS_GUARD_FLOOR_PERCENT = builder
				.comment("缓速抑制保留的移速比例（%，基准不计减速）。")
				.defineInRange("slowness_guard_floor_percent", 70.0D, 0.0D, 100.0D);
		STAR_STRIDE_SPEED_PERCENT = builder
				.comment("星履的移速加成（%）。")
				.defineInRange("star_stride_speed_percent", 8.0D, 0.0D, 100.0D);
		STAR_STRIDE_STEP_HEIGHT = builder
				.comment("星履的跨步高度加成（格）。")
				.defineInRange("star_stride_step_height", 0.4D, 0.0D, 2.0D);
		SHARED_MARK_DURATION_TICKS = builder
				.comment("星痕刻印和远星标定共用的标记时长（刻）。")
				.defineInRange("shared_mark_duration_ticks", 80, 20, 400);
		SHARED_MARK_DAMAGE_PERCENT = builder
				.comment("被标记目标的承伤增幅（%）。")
				.defineInRange("shared_mark_damage_percent", 10.0D, 0.0D, 100.0D);
		ARMOR_DURABILITY_CAP_DIVISOR = builder
				.comment("最大耐久除以此值，向上取整，再按配置区间限制。")
				.defineInRange("armor_durability_cap_divisor", 100, 1, 1000);
		ARMOR_DURABILITY_CAP_MIN = builder
				.comment("单次耐久损耗上限的最小值（点）。")
				.defineInRange("armor_durability_cap_min", 5, 1, 100);
		ARMOR_DURABILITY_CAP_MAX = builder
				.comment("单次耐久损耗上限的最大值（点）。")
				.defineInRange("armor_durability_cap_max", 6, 1, 100);
		builder.pop();

		builder.comment("星渊棱晶抽取、刷新与词条数值。").push("star_prism");
		STAR_PRISM_ENABLED = builder
				.comment("启用棱晶揭示、刷新、镶嵌和词条效果。")
				.define("enable", true);
		STAR_PRISM_STANDARD_TIER_I_WEIGHT = builder
				.comment("标准刷新抽到 I 阶词条的权重。")
				.defineInRange("standard_tier_i_weight", 70.0D, 0.0D, 1000.0D);
		STAR_PRISM_STANDARD_TIER_II_WEIGHT = builder
				.comment("标准刷新抽到 II 阶词条的权重。")
				.defineInRange("standard_tier_ii_weight", 25.0D, 0.0D, 1000.0D);
		STAR_PRISM_STANDARD_TIER_III_WEIGHT = builder
				.comment("标准刷新抽到 III 阶词条的权重。")
				.defineInRange("standard_tier_iii_weight", 5.0D, 0.0D, 1000.0D);
		STAR_PRISM_ADVANCED_TIER_I_WEIGHT = builder
				.comment("高级刷新抽到 I 阶词条的权重。")
				.defineInRange("advanced_tier_i_weight", 35.0D, 0.0D, 1000.0D);
		STAR_PRISM_ADVANCED_TIER_II_WEIGHT = builder
				.comment("高级刷新抽到 II 阶词条的权重。")
				.defineInRange("advanced_tier_ii_weight", 50.0D, 0.0D, 1000.0D);
		STAR_PRISM_ADVANCED_TIER_III_WEIGHT = builder
				.comment("高级刷新抽到 III 阶词条的权重。")
				.defineInRange("advanced_tier_iii_weight", 15.0D, 0.0D, 1000.0D);
		builder.push("weights");
		for (int i = 0; i < STAR_PRISM_AFFIX_WEIGHTS.length; i++) {
			var affix = StarPrismAffixes.all().get(i);
			builder.push(affix.category().id());
			STAR_PRISM_AFFIX_WEIGHTS[i] = builder
					.comment("该词条的抽取权重；0 仅阻止后续抽取。")
					.defineInRange(affix.id(), 1.0D, 0.0D, 1000.0D);
			builder.pop();
		}
		builder.pop();
		builder.push("values");
		for (int i = 0; i < STAR_PRISM_DOUBLE_VALUES.length; i++) {
			StarPrismConfigDefinitions.DoubleDef definition =
					StarPrismConfigDefinitions.DOUBLE_VALUES.get(i);
			String key = definition.key();
			int separator = key.lastIndexOf('.');
			String parent = key.substring(0, separator);
			builder.push(parent);
			STAR_PRISM_DOUBLE_VALUES[i] = builder
					.comment(definition.comment())
					.defineInRange(key.substring(separator + 1), definition.defaultValue(),
							definition.min(), definition.max());
			builder.pop(parent.split("\\.").length);
		}
		for (int i = 0; i < STAR_PRISM_INT_VALUES.length; i++) {
			StarPrismConfigDefinitions.IntDef definition =
					StarPrismConfigDefinitions.INT_VALUES.get(i);
			String key = definition.key();
			int separator = key.lastIndexOf('.');
			String parent = key.substring(0, separator);
			builder.push(parent);
			STAR_PRISM_INT_VALUES[i] = builder
					.comment(definition.comment())
					.defineInRange(key.substring(separator + 1), definition.defaultValue(),
							definition.min(), definition.max());
			builder.pop(parent.split("\\.").length);
		}
		builder.pop(3);

		builder.comment("模组专项适配与诊断输出。").push("compatibility");
		builder.comment("灾变限伤 Boss 的生命和承伤适配；TL0、未缩放和 NONE 保留原设。").push("cataclysm_boss_intake");
		CATACLYSM_INTAKE_ENABLED = builder
				.comment("启用灾变限伤 Boss 的 ST 适配。")
				.define("enabled", true);
		CATACLYSM_HEALTH = builder
				.comment("灾变限伤 Boss 的生命锚点倍率。先驱者默认用 1.0。")
				.defineInRange("health_multiplier", 0.60D, 0.01D, 10.0D);
		CATACLYSM_PEAK = builder
				.comment("灾变 Boss 受击后减伤的峰值（0.15 = 15%）。")
				.defineInRange("reduction_peak", 0.15D, 0.0D, 1.0D);
		CATACLYSM_OVERRIDES = builder
				.comment("每项：实体 ID,生命倍率,绝对生命锚点,减伤峰值,恢复时间（刻）。",
						"空字段继承默认，两种生命设置只能填一项；同一实体取第一项。",
						"例：cataclysm:the_harbinger,,35000,0.15,12")
				.defineListAllowEmpty("entity_overrides", List.of(),
						element -> com.summy.threat.combat.CataclysmBossIntake.parseOverride(element) != null);
		builder.pop();

		builder.comment("仅控制日志输出。").push("combat_log");
		LOG_PLAYER_TAKEN = builder
				.comment("记录玩家逐击承伤。关闭不影响战斗统计。")
				.define("log_player_taken", true);
		builder.pop(2);

		builder.comment("药水强度与静域范围；强效药水按两级结算。").push("potions");
		builder.comment("按目标当前状态等级结算，对称药效共用同一数值。").push("combat");
		POTION_MAGIC_POINTS = builder
				.comment("法障／破法每级增减的 ST 法抗（百分点）。")
				.defineInRange("magic_points_per_level", 15, 0, 100);
		POTION_HEALING_PERCENT = builder
				.comment("润生／枯生每级增减的治疗量（%）。")
				.defineInRange("healing_percent_per_level", 20, 0, 50);
		POTION_SHIELD_DAMAGE_PERCENT = builder
				.comment("破卫每级增加的卓越护盾承伤（%）。")
				.defineInRange("shield_damage_percent_per_level", 15, 0, 1000);
		builder.pop();
		builder.comment("范围在饮用时锁定；浮尘设置实时生效。").push("quiet_domain");
		QUIET_DOMAIN_SECTION_RADIUS = builder
				.comment("新静域向六面各延伸的范围（子区块）。0 仅含饮用处子区块。")
				.defineInRange("section_radius", 2, 0, 16);
		QUIET_DOMAIN_DUST_SAMPLES = builder
				.comment("每轮每名玩家的浮尘采样数（次）。0 关闭浮尘。")
				.defineInRange("dust_samples_per_player", 8, 0, 32);
		QUIET_DOMAIN_DUST_INTERVAL = builder
				.comment("两轮浮尘采样的间隔（刻）。")
				.defineInRange("dust_interval_ticks", 10, 2, 1200);
		QUIET_DOMAIN_DUST_SPAN = builder
				.comment("以玩家为中心的水平浮尘采样宽度（格）。")
				.defineInRange("dust_span_blocks", 12.0D, 0.0D, 32.0D);
		builder.pop(2);

		SPEC = builder.build();
	}

	private Config() {
	}

	private static BossCastValues defineBossCast(ForgeConfigSpec.Builder builder, String id, String title,
			double damage, int windup, int cooldown, String key, double reach, String comment) {
		builder.comment(title).push(id);
		var values = defineBossCastValues(builder, damage, windup, cooldown);
		defineBossReach(builder, id, key, reach, comment);
		builder.pop();
		return values;
	}

	private static void defineBossReach(ForgeConfigSpec.Builder builder, String id, String key, double reach, String comment) {
		BOSS_REACH.put(id, builder.comment(comment).defineInRange(key, reach, 0.25D, 48.0D));
	}

	public static double bossAbilityReach(String id) {
		var value = BOSS_REACH.get(id);
		return value == null ? 0.0D : value.get();
	}

	private static BossCastValues defineBossCastValues(ForgeConfigSpec.Builder builder,
			double damage, int windup, int cooldown) {
		return new BossCastValues(builder.comment("该能力的抽取权重。")
					.defineInRange("weight", 1.0D, 0.0D, 100.0D),
				builder.comment("受 TL 与生态档缩放前的基础伤害（点）。")
					.defineInRange("damage_base", damage, 0.0D, 10000.0D),
				builder.comment("能力起手时间（刻）。")
					.defineInRange("windup_ticks", windup, 0, 200),
				builder.comment("能力冷却（刻）。")
					.defineInRange("cooldown_ticks", cooldown, 0, 12000));
	}

	private static BossGuardValues defineBossGuardValues(ForgeConfigSpec.Builder builder,
			int cooldown, String reductionKey, double reduction) {
		return new BossGuardValues(builder.comment("该能力的抽取权重。")
					.defineInRange("weight", 1.0D, 0.0D, 100.0D),
				builder.comment("能力起手时间（刻）。")
					.defineInRange("windup_ticks", 12, 0, 200),
				builder.comment("能力冷却（刻）。")
					.defineInRange("cooldown_ticks", cooldown, 0, 12000),
				builder.comment("防护持续时间（刻）。")
					.defineInRange("duration_ticks", 80, 0, 12000),
				builder.comment(switch (reductionKey) {
					case "projectile_reduction_percent" -> "对投射物伤害的减免（%）。";
					case "melee_reduction_percent" -> "对近战伤害的减免（%）。";
					default -> "防护期间的减伤（%）。";
				}).defineInRange(reductionKey, reduction, 0.0D, 100.0D));
	}

	/** 三列法抗表均声明为 21 个独立配置值，禁止一列推导另一列。 */
	private static ForgeConfigSpec.DoubleValue[] defineMagicResistanceTable(
			ForgeConfigSpec.Builder builder, String prefix, String heading, String target, IntToDoubleFunction formula) {
		ForgeConfigSpec.DoubleValue[] values = new ForgeConfigSpec.DoubleValue[21];
		builder.comment(heading + "的逐级法抗。").push(prefix);
		for (int tl = 0; tl < values.length; tl++) {
			String comment = target + "在 TL" + tl + " 的法抗（%）。";
			values[tl] = defineCurvePoint(builder.comment(comment), tl, formula, 0.0D, 100.0D);
		}
		builder.pop();
		return values;
	}

	/** 保存曾写入 TOML 的完整精度值，迁移时只识别与其完全相同的点位。 */
	private static ForgeConfigSpec.DoubleValue defineCurvePoint(ForgeConfigSpec.Builder builder,
			int tl, IntToDoubleFunction formula, double min, double max) {
		double precise = formula.applyAsDouble(tl);
		double rounded = BigDecimal.valueOf(precise).setScale(2, RoundingMode.HALF_UP).doubleValue();
		var point = builder.defineInRange("tl" + tl, rounded, min, max);
		if (precise != rounded) {
			PRECISE_CURVE_DEFAULTS.put(List.copyOf(point.getPath()), precise);
		}
		return point;
	}

	static Map<List<String>, Double> preciseCurveDefaults() {
		return Map.copyOf(PRECISE_CURVE_DEFAULTS);
	}

	/** 将公式结果注册为可逐档覆盖的服务端配置表。 */
	private static ForgeConfigSpec.DoubleValue[] defineFormulaTable(ForgeConfigSpec.Builder builder,
			String group, String comment, IntToDoubleFunction formula, double min, double max) {
		builder.comment(comment + "。各等级可单独覆盖公式默认值。").push(group);
		ForgeConfigSpec.DoubleValue[] values = new ForgeConfigSpec.DoubleValue[21];
		for (int tl = 0; tl < values.length; tl++) {
			values[tl] = defineCurvePoint(builder.comment("TL" + tl + " 的" + comment + "。"),
					tl, formula, min, max);
		}
		builder.pop();
		return values;
	}
}
