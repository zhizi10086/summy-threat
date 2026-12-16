package com.summy.threat.scaling;

import com.summy.threat.Config;
import net.minecraftforge.common.ForgeConfigSpec;
import com.summy.threat.scaling.ThreatLevelTables.Tail;
import net.minecraftforge.fml.ModList;

/**
 * 运行期缩放状态：生态档位、两维系数（r_hp / r_atk）、全局 TL，以及数值表读取。
 *
 * <p>口径见内部《Summy Threat — 核心数值系统交接文档》：
 * <ul>
 *     <li>§5.0 生态分档：none / sr / se / sr_apocrypha / se_sr / full / free；none 档怪物侧整体短路。</li>
 *     <li>缩放公式 {@code v' = 1 + (v − 1) × r}；TL 0 恒为原版（M(0) = A(0) = 1.0）。</li>
 *     <li>§4 怪物护甲表（按 TL）——数值稳定，直接以常量保存。</li>
 * </ul>
 *
 * <p>TL 来源：{@code global_tl = -2} 关闭接管；{@code -1} 使用 PCF/CDF 自动计算；
 * {@code 0~max_tl} 为手动覆盖（调试 / 测试）。
 */
public final class ScalingState {
	/** 预设档位 + 手动自由档；SRA 强制依赖 SR，故"仅 SRA"不存在。 */
	public enum Tier { NONE, SR, SE, SR_APOCRYPHA, SE_SR, FULL, FREE }

	private static boolean initialized;
	private static Tier tier = Tier.NONE;
	private static double rHp = 1.0D;
	private static double rAtk = 1.0D;
	private static int globalTl = -1;
	private static int loadedMaximum = 20;
	private static NoMercy preset = NoMercy.OFF;

	public static NoMercy preset() {
		ensureInit();
		return preset;
	}

	public static boolean noMercy(int tl) {
		return tl > 0 && preset() != NoMercy.OFF && enabled();
	}

	public static int maxTl() {
		return Config.SPEC.isLoaded() ? Config.NO_MERCY.get().maximum(Config.SCALING_MAX_TL.get()) : 20;
	}

	public static int loadedMaximum() { return loadedMaximum; }

	/** 高等级只读第 20 档基准，不用实体等级直接下标访问旧表。 */
	public static double value(ForgeConfigSpec.DoubleValue[] table, int tl, Tail tail) {
		int level = clampTl(tl);
		return tail.extend(table[Math.min(20, level)].get(), level);
	}

	private ScalingState() {
	}

	/** 配置加载 / 重载 / 档位命令后调用：重判档位、刷新系数与全局 TL 默认值 */
	public static void refresh() {
		if (!Config.SPEC.isLoaded()) {
			// 配置尚未加载：保持默认（none / 系数 1.0 / TL 关闭），避免受伤流程里抛异常
			preset = NoMercy.OFF;
			initialized = false;
			return;
		}
		Config.TierMode mode = Config.ENVIRONMENT_TIER_MODE.get();
		tier = (mode == Config.TierMode.AUTO) ? detect() : Tier.valueOf(mode.name());
		preset = Config.NO_MERCY.get();
		// 明确选 NONE 仍停用；无赦不依赖其他 Summy 模组或生态压缩。
		if (preset != NoMercy.OFF && mode == Config.TierMode.AUTO) tier = Tier.FULL;
		switch (tier) {
			case SR -> {
				rHp = Config.HP_SCALE_SR.get();
				rAtk = Config.ATK_SCALE_SR.get();
			}
			case SE -> {
				rHp = Config.HP_SCALE_SE.get();
				rAtk = Config.ATK_SCALE_SE.get();
			}
			case SR_APOCRYPHA -> {
				rHp = Config.HP_SCALE_SR_APOCRYPHA.get();
				rAtk = Config.ATK_SCALE_SR_APOCRYPHA.get();
			}
			case SE_SR -> {
				rHp = Config.HP_SCALE_SE_SR.get();
				rAtk = Config.ATK_SCALE_SE_SR.get();
			}
			case FULL -> {
				rHp = Config.HP_SCALE_FULL.get();
				rAtk = Config.ATK_SCALE_FULL.get();
			}
			case FREE -> {
				rHp = Config.HP_SCALE_FREE.get();
				rAtk = Config.ATK_SCALE_FREE.get();
			}
			case NONE -> {
				// 短路档：系数不参与计算（保持 1.0，避免误用）
				rHp = 1.0D;
				rAtk = 1.0D;
			}
		}
		if (preset != NoMercy.OFF) rHp = rAtk = 1.0D;
		loadedMaximum = maxTl();
		globalTl = Config.SCALING_GLOBAL_TL.get();
		initialized = true;
	}

