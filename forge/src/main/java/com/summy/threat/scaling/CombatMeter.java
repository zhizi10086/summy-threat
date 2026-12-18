package com.summy.threat.scaling;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.mixin.LivingHealthAccessor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 伤害计量：为"实机校准"提供数据（有效 DPS、击杀耗时、无视护甲占比、承伤、致死次数）。
 *
 * <p>只统计与"被本模组数值化过的怪"相关的战斗：
 * <ul>
 *     <li>玩家 → TL 怪：逐目标记录首次命中时间、总伤害、无视护甲伤害；击杀时输出一行 INFO 日志。</li>
 *     <li>怪 → 玩家：记录单次伤害（最大 / 平均 / 次数）与玩家致死次数。</li>
 * </ul>
 *
 * <p>读取 {@link LivingDamageEvent} 的最终值，并接受外部入口通知的事件后实际生命扣减。
 */
public final class CombatMeter {
	private static final ResourceKey<DamageType> HARDCORE_REVIVAL_TIMEOUT = ResourceKey.create(
			Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("hardcorerevival", "not_rescued_in_time"));

	/** 单个目标（被数值化的怪）的战斗记录 */
	private static final class Target {
		long firstTick = -1L;
		long lastHitTick;
		double dealt;
		double bypass;
		double shieldAbsorbed;
	}

	/** 单个玩家的统计 */
	public static final class Stats {
		public double windowDealt;
		public long windowStartTick = -1L;
		public int kills;
		public double lastKillSeconds = -1.0D;
		public double lastKillHp;
		public double lastKillDps = -1.0D;
		public double lastKillBypassShare;
		public double lastKillShield;
		public double takenMax;
		public double takenSum;
		public int takenCount;
		public int deaths;
	}

	private static final Map<UUID, Target> TARGETS = new HashMap<>();
	private static final Map<UUID, Stats> PLAYERS = new HashMap<>();

	private CombatMeter() {
	}

	public static Stats stats(Player player) {
		return PLAYERS.computeIfAbsent(player.getUUID(), id -> new Stats());
	}

	public static void reset(Player player) {
		PLAYERS.remove(player.getUUID());
	}

