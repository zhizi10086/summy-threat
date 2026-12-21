package com.summy.threat.combat;

import com.summy.threat.Config;
import com.summy.threat.mixin.DragonStrafeTargetAccessor;
import com.summy.threat.mixin.NearestTargetGoalAccessor;
import com.summy.threat.mixin.RevengeGoalAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.AngerLevel;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;

/** 只读施法者自己的敌对关系，不运行目标任务或改写原版 AI。 */
public final class SkillHostility {
	// 巡航沿用原版扑击的候选条件，停栖扫描另受原版高度差限制。
	private static final TargetingConditions DRAGON_CIRCLE = TargetingConditions.forCombat().ignoreLineOfSight();
	private static final TargetingConditions DRAGON_SCAN = TargetingConditions.forCombat().range(20.0D);
	private static final TargetingConditions REVENGE = TargetingConditions.forCombat().ignoreLineOfSight().ignoreInvisibilityTesting();

	private SkillHostility() {
	}

	public static boolean enabled() {
		return !Config.SPEC.isLoaded() || Config.DIRECTIONAL_SKILL_HOSTILITY.get();
	}

	public static boolean eligible(LivingEntity owner, LivingEntity target) {
		return owner != null && target != null && target != owner && target.isAlive()
				&& target.level() == owner.level() && !excludedPlayer(owner) && !excludedPlayer(target);
	}

	public static boolean excludedPlayer(LivingEntity entity) {
		return entity instanceof Player player && (player.isCreative() || player.isSpectator());
	}

	public static LivingEntity currentTarget(LivingEntity owner) {
		if (owner instanceof Mob mob) {
			LivingEntity target = mob.getTarget();
			if (eligible(owner, target)) return target;
		}
		if (owner instanceof WitherBoss wither) {
			for (int head = 0; head < 3; head++) {
				if (wither.getAlternativeTarget(head) > 0
						&& wither.level().getEntity(wither.getAlternativeTarget(head)) instanceof LivingEntity target
						&& eligible(owner, target)) return target;
			}
		}
		if (owner instanceof EnderDragon dragon
				&& dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.STRAFE_PLAYER) {
			LivingEntity target = ((DragonStrafeTargetAccessor) dragon.getPhaseManager().getCurrentPhase())
					.summyThreat$getAttackTarget();
			return eligible(owner, target) ? target : null;
		}
		return null;
	}

	/** 尸爆保留死亡时的主动仇恨；迟入圈者只接受原版明确的索敌条件，不重启已死亡的 AI。 */
	public static java.util.function.Predicate<LivingEntity> deathTargets(LivingEntity owner) {
		if (!enabled()) return target -> eligible(owner, target);
		if (!(owner instanceof Mob mob)) return target -> false;
		LivingEntity locked = currentTarget(owner);
		var revenge = mob.getLastHurtByMob();
		var known = new java.util.HashSet<java.util.UUID>();
		if (locked != null) known.add(locked.getUUID());
		if (revenge != null && hates(owner, revenge)) known.add(revenge.getUUID());
		var rules = new java.util.ArrayList<java.util.function.Predicate<LivingEntity>>();
		if (mob instanceof NeutralMob || mob instanceof Warden || mob instanceof WitherBoss || mob instanceof EnderDragon) {
			// 中立生物不能靠类型猜测敌我，只冻结确有敌意的个体。
			for (var target : owner.level().getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(32))) {
				if (hates(owner, target)) known.add(target.getUUID());
			}
		} else if (!mob.isNoAi()) {
			for (var entry : mob.targetSelector.getAvailableGoals()) {
				if (entry.getGoal().getClass() != NearestAttackableTargetGoal.class) continue;
				var goal = (NearestTargetGoalAccessor) entry.getGoal();
				var type = goal.summyThreat$getTargetType();
				var conditions = goal.summyThreat$getTargetConditions().copy().ignoreLineOfSight();
				rules.add(target -> type.isInstance(target) && conditions.test(mob, target));
			}
		}
		return target -> eligible(owner, target) && !owner.isAlliedTo(target)
				&& (known.contains(target.getUUID()) || rules.stream().anyMatch(rule -> rule.test(target)));
	}

	public static boolean hates(LivingEntity owner, LivingEntity target) {
		if (!eligible(owner, target) || !(owner instanceof Mob mob) || owner.isAlliedTo(target)
				|| target.isRemoved() || owner.isRemoved()) {
			return false;
		}
		if (currentTarget(owner) == target) {
			return true;
		}
		if (owner instanceof EnderDragon dragon && target instanceof Player) {
			var phase = dragon.getPhaseManager().getCurrentPhase().getPhase();
			return phase == EnderDragonPhase.HOLDING_PATTERN && DRAGON_CIRCLE.test(dragon, target)
					|| phase == EnderDragonPhase.SITTING_SCANNING && Math.abs(target.getY() - dragon.getY()) <= 10.0D
							&& DRAGON_SCAN.test(dragon, target);
		}
		if (owner instanceof Warden warden) {
			return warden.canTargetEntity(target)
					&& AngerLevel.byAnger(warden.getAngerManagement().getActiveAnger(target)).isAngry();
		}
		if (owner instanceof NeutralMob neutral) {
			// 注视、驯服等由原版判定，不能把潜在索敌当作已激怒。
			return neutral.isAngryAt(target);
		}
		if (owner instanceof WitherBoss wither) {
			for (int head = 0; head < 3; head++) {
				if (wither.getAlternativeTarget(head) > 0 && wither.getAlternativeTarget(head) == target.getId()) {
					return true;
				}
			}
		}
		if (mob.isNoAi()) {
			return false;
		}
		double followRange = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
		for (var wrapper : mob.targetSelector.getAvailableGoals()) {
			var goal = wrapper.getGoal();
			if (goal.getClass() == HurtByTargetGoal.class && mob.getLastHurtByMob() == target
					&& mob.tickCount - mob.getLastHurtByMobTimestamp() <= 100
					&& !(target instanceof Player && mob.level().getGameRules().getBoolean(GameRules.RULE_UNIVERSAL_ANGER))
					&& REVENGE.test(mob, target)) {
				boolean ignored = false;
				for (Class<?> type : ((RevengeGoalAccessor) goal).summyThreat$getIgnoredDamageTypes()) {
					if (type.isInstance(target)) {
						ignored = true;
						break;
					}
				}
				if (!ignored) return true;
			}
			// 自定义子类可能另有开战条件，依靠其实际锁定。
			if (goal.getClass() == NearestAttackableTargetGoal.class) {
				var nearest = (NearestTargetGoalAccessor) goal;
				Class<?> type = nearest.summyThreat$getTargetType();
				if (type.isInstance(target) && (type == Player.class
						|| mob.getBoundingBox().inflate(followRange, 4.0D, followRange).intersects(target.getBoundingBox()))
						&& nearest.summyThreat$getTargetConditions().test(mob, target)) {
					return true;
				}
			}
		}
		return false;
	}
}