	/**
	 * 只刷新档位与两维系数，保留运行期用 /summythreat tl 设置的全局 TL。
	 * 供 free 参数写入使用，避免改一个 PCF 数值就把当前 TL 覆盖回配置默认值。
	 */
	public static void refreshPreservingTl() {
		int previous = globalTl;
		refresh();
		if (initialized) {
			globalTl = Math.min(previous, maxTl());
		}
	}

	/** 事件里调用；配置尚未加载时先补一次（例如世界加载早于 ServerStartedEvent） */
	public static void ensureInit() {
		if (!initialized) {
			refresh();
		}
	}

	private static Tier detect() {
		boolean se = isLoaded("summy_enchantment");
		boolean sr = isLoaded("summy_reliquary");
		boolean sra = isLoaded("summy_reliquary_apocrypha");
		if (!se && !sr && !sra) {
			return Tier.NONE;
		}
		if (se && sr && sra) {
			return Tier.FULL;
		}
		if (se && sr) {
			return Tier.SE_SR;
		}
		if (se) {
			return Tier.SE;
		}
		if (sr && sra) {
			return Tier.SR_APOCRYPHA;
		}
		return Tier.SR;
	}

	private static boolean isLoaded(String modId) {
		ModList list = ModList.get();
		return list != null && list.isLoaded(modId);
	}

	public static Tier tier() {
		ensureInit();
		return tier;
	}

	public static double rHp() {
		ensureInit();
		return rHp;
	}

	public static double rAtk() {
		ensureInit();
		return rAtk;
	}

	public static int globalTl() {
		ensureInit();
		return globalTl;
	}

	public static void setGlobalTl(int tl) {
		ensureInit();
		ThreatLevelTables.validate(maxTl(), tl);
		globalTl = tl;
	}

	/** 是否接管怪物侧：档位不是 none，且未设置完全关闭（-2）。 */
	public static boolean enabled() {
		ensureInit();
		return tier != Tier.NONE && globalTl != -2;
	}

	/** 缩放公式 v' = 1 + (v − 1) × r */
	public static double scale(double v, double r) {
		return 1.0D + (v - 1.0D) * r;
	}

	public static int clampTl(int tl) {
		return Math.max(0, Math.min(maxTl(), tl));
	}

	// ================= 数值表读取（已含档位缩放） =================

	public static double healthMultiplier(int tl) {
		return scale(value(Config.HEALTH_MULTIPLIER_PER_TL, tl, Tail.HEALTH), rHp());
	}

	/** 普通单位独立生命曲线，不改变卓越者、首领或 Boss 的共享基准。 */
	public static double normalHealthMultiplier(int tl) {
		return scale(value(Config.NORMAL_HEALTH_MULTIPLIER_PER_TL, tl, Tail.NORMAL_HEALTH), rHp());
	}

	public static double attackMultiplier(int tl) {
		return scale(value(Config.ATTACK_MULTIPLIER_PER_TL, tl, Tail.ATTACK), rAtk());
	}

	/** 普通单位独立攻击曲线；固定技能的共享相对倍率仍读既有攻击基准。 */
	public static double normalAttackMultiplier(int tl) {
		return scale(value(Config.NORMAL_ATTACK_MULTIPLIER_PER_TL, tl, Tail.NORMAL_ATTACK), rAtk());
	}

	/** 未叠加 r_atk 的原始 A(TL) 表值，供原型技能按文档公式单独计算。 */
	public static double rawAttackMultiplier(int tl) {
		return value(Config.ATTACK_MULTIPLIER_PER_TL, tl, Tail.ATTACK);
	}

	/** 定值技能相对 TL20 的攻击比例 A(TL) / A(20)；基准为 0 时按零伤害处理。 */
	public static double relativeAttackMultiplier(int tl) {
		if (noMercy(tl)) return NoMercy.attack(clampTl(tl)) / NoMercy.attack(20);
		double baseline = rawAttackMultiplier(20);
		return baseline > 0.0D ? rawAttackMultiplier(tl) / baseline : 0.0D;
	}

	public static double eximusMultiplier(int tl) {
		int level = clampTl(tl);
		double multiplier = scale(value(Config.EXIMUS_HEALTH_MULTIPLIER_PER_TL, level, Tail.EXIMUS), rHp());
		// 仅 SE 的上半段降低本体生命，保留 TL10 及以下的耐久。
		return tier() == Tier.SE && level > 10 ? multiplier * (1.0D - 0.05D * (Math.min(level, 20) - 10)) : multiplier;
	}

	/** 怪物护甲表值（未缩放——档位压缩在减伤计算里做，见 ArmorDamageFormula） */
	public static double armorValue(int tl) {
		return value(Config.MONSTER_ARMOR_PER_TL, tl, Tail.ARMOR);
	}

	public static double toughnessValue(int tl) {
		return value(Config.MONSTER_TOUGHNESS_PER_TL, tl, Tail.TOUGHNESS);
	}
}
