package com.summy.threat.legendary;

import com.summy.threat.combat.SkillHostility;
import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.equipment.ThreatMovementContext;
import com.summy.threat.leader.LeaderTargeting;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ScriptedSkillParameters;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 传奇动作统一伤害、目标域和位移工具。 */
public final class LegendaryActionCombat {
	public enum DamageKind {
		MOB_ATTACK,
		INDIRECT_MAGIC,
		EXPLOSION,
		BOSS_EXPLOSION,
		SONIC_BOOM
	}

	private LegendaryActionCombat() {
	}

	public static boolean hit(LegendaryActionContext context, LivingEntity target,
			DamageKind kind, double base) {
		return hit(context, target, kind, base, 1);
	}

	static boolean hit(LegendaryActionContext context, LivingEntity target, DamageKind kind, double base, int multiplier) {
		LivingEntity owner = context.owner();
		if (!canAffect(context, target)) {
			return false;
		}
		double amount = context.parameters().get(ScriptedSkillParameters.DAMAGE, base) * multiplier;
		if (amount <= 0) return false;
		boolean landed = hitScaled(owner, target, kind, amount, ThreatCategory.LEGENDARY_ACTION, context.action().id());
		return landed && !context.cancelled();
	}

	public static boolean hitBossAbility(LivingEntity owner, LivingEntity target, String ability,
			DamageKind kind, double base) {
		return base > 0 && LeaderTargeting.isTarget(owner, target)
				&& hitScaled(owner, target, kind, base, ThreatCategory.BOSS_ABILITY, ability);
	}

	private static boolean hitScaled(LivingEntity owner, LivingEntity target, DamageKind kind,
			double base, ThreatCategory category, String id) {
		DamageSource source = source(owner, kind);
		int tl = owner.getPersistentData().contains(MonsterScaler.TAG_TL)
				? ScalingState.clampTl(owner.getPersistentData().getInt(MonsterScaler.TAG_TL))
				: 20;
		float amount = LegendaryActionMath.damage(base,
				ScalingState.relativeAttackMultiplier(tl), ScalingState.rAtk(),
				LeaderTargeting.isPlayerSide(target) || (SkillHostility.enabled() && category == ThreatCategory.LEGENDARY_ACTION
						&& LegendaryActionId.JADE_LIGHT.id().equals(id)));
		return LegendaryDamageSettlement.hit(target, source, () ->
				ThreatHitContext.call(target, source, category, id, () -> target.hurt(source, amount)));
	}

