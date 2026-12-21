package com.summy.threat.legendary;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 巢穴裂变：四个裂口顺时针依次引爆。 */
final class LairBreachAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 35;
	static final int VENT_INTERVAL = 12;
	static final int DURATION_TICKS = WARNING_TICKS + 3 * VENT_INTERVAL + 8;
	static final double VENT_OFFSET = 6.0D;
	static final double VENT_RADIUS = 3.2D;

	static int ventIndex(int age) {
		if (age < WARNING_TICKS || age >= DURATION_TICKS) {
			return -1;
		}
		return Math.min(3, (age - WARNING_TICKS) / VENT_INTERVAL);
	}

	static int eruptedFlags(int age) {
		int flags = 0;
		for (int vent = 0; vent < 4; vent++) {
			if (age >= WARNING_TICKS + vent * VENT_INTERVAL) {
				flags |= 1 << vent;
			}
		}
		return flags;
	}

	static float ventGlow(int age, int vent) {
		int elapsed = age - burstTick(vent);
		return elapsed < 0 ? 0.0F : Math.max(0.0F, 1.0F - elapsed / 8.0F);
	}

	static int burstTick(int vent) {
		return WARNING_TICKS + vent * VENT_INTERVAL;
	}

	static Vec3 ventCenter(Vec3 center, int vent) {
		return switch (vent) {
			case 0 -> center.add(VENT_OFFSET, 0.0D, 0.0D);
			case 1 -> center.add(0.0D, 0.0D, VENT_OFFSET);
			case 2 -> center.add(-VENT_OFFSET, 0.0D, 0.0D);
			case 3 -> center.add(0.0D, 0.0D, -VENT_OFFSET);
			default -> throw new IllegalArgumentException("未知裂口序号：" + vent);
		};
	}

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		LivingEntity target = context.target();
		if (target == null || !target.isAlive()) {
			return null;
		}
		Vec3 center = target.position();
		List<Vec3> vents = List.of(ventCenter(center, 0), ventCenter(center, 1),
				ventCenter(center, 2), ventCenter(center, 3));
		double radius = context.parameters().get("radius", VENT_RADIUS);
		ThreatVisualEntity visual = ThreatVisualEntity.spawnGround(context.level(),
				LegendaryActionId.LAIR_BREACH, center, DURATION_TICKS + 20,
				(float) radius, 0.0F, 0.0F);
		return new Instance(center, vents, visual, radius);
	}

	private static final class Instance implements LegendaryActionInstance {
		private final Vec3 center;
		private final List<Vec3> vents;
		private final double radius;
		private final List<Boolean> erupted = new ArrayList<>(List.of(false, false, false, false));
		@javax.annotation.Nullable
		private final ThreatVisualEntity visual;

		private Instance(Vec3 center, List<Vec3> vents,
				@javax.annotation.Nullable ThreatVisualEntity visual, double radius) {
			this.center = center;
			this.vents = vents;
			this.radius = radius;
			this.visual = visual;
		}

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			ServerLevel level = context.level();
			// 首次运行才是原稿 t0，四个裂口共用同一时钟；位图单独报告已经发生的检查。
			if (age == 0 && visual != null) {
				SkillVisuals.groundClock(visual, 0, center, level.getGameTime(), WARNING_TICKS, 8, VENT_INTERVAL, 0, 0);
			}
			if (age < WARNING_TICKS) {
				if (visual != null && !visual.isRemoved()) {
					visual.update(ThreatVisualEntity.WARNING, age / (float) DURATION_TICKS,
							(float) radius, 0, 1.0F, 0, Vec3.ZERO);
				}
				if (age % 8 == 0) {
					LegendaryVisuals.sound(level, center, SoundEvents.STONE_PLACE,
							0.55F, 0.65F + age * 0.01F);
				}
				return true;
			}
			int index = ventIndex(age);
			if (index >= 0 && age == burstTick(index)
					&& !erupted.get(index)) {
				erupted.set(index, true);
				erupt(context, vents.get(index));
			}
			if (visual != null && !visual.isRemoved()) {
				int vent = Math.min(3, (age - WARNING_TICKS) / VENT_INTERVAL);
				visual.update(ThreatVisualEntity.IMPACT,
						age / (float) DURATION_TICKS, (float) radius, vent,
						ventGlow(age, vent), eruptedFlags(age), Vec3.ZERO);
			}
			return age < DURATION_TICKS;
		}

		private void erupt(LegendaryActionContext context, Vec3 vent) {
			ServerLevel level = context.level();
			for (LivingEntity target : LegendaryActionCombat.cylinderTargets(
					context, vent, radius, 4.0D, 4.0D)) {
				if (LegendaryActionCombat.hit(context, target,
						LegendaryActionCombat.DamageKind.EXPLOSION, 75.0D)) {
					LegendaryActionCombat.push(target, vent, 0.4D, 0.25D,
							"legendary_lair_breach:" + context.owner().getUUID() + ":"
									+ level.getGameTime(),
							level.getGameTime() + 20L);
				}
			}
			LegendaryVisuals.sound(level, vent, SoundEvents.GENERIC_EXPLODE,
					0.75F, 1.2F);
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			if (visual != null) {
				visual.finish(reason);
			}
		}
	}
}
