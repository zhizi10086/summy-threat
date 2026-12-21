package com.summy.threat.eximus;

import com.summy.threat.combat.SkillHostility;
import com.summy.threat.leader.LeaderTargeting;

import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.mixin.PathNavigationAccessor;
import com.summy.threat.api.event.ThreatArchetypeChangedEvent;
import com.summy.threat.equipment.ArmorAffixEffects;
import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.equipment.ThreatMovementContext;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ScriptedSkillParameters;
import com.summy.threat.scaling.ScriptedSkillRules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static com.summy.threat.scaling.ScriptedSkillParameters.COOLDOWN;
import static com.summy.threat.scaling.ScriptedSkillParameters.DAMAGE;
import static com.summy.threat.scaling.ScriptedSkillParameters.DURATION;
import static com.summy.threat.scaling.ScriptedSkillParameters.HEAL_PERCENT;
import static com.summy.threat.scaling.ScriptedSkillParameters.RADIUS;
import static com.summy.threat.scaling.ScriptedSkillParameters.RANGE;
import static com.summy.threat.scaling.ScriptedSkillParameters.WAVE_INTERVAL;

/**
 * 8 个卓越者专属原型的实际效果。
 *
 * <p>这里只处理“原型”层；TL 能力仍由 {@code AbilityEffects} 处理，卓越护盾由
 * {@link EximusShield} 处理。所有范围伤害统一走 {@link #isOffensiveTarget}：
 * 默认按施法者自己的原生敌对关系筛选。
 */
public final class EximusArchetypeEffects {
	private static final UUID STORM_SPEED = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000401");
	private static final UUID STORM_STEP = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000402");
	private static final UUID FROST_SLOW_SPEED = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000403");
	private static final UUID FROST_SLOW_ATTACK = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000404");
	private static final UUID CAST_ROOT = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000405");
	private static final UUID VAMPIRE_SLOW_SPEED = UUID.fromString("6f5c1a2e-0009-4a0b-9d1e-000000000407");
	private static final String BETRAYAL_TARGET = "summy_reliquary:betrayal_target";
	private static final String TAG_FROST_SHIELD = "summy_threat:frost_shield";
	private static final String TAG_FROST_SHIELD_MAX = "summy_threat:frost_shield_max";
	private static final String TAG_FROST_GRANTED = "summy_threat:frost_granted";
	private static final float STORM_WAYPOINT_TOLERANCE = 2.0F;
	private static final int STORM_STUCK_LIMIT = 10;
	private static final int STORM_STUCK_REST = 40;
	private static final TagKey<EntityType<?>> STORM_MULTI_TARGET = TagKey.create(Registries.ENTITY_TYPE,
			new ResourceLocation("summy_threat", "storm_multi_target"));
	private static final int STORM_FLASH_TICKS = 3;
	private static final int STORM_FINAL_FLASH_TICKS = 6;

	private static final Map<UUID, FlameCast> FLAME = new HashMap<>();
	private static final Map<UUID, Long> FLAME_READY = new HashMap<>();
	private static final Map<UUID, FrostState> FROST_STATE = new HashMap<>();
	private record FrostGrant(UUID owner, UUID target) {
	}
	private static final Map<FrostGrant, Long> FROST_PENDING = new HashMap<>();
	private static final Map<UUID, FrostShield> FROST_SHIELDS = new HashMap<>();
	private static final Set<UUID> FROST_GRANTED = new HashSet<>();
	private static final Map<UUID, Long> FROST_SLOW = new HashMap<>();
	private static final Map<UUID, Long> VAMPIRE_SLOW = new HashMap<>();
	private static final Map<UUID, StormState> STORM = new HashMap<>();
	private static final Map<UUID, ShockState> SHOCK = new HashMap<>();
	private static final Map<UUID, Long> SHOCK_READY = new HashMap<>();
	private static final Map<UUID, List<Cloud>> CLOUDS = new HashMap<>();
	private static final Map<UUID, Long> NEXT_CLOUD = new HashMap<>();
	// 两种云共享同一受击限制，避免在重叠区域重复结算。
	private static final Map<UUID, Long> CLOUD_NEXT_HIT = new HashMap<>();
	private static final Set<UUID> CREEPER_FUSING = new HashSet<>();
	/** 当前被前摇定身的实体，避免对全部非卓越者每 tick 做属性查询。 */
	private static final Set<UUID> ROOTED = new HashSet<>();

