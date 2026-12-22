package com.summy.threat.boss;

import com.summy.threat.Config;
import com.summy.threat.scaling.ScriptedSkillParameters;
import com.summy.threat.SummyThreat;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.leader.LeaderTargeting;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.legendary.LegendaryActionCombat;
import com.summy.threat.legendary.LegendaryBossProfileResolver;
import com.summy.threat.legendary.LegendaryDamageSettlement;
import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.RayVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ScriptedSkillRules;
import com.summy.threat.scaling.ScriptedSkillSelection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static com.summy.threat.scaling.ScriptedSkillParameters.COOLDOWN;
import static com.summy.threat.scaling.ScriptedSkillParameters.DAMAGE;
import static com.summy.threat.scaling.ScriptedSkillParameters.DURATION;
import static com.summy.threat.scaling.ScriptedSkillParameters.WINDUP;

/** Boss 常规能力与传奇抗性。绝对冷却存档，进行中的施法随实体离开清理。 */
public final class BossCombat {
	static final String ABILITIES = "summy_threat:boss_abilities";
	static final String STATE = "summy_threat:boss_ability_state";
	static final String RESISTANCE = "summy_threat:legendary_resistance_upgrade";
	private static final String MANUAL_ABILITIES = "summy_threat:explicit_boss_abilities";
	private static final String MANUAL_RESISTANCE = "summy_threat:explicit_resistance_upgrade";
	private static final String BASE = "legendary_resistance";
	private static final String FRACTURE = "fracture_guard";
	private static final String BASTION = "distant_bastion";
	private static final String AEGIS = "projectile_aegis";
	private static final String TEMPO = "tempo_guard";
	private static final List<String> EXISTING_RESISTANCES = List.of(BASE, FRACTURE, BASTION, AEGIS, TEMPO);
	private static final String TEMPO_STATE = "summy_threat:boss_tempo";
	private static final UUID TEMPO_SPEED = UUID.fromString("6f5c1a2e-b055-4a0b-9d1e-000000000002");
	private static final String AEGIS_STATE = "summy_threat:boss_aegis";
	private static final String BASTION_DISABLED = "summy_threat:boss_bastion_disabled_until";
	private static final String PRESSURE_ACTIVE = "pressure_active";
	private static final String CHAIN_AIM = "aim";
	private static final UUID PRESSURE_SPEED = UUID.fromString("6f5c1a2e-b055-4a0b-9d1e-000000000001");
	private static final double SEEK_RANGE = 24.0D;
	public static boolean casting(LivingEntity owner) { return CASTS.containsKey(owner); }

    private static final Map<LivingEntity, Cast> CASTS = new HashMap<>();
	private static final Map<LivingEntity, Tether> TETHERS = new HashMap<>();
	private static final Map<LivingEntity, Chain> CHAINS = new HashMap<>();
	private static final Map<LivingEntity, Carapace> CARAPACES = new HashMap<>();
	private static final Map<LivingEntity, Long> ROARS = new HashMap<>();
	private static final Map<LivingEntity, ExclusiveGuard> EXCLUSIVE_GUARDS = new HashMap<>();

	private record ExclusiveGuard(BossAbilityId ability, long end, double reach) {
	}
	private record Carapace(long end, int duration) { }

	private record Cast(BossAbilityId ability, Vec3 origin, Vec3 direction, long start, long impact,
			double damage, int duration, LivingEntity target, List<Vec3> points, double reach, double seekRange,
			ChainRules chainRules) {
	}

	private record Chain(LivingEntity previous, Vec3 previousPoint, Set<UUID> used, int step, long next,
			double damage, ChainRules rules) {
	}

	private record ChainRules(double jumpRange, int maxTargets, int interval, double decay) { }

	private record Tether(Map<LivingEntity, String> targets, long start, long end, double reach, double pull) {
	}

	private BossCombat() {
	}

	public static boolean hasBossState(LivingEntity entity) {
		return entity.getPersistentData().contains(ABILITIES) || entity.getPersistentData().contains(RESISTANCE);
	}

	/** 只读当前有效选择，供面向玩家的信息展示使用。 */
	public static List<String> selectedAbilityIds(LivingEntity owner) {
		if (!Config.SPEC.isLoaded() || !boss(owner) || !abilitiesEnabled()) {
			return List.of();
		}
		var selected = BossAbilityId.decode(owner.getPersistentData().getString(ABILITIES));
		return selected != null && !selected.isEmpty() && supportsAbilities(owner, selected)
				? selected.stream().map(ability -> ability.id).toList() : List.of();
	}

	/** 返回当前的额外抗性；空串表示没有升级，基础层另行检查。 */
	public static String selectedResistanceUpgradeId(LivingEntity owner) {
		if (!Config.SPEC.isLoaded() || !boss(owner) || !upgradesEnabled(owner)) {
			return "";
		}
		String id = owner.getPersistentData().getString(RESISTANCE);
		return !BASE.equals(id) && supportsResistance(owner, id) ? id : "";
	}

	static boolean boss(LivingEntity entity) {
		return entity.level() instanceof ServerLevel && entity.isAlive()
				&& !(entity instanceof EnderDragon dragon && dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING)
				&& entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				&& MonsterScaler.kindOf(entity) == MonsterScaler.Kind.BOSS;
	}

	public static void refresh(LivingEntity entity) {
		if (!(entity.level() instanceof ServerLevel) || !Config.SPEC.isLoaded()) {
			return;
		}
		if (!boss(entity)) {
			if (hasBossState(entity)) {
				clear(entity);
			}
			return;
		}
		if (abilitiesEnabled()) {
			refreshScriptedAbilities(entity);
			refreshPressure(entity, ensureAbilities(entity));
		} else {
			cancelCast(entity);
			setPressureSpeed(entity, 0);
		}
		if (ScalingState.enabled() && upgradesEnabled(entity)) {
			refreshScriptedResistance(entity);
			ensureResistance(entity);
		}
	}

