package com.summy.threat.boss;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.leader.LeaderTargeting;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.legendary.LegendaryActionCombat;
import com.summy.threat.legendary.LegendaryDamageSettlement;
import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Boss 常规能力与传奇抗性。绝对冷却存档，进行中的施法随实体离开清理。 */
public final class BossCombat {
	static final String ABILITIES = "summy_threat:boss_abilities";
	static final String STATE = "summy_threat:boss_ability_state";
	static final String RESISTANCE = "summy_threat:legendary_resistance_upgrade";
	private static final String BASE = "legendary_resistance";
	private static final String FRACTURE = "fracture_guard";
	private static final String BASTION = "distant_bastion";
	private static final String AEGIS = "projectile_aegis";
	private static final String TEMPO = "tempo_guard";
	private static final String TEMPO_STATE = "summy_threat:boss_tempo";
	private static final UUID TEMPO_SPEED = UUID.fromString("6f5c1a2e-b055-4a0b-9d1e-000000000002");
	private static final String AEGIS_STATE = "summy_threat:boss_aegis";
	private static final String BASTION_DISABLED = "summy_threat:boss_bastion_disabled_until";
	private static final String PRESSURE_ACTIVE = "pressure_active";
	private static final UUID PRESSURE_SPEED = UUID.fromString("6f5c1a2e-b055-4a0b-9d1e-000000000001");
	private static final double SEEK_RANGE = 24.0D;
	private static final Map<LivingEntity, Cast> CASTS = new HashMap<>();
	private static final Map<LivingEntity, Tether> TETHERS = new HashMap<>();
	private static final Map<LivingEntity, Chain> CHAINS = new HashMap<>();
	private static final Map<LivingEntity, Long> CARAPACES = new HashMap<>();
	private static final Map<LivingEntity, Long> ROARS = new HashMap<>();

	private record Cast(BossAbilityId ability, Vec3 origin, Vec3 direction, long start, long impact,
			double damage, LivingEntity target) {
	}

	private record Chain(LivingEntity previous, Vec3 previousPoint, Set<UUID> used, int step, long next,
			double damage) {
	}

	private record Tether(Map<LivingEntity, String> targets, long end) {
	}

	private BossCombat() {
	}

	public static boolean hasBossState(LivingEntity entity) {
		return entity.getPersistentData().contains(ABILITIES) || entity.getPersistentData().contains(RESISTANCE);
	}

