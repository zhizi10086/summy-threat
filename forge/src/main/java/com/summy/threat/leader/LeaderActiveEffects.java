package com.summy.threat.leader;

import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.combat.ArmorPenetration;
import com.summy.threat.combat.ArmorShred;
import com.summy.threat.combat.SkillHostility;
import com.summy.threat.equipment.ArmorAffixEffects;
import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.equipment.ThreatMovementContext;
import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.RayVisuals;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ScriptedSkillParameters;
import com.summy.threat.scaling.ScriptedSkillRules;

import com.summy.threat.legendary.TargetedAction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static com.summy.threat.scaling.ScriptedSkillParameters.COOLDOWN;
import static com.summy.threat.scaling.ScriptedSkillParameters.DAMAGE;
import static com.summy.threat.scaling.ScriptedSkillParameters.RANGE;
import static com.summy.threat.scaling.ScriptedSkillParameters.RADIUS;
import static com.summy.threat.scaling.ScriptedSkillParameters.WINDUP;

/** 区域首领主动技能状态机和低层结算入口。 */
public final class LeaderActiveEffects {
	private static final UUID TECTONIC_SLOW =
			UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000521");
	private static final UUID COLLAPSE_SLOW =
			UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000522");
	private static final String SLOW_NAME = "summy_threat:leader_ability/tectonic_slow";
	private static final String COLLAPSE_SLOW_NAME = "summy_threat:leader_ability/collapse_slow";
	// 圆心只跟随前 10 刻，之后留 24 刻给玩家离开落点。
	private static final int TECTONIC_TRACK_TICKS = 10;
	private static final int TECTONIC_WARNING_TICKS = TECTONIC_TRACK_TICKS + 24;
	private static final int COLLAPSE_WARNING_TICKS = 30;
	private static final int COLLAPSE_ACTIVE_TICKS = 160;

	private record TectonicCast(long triggerTick, LivingEntity target, Vec3 point, double damage, int windup, double radius, double slow, int slowDuration) {
	}

	private record ArmorCast(long triggerTick, LivingEntity target, double damage, int windup, double range, double penetration) {
	}

	private record RayCast(long start, int windup, LivingEntity target, Vec3 origin, Vec3 direction, double range, double damage) {
		long triggerTick() { return start + windup; }
	}

	private record GravityCast(long triggerTick, double damage, int windup, double radius, int pullDuration) {
	}

	private record PullState(LivingEntity target, UUID owner, long start, long until, String movementId) {
	}

	private record PhaseCast(long triggerTick, Vec3 start, Vec3 end, Vec3 direction,
			LivingEntity target, double damage, int windup, double range, boolean clipped, Vec3 intended) {
	}

	private record Recoil(long start, Vec3 last, Vec3 bounce) {
	}

	private record IronState(long endTick, int hits, double damage, int duration, double radius, double reduction, int hitsRequired) {
		IronState withHits(int count) { return new IronState(endTick, count, damage, duration, radius, reduction, hitsRequired); }
	}

	private record CollapseState(long warningEnd, long nextDamage, long endTick, Vec3 point, double damage, double radius,
			int windup, int duration, int interval, double slow) {
		CollapseState next() { return new CollapseState(warningEnd, nextDamage + interval, endTick, point, damage, radius,
				windup, duration, interval, slow); }
	}

	private record Slow(LivingEntity target, UUID source, long until, UUID modifier, String name,
			double amount) {
	}

	private record ControlBudget(Vec3 base, double x, double z, double y) {
	}

	private static final class PendingHit {
		private final LivingEntity target;
		private final DamageSource source;
		private boolean seen;
		private boolean canceled;
		private float amount;

		private PendingHit(LivingEntity target, DamageSource source) {
			this.target = target;
			this.source = source;
		}
	}

	private static final Map<UUID, TectonicCast> TECTONIC = new HashMap<>();
	private static final Map<UUID, ArmorCast> ARMOR = new HashMap<>();
	private static final Map<UUID, RayCast> RAY = new HashMap<>();
	private static final Map<UUID, GravityCast> GRAVITY = new HashMap<>();
	private static final List<PullState> PULLS = new java.util.ArrayList<>();
	private static final Map<UUID, Recoil> RECOIL = new HashMap<>();
	private static final Map<UUID, PhaseCast> PHASE = new HashMap<>();
	private static final Map<UUID, IronState> IRON = new HashMap<>();
	private static final Map<UUID, IronState> IRON_PENDING = new HashMap<>();
	private static final Map<UUID, CollapseState> COLLAPSE = new HashMap<>();
	private static final Map<UUID, Long> COLLAPSE_LAST_HIT = new HashMap<>();
	private static final Map<String, Long> READY = new HashMap<>();
	private static final Map<String, Slow> SLOWS = new HashMap<>();
	private static final Map<UUID, ControlBudget> CONTROL = new HashMap<>();
	private static final Map<UUID, ResourceKey<Level>> OWNER_LEVELS = new HashMap<>();
	private static final ThreadLocal<Deque<PendingHit>> SKILL_HITS =
			ThreadLocal.withInitial(ArrayDeque::new);

	private LeaderActiveEffects() {
	}

	public static void tickLeader(LivingEntity owner, long now) {
		if (!ScalingState.enabled() || MonsterScaler.kindOf(owner) != MonsterScaler.Kind.LEADER) {
			cleanupLeader(owner);
			return;
		}
		OWNER_LEVELS.put(owner.getUUID(), owner.level().dimension());
		LeaderAbilityId active = activeAbility(owner);
		if (active != LeaderAbilityId.PHASE_LUNGE) RECOIL.remove(owner.getUUID());
		if (active == null) {
			cleanupLeader(owner);
			return;
		}
		if (active == LeaderAbilityId.TECTONIC_RUPTURE) {
			tickTectonic(owner, now);
		} else if (active == LeaderAbilityId.ARMOR_BREAKER) {
			tickArmor(owner, now);
		} else if (active == LeaderAbilityId.HUNT_RAY) {
			tickRay(owner, now);
		} else if (active == LeaderAbilityId.GRAVITY_PULSE) {
			tickGravity(owner, now);
		} else if (active == LeaderAbilityId.PHASE_LUNGE) {
			tickPhase(owner, now);
		} else if (active == LeaderAbilityId.IRON_GUARD) {
			tickIron(owner, now);
		} else if (active == LeaderAbilityId.COLLAPSE_FIELD) {
			tickCollapse(owner, now);
		}
	}