	@SubscribeEvent
	public static void onTick(LivingEvent.LivingTickEvent event) {
		LivingEntity owner = event.getEntity();
		if (!(owner.level() instanceof ServerLevel level) || !Config.SPEC.isLoaded()) {
			return;
		}
		if (!boss(owner)) {
			if (hasBossState(owner)) {
				clear(owner);
			}
			return;
		}
		if (ScalingState.enabled() && upgradesEnabled(owner)) {
			ensureResistance(owner);
		}
		tickResistanceVisuals(owner);
		if (!abilitiesEnabled()) {
			cancelCast(owner);
			setPressureSpeed(owner, 0);
			return;
		}
		List<BossAbilityId> selected = ensureAbilities(owner);
		refreshPressure(owner, selected);
		if (selected.contains(BossAbilityId.SPELL_EATER)) {
			showShell(owner, "spell_eater", "idle", BossAbilityId.SPELL_EATER.color,
					ThreatVisualEntity.ACTIVE, 0.22F, 0, 2);
			SkillVisuals.defense(owner, "spell_eater", "idle", -1, 0, 0);
		}
		long now = level.getGameTime();
		tickTether(owner, level, now);
		tickChain(owner, level, now);
		ExclusiveGuard exclusiveGuard = EXCLUSIVE_GUARDS.get(owner);
		if (exclusiveGuard != null) {
			if (now < exclusiveGuard.end) {
				showExclusiveGuard(owner, exclusiveGuard.ability, ThreatVisualEntity.ACTIVE, 0.8F);
			} else {
				EXCLUSIVE_GUARDS.remove(owner);
				SkillVisuals.finish(owner, exclusiveGuard.ability.id, "cast");
			}
		}
		Long roarEnd = ROARS.get(owner);
		if (roarEnd != null && now < roarEnd) {
			showShell(owner, BossAbilityId.DOMINION_ROAR.id, "guard", BossAbilityId.DOMINION_ROAR.color,
					ThreatVisualEntity.ACTIVE, 0.78F, 0, 2);
			// 护体槽只需要绝对截止刻，续租不会重放外推。
			SkillVisuals.waveClock(owner, BossAbilityId.DOMINION_ROAR.id, "guard", roarEnd, 0,
					Config.BOSS_ROAR_REDUCTION.get() > 0 ? 1 : 0, -1, 0, null);
		} else if (roarEnd != null) {
			ROARS.remove(owner);
			SkillVisuals.finish(owner, BossAbilityId.DOMINION_ROAR.id, "guard");
		}
		Carapace carapaceState = CARAPACES.get(owner);
		if (carapaceState != null) {
			if (now < carapaceState.end) {
				showShell(owner, "reactive_carapace", "cast", BossAbilityId.REACTIVE_CARAPACE.color,
						ThreatVisualEntity.ACTIVE,
						Math.min(1.0F, (carapaceState.end - now) / (float) carapaceState.duration), 0, 2);
			} else {
				CARAPACES.remove(owner);
				SkillVisuals.finish(owner, "reactive_carapace", "cast");
			}
		}
		Cast cast = CASTS.get(owner);
		if (cast != null) {
			if (cast.ability == BossAbilityId.CHAIN_PUNISHMENT && !LeaderTargeting.isTarget(owner, cast.target)) {
				// 失去目标资格即取消本次锁定，起手时已经登记的冷却照常走。
				CASTS.remove(owner, cast);
				SkillVisuals.clear(owner, cast.ability.id, CHAIN_AIM);
			} else if (now >= cast.impact) {
				resolveCast(owner, level, cast);
			} else {
				showCast(owner, cast, now, ThreatVisualEntity.WARNING);
			}
			return;
		}
		CompoundTag data = owner.getPersistentData();
		CompoundTag state = data.getCompound(STATE);
        if (com.summy.threat.legendary.TargetedAction.windingUp(owner)) return;
        for (BossAbilityId ability : selected) {
			if (!ability.active() || !ability.ready(state, now)
					|| ability == BossAbilityId.GRAVITY_TETHER && TETHERS.containsKey(owner)
					|| ability == BossAbilityId.REACTIVE_CARAPACE && CARAPACES.containsKey(owner)
					|| ability == BossAbilityId.DOMINION_ROAR && ROARS.containsKey(owner)
					|| ability.exclusiveGuard() && EXCLUSIVE_GUARDS.containsKey(owner)
					|| ability == BossAbilityId.CHAIN_PUNISHMENT && CHAINS.containsKey(owner)) {
				continue;
			}
			boolean roar = ability == BossAbilityId.DOMINION_ROAR;
			boolean chain = ability == BossAbilityId.CHAIN_PUNISHMENT;
			boolean ring = roar || ability == BossAbilityId.SUNDERING_RING || ability == BossAbilityId.GRAVITY_TETHER;
			boolean carapace = ability == BossAbilityId.REACTIVE_CARAPACE;
			var guard = ability.exclusiveGuard() ? guardValues(ability) : null;
			Vec3 wingOrigin = ability == BossAbilityId.WING_GALE && owner instanceof EnderDragon dragon
					? dragon.head.getBoundingBox().getCenter() : null;
			Vec3 sonicOrigin = ability == BossAbilityId.SCULK_SONIC ? owner.getEyePosition() : null;
			// 判定范围在起手时固定，预警与后续命中都使用本次的范围。
			double reach = Config.bossAbilityReach(ability.id);
			double seekRange = chain ? Config.BOSS_CHAIN_FIRST_RANGE.get()
					: ring || ability == BossAbilityId.VERDICT_RAY ? reach : SEEK_RANGE;
			LivingEntity target = wingOrigin != null
					? selectTarget(level, owner, wingOrigin, reach, enemy -> {
						Vec3 offset = enemy.getBoundingBox().getCenter().subtract(wingOrigin);
						return BossCombatRules.inWingGale(offset, new Vec3(offset.x, 0, offset.z).normalize(), reach)
								&& unobstructed(level, owner, wingOrigin, enemy);
					})
					: sonicOrigin != null
							? selectTarget(level, owner, sonicOrigin, reach, enemy ->
									enemy.getBoundingBox().getCenter().distanceToSqr(sonicOrigin) <= reach * reach
											&& unobstructed(level, owner, sonicOrigin, enemy))
							: target(level, owner, seekRange, ring || carapace || chain || guard != null);
			if (target == null) {
				continue;
			}
			var values = carapace || roar || guard != null ? null : castValues(ability);
			Vec3 origin = switch (ability) {
				case VERDICT_RAY -> owner.getEyePosition();
				case SCULK_SONIC -> sonicOrigin;
				case WING_GALE -> wingOrigin;
				case SUNDERING_RING, GRAVITY_TETHER, REACTIVE_CARAPACE, DOMINION_ROAR, CHAIN_PUNISHMENT,
						PRISMATIC_SCALE, WITHERING_SHROUD, SCULK_CARAPACE -> owner.position();
				default -> LegendaryActionCombat.groundProjection(target, 16.0D);
			};
			Vec3 direction = target.getBoundingBox().getCenter().subtract(origin).normalize();
			if (ability == BossAbilityId.WING_GALE) {
				direction = new Vec3(direction.x, 0, direction.z).normalize();
				if (direction.lengthSqr() < 0.5D) {
					continue;
				}
			}
			if (ability.ray() && (direction.lengthSqr() < 0.5D || ability == BossAbilityId.VERDICT_RAY
					&& !LegendaryActionCombat.hasLineOfSight(owner, target))) {
				continue;
			}
			var params = ScriptedSkillParameters.forOwner(owner, ScriptedSkillRules.Family.BOSS, ability.id);
			int windup = params.ticks(WINDUP, carapace ? Config.BOSS_CARAPACE_WINDUP.get()
					: roar ? Config.BOSS_ROAR_WINDUP.get() : guard != null ? guard.windup().get() : values.windup().get());
			int cooldown = params.ticks(COOLDOWN, carapace ? Config.BOSS_CARAPACE_COOLDOWN.get()
					: roar ? Config.BOSS_ROAR_COOLDOWN.get() : guard != null ? guard.cooldown().get() : values.cooldown().get());
			int duration = params.ticks(DURATION, carapace ? Config.BOSS_CARAPACE_DURATION.get()
					: roar ? Config.BOSS_ROAR_DURATION.get() : guard != null ? guard.duration().get() : 0);
			List<Vec3> points = switch (ability) {
				case WING_GALE -> List.of(groundAt(owner, origin));
				case SKULL_BARRAGE -> BossCombatRules.skullBarragePoints(origin, target.position().subtract(owner.position()))
						.stream().map(point -> groundAt(owner, point)).toList();
				default -> List.of();
			};
			cast = new Cast(ability, origin, direction, now, now + windup,
					params.get(DAMAGE, values == null ? 0 : values.damage().get()), duration, target, points,
					reach, seekRange, chain ? new ChainRules(reach, Config.BOSS_CHAIN_MAX_HITS.get(),
							Config.BOSS_CHAIN_STEP.get(), Config.BOSS_CHAIN_DECAY.get()) : null);
			ability.startCooldown(state, now, cooldown);
			data.put(STATE, state);
			CASTS.put(owner, cast);
			if (cast.impact == now) {
				resolveCast(owner, level, cast);
			} else {
				showCast(owner, cast, now, ThreatVisualEntity.WARNING);
			}
			return;
		}
	}

	private static LivingEntity target(ServerLevel level, LivingEntity owner, double range, boolean lineOfSight) {
		Vec3 origin = owner.position();
		Vec3 sight = owner.getBoundingBox().getCenter();
		return selectTarget(level, owner, origin, range, enemy -> enemy.distanceToSqr(origin) <= range * range
				&& (!lineOfSight || unobstructed(level, owner, sight, enemy)));
	}

