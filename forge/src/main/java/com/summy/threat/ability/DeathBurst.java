package com.summy.threat.ability;

import com.summy.threat.combat.SkillHostility;
import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.legendary.ThreatVisualEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;

/** 服务端死亡快照。每次死亡独立起算；视觉代理的创建、追踪与否不参与伤害判定。 */
final class DeathBurst {
	private static final int WIND = 20, TAIL = 16;
	private static final Map<ServerLevel, Map<LivingEntity, DeathBurst>> ACTIVE = new IdentityHashMap<>();
	private final LivingEntity source;
	private final long start;
	private final Vec3 origin;
	private final AABB bounds;
	private final double radius;
	private final float base, cap;
	private final Predicate<LivingEntity> enemy;
	private LivingDeathEvent pending;
	private ThreatVisualEntity visual;
	private boolean spent;

	private DeathBurst(LivingDeathEvent event, ServerLevel level, double radius, float base, float cap) {
		pending = event;
		source = event.getEntity();
		start = level.getGameTime();
		origin = source.position();
		this.radius = radius;
		this.base = base;
		this.cap = cap;
		var box = source.getBoundingBox();
		bounds = new AABB(origin.x - radius, box.minY - 3, origin.z - radius,
				origin.x + radius, box.maxY + 3, origin.z + radius);
		enemy = SkillHostility.deathTargets(source);
	}

	static void schedule(LivingDeathEvent event, ServerLevel level, double radius, float base, float cap) {
		ACTIVE.computeIfAbsent(level, ignored -> new IdentityHashMap<>()).computeIfAbsent(event.getEntity(),
				ignored -> new DeathBurst(event, level, radius, base, cap));
	}

	static void tick(ServerLevel level) {
		var events = ACTIVE.get(level);
		if (events == null) return;
		if (!AbilityEffects.enabled()) {
			clear(level);
			return;
		}
		// 快照迭代，连锁造成的新死亡留到下一轮确认，仍按各自死亡刻计时。
		for (var burst : new ArrayList<>(events.values())) {
			if (!burst.advance(level)) {
				events.remove(burst.source);
				burst.removeVisual();
			}
		}
		if (events.isEmpty()) ACTIVE.remove(level);
	}

	private boolean advance(ServerLevel level) {
		long age = level.getGameTime() - start;
		if (age >= WIND + TAIL || !level.hasChunkAt(BlockPos.containing(origin)) || source.getHealth() > 0) return false;
		if (pending != null) {
			// 等 Forge 事件结束，后序监听器取消死亡时不能留下假预警。
			if (pending.isCanceled()) return false;
			pending = null;
			visual = ThreatVisualEntity.spawnDeathBurst(level, origin, start, WIND, TAIL, (float) radius);
		}
		if (!spent && age >= WIND) {
			spent = true;
			var damage = source.damageSources().indirectMagic(source, source);
			for (var target : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
				if (target.position().subtract(origin).horizontalDistanceSqr() > radius * radius + 1E-9
						|| !enemy.test(target)) continue;
				float amount = target instanceof Player player
						? Math.min(base, playerInputLimit(player, damage.scalesWithDifficulty())) : base;
				AbilityEffects.damageExtra(target, damage, amount, false, ThreatCategory.TL_ABILITY, AbilityId.DEATH_BURST.id());
			}
			level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1F, .8F);
			level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, .6F, .9F);
		}
		return true;
	}

	// Player.hurt 在 Forge 减伤事件前按难度缩放。只反算上限，让低伤、抗性和吸收照常结算。
	private float playerInputLimit(Player player, boolean scaled) {
		float limit = player.getMaxHealth() * cap;
		if (!scaled) return limit;
		return switch (player.level().getDifficulty()) {
			case PEACEFUL -> 0F;
			// 简单为 min(x / 2 + 1, x)，小额伤害不折半。
			case EASY -> Math.max(limit, (limit - 1F) * 2F);
			case NORMAL -> limit;
			case HARD -> {
				float input = limit / 1.5F;
				// 按原版的乘除顺序检查浮点舍入，避免放大后越过上限。
				yield input * 3F / 2F > limit ? Math.nextDown(input) : input;
			}
		};
	}

	private void removeVisual() {
		if (visual != null && !visual.isRemoved()) visual.discard();
	}

	static void clear(ServerLevel level) {
		var events = ACTIVE.remove(level);
		if (events != null) events.values().forEach(DeathBurst::removeVisual);
	}
}
