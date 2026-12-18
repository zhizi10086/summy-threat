package com.summy.threat.legendary;

import com.summy.threat.combat.SkillHostility;
import com.summy.threat.leader.LeaderTargeting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.summy.threat.scaling.ScriptedSkillParameters.DURATION;
import static com.summy.threat.scaling.ScriptedSkillParameters.RADIUS;
import static com.summy.threat.scaling.ScriptedSkillParameters.WINDUP;

/** 翠玉之光：两道三维慢速追踪光柱。 */
final class JadeLightAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 30;
	private static final int ACTIVE_TICKS = 160;
	// 原版玩家平地基础步行约 4.317 格/秒，每秒 20 刻。
	private static final double PLAYER_SPEED = 4.317D / 20.0D;
	static final double CONTACT_RADIUS = 0.4D;
	private static final double CONTACT_HEIGHT = 4.0D;

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		Map<UUID, LivingEntity> selected = selectTargets(context);
		if (selected.isEmpty()) {
			return null;
		}
		ServerLevel level = context.level();
		int warning = context.parameters().ticks(WINDUP, WARNING_TICKS);
		int active = context.parameters().ticks(DURATION, ACTIVE_TICKS);
		double radius = context.parameters().get(RADIUS, CONTACT_RADIUS);
		var params = context.parameters();
		double speed = PLAYER_SPEED * params.get("tracking_speed_ratio", 0.90D);
		int interval = params.ticks("hit_interval_ticks", 10);
		int burn = params.ticks("burn_seconds", 2);
		long expiresAt = level.getGameTime() + warning + active + 20L;
		List<Beam> beams = new ArrayList<>();
		for (LivingEntity target : selected.values()) {
			ThreatVisualEntity visual = ModLegendaryEntities.THREAT_VISUAL.get().create(level);
			if (visual != null) {
				Vec3 feet = feet(target);
				visual.initialize(ThreatVisualEntity.LEGENDARY, LegendaryActionId.JADE_LIGHT.id(),
						ThreatVisualEntity.BEAM, LegendaryActionId.JADE_LIGHT.color(), expiresAt);
				visual.setJadeVisualTiming(warning, active, target.getId());
				visual.setPos(feet.x, feet.y, feet.z);
				visual.update(ThreatVisualEntity.WARNING, 0.0F, (float) radius, 0.0F,
						0.0F, ThreatVisualEntity.LOCKED, Vec3.ZERO);
				if (!level.addFreshEntity(visual)) {
					visual = null;
				}
			}
			beams.add(new Beam(target.getUUID(), visual, contactAnchor(target)));
		}
		LegendaryVisuals.sound(level, context.center(), SoundEvents.BEACON_ACTIVATE,
				0.7F, 1.7F);
		return new Instance(beams, warning, active, radius, speed, interval, burn);
	}

	private static Map<UUID, LivingEntity> selectTargets(LegendaryActionContext context) {
		Map<UUID, LivingEntity> selected = new LinkedHashMap<>();
		LivingEntity primary = context.target();
		if (LegendaryActionCombat.canAffect(context, primary) && primary.distanceTo(context.owner()) <= 32.0D
				&& (SkillHostility.enabled() || primary instanceof Player)) {
			selected.put(primary.getUUID(), primary);
		}
		// 第二根沿用首要目标的阵营，避免玩家战斗自动分出一根追怪物。
		boolean playerSide = primary != null && LeaderTargeting.isPlayerSide(primary);
		List<LivingEntity> nearby = LegendaryActionCombat.defaultTargets(context, context.owner().position(), 32.0D, true);
		nearby.sort(java.util.Comparator.comparingDouble(target -> target.distanceToSqr(context.owner())));
		for (LivingEntity target : nearby) {
			if (selected.size() >= 2) {
				break;
			}
			if (LeaderTargeting.isPlayerSide(target) == playerSide
					&& (SkillHostility.enabled() || target instanceof Player)) {
				selected.putIfAbsent(target.getUUID(), target);
			}
		}
		return selected;
	}

	private static Vec3 feet(LivingEntity entity) {
		return new Vec3(entity.getX(), entity.getBoundingBox().minY, entity.getZ());
	}

	private static Vec3 contactAnchor(LivingEntity entity) {
		return new Vec3(entity.getX(),
				LegendaryActionMath.jadeContactAnchorY(entity.getY(), entity.getBbHeight()), entity.getZ());
	}

	private static final class Instance implements LegendaryActionInstance {
		private final List<Beam> beams;
		private final int warning;
		private final int active;
		private final double radius;
		private final double speed;
		private final int interval;
		private final int burn;
		private final Map<UUID, Integer> hitCounts = new HashMap<>();

		private Instance(List<Beam> beams, int warning, int active, double radius, double speed, int interval, int burn) {
			this.beams = beams;
			this.warning = warning;
			this.active = active;
			this.radius = radius;
			this.speed = speed;
			this.interval = interval;
			this.burn = burn;
		}

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			ServerLevel level = context.level();
			beams.removeIf(beam -> {
				LivingEntity target = entity(level, beam.targetId);
				boolean invalid = !LegendaryActionCombat.canAffect(context, target)
						|| target.level() != level
						|| target.position().distanceTo(beam.contact) > 32.0D;
				if (invalid) {
					beam.discardVisual();
				}
				return invalid;
			});
			if (beams.isEmpty() || age >= warning + active) {
				return false;
			}
			for (Beam beam : beams) {
				LivingEntity target = entity(level, beam.targetId);
				if (target == null) {
					continue;
				}
				Vec3 goal = contactAnchor(target);
				Vec3 delta = goal.subtract(beam.contact);
				double distance = delta.length();
				if (distance > 1.0E-6D) {
					Vec3 step = delta.scale(Math.min(distance, speed) / distance);
					beam.contact = beam.contact.add(step);
				}
				if (beam.hasVisual()) {
					Vec3 feet = feet(target);
					beam.visual.setPos(feet.x, feet.y, feet.z);
					beam.offset = new Vec3(beam.contact.x - feet.x,
							LegendaryActionMath.jadeVisualAnchorY(beam.contact.y, target.getBbHeight()) - feet.y,
							beam.contact.z - feet.z);
				}
			}
			if (age < warning) {
				for (Beam beam : beams) {
					updateVisual(beam, ThreatVisualEntity.WARNING, age / (float) warning);
				}
				if (age % 5 == 0) {
					LegendaryVisuals.sound(level, context.center(),
							SoundEvents.NOTE_BLOCK_CHIME.value(), 0.45F,
							1.0F + age / (float) warning);
				}
				return true;
			}
			boolean damageTick = (age - warning) % interval == 0;
			Set<UUID> hitThisCycle = new HashSet<>();
			for (Beam beam : beams) {
				beam.impactTicks = Math.max(0, beam.impactTicks - 1);
				if (damageTick) {
					LivingEntity victim = chooseVictim(context, beam, hitThisCycle);
					if (victim != null && hitThisCycle.add(victim.getUUID())) {
						// 受击对象可能是途经者，先冻结实际接触位置，只有结算成功才发送。
						Vec3 struck = victim.position().add(0, Math.min(1.59D, victim.getBbHeight() * .9D), 0);
						int previous = hitCounts.getOrDefault(victim.getUUID(), 0);
						int multiplier = LegendaryActionMath.jadeMultiplier(previous, LeaderTargeting.isPlayerSide(victim));
						if (LegendaryActionCombat.hit(context, victim,
								LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, 12.0D, multiplier)) {
							hitCounts.put(victim.getUUID(), previous + 1);
							if (burn > 0) victim.setSecondsOnFire(burn);
							if (beam.hasVisual()) beam.visual.setJadeImpact(age - warning, struck);
							beam.impactTicks = 5;
							beam.intensity = Math.min(1.0F, multiplier / 12.0F);
						}
					}
				}
				byte phase = beam.impactTicks > 0 ? ThreatVisualEntity.IMPACT : ThreatVisualEntity.ACTIVE;
				updateVisual(beam, phase, (age - warning) / (float) active);
			}
			return true;
		}

		private LivingEntity chooseVictim(LegendaryActionContext context, Beam beam,
				Set<UUID> alreadyHit) {
			List<LivingEntity> contacts = contacts(context, beam);
			if (contacts.isEmpty()) {
				return null;
			}
			for (LivingEntity player : contacts) {
				if (player.getUUID().equals(beam.targetId)
						&& !alreadyHit.contains(player.getUUID())) {
					return player;
				}
			}
			return contacts.stream()
					.filter(player -> !alreadyHit.contains(player.getUUID()))
					.min(java.util.Comparator.comparingDouble(player ->
							horizontalDistanceSqr(player.position(), beam.contact)))
					.orElse(null);
		}

		private List<LivingEntity> contacts(LegendaryActionContext context, Beam beam) {
			AABB volume = new AABB(
					beam.contact.x - radius,
					LegendaryActionMath.jadeContactMinY(
							beam.contact.y, CONTACT_HEIGHT),
					beam.contact.z - radius,
					beam.contact.x + radius,
					LegendaryActionMath.jadeContactMaxY(beam.contact.y),
					beam.contact.z + radius);
			return context.level().getEntitiesOfClass(LivingEntity.class, volume.inflate(0.01D),
					target -> LegendaryActionCombat.canAffect(context, target)
							&& (SkillHostility.enabled() || target instanceof Player)
							&& target.getBoundingBox().intersects(volume));
		}

		private static double horizontalDistanceSqr(Vec3 first, Vec3 second) {
			double dx = first.x - second.x;
			double dz = first.z - second.z;
			return dx * dx + dz * dz;
		}

		private void updateVisual(Beam beam, byte phase, float progress) {
			if (beam.hasVisual()) {
				beam.visual.update(phase, progress, (float) radius, 0.0F,
						beam.impactTicks == 0 ? 0.0F : beam.intensity, ThreatVisualEntity.LOCKED, beam.offset);
			}
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			for (Beam beam : beams) {
				if (beam.hasVisual()) {
					beam.visual.finish(reason);
				}
			}
			beams.clear();
		}
	}

	private static LivingEntity entity(ServerLevel level, UUID id) {
		return level.getEntity(id) instanceof LivingEntity living ? living : null;
	}

	private static final class Beam {
		final UUID targetId;
		@javax.annotation.Nullable
		final ThreatVisualEntity visual;
		Vec3 contact;
		Vec3 offset = Vec3.ZERO;
		int impactTicks;
		float intensity;

		Beam(UUID targetId, @javax.annotation.Nullable ThreatVisualEntity visual, Vec3 contact) {
			this.targetId = targetId;
			this.visual = visual;
			this.contact = contact;
		}

		boolean hasVisual() {
			return visual != null && !visual.isRemoved();
		}

		void discardVisual() {
			if (hasVisual()) {
				visual.discard();
			}
		}
	}
}
