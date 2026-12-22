package com.summy.threat.legendary;

import com.summy.threat.combat.SkillHostility;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** 回响判罪：玩家直接攻击后在原地留下延迟声波。 */
final class EchoSentenceAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 35;
	static final int ECHO_DELAY = 10;
	static final int ECHO_FLASH = 8;
	static final float ECHO_RADIUS = 2.5F;

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		if (context.target() == null || !context.target().isAlive()) {
			return null;
		}
		var params = context.parameters();
		int warning = params.ticks("windup_ticks", WARNING_TICKS);
		int acceptEnd = warning + params.ticks("duration_ticks", 150);
		int delay = params.ticks("echo_delay_ticks", ECHO_DELAY);
		int interval = params.ticks("trigger_interval_ticks", 30);
		double radius = params.get("radius", ECHO_RADIUS);
		ThreatVisualEntity visual = ThreatVisualEntity.spawnGround(context.level(),
				LegendaryActionId.ECHO_SENTENCE, context.owner().position(),
				acceptEnd + delay + 1, (float) radius, delay, 0.0F);
		Instance instance = new Instance(context.owner().getUUID(), context.test() ? context.target().getUUID() : null, visual,
				warning, acceptEnd, delay, interval, radius);
		EchoSentenceService.activate(context.owner().getUUID(), instance);
		return instance;
	}

	static final class Instance implements LegendaryActionInstance {
		private final UUID ownerId;
		private final UUID testTarget;
		private final ThreatVisualEntity visual;
		private final int warning, acceptEnd, delay, interval;
		private final double radius;
		private final List<PendingEcho> impacts = new ArrayList<>();
		private int[] listeners = new int[0];
		private final Map<UUID, Long> nextTrigger = new HashMap<>();
		private final Map<UUID, PendingEcho> pending = new HashMap<>();
		private int age;
		private boolean active = true;

		private Instance(UUID ownerId, UUID testTarget, @javax.annotation.Nullable ThreatVisualEntity visual,
				int warning, int acceptEnd, int delay, int interval, double radius) {
			this.testTarget = testTarget;
			this.ownerId = ownerId;
			this.visual = visual;
			this.warning = warning;
			this.acceptEnd = acceptEnd;
			this.delay = delay;
			this.interval = interval;
			this.radius = radius;
		}

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			this.age = age;
			ServerLevel level = context.level();
			if (age < warning) {
				if (age % 7 == 0) {
					LegendaryVisuals.sound(level, context.center(),
							SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.8F,
							0.75F + age * 0.01F);
				}
			}
			if (age >= warning && !pending.isEmpty()) {
				Iterator<Map.Entry<UUID, PendingEcho>> iterator = pending.entrySet().iterator();
				while (iterator.hasNext()) {
					PendingEcho echo = iterator.next().getValue();
					if (level.getGameTime() < echo.dueAt) {
						continue;
					}
					iterator.remove();
					resolve(context, echo);
					if (visual != null) {
						impacts.add(new PendingEcho(echo.position, level.getGameTime()));
					}
				}
			}
			updateVisual(context, age, level.getGameTime());
			if (age >= acceptEnd + delay) {
				active = false;
				return false;
			}
			return true;
		}

		boolean accepts(LivingEntity owner, LivingEntity attacker) {
			return LegendaryActionRuntime.validTarget(owner, attacker)
					|| testTarget != null && testTarget.equals(attacker.getUUID())
							&& attacker.isAlive() && attacker.level() == owner.level()
							&& !SkillHostility.excludedPlayer(attacker);
		}

		boolean canTrigger(UUID playerId, long now) {
			return active && age >= warning && age < acceptEnd
					&& !pending.containsKey(playerId)
					&& now >= nextTrigger.getOrDefault(playerId, 0L);
		}

		void trigger(UUID playerId, Vec3 position, long now) {
			pending.put(playerId, new PendingEcho(position, now + delay));
			nextTrigger.put(playerId, now + interval);
		}

		private void resolve(LegendaryActionContext context, PendingEcho echo) {
			ServerLevel level = context.level();
			for (LivingEntity target : LegendaryActionCombat.cylinderTargets(
					context, echo.position, radius, 2.0D, 2.0D)) {
				LegendaryActionCombat.hit(context, target,
						LegendaryActionCombat.DamageKind.SONIC_BOOM, 65.0D);
			}
			LegendaryVisuals.sound(level, echo.position,
					SoundEvents.WARDEN_SONIC_BOOM, 0.85F, 1.1F);
		}

		private void updateVisual(LegendaryActionContext context, int age, long now) {
			if (visual == null || visual.isRemoved()) {
				return;
			}
			Vec3 owner = context.owner().position();
			visual.setPos(owner.x, owner.y, owner.z);
			visual.update(age < warning ? ThreatVisualEntity.WARNING : ThreatVisualEntity.ACTIVE,
					age / (float) (acceptEnd + delay), (float) radius, delay, 0.0F, 0, Vec3.ZERO);

			// 声纹提示只标记附近的战斗玩家，触发回响仍以真实承伤为准。
			if (age >= acceptEnd) {
				listeners = new int[0];
			} else if (age % 5 == 0) {
				listeners = LegendaryActionCombat.playerTargets(context, owner, 48.0D).stream()
						.mapToInt(Entity::getId).sorted().toArray();
			}
			impacts.removeIf(echo -> now - echo.dueAt >= ECHO_FLASH);
			ListTag points = new ListTag();
			pending.values().forEach(echo -> points.add(echo.toVisual(false)));
			impacts.forEach(echo -> points.add(echo.toVisual(true)));
			// 监听名单可以为空；登记关闭与最后一枚回响消失是不同的时刻。
			var data = SkillVisuals.waveData(context.owner(), now - age, warning, acceptEnd - warning);
			data.putBoolean("accepting", age >= warning && age < acceptEnd);
			data.putIntArray("targets", listeners);
			data.put("echoes", points);
			visual.controlData(data);
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			active = false;
			pending.clear();
			nextTrigger.clear();
			EchoSentenceService.deactivate(ownerId, this);
			impacts.clear();
			if (visual != null) {
				visual.finish(reason);
			}
		}
	}

	static Vec3 echoPosition(CompoundTag tag) {
		return new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
	}

	private record PendingEcho(Vec3 position, long dueAt) {
		private CompoundTag toVisual(boolean impact) {
			CompoundTag tag = new CompoundTag();
			tag.putDouble("x", position.x);
			tag.putDouble("y", position.y);
			tag.putDouble("z", position.z);
			tag.putLong("tick", dueAt);
			tag.putBoolean("impact", impact);
			return tag;
		}
	}
}
