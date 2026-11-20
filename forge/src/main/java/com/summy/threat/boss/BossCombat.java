package com.summy.threat.boss;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.leader.LeaderTargeting;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.legendary.LegendaryActionCombat;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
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
import java.util.List;
import java.util.Map;

/** Boss 常规能力与传奇抗性的首批运行时。绝对冷却存档，进行中的施法随实体离开清理。 */
public final class BossCombat {
	static final String ABILITIES = "summy_threat:boss_abilities";
	static final String STATE = "summy_threat:boss_ability_state";
	static final String RESISTANCE = "summy_threat:legendary_resistance_upgrade";
	private static final String BASE = "legendary_resistance";
	private static final String FRACTURE = "fracture_guard";
	private static final double SEEK_RANGE = 24.0D;
	private static final Map<LivingEntity, Cast> CASTS = new HashMap<>();

	private record Cast(BossAbilityId ability, Vec3 origin, Vec3 direction, long start, long impact,
			double damage) {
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
			ensureAbilities(entity);
		} else {
			cancelCast(entity);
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
		if (!abilitiesEnabled()) {
			cancelCast(owner);
			return;
		}
		List<BossAbilityId> selected = ensureAbilities(owner);
		long now = level.getGameTime();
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
			if (ability == BossAbilityId.SPELL_EATER || !ability.ready(state, now)) {
				continue;
			}
			LivingEntity target = target(level, owner);
			if (target == null) {
				return;
			}
			var values = ability == BossAbilityId.VERDICT_RAY ? Config.BOSS_VERDICT_RAY : Config.BOSS_COLLAPSE_MARK;
			Vec3 origin = ability == BossAbilityId.VERDICT_RAY ? owner.getEyePosition()
					: LegendaryActionCombat.groundProjection(target, 16.0D);
			Vec3 direction = target.getBoundingBox().getCenter().subtract(origin).normalize();
			if (ability == BossAbilityId.VERDICT_RAY && (direction.lengthSqr() < 0.5D
					|| !LegendaryActionCombat.hasLineOfSight(owner, target))) {
				continue;
			}
			cast = new Cast(ability, origin, direction, now, now + values.windup().get(), values.damage().get());
			ability.startCooldown(state, now, values.cooldown().get());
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

	private static LivingEntity target(ServerLevel level, LivingEntity owner) {
		LivingEntity current = LeaderTargeting.currentTarget(owner);
		double rangeSq = SEEK_RANGE * SEEK_RANGE;
		if (current != null && current.level() == level && current.distanceToSqr(owner) <= rangeSq
				&& LeaderTargeting.isTarget(owner, current)) {
			return current;
		}
		return level.getPlayers(player -> player.distanceToSqr(owner) <= rangeSq && LeaderTargeting.isTarget(owner, player))
				.stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
	}

	private static Vec3 rayEnd(LivingEntity owner, Cast cast) {
		Vec3 end = cast.origin.add(cast.direction.scale(cast.ability.radius));
		return owner.level().clip(new ClipContext(cast.origin, end,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation();
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase) {
		Vec3 offset = cast.ability == BossAbilityId.VERDICT_RAY ? rayEnd(owner, cast).subtract(cast.origin) : Vec3.ZERO;
		showCast(owner, cast, now, phase, offset);
	}

	private static void showCast(LivingEntity owner, Cast cast, long now, byte phase, Vec3 offset) {
		float progress = (float) (now - cast.start) / Math.max(1L, cast.impact - cast.start);
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, cast.ability.id, cast.ability.color, "cast",
				ThreatVisualEntity.PRIMARY, phase, cast.origin, (float) cast.ability.radius,
				Math.min(1.0F, progress), 1.0F, 0, offset, phase == ThreatVisualEntity.IMPACT ? 5 : 2);
	}

	private static void resolve(LivingEntity owner, ServerLevel level, Cast cast) {
		boolean ray = cast.ability == BossAbilityId.VERDICT_RAY;
		Vec3 end = ray ? rayEnd(owner, cast) : cast.origin;
		showCast(owner, cast, cast.impact, ThreatVisualEntity.IMPACT, end.subtract(cast.origin));
		AABB area = new AABB(cast.origin, end).inflate(ray ? 0.75D : cast.ability.radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
				entity -> LeaderTargeting.isTarget(owner, entity))) {
			if (!owner.isAlive() || !abilitiesEnabled()) {
				return;
			}
			boolean inRange = ray ? BossCombatRules.inRay(target.getBoundingBox().getCenter(), cast.origin, end)
					: target.position().distanceToSqr(cast.origin) <= cast.ability.radius * cast.ability.radius;
			if (inRange) {
				LegendaryActionCombat.hitBossAbility(owner, target, cast.ability.id,
						ray ? LegendaryActionCombat.DamageKind.INDIRECT_MAGIC : LegendaryActionCombat.DamageKind.MOB_ATTACK,
						cast.damage);
			}
		}
	}

	public static float reduceDamage(LivingEntity entity, DamageSource source, float amount) {
		if (amount <= 0.0F || !Config.SPEC.isLoaded() || !ScalingState.enabled() || !hasBossState(entity) || !boss(entity)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return amount;
		}
		var data = entity.getPersistentData();
		List<BossAbilityId> selected = BossAbilityId.decode(data.getString(ABILITIES));
		boolean eater = abilitiesEnabled() && selected != null && selected.contains(BossAbilityId.SPELL_EATER)
				&& (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC));
		boolean fracture = Config.BOSS_RESISTANCE_UPGRADES_ENABLED.get() && LegendaryResistance.isProtected(entity)
				&& FRACTURE.equals(data.getString(RESISTANCE));
		if (!eater && !fracture) {
			return amount;
		}
		return BossCombatRules.damageAfterDefense(amount, entity.getMaxHealth(),
				eater ? Config.BOSS_SPELL_EATER_REDUCTION.get() : 0.0D, Config.BOSS_COMBINED_REDUCTION_CAP.get(),
				Config.BOSS_FRACTURE_THRESHOLD.get(), fracture ? Config.BOSS_FRACTURE_REDUCTION.get() : 0.0D);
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
		};
	}

	static void setAbilities(LivingEntity owner, List<BossAbilityId> selected) {
		cancelCast(owner);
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
		return BASE.equals(id) || FRACTURE.equals(id);
	}

	static String rollResistance(LivingEntity owner) {
		double basic = Config.BOSS_RESISTANCE_BASE_WEIGHT.get();
		double upgrade = Config.BOSS_FRACTURE_GUARD_WEIGHT.get();
		String selected = upgrade > 0.0D && owner.getRandom().nextDouble() * (basic + upgrade) >= basic ? FRACTURE : BASE;
		setResistance(owner, selected);
		return selected;
	}

	static void setResistance(LivingEntity owner, String id) {
		owner.getPersistentData().putString(RESISTANCE, id == null ? BASE : id);
	}

	private static void cancelCast(LivingEntity owner) {
		CASTS.remove(owner);
		for (BossAbilityId ability : BossAbilityId.values()) {
			if (ability != BossAbilityId.SPELL_EATER) {
				SkillVisuals.clear(owner, ability.id);
			}
		}
	}

	private static void clear(LivingEntity owner) {
		cancelCast(owner);
		owner.getPersistentData().remove(ABILITIES);
		owner.getPersistentData().remove(STATE);
		owner.getPersistentData().remove(RESISTANCE);
	}

	@SubscribeEvent
	public static void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity living) {
			// 代理由 SkillVisuals 在区块遍历完成后清理。绝对冷却随实体保存。
			CASTS.remove(living);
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
	}
}