	private static LivingEntity selectTarget(ServerLevel level, LivingEntity owner, Vec3 origin, double range, Predicate<LivingEntity> inRange) {
		LivingEntity current = LeaderTargeting.currentTarget(owner);
		if (current != null && current.level() == level && LeaderTargeting.isTarget(owner, current)
				&& inRange.test(current)) {
			return current;
		}
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(range),
				enemy -> LeaderTargeting.isTarget(owner, enemy) && inRange.test(enemy))
				.stream().min(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(origin))).orElse(null);
	}

	private static Config.BossCastValues castValues(BossAbilityId ability) {
		return switch (ability) {
			case VERDICT_RAY -> Config.BOSS_VERDICT_RAY;
			case COLLAPSE_MARK -> Config.BOSS_COLLAPSE_MARK;
			case SUNDERING_RING -> Config.BOSS_SUNDERING_RING;
			case GRAVITY_TETHER -> Config.BOSS_GRAVITY_TETHER;
			case CHAIN_PUNISHMENT -> Config.BOSS_CHAIN_PUNISHMENT;
			case WING_GALE -> Config.BOSS_WING_GALE;
			case SCULK_SONIC -> Config.BOSS_SCULK_SONIC;
			case SKULL_BARRAGE -> Config.BOSS_SKULL_BARRAGE;
			default -> throw new IllegalArgumentException(ability.id);
		};
	}

	private static Config.BossGuardValues guardValues(BossAbilityId ability) {
		return switch (ability) {
			case PRISMATIC_SCALE -> Config.BOSS_PRISMATIC_SCALE;
			case WITHERING_SHROUD -> Config.BOSS_WITHERING_SHROUD;
			case SCULK_CARAPACE -> Config.BOSS_SCULK_CARAPACE;
			default -> throw new IllegalArgumentException(ability.id);
		};
	}

	private static void showExclusiveGuard(LivingEntity owner, BossAbilityId ability, byte phase, float progress) {
		showShell(owner, ability.id, "cast", ability.color, phase, progress, 0, 2);
	}

	private static Vec3 groundAt(LivingEntity owner, Vec3 point) {
		Vec3 high = point.add(0, 1.0D, 0);
		BlockHitResult block = owner.level().clip(new ClipContext(high, high.add(0, -24.0D, 0),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
		return block.getType() == HitResult.Type.BLOCK ? block.getLocation() : point;
	}

	private static BlockHitResult clipRay(LivingEntity owner, Cast cast) {
		Vec3 end = cast.origin.add(cast.direction.scale(cast.reach));
		return owner.level().clip(new ClipContext(cast.origin, end,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
	}

	private static boolean unobstructed(ServerLevel level, LivingEntity owner, Vec3 center, LivingEntity target) {
		return level.clip(new ClipContext(center, target.getBoundingBox().getCenter(),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase) {
		if (cast.ability.ray()) {
			RayVisuals.aim(owner, cast.ability.id, cast.ability.color, cast.origin, clipRay(owner, cast), cast.start, cast.impact);
			return;
		}
		showCast(owner, cast, now, phase, Vec3.ZERO);
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase, Vec3 offset) {
		if (cast.ability == BossAbilityId.COLLAPSE_MARK) {
			// 起手投影即最终圆心；内扣只影响纹样，不改变判定或目标位置。
			SkillVisuals.ground(owner, ThreatVisualEntity.BOSS, cast.ability.id, cast.ability.color, "cast", phase,
					cast.origin, cast.reach, cast.start, (int) (cast.impact - cast.start), 1, 1, Vec3.ZERO, 1, 0);
			return;
		}
		float progress = (float) (now - cast.start) / Math.max(1L, cast.impact - cast.start);
		if (cast.ability.exclusiveGuard()) {
			showExclusiveGuard(owner, cast.ability, phase, Math.min(1.0F, progress));
			if (cast.ability == BossAbilityId.WITHERING_SHROUD) defenseClock(owner, cast);
			return;
		}
		if (cast.ability == BossAbilityId.SKULL_BARRAGE) {
			int index = 0;
			for (Vec3 point : cast.points) {
				SkillVisuals.show(owner, ThreatVisualEntity.BOSS, cast.ability.id, cast.ability.color, "skull_" + index,
						ThreatVisualEntity.MARKER, phase, point, (float) cast.reach, Math.min(1.0F, progress),
						1.0F, 0, Vec3.ZERO, phase == ThreatVisualEntity.IMPACT ? 10 : 2);
				SkillVisuals.slotClock(owner, cast.ability.id, "skull_" + index, point, cast.start,
						(int) (cast.impact - cast.start), 9, 1, 0, index);
				index++;
			}
			return;
		}
		if (cast.ability == BossAbilityId.REACTIVE_CARAPACE) {
			showShell(owner, cast.ability.id, "cast", cast.ability.color, phase, Math.min(1.0F, progress), 0, 2);
			defenseClock(owner, cast);
			return;
		}
		if (cast.ability == BossAbilityId.CHAIN_PUNISHMENT) {
			showChainMarker(owner, cast.target, CHAIN_AIM, phase, progress);
			SkillVisuals.arcClock(owner, cast.ability.id, CHAIN_AIM, cast.start,
					(int) (cast.impact - cast.start), cast.chainRules.interval, 0, 1, 0, cast.target.getId());
			return;
		}
		Vec3 visualOrigin = (cast.ability == BossAbilityId.GRAVITY_TETHER || cast.ability == BossAbilityId.DOMINION_ROAR)
				? LegendaryActionCombat.groundProjection(owner, 16.0D)
				: cast.ability == BossAbilityId.WING_GALE ? cast.points.get(0) : cast.origin;
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, cast.ability.id, cast.ability.color, "cast",
				ThreatVisualEntity.PRIMARY, phase, visualOrigin, (float) cast.reach,
				Math.min(1.0F, progress), 1.0F, 0, cast.ability == BossAbilityId.WING_GALE ? cast.direction : offset,
				phase == ThreatVisualEntity.IMPACT ? 8 : 2);
		if (cast.ability == BossAbilityId.WING_GALE) {
			SkillVisuals.wingClock(owner, visualOrigin, cast.origin, cast.start, (int) (cast.impact - cast.start));
		} else if (cast.ability == BossAbilityId.SUNDERING_RING) {
			SkillVisuals.slotClock(owner, cast.ability.id, "cast", cast.origin, cast.start,
					(int) (cast.impact - cast.start), 8, 0, 0, 0);
		} else if (cast.ability == BossAbilityId.DOMINION_ROAR) {
			SkillVisuals.waveClock(owner, cast.ability.id, "cast", cast.start, (int) (cast.impact - cast.start),
					cast.duration, -1, 0, null);
		} else if (cast.ability == BossAbilityId.GRAVITY_TETHER) {
			SkillVisuals.arcClock(owner, cast.ability.id, "cast", cast.start,
					(int) (cast.impact - cast.start), 0, 0, 1, 0, -1);
		}
	}

	// 零前摇直接进入生效分支；后续每刻只更新位置和强度。
	private static void defenseClock(LivingEntity owner, Cast cast) {
		SkillVisuals.defense(owner, cast.ability.id, "cast", cast.start, (int) (cast.impact - cast.start), cast.duration);
	}

	private static void resolveCast(LivingEntity owner, ServerLevel level, Cast cast) {
		try {
			resolve(owner, level, cast);
		} finally {
			CASTS.remove(owner, cast);
		}
	}

	private static boolean castActive(LivingEntity owner, Cast cast) {
		// 命中事件可同步清除技能。清除后，本次施法不能继续伤害或控制其他目标。
		return CASTS.get(owner) == cast && boss(owner) && abilitiesEnabled();
	}

	private static void resolve(LivingEntity owner, ServerLevel level, Cast cast) {
		if (cast.ability.exclusiveGuard()) {
			int duration = cast.duration;
			if (duration > 0) {
				EXCLUSIVE_GUARDS.put(owner, new ExclusiveGuard(cast.ability, cast.impact + duration, cast.reach));
				showExclusiveGuard(owner, cast.ability, ThreatVisualEntity.ACTIVE, 1);
				if (cast.ability == BossAbilityId.WITHERING_SHROUD) defenseClock(owner, cast);
			} else if (cast.ability == BossAbilityId.WITHERING_SHROUD) {
				SkillVisuals.clear(owner, cast.ability.id, "cast");
			}
			return;
		}
		if (cast.ability == BossAbilityId.WING_GALE || cast.ability == BossAbilityId.SKULL_BARRAGE) {
			resolveExclusiveArea(owner, level, cast);
			return;
		}
		if (cast.ability == BossAbilityId.REACTIVE_CARAPACE) {
			if (cast.duration <= 0) return;
			CARAPACES.put(owner, new Carapace(cast.impact + cast.duration, cast.duration));
			showShell(owner, cast.ability.id, "cast", cast.ability.color, ThreatVisualEntity.ACTIVE, 1, 0, 2);
			defenseClock(owner, cast);
			return;
		}
		if (cast.ability == BossAbilityId.CHAIN_PUNISHMENT) {
			SkillVisuals.finish(owner, cast.ability.id, CHAIN_AIM);
			var first = cast.target;
			if (first.level() == level && LeaderTargeting.isTarget(owner, first)
					&& first.distanceToSqr(owner) <= cast.seekRange * cast.seekRange
					&& unobstructed(level, owner, owner.getBoundingBox().getCenter(), first)) {
				resolveChainStep(owner, level, cast.impact, owner.getBoundingBox().getCenter(), first,
						new HashSet<>(), 0, cast.damage, cast.chainRules);
			}
			return;
		}
		if (cast.ability == BossAbilityId.DOMINION_ROAR) {
			resolveRoar(owner, level, cast);
			return;
		}
		boolean ray = cast.ability.ray();
		boolean ring = cast.ability == BossAbilityId.SUNDERING_RING;
		boolean tether = cast.ability == BossAbilityId.GRAVITY_TETHER;
		Map<LivingEntity, String> pulled = tether ? new HashMap<>() : Map.of();
		BlockHitResult block = ray ? clipRay(owner, cast) : null;
		Vec3 center = tether ? owner.position() : cast.origin;
		Vec3 end = block != null ? block.getLocation() : center;
		// 以结算当刻的截点为准。声爆仅由客户端绘制纯环，不重发原版声波与末端火星。
		RayVisuals shot = ray ? new RayVisuals(owner, cast.ability.id, cast.ability.color,
				center, block, cast.start, cast.impact) : null;
		if (!ray) showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT, end.subtract(center));
		AABB area = new AABB(center, end).inflate(ray ? 0.75D : cast.reach);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				entity -> LeaderTargeting.isTarget(owner, entity))) {
			if (!castActive(owner, cast)) {
				return;
			}
			boolean inRange = ray ? BossCombatRules.inRay(target.getBoundingBox().getCenter(), cast.origin, end)
					&& (cast.ability != BossAbilityId.VERDICT_RAY || shot.reaches(target))
					: target.position().distanceToSqr(center) <= cast.reach * cast.reach;
			if (inRange && (!(ring || tether)
					|| unobstructed(level, owner, center.add(0, owner.getBbHeight() * 0.5D, 0), target))) {
				var kind = cast.ability == BossAbilityId.SCULK_SONIC ? LegendaryActionCombat.DamageKind.SONIC_BOOM
						: ray || ring || tether ? LegendaryActionCombat.DamageKind.INDIRECT_MAGIC
						: LegendaryActionCombat.DamageKind.MOB_ATTACK;
				boolean hit = LegendaryActionCombat.hitBossAbility(owner, target, cast.ability.id, kind, cast.damage);
				if (shot != null && hit) shot.hit(target);
				if (ring && hit && target.isAlive() && castActive(owner, cast)) {
					LegendaryActionCombat.push(target, cast.origin, Config.BOSS_SUNDERING_PUSH.get(),
							Config.BOSS_SUNDERING_LIFT.get(), cast.ability.id, level.getGameTime() + 20);
				}
				if (tether && hit && target.isAlive() && canPull(target)) {
					pulled.put(target, "target_" + target.getId());
				}
			}
		}
		if (shot != null && castActive(owner, cast)) shot.fire();
		if (!pulled.isEmpty() && castActive(owner, cast)) {
			TETHERS.put(owner, new Tether(pulled, cast.impact, cast.impact + Config.BOSS_TETHER_DURATION.get(), cast.reach, Config.BOSS_TETHER_PULL.get()));
			tickTether(owner, level, cast.impact);
		}
	}

	private static void resolveRoar(LivingEntity owner, ServerLevel level, Cast cast) {
		var ability = cast.ability;
		Vec3 center = owner.getBoundingBox().getCenter();
		if (cast.duration > 0) ROARS.put(owner, cast.impact + cast.duration);
		showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT);
		for (LivingEntity other : LeaderTargeting.offensiveTargets(owner, cast.reach)) {
			if (unobstructed(level, owner, center, other)) {
				LegendaryActionCombat.push(other, owner.position(), Config.BOSS_ROAR_PUSH.get(), 0,
						ability.id, level.getGameTime() + 20);
			}
		}
	}

	private static void resolveExclusiveArea(LivingEntity owner, ServerLevel level, Cast cast) {
		showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT);
		var ability = cast.ability;
		double radius = cast.reach;
		if (ability == BossAbilityId.WING_GALE) {
			for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class,
					new AABB(cast.origin, cast.origin).inflate(radius), target -> LeaderTargeting.isTarget(owner, target))) {
				if (!castActive(owner, cast)) {
					return;
				}
				if (BossCombatRules.inWingGale(enemy.getBoundingBox().getCenter().subtract(cast.origin), cast.direction, radius)
						&& unobstructed(level, owner, cast.origin, enemy)
						&& LegendaryActionCombat.hitBossAbility(owner, enemy, ability.id,
								LegendaryActionCombat.DamageKind.MOB_ATTACK, cast.damage)
						&& enemy.isAlive() && castActive(owner, cast)) {
					LegendaryActionCombat.push(enemy, cast.origin, Config.BOSS_WING_GALE_PUSH.get(),
							Config.BOSS_WING_GALE_LIFT.get(), ability.id, cast.impact + 20);
				}
			}
			return;
		}
		// 三个落点共享目标集合。伤害事件取消也消费该目标的一次齐射机会。
		Set<UUID> used = new HashSet<>();
		for (Vec3 point : cast.points) {
			for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(radius),
					target -> LeaderTargeting.isTarget(owner, target))) {
				if (!castActive(owner, cast)) {
					return;
				}
				if (enemy.position().distanceToSqr(point) <= radius * radius
						&& unobstructed(level, owner, point.add(0, 0.22D, 0), enemy) && used.add(enemy.getUUID())) {
					LegendaryActionCombat.hitBossAbility(owner, enemy, ability.id,
							LegendaryActionCombat.DamageKind.BOSS_EXPLOSION, cast.damage);
				}
			}
		}
	}

	private static void showChainMarker(LivingEntity owner, LivingEntity target, String slot, byte phase, float progress) {
		var ability = BossAbilityId.CHAIN_PUNISHMENT;
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, ability.id, ability.color, slot,
				ThreatVisualEntity.MARKER, phase, LegendaryActionCombat.groundProjection(target, 16.0D),
				Math.max(0.62F, target.getBbWidth() * 0.6F), progress, 1, 0, Vec3.ZERO,
				phase == ThreatVisualEntity.WARNING ? 2 : 9);
	}

	private static void resolveChainStep(LivingEntity owner, ServerLevel level, long now, Vec3 from, LivingEntity target,
			Set<UUID> used, int step, double damage, ChainRules rules) {
		var ability = BossAbilityId.CHAIN_PUNISHMENT;
		Vec3 to = target.getBoundingBox().getCenter();
		used.add(target.getUUID());
		String slot = "step_" + step;
		showChainMarker(owner, target, "marker_" + step, ThreatVisualEntity.IMPACT, 1);
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, ability.id, ability.color, slot, ThreatVisualEntity.BEAM,
				ThreatVisualEntity.IMPACT, from, 0.26F, 1, 1, 0, to.subtract(from), 10);
		// 只给本次已选中的跳点发送时钟，无论本笔伤害是否随后被吸收。
		SkillVisuals.arcClock(owner, ability.id, slot, now, 0, rules.interval, step, rules.maxTargets, 1, -1);
		SkillVisuals.arcClock(owner, ability.id, "marker_" + step, now, 0, rules.interval, step, rules.maxTargets, 1, -1);
		// 先登记下一跳。伤害回调若清技能，会连同待执行跳一起清掉；仅拒伤仍消费该跳并续传。
		if (step + 1 < rules.maxTargets && owner.isAlive() && abilitiesEnabled() && CHAINS.get(owner) == null) {
			CHAINS.put(owner, new Chain(target, to, used, step + 1,
					now + rules.interval, damage * rules.decay, rules));
		}
		LegendaryActionCombat.hitBossAbility(owner, target, ability.id,
				LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, damage);
	}

	private static void tickChain(LivingEntity owner, ServerLevel level, long now) {
		Chain chain = CHAINS.get(owner);
		if (chain == null || now < chain.next) {
			return;
		}
		CHAINS.remove(owner);
		double reach = chain.rules.jumpRange;
		Vec3 from = chain.previous.isAlive() && chain.previous.level() == level
				? chain.previous.getBoundingBox().getCenter() : chain.previousPoint;
		var next = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(reach),
				other -> LeaderTargeting.isTarget(owner, other) && !chain.used.contains(other.getUUID())
						&& other.getBoundingBox().getCenter().distanceToSqr(from) <= reach * reach
						&& unobstructed(level, owner, from, other)).stream()
				.min(Comparator.comparingDouble((LivingEntity other) -> other.getBoundingBox().getCenter().distanceToSqr(from))
						.thenComparingInt(LivingEntity::getId)).orElse(null);
		if (next != null) {
			resolveChainStep(owner, level, now, from, next, chain.used, chain.step, chain.damage, chain.rules);
		}
	}

	private static boolean canPull(LivingEntity target) {
		var kind = MonsterScaler.kindOf(target);
		return kind != MonsterScaler.Kind.BOSS && kind != MonsterScaler.Kind.LEADER;
	}

	private static void tickTether(LivingEntity owner, ServerLevel level, long now) {
		Tether tether = TETHERS.get(owner);
		if (tether == null) {
			return;
		}
		var ability = BossAbilityId.GRAVITY_TETHER;
		Vec3 origin = owner.getBoundingBox().getCenter();
		tether.targets.entrySet().removeIf(entry -> {
			LivingEntity target = entry.getKey();
			if (now >= tether.end || target.isRemoved() || target.level() != level || !canPull(target)
					|| !LeaderTargeting.isTarget(owner, target)
					|| target.distanceToSqr(owner) > tether.reach * tether.reach
					|| !unobstructed(level, owner, origin, target)) {
				SkillVisuals.finish(owner, ability.id, entry.getValue());
				return true;
			}
			// 免控和水平重合时没有实际牵引，保留原会话，但本路不能继续显示受力。
			if (com.summy.threat.legendary.TargetedAction.bound(target) || tether.pull <= 0
					|| owner.position().subtract(target.position()).horizontalDistanceSqr() < 1.0E-6D) {
				SkillVisuals.finish(owner, ability.id, entry.getValue());
				return false;
			}
			LegendaryActionCombat.pull(target, owner.position(), tether.pull, ability.id, tether.end, false);
			SkillVisuals.show(owner, ThreatVisualEntity.BOSS, ability.id, ability.color, entry.getValue(),
					ThreatVisualEntity.BEAM, ThreatVisualEntity.ACTIVE, origin, 0.24F, 1, 1, 0,
					target.getBoundingBox().getCenter().subtract(origin), 2);
			SkillVisuals.arcClock(owner, ability.id, entry.getValue(), tether.start, 0,
					(int) (tether.end - tether.start), target.getId(), 1, 1, target.getId());
			return false;
		});
		if (tether.targets.isEmpty()) {
			TETHERS.remove(owner);
		}
	}

	public static float reduceDamage(LivingEntity entity, DamageSource source, float amount) {
		if (amount <= 0.0F || !Config.SPEC.isLoaded() || !ScalingState.enabled() || !hasBossState(entity) || !boss(entity)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return amount;
		}
		var data = entity.getPersistentData();
		List<BossAbilityId> selected = BossAbilityId.decode(data.getString(ABILITIES));
		double regular = 0.0D;
		boolean spell = false;
		if (abilitiesEnabled() && selected != null) {
			if (selected.contains(BossAbilityId.SPELL_EATER)
					&& (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))) {
				regular = Config.BOSS_SPELL_EATER_REDUCTION.get();
				spell = regular > 0.0D;
			}
			if (selected.contains(BossAbilityId.UNYIELDING_PRESSURE) && isPressured(entity)) {
				double pressure = Config.BOSS_PRESSURE_REDUCTION.get();
				spell &= regular >= pressure;
				regular = Math.max(regular, pressure);
			}
			Carapace carapace = CARAPACES.get(entity);
			if (carapace != null && entity.level().getGameTime() < carapace.end) {
				double reduction = Config.BOSS_CARAPACE_REDUCTION.get();
				spell &= regular >= reduction;
				regular = Math.max(regular, reduction);
			}
			if (entity.level().getGameTime() < ROARS.getOrDefault(entity, 0L)) {
				double roar = Config.BOSS_ROAR_REDUCTION.get();
				spell &= regular >= roar;
				regular = Math.max(regular, roar);
			}
			var guard = EXCLUSIVE_GUARDS.get(entity);
			if (guard != null && entity.level().getGameTime() < guard.end && exclusiveGuardMatches(entity, source, guard)) {
				double exclusive = guardValues(guard.ability).reduction().get();
				spell &= regular >= exclusive;
				regular = Math.max(regular, exclusive);
			}
		}
		boolean fracture = FRACTURE.equals(data.getString(RESISTANCE)) && upgradesEnabled(entity);
		double upgrade = tracksBastion(entity) && source.getEntity() instanceof LivingEntity attacker
				&& BossCombatRules.distantBastion(entity.distanceToSqr(attacker), entity.level().getGameTime(),
						data.getLong(BASTION_DISABLED)) ? Config.BOSS_BASTION_REDUCTION.get() : 0.0D;
		if (TEMPO.equals(data.getString(RESISTANCE)) && upgradesEnabled(entity)
				&& data.getCompound(TEMPO_STATE).getLong("active_until") > entity.level().getGameTime()) {
			upgrade = Config.BOSS_TEMPO_REDUCTION.get();
		}
		String selectedUpgrade = data.getString(RESISTANCE);
		if (upgradesEnabled(entity) && BossResistanceUpgrades.known(selectedUpgrade)) {
			upgrade = BossResistanceUpgrades.reduction(entity, source, selectedUpgrade);
		}
		float reduced = BossCombatRules.damageAfterDefense(amount, entity.getMaxHealth(), regular,
				Config.BOSS_COMBINED_REDUCTION_CAP.get(), Config.BOSS_FRACTURE_THRESHOLD.get(),
				fracture ? Config.BOSS_FRACTURE_REDUCTION.get() : 0.0D, upgrade);
		float withoutFracture = BossCombatRules.damageAfterDefense(amount, entity.getMaxHealth(), regular,
				Config.BOSS_COMBINED_REDUCTION_CAP.get(), 0, 0, upgrade);
		LegendaryDamageSettlement.bossDefenseFeedback(entity, source, spell && reduced < amount, reduced < withoutFracture);
		return reduced;
	}

	private static boolean exclusiveGuardMatches(LivingEntity owner, DamageSource source, ExclusiveGuard guard) {
		boolean melee = melee(owner, source);
		return switch (guard.ability) {
			case PRISMATIC_SCALE -> source.is(DamageTypeTags.IS_PROJECTILE)
					&& !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypes.MAGIC)
					&& !source.is(DamageTypes.INDIRECT_MAGIC);
			case WITHERING_SHROUD -> melee && source.getEntity().distanceToSqr(owner) <= guard.reach * guard.reach;
			case SCULK_CARAPACE -> melee || source.is(DamageTypeTags.IS_EXPLOSION);
			default -> false;
		};
	}

	static boolean melee(LivingEntity target, DamageSource source) {
		return source.getEntity() instanceof LivingEntity attacker && attacker == source.getDirectEntity()
				&& ThreatHitContext.current(target, source) == null && (source.is(DamageTypes.PLAYER_ATTACK)
						|| source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
	}

	private static void onExclusiveGuardHit(LivingEntity owner, DamageSource source) {
		var guard = EXCLUSIVE_GUARDS.get(owner);
		if (!abilitiesEnabled() || guard == null || owner.level().getGameTime() >= guard.end
				|| !exclusiveGuardMatches(owner, source, guard)) {
			return;
		}
		showShell(owner, guard.ability.id, "hit", guard.ability.color, ThreatVisualEntity.IMPACT, 1, 0, 8);
		if (guard.ability == BossAbilityId.WITHERING_SHROUD) {
			SkillVisuals.defense(owner, guard.ability.id, "hit", owner.level().getGameTime(), 0, 8);
		}
		if (guard.ability == BossAbilityId.WITHERING_SHROUD && source.getEntity() instanceof LivingEntity attacker
				&& Config.BOSS_SHROUD_WITHER_DURATION.get() > 0 && attacker.addEffect(
						new MobEffectInstance(MobEffects.WITHER, Config.BOSS_SHROUD_WITHER_DURATION.get(), 0), owner)) {
			SkillVisuals.show(owner, ThreatVisualEntity.BOSS, guard.ability.id, guard.ability.color,
					"rebound_" + attacker.getId(), ThreatVisualEntity.MARKER, ThreatVisualEntity.IMPACT,
					LegendaryActionCombat.groundProjection(attacker, 8), 0.85F, 1, 1, 0, Vec3.ZERO, 8);
			SkillVisuals.defense(owner, guard.ability.id, "rebound_" + attacker.getId(), owner.level().getGameTime(), 0, 8);
		}
	}

	public static boolean tracksDefense(LivingEntity entity, DamageSource source) {
		if (!Config.SPEC.isLoaded() || !ScalingState.enabled() || !hasBossState(entity) || !boss(entity)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		var data = entity.getPersistentData();
		String upgrade = data.getString(RESISTANCE);
		return (upgradesEnabled(entity) && (BASTION.equals(upgrade) || FRACTURE.equals(upgrade) || TEMPO.equals(upgrade)
					|| BossResistanceUpgrades.needsSettlement(upgrade)
					|| AEGIS.equals(upgrade) && source.is(DamageTypeTags.IS_PROJECTILE)))
				|| abilitiesEnabled() && EXCLUSIVE_GUARDS.containsKey(entity)
				|| (abilitiesEnabled() && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))
					&& data.getString(ABILITIES).contains(BossAbilityId.SPELL_EATER.id));
	}

	public static float previewWard(LivingEntity entity, DamageSource source, float amount, int reserved) {
		return amount > 0.0F && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && boss(entity)
				&& ScalingState.enabled() && upgradesEnabled(entity)
				&& "warding_charges".equals(entity.getPersistentData().getString(RESISTANCE))
				? BossResistanceUpgrades.previewWard(entity, source, amount, reserved) : amount;
	}

	public static boolean preventBossDeath(LivingEntity entity, DamageSource source) {
		return entity.level() instanceof ServerLevel && !entity.isRemoved() && Config.SPEC.isLoaded()
				&& ScalingState.enabled() && upgradesEnabled(entity)
				&& entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				&& MonsterScaler.kindOf(entity) == MonsterScaler.Kind.BOSS
				&& "phoenix_ember".equals(entity.getPersistentData().getString(RESISTANCE))
				&& !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& BossResistanceUpgrades.preventDeath(entity, source);
	}

	public static float previewAegis(LivingEntity entity, DamageSource source, float amount, int reserved) {
		if (amount <= 0.0F || !source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
				|| !usesAegis(entity) || charges(entity).count() <= reserved) {
			return amount;
		}
		return amount * (1.0F - Config.BOSS_AEGIS_REDUCTION.get().floatValue() / 100.0F);
	}

	private static boolean usesAegis(LivingEntity entity) {
		return AEGIS.equals(entity.getPersistentData().getString(RESISTANCE)) && boss(entity) && upgradesEnabled(entity);
	}

	private static BossCombatRules.Charges charges(LivingEntity owner) {
		var data = owner.getPersistentData();
		var saved = data.getCompound(AEGIS_STATE);
		int initial = data.contains(AEGIS_STATE, Tag.TAG_COMPOUND) ? saved.getInt("charges") : Config.BOSS_AEGIS_INITIAL.get();
		var current = new BossCombatRules.Charges(initial, saved.getLong("restore_at"))
				.restore(owner.level().getGameTime(), Config.BOSS_AEGIS_MAX.get(), Config.BOSS_AEGIS_RESTORE.get());
		if (initial != current.count() || saved.getLong("restore_at") != current.next() || !data.contains(AEGIS_STATE)) {
			saveCharges(owner, current);
		}
		return current;
	}

	private static void saveCharges(LivingEntity owner, BossCombatRules.Charges charges) {
		var saved = new CompoundTag();
		saved.putInt("charges", charges.count());
		saved.putLong("restore_at", charges.next());
		owner.getPersistentData().put(AEGIS_STATE, saved);
	}

	private static void tickResistanceVisuals(LivingEntity owner) {
		var data = owner.getPersistentData();
		String id = data.getString(RESISTANCE);
		if (BossResistanceUpgrades.known(id)) {
			BossResistanceUpgrades.tick(owner, id, ScalingState.enabled() && upgradesEnabled(owner));
		}
		boolean tempo = TEMPO.equals(data.getString(RESISTANCE)) && ScalingState.enabled() && upgradesEnabled(owner)
				&& data.getCompound(TEMPO_STATE).getLong("active_until") > owner.level().getGameTime();
		if (TEMPO.equals(data.getString(RESISTANCE))) {
			setSpeed(owner, TEMPO_SPEED, "Summy Threat 连势壁垒", tempo ? Config.BOSS_TEMPO_SPEED.get() - 1.0D : 0);
			if (tempo) {
				showShell(owner, TEMPO, "guard", 0xFF9858, ThreatVisualEntity.ACTIVE, 0.86F, 0, 2);
			}
		}
		if (usesAegis(owner)) {
			showShell(owner, AEGIS, "idle", 0x8FD3FF, ThreatVisualEntity.ACTIVE, 0.75F, charges(owner).count(), 2);
		}
		if (tracksBastion(owner)) {
			boolean ready = owner.level().getGameTime() >= owner.getPersistentData().getLong(BASTION_DISABLED);
			SkillVisuals.show(owner, ThreatVisualEntity.BOSS, BASTION, 0xF4E6B0, "idle", ThreatVisualEntity.PRIMARY,
					ThreatVisualEntity.ACTIVE, LegendaryActionCombat.groundProjection(owner, 16.0D), 12.0F,
					1, ready ? 0.72F : 0.12F, 0, Vec3.ZERO, 2);
		}
	}

	static void showShell(LivingEntity owner, String id, String slot, int color, byte phase,
			float intensity, int flags, int lifetime) {
		var typeId = ForgeRegistries.ENTITY_TYPES.getKey(owner.getType());
		var dimensions = BossCombatRules.shellDimensions(typeId == null ? "" : typeId.toString(),
				owner.getBbWidth(), owner.getBbHeight() + 0.32D);
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, id, color, slot, ThreatVisualEntity.AURA, phase,
				owner.position(), (float) dimensions.horizontalRadius(),
				1, intensity, flags, new Vec3(0, dimensions.verticalOffset(), 0), lifetime);
	}

	static boolean upgradesEnabled(LivingEntity entity) {
		return Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get() && LegendaryResistance.isProtected(entity)
				&& !LegendaryBossProfileResolver.keepsNativeCombat(entity);
	}

	public static boolean tracksBastion(LivingEntity entity) {
		return BASTION.equals(entity.getPersistentData().getString(RESISTANCE))
				&& boss(entity) && Config.SPEC.isLoaded() && ScalingState.enabled() && upgradesEnabled(entity);
	}

	public static void onSettledDamage(LivingEntity entity, DamageSource source, float healthBefore,
			boolean spell, boolean fracture, boolean aegis, boolean ward) {
		if (tracksBastion(entity) && melee(entity, source) && source.getEntity().distanceToSqr(entity) <= 36.0D) {
			entity.getPersistentData().putLong(BASTION_DISABLED,
					entity.level().getGameTime() + Config.BOSS_BASTION_DISABLE.get());
		}
		if (!boss(entity) || !ScalingState.enabled()) {
			return;
		}
		onExclusiveGuardHit(entity, source);
		String id = entity.getPersistentData().getString(RESISTANCE);
		if (upgradesEnabled(entity) && BossResistanceUpgrades.known(id)) {
			BossResistanceUpgrades.settled(entity, source, id, healthBefore, ward);
		}
		if (spell && abilitiesEnabled()) {
			showShell(entity, "spell_eater", "hit", BossAbilityId.SPELL_EATER.color, ThreatVisualEntity.IMPACT, 1, 0, 8);
			SkillVisuals.defense(entity, "spell_eater", "hit", entity.level().getGameTime(), 0, 8);
		}
		if (fracture && upgradesEnabled(entity) && FRACTURE.equals(entity.getPersistentData().getString(RESISTANCE))) {
			showShell(entity, FRACTURE, "hit", 0xFFB15A, ThreatVisualEntity.IMPACT, 1, 0, 8);
		}
		if (TEMPO.equals(entity.getPersistentData().getString(RESISTANCE)) && upgradesEnabled(entity)
				&& !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			recordTempoHit(entity);
		}
		if (aegis && usesAegis(entity)) {
			var current = charges(entity);
			if (current.count() > 0) {
				var next = current.spend(entity.level().getGameTime(), Config.BOSS_AEGIS_RESTORE.get());
				saveCharges(entity, next);
				showShell(entity, AEGIS, "hit", 0x8FD3FF, ThreatVisualEntity.IMPACT, 1, 0, 8);
			}
		}
	}

	private static void recordTempoHit(LivingEntity entity) {
		var data = entity.getPersistentData();
		var tag = data.getCompound(TEMPO_STATE);
		var state = new BossCombatRules.Tempo(java.util.Arrays.stream(tag.getLongArray("hits")).boxed().toList(),
				tag.getLong("active_until"), tag.getLong("ready_at"));
		long now = entity.level().getGameTime();
		var next = state.hit(now, Config.BOSS_TEMPO_WINDOW.get(), Config.BOSS_TEMPO_REQUIRED.get(),
				Config.BOSS_TEMPO_DURATION.get(), Config.BOSS_TEMPO_COOLDOWN.get());
		if (next == state) {
			return;
		}
		tag.putLongArray("hits", next.hits().stream().mapToLong(Long::longValue).toArray());
		tag.putLong("active_until", next.activeUntil());
		tag.putLong("ready_at", next.readyAt());
		data.put(TEMPO_STATE, tag);
		if (next.active(now)) {
			setSpeed(entity, TEMPO_SPEED, "Summy Threat 连势壁垒", Config.BOSS_TEMPO_SPEED.get() - 1.0D);
			showShell(entity, TEMPO, "guard", 0xFF9858, ThreatVisualEntity.ACTIVE, 0.86F, 0, 2);
			SkillVisuals.show(entity, ThreatVisualEntity.BOSS, TEMPO, 0xFF9858, "pulse",
					ThreatVisualEntity.GROUND_RING, ThreatVisualEntity.IMPACT,
					LegendaryActionCombat.groundProjection(entity, 16.0D),
					Math.max(2.4F, entity.getBbWidth()), 1, 1, 0, Vec3.ZERO, 12);
		}
	}

	private static boolean isPressured(LivingEntity owner) {
		return BossCombatRules.pressured(owner.getPersistentData().getCompound(STATE).getBoolean(PRESSURE_ACTIVE),
				owner.getHealth(), owner.getMaxHealth(), Config.BOSS_PRESSURE_ENTER.get(), Config.BOSS_PRESSURE_EXIT.get());
	}

	private static void refreshPressure(LivingEntity owner, List<BossAbilityId> selected) {
		if (!selected.contains(BossAbilityId.UNYIELDING_PRESSURE)) {
			return;
		}
		var data = owner.getPersistentData();
		var state = data.getCompound(STATE);
		boolean active = isPressured(owner);
		if (active) {
			state.putBoolean(PRESSURE_ACTIVE, true);
			data.put(STATE, state);
		} else {
			state.remove(PRESSURE_ACTIVE);
		}
		setPressureSpeed(owner, active ? Config.BOSS_PRESSURE_SPEED.get() - 1.0D : 0.0D);
		if (active) {
			showShell(owner, "unyielding_pressure", "idle", BossAbilityId.UNYIELDING_PRESSURE.color,
					ThreatVisualEntity.ACTIVE, 0.72F, 0, 2);
		}
	}

	private static void setPressureSpeed(LivingEntity owner, double amount) {
		setSpeed(owner, PRESSURE_SPEED, "Summy Threat 不屈威压", amount);
	}

	static void setSpeed(LivingEntity owner, UUID id, String name, double amount) {
		var speed = owner.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		var current = speed.getModifier(id);
		if (current != null && (amount == 0.0D || current.getAmount() != amount)) {
			speed.removeModifier(id);
			current = null;
		}
		if (amount != 0.0D && current == null) {
			speed.addTransientModifier(new AttributeModifier(id, name,
					amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
	}

	private static boolean abilitiesEnabled() {
		return ScalingState.enabled() && Config.BOSS_ABILITIES_ENABLED.get();
	}

	private static List<BossAbilityId> ensureAbilities(LivingEntity owner) {
		var data = owner.getPersistentData();
		if (data.contains(ABILITIES, Tag.TAG_STRING)) {
			var selected = BossAbilityId.decode(data.getString(ABILITIES));
			if (selected != null && supportsAbilities(owner, selected) && (selected.isEmpty() || selected.size() == 3
					|| data.getBoolean(MANUAL_ABILITIES)
					|| data.getCompound(STATE).getBoolean("partial_selection"))) {
				return selected;
			}
			SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的常规能力标签异常，重新抽取", owner.getUUID());
		}
		return rollAbilities(owner);
	}

	static List<BossAbilityId> rollAbilities(LivingEntity owner) {
		owner.getPersistentData().remove(MANUAL_ABILITIES);
		var rule = ScriptedSkillSelection.policy(owner, ScriptedSkillRules.Family.BOSS);
		if (!rule.equals(ScriptedSkillRules.Policy.EMPTY)) {
			applyScriptedAbilities(owner, BossAbilityId.decode(String.join(",", drawAbilities(owner, rule))));
			refreshScriptedAbilities(owner);
			return BossAbilityId.decode(owner.getPersistentData().getString(ABILITIES));
		}
		if (LegendaryBossProfileResolver.keepsNativeCombat(owner)) {
			writeAbilities(owner, List.of());
			return List.of();
		}
		var pool = new ArrayList<>(BossAbilityId.pool(LegendaryBossProfileResolver.resolve(owner)));
		pool.removeIf(ability -> weight(ability) <= 0.0D);
		var selected = new ArrayList<BossAbilityId>();
		while (!pool.isEmpty() && selected.size() < 3) {
			double pick = owner.getRandom().nextDouble() * pool.stream().mapToDouble(BossCombat::weight).sum();
			int index = 0;
			while (index < pool.size() - 1 && (pick -= weight(pool.get(index))) >= 0.0D) {
				index++;
			}
			selected.add(pool.remove(index));
		}
		if (selected.size() < 3) {
			SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的可用常规能力不足 3 项：{}", owner.getUUID(), selected);
		}
		writeAbilities(owner, selected);
		if (!selected.isEmpty() && selected.size() < 3) {
			var state = new CompoundTag();
			state.putBoolean("partial_selection", true);
			owner.getPersistentData().put(STATE, state);
		}
		return selected;
	}

	private static double weight(BossAbilityId ability) {
		double base = switch (ability) {
			case VERDICT_RAY -> Config.BOSS_VERDICT_RAY.weight().get();
			case COLLAPSE_MARK -> Config.BOSS_COLLAPSE_MARK.weight().get();
			case SPELL_EATER -> Config.BOSS_SPELL_EATER_WEIGHT.get();
			case SUNDERING_RING -> Config.BOSS_SUNDERING_RING.weight().get();
			case UNYIELDING_PRESSURE -> Config.BOSS_PRESSURE_WEIGHT.get();
			case GRAVITY_TETHER -> Config.BOSS_GRAVITY_TETHER.weight().get();
			case REACTIVE_CARAPACE -> Config.BOSS_CARAPACE_WEIGHT.get();
			case CHAIN_PUNISHMENT -> Config.BOSS_CHAIN_PUNISHMENT.weight().get();
			case DOMINION_ROAR -> Config.BOSS_ROAR_WEIGHT.get();
			case WING_GALE, SKULL_BARRAGE, SCULK_SONIC -> castValues(ability).weight().get();
			case PRISMATIC_SCALE, WITHERING_SHROUD, SCULK_CARAPACE -> guardValues(ability).weight().get();
		};
		return base * (ability.exclusive() ? Config.BOSS_ABILITY_EXCLUSIVE_WEIGHT.get() : 1.0D);
	}

	static boolean supportsAbilities(LivingEntity owner, List<BossAbilityId> abilities) {
		if (LegendaryBossProfileResolver.keepsNativeCombat(owner)) {
			return abilities.isEmpty();
		}
		var profile = LegendaryBossProfileResolver.resolve(owner);
		return abilities.stream().allMatch(ability -> ability.supports(profile));
	}

	static void setAbilities(LivingEntity owner, List<BossAbilityId> selected) {
		owner.getPersistentData().putBoolean(MANUAL_ABILITIES, true);
		ScriptedSkillSelection.manualSelectionChanged(owner, ScriptedSkillRules.Family.BOSS);
		writeAbilities(owner, selected);
		refreshScriptedAbilities(owner);
	}

	private static void writeAbilities(LivingEntity owner, List<BossAbilityId> selected) {
		cancelCast(owner);
		setPressureSpeed(owner, 0);
		owner.getPersistentData().remove(STATE);
		owner.getPersistentData().putString(ABILITIES, String.join(",", selected.stream().map(ability -> ability.id).toList()));
	}

	private static List<String> drawAbilities(LivingEntity owner, ScriptedSkillRules.Policy policy) {
		if (LegendaryBossProfileResolver.keepsNativeCombat(owner)) return List.of();
		return ScriptedSkillRules.draw(BossAbilityId.pool(LegendaryBossProfileResolver.resolve(owner)), 3,
				id -> policy.weight(id.id, weight(id)), owner.getRandom()).stream().map(id -> id.id).toList();
	}

	private static void refreshScriptedAbilities(LivingEntity owner) {
		var data = owner.getPersistentData();
		String current = data.contains(ABILITIES) ? data.getString(ABILITIES) : null;
		var selection = ScriptedSkillSelection.resolve(owner, ScriptedSkillRules.Family.BOSS, current,
				data.getBoolean(MANUAL_ABILITIES), id -> {
					var ability = BossAbilityId.decode(id);
					return ability != null && supportsAbilities(owner, ability);
				}, policy -> drawAbilities(owner, policy));
		if (!selection.controlled()) return;
		if (selection.csv() == null) {
			cancelCast(owner);
			data.remove(ABILITIES);
		}
		else if (!selection.csv().equals(current)) applyScriptedAbilities(owner, BossAbilityId.decode(selection.csv()));
	}

	private static void applyScriptedAbilities(LivingEntity owner, List<BossAbilityId> selected) {
		// 只中断移除的技能；已保留的施法、持续状态和各项冷却原样继续。
		cancelMatchingCasts(owner, id -> !selected.contains(id));
		if (!selected.contains(BossAbilityId.UNYIELDING_PRESSURE)) setPressureSpeed(owner, 0);
		var data = owner.getPersistentData();
		var state = data.getCompound(STATE);
		state.putBoolean("partial_selection", true);
		data.put(STATE, state);
		data.putString(ABILITIES, String.join(",", selected.stream().map(id -> id.id).toList()));
	}

	private static void ensureResistance(LivingEntity owner) {
		String selected = owner.getPersistentData().getString(RESISTANCE);
		if (selected.isEmpty() && owner.getPersistentData().contains(RESISTANCE)) return;
		if (!supportsResistance(owner, selected)
				|| BossResistanceUpgrades.known(selected) && !BossResistanceUpgrades.validState(owner, selected)) {
			if (owner.getPersistentData().contains(RESISTANCE)) {
				SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的传奇抗性标签异常，重新抽取", owner.getUUID());
			}
			rollResistance(owner);
		}
	}

	public static boolean knownAbility(String id) {
		return java.util.Arrays.stream(BossAbilityId.values()).anyMatch(ability -> ability.id.equals(id));
	}

	public static boolean validResistance(String id) {
		return EXISTING_RESISTANCES.contains(id) || BossResistanceUpgrades.known(id);
	}

	static boolean supportsResistance(LivingEntity owner, String id) {
		if (LegendaryBossProfileResolver.keepsNativeCombat(owner)) {
			return BASE.equals(id);
		}
		return EXISTING_RESISTANCES.contains(id) || BossResistanceUpgrades.supports(id, owner);
	}

	static String rollResistance(LivingEntity owner) {
		owner.getPersistentData().remove(MANUAL_RESISTANCE);
		var rule = ScriptedSkillSelection.policy(owner, ScriptedSkillRules.Family.RESISTANCE);
		if (!rule.equals(ScriptedSkillRules.Policy.EMPTY)) {
			writeResistance(owner, String.join(",", drawResistance(owner, rule)));
			refreshScriptedResistance(owner);
			return owner.getPersistentData().getString(RESISTANCE);
		}
		if (LegendaryBossProfileResolver.keepsNativeCombat(owner)) {
			writeResistance(owner, BASE);
			return BASE;
		}
		var pool = new ArrayList<>(EXISTING_RESISTANCES);
		BossResistanceUpgrades.ids().stream().filter(id -> BossResistanceUpgrades.supports(id, owner)).forEach(pool::add);
		double pick = owner.getRandom().nextDouble() * pool.stream().mapToDouble(BossCombat::resistanceWeight).sum();
		String selected = BASE;
		for (String id : pool) {
			pick -= resistanceWeight(id);
			if (pick < 0) {
				selected = id;
				break;
			}
		}
		writeResistance(owner, selected);
		return selected;
	}

	private static double resistanceWeight(String id) {
		return switch (id) {
			case BASE -> Config.BOSS_RESISTANCE_BASE_WEIGHT.get();
			case FRACTURE -> Config.BOSS_FRACTURE_GUARD_WEIGHT.get();
			case BASTION -> Config.BOSS_BASTION_WEIGHT.get();
			case AEGIS -> Config.BOSS_AEGIS_WEIGHT.get();
			case TEMPO -> Config.BOSS_TEMPO_WEIGHT.get();
			default -> BossResistanceUpgrades.weight(id);
		};
	}

	static void setResistance(LivingEntity owner, String id) {
		owner.getPersistentData().putBoolean(MANUAL_RESISTANCE, true);
		ScriptedSkillSelection.manualSelectionChanged(owner, ScriptedSkillRules.Family.RESISTANCE);
		writeResistance(owner, id);
		refreshScriptedResistance(owner);
	}

	private static List<String> drawResistance(LivingEntity owner, ScriptedSkillRules.Policy policy) {
		var pool = new ArrayList<>(EXISTING_RESISTANCES);
		pool.removeIf(id -> !supportsResistance(owner, id));
		BossResistanceUpgrades.ids().stream().filter(id -> supportsResistance(owner, id)).forEach(pool::add);
		return ScriptedSkillRules.draw(pool, 1, id -> policy.weight(id, resistanceWeight(id)), owner.getRandom());
	}

	private static void refreshScriptedResistance(LivingEntity owner) {
		var data = owner.getPersistentData();
		String current = data.contains(RESISTANCE) ? data.getString(RESISTANCE) : null;
		var selection = ScriptedSkillSelection.resolve(owner, ScriptedSkillRules.Family.RESISTANCE, current,
				data.getBoolean(MANUAL_RESISTANCE), id -> supportsResistance(owner, id), policy -> drawResistance(owner, policy));
		if (!selection.controlled()) return;
		if (!java.util.Objects.equals(selection.csv(), current)) {
			writeResistance(owner, selection.csv());
			if (selection.csv() == null) data.remove(RESISTANCE);
		}
	}

	private static void writeResistance(LivingEntity owner, String id) {
		SkillVisuals.clear(owner, owner.getPersistentData().getString(RESISTANCE));
		BossResistanceUpgrades.clear(owner);
		owner.getPersistentData().putString(RESISTANCE, id == null ? BASE : id);
		owner.getPersistentData().remove(BASTION_DISABLED);
		owner.getPersistentData().remove(AEGIS_STATE);
		owner.getPersistentData().remove(TEMPO_STATE);
		setSpeed(owner, TEMPO_SPEED, "Summy Threat 连势壁垒", 0);
	}

	private static void cancelCast(LivingEntity owner) {
		cancelMatchingCasts(owner, ignored -> true);
	}

	private static void cancelMatchingCasts(LivingEntity owner, Predicate<BossAbilityId> cancel) {
		var cast = CASTS.get(owner);
		if (cast != null && cancel.test(cast.ability)) CASTS.remove(owner);
		if (cancel.test(BossAbilityId.GRAVITY_TETHER)) TETHERS.remove(owner);
		if (cancel.test(BossAbilityId.REACTIVE_CARAPACE)) CARAPACES.remove(owner);
		if (cancel.test(BossAbilityId.DOMINION_ROAR)) ROARS.remove(owner);
		if (cancel.test(BossAbilityId.CHAIN_PUNISHMENT)) CHAINS.remove(owner);
		var guard = EXCLUSIVE_GUARDS.get(owner);
		if (guard != null && cancel.test(guard.ability)) EXCLUSIVE_GUARDS.remove(owner);
		for (BossAbilityId ability : BossAbilityId.values()) {
			if (cancel.test(ability)) SkillVisuals.clear(owner, ability.id);
		}
	}

	private static void clear(LivingEntity owner) {
		cancelCast(owner);
		setPressureSpeed(owner, 0);
		owner.getPersistentData().remove(ABILITIES);
		owner.getPersistentData().remove(MANUAL_ABILITIES);
		owner.getPersistentData().remove(MANUAL_RESISTANCE);
		owner.getPersistentData().remove(STATE);
		SkillVisuals.clear(owner, owner.getPersistentData().getString(RESISTANCE));
		BossResistanceUpgrades.clear(owner);
		owner.getPersistentData().remove(RESISTANCE);
		owner.getPersistentData().remove(BASTION_DISABLED);
		owner.getPersistentData().remove(AEGIS_STATE);
		owner.getPersistentData().remove(TEMPO_STATE);
		setSpeed(owner, TEMPO_SPEED, "Summy Threat 连势壁垒", 0);
	}

	@SubscribeEvent
	public static void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity living) {
			// 代理由 SkillVisuals 在区块遍历完成后清理。绝对冷却随实体保存。
			CASTS.remove(living);
			TETHERS.remove(living);
			CARAPACES.remove(living);
			ROARS.remove(living);
			CHAINS.remove(living);
			EXCLUSIVE_GUARDS.remove(living);
		}
	}

	@SubscribeEvent(priority = EventPriority.MONITOR)
	public static void onDeath(LivingDeathEvent event) {
		if (!event.isCanceled() && !event.getEntity().level().isClientSide() && hasBossState(event.getEntity())) {
			clear(event.getEntity());
		}
	}

	@SubscribeEvent
	public static void onStop(ServerStoppedEvent event) {
		CASTS.clear();
		TETHERS.clear();
		CARAPACES.clear();
		ROARS.clear();
		CHAINS.clear();
		EXCLUSIVE_GUARDS.clear();
	}
}