	public static DamageSource source(LivingEntity owner, DamageKind kind) {
		return switch (kind) {
			case MOB_ATTACK -> owner.damageSources().mobAttack(owner);
			case INDIRECT_MAGIC -> owner.damageSources().indirectMagic(owner, owner);
			case EXPLOSION -> owner.damageSources().explosion(owner, owner);
			case BOSS_EXPLOSION -> new DamageSource(owner.level().registryAccess()
					.registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.EXPLOSION), owner, owner);
			case SONIC_BOOM -> owner.damageSources().sonicBoom(owner);
		};
	}

	public static List<LivingEntity> defaultTargets(LegendaryActionContext context,
			Vec3 center, double radius, boolean includeTestTarget) {
		return targets(context, center, radius, target ->
				canAffect(context, target, includeTestTarget));
	}

	public static List<LivingEntity> cylinderTargets(LegendaryActionContext context, Vec3 center,
			double radius, double below, double above) {
		return targets(context, center, radius, below, above, target ->
				canAffect(context, target), true);
	}

	public static List<Player> playerTargets(LegendaryActionContext context,
			Vec3 center, double radius) {
		List<Player> out = new ArrayList<>();
		for (LivingEntity target : targets(context, center, radius,
				entity -> entity instanceof Player && canAffect(context, entity))) {
			out.add((Player) target);
		}
		return out;
	}

	public static boolean canAffect(LegendaryActionContext context, LivingEntity target) {
		return canAffect(context, target, true);
	}

	private static boolean canAffect(LegendaryActionContext context, LivingEntity target, boolean includeTestTarget) {
		if (context.cancelled() || target == null || !target.isAlive() || target.isRemoved() || target.level() != context.level()
				|| SkillHostility.excludedPlayer(target)) {
			return false;
		}
		// 测试指令可显式指定对象；即便显式指定，也不作用于创造和旁观玩家。
		return includeTestTarget && context.test() && target == context.target()
				|| LeaderTargeting.isTarget(context.owner(), target);
	}

	public static LivingEntity nearestValidTarget(LegendaryActionContext context,
			Vec3 center, double radius) {
		return defaultTargets(context, center, radius, true).stream()
				.min(Comparator.comparingDouble(target -> target.position().distanceToSqr(center)))
				.orElse(null);
	}

	public static boolean hasLineOfSight(LivingEntity owner, LivingEntity target) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return false;
		}
		Vec3 start = target.getEyePosition();
		Vec3 end = owner.getEyePosition();
		return level.clip(new net.minecraft.world.level.ClipContext(start, end,
				net.minecraft.world.level.ClipContext.Block.COLLIDER,
				net.minecraft.world.level.ClipContext.Fluid.NONE, target)).getType()
				== net.minecraft.world.phys.HitResult.Type.MISS;
	}

	public static boolean hasWavePath(ServerLevel level, Vec3 center,
			LivingEntity target) {
		Vec3 start = center.add(0.0D, 0.25D, 0.0D);
		Vec3 end = target.position().add(0.0D, 0.25D, 0.0D);
		return level.clip(new net.minecraft.world.level.ClipContext(start, end,
				net.minecraft.world.level.ClipContext.Block.COLLIDER,
				net.minecraft.world.level.ClipContext.Fluid.NONE, target)).getType()
				== net.minecraft.world.phys.HitResult.Type.MISS;
	}

	public static Vec3 groundProjection(LivingEntity owner, double distance) {
		Vec3 start = owner.position();
		Vec3 end = start.subtract(0.0D, distance, 0.0D);
		var hit = owner.level().clip(new net.minecraft.world.level.ClipContext(start, end,
				net.minecraft.world.level.ClipContext.Block.COLLIDER,
				net.minecraft.world.level.ClipContext.Fluid.NONE, owner));
		// 从恰好贴地的脚点向下射线会返回“已在碰撞体内”，此时命中点已前移千分之一射程。
		// 保留真实脚高，避免 16 格投影让潮汐的起跳阈值少掉 0.016 格。
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.isInside()
				? start : hit.getLocation();
	}

	public static void push(LivingEntity target, Vec3 from, double horizontal,
			double vertical, String eventId, long expiresAt) {
		if (SkillHostility.excludedPlayer(target) || TargetedAction.bound(target)) return;
		Vec3 delta = target.position().subtract(from);
		Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);
		if (flat.lengthSqr() < 1.0E-6D) {
			flat = new Vec3(0.0D, 0.0D, 1.0D);
		}
		Vec3 direction = flat.normalize().scale(horizontal);
		ThreatMovementContext.run(target, eventId, expiresAt,
				() -> {
					target.push(direction.x, vertical, direction.z);
					syncVelocity(target);
				});
	}

	public static void pull(LivingEntity target, Vec3 center, double horizontal,
			String eventId, long expiresAt) {
		pull(target, center, horizontal, eventId, expiresAt, true);
	}

	public static void pull(LivingEntity target, Vec3 center, double horizontal,
			String eventId, long expiresAt, boolean respectKnockbackResistance) {
		if (SkillHostility.excludedPlayer(target) || TargetedAction.bound(target)) return;
		Vec3 delta = center.subtract(target.position());
		Vec3 flat = new Vec3(delta.x, 0.0D, delta.z);
		if (flat.lengthSqr() < 1.0E-6D) {
			return;
		}
		double resistance = respectKnockbackResistance ? target.getAttributeValue(
				net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) : 0.0D;
		Vec3 movement = target.getDeltaMovement().add(flat.normalize().scale(horizontal * (1.0D - resistance)));
		ThreatMovementContext.run(target, eventId, expiresAt,
				() -> applyVelocity(target, movement));
	}

	public static void applyVelocity(LivingEntity target, Vec3 velocity) {
		if (SkillHostility.excludedPlayer(target) || TargetedAction.bound(target)) return;
		target.setDeltaMovement(velocity);
		target.hasImpulse = true;
		syncVelocity(target);
	}

	private static void syncVelocity(LivingEntity target) {
		target.hurtMarked = true;
		if (target instanceof ServerPlayer player) {
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
	}

	private static List<LivingEntity> targets(LegendaryActionContext context,
			Vec3 center, double radius,
			java.util.function.Predicate<LivingEntity> predicate) {
		return targets(context, center, radius, radius, radius, predicate, false);
	}

	private static List<LivingEntity> targets(LegendaryActionContext context, Vec3 center, double radius,
			double below, double above, java.util.function.Predicate<LivingEntity> predicate, boolean cylinder) {
		if (context.cancelled()) {
			return List.of();
		}
		ServerLevel level = context.level();
		AABB box = new AABB(center.x - radius, center.y - below, center.z - radius,
				center.x + radius, center.y + above, center.z + radius).inflate(1.0E-6D);
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
			Vec3 delta = target.position().subtract(center);
			double distanceSquared = cylinder ? delta.horizontalDistanceSqr() : delta.lengthSqr();
			if (!target.isAlive() || target.getY() < center.y - below || target.getY() > center.y + above || distanceSquared > radius * radius
					|| !predicate.test(target)) {
				continue;
			}
			if (target instanceof Player player
					&& (player.isCreative() || player.isSpectator())) {
				continue;
			}
			out.add(target);
		}
		return out;
	}
}
