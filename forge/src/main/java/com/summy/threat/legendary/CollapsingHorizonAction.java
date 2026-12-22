package com.summy.threat.legendary;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 天穹收束：固定中心与持续缩小的安全圈。 */
final class CollapsingHorizonAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 30;
	private static final int ACTIVE_TICKS = 120;
	static final double OUTER_RADIUS = 20.0D;

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		LivingEntity target = context.target();
		if (target == null || !target.isAlive()) {
			return null;
		}
		Vec3 center = LegendaryActionCombat.groundProjection(target, 20.0D);
		var params = context.parameters();
		int warning = params.ticks("windup_ticks", WARNING_TICKS);
		int duration = params.ticks("duration_ticks", ACTIVE_TICKS);
		int interval = params.ticks("hit_interval_ticks", 10);
		double outer = params.get("radius", OUTER_RADIUS);
		double safeStart = Math.min(outer, params.get("safe_start_radius", 10.0D));
		double safeEnd = Math.min(safeStart, params.get("safe_end_radius", 3.0D));
		return new Instance(center, warning, duration, interval, outer, safeStart, safeEnd,
				ThreatVisualEntity.spawnGround(context.level(), LegendaryActionId.COLLAPSING_HORIZON,
						center, warning + duration + 20, (float) safeStart, (float) outer, 0.0F));
	}

	private record Instance(Vec3 center, int warning, int duration, int interval,
			double outer, double safeStart, double safeEnd,
			@javax.annotation.Nullable ThreatVisualEntity visual) implements LegendaryActionInstance {

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			ZoneClock.start(visual, context, age, warning, duration, interval, outer, 0, safeStart, safeEnd, null);
			ServerLevel level = context.level();
			if (age < warning) {
				if (age % 7 == 0) {
					LegendaryVisuals.sound(level, center,
							SoundEvents.BEACON_AMBIENT, 0.5F, 0.55F + age * 0.01F);
				}
				return true;
			}
			int activeAge = age - warning;
			if (activeAge >= duration) {
				return false;
			}
			double safeRadius = safeStart - (safeStart - safeEnd) * activeAge / duration;
			int pulseAge = activeAge % interval;
			if (visual != null && !visual.isRemoved()) {
				float flash = Math.max(0.0F, 1.0F - pulseAge / 4.0F);
				visual.update(pulseAge == 0 ? ThreatVisualEntity.IMPACT : ThreatVisualEntity.ACTIVE,
						activeAge / (float) duration, (float) safeRadius, (float) outer, flash, 0, Vec3.ZERO);
			}
			if (pulseAge == 0) {
				for (LivingEntity target : LegendaryActionCombat.cylinderTargets(
					context, center, outer, 8.0D, 8.0D)) {
					double distance = horizontalDistance(target.position(), center);
					if (distance > safeRadius) {
						LegendaryActionCombat.hit(context, target,
								LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, 45.0D);
					}
				}
				LegendaryVisuals.sound(level, center, SoundEvents.BEACON_POWER_SELECT,
						0.7F, 0.55F);
			}
			return true;
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			if (visual != null) {
				visual.finish(reason);
			}
		}

		private static double horizontalDistance(Vec3 first, Vec3 second) {
			double dx = first.x - second.x;
			double dz = first.z - second.z;
			return Math.sqrt(dx * dx + dz * dz);
		}
	}
}
