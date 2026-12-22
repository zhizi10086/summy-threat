package com.summy.threat.legendary;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 传奇反击：阈值触发后的固定中心冲击。 */
final class LegendaryRiposteAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 20;
	private static final double RADIUS = 8.0D;
	static float chargeProgress(int age) {
		return chargeProgress(age, WARNING_TICKS);
	}

	private static float chargeProgress(int age, int warning) {
		return Math.max(0.0F, Math.min(1.0F, age / (float) warning));
	}

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		if (context.target() == null || !context.target().isAlive()) {
			return null;
		}
		Vec3 center = context.owner().position();
		int warning = context.parameters().ticks("windup_ticks", WARNING_TICKS);
		double radius = context.parameters().get("radius", RADIUS);
		ThreatVisualEntity visual = ThreatVisualEntity.spawnGround(context.level(),
				LegendaryActionId.LEGENDARY_RIPOSTE, center, warning + 22,
				(float) radius, 0.0F, 0.0F);
		if (visual != null) SkillVisuals.groundClock(visual, context.owner().getId(), center,
				context.level().getGameTime(), warning, 9, 0, 0, 0);
		return new Instance(center, visual, warning, radius);
	}

	private static final class Instance implements LegendaryActionInstance {
		private final Vec3 center;
		private final int warning;
		private final double radius;
		@javax.annotation.Nullable
		private final ThreatVisualEntity visual;
		private boolean resolved;

		private Instance(Vec3 center, @javax.annotation.Nullable ThreatVisualEntity visual, int warning, double radius) {
			this.center = center;
			this.visual = visual;
			this.warning = warning;
			this.radius = radius;
		}

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			ServerLevel level = context.level();
			if (age == 0 && visual != null) SkillVisuals.groundClock(visual, context.owner().getId(),
					center, level.getGameTime(), warning, 9, 0, 0, 0);
			byte phase = age < warning ? ThreatVisualEntity.WARNING : ThreatVisualEntity.IMPACT;
			updateVisual(context, phase, chargeProgress(age, warning));
			if (age < warning) {
				if (age % 5 == 0) {
					LegendaryVisuals.sound(level, center,
							SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F,
							0.7F + age * 0.03F);
				}
				return true;
			}
			if (!resolved) {
				resolved = true;
				for (LivingEntity target : LegendaryActionCombat.defaultTargets(
						context, center, radius, true)) {
					if (LegendaryActionCombat.hit(context, target,
							LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, 110.0D)) {
						LegendaryActionCombat.push(target, center, 0.6D, 0.0D,
								"legendary_riposte:" + context.owner().getUUID() + ":"
										+ level.getGameTime(),
								level.getGameTime() + 20L);
					}
				}
				LegendaryVisuals.sound(level, center, SoundEvents.BELL_RESONATE,
						1.0F, 0.65F);
			}
			return age < warning + 2;
		}

		private void updateVisual(LegendaryActionContext context, byte phase, float charge) {
			if (visual != null && !visual.isRemoved()) {
				// 裂纹跟随施法者，伤害和范围环继续以触发点为中心。
				visual.update(phase, charge, (float) radius, 0.0F, charge, 0,
						context.owner().position().subtract(center));
			}
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			if (visual != null) {
				visual.finish(reason);
			}
		}
	}
}
