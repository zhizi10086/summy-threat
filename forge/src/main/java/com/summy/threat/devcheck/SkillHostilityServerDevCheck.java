package com.summy.threat.devcheck;

import com.mojang.authlib.GameProfile;
import com.summy.threat.SummyThreat;
import com.summy.threat.Config;
import com.summy.threat.ability.AbilityEffects;
import com.summy.threat.api.ThreatConfigApi;
import com.summy.threat.combat.ArmorShred;
import com.summy.threat.leader.LeaderActiveEffects;
import com.summy.threat.eximus.EximusArchetype;
import com.summy.threat.leader.LeaderAbilityPool;
import com.summy.threat.legendary.LegendaryActionPool;
import com.summy.threat.legendary.LegendaryBossProfile;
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
import net.minecraftforge.event.entity.living.LivingEvent;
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
			configuredSkills(level, failures);
			configuredFrost(level, failures);
			configuredCorrosion(level, failures);
			configuredHorizon(level, failures);
			configuredCollapseField(level, failures);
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

	private static void configuredSkills(ServerLevel level, List<String> failures) {
		var changes = new java.util.LinkedHashMap<String, Object>();
		changes.put("skills.tl_abilities.swift.speed_bonus", 0.4D);
		changes.put("skills.leader_abilities.command_aura.radius", 3.0D);
		changes.put("skills.leader_abilities.command_aura.attack_bonus", 0.25D);
		String jade = "skills.legendary_actions.jade_light.";
		changes.put(jade + "damage_base", 7.0D);
		changes.put(jade + "windup_ticks", 40);
		changes.put(jade + "duration_ticks", 12);
		changes.put(jade + "hit_interval_ticks", 6);
		changes.put(jade + "radius", 1.5D);
		changes.put(jade + "burn_seconds", 0);
		for (var path : ThreatConfigApi.keys("skills")) {
			if (!path.endsWith(".weight") || path.startsWith("skills.boss_")) continue;
			changes.put(path, ThreatConfigApi.defaultValue(path) instanceof Integer ? (Number) 0 : 0.0D);
		}
		ThreatConfigApi.setMany(changes);
		var random = level.getRandom();
		check(failures, "TL 全零不抽取", AbilityEffects.roll(20, 1, random, true).isEmpty());
		check(failures, "卓越原型全零不抽取", EximusArchetype.random(random) == null);
		check(failures, "首领全零不抽取", LeaderAbilityPool.roll(20, random).isEmpty());
		check(failures, "传奇动作全零不抽取", LegendaryActionPool.roll(LegendaryBossProfile.wither(), random) == null);
		ThreatConfigApi.set("skills.leader_abilities.hunt_ray.weight", 1.0D);
		check(failures, "首领无光环只抽仍开放的主动", LeaderAbilityPool.roll(20, random).equals(List.of(LeaderAbilityId.HUNT_RAY)));
		var leader = spawn(level, EntityType.ZOMBIE, 0);
		var ally = spawn(level, EntityType.ZOMBIE, 2);
		var out = spawn(level, EntityType.ZOMBIE, 4);
		var target = spawn(level, EntityType.COW, 8);
		leader.getPersistentData().putInt(MonsterScaler.TAG_TL, 20);
		AbilityEffects.setAbilities(ally, 20, "swift");
		check(failures, "零权重仍可显式指定，迅捷读取 40%", near(ally.getAttributeValue(Attributes.MOVEMENT_SPEED),
				ally.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * 1.4D));
		leader.getPersistentData().putBoolean(MonsterScaler.TAG_LEADER, true);
		LeaderAbilityState.setAbilities(leader, List.of(LeaderAbilityId.COMMAND_AURA));
		LeaderAuraEffects.tickLeader(leader, level.getGameTime());
		double inAttack = ally.getAttributeValue(Attributes.ATTACK_DAMAGE);
		double outAttack = out.getAttributeValue(Attributes.ATTACK_DAMAGE);
		check(failures, "号令 3 格内 +25%", near(inAttack, ally.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) * 1.25D));
		check(failures, "号令 3 格外不生效", near(outAttack, out.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)));
		leader.setTarget(target);
		// 旧光柱可能仍在淡出，用实体 ID 区分本次起手生成的光柱。
		var priorBeams = level.getEntitiesOfClass(ThreatVisualEntity.class, target.getBoundingBox().inflate(2),
				v -> v.visualId().equals("jade_light")).stream().map(ThreatVisualEntity::getId).collect(java.util.stream.Collectors.toSet());
		var context = new LegendaryActionContext(level, leader, target, LegendaryActionId.JADE_LIGHT, leader.position(), false);
		var cast = LegendaryActionRuntime.handlers().handler(LegendaryActionId.JADE_LIGHT).orElseThrow().start(context);
		if (cast == null) throw new IllegalStateException("配置翠玉未起手");
		var beam = level.getEntitiesOfClass(ThreatVisualEntity.class, target.getBoundingBox().inflate(2),
				v -> v.visualId().equals("jade_light") && !priorBeams.contains(v.getId())).stream().findFirst().orElseThrow();
		check(failures, "翠玉代理同步 1.5 格", near(beam.radius(), 1.5));
		ThreatConfigApi.set(jade + "damage_base", 11.0D);
		check(failures, "翠玉第 39 刻仍预警", cast.tick(context, 39) && near(target.getHealth(), 1000));
		check(failures, "翠玉第 40 刻按起手快照扣 7", cast.tick(context, 40) && near(target.getHealth(), 993));
		check(failures, "翠玉第 45 刻尚未第二击", cast.tick(context, 45) && near(target.getHealth(), 993));
		target.invulnerableTime = 0;
		check(failures, "翠玉第 46 刻第二击扣 14", cast.tick(context, 46) && near(target.getHealth(), 979));
		check(failures, "翠玉第 52 刻结束", !cast.tick(context, 52));
		check(failures, "翠玉 0 秒燃烧不点火", !target.isOnFire());
		SummyThreat.LOGGER.info("[SKILL-CONFIG] 号令格内/外={}/{}；翠玉半径={}，46刻生命={}", inAttack, outAttack, beam.radius(), target.getHealth());
		cast.stop(context, LegendaryActionInstance.StopReason.COMPLETED);
		for (Mob entity : List.of(leader, ally, out, target)) entity.discard();
	}

	private static void configuredFrost(ServerLevel level, List<String> failures) {
		String frost = "skills.archetypes.frost.";
		ThreatConfigApi.setMany(java.util.Map.of(frost + "windup_ticks", 1, frost + "shield_delay_ticks", 0,
				frost + "shield_radius", 2.0D, frost + "shield_ratio", 0.4D, frost + "shield_reduction", 0.2D));
		var caster = spawn(level, EntityType.ZOMBIE, 0);
		var ally = spawn(level, EntityType.ZOMBIE, 1);
		var outside = spawn(level, EntityType.ZOMBIE, 3);
		caster.getPersistentData().putBoolean(MonsterScaler.TAG_EXIMUS, true);
		caster.getPersistentData().putString(MonsterScaler.TAG_ARCHETYPE, "frost");
		caster.tickCount = 10;
		var worldData = (net.minecraft.world.level.storage.ServerLevelData) level.getLevelData();
		long now = level.getGameTime();
		String shieldKey = "summy_threat:frost_shield";
		try {
			EximusArchetypeEffects.onLivingTick(new LivingEvent.LivingTickEvent(caster));
			check(failures, "冰场起手未提前发盾", near(ally.getPersistentData().getDouble(shieldKey), 0));
			worldData.setGameTime(now + 1);
			EximusArchetypeEffects.onLivingTick(new LivingEvent.LivingTickEvent(caster));
			double granted = ally.getPersistentData().getDouble(shieldKey);
			check(failures, "冰场第 1 刻给格内友军 40% 冰盾", near(granted, 400));
			check(failures, "冰场 2 格外不发盾", near(outside.getPersistentData().getDouble(shieldKey), 0));
			ally.hurt(caster.damageSources().mobAttack(caster), 100);
			double after = ally.getPersistentData().getDouble(shieldKey);
			check(failures, "冰盾 20% 减免后扣盾 80，生命不变", near(after, 320) && near(ally.getHealth(), 1000));
			SummyThreat.LOGGER.info("[SKILL-CONFIG] 冰盾格内/外={}/{}；100 点物理后盾={}、生命={}",
					granted, outside.getPersistentData().getDouble(shieldKey), after, ally.getHealth());
		} finally {
			worldData.setGameTime(now);
			for (Mob entity : List.of(caster, ally, outside)) entity.discard();
		}
	}

	private static void configuredCorrosion(ServerLevel level, List<String> failures) {
		String key = "skills.tl_abilities.corrosion.";
		ThreatConfigApi.setMany(java.util.Map.of("damage_reduction.corrosion_per_stack_percent", 15.0D,
				"defense.damage_reduction.corrosion_per_stack_percent", 18.0D, key + "corrosion_per_stack_percent", 25.0D,
				key + "corrosion_max_stacks", 2, key + "corrosion_duration_seconds", 2));
		var source = spawn(level, EntityType.ZOMBIE, 0);
		var victim = spawn(level, EntityType.ZOMBIE, 1);
		victim.getAttribute(Attributes.ARMOR).setBaseValue(80);
		double base = victim.getAttributeValue(Attributes.ARMOR);
		AbilityEffects.setAbilities(source, 20, "corrosion");
		source.setTarget(victim);
		var world = (net.minecraft.world.level.storage.ServerLevelData) level.getLevelData();
		long now = level.getGameTime();
		try {
			double[] armor = new double[3];
			for (int index = 0; index < armor.length; index++) {
				victim.invulnerableTime = 0;
				victim.hurt(source.damageSources().mobAttack(source), 4);
				armor[index] = victim.getAttributeValue(Attributes.ARMOR);
			}
			check(failures, "腐蚀真实命中：每层削甲 25%，两层封顶", near(armor[0], base * .75) && near(armor[1], base * .5) && near(armor[2], base * .5));
			world.setGameTime(now + 39);
			ArmorShred.tick(victim);
			check(failures, "腐蚀第 39 刻仍有效", near(victim.getAttributeValue(Attributes.ARMOR), base * .5));
			world.setGameTime(now + 40);
			ArmorShred.tick(victim);
			check(failures, "腐蚀第 40 刻过期", near(victim.getAttributeValue(Attributes.ARMOR), base));
			SummyThreat.LOGGER.info("[SKILL-CONFIG] 腐蚀初始护甲={}，三击后护甲={}/{}/{}，40 刻恢复={}",
					base, armor[0], armor[1], armor[2], victim.getAttributeValue(Attributes.ARMOR));
		} finally {
			world.setGameTime(now);
			source.discard();
			victim.discard();
		}
	}

	private static void configuredHorizon(ServerLevel level, List<String> failures) {
		String key = "skills.legendary_actions.collapsing_horizon.";
		ThreatConfigApi.setMany(java.util.Map.of(key + "radius", 6.0D, key + "safe_start_radius", 4.0D,
				key + "safe_end_radius", 1.0D, key + "windup_ticks", 22, key + "duration_ticks", 10,
				key + "hit_interval_ticks", 4, key + "damage_base", 7.0D));
		var source = spawn(level, EntityType.ZOMBIE, -2);
		var anchor = spawn(level, EntityType.COW, 0);
		var victim = spawn(level, EntityType.VILLAGER, 3.5);
		var outside = spawn(level, EntityType.VILLAGER, 6.1);
		var id = LegendaryActionId.COLLAPSING_HORIZON;
		var context = new LegendaryActionContext(level, source, anchor, id, source.position(), true);
		var cast = LegendaryActionRuntime.handlers().handler(id).orElseThrow().start(context);
		var visual = level.getEntitiesOfClass(ThreatVisualEntity.class, anchor.getBoundingBox().inflate(32),
				entity -> id.id().equals(entity.visualId())).stream().findFirst().orElseThrow();
		try {
			victim.setPos(visual.getX() + 3.5, visual.getY(), visual.getZ());
			outside.setPos(visual.getX() + 6.1, visual.getY(), visual.getZ());
			source.setNoAi(false);
			source.setTarget(victim);
			source.setLastHurtByMob(outside);
			check(failures, "天穹两只范围探针都在仇恨名单", LegendaryActionCombat.canAffect(context, victim)
					&& LegendaryActionCombat.canAffect(context, outside));
			cast.tick(context, 21);
			check(failures, "天穹第 21 刻同步外圈 6、安全圈 4", near(visual.radius(), 4) && near(visual.angle(), 6));
			cast.tick(context, 22);
			check(failures, "天穹首轮安全圈内无伤", near(victim.getHealth(), 1000));
			cast.tick(context, 26);
			check(failures, "天穹第二轮安全圈缩到 2.8，圈内外按新边界结算",
					near(visual.radius(), 2.8) && victim.getHealth() < 1000 && near(outside.getHealth(), 1000));
			check(failures, "天穹第 32 刻结束", !cast.tick(context, 32));
			SummyThreat.LOGGER.info("[SKILL-CONFIG] 天穹第二轮外圈={}、安全圈={}，3.5 / 6.1 格目标生命={}/{}",
					visual.angle(), visual.radius(), victim.getHealth(), outside.getHealth());
		} finally {
			cast.stop(context, LegendaryActionInstance.StopReason.COMPLETED);
			for (Mob mob : List.of(source, anchor, victim, outside)) mob.discard();
		}
	}

	private static void configuredCollapseField(ServerLevel level, List<String> failures) {
		String key = "skills.leader_abilities.collapse_field.";
		ThreatConfigApi.setMany(java.util.Map.of(key + "radius", 2.0D, key + "windup_ticks", 22,
				key + "duration_ticks", 15, key + "hit_interval_ticks", 6,
				key + "movement_slow_ratio", 0.35D, key + "damage_base", 3.0D));
		var source = spawn(level, EntityType.ZOMBIE, -2);
		var victim = spawn(level, EntityType.COW, 0);
		var outside = spawn(level, EntityType.VILLAGER, 2.1);
		source.getPersistentData().putBoolean(MonsterScaler.TAG_LEADER, true);
		source.getPersistentData().putInt(MonsterScaler.TAG_TL, 20);
		source.setTarget(victim);
		LeaderAbilityState.setAbilities(source, List.of(LeaderAbilityId.COLLAPSE_FIELD));
		long now = level.getGameTime();
		double move = victim.getAttributeValue(Attributes.MOVEMENT_SPEED);
		LeaderActiveEffects.tickLeader(source, now);
		LeaderActiveEffects.tickLeader(source, now + 21);
		check(failures, "坍缩场第 21 刻仍预警", near(victim.getHealth(), 1000));
		LeaderActiveEffects.tickLeader(source, now + 22);
		float firstHit = victim.getHealth();
		check(failures, "坍缩场首击与 35% 减速，圈外不受伤", firstHit < 1000 && near(outside.getHealth(), 1000)
				&& near(victim.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.65D * move));
		LeaderActiveEffects.tickLeader(source, now + 27);
		check(failures, "坍缩场第 27 刻尚无第二击", near(firstHit, victim.getHealth()));
		LeaderActiveEffects.tickLeader(source, now + 28);
		check(failures, "坍缩场第 28 刻第二击", victim.getHealth() < firstHit);
		SummyThreat.LOGGER.info("[SKILL-CONFIG] 坍缩场第 22/28 刻生命={}/{}，圈外={}", firstHit, victim.getHealth(), outside.getHealth());
		for (Mob entity : List.of(source, victim, outside)) entity.discard();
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
