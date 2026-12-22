package com.summy.threat.legendary;

import com.summy.threat.combat.SkillHostility;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** 巨龙威仪：龙吼施加畏怖状态。 */
final class FrightfulPresenceAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 35;
	private static final float RADIUS = 24.0F;

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		if (context.target() == null || !context.target().isAlive()) {
			return null;
		}
		var params = context.parameters();
		int warning = params.ticks("windup_ticks", WARNING_TICKS);
		double radius = params.get("radius", RADIUS);
		ThreatVisualEntity visual = ThreatVisualEntity.spawnGround(context.level(),
				LegendaryActionId.FRIGHTFUL_PRESENCE, context.owner().position(),
				warning + 1, (float) radius, 0.0F, 0.0F, LegendaryVisuals.dragonColor(context.owner()));
		return new Instance(visual, warning, radius, context.level().getGameTime());
	}

	private static List<LivingEntity> visibleTargets(LegendaryActionContext context, double radius) {
		List<? extends LivingEntity> targets = SkillHostility.enabled()
				? LegendaryActionCombat.defaultTargets(context, context.owner().position(), radius, true)
				: LegendaryActionCombat.playerTargets(context, context.owner().position(), radius);
		return targets.stream().map(LivingEntity.class::cast)
				.filter(player -> LegendaryActionCombat.hasLineOfSight(context.owner(), player))
				.toList();
	}

	private record Instance(@javax.annotation.Nullable ThreatVisualEntity visual, int warning, double radius, long start) implements LegendaryActionInstance {
		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			ServerLevel level = context.level();
			if (visual != null && !visual.isRemoved()) {
				Vec3 ground = LegendaryActionCombat.groundProjection(context.owner(), 48.0D);
				visual.setPos(ground.x, ground.y, ground.z);
				float sky = (float) (context.owner().getY() - ground.y) + context.owner().getBbHeight() + 6.0F;
				visual.update(age < warning ? ThreatVisualEntity.WARNING : ThreatVisualEntity.IMPACT,
						age / (float) warning, (float) radius, 0.0F, sky, 0, Vec3.ZERO);
				// 候选名单只供预警。命中由畏怖服务单独同步，非五的倍数也要及时撤回。
				if (age % 5 == 0 || age == warning) {
					var data = new CompoundTag();
					data.putInt("owner", context.owner().getId());
					data.putLong("start", start);
					data.putInt("wind", warning);
					if (age < warning) data.putIntArray("targets", visibleTargets(context, radius).stream()
							.mapToInt(Entity::getId).sorted().toArray());
					visual.controlData(data);
				}
			}
			if (age < warning) {
				if (age % 7 == 0) {
					LegendaryVisuals.sound(level, context.center(),
							SoundEvents.ENDER_DRAGON_GROWL, 0.85F,
							0.62F + age * 0.012F);
				}
				return true;
			}
			if (age == warning) {
				FrightfulPresenceService.apply(context, visibleTargets(context, radius), level.getGameTime());
				LegendaryVisuals.sound(level, context.center(),
						SoundEvents.ENDER_DRAGON_GROWL, 1.0F, 0.55F);
			}
			return false;
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			if (visual != null) {
				visual.finish(reason);
			}
		}
	}
}