	static boolean boss(LivingEntity entity) {
		return entity.level() instanceof ServerLevel && entity.isAlive()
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
			refreshPressure(entity, ensureAbilities(entity));
		} else {
			cancelCast(entity);
			setPressureSpeed(entity, 0);
		}
		if (ScalingState.enabled() && Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get()
				&& LegendaryResistance.isProtected(entity)) {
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
		if (ScalingState.enabled() && Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get()
				&& LegendaryResistance.isProtected(owner)
				&& !validResistance(owner.getPersistentData().getString(RESISTANCE))) {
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
		}
		long now = level.getGameTime();
		tickTether(owner, level, now);
		tickChain(owner, level, now);
		Long roarEnd = ROARS.get(owner);
		if (roarEnd != null && now < roarEnd) {
			showShell(owner, BossAbilityId.DOMINION_ROAR.id, "guard", BossAbilityId.DOMINION_ROAR.color,
					ThreatVisualEntity.ACTIVE, 0.78F, 0, 2);
		} else if (roarEnd != null) {
			ROARS.remove(owner);
			SkillVisuals.finish(owner, BossAbilityId.DOMINION_ROAR.id, "guard");
		}
		Long carapaceEnd = CARAPACES.get(owner);
		if (carapaceEnd != null) {
			if (now < carapaceEnd) {
				showShell(owner, "reactive_carapace", "cast", BossAbilityId.REACTIVE_CARAPACE.color,
						ThreatVisualEntity.ACTIVE,
						Math.min(1.0F, (carapaceEnd - now) / (float) Config.BOSS_CARAPACE_DURATION.get()), 0, 2);
			} else {
				CARAPACES.remove(owner);
				SkillVisuals.finish(owner, "reactive_carapace", "cast");
			}
		}
		Cast cast = CASTS.get(owner);
		if (cast != null) {
			if (now >= cast.impact) {
				CASTS.remove(owner);
				resolve(owner, level, cast);
			} else {
				showCast(owner, cast, now, ThreatVisualEntity.WARNING);
			}
			return;
		}
		CompoundTag data = owner.getPersistentData();
		CompoundTag state = data.getCompound(STATE);
		for (BossAbilityId ability : selected) {
			if (!ability.active() || !ability.ready(state, now)
					|| ability == BossAbilityId.GRAVITY_TETHER && TETHERS.containsKey(owner)
					|| ability == BossAbilityId.REACTIVE_CARAPACE && CARAPACES.containsKey(owner)
					|| ability == BossAbilityId.DOMINION_ROAR && ROARS.containsKey(owner)
					|| ability == BossAbilityId.CHAIN_PUNISHMENT && CHAINS.containsKey(owner)) {
				continue;
			}
			boolean roar = ability == BossAbilityId.DOMINION_ROAR;
			boolean chain = ability == BossAbilityId.CHAIN_PUNISHMENT;
			boolean ring = roar || ability == BossAbilityId.SUNDERING_RING || ability == BossAbilityId.GRAVITY_TETHER;
			boolean carapace = ability == BossAbilityId.REACTIVE_CARAPACE;
			LivingEntity target = target(level, owner, ring ? ability.radius : SEEK_RANGE, ring || carapace || chain);
			if (target == null) {
				continue;
			}
			var values = carapace || roar ? null : castValues(ability);
			Vec3 origin = switch (ability) {
				case VERDICT_RAY -> owner.getEyePosition();
				case SUNDERING_RING, GRAVITY_TETHER, REACTIVE_CARAPACE, DOMINION_ROAR, CHAIN_PUNISHMENT -> owner.position();
				default -> LegendaryActionCombat.groundProjection(target, 16.0D);
			};
			Vec3 direction = target.getBoundingBox().getCenter().subtract(origin).normalize();
			if (ability == BossAbilityId.VERDICT_RAY && (direction.lengthSqr() < 0.5D
					|| !LegendaryActionCombat.hasLineOfSight(owner, target))) {
				continue;
			}
			int windup = carapace ? Config.BOSS_CARAPACE_WINDUP.get()
					: roar ? Config.BOSS_ROAR_WINDUP.get() : values.windup().get();
			int cooldown = carapace ? Config.BOSS_CARAPACE_COOLDOWN.get()
					: roar ? Config.BOSS_ROAR_COOLDOWN.get() : values.cooldown().get();
			cast = new Cast(ability, origin, direction, now, now + windup, values == null ? 0 : values.damage().get(), target);
			ability.startCooldown(state, now, cooldown);
			data.put(STATE, state);
			if (cast.impact == now) {
				resolve(owner, level, cast);
			} else {
				CASTS.put(owner, cast);
				showCast(owner, cast, now, ThreatVisualEntity.WARNING);
			}
			return;
		}
	}

	private static LivingEntity target(ServerLevel level, LivingEntity owner, double range, boolean lineOfSight) {
		LivingEntity current = LeaderTargeting.currentTarget(owner);
		double rangeSq = range * range;
		if (current != null && current.level() == level && current.distanceToSqr(owner) <= rangeSq
				&& LeaderTargeting.isTarget(owner, current)
				&& (!lineOfSight || unobstructed(level, owner, owner.getBoundingBox().getCenter(), current))) {
			return current;
		}
		return level.getPlayers(player -> player.distanceToSqr(owner) <= rangeSq && LeaderTargeting.isTarget(owner, player)
				&& (!lineOfSight || unobstructed(level, owner, owner.getBoundingBox().getCenter(), player)))
				.stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
	}

	private static Config.BossCastValues castValues(BossAbilityId ability) {
		return switch (ability) {
			case VERDICT_RAY -> Config.BOSS_VERDICT_RAY;
			case COLLAPSE_MARK -> Config.BOSS_COLLAPSE_MARK;
			case SUNDERING_RING -> Config.BOSS_SUNDERING_RING;
			case GRAVITY_TETHER -> Config.BOSS_GRAVITY_TETHER;
			case CHAIN_PUNISHMENT -> Config.BOSS_CHAIN_PUNISHMENT;
			default -> throw new IllegalArgumentException(ability.id);
		};
	}