	private EximusArchetypeEffects() {
	}

	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		long now = event.getServer().overworld().getGameTime();
		if ((now & 15L) == 0L) {
			// 减速清理不能依赖施法者存活，否则卓越者提前死亡时修饰符可能残留。
			cleanupFrostSlow(now);
			cleanupVampireSlow(now);
		}
	}

	@SubscribeEvent
	public static void onLivingTick(LivingEvent.LivingTickEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide()) {
			return;
		}
		if (ScalingState.enabled()) {
			updateFrostShieldVisual(entity);
		}
		if (!ScalingState.enabled() || !EximusShield.isEximus(entity)) {
			// 标签被清空/破盾后不再推进原型，同时兜底移除前摇定身。
			if (STORM.containsKey(entity.getUUID())) {
				resetStorm(entity);
			} else if (ROOTED.contains(entity.getUUID())) {
				root(entity, false);
			}
			return;
		}
		EximusArchetype archetype = archetype(entity);
		if (archetype == null) {
			resetStorm(entity);
			return;
		}
		if (entity.tickCount % 10 == 0) {
			ambient(entity, archetype);
		}
		long now = entity.level().getGameTime();
		if (archetype == EximusArchetype.FLAME) {
			tickFlame(entity, now);
		} else if (archetype == EximusArchetype.FROST) {
			tickFrost(entity, now);
		} else if (archetype == EximusArchetype.POISON) {
			tickPoison(entity);
		} else if (archetype == EximusArchetype.STORM) {
			tickStorm(entity, now);
		} else if (archetype == EximusArchetype.SHOCK) {
			tickShock(entity, now);
		} else if (archetype == EximusArchetype.GUARDIAN) {
			tickGuardianVisual(entity);
		} else if (archetype == EximusArchetype.VAMPIRE
				|| archetype == EximusArchetype.MAGNET) {
			tickClouds(entity, archetype, now);
		}
	}

	@SubscribeEvent
	public static void onEntityLeave(EntityLeaveLevelEvent event) {
		if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof LivingEntity owner)) {
			return;
		}
		UUID id = owner.getUUID();
		// 丢弃旧维度的场地与落点。已授予的冰盾随受益者保留。
		FLAME.remove(id);
		FROST_STATE.remove(id);
		FROST_PENDING.keySet().removeIf(grant -> grant.owner().equals(id) || grant.target().equals(id));
		SHOCK.remove(id);
		CLOUDS.remove(id);
		if (STORM.containsKey(id)) {
			resetStorm(owner, false);
		} else if (ROOTED.contains(id)) {
			root(owner, false);
		}
	}

	@SubscribeEvent
	public static void onArchetypeChanged(ThreatArchetypeChangedEvent event) {
		LivingEntity owner = event.getEntity();
		if (!(owner.level() instanceof ServerLevel) || event.getOldArchetype().isEmpty()) {
			return;
		}
		if (EximusArchetype.STORM.id().equals(event.getOldArchetype())) {
			resetStorm(owner, false);
			SkillVisuals.clear(owner, EximusArchetype.STORM.id());
		} else if (EximusArchetype.FROST.id().equals(event.getOldArchetype())) {
			// 冰盾已经授予受益者，原型变化只收掉施法者的霜环。
			FROST_STATE.remove(owner.getUUID());
			FROST_PENDING.keySet().removeIf(grant -> grant.owner().equals(owner.getUUID()));
			SkillVisuals.finish(owner, EximusArchetype.FROST.id(), "field");
		} else {
			CLOUDS.remove(owner.getUUID());
			if (EximusArchetype.SHOCK.id().equals(event.getOldArchetype()) && SHOCK.remove(owner.getUUID()) != null
					|| EximusArchetype.FLAME.id().equals(event.getOldArchetype()) && FLAME.remove(owner.getUUID()) != null) {
				root(owner, false);
			}
			SkillVisuals.clear(owner, event.getOldArchetype());
		}
	}

	private static EximusArchetype archetype(LivingEntity entity) {
		return EximusArchetype.byId(entity.getPersistentData().getString(MonsterScaler.TAG_ARCHETYPE));
	}

	private static boolean isBetrayalTarget(LivingEntity entity) {
		return entity.getPersistentData().getLong(BETRAYAL_TARGET) > entity.level().getGameTime();
	}

	private static LivingEntity currentTarget(LivingEntity owner) {
		return SkillHostility.currentTarget(owner);
	}

	private static ScriptedSkillParameters.Values parameters(LivingEntity owner, EximusArchetype archetype) {
		return ScriptedSkillParameters.forOwner(owner, ScriptedSkillRules.Family.ARCHETYPE, archetype.id());
	}

	private static double number(EximusArchetype archetype, String key) {
		return EximusSkillConfig.doubleValue(archetype.id(), key);
	}

	private static int ticks(EximusArchetype archetype, String key) {
		return EximusSkillConfig.intValue(archetype.id(), key);
	}

	private static boolean currentTargetInRange(LivingEntity owner, double range) {
		LivingEntity target = currentTarget(owner);
		return target != null && isOffensiveTarget(owner, target) && owner.distanceTo(target) <= range;
	}

	private static boolean isOffensiveTarget(LivingEntity owner, LivingEntity target) {
		if (SkillHostility.enabled()) {
			return SkillHostility.hates(owner, target);
		}
		if (!SkillHostility.eligible(owner, target)) {
			return false;
		}
		if (target instanceof Player) {
			return true;
		}
		// 卓越者自己正在追的目标始终是有效攻击目标（如僵尸追村民）。
		if (owner instanceof Mob ownerMob && ownerMob.getTarget() == target) {
			return true;
		}
		return target instanceof Mob mob && (mob.getTarget() == owner || isBetrayalTarget(mob));
	}

	private static boolean isSupportTarget(LivingEntity owner, LivingEntity target) {
		// 只把敌对生物视为“怪物友军”；村民、铁傀儡等非 Enemy 不再吃冰盾/守护。
		return SkillHostility.eligible(owner, target) && target instanceof Enemy
				&& (SkillHostility.enabled() ? !SkillHostility.hates(owner, target)
						: target != currentTarget(owner) && !isBetrayalTarget(target));
	}

	/** 玩家视角友军：玩家本人、玩家拥有/驯服单位、与任一在线玩家同队。 */
	private static boolean isPlayerAlly(LivingEntity target) {
		return LeaderTargeting.isPlayerSide(target);
	}

	private static List<LivingEntity> targets(LivingEntity owner, double radius, boolean offensive) {
		List<LivingEntity> out = new ArrayList<>();
		if (!(owner.level() instanceof ServerLevel level)) {
			return out;
		}
		AABB box = owner.getBoundingBox().inflate(radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
			if (target.distanceTo(owner) > radius) {
				continue;
			}
			if (offensive ? isOffensiveTarget(owner, target) : isSupportTarget(owner, target)) {
				out.add(target);
			}
		}
		return out;
	}

	/**
	 * 多目标索敌统一规则：玩家优先，其次按距离；每个目标最多一个实例。
	 * 少于 max 个时由调用方用随机落点补位。
	 */
	private static List<LivingEntity> selectUniqueTargets(LivingEntity owner, double radius, int max) {
		return selectUniqueTargets(owner, radius, max, target -> true);
	}

	private static List<LivingEntity> selectUniqueTargets(LivingEntity owner, double radius, int max,
			Predicate<LivingEntity> allowed) {
		if (max <= 0) {
			return List.of();
		}
		List<LivingEntity> candidates = targets(owner, radius, true);
		candidates.sort((a, b) -> {
			boolean ap = a instanceof Player;
			boolean bp = b instanceof Player;
			if (ap != bp) {
				return ap ? -1 : 1;
			}
			return Double.compare(a.distanceToSqr(owner), b.distanceToSqr(owner));
		});
		List<LivingEntity> out = new ArrayList<>();
		Set<UUID> seen = new HashSet<>();
		for (LivingEntity candidate : candidates) {
			if (allowed.test(candidate) && seen.add(candidate.getUUID())) {
				out.add(candidate);
			}
			if (out.size() >= max) {
				break;
			}
		}
		return out;
	}

	private static boolean hurt(LivingEntity owner, LivingEntity target,
			net.minecraft.world.damagesource.DamageSource source, float amount, String abilityId) {
		if (amount <= 0 || !SkillHostility.eligible(owner, target) || SkillHostility.enabled() && !isOffensiveTarget(owner, target)) {
			return false;
		}
		target.invulnerableTime = 0;
		return ThreatHitContext.call(target, source, ThreatCategory.EXIMUS_ABILITY, abilityId,
				() -> target.hurt(source, amount));
	}

	private static Vec3 flatLook(LivingEntity entity) {
		Vec3 look = entity.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0D, look.z);
		return flat.lengthSqr() < 1.0E-5D ? new Vec3(0.0D, 0.0D, 1.0D) : flat.normalize();
	}

	/** 震荡瞄准：优先当前目标的水平方向，没有目标才回退视线。 */
	private static Vec3 aimDirection(LivingEntity owner) {
		LivingEntity target = currentTarget(owner);
		if (target != null) {
			Vec3 diff = target.position().subtract(owner.position());
			Vec3 flat = new Vec3(diff.x, 0.0D, diff.z);
			if (flat.lengthSqr() > 1.0E-4D) {
				return flat.normalize();
			}
		}
		return flatLook(owner);
	}

	/** 原型技能的伤害口径：玩家/友军 1×，其他非玩家 10×。 */
	private static float skillDamage(LivingEntity owner, LivingEntity target, double d20) {
		int tl = ScalingState.clampTl(owner.getPersistentData().getInt(MonsterScaler.TAG_TL));
		double factor = isPlayerAlly(target) ? 1.0D : 10.0D;
		return (float) (d20 * ScalingState.relativeAttackMultiplier(tl)
				* ScalingState.rAtk() * factor);
	}

	/** 前摇/锁定期间把移速乘数压到 0；结束后恢复原版移速。 */
	private static void root(LivingEntity entity, boolean rooted) {
		if (rooted) {
			ROOTED.add(entity.getUUID());
		} else {
			ROOTED.remove(entity.getUUID());
		}
		AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		boolean present = speed.getModifier(CAST_ROOT) != null;
		if (rooted && !present) {
			speed.addTransientModifier(new AttributeModifier(CAST_ROOT, "summy_threat:archetype_cast_root",
					-1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
		} else if (!rooted && present) {
			speed.removeModifier(CAST_ROOT);
		}
	}

	/** 冲刺期间放大寻路节点容差，结束后恢复原值。 */
	private static void applyStormWaypoint(LivingEntity owner, StormState state, boolean sprinting) {
		if (!(owner instanceof Mob mob) || !(mob.getNavigation() instanceof PathNavigationAccessor accessor)) {
			return;
		}
		if (sprinting) {
			if (state.previousWaypoint < 0.0F) {
				state.previousWaypoint = mob.getNavigation().getMaxDistanceToWaypoint();
			}
			accessor.summyThreat$setMaxDistanceToWaypoint(STORM_WAYPOINT_TOLERANCE);
		} else if (state.previousWaypoint >= 0.0F) {
			accessor.summyThreat$setMaxDistanceToWaypoint(state.previousWaypoint);
			state.previousWaypoint = -1.0F;
		}
	}

	/** 原型清除/死亡时撤销电涌的临时速度、台阶与节点容差。 */
	private static void resetStorm(LivingEntity owner) {
		resetStorm(owner, true);
	}

	private static void resetStorm(LivingEntity owner, boolean clearVisuals) {
		StormState state = STORM.remove(owner.getUUID());
		if (state != null) {
			if (clearVisuals) {
				SkillVisuals.clear(owner, EximusArchetype.STORM.id());
			}
			applyStormWaypoint(owner, state, false);
		}
		if (owner instanceof Mob mob) {
			mob.getNavigation().stop();
		}
		applyStormSpeed(owner, false);
		root(owner, false);
	}

	private static double horizontalDistanceSqr(LivingEntity owner, StormState state) {
		double dx = owner.getX() - state.lastX;
		double dz = owner.getZ() - state.lastZ;
		return dx * dx + dz * dz;
	}

	private static void show(LivingEntity owner, EximusArchetype archetype, String slot,
			byte role, byte phase, Vec3 origin, double radius,
			float progress, float intensity, Vec3 offset, int lifetime) {
		SkillVisuals.show(owner, ThreatVisualEntity.EXIMUS, archetype.id(), archetype.color(),
				slot, role, phase, origin, (float) radius, progress, intensity, 0, offset, lifetime);
	}

	private static Vec3 chest(LivingEntity entity) {
		return entity.position().add(0.0D, entity.getBbHeight() * 0.52D, 0.0D);
	}

	private static void showLink(LivingEntity owner, EximusArchetype archetype, String slot,
			Vec3 origin, Vec3 end, int lifetime) {
		show(owner, archetype, slot, ThreatVisualEntity.BEAM, ThreatVisualEntity.IMPACT,
				origin, 0.16D, 0.0F, 1.0F, end.subtract(origin), lifetime);
	}

	static void showShield(LivingEntity entity, String id, int color, String slot, byte phase,
			float amount, int lifetime) {
		SkillVisuals.show(entity, ThreatVisualEntity.EXIMUS, id, color, slot, ThreatVisualEntity.AURA,
				phase, entity.position(), Math.max(0.45F, entity.getBbWidth() * 0.7F),
				0.0F, amount, 0, new Vec3(0.0D, entity.getBbHeight(), 0.0D), lifetime);
	}

	// ==================== 烈焰 ====================

	private static void tickFlame(LivingEntity owner, long now) {
		FlameCast cast = FLAME.get(owner.getUUID());
		if (cast == null) {
			if (now >= FLAME_READY.getOrDefault(owner.getUUID(), 0L)) {
				var params = parameters(owner, EximusArchetype.FLAME);
				var id = EximusArchetype.FLAME;
				double radius = params.get(RADIUS, number(id, RADIUS));
				if (!currentTargetInRange(owner, radius)) return;
				FLAME.put(owner.getUUID(), new FlameCast(now, radius, params.get(DAMAGE, number(id, DAMAGE)),
						ticks(id, "windup_ticks"), ticks(id, "expansion_ticks"), number(id, "wave_half_width"),
						ticks(id, "burn_seconds"), number(id, "push_strength"), number(id, "lift_strength"), new HashSet<>()));
				FLAME_READY.put(owner.getUUID(), now + params.ticks(COOLDOWN, ticks(id, COOLDOWN)));
				showFlame(owner, ThreatVisualEntity.WARNING, 0.8D, 0.0F);
				if (owner.level() instanceof ServerLevel level) {
					level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
							SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.8F, 0.8F);
				}
			}
			return;
		}
		root(owner, true);
		long elapsed = now - cast.start;
		if (elapsed < cast.windup) {
			showFlame(owner, ThreatVisualEntity.WARNING, 0.8D, elapsed / (float) cast.windup);
			return;
		}
		long flight = elapsed - cast.windup;
		if (flight <= cast.expansion) {
			float progress = flight / (float) cast.expansion;
			double radius = cast.radius * flight / cast.expansion;
			// 极快扩张时补齐两次结算之间经过的空间，默认速度下仍按当刻火墙判定。
			double inner = flight == 0L ? radius - cast.halfWidth : Math.min(radius - cast.halfWidth,
					cast.radius * (flight - 1L) / cast.expansion + cast.halfWidth);
			showFlame(owner, ThreatVisualEntity.ACTIVE, radius, progress);
			for (LivingEntity target : targets(owner, cast.radius, true)) {
				double distance = target.distanceTo(owner);
				if (distance < inner || distance > radius + cast.halfWidth
						|| !cast.hit.add(target.getUUID())) {
					continue;
				}
				hurt(owner, target, owner.damageSources().mobAttack(owner),
						skillDamage(owner, target, cast.damage), EximusArchetype.FLAME.id());
				if (!isOffensiveTarget(owner, target)) continue;
				if (cast.burnSeconds > 0) target.setSecondsOnFire(cast.burnSeconds);
				Vec3 away = target.position().subtract(owner.position());
				if ((cast.push > 0.0D || cast.lift > 0.0D) && away.lengthSqr() > 1.0E-4D) {
					Vec3 dir = away.normalize();
					ThreatMovementContext.run(target,
							"eximus_flame:" + owner.getUUID() + ":" + cast.start,
							now + 20L,
							() -> pushTarget(target, dir.x * cast.push, cast.lift, dir.z * cast.push));
				}
			}
			return;
		}
		FLAME.remove(owner.getUUID());
		SkillVisuals.finish(owner, EximusArchetype.FLAME.id(), "cast:" + cast.start);
		root(owner, false);
	}

	private static void showFlame(LivingEntity owner, byte phase, double radius, float progress) {
		var cast = FLAME.get(owner.getUUID());
		var id = EximusArchetype.FLAME;
		SkillVisuals.field(owner, id.id(), id.color(), "cast:" + cast.start, ThreatVisualEntity.PRIMARY, phase,
				owner.position(), Vec3.ZERO, (float) cast.radius, progress, cast.start, cast.windup, cast.expansion,
				0, 0, (float) cast.halfWidth, -1);
	}

	/** 保留苦力怕引线起始时的单次电弧。 */
	private static void ringParticles(LivingEntity owner, double radius, net.minecraft.core.particles.SimpleParticleType particle) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		int count = Math.max(8, (int) (radius * 3.0D));
		for (int i = 0; i < count; i++) {
			double angle = Math.PI * 2.0D * i / count;
			double x = owner.getX() + Math.cos(angle) * radius;
			double z = owner.getZ() + Math.sin(angle) * radius;
			level.sendParticles(particle, x, owner.getY() + 0.25D, z, 1, 0.05D, 0.05D, 0.05D, 0.0D);
		}
	}

	// ==================== 冰霜 ====================

	private static void tickFrost(LivingEntity owner, long now) {
		var id = EximusArchetype.FROST;
		FrostState state = FROST_STATE.computeIfAbsent(owner.getUUID(), uuid -> new FrostState(now, ticks(id, "windup_ticks")));
		long elapsed = now - state.start;
		if (elapsed < state.windup) {
			// 预警长度可调，保持原预警起始和目标尺寸。
			root(owner, true);
			float progress = elapsed / (float) state.windup;
			show(owner, EximusArchetype.FROST, "field", ThreatVisualEntity.PRIMARY, ThreatVisualEntity.WARNING,
					owner.position(), 1.0D + progress * 0.8D, progress, 1.0F, Vec3.ZERO, 2);
			return;
		}
		root(owner, false);
		// 已有冰盾不移除、不刷新；调整比例只影响新发放的护盾。
		double slowRadius = number(id, RADIUS);
		if (owner.tickCount % 10 == 0) {
			double shieldRatio = number(id, "shield_ratio");
			List<LivingEntity> candidates = new ArrayList<>();
			if (shieldRatio > 0.0D) {
				candidates.add(owner);
				candidates.addAll(targets(owner, number(id, "shield_radius"), false));
			}
			Set<UUID> nearby = new HashSet<>();
			for (LivingEntity target : candidates) {
				nearby.add(target.getUUID());
				FrostGrant grant = new FrostGrant(owner.getUUID(), target.getUUID());
				if (frostGranted(target)) {
					FROST_GRANTED.add(target.getUUID());
					FROST_PENDING.remove(grant);
					continue;
				}
				Long due = FROST_PENDING.get(grant);
				if (due == null) {
					int delay = ticks(id, "shield_delay_ticks");
					if (delay == 0) {
						grantFrostShield(target, shieldRatio);
						continue;
					}
					FROST_PENDING.put(grant, now + delay);
					if (owner.level() instanceof ServerLevel level) {
						level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(),
								target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
								4, 0.6D, 0.4D, 0.6D, 0.01D);
					}
					continue;
				}
				if (now < due) {
					continue;
				}
				grantFrostShield(target, shieldRatio);
				FROST_PENDING.remove(grant);
			}
			FROST_PENDING.keySet().removeIf(grant -> grant.owner().equals(owner.getUUID()) && !nearby.contains(grant.target()));
			// 减速光环属于攻击效果，按施法者一侧的敌对关系筛选。
			double movementSlow = number(id, "movement_slow_ratio");
			double attackSlow = number(id, "attack_slow_ratio");
			if (movementSlow > 0.0D || attackSlow > 0.0D) {
				long until = now + ticks(id, "slow_duration_ticks");
				for (LivingEntity target : targets(owner, slowRadius, true)) {
					applyFrostSlow(target, until, movementSlow, attackSlow);
				}
			}
		}
		float pulse = Math.max(0.0F, (4 - owner.tickCount % 10) / 4.0F);
		show(owner, EximusArchetype.FROST, "field", ThreatVisualEntity.PRIMARY, ThreatVisualEntity.ACTIVE,
				owner.position(), slowRadius, 0.0F, pulse, Vec3.ZERO, 2);
	}

	private static boolean frostGranted(LivingEntity target) {
		return FROST_GRANTED.contains(target.getUUID())
				|| target.getPersistentData().getBoolean(TAG_FROST_GRANTED);
	}

	private static void grantFrostShield(LivingEntity target, double ratio) {
		double max = target.getMaxHealth() * ratio;
		target.getPersistentData().putDouble(TAG_FROST_SHIELD_MAX, max);
		target.getPersistentData().putDouble(TAG_FROST_SHIELD, max);
		target.getPersistentData().putBoolean(TAG_FROST_GRANTED, true);
		FROST_SHIELDS.put(target.getUUID(), new FrostShield(max));
		FROST_GRANTED.add(target.getUUID());
		updateFrostShieldVisual(target);
	}

	/** 冰盾归受益者所有，重新载入后直接读取持久剩余值。 */
	private static void updateFrostShieldVisual(LivingEntity target) {
		CompoundTag data = target.getPersistentData();
		double amount = data.getDouble(TAG_FROST_SHIELD);
		if (amount > 0.0D) {
			double max = Math.max(amount, data.getDouble(TAG_FROST_SHIELD_MAX));
			showFrostShield(target, ThreatVisualEntity.ACTIVE, (float) (amount / max), 2);
		}
	}

	private static void showFrostShield(LivingEntity target, byte phase, float amount, int lifetime) {
		// 既有代理额外同步受益者 ID，客户端可以跟随其插值位置和躯干。
		SkillVisuals.show(target, ThreatVisualEntity.EXIMUS, EximusArchetype.FROST.id(),
				EximusArchetype.FROST.color(), "shield", ThreatVisualEntity.AURA, phase, target.position(),
				Math.max(0.45F, target.getBbWidth() * 0.7F), 0.0F, amount, 0,
				new Vec3(0.0D, target.getBbHeight(), 0.0D), lifetime, target.getId());
	}

	private static FrostShield frostShieldOf(LivingEntity target) {
		FrostShield shield = FROST_SHIELDS.get(target.getUUID());
		if (shield != null) {
			return shield;
		}
		CompoundTag data = target.getPersistentData();
		double max = Math.max(0.0D, data.getDouble(TAG_FROST_SHIELD_MAX));
		double current = Math.max(0.0D, data.getDouble(TAG_FROST_SHIELD));
		if (max <= 0.0D && current <= 0.0D) {
			return null;
		}
		shield = new FrostShield(max > 0.0D ? Math.min(current, max) : current);
		FROST_SHIELDS.put(target.getUUID(), shield);
		return shield;
	}

	private static void breakFrostShield(LivingEntity target) {
		FROST_SHIELDS.remove(target.getUUID());
		target.getPersistentData().remove(TAG_FROST_SHIELD);
		target.getPersistentData().remove(TAG_FROST_SHIELD_MAX);
		showFrostShield(target, ThreatVisualEntity.IMPACT, 0.0F, 12);
		if (target.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(),
					target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
					6, 1.0D, 0.6D, 1.0D, 0.02D);
		}
	}

	private static void applyFrostSlow(LivingEntity target, long until, double movementSlow, double attackSlow) {
		AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(FROST_SLOW_SPEED);
			if (movementSlow > 0.0D) speed.addTransientModifier(new AttributeModifier(FROST_SLOW_SPEED,
					"summy_threat:frost_slow_speed", -movementSlow, AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
		AttributeInstance attack = target.getAttribute(Attributes.ATTACK_SPEED);
		if (attack != null) {
			attack.removeModifier(FROST_SLOW_ATTACK);
			if (attackSlow > 0.0D) attack.addTransientModifier(new AttributeModifier(FROST_SLOW_ATTACK,
					"summy_threat:frost_slow_attack", -attackSlow, AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
		FROST_SLOW.put(target.getUUID(), until);
	}

	private static void cleanupFrostSlow(long now) {
		Iterator<Map.Entry<UUID, Long>> iterator = FROST_SLOW.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, Long> entry = iterator.next();
			if (entry.getValue() > now) {
				continue;
			}
			Entity entity = null;
			var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
			if (server != null) {
				for (ServerLevel level : server.getAllLevels()) {
					entity = level.getEntity(entry.getKey());
					if (entity != null) {
						break;
					}
				}
			}
			if (entity instanceof LivingEntity living) {
				AttributeInstance speed = living.getAttribute(Attributes.MOVEMENT_SPEED);
				AttributeInstance attack = living.getAttribute(Attributes.ATTACK_SPEED);
				if (speed != null) {
					speed.removeModifier(FROST_SLOW_SPEED);
				}
				if (attack != null) {
					attack.removeModifier(FROST_SLOW_ATTACK);
				}
			}
			iterator.remove();
		}
	}

	/** 使用 ST 自己的减速，避免被其它模组按药水状态清理。 */
	private static void applyVampireSlow(LivingEntity target, long until, double ratio) {
		AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(VAMPIRE_SLOW_SPEED);
			speed.addTransientModifier(new AttributeModifier(VAMPIRE_SLOW_SPEED,
					"summy_threat:vampire_slow_speed", -ratio,
					AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
		VAMPIRE_SLOW.put(target.getUUID(), until);
	}

	private static void cleanupVampireSlow(long now) {
		Iterator<Map.Entry<UUID, Long>> iterator = VAMPIRE_SLOW.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, Long> entry = iterator.next();
			if (entry.getValue() > now) {
				continue;
			}
			Entity entity = null;
			var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
			if (server != null) {
				for (ServerLevel level : server.getAllLevels()) {
					entity = level.getEntity(entry.getKey());
					if (entity != null) {
						break;
					}
				}
			}
			if (entity instanceof LivingEntity living) {
				AttributeInstance speed = living.getAttribute(Attributes.MOVEMENT_SPEED);
				if (speed != null) {
					speed.removeModifier(VAMPIRE_SLOW_SPEED);
				}
			}
			iterator.remove();
		}
	}

	// ==================== 剧毒 ====================

	private static void tickPoison(LivingEntity owner) {
		var id = EximusArchetype.POISON;
		var params = parameters(owner, id);
		double radius = params.get(RADIUS, number(id, RADIUS));
		int interval = ticks(id, "hit_interval_ticks");
		SkillVisuals.field(owner, id.id(), id.color(), "field", ThreatVisualEntity.PRIMARY, ThreatVisualEntity.ACTIVE,
				owner.position(), Vec3.ZERO, (float) radius, 0, -1, 0, 0, interval, 0, 0, -1);
		if (owner.tickCount % interval != 0 || !(owner.level() instanceof ServerLevel)) {
			return;
		}
		for (LivingEntity target : targets(owner, radius, true)) {
			hurt(owner, target, owner.damageSources().indirectMagic(owner, owner),
					skillDamage(owner, target, params.get(DAMAGE, number(id, DAMAGE))), id.id());
		}
	}

	// ==================== 电涌 ====================

	private static boolean canStormTrack(LivingEntity owner, LivingEntity target) {
		return target != null && target.isAlive() && !target.isRemoved() && target.level() == owner.level()
				&& isOffensiveTarget(owner, target) && owner.canAttack(target) && !owner.isAlliedTo(target);
	}

	private static void tickStorm(LivingEntity owner, long now) {
		var id = EximusArchetype.STORM;
		StormState state = STORM.computeIfAbsent(owner.getUUID(), uuid -> new StormState());
		// 接战始终由生物自己的 AI 决定；不改仇恨或跟随距离。
		LivingEntity combatTarget = currentTarget(owner);
		boolean hasTarget = canStormTrack(owner, combatTarget);
		// 统一模式下可追踪其他已判定敌对的目标，旧模式沿用原数据包名单。
		boolean extraTargets = SkillHostility.enabled()
				|| !(owner instanceof NeutralMob) && owner.getType().is(STORM_MULTI_TARGET);
		boolean paused = owner instanceof AbstractSkeleton skeleton
				&& skeleton.isUsingItem() && skeleton.getUseItem().is(Items.BOW);

		// 只做直线接近；拉弓期间暂停整套冲刺循环计时。
		if (!hasTarget) {
			state.sprint = 0;
			state.rest = 0;
		} else if (!paused) {
			if (state.sprint > 0) {
				state.sprint--;
				if (state.sprint == 0) {
					state.rest = ticks(id, "sprint_rest_ticks");
				}
			} else if (state.rest > 0) {
				state.rest--;
			} else if (state.castStart < 0L && ticks(id, "sprint_ticks") > 0) {
				state.sprint = ticks(id, "sprint_ticks");
				state.stuckTicks = 0;
				state.lastX = owner.getX();
				state.lastZ = owner.getZ();
				stormStartFx(owner);
			}
		}

		boolean sprinting = state.sprint > 0 && !paused;
		if (sprinting) {
			// 4× 速度下原版节点容差太小：连续 10 tick 卡住/几乎不位移就中止本次冲刺，
			// 让 AI 在 2 秒休息期重新寻路，避免原地绕圈。
			boolean stuck = owner instanceof Mob mob && mob.getNavigation().isStuck()
					|| (state.stuckTicks > 0 && horizontalDistanceSqr(owner, state) < 0.0025D);
			state.stuckTicks = stuck ? state.stuckTicks + 1 : 0;
			state.lastX = owner.getX();
			state.lastZ = owner.getZ();
			if (state.stuckTicks >= STORM_STUCK_LIMIT) {
				if (owner instanceof Mob mob) {
					mob.getNavigation().stop();
				}
				state.sprint = 0;
				state.rest = STORM_STUCK_REST;
				state.stuckTicks = 0;
				sprinting = false;
			}
		}
		applyStormSpeed(owner, sprinting);
		applyStormWaypoint(owner, state, sprinting);
		if (sprinting) {
			showStorm(owner, "sprint", ThreatVisualEntity.PRIMARY, ThreatVisualEntity.ACTIVE,
					owner.position(), 0.0F, 0.0F, 2, owner.getId());
		} else {
			SkillVisuals.finish(owner, EximusArchetype.STORM.id(), "sprint");
		}
		tickCreeperFuse(owner);

		// 前 3 秒追踪与预警同步：落点跟随目标，施法者不根定。
		if (state.castStart < 0L && !sprinting && hasTarget && now >= state.nextCast) {
			if (owner.level() instanceof ServerLevel level) {
				var params = parameters(owner, id);
				state.targetRange = number(id, "target_range");
				int lockSlots = ticks(id, "lock_slots");
				List<LockSlot> slots = new ArrayList<>();
				for (LivingEntity target : selectUniqueTargets(owner, state.targetRange, lockSlots,
						candidate -> (extraTargets || candidate == combatTarget) && canStormTrack(owner, candidate))) {
					slots.add(new LockSlot(target.getUUID(), groundPointAt(level, target)));
				}
				while (slots.size() < lockSlots) {
					slots.add(new LockSlot(null, groundPoint(level, owner, state.targetRange)));
				}
				state.lockSlots = slots;
				state.castStart = now;
				state.strikeRadius = params.get(RADIUS, number(id, RADIUS));
				state.damage = params.get(DAMAGE, number(id, DAMAGE));
				state.trackTicks = ticks(id, "track_ticks");
				state.firstWaveAt = state.trackTicks + ticks(id, "windup_ticks");
				state.waveCount = ticks(id, "wave_count");
				state.waveInterval = params.ticks(WAVE_INTERVAL, ticks(id, WAVE_INTERVAL));
				state.nextCast = now + params.ticks(COOLDOWN, ticks(id, COOLDOWN));
				state.stuckTicks = 0;
			}
		}
		if (state.castStart >= 0L) {
			long elapsed = now - state.castStart;
			if (elapsed < state.trackTicks) {
				if (owner.level() instanceof ServerLevel level) {
					updateStormTracking(owner, state, level, hasTarget ? combatTarget : null, extraTargets);
					for (int index = 0; index < state.lockSlots.size(); index++) {
						LockSlot slot = state.lockSlots.get(index);
						LivingEntity target = !slot.fixed && slot.targetId != null
								&& level.getEntity(slot.targetId) instanceof LivingEntity living ? living : null;
						showStorm(owner, "strike_" + index, ThreatVisualEntity.MARKER, ThreatVisualEntity.WARNING,
								slot.point, (float) state.strikeRadius, elapsed / (float) state.trackTicks, 2,
								target == null ? -1 : target.getId());
						if (elapsed % 4L == 0L) {
							stormTrackingSparks(level, slot.point, target, elapsed / 4L);
						}
					}
				}
				return;
			}
			if (state.points.isEmpty()) {
				state.points = state.lockSlots.stream().map(slot -> slot.point).toList();
			}
			int waveAt = state.firstWaveAt + state.waves * state.waveInterval;
			if (state.waves < state.waveCount && elapsed >= waveAt) {
				state.waves++;
				var points = state.points;
				int flash = state.waves == state.waveCount ? STORM_FINAL_FLASH_TICKS : STORM_FLASH_TICKS;
				for (int index = 0; index < points.size(); index++) {
					showStormPoint(owner, state, index, points.get(index), ThreatVisualEntity.IMPACT, 1.0F, flash);
				}
				strikeStormWave(owner, state, points);
			} else if (state.waves < state.waveCount) {
				int warningStart = state.waves == 0 ? state.trackTicks
						: waveAt - state.waveInterval + STORM_FLASH_TICKS;
				if (elapsed >= warningStart) {
					float progress = (elapsed - warningStart) / (float) (waveAt - warningStart);
					for (int index = 0; index < state.points.size(); index++) {
						showStormPoint(owner, state, index, state.points.get(index), ThreatVisualEntity.ACTIVE, progress, 2);
					}
				}
			} else if (elapsed >= waveAt - state.waveInterval + STORM_FINAL_FLASH_TICKS) {
				state.castStart = -1L;
				state.waves = 0;
				state.points = List.of();
				state.lockSlots = List.of();
			}
		}
	}

	private static void showStormPoint(LivingEntity owner, StormState state, int index, Vec3 point, byte phase,
			float progress, int lifetime) {
		showStorm(owner, "strike_" + index, ThreatVisualEntity.MARKER, phase,
				point, (float) state.strikeRadius, progress, lifetime, -1);
	}

	private static void showStorm(LivingEntity owner, String slot, byte role, byte phase,
			Vec3 origin, float radius, float progress, int lifetime, int targetId) {
		SkillVisuals.show(owner, ThreatVisualEntity.EXIMUS, EximusArchetype.STORM.id(),
				EximusArchetype.STORM.color(), slot, role, phase, origin, radius, progress, 1.0F,
				0, Vec3.ZERO, lifetime, targetId);
	}

	private static void stormTrackingSparks(ServerLevel level, Vec3 ground, LivingEntity target, long pulse) {
		Vec3 point = ground.add(0.0D, 0.35D, 0.0D);
		if (target != null) {
			// 左右交替从视线侧下方出火花，给第一人称留出中间视野。
			Vec3 view = target.getViewVector(0.0F);
			Vec3 side = new Vec3(-view.z, 0.0D, view.x).normalize();
			Vec3 front = new Vec3(view.x, 0.0D, view.z).normalize();
			double width = Math.max(0.41D, target.getBbWidth() * 0.62D);
			point = target.position().add(0.0D, target.getEyeHeight() - 0.32D, 0.0D)
					.add(side.scale((pulse % 2L == 0L ? -1.0D : 1.0D) * width)).add(front.scale(0.32D));
		}
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z,
				4, 0.19D, 0.19D, 0.19D, 0.08D);
	}

	private static void stormStartFx(LivingEntity owner) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.HOSTILE, 0.7F, 1.2F);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, owner.getX(), owner.getY() + 0.4D, owner.getZ(),
				10, 0.5D, 0.3D, 0.5D, 0.02D);
		level.sendParticles(ParticleTypes.CLOUD, owner.getX(), owner.getY() + 0.2D, owner.getZ(),
				6, 0.5D, 0.2D, 0.5D, 0.02D);
	}

	/** 仇恨消失或目标失效时，保留已经预警的位置，不再跟人或换人。 */
	private static void updateStormTracking(LivingEntity owner, StormState state, ServerLevel level,
			LivingEntity combatTarget, boolean extraTargets) {
		for (LockSlot slot : state.lockSlots) {
			if (slot.targetId == null || slot.fixed) {
				continue;
			}
			Entity entity = level.getEntity(slot.targetId);
			if (combatTarget != null && entity instanceof LivingEntity target
					&& (extraTargets || target == combatTarget) && canStormTrack(owner, target)
					&& target.distanceTo(owner) <= state.targetRange) {
				slot.point = groundPointAt(level, target);
			} else {
				slot.fixed = true;
			}
		}
	}

	/** 苦力怕引线保持原版 30 tick；引线开始时补一圈电弧与原版嘶声。 */
	private static void tickCreeperFuse(LivingEntity owner) {
		if (!(owner instanceof Creeper creeper)) {
			return;
		}
		boolean fusing = creeper.getSwellDir() > 0;
		if (fusing && CREEPER_FUSING.add(owner.getUUID())) {
			ringParticles(owner, 1.4D, ParticleTypes.ELECTRIC_SPARK);
			if (owner.level() instanceof ServerLevel level) {
				level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
						SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.8F, 1.0F);
			}
		} else if (!fusing) {
			CREEPER_FUSING.remove(owner.getUUID());
		}
	}

	private static void strikeStormWave(LivingEntity owner, StormState state, List<Vec3> points) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		// 同一波可覆盖多个落点，但圈重叠时每个活体只承受一次。
		Set<LivingEntity> hit = new java.util.LinkedHashSet<>();
		for (Vec3 point : points) {
			var bolt = EntityType.LIGHTNING_BOLT.create(level);
			if (bolt != null) {
				bolt.moveTo(point.x, point.y, point.z);
				bolt.setVisualOnly(true);
				level.addFreshEntity(bolt);
			}
			hit.addAll(SkillHostility.enabled() ? targetsAt(owner, point, state.strikeRadius)
					: allTargetsAtExcept(owner, point, state.strikeRadius));
		}
		for (LivingEntity target : hit) {
			if (!owner.isAlive() || !ScalingState.enabled() || STORM.get(owner.getUUID()) != state) {
				break;
			}
			hurt(owner, target, owner.damageSources().indirectMagic(owner, owner),
					skillDamage(owner, target, state.damage), EximusArchetype.STORM.id());
		}
	}

	/** 电涌落雷：除施法者外的所有活体，友军/敌人/中立一视同仁。 */
	private static List<LivingEntity> allTargetsAtExcept(LivingEntity owner, Vec3 point, double radius) {
		List<LivingEntity> out = new ArrayList<>();
		if (!(owner.level() instanceof ServerLevel level)) {
			return out;
		}
		AABB box = new AABB(point, point).inflate(radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
			if (target == owner || target.isDeadOrDying()) {
				continue;
			}
			if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
				continue;
			}
			if (target.distanceToSqr(point) <= radius * radius) {
				out.add(target);
			}
		}
		return out;
	}

	private static List<LivingEntity> targetsAt(LivingEntity owner, Vec3 point, double radius) {
		List<LivingEntity> out = new ArrayList<>();
		if (!(owner.level() instanceof ServerLevel level)) {
			return out;
		}
		AABB box = new AABB(point, point).inflate(radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
			if (target.distanceToSqr(point) <= radius * radius && isOffensiveTarget(owner, target)) {
				out.add(target);
			}
		}
		return out;
	}

	private static void applyStormSpeed(LivingEntity owner, boolean sprinting) {
		AttributeInstance speed = owner.getAttribute(Attributes.MOVEMENT_SPEED);
		// 1.20.1 原版没有 STEP_HEIGHT 属性，Forge 用 STEP_HEIGHT_ADDITION 叠在 0.6 基础值上。
		AttributeInstance step = owner.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
		if (speed != null) {
			AttributeModifier current = speed.getModifier(STORM_SPEED);
			double boost = sprinting ? number(EximusArchetype.STORM, "sprint_speed_multiplier") - 1.0D : 0.0D;
			if (current != null && current.getAmount() != boost) {
				speed.removeModifier(STORM_SPEED);
				current = null;
			}
			if (boost > 0.0D && current == null) {
				speed.addTransientModifier(new AttributeModifier(STORM_SPEED, "summy_threat:storm_sprint",
						boost, AttributeModifier.Operation.MULTIPLY_TOTAL));
			}
		}
		if (step != null) {
			boolean present = step.getModifier(STORM_STEP) != null;
			if (sprinting && !present) {
				// 0.6 + 0.5 = 1.1，给 1 格方块留出余量；退出冲刺立即恢复原版。
				step.addTransientModifier(new AttributeModifier(STORM_STEP, "summy_threat:storm_step",
						0.5D, AttributeModifier.Operation.ADDITION));
			} else if (!sprinting && present) {
				step.removeModifier(STORM_STEP);
			}
		}
	}

	// ==================== 震荡 ====================

	private static void tickShock(LivingEntity owner, long now) {
		var id = EximusArchetype.SHOCK;
		ShockState state = SHOCK.get(owner.getUUID());
		if (state == null) {
			if (now >= SHOCK_READY.getOrDefault(owner.getUUID(), 0L)) {
				// 起手锁定世界位置。预警、竖向爆发和命中都沿同一条路径。
				var params = parameters(owner, id);
				double range = params.get(RANGE, number(id, RANGE));
				if (!currentTargetInRange(owner, range)) return;
				state = new ShockState(now, owner.position(), aimDirection(owner),
						params.get(DAMAGE, number(id, DAMAGE)), range, params.get(RADIUS, number(id, RADIUS)),
						ticks(id, "windup_ticks"), ticks(id, "column_count"), ticks(id, "column_interval_ticks"),
						ticks(id, "column_windup_ticks"), ticks(id, "column_active_ticks"),
						number(id, "push_strength"), number(id, "lift_strength"));
				SHOCK.put(owner.getUUID(), state);
				SHOCK_READY.put(owner.getUUID(), now + params.ticks(COOLDOWN, ticks(id, COOLDOWN)));
				showShockPath(owner, state, 0.0F);
				if (owner.level() instanceof ServerLevel level) {
					level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
							SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.6F, 1.3F);
				}
			}
			return;
		}
		root(owner, true);
		long elapsed = now - state.start;
		if (elapsed < state.windup) {
			showShockPath(owner, state, elapsed / (float) state.windup);
			return;
		}
		if (elapsed == state.windup) {
			SkillVisuals.finish(owner, EximusArchetype.SHOCK.id(), "path");
		}
		for (int i = 0; i < state.columns; i++) {
			long columnStart = state.windup + (long) i * state.columnInterval;
			long blastAt = columnStart + state.columnWindup;
			if (elapsed > blastAt + state.columnActive) {
				continue;
			}
			Vec3 point = state.origin.add(state.direction.scale(state.range / state.columns * (i + 1)));
			if (elapsed < blastAt) {
				showShockColumn(owner, i, point, state, ThreatVisualEntity.WARNING,
						Math.max(0L, elapsed - columnStart) / (float) state.columnWindup);
				continue;
			}
			if (owner.level() instanceof ServerLevel level && state.burst.add(i)) {
				shockBurst(level, point);
			}
			byte phase = elapsed < blastAt + 2L ? ThreatVisualEntity.IMPACT : ThreatVisualEntity.ACTIVE;
			showShockColumn(owner, i, point, state, phase, (elapsed - blastAt) / (float) state.columnActive);
			for (LivingEntity target : targetsAt(owner, point, state.radius)) {
				if (!state.hit.add(target.getUUID() + "#" + i)) {
					continue;
				}
				hurt(owner, target, owner.damageSources().mobAttack(owner),
						skillDamage(owner, target, state.damage), EximusArchetype.SHOCK.id());
				if (!isOffensiveTarget(owner, target)) continue;
				Vec3 away = target.position().subtract(state.origin);
				if ((state.push > 0.0D || state.lift > 0.0D) && away.lengthSqr() > 1.0E-4D) {
					Vec3 dir = away.normalize();
					double push = state.push, lift = state.lift;
					ThreatMovementContext.run(target,
							"eximus_shock:" + owner.getUUID() + ":" + state.start + ":" + i,
							now + 20L,
							() -> pushTarget(target, dir.x * push, lift, dir.z * push));
				}
			}
		}
		if (elapsed > state.windup + (long) state.columns * state.columnInterval + state.columnWindup + state.columnActive) {
			SHOCK.remove(owner.getUUID());
			root(owner, false);
		}
	}

	private static void showShockPath(LivingEntity owner, ShockState state, float progress) {
		SkillVisuals.show(owner, ThreatVisualEntity.EXIMUS, EximusArchetype.SHOCK.id(), EximusArchetype.SHOCK.color(),
				"path", ThreatVisualEntity.PRIMARY, ThreatVisualEntity.WARNING, state.origin, (float) state.radius,
				progress, 1.0F, state.columns, state.direction.scale(state.range), 2);
	}

	private static void showShockColumn(LivingEntity owner, int index, Vec3 point, ShockState state, byte phase, float progress) {
		SkillVisuals.show(owner, ThreatVisualEntity.EXIMUS, EximusArchetype.SHOCK.id(), EximusArchetype.SHOCK.color(),
				"column_" + index, ThreatVisualEntity.MARKER, phase, point, (float) state.radius,
				progress, 1.0F, state.columnActive, new Vec3(0.0D, 2.6D, 0.0D), 2);
	}

	/** 柱体由代理绘制，现有音效和首次爆发碎屑继续播放。 */
	private static void shockBurst(ServerLevel level, Vec3 point) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
				point.x, point.y + 0.1D, point.z, 6, 0.6D, 0.1D, 0.6D, 0.01D);
		level.sendParticles(ParticleTypes.CRIT, point.x, point.y + 0.35D, point.z,
				12, 0.8D, 0.2D, 0.8D, 0.02D);
		level.sendParticles(ParticleTypes.CLOUD, point.x, point.y + 0.15D, point.z,
				6, 0.7D, 0.1D, 0.7D, 0.02D);
		level.playSound(null, point.x, point.y, point.z,
				SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.35F, 1.5F);
	}

	// ==================== 吸血 / 磁力 ====================

	private static void tickClouds(LivingEntity owner, EximusArchetype archetype, long now) {
		List<Cloud> clouds = CLOUDS.computeIfAbsent(owner.getUUID(), id -> new ArrayList<>());
		clouds.removeIf(cloud -> {
			if (now <= cloud.end) {
				return false;
			}
			SkillVisuals.finish(owner, archetype.id(), cloud.slot);
			for (int id : cloud.pulled) SkillVisuals.clear(owner, archetype.id(), cloud.linkSlot + id);
			return true;
		});
		int count = ticks(archetype, "cloud_count");
		if (currentTarget(owner) != null && clouds.size() < count
				&& now >= NEXT_CLOUD.getOrDefault(owner.getUUID(), 0L)) {
			var params = parameters(owner, archetype);
			NEXT_CLOUD.put(owner.getUUID(), now + params.ticks(COOLDOWN, ticks(archetype, COOLDOWN)));
			if (owner.level() instanceof ServerLevel level) {
				double targetRange = number(archetype, "target_range");
				int available = count - clouds.size();
				List<Vec3> positions = new ArrayList<>();
				// 每个目标最多匹配一团；空缺槽位随机补齐。
				for (LivingEntity target : selectUniqueTargets(owner, targetRange, available)) {
					positions.add(groundPointAt(level, target));
				}
				while (positions.size() < available) {
					positions.add(groundPoint(level, owner, targetRange));
				}
				boolean vampire = archetype == EximusArchetype.VAMPIRE;
				int windup = ticks(archetype, "windup_ticks");
				int duration = ticks(archetype, DURATION);
				double radius = params.get(RADIUS, number(archetype, RADIUS));
				double damage = params.get(DAMAGE, number(archetype, DAMAGE));
				double heal = vampire ? params.get(HEAL_PERCENT, number(archetype, HEAL_PERCENT)) / 100.0D : 0.0D;
				double slow = vampire ? number(archetype, "movement_slow_ratio") : 0.0D;
				int slowDuration = vampire ? ticks(archetype, "slow_duration_ticks") : 0;
				double pull = vampire ? 0.0D : number(archetype, "pull_strength");
				int interval = ticks(archetype, "hit_interval_ticks");
				for (int index = 0; index < positions.size(); index++) {
					Vec3 pos = positions.get(index);
					// 每团的中心和阶段固定，进行中的云不随重载跳变。
					clouds.add(new Cloud(pos.x, pos.y, pos.z, now + windup, windup, duration,
							"cloud_" + now + "_" + index, index, radius, damage, heal, slow, slowDuration, pull, interval));
				}
			}
		}
		boolean warning = false;
		for (Cloud cloud : clouds) {
			Vec3 center = new Vec3(cloud.x, cloud.y, cloud.z);
			if (now < cloud.armUntil) {
				warning = true;
				float progress = Mth.clamp(1.0F - (cloud.armUntil - now) / (float) cloud.windup, 0.0F, 1.0F);
				cloud.show(owner, archetype, center, ThreatVisualEntity.WARNING, progress);
				continue;
			}
			boolean pulse = now >= cloud.nextTick || cloud.nextTick - now >= Math.max(1, cloud.interval - 3);
			float progress = Mth.clamp((now - cloud.armUntil) / (float) cloud.duration, 0.0F, 1.0F);
			cloud.show(owner, archetype, center, pulse ? ThreatVisualEntity.IMPACT : ThreatVisualEntity.ACTIVE, progress);
			Set<Integer> pulledIds = cloud.pull > 0 ? new HashSet<>() : null;
			for (LivingEntity target : targetsAt(owner, center, cloud.radius)) {
				if (cloud.pull > 0.0D && !isBossLike(target)) {
					boolean pulled = pull(owner, target, cloud, now);
					if (pulled) {
						pulledIds.add(target.getId());
						SkillVisuals.field(owner, archetype.id(), archetype.color(), cloud.linkSlot + target.getId(),
								ThreatVisualEntity.BEAM, ThreatVisualEntity.ACTIVE, chest(target), center.add(0,.028,0).subtract(chest(target)),
								0.16F, 1F, -1, 0, 0, 0, cloud.index, 0, target.getId());
					}
				}
				if (now < cloud.nextTick || now < CLOUD_NEXT_HIT.getOrDefault(target.getUUID(), Long.MIN_VALUE)) {
					continue;
				}
				CLOUD_NEXT_HIT.put(target.getUUID(), now + cloud.interval);
				boolean landed = hurt(owner, target,
						owner.damageSources().indirectMagic(owner, owner),
						skillDamage(owner, target, cloud.damage),
						archetype.id());
				if (archetype == EximusArchetype.VAMPIRE && landed) {
					// 不同目标分别回血；同一目标已由 共享的下一命中刻限制重叠云团。
					float beforeHeal = owner.getHealth();
					if (cloud.heal > 0.0D) owner.heal((float) (owner.getMaxHealth() * cloud.heal));
					// 每个成功目标保留独立七刻回流。末击不随场消失，实回才点亮施法者。
					SkillVisuals.field(owner, archetype.id(), archetype.color(), cloud.linkSlot + target.getId() + ":" + now,
							ThreatVisualEntity.BEAM, ThreatVisualEntity.IMPACT, chest(target), chest(owner).subtract(chest(target)),
							0.16F, 1F, now, 0, 7, 0, cloud.index, 0, target.getId());
					if (owner.getHealth() > beforeHeal) {
						SkillVisuals.field(owner, archetype.id(), archetype.color(), "renewal:" + now, ThreatVisualEntity.MARKER,
								ThreatVisualEntity.IMPACT, chest(owner), Vec3.ZERO, 1.4F, 1F, now, 0, 7, 0, 0, 0, -1);
					}
					if (cloud.slow > 0.0D) applyVampireSlow(target, now + cloud.slowDuration, cloud.slow);
				}
			}
			if (pulledIds != null) {
				for (int id : cloud.pulled) {
					if (!pulledIds.contains(id)) SkillVisuals.clear(owner, archetype.id(), cloud.linkSlot + id);
				}
				cloud.pulled = pulledIds;
			}
			if (now >= cloud.nextTick) {
				cloud.nextTick += cloud.interval;
			}
		}
		root(owner, warning);
	}

	private static Vec3 groundPoint(ServerLevel level, LivingEntity owner, double radius) {
		double angle = level.random.nextDouble() * Math.PI * 2.0D;
		double inner = Math.min(2.0D, radius);
		double distance = inner + level.random.nextDouble() * (radius - inner);
		double x = owner.getX() + Math.cos(angle) * distance;
		double z = owner.getZ() + Math.sin(angle) * distance;
		BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				BlockPos.containing(x, owner.getY(), z));
		return new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
	}

	/** 目标脚下的地面点（高度图，不落在树叶/积雪上）。 */
	private static Vec3 groundPointAt(ServerLevel level, LivingEntity target) {
		BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				BlockPos.containing(target.getX(), target.getY(), target.getZ()));
		return new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
	}

	private static boolean pull(LivingEntity owner, LivingEntity target, Cloud cloud, long now) {
		Vec3 away = new Vec3(cloud.x - target.getX(), 0.0D, cloud.z - target.getZ());
		if (away.lengthSqr() < 1.0E-4D) {
			return false;
		}
		Vec3 dir = away.normalize();
		// 拉拽按击退抗性削减；击退抗性 1.0 时完全免疫。
		double resistance = Math.max(0.0D, Math.min(1.0D,
				target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
		double strength = cloud.pull * (1.0D - resistance);
		boolean applied = ThreatMovementContext.call(target,
				"eximus_magnet:" + owner.getUUID() + ":" + cloud.x + ":" + cloud.y
						+ ":" + cloud.z + ":" + cloud.armUntil,
				Math.max(now + 1L, cloud.end),
				() -> pushTarget(target, dir.x * strength, 0.0D, dir.z * strength));
		return applied && strength > 0.0D;
	}

	private static boolean pushTarget(LivingEntity target, double x, double y, double z) {
		if (SkillHostility.excludedPlayer(target)
				|| target instanceof ServerPlayer player && ArmorAffixEffects.blocksForcedMovement(player)) {
			return false;
		}
		target.push(x, y, z);
		target.hurtMarked = true;
		return true;
	}

	private static boolean isBossLike(LivingEntity entity) {
		MonsterScaler.Kind kind = MonsterScaler.kindOf(entity);
		return kind == MonsterScaler.Kind.BOSS || kind == MonsterScaler.Kind.LEADER;
	}

	// ==================== 伤害修正 ====================

	@SubscribeEvent(priority = EventPriority.NORMAL)
	public static void onFrostDamage(LivingDamageEvent event) {
		if (!ScalingState.enabled()) {
			return;
		}
		LivingEntity victim = event.getEntity();
		FrostShield shield = frostShieldOf(victim);
		if (shield == null || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return;
		}
		// 非物理伤害穿盾，但仍受盾在场时的减伤影响。
		event.setAmount(event.getAmount() * (float) (1.0D - number(EximusArchetype.FROST, "shield_reduction")));
		boolean nonPhysical = event.getSource().is(DamageTypeTags.BYPASSES_ARMOR)
				|| event.getSource().is(DamageTypeTags.IS_FIRE)
				|| event.getSource().is(DamageTypeTags.IS_EXPLOSION)
				|| event.getSource().is(DamageTypeTags.IS_LIGHTNING);
		if (nonPhysical) {
			return;
		}
		double absorbed = Math.min(shield.amount, event.getAmount());
		event.setAmount((float) (event.getAmount() - absorbed));
		shield.amount -= absorbed;
		victim.getPersistentData().putDouble(TAG_FROST_SHIELD, shield.amount);
		if (shield.amount <= 0.0D) {
			breakFrostShield(victim);
		} else {
			updateFrostShieldVisual(victim);
		}
	}

	@SubscribeEvent(priority = EventPriority.MONITOR)
	public static void onSupportTargetChange(LivingChangeTargetEvent event) {
		LivingEntity owner = event.getEntity();
		LivingEntity target = event.getNewTarget();
		if (!event.isCanceled() && SkillHostility.enabled() && owner.level() instanceof ServerLevel
				&& SkillHostility.eligible(owner, target) && !owner.isAlliedTo(target)) {
			FROST_PENDING.remove(new FrostGrant(owner.getUUID(), target.getUUID()));
			if (archetype(owner) == EximusArchetype.GUARDIAN) {
				SkillVisuals.finish(owner, EximusArchetype.GUARDIAN.id(), "transfer_" + target.getUUID());
			}
		}
	}

	private static void tickGuardianVisual(LivingEntity owner) {
		show(owner, EximusArchetype.GUARDIAN, "field", ThreatVisualEntity.PRIMARY, ThreatVisualEntity.ACTIVE,
				owner.position(), number(EximusArchetype.GUARDIAN, RADIUS), 0.0F, 1.0F, Vec3.ZERO, 2);
	}

	// LOW：在坚韧/冰盾（NORMAL）之后、卓越护盾（LOWEST）之前结算守护转移。
	@SubscribeEvent(priority = EventPriority.LOW)
	public static void onGuardianDamage(LivingDamageEvent event) {
		if (!ScalingState.enabled()) {
			return;
		}
		LivingEntity victim = event.getEntity();
		if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return;
		}
		if (archetype(victim) == EximusArchetype.GUARDIAN) {
			// 守护者自身直接承伤与转移伤害按同一比例减免。
			event.setAmount(event.getAmount() * (float) (1.0D - number(EximusArchetype.GUARDIAN, "damage_reduction")));
			return;
		}
		if (!(victim instanceof Enemy) || !SkillHostility.enabled() && isBetrayalTarget(victim)) {
			return;
		}
		double transfer = number(EximusArchetype.GUARDIAN, "transfer_ratio");
		if (transfer <= 0.0D) return;
		LivingEntity guardian = nearestGuardian(victim);
		if (guardian == null) {
			return;
		}
		float original = event.getAmount();
		event.setAmount(original * (float) (1.0D - transfer));
		guardian.invulnerableTime = 0;
		guardian.hurt(guardian.damageSources().generic(), original * (float) transfer);
		if (original > 0.0F) {
			// 同一目标再次分伤时刷新自己的连线，同刻分伤的几个目标互不覆盖。
			showLink(guardian, EximusArchetype.GUARDIAN, "transfer_" + victim.getUUID(), chest(victim), chest(guardian), 7);
		}
	}

	private static LivingEntity nearestGuardian(LivingEntity victim) {
		if (!(victim.level() instanceof ServerLevel level)) {
			return null;
		}
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		double radius = number(EximusArchetype.GUARDIAN, RADIUS);
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
				victim.getBoundingBox().inflate(radius))) {
			if (!(candidate instanceof Mob) || !candidate.isAlive() || candidate == victim
					|| !SkillHostility.enabled() && isBetrayalTarget(candidate)
					|| !isSupportTarget(candidate, victim) || archetype(candidate) != EximusArchetype.GUARDIAN) {
				continue;
			}
			double distance = candidate.distanceToSqr(victim);
			if (distance <= radius * radius && distance < bestDistance) {
				best = candidate;
				bestDistance = distance;
			}
		}
		return best;
	}

	// ==================== 粒子与清理 ====================

	private static void ambient(LivingEntity entity, EximusArchetype archetype) {
		if (!(entity.level() instanceof ServerLevel level)) {
			return;
		}
		Vector3f color = color(archetype);
		double x = entity.getX();
		double y = entity.getY() + 0.25D;
		double z = entity.getZ();
		level.sendParticles(new DustParticleOptions(color, 0.9F), x, y, z, 2, 0.3D, 0.1D, 0.3D, 0.01D);
		if (archetype == EximusArchetype.FLAME) {
			level.sendParticles(ParticleTypes.FLAME, x, y, z, 1, 0.2D, 0.1D, 0.2D, 0.01D);
		} else if (archetype == EximusArchetype.FROST) {
			level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 1, 0.2D, 0.1D, 0.2D, 0.01D);
		} else if (archetype == EximusArchetype.POISON) {
			level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, x, y, z, 1, 0.2D, 0.1D, 0.2D, 0.01D);
		} else if (archetype == EximusArchetype.STORM) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 1, 0.2D, 0.1D, 0.2D, 0.01D);
		} else if (archetype == EximusArchetype.SHOCK) {
			level.sendParticles(ParticleTypes.CRIT, x, y, z, 1, 0.2D, 0.1D, 0.2D, 0.01D);
		} else if (archetype == EximusArchetype.GUARDIAN) {
			level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 1, 0.2D, 0.1D, 0.2D, 0.01D);
		}
	}

	private static Vector3f color(EximusArchetype archetype) {
		int rgb = archetype.color();
		return new Vector3f(((rgb >> 16) & 0xFF) / 255.0F,
				((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
	}

	@SubscribeEvent
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		UUID id = entity.getUUID();
		resetStorm(entity);
		FLAME.remove(id);
		FLAME_READY.remove(id);
		FROST_STATE.remove(id);
		FROST_PENDING.keySet().removeIf(grant -> grant.owner().equals(id) || grant.target().equals(id));
		SHOCK.remove(id);
		SHOCK_READY.remove(id);
		CLOUDS.remove(id);
		NEXT_CLOUD.remove(id);
		CLOUD_NEXT_HIT.remove(id);
		CREEPER_FUSING.remove(id);
		ROOTED.remove(id);
		FROST_SHIELDS.remove(id);
		FROST_GRANTED.remove(id);
		entity.getPersistentData().remove(TAG_FROST_SHIELD);
		entity.getPersistentData().remove(TAG_FROST_SHIELD_MAX);
		entity.getPersistentData().remove(TAG_FROST_GRANTED);
		removeFrostSlow(entity);
		removeVampireSlow(entity);
	}

	private static void removeFrostSlow(LivingEntity entity) {
		FROST_SLOW.remove(entity.getUUID());
		AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
		AttributeInstance attack = entity.getAttribute(Attributes.ATTACK_SPEED);
		if (speed != null) {
			speed.removeModifier(FROST_SLOW_SPEED);
		}
		if (attack != null) {
			attack.removeModifier(FROST_SLOW_ATTACK);
		}
	}

	private static void removeVampireSlow(LivingEntity entity) {
		VAMPIRE_SLOW.remove(entity.getUUID());
		AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(VAMPIRE_SLOW_SPEED);
		}
	}

	public static void pauseRuntime(net.minecraft.server.MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			for (var entity : level.getAllEntities()) {
				if (entity instanceof LivingEntity living) {
					if (STORM.containsKey(living.getUUID())) {
						resetStorm(living);
					}
					if (ROOTED.contains(living.getUUID())) {
						root(living, false);
					}
					if (FROST_SLOW.containsKey(living.getUUID())) {
						removeFrostSlow(living);
					}
					if (VAMPIRE_SLOW.containsKey(living.getUUID())) {
						removeVampireSlow(living);
					}
				}
			}
		}
		FLAME.clear();
		FROST_STATE.clear();
		FROST_PENDING.clear();
		SHOCK.clear();
		CLOUDS.clear();
		CLOUD_NEXT_HIT.clear();
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		FLAME.clear();
		FLAME_READY.clear();
		FROST_STATE.clear();
		FROST_PENDING.clear();
		FROST_SHIELDS.clear();
		FROST_GRANTED.clear();
		FROST_SLOW.clear();
		VAMPIRE_SLOW.clear();
		STORM.clear();
		SHOCK.clear();
		SHOCK_READY.clear();
		CLOUDS.clear();
		NEXT_CLOUD.clear();
		CLOUD_NEXT_HIT.clear();
		CREEPER_FUSING.clear();
		ROOTED.clear();
	}

	private record FlameCast(long start, double radius, double damage, int windup, int expansion, double halfWidth,
			int burnSeconds, double push, double lift, Set<UUID> hit) {
	}

	private static final class FrostShield {
		private double amount;

		private FrostShield(double amount) {
			this.amount = amount;
		}
	}

	private record FrostState(long start, int windup) {
	}

	private static final class StormState {
		private int sprint;
		private int rest;
		private int stuckTicks;
		private double lastX;
		private double lastZ;
		private float previousWaypoint = -1.0F;
		private List<LockSlot> lockSlots = List.of();
		private long nextCast;
		private long castStart = -1L;
		private int waves;
		private int trackTicks;
		private int firstWaveAt;
		private int waveCount;
		private int waveInterval;
		private double targetRange;
		private double strikeRadius;
		private double damage;
		private List<Vec3> points = List.of();
	}

	private static final class LockSlot {
		private final UUID targetId;
		private Vec3 point;
		private boolean fixed;

		private LockSlot(UUID targetId, Vec3 point) {
			this.targetId = targetId;
			this.point = point;
			this.fixed = targetId == null;
		}
	}

	private record ShockState(long start, Vec3 origin, Vec3 direction, double damage, double range, double radius,
			int windup, int columns, int columnInterval, int columnWindup, int columnActive,
			double push, double lift, Set<String> hit, Set<Integer> burst) {
		private ShockState(long start, Vec3 origin, Vec3 direction, double damage, double range, double radius,
				int windup, int columns, int columnInterval, int columnWindup, int columnActive, double push, double lift) {
			this(start, origin, direction, damage, range, radius, windup, columns, columnInterval,
					columnWindup, columnActive, push, lift, new HashSet<>(), new HashSet<>());
		}
	}

	private static final class Cloud {
		private final double x;
		private final double y;
		private final double z;
		private final long armUntil;
		private final long end;
		private final int windup;
		private final int duration;
		private final String slot;
		private final String linkSlot;
		private final int index;
		private Set<Integer> pulled = Set.of();

		private void show(LivingEntity owner, EximusArchetype type, Vec3 center, byte phase, float progress) {
			SkillVisuals.field(owner, type.id(), type.color(), slot, ThreatVisualEntity.PRIMARY, phase, center,
					Vec3.ZERO, (float) radius, progress, armUntil - windup, windup, duration, interval, index, 0, -1);
		}
		private final double radius;
		private final double damage;
		private final double heal;
		private final double slow;
		private final int slowDuration;
		private final double pull;
		private final int interval;
		private long nextTick;

		private Cloud(double x, double y, double z, long armUntil, int windup, int duration,
				String slot, int index, double radius, double damage, double heal, double slow, int slowDuration, double pull, int interval) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.armUntil = armUntil;
			this.end = armUntil + duration;
			this.nextTick = armUntil;
			this.windup = windup;
			this.duration = duration;
			this.slot = slot;
			this.linkSlot = slot + "_link:";
			this.index = index;
			this.radius = radius;
			this.damage = damage;
			this.heal = heal;
			this.slow = slow;
			this.slowDuration = slowDuration;
			this.pull = pull;
			this.interval = interval;
		}
	}
}
