package com.summy.threat.devcheck;

import com.mojang.authlib.GameProfile;
import com.summy.threat.SummyThreat;
import com.summy.threat.Config;
import com.summy.threat.eximus.EximusArchetypeEffects;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.leader.LeaderAbilityId;
import com.summy.threat.leader.LeaderAbilityState;
import com.summy.threat.leader.LeaderAuraEffects;
import com.summy.threat.legendary.LegendaryActionCombat;
import com.summy.threat.legendary.LegendaryActionContext;
import com.summy.threat.legendary.LegendaryActionId;
import com.summy.threat.legendary.LegendaryActionInstance;
import com.summy.threat.legendary.LegendaryActionMath;
import com.summy.threat.legendary.LegendaryActionRuntime;
import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.leader.LeaderTargeting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 专服回归使用真实生物和原生目标任务。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.DEDICATED_SERVER)
public final class SkillHostilityServerDevCheck {
	@SubscribeEvent
	public static void onStarted(ServerStartedEvent event) {
		if (!Boolean.getBoolean("summy_threat.skillhostilitycheck")) return;
		ServerLevel level = event.getServer().overworld();
		List<String> failures = new ArrayList<>();
		try {
			var a = EntityType.WITHER.create(level);
			var b = EntityType.ZOMBIE.create(level);
			var c = EntityType.ZOMBIE.create(level);
			var villager = EntityType.VILLAGER.create(level);
			var enderman = EntityType.ENDERMAN.create(level);
			var player = new ModePlayer(level);
			for (LivingEntity entity : List.of(a, b, c, villager, enderman, player)) {
				entity.setPos(0.5D, 100.0D, 0.5D);
			}
			a.setTarget(b);
			check(failures, "A→B 可攻击", LeaderTargeting.isTarget(a, b));
			check(failures, "B 不自动反向仇恨 A", !LeaderTargeting.isTarget(b, a));
			b.setTarget(a);
			check(failures, "B 有实际仇恨时可以反击 A", LeaderTargeting.isTarget(b, a));
			check(failures, "无关系不攻击", !LeaderTargeting.isTarget(b, c));
			b.setTarget(player);
			check(failures, "僵尸追玩家仍可攻击村民", LeaderTargeting.isTarget(b, villager));
			check(failures, "未激怒的末影人不攻击旁边的玩家", !LeaderTargeting.isTarget(enderman, player));
			check(failures, "正常生存玩家可被锁定", LeaderTargeting.isTarget(b, player));
			player.creative = true;
			check(failures, "有旧锁定的创造玩家也排除", !LeaderTargeting.isTarget(b, player));
			player.creative = false;
			player.spectator = true;
			check(failures, "有旧锁定的旁观玩家也排除", !LeaderTargeting.isTarget(b, player));
			check(failures, "旁观玩家不产生对外仇恨", !LeaderTargeting.isTarget(player, b));
			player.spectator = false;
			enderman.setTarget(player);
			check(failures, "激怒的末影人可以锁定玩家", LeaderTargeting.isTarget(enderman, player));
			var dragon = EntityType.ENDER_DRAGON.create(level);
			dragon.setPos(player.getX() - 8, player.getY(), player.getZ());
			dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
			check(failures, "龙巡航沿用原生玩家候选", LeaderTargeting.isTarget(dragon, player));
			dragon.getPhaseManager().setPhase(EnderDragonPhase.STRAFE_PLAYER);
			dragon.getPhaseManager().getPhase(EnderDragonPhase.STRAFE_PLAYER).setTarget(player);
			check(failures, "龙俯冲只读实际锁定", LeaderTargeting.currentTarget(dragon) == player);
			player.creative = true;
			check(failures, "龙的阶段目标不能绕过创造排除", !LeaderTargeting.isTarget(dragon, player));
			player.creative = false;
			Warden warden = EntityType.WARDEN.create(level);
			warden.setPos(player.getX() - 8, player.getY(), player.getZ());
			warden.increaseAngerAt(player, 100, false);
			check(failures, "监守者读取已达到攻击阈值的原生愤怒", LeaderTargeting.isTarget(warden, player));
			player.spectator = true;
			check(failures, "监守者的愤怒记录不能绕过旁观排除", !LeaderTargeting.isTarget(warden, player));
			player.spectator = false;
			Config.DIRECTIONAL_SKILL_HOSTILITY.set(false);
			player.creative = true;
			check(failures, "关闭开关也排除创造玩家", !LeaderTargeting.isTarget(b, player));
			player.creative = false;
			check(failures, "关闭开关恢复旧目标规则", LeaderTargeting.isTarget(enderman, player));
			Config.DIRECTIONAL_SKILL_HOSTILITY.set(true);
			Config.ENVIRONMENT_TIER_MODE.set(Config.TierMode.FREE);
			Config.ATK_SCALE_FREE.set(1.0D);
			ScalingState.refresh();
			support(level, failures);
			jade(level, player, failures);
		} catch (RuntimeException ex) {
			SummyThreat.LOGGER.error("[SKILL-HOSTILITY] 测试异常", ex);
			failures.add(ex.toString());
		}
		if (failures.isEmpty()) SummyThreat.LOGGER.info("[SKILL-HOSTILITY] PASS");
		else SummyThreat.LOGGER.error("[SKILL-HOSTILITY] FAIL {}", failures);
		event.getServer().halt(false);
	}