	private static BlockHitResult clipRay(LivingEntity owner, Cast cast) {
		Vec3 end = cast.origin.add(cast.direction.scale(cast.ability.radius));
		return owner.level().clip(new ClipContext(cast.origin, end,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
	}

	private static boolean unobstructed(ServerLevel level, LivingEntity owner, Vec3 center, LivingEntity target) {
		return level.clip(new ClipContext(center, target.getBoundingBox().getCenter(),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase) {
		Vec3 offset = cast.ability == BossAbilityId.VERDICT_RAY
				? clipRay(owner, cast).getLocation().subtract(cast.origin) : Vec3.ZERO;
		showCast(owner, cast, now, phase, offset);
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase, Vec3 offset) {
		float progress = (float) (now - cast.start) / Math.max(1L, cast.impact - cast.start);
		if (cast.ability == BossAbilityId.REACTIVE_CARAPACE) {
			showShell(owner, cast.ability.id, "cast", cast.ability.color, phase, Math.min(1.0F, progress), 0, 2);
			return;
		}
		if (cast.ability == BossAbilityId.CHAIN_PUNISHMENT) {
			if (cast.target.isAlive() && cast.target.level() == owner.level()) {
				showChainMarker(owner, cast.target, "aim", phase, progress);
			}
			return;
		}
		Vec3 visualOrigin = (cast.ability == BossAbilityId.GRAVITY_TETHER || cast.ability == BossAbilityId.DOMINION_ROAR)
				? LegendaryActionCombat.groundProjection(owner, 16.0D) : cast.origin;
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, cast.ability.id, cast.ability.color, "cast",
				ThreatVisualEntity.PRIMARY, phase, visualOrigin, (float) cast.ability.radius,
				Math.min(1.0F, progress), 1.0F, 0, offset, phase == ThreatVisualEntity.IMPACT ? 5 : 2);
	}

	private static void resolve(LivingEntity owner, ServerLevel level, Cast cast) {
		if (cast.ability == BossAbilityId.REACTIVE_CARAPACE) {
			CARAPACES.put(owner, cast.impact + Config.BOSS_CARAPACE_DURATION.get());
			showShell(owner, cast.ability.id, "cast", cast.ability.color, ThreatVisualEntity.ACTIVE, 1, 0, 2);
			return;
		}
		if (cast.ability == BossAbilityId.CHAIN_PUNISHMENT) {
			SkillVisuals.finish(owner, cast.ability.id, "aim");
			var first = cast.target;
			if (first.level() == level && LeaderTargeting.isTarget(owner, first)
					&& first.distanceToSqr(owner) <= SEEK_RANGE * SEEK_RANGE
					&& unobstructed(level, owner, owner.getBoundingBox().getCenter(), first)) {
				resolveChainStep(owner, level, cast.impact, owner.getBoundingBox().getCenter(), first,
						new HashSet<>(), 0, cast.damage);
			}
			return;
		}
		if (cast.ability == BossAbilityId.DOMINION_ROAR) {
			resolveRoar(owner, level, cast);
			return;
		}
		boolean ray = cast.ability == BossAbilityId.VERDICT_RAY;
		boolean ring = cast.ability == BossAbilityId.SUNDERING_RING;
		boolean tether = cast.ability == BossAbilityId.GRAVITY_TETHER;
		Map<LivingEntity, String> pulled = tether ? new HashMap<>() : Map.of();
		BlockHitResult block = ray ? clipRay(owner, cast) : null;
		Vec3 center = tether ? owner.position() : cast.origin;
		Vec3 end = block != null ? block.getLocation() : center;
		showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT, end.subtract(center));
		if (block != null && block.getType() == HitResult.Type.BLOCK) {
			SkillVisuals.rayBlockBurst(level, end.relative(block.getDirection(), 0.08D));
		}
		AABB area = new AABB(center, end).inflate(ray ? 0.75D : cast.ability.radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				entity -> LeaderTargeting.isTarget(owner, entity))) {
			if (!owner.isAlive() || !abilitiesEnabled()) {
				return;
			}
			boolean inRange = ray ? BossCombatRules.inRay(target.getBoundingBox().getCenter(), cast.origin, end)
					: target.position().distanceToSqr(center) <= cast.ability.radius * cast.ability.radius;
			if (inRange && (!(ring || tether)
					|| unobstructed(level, owner, center.add(0, owner.getBbHeight() * 0.5D, 0), target))) {
				boolean hit = LegendaryActionCombat.hitBossAbility(owner, target, cast.ability.id,
						ray || ring || tether ? LegendaryActionCombat.DamageKind.INDIRECT_MAGIC : LegendaryActionCombat.DamageKind.MOB_ATTACK,
						cast.damage);
				if (ring && hit && target.isAlive() && owner.isAlive() && abilitiesEnabled()) {
					LegendaryActionCombat.push(target, cast.origin, Config.BOSS_SUNDERING_PUSH.get(),
							Config.BOSS_SUNDERING_LIFT.get(), cast.ability.id, level.getGameTime() + 20);
				}
				if (tether && hit && target.isAlive() && canPull(target)) {
					pulled.put(target, "target_" + target.getId());
				}
			}
		}
		if (!pulled.isEmpty() && owner.isAlive() && abilitiesEnabled()) {
			TETHERS.put(owner, new Tether(pulled, cast.impact + Config.BOSS_TETHER_DURATION.get()));
			tickTether(owner, level, cast.impact);
		}
	}

	private static void resolveRoar(LivingEntity owner, ServerLevel level, Cast cast) {
		var ability = cast.ability;
		Vec3 center = owner.getBoundingBox().getCenter();
		ROARS.put(owner, cast.impact + Config.BOSS_ROAR_DURATION.get());
		showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT);
		for (LivingEntity other : LeaderTargeting.offensiveTargets(owner, ability.radius)) {
			if (unobstructed(level, owner, center, other)) {
				LegendaryActionCombat.push(other, owner.position(), Config.BOSS_ROAR_PUSH.get(), 0,
						ability.id, level.getGameTime() + 20);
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
			Set<UUID> used, int step, double damage) {
		var ability = BossAbilityId.CHAIN_PUNISHMENT;
		Vec3 to = target.getBoundingBox().getCenter();
		used.add(target.getUUID());
		String slot = "step_" + step;
		showChainMarker(owner, target, "marker_" + step, ThreatVisualEntity.IMPACT, 1);
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, ability.id, ability.color, slot, ThreatVisualEntity.BEAM,
				ThreatVisualEntity.IMPACT, from, 0.26F, 1, 1, 0, to.subtract(from), 10);
		LegendaryActionCombat.hitBossAbility(owner, target, ability.id,
				LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, damage);
		// 已选中的一跳即消耗，即使伤害被拦截也继续以上一目标为起点。
		if (step < 3 && owner.isAlive() && abilitiesEnabled() && CHAINS.get(owner) == null) {
			CHAINS.put(owner, new Chain(target, to, used, step + 1,
					now + Config.BOSS_CHAIN_STEP.get(), damage * Config.BOSS_CHAIN_DECAY.get()));
		}
	}

	private static void tickChain(LivingEntity owner, ServerLevel level, long now) {
		Chain chain = CHAINS.get(owner);
		if (chain == null || now < chain.next) {
			return;
		}
		CHAINS.remove(owner);
		var ability = BossAbilityId.CHAIN_PUNISHMENT;
		Vec3 from = chain.previous.isAlive() && chain.previous.level() == level
				? chain.previous.getBoundingBox().getCenter() : chain.previousPoint;
		var next = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(ability.radius),
				other -> LeaderTargeting.isTarget(owner, other) && !chain.used.contains(other.getUUID())
						&& other.getBoundingBox().getCenter().distanceToSqr(from) <= ability.radius * ability.radius
						&& unobstructed(level, owner, from, other)).stream()
				.min(Comparator.comparingDouble((LivingEntity other) -> other.getBoundingBox().getCenter().distanceToSqr(from))
						.thenComparingInt(LivingEntity::getId)).orElse(null);
		if (next != null) {
			resolveChainStep(owner, level, now, from, next, chain.used, chain.step, chain.damage);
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
					|| target.distanceToSqr(owner) > ability.radius * ability.radius
					|| !unobstructed(level, owner, origin, target)) {
				SkillVisuals.finish(owner, ability.id, entry.getValue());
				return true;
			}
			LegendaryActionCombat.pull(target, owner.position(), Config.BOSS_TETHER_PULL.get(), ability.id, tether.end, false);
			SkillVisuals.show(owner, ThreatVisualEntity.BOSS, ability.id, ability.color, entry.getValue(),
					ThreatVisualEntity.BEAM, ThreatVisualEntity.ACTIVE, origin, 0.24F, 1, 1, 0,
					target.getBoundingBox().getCenter().subtract(origin), 2);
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
			if (entity.level().getGameTime() < CARAPACES.getOrDefault(entity, 0L)) {
				double carapace = Config.BOSS_CARAPACE_REDUCTION.get();
				spell &= regular >= carapace;
				regular = Math.max(regular, carapace);
			}
			if (entity.level().getGameTime() < ROARS.getOrDefault(entity, 0L)) {
				double roar = Config.BOSS_ROAR_REDUCTION.get();
				spell &= regular >= roar;
				regular = Math.max(regular, roar);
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
		float reduced = BossCombatRules.damageAfterDefense(amount, entity.getMaxHealth(), regular,
				Config.BOSS_COMBINED_REDUCTION_CAP.get(), Config.BOSS_FRACTURE_THRESHOLD.get(),
				fracture ? Config.BOSS_FRACTURE_REDUCTION.get() : 0.0D, upgrade);
		float withoutFracture = BossCombatRules.damageAfterDefense(amount, entity.getMaxHealth(), regular,
				Config.BOSS_COMBINED_REDUCTION_CAP.get(), 0, 0, upgrade);
		LegendaryDamageSettlement.bossDefenseFeedback(entity, source, spell && reduced < amount, reduced < withoutFracture);
		return reduced;
	}

	public static boolean tracksDefense(LivingEntity entity, DamageSource source) {
		if (!Config.SPEC.isLoaded() || !ScalingState.enabled() || !hasBossState(entity) || !boss(entity)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		var data = entity.getPersistentData();
		String upgrade = data.getString(RESISTANCE);
		return (upgradesEnabled(entity) && (BASTION.equals(upgrade) || FRACTURE.equals(upgrade) || TEMPO.equals(upgrade)
					|| AEGIS.equals(upgrade) && source.is(DamageTypeTags.IS_PROJECTILE)))
				|| (abilitiesEnabled() && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))
					&& data.getString(ABILITIES).contains(BossAbilityId.SPELL_EATER.id));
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

	private static void showShell(LivingEntity owner, String id, String slot, int color, byte phase,
			float intensity, int flags, int lifetime) {
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, id, color, slot, ThreatVisualEntity.AURA, phase,
				owner.position(), owner.getBbWidth(),
				1, intensity, flags, new Vec3(0, owner.getBbHeight() + 0.32D, 0), lifetime);
	}

