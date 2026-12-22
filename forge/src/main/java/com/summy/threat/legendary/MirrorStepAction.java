package com.summy.threat.legendary;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 镜界折跃：延迟折跃至目标附近并释放落点冲击。 */
final class MirrorStepAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 30;
	private static final int ARRIVAL_WARNING_TICKS = 10;
	private static final float ARRIVAL_START_RADIUS = 0.75F;
	private static final float ARRIVAL_RADIUS = 5.0F;

	static float arrivalRadius(int elapsed, int duration, float radius) {
		int clamped = Math.max(0, Math.min(duration, elapsed));
		return ARRIVAL_START_RADIUS + (radius - ARRIVAL_START_RADIUS) * clamped / duration;
	}

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		LivingEntity target = context.target();
		if (target == null || !target.isAlive()
				|| (!context.test() && target.distanceTo(context.owner()) > 24.0D)) {
			return null;
		}
		var params = context.parameters();
		int warning = params.ticks("windup_ticks", WARNING_TICKS);
		int arrivalWarning = params.ticks("arrival_windup_ticks", ARRIVAL_WARNING_TICKS);
		double radius = params.get("radius", ARRIVAL_RADIUS);
		ThreatVisualEntity visual = ThreatVisualEntity.spawnGround(context.level(),
				LegendaryActionId.MIRROR_STEP, target.position(), warning + arrivalWarning + 20,
				1.2F, 0.0F, 0.0F);
		if (visual != null) {
			var data = SkillVisuals.waveData(context.owner(), context.level().getGameTime(), warning, arrivalWarning);
			data.putInt("victim", target.getId());
			data.putFloat("outer", (float) radius);
			visual.controlData(data);
		}
		return new Instance(target.getUUID(), visual, warning, arrivalWarning, radius);
	}

	private static final class Instance implements LegendaryActionInstance {
		private final java.util.UUID targetId;
		@javax.annotation.Nullable
		private final ThreatVisualEntity visual;
		private Vec3 destination;
		private Vec3 origin;
		private boolean exploded;
		private final int warning, arrivalWarning;
		private final double radius;

		private Instance(java.util.UUID targetId, @javax.annotation.Nullable ThreatVisualEntity visual,
				int warning, int arrivalWarning, double radius) {
			this.targetId = targetId;
			this.visual = visual;
			this.warning = warning;
			this.arrivalWarning = arrivalWarning;
			this.radius = radius;
		}

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			ServerLevel level = context.level();
			LivingEntity target = level.getEntity(targetId) instanceof LivingEntity living
					? living : null;
			if (age <= warning && !LegendaryActionCombat.canAffect(context, target)) {
				return false;
			}
			if (age < warning) {
				Vec3 shown = target.position();
				if (visual != null && !visual.isRemoved()) {
					if (age == 0) {
						var data = visual.controlData().copy();
						data.putLong("start", level.getGameTime());
						visual.controlData(data);
					}
					visual.setPos(shown.x, shown.y, shown.z);
					visual.update(ThreatVisualEntity.WARNING, age / (float) warning,
							1.2F, age * 12.0F, 0.0F, 0, Vec3.ZERO);
				}
				if (age % 6 == 0) {
					LegendaryVisuals.sound(level, shown, SoundEvents.AMETHYST_BLOCK_CHIME,
							0.6F, 0.8F + age * 0.02F);
				}
				return true;
			}
			if (age == warning) {
				if (target == null) {
					return false;
				}
				origin = context.owner().position();
				destination = safeDestination(context.owner(), target);
				if (destination == null) {
					destination = origin;
				}
				context.owner().teleportTo(destination.x, destination.y, destination.z);
				// 跟踪到此为止。两个端点同包冻结，不能把点名代理的网络插值当成折跃轨迹。
				if (visual != null && !visual.isRemoved()) {
					var data = visual.controlData().copy();
					data.putLong("start", level.getGameTime() - warning);
					data.putDouble("x", origin.x);
					data.putDouble("y", origin.y);
					data.putDouble("z", origin.z);
					data.putDouble("dx", destination.x);
					data.putDouble("dy", destination.y);
					data.putDouble("dz", destination.z);
					visual.controlData(data);
				}
				LegendaryVisuals.sound(level, destination,
						SoundEvents.ENDERMAN_TELEPORT, 0.9F, 1.25F);
			}
			Vec3 center = destination == null ? context.owner().position() : destination;
			if (!exploded && age >= warning + arrivalWarning) {
				exploded = true;
				List<LivingEntity> targets = LegendaryActionCombat.defaultTargets(
						context, center, radius, true);
				for (LivingEntity hit : targets) {
					if (LegendaryActionCombat.hit(context, hit,
							LegendaryActionCombat.DamageKind.MOB_ATTACK, 130.0D)) {
						LegendaryActionCombat.push(hit, center, 0.8D, 0.25D,
								"legendary_mirror_step:" + context.owner().getUUID() + ":" + age,
								level.getGameTime() + 20L);
					}
				}
				LegendaryVisuals.sound(level, center, SoundEvents.GLASS_BREAK, 1.0F, 0.75F);
			}
			if (visual != null && !visual.isRemoved()) {
				float progress = (age - warning) / (float) arrivalWarning;
				visual.update(age >= warning + arrivalWarning
						? ThreatVisualEntity.IMPACT : ThreatVisualEntity.ACTIVE,
						progress, arrivalRadius(age - warning, arrivalWarning, (float) radius), age * 12.0F,
						age >= warning + arrivalWarning ? 1.0F : 0.0F,
						0, arrivalOffset());
				if (origin != null) {
					visual.setPos(origin.x, origin.y, origin.z);
				}
			}
			return age < warning + arrivalWarning + 2;
		}

		private Vec3 arrivalOffset() {
			if (origin == null || destination == null) {
				return Vec3.ZERO;
			}
			return destination.subtract(origin);
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			if (visual != null) {
				visual.finish(reason);
			}
		}
	}

	private static Vec3 safeDestination(LivingEntity owner, LivingEntity target) {
		Vec3 look = target.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0D, look.z);
		if (flat.lengthSqr() < 1.0E-6D) {
			flat = new Vec3(0.0D, 0.0D, 1.0D);
		} else {
			flat = flat.normalize();
		}
		double[] angles = {0.0D, 45.0D, -45.0D, 90.0D, -90.0D, 135.0D, -135.0D, 180.0D};
		for (double distance : new double[]{6.0D, 5.0D, 4.0D}) {
			for (double degrees : angles) {
				double radians = Math.toRadians(degrees);
				double cos = Math.cos(radians);
				double sin = Math.sin(radians);
				Vec3 back = new Vec3(-flat.x, 0.0D, -flat.z);
				Vec3 direction = new Vec3(
						back.x * cos - back.z * sin, 0.0D,
						back.x * sin + back.z * cos);
				Vec3 candidate = target.position().add(direction.scale(distance));
				AABB moved = owner.getBoundingBox().move(candidate.subtract(owner.position()));
				if (owner.level().noCollision(owner, moved)
						&& target.level().getFluidState(net.minecraft.core.BlockPos.containing(candidate))
								.isEmpty()
						&& candidate.y > target.level().getMinBuildHeight()) {
					return candidate;
				}
			}
		}
		return null;
	}
}