	private static void support(ServerLevel level, List<String> failures) {
		Mob a = spawn(level, EntityType.ZOMBIE, -4);
		Mob c = spawn(level, EntityType.ZOMBIE, -2);
		Mob target = spawn(level, EntityType.ZOMBIE, -3);
		long now = level.getGameTime();
		var perks = List.of(LeaderAbilityId.COMMAND_AURA, LeaderAbilityId.BASTION_AURA);
		for (Mob source : List.of(a, c)) {
			source.getPersistentData().putBoolean(MonsterScaler.TAG_LEADER, true);
			LeaderAbilityState.setAbilities(source, perks);
		}
		double base = target.getAttributeValue(Attributes.ATTACK_DAMAGE);
		LeaderAuraEffects.tickLeader(a, now);
		LeaderAuraEffects.tickLeader(c, now);
		check(failures, "双来源号令不叠加", near(target.getAttributeValue(Attributes.ATTACK_DAMAGE), base * 1.1D));
		a.setTarget(target);
		check(failures, "仅撤销 A，C 的号令仍在", near(target.getAttributeValue(Attributes.ATTACK_DAMAGE), base * 1.1D));
		var hit = new LivingDamageEvent(target, target.damageSources().magic(), 20F);
		LeaderAuraEffects.onLivingDamage(hit);
		check(failures, "C 的壁垒仍在", near(hit.getAmount(), 18));
		c.setTarget(target);
		check(failures, "双方敌对后同刻清除号令", near(target.getAttributeValue(Attributes.ATTACK_DAMAGE), base));
		hit = new LivingDamageEvent(target, target.damageSources().magic(), 20F);
		LeaderAuraEffects.onLivingDamage(hit);
		check(failures, "双方敌对后同刻清除壁垒", near(hit.getAmount(), 20));
		for (Mob guardian : List.of(a, c)) guardian.getPersistentData().putString(MonsterScaler.TAG_ARCHETYPE, "guardian");
		c.setTarget(null);
		c.setPos(target.getX() - 3, target.getY(), target.getZ());
		hit = new LivingDamageEvent(target, target.damageSources().magic(), 20F);
		EximusArchetypeEffects.onGuardianDamage(hit);
		check(failures, "守护跳过更近的敌对来源", near(hit.getAmount(), 2) && near(a.getHealth(), 1000) && c.getHealth() < 1000);
		c.setTarget(target);
		hit = new LivingDamageEvent(target, target.damageSources().magic(), 20F);
		EximusArchetypeEffects.onGuardianDamage(hit);
		check(failures, "敌对守护不再转伤", near(hit.getAmount(), 20));
		for (Mob entity : List.of(a, c, target)) entity.discard();
	}