	// 在减伤与护盾监听器处理之后读取本次伤害，计量不修改结算。
	@SubscribeEvent(priority = EventPriority.MONITOR)
	public static void onDamage(LivingDamageEvent event) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null) {
			return;
		}
		LivingEntity victim = event.getEntity();
		// 击杀瞬间的后续伤害（多段伤害的后段等）会落在已死亡的实体上：若继续登记，
		// 计量目标会被重建，同 tick 的二次死亡事件就会再打一条"0.00s / DPS −1.00"残影日志。
		// 击杀本体那次 LivingDamageEvent 在扣血前触发（生命 > 0），不受这条保护影响。
		if (victim.isDeadOrDying()) {
			return;
		}
		Entity attacker = event.getSource().getEntity();
		double healthDamage = event.getAmount();
		// 磁吸高速弹可能远超玩家剩余生命；承伤只记本笔实际可扣部分。
		if (victim instanceof Player && event.getSource() instanceof com.summy.threat.legendary.MagneticFlight.Redirected) {
			healthDamage = Math.min(healthDamage, victim.getHealth());
		}
		double absorbed = 0.0D;
		if (victim.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED) && attacker instanceof Player) {
			// 事件在扣血前触发，生命伤害按当前生命封顶；护盾独立计入。
			absorbed = EximusShield.consumeAbsorbed(victim);
			healthDamage = Math.min(Math.max(0.0D, healthDamage), Math.max(0.0D, victim.getHealth()));
		}
		recordDamage(victim, event.getSource(), healthDamage, absorbed, server.getTickCount());
	}

	/** 事件外补差已经扣血，直接追加调用方提供的实际扣减，不读取待计护盾。 */
	public static void recordExternalHealthDamage(LivingEntity victim, DamageSource source, float healthDamage) {
		if (victim == null || source == null || !Float.isFinite(healthDamage) || healthDamage <= 0.0F
				|| !(victim.level() instanceof ServerLevel level) || !level.getServer().isSameThread()
				|| victim.isRemoved() || ((LivingHealthAccessor) victim).summyThreat$isDead()) {
			return;
		}
		recordDamage(victim, source, healthDamage, 0.0D, level.getServer().getTickCount());
	}

	private static void recordDamage(LivingEntity victim, DamageSource source, double healthDamage,
			double absorbed, long now) {
		Entity attacker = source.getEntity();
		boolean bypass = source.is(DamageTypeTags.BYPASSES_ARMOR);

		if (victim.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED) && attacker instanceof Player player) {
			double counted = healthDamage + absorbed;
			if (!(counted > 0.0D)) {
				return;
			}
			Target target = TARGETS.computeIfAbsent(victim.getUUID(), id -> new Target());
			if (target.firstTick < 0L) {
				target.firstTick = now;
			}
			target.lastHitTick = now;
			target.dealt += counted;
			target.shieldAbsorbed += absorbed;
			if (bypass) {
				target.bypass += counted;
			}
			Stats s = stats(player);
			if (s.windowStartTick < 0L) {
				s.windowStartTick = now;
			}
			s.windowDealt += counted;
			return;
		}

		// HR 用极大伤害值执行倒地超时；它只走死亡统计，不计入普通承伤。
		if (healthDamage > 0.0D && victim instanceof Player player && attacker != null
				&& attacker.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				&& !source.is(HARDCORE_REVIVAL_TIMEOUT)) {
			Stats s = stats(player);
			s.takenSum += healthDamage;
			s.takenCount++;
			s.takenMax = Math.max(s.takenMax, healthDamage);
			// 逐击承伤日志（效仿 SRA 的 log_trigger）：只影响日志输出，不影响统计与结算
			if (Config.SPEC.isLoaded() && Config.LOG_PLAYER_TAKEN.get()) {
				SummyThreat.LOGGER.info(
						"[Summy Threat] 玩家承伤 {}：{} 点（攻击者 {}，TL {}，类型 {}），生命 {}/{}，吸收 {}，累计第 {} 次（单次最大 {}）",
						player.getGameProfile().getName(), fmt(healthDamage), attacker.getName().getString(),
						tlOf(attacker), source.getMsgId(), fmt(player.getHealth()), fmt(player.getMaxHealth()),
						fmt(player.getAbsorptionAmount()), s.takenCount, fmt(s.takenMax));
			}
		}
	}

	@SubscribeEvent
	public static void onDeath(LivingDeathEvent event) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null) {
			return;
		}
		long now = server.getTickCount();
		LivingEntity victim = event.getEntity();
		Entity killer = event.getSource().getEntity();

		if (victim.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)) {
			Target target = TARGETS.remove(victim.getUUID());
			// dealt > 0：排除"击杀瞬间残留伤害重建出的空记录"，避免残影日志、击杀数翻倍与
			// "最近一次"被 0.00s 记录覆盖；真正的秒杀（dealt > 0）仍照常记录。
			if (killer instanceof Player player && target != null && target.firstTick >= 0L && target.dealt > 0.0D) {
				double seconds = (now - target.firstTick) / 20.0D;
				double dps = seconds > 0.0D ? target.dealt / seconds : -1.0D;
				double bypassShare = target.dealt > 0.0D ? target.bypass / target.dealt : 0.0D;
				Stats s = stats(player);
				s.kills++;
				s.lastKillSeconds = seconds;
				s.lastKillHp = victim.getMaxHealth();
				s.lastKillDps = dps;
				s.lastKillBypassShare = bypassShare;
				s.lastKillShield = target.shieldAbsorbed;
				SummyThreat.LOGGER.info(
						"[Summy Threat] 击杀 {}（TL {}）：最大生命 {}，耗时 {}s，有效 DPS {}，无视护甲占比 {}，护盾吸收 {}",
						victim.getName().getString(), victim.getPersistentData().getInt(MonsterScaler.TAG_TL),
						fmt(victim.getMaxHealth()), fmt(seconds), fmt(dps), pct(bypassShare),
						fmt(target.shieldAbsorbed));
			}
			return;
		}

		if (victim instanceof Player player && killer != null
				&& killer.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)) {
			Stats s = stats(player);
			s.deaths++;
			if (Config.SPEC.isLoaded() && Config.LOG_PLAYER_TAKEN.get()) {
				SummyThreat.LOGGER.info(
						"[Summy Threat] 玩家被 TL 怪击杀：{}（会话累计：受击 {} 次 / 总伤 {} / 最大 {}；死亡 {} 次）",
						player.getGameProfile().getName(), s.takenCount, fmt(s.takenSum), fmt(s.takenMax), s.deaths);
			}
		}
	}

	/** 攻击者的 TL（未数值化时显示 —） */
	private static String tlOf(Entity attacker) {
		return attacker.getPersistentData().contains(MonsterScaler.TAG_TL)
				? String.valueOf(attacker.getPersistentData().getInt(MonsterScaler.TAG_TL)) : "—";
	}

	/** 服务器重新开服时，两种统计同时重置，避免沿用旧 tick 基准。 */
	@SubscribeEvent
	public static void onServerAboutToStart(ServerAboutToStartEvent event) {
		TARGETS.clear();
		PLAYERS.clear();
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		TARGETS.clear();
		PLAYERS.clear();
	}

	@SubscribeEvent
	public static void onEntityLeave(EntityLeaveLevelEvent event) {
		Entity entity = event.getEntity();
		if (!event.getLevel().isClientSide() && entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) {
			TARGETS.remove(entity.getUUID());
		}
	}

	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase == TickEvent.Phase.END) {
			long now = event.getServer().getTickCount();
			TARGETS.values().removeIf(target -> now - target.lastHitTick >= 600);
		}
	}

	/** 最近窗口的实际 DPS（窗口内伤害 ÷ 窗口已过秒数） */
	public static double windowDps(Stats stats, long nowTick) {
		if (stats.windowStartTick < 0L || stats.windowDealt <= 0.0D) {
			return -1.0D;
		}
		double seconds = (nowTick - stats.windowStartTick) / 20.0D;
		return seconds > 0.0D ? stats.windowDealt / seconds : -1.0D;
	}

	public static String fmt(double value) {
		return String.format("%.2f", value);
	}

	public static String pct(double ratio) {
		return String.format("%.1f%%", ratio * 100.0D);
	}
}