	@SubscribeEvent
	public static void onLivingTick(LivingEvent.LivingTickEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide()) {
			return;
		}
		if (MonsterScaler.kindOf(entity) == MonsterScaler.Kind.LEADER) {
			tickLeader(entity, entity.level().getGameTime());
		}
	}

	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		for (ServerLevel level : event.getServer().getAllLevels()) {
			tickServer(level, level.getGameTime());
		}
	}

	public static void tickServer(ServerLevel level, long now) {
		for (UUID ownerId : List.copyOf(IRON_PENDING.keySet())) {
			if (level.getEntity(ownerId) instanceof LivingEntity owner && owner.isAlive()) {
				resolveIronCounter(owner, IRON_PENDING.remove(ownerId));
			}
		}
		PULLS.removeIf(pull -> {
			if (pull.until() <= now || !pull.target().isAlive()) {
				return true;
			}
			if (pull.target().level() != level) {
				return false;
			}
			Entity source = level.getEntity(pull.owner());
			if (source instanceof LivingEntity caster && (!caster.isAlive() || !LeaderTargeting.isTarget(caster, pull.target()))) {
				SkillVisuals.finish(caster, LeaderAbilityId.GRAVITY_PULSE.id(), "pull:" + pull.target().getUUID());
				return true;
			}
			if (!(source instanceof LivingEntity owner)) {
				return true;
			}
			Vec3 diff = owner.position().subtract(pull.target().position());
			Vec3 flat = new Vec3(diff.x, 0.0D, diff.z);
			if (flat.lengthSqr() > 1.0E-5D) {
				double resistance = pull.target().getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
				double strength = 0.12D * (1.0D - Math.max(0.0D, Math.min(1.0D, resistance)));
				Vec3 direction = flat.normalize().scale(strength);
				control(pull.target(), pull.movementId(), pull.until(),
						direction.x, direction.z, 0.0D);
				LeaderVisuals.gravityPull(owner, pull.target(), pull.start(), pull.until());
			} else {
				SkillVisuals.finish(owner, LeaderAbilityId.GRAVITY_PULSE.id(), "pull:" + pull.target().getUUID());
			}
			return false;
		});
		for (String id : new HashSet<>(SLOWS.keySet())) {
			Slow slow = SLOWS.get(id);
			if (slow == null || slow.target().level() != level) {
				continue;
			}
			if (slow.until() <= now || !slow.target().isAlive() || SkillHostility.excludedPlayer(slow.target())
					|| SkillHostility.enabled() && (!(level.getEntity(slow.source()) instanceof LivingEntity owner)
							|| !LeaderTargeting.isTarget(owner, slow.target()))) {
				SLOWS.remove(id);
				if (slow != null) {
					removeModifier(slow.target(), Attributes.MOVEMENT_SPEED, slow.modifier());
				}
			}
		}
		CONTROL.clear();
	}

	@SubscribeEvent
	public static void onLivingDeath(LivingDeathEvent event) {
		cleanupLeader(event.getEntity());
	}

	@SubscribeEvent
	public static void onLevelUnload(LevelEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel level) {
			cleanupLevel(level);
		}
	}

	public static void cleanupLevel(ServerLevel level) {
		ResourceKey<Level> dimension = level.dimension();
		for (Map.Entry<UUID, ResourceKey<Level>> entry : new HashMap<>(OWNER_LEVELS).entrySet()) {
			if (dimension.equals(entry.getValue())) {
				cleanupOwner(entry.getKey());
			}
		}
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		TECTONIC.clear();
		ARMOR.clear();
		RAY.clear();
		GRAVITY.clear();
		PULLS.clear();
		PHASE.clear();
		RECOIL.clear();
		IRON.clear();
		IRON_PENDING.clear();
		COLLAPSE.clear();
		COLLAPSE_LAST_HIT.clear();
		READY.clear();
		SLOWS.clear();
		CONTROL.clear();
		OWNER_LEVELS.clear();
		SKILL_HITS.remove();
	}

	public static void cleanupLeader(LivingEntity owner) {
		cleanupLeader(owner, true);
	}

	static void cleanupLeader(LivingEntity owner, boolean clearCooldowns) {
		if (!owner.level().isClientSide()) {
			for (LeaderAbilityId id : LeaderAbilityId.activeValues()) {
				SkillVisuals.clear(owner, id.id());
			}
		}
		if (clearCooldowns) cleanupOwner(owner.getUUID());
		else clearTransient(owner.getUUID());
	}

	@SubscribeEvent
	public static void onEntityLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel level
				&& event.getEntity() instanceof LivingEntity owner
				&& level.dimension().equals(OWNER_LEVELS.get(owner.getUUID()))) {
			// 锁定位置属于旧维度。保留冷却，但不把未完成的施法带过去。
			clearTransient(owner.getUUID());
		}
	}

	private static void cleanupOwner(UUID ownerId) {
		clearTransient(ownerId);
		String prefix = ownerId + "|";
		READY.keySet().removeIf(key -> key.startsWith(prefix));
	}

	private static void clearTransient(UUID ownerId) {
		TECTONIC.remove(ownerId);
		ARMOR.remove(ownerId);
		RAY.remove(ownerId);
		GRAVITY.remove(ownerId);
		PHASE.remove(ownerId);
		RECOIL.remove(ownerId);
		IRON.remove(ownerId);
		IRON_PENDING.remove(ownerId);
		COLLAPSE.remove(ownerId);
		PULLS.removeIf(pull -> pull.owner().equals(ownerId));
		for (String key : new HashSet<>(SLOWS.keySet())) {
			Slow slow = SLOWS.get(key);
			if (slow != null && slow.source().equals(ownerId)) {
				SLOWS.remove(key);
				removeModifier(slow.target(), Attributes.MOVEMENT_SPEED, slow.modifier());
			}
		}
		OWNER_LEVELS.remove(ownerId);
	}

	public static void resetAbilities(LivingEntity owner) {
		cleanupLeader(owner);
		COLLAPSE_LAST_HIT.clear();
	}

	public static boolean hasIronGuard(LivingEntity owner) {
		return IRON.containsKey(owner.getUUID());
	}

	private static void tickTectonic(LivingEntity owner, long now) {
		TectonicCast cast = TECTONIC.get(owner.getUUID());
		if (cast != null) {
			long elapsed = now - (cast.triggerTick() - cast.windup());
			if (elapsed >= 0L && elapsed < TECTONIC_TRACK_TICKS && canTrack(owner, cast.target())) {
				cast = new TectonicCast(cast.triggerTick(), cast.target(), cast.target().position(), cast.damage(), cast.windup(), cast.radius(), cast.slow(), cast.slowDuration());
				TECTONIC.put(owner.getUUID(), cast);
			}
			if (elapsed >= 0L && now < cast.triggerTick()) {
				tectonicVisual(owner, cast, ThreatVisualEntity.WARNING);
			}
			if (now >= cast.triggerTick()) {
				resolveTectonic(owner, cast);
				TECTONIC.remove(owner.getUUID());
			}
			return;
		}
		LivingEntity target = LeaderTargeting.currentTarget(owner);
		if (ready(owner, LeaderAbilityId.TECTONIC_RUPTURE) > now || !canTrack(owner, target)) {
			return;
		}
		Vec3 point = target.position();
		var params = parameters(owner, LeaderAbilityId.TECTONIC_RUPTURE);
		int windup = params.ticks(WINDUP, TECTONIC_WARNING_TICKS);
		double radius = params.get(RADIUS, 4.5D);
		TECTONIC.put(owner.getUUID(), new TectonicCast(now + windup, target, point, params.get(DAMAGE, 120),
				windup, radius, params.get("movement_slow_ratio", 0.30D), params.ticks("slow_duration_ticks", 40)));
		READY.put(cooldownKey(owner, LeaderAbilityId.TECTONIC_RUPTURE), now + params.ticks(COOLDOWN, 160));
		tectonicVisual(owner, TECTONIC.get(owner.getUUID()), ThreatVisualEntity.WARNING);
		if (owner.level() instanceof ServerLevel level) {
			LeaderVisuals.play(level, point, SoundEvents.POINTED_DRIPSTONE_LAND, 0.85F, 0.65F);
		}
	}

	private static void tickArmor(LivingEntity owner, long now) {
		ArmorCast cast = ARMOR.get(owner.getUUID());
		if (cast != null) {
			long elapsed = now - (cast.triggerTick() - cast.windup());
			if (now < cast.triggerTick() && canTrack(owner, cast.target())) {
				LeaderVisuals.armorWarning(owner, cast.target(), elapsed, cast.windup());
			}
			if (now >= cast.triggerTick()) {
				LivingEntity target = cast.target();
				if (canTrack(owner, target) && owner.distanceTo(target) <= cast.range()) {
					target.invulnerableTime = 0;
					DamageSource source = owner.damageSources().mobAttack(owner);
					float amount = skillDamage(owner, target, cast.damage());
					boolean landed = amount > 0 && skillHurt(owner, target, source,
							() -> ArmorPenetration.hurt(target, source, amount, cast.penetration()));
					if (landed) {
						ArmorShred.applyCorrosion(target);
						LeaderVisuals.armorImpact(owner, target);
					} else {
						LeaderVisuals.finish(owner, LeaderAbilityId.ARMOR_BREAKER);
					}
					if (owner.level() instanceof ServerLevel level) {
						LeaderVisuals.play(level, target.position(), SoundEvents.ANVIL_LAND,
								1.0F, 0.55F);
						LeaderVisuals.play(level, target.position(), SoundEvents.DEEPSLATE_BREAK,
								0.8F, 0.7F);
					}
				} else {
					LeaderVisuals.finish(owner, LeaderAbilityId.ARMOR_BREAKER);
				}
				ARMOR.remove(owner.getUUID());
			}
			return;
		}
		LivingEntity target = LeaderTargeting.currentTarget(owner);
		if (ready(owner, LeaderAbilityId.ARMOR_BREAKER) > now || !canTrack(owner, target)) return;
		var params = parameters(owner, LeaderAbilityId.ARMOR_BREAKER);
		double range = params.get(RANGE, 5.0D);
		if (owner.distanceTo(target) > range) {
			return;
		}
		int windup = params.ticks(WINDUP, 16);
		ARMOR.put(owner.getUUID(), new ArmorCast(now + windup, target, params.get(DAMAGE, 120),
				windup, range, params.get("armor_penetration", 0.50D)));
		READY.put(cooldownKey(owner, LeaderAbilityId.ARMOR_BREAKER), now + params.ticks(COOLDOWN, 140));
		LeaderVisuals.armorWarning(owner, target, 0L, windup);
		if (owner.level() instanceof ServerLevel level) {
			LeaderVisuals.play(level, target.position(), SoundEvents.ANVIL_HIT, 0.75F, 0.65F);
		}
	}

	private static void tickRay(LivingEntity owner, long now) {
		RayCast cast = RAY.get(owner.getUUID());
		if (cast != null) {
			long elapsed = now - cast.start();
			if (elapsed >= 0L && elapsed < cast.windup() - 10L && canTrack(owner, cast.target())) {
				Vec3 origin = owner.getEyePosition();
				Vec3 diff = cast.target().getBoundingBox().getCenter().subtract(origin);
				if (diff.lengthSqr() > 1.0E-5D) {
					cast = new RayCast(cast.start(), cast.windup(), cast.target(), origin, diff.normalize(), cast.range(), cast.damage());
					RAY.put(owner.getUUID(), cast);
				}
			}
			if (now < cast.triggerTick() && elapsed % 2L == 0L) {
				showRay(owner, cast);
			}
			if (now >= cast.triggerTick()) {
				resolveRay(owner, cast);
				RAY.remove(owner.getUUID());
			}
			return;
		}
		LivingEntity target = LeaderTargeting.currentTarget(owner);
		if (ready(owner, LeaderAbilityId.HUNT_RAY) > now || !canTrack(owner, target)) return;
		var params = parameters(owner, LeaderAbilityId.HUNT_RAY);
		double range = params.get(RANGE, 20);
		if (owner.distanceTo(target) > range) {
			return;
		}
		Vec3 origin = owner.getEyePosition();
		Vec3 diff = target.getBoundingBox().getCenter().subtract(origin);
		if (diff.lengthSqr() < 1.0E-5D) {
			return;
		}
		int windup = params.ticks(WINDUP, 25);
		RAY.put(owner.getUUID(), new RayCast(now, windup, target, origin, diff.normalize(), range, params.get(DAMAGE, 75)));
		READY.put(cooldownKey(owner, LeaderAbilityId.HUNT_RAY), now + params.ticks(COOLDOWN, 180));
		showRay(owner, RAY.get(owner.getUUID()));
		if (owner.level() instanceof ServerLevel level) {
			LeaderVisuals.play(level, origin, SoundEvents.BEACON_POWER_SELECT, 0.75F, 1.25F);
		}
	}

	private static void tickGravity(LivingEntity owner, long now) {
		GravityCast cast = GRAVITY.get(owner.getUUID());
		if (cast != null) {
			long elapsed = now - (cast.triggerTick() - cast.windup());
			if (now < cast.triggerTick()) {
				LeaderVisuals.gravityWarning(owner, elapsed, cast.windup(), cast.radius());
			}
			if (now >= cast.triggerTick()) {
				resolveGravity(owner, now, cast);
				GRAVITY.remove(owner.getUUID());
			}
			return;
		}
		if (ready(owner, LeaderAbilityId.GRAVITY_PULSE) > now) return;
		var params = parameters(owner, LeaderAbilityId.GRAVITY_PULSE);
		double radius = params.get(RADIUS, 8.0D);
		if (targetsAt(owner, owner.position(), radius).isEmpty()) return;
		int windup = params.ticks(WINDUP, 20);
		GRAVITY.put(owner.getUUID(), new GravityCast(now + windup, params.get(DAMAGE, 40),
				windup, radius, params.ticks("pull_duration_ticks", 10)));
		READY.put(cooldownKey(owner, LeaderAbilityId.GRAVITY_PULSE), now + params.ticks(COOLDOWN, 160));
		LeaderVisuals.gravityWarning(owner, 0L, windup, radius);
		if (owner.level() instanceof ServerLevel level) {
			LeaderVisuals.play(level, owner.position(), SoundEvents.AMETHYST_BLOCK_RESONATE,
					0.8F, 0.7F);
		}
	}

	private static void tickPhase(LivingEntity owner, long now) {
		Recoil state = RECOIL.get(owner.getUUID());
		if (state != null) {
			recoil(owner, state, now);
			return;
		}
		PhaseCast cast = PHASE.get(owner.getUUID());
		if (cast != null) {
			long elapsed = now - (cast.triggerTick() - cast.windup());
			if (elapsed >= 0L && elapsed < 8L && canTrack(owner, cast.target())) {
				PhaseCast updated = phaseCast(owner, cast.target(), cast.triggerTick(), cast.damage(), cast.windup(), cast.range());
				if (updated != null) {
					cast = updated;
					PHASE.put(owner.getUUID(), cast);
				}
			}
			if (now < cast.triggerTick()) {
				LeaderVisuals.phaseWarning(owner, cast.start(), cast.end(), elapsed, cast.windup(), cast.clipped());
			}
			if (now >= cast.triggerTick()) {
				resolvePhase(owner, cast);
				PHASE.remove(owner.getUUID());
			}
			return;
		}
		LivingEntity target = LeaderTargeting.currentTarget(owner);
		if (ready(owner, LeaderAbilityId.PHASE_LUNGE) > now || !canTrack(owner, target)) return;
		var params = parameters(owner, LeaderAbilityId.PHASE_LUNGE);
		double range = params.get(RANGE, 12.0D);
		if (owner.distanceTo(target) > range) return;
		int windup = params.ticks(WINDUP, 16);
		PhaseCast started = phaseCast(owner, target, now + windup, params.get(DAMAGE, 120), windup, range);
		if (started == null) {
			return;
		}
		PHASE.put(owner.getUUID(), started);
		READY.put(cooldownKey(owner, LeaderAbilityId.PHASE_LUNGE), now + params.ticks(COOLDOWN, 180));
		LeaderVisuals.phaseWarning(owner, started.start(), started.end(), 0L, windup, started.clipped());
		if (owner.level() instanceof ServerLevel level) {
			LeaderVisuals.play(level, started.start(), SoundEvents.TRIDENT_RIPTIDE_1, 0.75F, 0.8F);
		}
	}

	private static void tickIron(LivingEntity owner, long now) {
		IronState state = IRON.get(owner.getUUID());
		if (state != null) {
			if (now >= state.endTick()) {
				IRON.remove(owner.getUUID());
				LeaderVisuals.finish(owner, LeaderAbilityId.IRON_GUARD);
			} else {
				LeaderVisuals.ironGuard(owner, state.hits(), state.endTick() - now, state.duration(), state.hitsRequired());
			}
			return;
		}
		LivingEntity target = LeaderTargeting.currentTarget(owner);
		if (ready(owner, LeaderAbilityId.IRON_GUARD) > now || !canTrack(owner, target)
				|| owner.distanceTo(target) > 8.0D) {
			return;
		}
		var params = parameters(owner, LeaderAbilityId.IRON_GUARD);
		int duration = params.ticks("duration_ticks", 60);
		int hitsRequired = params.ticks("hits_required", 3);
		IRON.put(owner.getUUID(), new IronState(now + duration, 0, params.get(DAMAGE, 180), duration,
				params.get(RADIUS, 5.0D), params.get("damage_reduction", 0.30D), hitsRequired));
		READY.put(cooldownKey(owner, LeaderAbilityId.IRON_GUARD), now + params.ticks(COOLDOWN, 220));
		LeaderVisuals.ironGuard(owner, 0, duration, duration, hitsRequired);
		if (owner.level() instanceof ServerLevel level) {
			LeaderVisuals.play(level, owner.position(), SoundEvents.ANVIL_PLACE, 0.7F, 1.2F);
		}
	}

	private static void tickCollapse(LivingEntity owner, long now) {
		CollapseState state = COLLAPSE.get(owner.getUUID());
		if (state == null) {
			LivingEntity target = LeaderTargeting.currentTarget(owner);
			if (ready(owner, LeaderAbilityId.COLLAPSE_FIELD) > now || !canTrack(owner, target)) {
				return;
			}
			Vec3 point = target.position();
			var params = parameters(owner, LeaderAbilityId.COLLAPSE_FIELD);
			int windup = params.ticks(WINDUP, COLLAPSE_WARNING_TICKS);
			int duration = params.ticks("duration_ticks", COLLAPSE_ACTIVE_TICKS);
			long warningEnd = now + windup;
			COLLAPSE.put(owner.getUUID(),
					new CollapseState(warningEnd, warningEnd, warningEnd + duration, point, params.get(DAMAGE, 12),
							params.get(RADIUS, 5), windup, duration, params.ticks("hit_interval_ticks", 20),
							params.get("movement_slow_ratio", 0.20D)));
			READY.put(cooldownKey(owner, LeaderAbilityId.COLLAPSE_FIELD), now + params.ticks(COOLDOWN, 240));
			collapseVisual(owner, COLLAPSE.get(owner.getUUID()), ThreatVisualEntity.WARNING);
			if (owner.level() instanceof ServerLevel level) {
				LeaderVisuals.play(level, point, SoundEvents.DEEPSLATE_BREAK, 0.8F, 0.6F);
			}
			return;
		}
		if (now >= state.endTick()) {
			COLLAPSE.remove(owner.getUUID());
			LeaderVisuals.finish(owner, LeaderAbilityId.COLLAPSE_FIELD);
			return;
		}
		if (now < state.warningEnd()) {
			collapseVisual(owner, state, ThreatVisualEntity.WARNING);
			return;
		}
		List<LivingEntity> targets = targetsAt(owner, state.point(), state.radius());
		for (LivingEntity target : targets) {
			if (state.slow() > 0) applySlow(owner, target, now, 10L, COLLAPSE_SLOW, COLLAPSE_SLOW_NAME, -state.slow());
		}
		if (now >= state.nextDamage()) {
			for (LivingEntity target : targets) {
				Long last = COLLAPSE_LAST_HIT.get(target.getUUID());
				if (last != null && now < last) {
					continue;
				}
				target.invulnerableTime = 0;
				boolean landed = skillHurt(owner, target,
						owner.damageSources().indirectMagic(owner, owner),
						skillDamage(owner, target, state.damage()));
				if (landed) {
					COLLAPSE_LAST_HIT.put(target.getUUID(), now + state.interval());
				}
			}
			state = state.next();
			COLLAPSE.put(owner.getUUID(), state);
			if (owner.level() instanceof ServerLevel level) {
				if ((now - state.warningEnd()) % 40L == 0L) {
					LeaderVisuals.play(level, state.point(), SoundEvents.GRAVEL_HIT,
							0.55F, 0.55F);
				}
			}
		}
		collapseVisual(owner, state, ThreatVisualEntity.ACTIVE);
	}

	// 短亮表示场地检查。减速和实际命中仍由服务器逐目标判断。
	private static void collapseVisual(LivingEntity owner, CollapseState state, byte phase) {
		var id = LeaderAbilityId.COLLAPSE_FIELD;
		SkillVisuals.ground(owner, ThreatVisualEntity.LEADER, id.id(), id.color(), "main", phase,
				state.point(), state.radius(), state.warningEnd() - state.windup(), state.windup(),
				state.duration(), state.interval(), Vec3.ZERO, 1, 0);
	}

	private static void tectonicVisual(LivingEntity owner, TectonicCast cast, byte phase) {
		var id = LeaderAbilityId.TECTONIC_RUPTURE;
		SkillVisuals.ground(owner, ThreatVisualEntity.LEADER, id.id(), id.color(), "main", phase,
				cast.point(), cast.radius(), cast.triggerTick() - cast.windup(), cast.windup(),
				1, 1, Vec3.ZERO, 1, TECTONIC_TRACK_TICKS);
	}

	private static void showRay(LivingEntity owner, RayCast cast) {
		RayVisuals.aim(owner, LeaderAbilityId.HUNT_RAY.id(), LeaderAbilityId.HUNT_RAY.color(), cast.origin(),
				clipRay(owner, cast.origin(), cast.direction(), cast.range()), cast.start(), cast.triggerTick());
	}

	private static void resolveRay(LivingEntity owner, RayCast cast) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		BlockHitResult block = clipRay(owner, cast.origin(), cast.direction(), cast.range());
		Vec3 end = block.getLocation();
		var shot = new RayVisuals(owner, LeaderAbilityId.HUNT_RAY.id(), LeaderAbilityId.HUNT_RAY.color(),
				cast.origin(), block, cast.start(), cast.triggerTick());
		for (LivingEntity target : lineTargets(owner, cast.origin(), end, 1.0D)) {
			if (!shot.reaches(target)) continue;
			target.invulnerableTime = 0;
			if (skillHurt(owner, target, owner.damageSources().indirectMagic(owner, owner),
					skillDamage(owner, target, cast.damage()))) {
				shot.hit(target);
			}
		}
		shot.fire();
		level.playSound(null, cast.origin().x, cast.origin().y, cast.origin().z,
				SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.95F, 1.35F);
	}

	private static void resolveGravity(LivingEntity owner, long now, GravityCast cast) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		for (LivingEntity target : targetsAt(owner, owner.position(), cast.radius())) {
			target.invulnerableTime = 0;
			boolean landed = skillHurt(owner, target,
					owner.damageSources().indirectMagic(owner, owner),
					skillDamage(owner, target, cast.damage()));
			if (landed && cast.pullDuration() > 0 && MonsterScaler.kindOf(target) != MonsterScaler.Kind.BOSS
					&& MonsterScaler.kindOf(target) != MonsterScaler.Kind.LEADER) {
				String movementId = "leader_gravity_pulse:" + owner.getUUID() + ":" + now
						+ ":" + target.getUUID();
				PULLS.add(new PullState(target, owner.getUUID(), now, now + cast.pullDuration(), movementId));
			}
		}
		LeaderVisuals.gravityImpact(owner, cast.radius(), now, cast.windup());
		LeaderVisuals.play(level, owner.position(), SoundEvents.AMETHYST_BLOCK_CHIME,
				0.9F, 1.15F);
		LeaderVisuals.play(level, owner.position(), SoundEvents.BEACON_DEACTIVATE,
				0.9F, 0.65F);
	}

	private static void resolvePhase(LivingEntity owner, PhaseCast cast) {
		if (!(owner.level() instanceof ServerLevel level)) return;
		// 锁向后新墙可以缩短预警，拆墙不能延长攻击线，更不能对空气反弹。
		var stop = PhaseLungePath.trace(owner, cast.start(), cast.intended(), true);
		if (stop != null && stop.end().distanceToSqr(cast.start()) > cast.end().distanceToSqr(cast.start()) + 1E-8) {
			stop = PhaseLungePath.trace(owner, cast.start(), cast.end(), true);
		}
		Vec3 here = owner.position();
		if (stop == null || !owner.isAlive() || owner.isPassenger() || TargetedAction.bound(owner)
				|| here.distanceToSqr(cast.start()) > 16 || Math.abs(stop.feet().y - here.y) > 1.0001) {
			LeaderVisuals.finish(owner, LeaderAbilityId.PHASE_LUNGE);
			return;
		}
		// 锁定后仍可能被推离。只有实际所在位置也能安全抵达时才执行原来的攻击线。
		if (here.distanceToSqr(cast.start()) > 1E-8) {
			var route = PhaseLungePath.trace(owner, here, stop.feet(), true);
			if (route == null || route.blocked() || route.feet().y > stop.feet().y + 1E-6) {
				LeaderVisuals.finish(owner, LeaderAbilityId.PHASE_LUNGE);
				return;
			}
		}
		Vec3 end = stop.end(), feet = stop.feet();
		owner.moveTo(feet.x, feet.y, feet.z, owner.getYRot(), owner.getXRot());
		LeaderVisuals.phaseImpact(owner, cast.start(), end, cast.triggerTick(), cast.windup(), stop.contact());
		LeaderVisuals.play(level, cast.start(), SoundEvents.TRIDENT_RIPTIDE_3, 1.0F, 0.9F);
		LeaderVisuals.play(level, cast.start(), SoundEvents.ENDER_DRAGON_FLAP, 0.8F, 1.0F);
		if (stop.blocked()) {
			if (owner instanceof Mob mob) mob.getNavigation().stop();
			owner.setDeltaMovement(owner.getDeltaMovement().multiply(0, 1, 0));
			Vec3 d = cast.direction();
			Vec3 bounce = PhaseLungePath.reflection(d, stop.normal(), end.distanceTo(cast.start()));
			if (bounce.lengthSqr() > 0) {
				var free = PhaseLungePath.trace(owner, feet, feet.add(bounce), false);
				if (free != null && free.blocked() && free.end().distanceTo(feet) < .15) {
					bounce = d.scale(-bounce.length());
				}
				RECOIL.put(owner.getUUID(), new Recoil(cast.triggerTick(), feet, bounce));
			}
		}
		// 原目标仍有一次 1.5 格补查；两条入口共用通视、敌我与去重，墙后的目标不清帧。
		var targets = lineTargets(owner, cast.start(), end, 1.0D);
		LivingEntity locked = cast.target();
		if (canTrack(owner, locked) && !targets.contains(locked) && locked.distanceToSqr(end) <= 2.25D) targets.add(locked);
		for (LivingEntity target : targets) {
			if (!owner.isAlive() || owner.level() != level || owner.position().distanceToSqr(feet) > 1E-6) break;
			Vec3 center = target.getBoundingBox().getCenter();
			double along = Math.max(0, Math.min(end.distanceTo(cast.start()), center.subtract(cast.start()).dot(cast.direction())));
			// 在台阶上从实际脚高向外查通视，避免腰线落入方块。末端直接复用落点。
			Vec3 projected = cast.start().add(cast.direction().scale(along));
			var sample = projected.distanceToSqr(end) < 1E-8 ? stop : PhaseLungePath.trace(owner, cast.start(), projected, true);
			if (sample == null) continue;
			Vec3 from = sample.feet().add(0, owner.getBbHeight() * .5, 0);
			if (!canTrack(owner, target) || level.clip(new ClipContext(from, center,
					ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() != HitResult.Type.MISS) continue;
			target.invulnerableTime = 0;
			if (skillHurt(owner, target, owner.damageSources().mobAttack(owner), skillDamage(owner, target, cast.damage()))) {
				control(target, "leader_phase_lunge:" + owner.getUUID() + ":" + cast.triggerTick(),
						cast.triggerTick() + 20L, cast.direction().x * .8, cast.direction().z * .8, .25);
			}
		}
	}

	// 三刻只退离，逐段检查新增阻挡；死亡、外部移位或控制接管后不再写入后续位置。
	private static void recoil(LivingEntity owner, Recoil state, long now) {
		long age = now - state.start();
		if (age == 0) return;
		RECOIL.remove(owner.getUUID());
		Vec3 pos = owner.position();
		if (age < 1 || age > 3 || !owner.isAlive() || owner.isPassenger() || TargetedAction.bound(owner)
				|| pos.distanceToSqr(state.last()) > .25) {
			SkillVisuals.recoilStep(owner, state.start(), -1);
			return;
		}
		Vec3 step = state.bounce().scale(age == 1 ? .55 : age == 2 ? .30 : .15);
		var stop = PhaseLungePath.trace(owner, pos, pos.add(step), false);
		if (stop == null) {
			SkillVisuals.recoilStep(owner, state.start(), -1);
			return;
		}
		owner.setPos(stop.feet());
		SkillVisuals.recoilStep(owner, state.start(), (int) age);
		if (!stop.blocked() && age < 3) RECOIL.put(owner.getUUID(), new Recoil(state.start(), owner.position(), state.bounce()));
	}

	private static void resolveIronCounter(LivingEntity owner, IronState state) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		// 受击回调可能移动施法者。只在刻末取一次点，判伤、音效和反击圈共用。
		Vec3 center = owner.position();
		for (LivingEntity target : targetsAt(owner, center, state.radius())) {
			target.invulnerableTime = 0;
			skillHurt(owner, target, owner.damageSources().mobAttack(owner),
					skillDamage(owner, target, state.damage()));
		}
		LeaderVisuals.ironCounter(owner, center, state.radius());
		LeaderVisuals.play(level, center, SoundEvents.BELL_BLOCK, 1.0F, 0.65F);
		LeaderVisuals.play(level, center, SoundEvents.ANVIL_LAND, 0.9F, 0.55F);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public static void observeLivingHurt(LivingHurtEvent event) {
		for (PendingHit hit : SKILL_HITS.get()) {
			if (hit.target == event.getEntity() && hit.source == event.getSource()) {
				hit.seen = true;
				hit.canceled = event.isCanceled();
				hit.amount = event.getAmount();
				return;
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onLivingDamage(LivingDamageEvent event) {
		LivingEntity owner = event.getEntity();
		IronState state = IRON.get(owner.getUUID());
		if (!ScalingState.enabled() || state == null || event.isCanceled() || event.getAmount() <= 0.0F) {
			return;
		}
		long now = owner.level().getGameTime();
		if (now >= state.endTick()) {
			IRON.remove(owner.getUUID());
			LeaderVisuals.finish(owner, LeaderAbilityId.IRON_GUARD);
			return;
		}
		boolean bypass = event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY);
		if (!bypass) {
			event.setAmount(event.getAmount() * (1.0F - (float) state.reduction()));
		}
		Entity sourceEntity = event.getSource().getEntity();
		if (sourceEntity instanceof LivingEntity attacker
				&& LeaderTargeting.isTarget(owner, attacker)) {
			int hits = state.hits() + 1;
			if (owner.level() instanceof ServerLevel level) LeaderVisuals.play(level, owner.position(), SoundEvents.BELL_RESONATE,
					0.5F, 1.15F + Math.min(2, hits) * 0.08F);
			if (hits >= state.hitsRequired()) {
				IRON_PENDING.put(owner.getUUID(), state);
				IRON.remove(owner.getUUID());
			} else {
				IRON.put(owner.getUUID(), state.withHits(hits));
				LeaderVisuals.ironGuard(owner, hits, state.endTick() - now, state.duration(), state.hitsRequired());
			}
		}
	}

	private static boolean skillHurt(LivingEntity owner, LivingEntity target,
			DamageSource source, BooleanSupplier action) {
		if (!LeaderTargeting.isTarget(owner, target)) {
			return false;
		}
		LeaderAbilityId active = activeAbility(owner);
		String abilityId = active == null ? "leader_skill" : active.id();
		PendingHit hit = new PendingHit(target, source);
		Deque<PendingHit> hits = SKILL_HITS.get();
		hits.push(hit);
		boolean accepted;
		try {
			accepted = ThreatHitContext.call(target, source, ThreatCategory.LEADER_ABILITY,
					abilityId, action::getAsBoolean);
		} finally {
			hits.pop();
			if (hits.isEmpty()) {
				SKILL_HITS.remove();
			}
		}
		return accepted && hit.seen && !hit.canceled && hit.amount > 0.0F;
	}

	private static boolean skillHurt(LivingEntity owner, LivingEntity target,
			DamageSource source, float amount) {
		return amount > 0 && skillHurt(owner, target, source, () -> target.hurt(source, amount));
	}

	private static void resolveTectonic(LivingEntity owner, TectonicCast cast) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		for (LivingEntity target : targetsAt(owner, cast.point(), cast.radius())) {
			target.invulnerableTime = 0;
			boolean landed = skillHurt(owner, target, owner.damageSources().mobAttack(owner),
					skillDamage(owner, target, cast.damage()));
			if (landed) {
				pushFromPoint(target, cast.point(), 0.8D, 0.25D,
						"leader_tectonic_rupture:" + owner.getUUID() + ":" + cast.triggerTick(),
						cast.triggerTick() + 20L);
				if (cast.slow() > 0 && cast.slowDuration() > 0) applySlow(owner, target, cast.triggerTick(), cast.slowDuration(),
						TECTONIC_SLOW, SLOW_NAME, -cast.slow());
			}
		}
		tectonicVisual(owner, cast, ThreatVisualEntity.IMPACT);
		LeaderVisuals.play(level, cast.point(), SoundEvents.GENERIC_EXPLODE, 0.95F, 0.6F);
		LeaderVisuals.play(level, cast.point(), SoundEvents.GRAVEL_BREAK, 0.8F, 0.55F);
	}

	private static void applySlow(LivingEntity owner, LivingEntity target, long now, long duration,
			UUID modifier, String name, double amount) {
		String key = target.getUUID() + "|" + modifier;
		Slow existing = SLOWS.get(key);
		long until = Math.max(now + duration, existing == null ? 0L : existing.until());
		SLOWS.put(key, new Slow(target, owner.getUUID(), until, modifier, name, amount));
		AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(modifier);
			speed.addTransientModifier(new AttributeModifier(modifier, name, amount,
					AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
	}

	private static void pushFromPoint(LivingEntity target, Vec3 point, double horizontal,
			double vertical, String movementId, long expiresAt) {
		Vec3 diff = new Vec3(target.getX() - point.x, 0.0D, target.getZ() - point.z);
		if (diff.lengthSqr() < 1.0E-4D) {
			diff = new Vec3(0.0D, 0.0D, 1.0D);
		}
		diff = diff.normalize().scale(horizontal);
		control(target, movementId, expiresAt, diff.x, diff.z, vertical);
	}

	private static void control(LivingEntity target, String movementId, long expiresAt,
			double x, double z, double y) {
		if (SkillHostility.excludedPlayer(target)) return;
		ThreatMovementContext.run(target, movementId, expiresAt, () -> {
			if (target instanceof net.minecraft.server.level.ServerPlayer player
					&& ArmorAffixEffects.blocksForcedMovement(player)) {
				return;
			}
			applyControl(target, x, z, y);
		});
	}

	private static void applyControl(LivingEntity target, double x, double z, double y) {
		if (com.summy.threat.legendary.TargetedAction.bound(target)) return;
		ControlBudget current = CONTROL.get(target.getUUID());
		Vec3 base = current == null ? target.getDeltaMovement() : current.base();
		double dx = x + (current == null ? 0.0D : current.x());
		double dz = z + (current == null ? 0.0D : current.z());
		double dy = y + (current == null ? 0.0D : current.y());
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		if (horizontal > 1.5D) {
			dx = dx / horizontal * 1.5D;
			dz = dz / horizontal * 1.5D;
		}
		dy = Math.max(-0.5D, Math.min(0.5D, dy));
		CONTROL.put(target.getUUID(), new ControlBudget(base, dx, dz, dy));
		target.setDeltaMovement(base.x + dx, base.y + dy, base.z + dz);
		target.hurtMarked = true;
	}

	private static List<LivingEntity> targetsAt(LivingEntity owner, Vec3 point, double radius) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return List.of();
		}
		List<LivingEntity> out = new ArrayList<>();
		LivingEntity current = LeaderTargeting.currentTarget(owner);
		if (current != null && current.distanceToSqr(point) <= radius * radius
				&& LeaderTargeting.isTarget(owner, current)) {
			out.add(current);
		}
		AABB area = new AABB(point, point).inflate(radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				target -> target.distanceToSqr(point) <= radius * radius
						&& LeaderTargeting.isTarget(owner, target))) {
			if (!out.contains(target)) {
				out.add(target);
			}
		}
		return out;
	}

	private static List<LivingEntity> lineTargets(LivingEntity owner, Vec3 start, Vec3 end,
			double radius) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return List.of();
		}
		List<LivingEntity> out = new ArrayList<>();
		LivingEntity current = LeaderTargeting.currentTarget(owner);
		if (current != null
				&& distanceToSegmentSqr(current.getBoundingBox().getCenter(), start, end)
						<= radius * radius
				&& LeaderTargeting.isTarget(owner, current)) {
			out.add(current);
		}
		AABB area = new AABB(start, end).inflate(radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				target -> LeaderTargeting.isTarget(owner, target)
						&& distanceToSegmentSqr(target.getBoundingBox().getCenter(), start, end)
								<= radius * radius)) {
			if (!out.contains(target)) {
				out.add(target);
			}
		}
		return out;
	}

	private static double distanceToSegmentSqr(Vec3 point, Vec3 start, Vec3 end) {
		Vec3 segment = end.subtract(start);
		double lengthSqr = segment.lengthSqr();
		if (lengthSqr <= 1.0E-8D) {
			return point.distanceToSqr(start);
		}
		double t = point.subtract(start).dot(segment) / lengthSqr;
		t = Math.max(0.0D, Math.min(1.0D, t));
		return point.distanceToSqr(start.add(segment.scale(t)));
	}

	private static boolean canTrack(LivingEntity owner, LivingEntity target) {
		return target != null && target.isAlive() && target.level() == owner.level()
				&& LeaderTargeting.isTarget(owner, target);
	}

	private static PhaseCast phaseCast(LivingEntity owner, LivingEntity target, long triggerTick, double damage, int windup, double range) {
		Vec3 start = owner.position();
		Vec3 diff = new Vec3(target.getX() - start.x, 0.0D, target.getZ() - start.z);
		if (diff.lengthSqr() < 1.0E-5D) {
			return null;
		}
		double distance = Math.max(0.0D, Math.min(range, diff.length() - 1.0D));
		Vec3 direction = diff.normalize();
		Vec3 intended = start.add(direction.scale(distance));
		var stop = PhaseLungePath.trace(owner, start, intended, true);
		return stop == null ? null : new PhaseCast(triggerTick, start, stop.end(), direction, target, damage, windup,
				range, stop.blocked(), intended);
	}

	// 预警沿用与猎杀射线命中检测相同的方块裁剪。
	private static BlockHitResult clipRay(LivingEntity owner, Vec3 origin, Vec3 direction, double range) {
		Vec3 end = origin.add(direction.scale(range));
		return owner.level().clip(new ClipContext(origin, end,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
	}

	private static float skillDamage(LivingEntity owner, LivingEntity target, double base) {
		int tl = Math.max(10, ScalingState.clampTl(
				owner.getPersistentData().getInt(MonsterScaler.TAG_TL)));
		double factor = LeaderTargeting.isPlayerSide(target) ? 1.0D : 10.0D;
		return (float) (base * ScalingState.relativeAttackMultiplier(tl)
				* ScalingState.rAtk() * factor);
	}

	private static ScriptedSkillParameters.Values parameters(LivingEntity owner, LeaderAbilityId ability) {
		return LeaderSkillConfig.parameters(ability.id(),
				ScriptedSkillParameters.forOwner(owner, ScriptedSkillRules.Family.LEADER, ability.id()));
	}

	private static long ready(LivingEntity owner, LeaderAbilityId ability) {
		return READY.getOrDefault(cooldownKey(owner, ability), 0L);
	}

	private static String cooldownKey(LivingEntity owner, LeaderAbilityId ability) {
		return owner.getUUID() + "|" + ability.id();
	}

	private static LeaderAbilityId activeAbility(LivingEntity owner) {
		return activeAbility(LeaderAbilityState.abilities(owner));
	}

	static LeaderAbilityId activeAbility(List<LeaderAbilityId> selected) {
		for (LeaderAbilityId id : selected) {
			if (id.type() == LeaderAbilityId.Type.ACTIVE) {
				return id;
			}
		}
		return null;
	}

	private static void removeModifier(LivingEntity target,
			net.minecraft.world.entity.ai.attributes.Attribute attribute, UUID id) {
		AttributeInstance instance = target.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(id);
		}
	}
}