	private static void jade(ServerLevel level, ModePlayer player, List<String> failures) {
		Mob caster = spawn(level, EntityType.ZOMBIE, 0);
		Mob victim = spawn(level, EntityType.COW, 8);
		caster.getPersistentData().putInt(MonsterScaler.TAG_TL, 20);
		caster.setTarget(victim);
		var handler = LegendaryActionRuntime.handlers().handler(LegendaryActionId.JADE_LIGHT).orElseThrow();
		var context = new LegendaryActionContext(level, caster, victim, LegendaryActionId.JADE_LIGHT, caster.position(), false);
		var instance = handler.start(context);
		if (instance == null) throw new IllegalStateException("翠玉未开始");
		for (int age = 0; age <= 80; age++) {
			float before = victim.getHealth();
			victim.invulnerableTime = 0;
			check(failures, "翠玉正常存续 " + age, instance.tick(context, age));
			double expected = age >= 30 && (age - 30) % 10 == 0 ? 12 * (1 << ((age - 30) / 10)) : 0;
			if (expected != 0) SummyThreat.LOGGER.info("[JADE-FORMAL] age={} health={}->{} expected={}", age, before, victim.getHealth(), expected);
			check(failures, "翠玉扣血 " + age, near(before - victim.getHealth(), expected));
		}
		instance.stop(context, LegendaryActionInstance.StopReason.COMPLETED);
		victim.discard();
		player.setPos(caster.getX() + 8, caster.getY(), caster.getZ());
		level.addNewPlayer(player);
		caster.setTarget(player);
		caster.setNoAi(false);
		context = new LegendaryActionContext(level, caster, player, LegendaryActionId.JADE_LIGHT, caster.position(), false);
		instance = handler.start(context);
		if (instance == null) throw new IllegalStateException("跟踪玩家的翠玉未开始");
		var friendly = spawn(level, EntityType.COW, 8);
		friendly.setTarget(caster);
		for (int age = 0; age <= 30; age++) {
			if (age == 29) player.setPos(player.getX() + 8, player.getY(), player.getZ());
			check(failures, "翠玉追踪玩家存续 " + age, instance.tick(context, age));
		}
		check(failures, "翠玉不误伤仅反向仇恨的单位", near(friendly.getHealth(), 1000));
		var enemy = spawn(level, EntityType.COW, 10.15);
		caster.setLastHurtByMob(enemy);
		check(failures, "原生复仇名单在当前目标不同的情况下生效", LeaderTargeting.isTarget(caster, enemy));
		for (int age = 31; age <= 40; age++) instance.tick(context, age);
		check(failures, "翠玉接触非当前目标但有复仇仇恨时扣 12", near(enemy.getHealth(), 988));
		SummyThreat.LOGGER.info("[JADE-FORMAL] 反向友军={}、复仇名单目标={}", friendly.getHealth(), enemy.getHealth());
		player.creative = true;
		check(failures, "切创造立即结束锁定", !instance.tick(context, 41));
		check(failures, "创造玩家不受直接伤害入口影响", !LegendaryActionCombat.hit(context, player,
				LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, 12));
		player.creative = false;
		player.spectator = true;
		check(failures, "旁观玩家不受直接伤害入口影响", !LegendaryActionCombat.hit(context, player,
				LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, 12));
		instance.stop(context, LegendaryActionInstance.StopReason.COMPLETED);
		friendly.discard();
		player.spectator = false;
		level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		Mob shielded = spawn(level, EntityType.ZOMBIE, 8);
		shielded.getPersistentData().putBoolean(MonsterScaler.TAG_EXIMUS, true);
		shielded.getPersistentData().putDouble(EximusShield.TAG_SHIELD, 40);
		shielded.getPersistentData().putDouble(EximusShield.TAG_SHIELD_MAX, 40);
		caster.setNoAi(true);
		caster.setTarget(shielded);
		context = new LegendaryActionContext(level, caster, shielded, LegendaryActionId.JADE_LIGHT, caster.position(), false);
		instance = handler.start(context);
		if (instance == null) throw new IllegalStateException("护盾对照未起手");
		instance.tick(context, 30);
		double remaining = EximusShield.current(shielded);
		check(failures, "翠玉只扣卓越护盾、不扣血", remaining < 40 && near(shielded.getHealth(), 1000));
		shielded.getPersistentData().putDouble(EximusShield.TAG_SHIELD, 0);
		shielded.invulnerableTime = 0;
		instance.tick(context, 40);
		check(failures, "只扣卓越盾未累积伤害", near(shielded.getHealth(), 988));
		check(failures, "非玩家无倍率上限", LegendaryActionMath.jadeMultiplier(12, false) == 4096);
		check(failures, "玩家倍率继续钳制到 12", LegendaryActionMath.jadeMultiplier(12, true) == 12);
		SummyThreat.LOGGER.info("[JADE-FORMAL] 首次只扣盾、40→{}，第二次生命 1000→{}", remaining, shielded.getHealth());
		instance.stop(context, LegendaryActionInstance.StopReason.COMPLETED);
		shielded.discard();
		enemy.discard();
		for (var visual : level.getEntitiesOfClass(ThreatVisualEntity.class,
				caster.getBoundingBox().inflate(32))) visual.discard();
		Mob first = spawn(level, EntityType.COW, 8);
		Mob second = spawn(level, EntityType.COW, 8.1);
		caster.setNoAi(false);
		caster.setTarget(first);
		caster.setLastHurtByMob(second);
		context = new LegendaryActionContext(level, caster, first, LegendaryActionId.JADE_LIGHT, caster.position(), false);
		instance = handler.start(context);
		if (instance == null) throw new IllegalStateException("双柱对照未起手");
		long beams = level.getEntitiesOfClass(ThreatVisualEntity.class,
				first.getBoundingBox().inflate(2), visual -> !visual.isRemoved()).size();
		check(failures, "确实产生两根翠玉柱", beams == 2);
		second.setPos(second.getX() + 12, second.getY(), second.getZ());
		instance.tick(context, 30);
		check(failures, "同一周期两柱不重复命中", near(first.getHealth(), 988) && near(second.getHealth(), 1000));
		SummyThreat.LOGGER.info("[JADE-FORMAL] 双柱={}，同周期交叠目标生命={}，旁侧目标生命={}", beams, first.getHealth(), second.getHealth());
		instance.stop(context, LegendaryActionInstance.StopReason.COMPLETED);
		for (Mob entity : List.of(caster, first, second)) entity.discard();
	}

	private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, double offset) {
		T mob = type.create(level);
		var spawn = level.getSharedSpawnPos();
		mob.setNoAi(true);
		mob.setNoGravity(true);
		mob.setPos(spawn.getX() + 0.5 + offset, spawn.getY() + 8, spawn.getZ() + 0.5);
		if (!level.addFreshEntity(mob)) throw new IllegalStateException("无法添加回归实体 " + type);
		mob.getPersistentData().remove(MonsterScaler.TAG_SCALED);
		mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
		mob.setHealth(1000);
		return mob;
	}

	private static boolean near(double actual, double expected) {
		return Math.abs(actual - expected) < 0.01;
	}

	private static void check(List<String> failures, String name, boolean pass) {
		if (!pass) failures.add(name);
	}

	private static final class ModePlayer extends FakePlayer {
		boolean creative;
		boolean spectator;
		ModePlayer(ServerLevel level) {
			super(level, new GameProfile(UUID.randomUUID(), "SkillTargetCheck"));
		}

		@Override public boolean isCreative() { return creative; }
		@Override public boolean isSpectator() { return spectator; }
	}
}