	private static boolean upgradesEnabled(LivingEntity entity) {
		return Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get() && LegendaryResistance.isProtected(entity);
	}

	public static boolean tracksBastion(LivingEntity entity) {
		return BASTION.equals(entity.getPersistentData().getString(RESISTANCE))
				&& boss(entity) && Config.SPEC.isLoaded() && ScalingState.enabled() && upgradesEnabled(entity);
	}

	public static void onSettledDamage(LivingEntity entity, DamageSource source, boolean spell, boolean fracture, boolean aegis) {
		if (tracksBastion(entity) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& source.getEntity() instanceof LivingEntity attacker && attacker == source.getDirectEntity()
				&& attacker.distanceToSqr(entity) <= 36.0D && ThreatHitContext.current(entity, source) == null
				&& (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
					|| source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
			entity.getPersistentData().putLong(BASTION_DISABLED,
					entity.level().getGameTime() + Config.BOSS_BASTION_DISABLE.get());
		}
		if (!boss(entity) || !ScalingState.enabled()) {
			return;
		}
		if (spell && abilitiesEnabled()) {
			showShell(entity, "spell_eater", "hit", BossAbilityId.SPELL_EATER.color, ThreatVisualEntity.IMPACT, 1, 0, 8);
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

	private static void setSpeed(LivingEntity owner, UUID id, String name, double amount) {
		var speed = owner.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		var current = speed.getModifier(id);
		if (current != null && (amount == 0.0D || current.getAmount() != amount)) {
			speed.removeModifier(id);
			current = null;
		}
		if (amount > 0.0D && current == null) {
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
			if (selected != null && (selected.isEmpty() || selected.size() == 3
					|| data.getCompound(STATE).getBoolean("partial_selection"))) {
				return selected;
			}
			SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的常规能力标签异常，重新抽取", owner.getUUID());
		}
		return rollAbilities(owner);
	}

	static List<BossAbilityId> rollAbilities(LivingEntity owner) {
		var pool = new ArrayList<>(List.of(BossAbilityId.values()));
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
		setAbilities(owner, selected);
		if (!selected.isEmpty() && selected.size() < 3) {
			var state = new CompoundTag();
			state.putBoolean("partial_selection", true);
			owner.getPersistentData().put(STATE, state);
		}
		return selected;
	}

	private static double weight(BossAbilityId ability) {
		return switch (ability) {
			case VERDICT_RAY -> Config.BOSS_VERDICT_RAY.weight().get();
			case COLLAPSE_MARK -> Config.BOSS_COLLAPSE_MARK.weight().get();
			case SPELL_EATER -> Config.BOSS_SPELL_EATER_WEIGHT.get();
			case SUNDERING_RING -> Config.BOSS_SUNDERING_RING.weight().get();
			case UNYIELDING_PRESSURE -> Config.BOSS_PRESSURE_WEIGHT.get();
			case GRAVITY_TETHER -> Config.BOSS_GRAVITY_TETHER.weight().get();
			case REACTIVE_CARAPACE -> Config.BOSS_CARAPACE_WEIGHT.get();
			case CHAIN_PUNISHMENT -> Config.BOSS_CHAIN_PUNISHMENT.weight().get();
			case DOMINION_ROAR -> Config.BOSS_ROAR_WEIGHT.get();
		};
	}

	static void setAbilities(LivingEntity owner, List<BossAbilityId> selected) {
		cancelCast(owner);
		setPressureSpeed(owner, 0);
		owner.getPersistentData().remove(STATE);
		owner.getPersistentData().putString(ABILITIES, String.join(",", selected.stream().map(ability -> ability.id).toList()));
	}

	private static void ensureResistance(LivingEntity owner) {
		String selected = owner.getPersistentData().getString(RESISTANCE);
		if (!validResistance(selected)) {
			if (owner.getPersistentData().contains(RESISTANCE)) {
				SummyThreat.LOGGER.warn("[Summy Threat] Boss {} 的传奇抗性标签异常，重新抽取", owner.getUUID());
			}
			rollResistance(owner);
		}
	}

	static boolean validResistance(String id) {
		return BASE.equals(id) || FRACTURE.equals(id) || BASTION.equals(id) || AEGIS.equals(id) || TEMPO.equals(id);
	}

	static String rollResistance(LivingEntity owner) {
		double basic = Config.BOSS_RESISTANCE_BASE_WEIGHT.get();
		double fracture = Config.BOSS_FRACTURE_GUARD_WEIGHT.get();
		double bastion = Config.BOSS_BASTION_WEIGHT.get();
		double aegis = Config.BOSS_AEGIS_WEIGHT.get();
		double tempo = Config.BOSS_TEMPO_WEIGHT.get();
		double pick = owner.getRandom().nextDouble() * (basic + fracture + bastion + aegis + tempo);
		String selected = BASE;
		if ((pick -= basic) >= 0 && (pick -= fracture) < 0) {
			selected = FRACTURE;
		} else if (pick >= 0 && (pick -= bastion) < 0) {
			selected = BASTION;
		} else if (pick >= 0 && (pick -= aegis) < 0) {
			selected = AEGIS;
		} else if (pick >= 0 && tempo > 0) {
			selected = TEMPO;
		}
		setResistance(owner, selected);
		return selected;
	}

	static void setResistance(LivingEntity owner, String id) {
		SkillVisuals.clear(owner, owner.getPersistentData().getString(RESISTANCE));
		owner.getPersistentData().putString(RESISTANCE, id == null ? BASE : id);
		owner.getPersistentData().remove(BASTION_DISABLED);
		owner.getPersistentData().remove(AEGIS_STATE);
		owner.getPersistentData().remove(TEMPO_STATE);
		setSpeed(owner, TEMPO_SPEED, "Summy Threat 连势壁垒", 0);
	}

	private static void cancelCast(LivingEntity owner) {
		CASTS.remove(owner);
		TETHERS.remove(owner);
		CARAPACES.remove(owner);
		ROARS.remove(owner);
		CHAINS.remove(owner);
		for (BossAbilityId ability : BossAbilityId.values()) {
			SkillVisuals.clear(owner, ability.id);
		}
	}

	private static void clear(LivingEntity owner) {
		cancelCast(owner);
		setPressureSpeed(owner, 0);
		owner.getPersistentData().remove(ABILITIES);
		owner.getPersistentData().remove(STATE);
		SkillVisuals.clear(owner, owner.getPersistentData().getString(RESISTANCE));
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
	}
}
