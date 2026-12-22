package com.summy.threat.boss;

import com.summy.threat.Config;
import com.summy.threat.scaling.ScriptedSkillParameters;
import com.summy.threat.scaling.ScriptedSkillRules;
import com.summy.threat.combat.MagicResistance;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.leader.LeaderTargeting;
import com.summy.threat.combat.SkillHostility;
import com.summy.threat.legendary.BossDefenseVisualState;
import com.summy.threat.legendary.DragonBossPolicy;
import com.summy.threat.legendary.LegendaryActionCombat;
import com.summy.threat.legendary.LegendaryBossProfileResolver;
import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.summy.threat.boss.BossResistanceUpgradeConfig.*;

/** 百分比减伤只预读状态；触发、消耗和反馈在实际扣血结算后提交。 */
public final class BossResistanceUpgrades {
	private static final String STATE = "summy_threat:boss_legendary_resistance_state";
	private static final int SCHEMA = 1;
	private static final String DRAGONHEART = "dragonheart_ignition";
	private static final String CROWN = "crown_of_decay";
	private static final String RESONANCE = "deepdark_resonance";
	private static final String SCALES = ThreatVisualEntity.DRAGON_SCALES;
	private static final String ADAPTIVE = "adaptive_hide";
	private static final String AFTERGLOW = "afterglow_renewal";
	private static final String WARD = "warding_charges";
	private static final String RENEWAL = "renewal_charges";
	private static final String PHOENIX = "phoenix_ember";
	private static final String BLADEBREAK = "bladebreak_carapace";
	private static final List<String> IDS = List.of(DRAGONHEART, CROWN, RESONANCE, SCALES, ADAPTIVE, AFTERGLOW,
			WARD, RENEWAL, PHOENIX, BLADEBREAK);
	private static final String ACTIVE_UNTIL = "active_until";
	private static final String READY_AT = "ready_at";
	private static final String LAST_HIT = "last_hit";
	private static final int ACTIVE = 1, CONSUMED = 1 << 6, LINKED = (1 << 7) | (1 << 9), REDUCING = 1 << 8;
	private static final int HIT_SPACING = 10;
	private static final double NEAR = 6.0D;
	private static final Set<String> CATEGORIES = Set.of("melee", "projectile", "magic", "explosion", "other");

	private BossResistanceUpgrades() {
	}

	static List<String> ids() {
		return IDS;
	}

	static boolean known(String id) {
		return id != null && IDS.contains(id);
	}

	static boolean supports(String id, LivingEntity owner) {
		return switch (id) {
			case DRAGONHEART -> LegendaryBossProfileResolver.resolve(owner).enderDragonBoss();
			case CROWN -> LegendaryBossProfileResolver.resolve(owner).witherBoss();
			case RESONANCE -> LegendaryBossProfileResolver.resolve(owner).wardenBoss();
			case SCALES -> LegendaryBossProfileResolver.resolve(owner).dragonFamily();
			default -> known(id);
		};
	}

	static double weight(String id) {
		double exclusive = exclusiveWeight.get();
		return switch (id) {
			case DRAGONHEART -> exclusive * dragonheart.weight().get();
			case CROWN -> exclusive * crown.weight().get();
			case RESONANCE -> exclusive * resonance.weight().get();
			case SCALES -> exclusive * scales.weight().get();
			case ADAPTIVE -> adaptive.weight().get();
			case AFTERGLOW -> afterglow.weight().get();
			case WARD -> ward.weight().get();
			case RENEWAL -> renewal.weight().get();
			case PHOENIX -> phoenix.weight().get();
			case BLADEBREAK -> bladebreak.weight().get();
			default -> 0;
		};
	}

	static boolean validState(LivingEntity owner, String id) {
		var data = owner.getPersistentData();
		if (!data.contains(STATE)) {
			return true;
		}
		var state = data.getCompound(STATE);
		if (state.getInt("schema") != SCHEMA || !id.equals(state.getString("id"))) {
			return false;
		}
		for (String key : List.of(ACTIVE_UNTIL, READY_AT, LAST_HIT, "restore_at", "last_periodic", "scan_at",
				"renewal_start", "renewal_end")) {
			if (state.contains(key) && (!state.contains(key, Tag.TAG_LONG) || state.getLong(key) < 0)) {
				return false;
			}
		}
		return switch (id) {
			case DRAGONHEART -> validCount(state, "thresholds", 3);
			case CROWN -> validCount(state, "withered", Integer.MAX_VALUE)
					&& validSavedTargets(state, "attackers", true);
			case RESONANCE -> validHits(state) && validSavedTargets(state, "slows", false);
			case ADAPTIVE -> state.contains("category") == state.contains("count")
					&& state.contains("category") == state.contains(LAST_HIT)
					&& (!state.contains("category") || CATEGORIES.contains(state.getString("category"))
						&& state.contains("count", Tag.TAG_INT) && state.getInt("count") >= 1
						&& state.getInt("count") <= 3);
			case WARD, RENEWAL -> validCount(state, "charges", 64);
			case AFTERGLOW -> state.contains("renewal_start") == state.contains("renewal_end")
					&& state.getLong("renewal_start") <= state.getLong("renewal_end")
					&& validCount(state, "pulse", 600) && (!state.contains("healed")
					|| state.contains("healed", Tag.TAG_DOUBLE) && Double.isFinite(state.getDouble("healed"))
						&& state.getDouble("healed") >= 0 && state.getDouble("healed") <= 100);
			case PHOENIX -> !state.contains("used") || state.contains("used", Tag.TAG_BYTE);
			case BLADEBREAK -> validSavedTargets(state, "slows", false);
			case SCALES -> true;
			default -> false;
		};
	}

	private static boolean validCount(CompoundTag state, String key, int maximum) {
		return !state.contains(key) || state.contains(key, Tag.TAG_INT)
				&& state.getInt(key) >= 0 && state.getInt(key) <= maximum;
	}

	private static boolean validHits(CompoundTag state) {
		if (!state.contains("hits")) {
			return true;
		}
		if (!state.contains("hits", Tag.TAG_LONG_ARRAY)) {
			return false;
		}
		long[] hits = state.getLongArray("hits");
		if (hits.length > 64 || hits.length > 0 && hits[0] < 0) {
			return false;
		}
		for (int i = 1; i < hits.length; i++) {
			if (hits[i] - hits[i - 1] < HIT_SPACING) {
				return false;
			}
		}
		return true;
	}

	private static boolean validSavedTargets(CompoundTag state, String key, boolean crown) {
		if (!state.contains(key)) {
			return true;
		}
		if (!state.contains(key, Tag.TAG_COMPOUND)) {
			return false;
		}
		var targets = state.getCompound(key);
		for (String target : targets.getAllKeys()) {
			try {
				UUID.fromString(target);
			} catch (IllegalArgumentException ignored) {
				return false;
			}
			if (crown) {
				var attacker = targets.getCompound(target);
				if (!attacker.contains(READY_AT, Tag.TAG_LONG) || attacker.getLong(READY_AT) < 0
						|| !attacker.contains("withered", Tag.TAG_BYTE)) {
					return false;
				}
			} else if (!targets.contains(target, Tag.TAG_LONG) || targets.getLong(target) < 0) {
				return false;
			}
		}
		return true;
	}

	static boolean needsSettlement(String id) {
		return known(id);
	}

	/** 末影龙使用原版飞行位移，由 Mixin 在服务端读取同一龙心窗口。 */
	public static double dragonFlightMultiplier(LivingEntity owner) {
		return enabled(owner, DRAGONHEART) && owner.level().getGameTime() < readState(owner).getLong(ACTIVE_UNTIL)
				? dragonheart.speed().get() : 1.0D;
	}

	static double reduction(LivingEntity owner, DamageSource source, String id) {
		if (!eligibleSource(source)) {
			return 0;
		}
		var state = readState(owner);
		long now = owner.level().getGameTime();
		boolean active = now < state.getLong(ACTIVE_UNTIL);
		return switch (id) {
			case DRAGONHEART -> active ? dragonheart.reduction().get() : 0;
			case RESONANCE -> active ? resonance.reduction().get() : 0;
			case RENEWAL -> active ? renewal.reduction().get() : 0;
			case PHOENIX -> active ? phoenix.reduction().get() : 0;
			case CROWN -> crownReduction(state.getInt("withered"));
			case SCALES -> physical(owner, source) ? scales.reduction().get() : 0;
			case BLADEBREAK -> closeMelee(owner, source, NEAR) ? bladebreak.reduction().get() : 0;
			case ADAPTIVE -> switch (previousAdaptiveHits(state, category(owner, source), now)) {
				case 1 -> adaptive.second().get();
				case 2, 3 -> adaptive.third().get();
				default -> 0;
			};
			default -> 0;
		};
	}

	static float previewWard(LivingEntity owner, DamageSource source, float amount, int reserved) {
		if (amount <= 0 || !eligibleSource(source) || !enabled(owner, WARD)) {
			return amount;
		}
		var state = readState(owner);
		long now = owner.level().getGameTime();
		if (periodic(source) && state.contains("last_periodic") && now - state.getLong("last_periodic") < HIT_SPACING) {
			return amount;
		}
		return charges(state, now, ward.charges()).count() > reserved
				? Math.max(0.0F, amount - healthPercent(owner, ward.absorb().get())) : amount;
	}

	static boolean preventDeath(LivingEntity owner, DamageSource source) {
		if (owner.getHealth() > 0 || !eligibleSource(source) || !enabled(owner, PHOENIX)) {
			return false;
		}
		var state = readState(owner);
		if (state.getBoolean("used")) {
			return false;
		}
		long now = owner.level().getGameTime();
		state.putBoolean("used", true);
		state.putLong(ACTIVE_UNTIL, now + phoenix.duration().get());
		saveState(owner, PHOENIX, state);

		owner.setHealth(1.0F);
		owner.heal(healthPercent(owner, phoenix.heal().get()));
		if (source.getEntity() instanceof LivingEntity attacker && attacker.isAlive() && attacker != owner
				&& attacker.level() == owner.level() && attacker.distanceToSqr(owner) <= NEAR * NEAR) {
			LegendaryActionCombat.push(attacker, owner.position(), phoenix.push().get(), 0,
					PHOENIX, now + 2);
		}
		shell(owner, PHOENIX, "hit", ThreatVisualEntity.IMPACT, 1, ACTIVE | CONSUMED | REDUCING, 12);
		Vec3 ground = LegendaryActionCombat.groundProjection(owner, 16);
		visual(owner, PHOENIX, "rune", ThreatVisualEntity.MARKER, ThreatVisualEntity.IMPACT, ground,
				Math.max(2.4F, owner.getBbWidth()), 0, 1, CONSUMED, Vec3.ZERO, 20);
		if (owner.level() instanceof ServerLevel level) {
			level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
					SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 0.9F, 0.55F);
			level.sendParticles(ParticleTypes.FLAME, owner.getX(), owner.getY() + owner.getBbHeight() * 0.45D,
					owner.getZ(), 16, owner.getBbWidth() * 0.35D, owner.getBbHeight() * 0.3D,
					owner.getBbWidth() * 0.35D, 0.04D);
		}
		return true;
	}

	static void settled(LivingEntity owner, DamageSource source, String id, float healthBefore, boolean wardSpent) {
		if (!owner.isAlive() || !eligibleSource(source) || !known(id)) {
			return;
		}
		long now = owner.level().getGameTime();
		var state = readState(owner);
		switch (id) {
			case DRAGONHEART -> ignite(owner, state, now, healthBefore);
			case CROWN -> qualifyCrownAttacker(owner, source, state, now);
			case RESONANCE -> resonate(owner, state, now);
			case SCALES -> {
				if (physical(owner, source) && scales.reduction().get() > 0) {
					shell(owner, id, "hit", ThreatVisualEntity.IMPACT, 1, REDUCING, 8);
				}
			}
			case ADAPTIVE -> adapt(owner, source, state, now);
			case AFTERGLOW -> {
				// 守卫者的撤离窗口单独调节，原生攻击吸血仍由原模组结算。
				long start = now + afterglow.idleTicks(owner);
				state.putLong("renewal_start", start);
				state.putLong("renewal_end", start + afterglow.duration().get());
				state.remove("pulse");
				state.remove("healed");
				saveState(owner, id, state);
				SkillVisuals.clear(owner, id);
			}
			case WARD -> {
				if (wardSpent) {
					spendWard(owner, source, state, now);
				}
			}
			case RENEWAL -> renew(owner, state, now, healthBefore);
			case BLADEBREAK -> {
				if (closeMelee(owner, source, NEAR) && source.getEntity() instanceof LivingEntity attacker
						&& canDebuff(owner, attacker)) {
					long deadline = now + bladebreak.slowDuration().get();
					putSlow(state, attacker, deadline);
					saveState(owner, id, state);
					BossResistanceSlows.apply(owner, attacker, bladebreak.slow().get(), deadline);
					Vec3 direction = attacker.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
					visual(owner, id, "hit", ThreatVisualEntity.AURA, ThreatVisualEntity.IMPACT, owner.position(),
							owner.getBbWidth(), (now % 1024L) / 1024.0F, 1, REDUCING,
							new Vec3(direction.x, owner.getBbHeight() + 0.32D, direction.z), 8);
					showBladeMarker(owner, attacker);
				}
			}
			default -> { }
		}
	}

	static void tick(LivingEntity owner, String id, boolean enabled) {
		if (!known(id)) {
			return;
		}
		if (!enabled) {
			removeTemporary(owner, id);
			return;
		}
		var state = readState(owner);
		long now = owner.level().getGameTime();
		boolean active = now < state.getLong(ACTIVE_UNTIL);
		switch (id) {
			case DRAGONHEART -> {
				if (active) {
					showHeart(owner, state, now);
				} else {
					SkillVisuals.clear(owner, id, "guard");
				}
			}
			case CROWN -> {
				if (now >= state.getLong("scan_at") && state.contains("attackers")) {
					scanCrown(owner, state, now);
				}
				int count = state.getInt("withered");
				if (count > 0) {
					shell(owner, id, "guard", ThreatVisualEntity.ACTIVE, 0.31F + 0.2F * Math.min(3, count),
							levels(Math.min(3, count)) | REDUCING, 2);
				}
			}
			case RESONANCE -> {
				long[] hits = state.getLongArray("hits");
				if (hits.length > 0 && now - hits[0] >= resonance.window().get()) {
					hits = currentResonanceHits(hits, now);
					state.putLongArray("hits", hits);
					saveState(owner, id, state);
				}
				if (active || hits.length > 0) {
					float intensity = active ? 1 : 0.35F + 0.55F * hits.length / Math.max(1, resonance.stacks().get());
					shell(owner, id, "guard", ThreatVisualEntity.ACTIVE, Math.min(1.0F, intensity),
							active ? ACTIVE | REDUCING : levels(hits.length), 2);
					// 旧 flags 只有四位层数。直接传有效命中刻，保留高层配置及逐层过期。
					SkillVisuals.waveClock(owner, id, "guard", active ? state.getLong(ACTIVE_UNTIL) : 0,
							resonance.window().get(), active && resonance.reduction().get() > 0 ? 1 : 0,
							-1, resonance.stacks().get(), hits);
				}
				if (restoreSlows(owner, id, state, now, resonance.slow().get())) {
					ring(owner, id, "domain", ThreatVisualEntity.ACTIVE, (float) NEAR, 0.58F, 2);
					var slows = state.getCompound("slows");
					long until = slows.getAllKeys().stream().mapToLong(slows::getLong).max().orElse(now);
					SkillVisuals.waveClock(owner, id, "domain", until, 0, resonance.slow().get() < 1 ? 1 : 0, -1, 0, null);
				}
			}
			case SCALES -> {
				if (scales.reduction().get() <= 0) {
					SkillVisuals.clear(owner, id);
				} else if (DragonBossPolicy.hasScaleAtlas(EntityType.getKey(owner.getType()).toString())) {
					shell(owner, id, "surface", ThreatVisualEntity.ACTIVE, 1, 0, 2);
				}
			}
			case ADAPTIVE -> {
				int count = state.getInt("count");
				if (count > 0 && now - state.getLong(LAST_HIT) >= adaptive.timeout().get()) {
					state.remove("category");
					state.remove("count");
					state.remove(LAST_HIT);
					saveState(owner, id, state);
				} else if (count > 1) {
					shell(owner, id, "guard", ThreatVisualEntity.ACTIVE, intensity(count - 1, 2),
							levels(count - 1) | REDUCING, 2);
				}
			}
			case AFTERGLOW -> tickAfterglow(owner, state, now);
			case WARD -> tickCharges(owner, id, state, now, ward.charges(), false);
			case RENEWAL -> tickCharges(owner, id, state, now, renewal.charges(), active);
			case PHOENIX -> {
				if (state.getBoolean("used")) {
					shell(owner, id, "guard", ThreatVisualEntity.ACTIVE, active ? 0.9F : 0.21F,
							CONSUMED | (active ? ACTIVE | REDUCING : 0), 2);
				}
			}
			case BLADEBREAK -> restoreSlows(owner, id, state, now, bladebreak.slow().get());
			default -> { }
		}
	}

	static void clear(LivingEntity owner) {
		String selected = owner.getPersistentData().getString(BossCombat.RESISTANCE);
		String saved = readState(owner).getString("id");
		removeTemporary(owner, selected);
		if (!saved.equals(selected)) {
			removeTemporary(owner, saved);
		}
		owner.getPersistentData().remove(STATE);
	}

	private static void removeTemporary(LivingEntity owner, String id) {
		if (RESONANCE.equals(id) || BLADEBREAK.equals(id)) {
			BossResistanceSlows.clear(owner);
		}
		if (known(id)) {
			SkillVisuals.clear(owner, id);
		}
	}

	static boolean melee(LivingEntity target, DamageSource source) {
		return source.getEntity() instanceof LivingEntity && source.getEntity() == source.getDirectEntity()
				&& ThreatHitContext.current(target, source) == null
				&& (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
					|| source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
	}

	static boolean explosion(DamageSource source) {
		return source.is(DamageTypeTags.IS_EXPLOSION);
	}

	private static boolean closeMelee(LivingEntity owner, DamageSource source, double distance) {
		return melee(owner, source) && source.getEntity() != owner && source.getEntity().level() == owner.level()
				&& source.getEntity().distanceToSqr(owner) <= distance * distance;
	}

	private static boolean eligibleSource(DamageSource source) {
		return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& !source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL);
	}

	private static boolean magic(DamageSource source) {
		return source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
				|| MagicResistance.isMagicDamage(source);
	}

	private static boolean physical(LivingEntity owner, DamageSource source) {
		Entity attacker = source.getEntity();
		if (attacker == null || attacker == owner || !attacker.isAlive() || attacker.level() != owner.level()
				|| magic(source) || source.is(DamageTypeTags.BYPASSES_ARMOR)
				|| source.is(DamageTypes.SONIC_BOOM) || source.is(DamageTypes.WITHER)
				|| source.is(DamageTypes.DRAGON_BREATH)) {
			return false;
		}
		return melee(owner, source) || explosion(source)
				|| source.is(DamageTypeTags.IS_PROJECTILE) && source.getDirectEntity() instanceof Projectile
					&& !source.is(DamageTypeTags.IS_FIRE);
	}

	private static String category(LivingEntity owner, DamageSource source) {
		if (melee(owner, source)) {
			return "melee";
		}
		if (magic(source)) {
			return "magic";
		}
		if (explosion(source)) {
			return "explosion";
		}
		return source.is(DamageTypeTags.IS_PROJECTILE) ? "projectile" : "other";
	}

	private static boolean periodic(DamageSource source) {
		return source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.WITHER) || source.is(DamageTypes.IN_FIRE)
				|| source.is(DamageTypes.DRAGON_BREATH) || source.is(DamageTypes.DROWN)
				|| source.is(DamageTypes.STARVE) || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.HOT_FLOOR)
				|| source.is(DamageTypes.FREEZE) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING)
				|| source.is(DamageTypes.SWEET_BERRY_BUSH) || source.is(DamageTypes.LAVA)
				|| source.is(DamageTypes.MAGIC) && source.getEntity() == null && source.getDirectEntity() == null;
	}

	private static boolean enabled(LivingEntity owner, String id) {
		return Config.SPEC.isLoaded() && !owner.level().isClientSide() && ScalingState.enabled()
				&& owner.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				&& MonsterScaler.kindOf(owner) == MonsterScaler.Kind.BOSS && BossCombat.upgradesEnabled(owner)
				&& id.equals(owner.getPersistentData().getString(BossCombat.RESISTANCE));
	}

	private static CompoundTag readState(LivingEntity owner) {
		return owner.getPersistentData().getCompound(STATE);
	}

	private static void saveState(LivingEntity owner, String id, CompoundTag state) {
		state.putInt("schema", SCHEMA);
		state.putString("id", id);
		owner.getPersistentData().put(STATE, state);
	}

	private static ScriptedSkillParameters.Values parameters(LivingEntity owner, String id) {
		return ScriptedSkillParameters.forOwner(owner, ScriptedSkillRules.Family.RESISTANCE, id);
	}

	private static float healthPercent(LivingEntity owner, double percent) {
		return (float) (owner.getMaxHealth() * percent / 100.0D);
	}

	private static void ignite(LivingEntity owner, CompoundTag state, long now, float before) {
		int spent = state.getInt("thresholds");
		int next = spent;
		Thresholds thresholds = thresholds();
		if ((spent & 1) == 0 && BossResistanceRules.crossed(before, owner.getHealth(), owner.getMaxHealth(), thresholds.high())) {
			next |= 1;
		}
		if ((spent & 2) == 0 && BossResistanceRules.crossed(before, owner.getHealth(), owner.getMaxHealth(), thresholds.low())) {
			next |= 2;
		}
		if (spent == next) {
			return;
		}
		state.putInt("thresholds", next);
		state.putLong(ACTIVE_UNTIL, now + parameters(owner, DRAGONHEART).ticks(
				ScriptedSkillParameters.DURATION, dragonheart.duration().get()));
		state.putLong("ignited_at", now);
		saveState(owner, DRAGONHEART, state);
		showHeart(owner, state, now);
	}

	// 一击跨两线仍只建一个随身锚点。续期沿用真实起始刻，旧数据仅显示护光。
	private static void showHeart(LivingEntity owner, CompoundTag state, long now) {
		long end = state.getLong(ACTIVE_UNTIL);
		if (end <= now) return;
		long start = state.contains("ignited_at") ? state.getLong("ignited_at") : end - 12000L;
		shell(owner, DRAGONHEART, "guard", ThreatVisualEntity.ACTIVE, 0.9F, ACTIVE | CONSUMED | REDUCING, 2);
		SkillVisuals.slotClock(owner, DRAGONHEART, "guard", Vec3.ZERO, start, 0, (int) (end - start), 0, 0, 0);
	}

	private static double crownReduction(int count) {
		return count <= 0 ? 0 : Math.min(crown.cap().get(), crown.first().get() + (count - 1) * crown.additional().get());
	}

	private static void qualifyCrownAttacker(LivingEntity owner, DamageSource source, CompoundTag state, long now) {
		if (!closeMelee(owner, source, 8) || !(source.getEntity() instanceof LivingEntity attacker)
				|| !canDebuff(owner, attacker) || !SkillHostility.enabled() && !LeaderTargeting.isPlayerSide(attacker)) {
			return;
		}
		var attackers = state.getCompound("attackers");
		String key = attacker.getStringUUID();
		var saved = attackers.getCompound(key);
		if (now < saved.getLong(READY_AT)) {
			return;
		}
		saved.putLong(READY_AT, now + crown.cooldown().get());
		if (crown.wither().get() > 0) {
			attacker.addEffect(new MobEffectInstance(MobEffects.WITHER, crown.wither().get(), 0), owner);
		}
		saved.putBoolean("withered", attacker.hasEffect(MobEffects.WITHER));
		attackers.put(key, saved);
		state.put("attackers", attackers);
		state.putLong("scan_at", state.contains("scan_at") ? state.getLong("scan_at") : now + HIT_SPACING);
		state.putInt("withered", countCrown(attackers));
		saveState(owner, CROWN, state);
	}

	private static boolean canDebuff(LivingEntity owner, LivingEntity target) {
		return SkillHostility.eligible(owner, target) && (!SkillHostility.enabled() || SkillHostility.hates(owner, target));
	}

	private static int countCrown(CompoundTag attackers) {
		int active = 0;
		for (String key : attackers.getAllKeys()) {
			if (attackers.getCompound(key).getBoolean("withered")) {
				active++;
			}
		}
		return active;
	}

	private static void scanCrown(LivingEntity owner, CompoundTag state, long now) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		var attackers = state.getCompound("attackers");
		for (String key : List.copyOf(attackers.getAllKeys())) {
			var saved = attackers.getCompound(key);
			Entity entity = level.getEntity(UUID.fromString(key));
			boolean active = saved.getBoolean("withered") && entity instanceof LivingEntity target && target.isAlive()
					&& canDebuff(owner, target) && (SkillHostility.enabled() || LeaderTargeting.isPlayerSide(target))
					&& target.hasEffect(MobEffects.WITHER);
			if (active || now < saved.getLong(READY_AT)) {
				saved.putBoolean("withered", active);
			} else {
				attackers.remove(key);
			}
		}
		if (attackers.isEmpty()) {
			state.remove("attackers");
			state.remove("scan_at");
			state.remove("withered");
			saveState(owner, CROWN, state);
			return;
		}
		state.putInt("withered", countCrown(attackers));
		state.putLong("scan_at", now + HIT_SPACING);
		saveState(owner, CROWN, state);
	}

	private static void resonate(LivingEntity owner, CompoundTag state, long now) {
		if (now < state.getLong(READY_AT) || state.contains(LAST_HIT)
				&& now - state.getLong(LAST_HIT) < HIT_SPACING || resonance.stacks().get() == 0) {
			return;
		}
		state.putLong(LAST_HIT, now);
		long[] hits = currentResonanceHits(state.getLongArray("hits"), now);
		if (hits.length + 1 < resonance.stacks().get()) {
			long[] next = Arrays.copyOf(hits, hits.length + 1);
			next[hits.length] = now;
			state.putLongArray("hits", next);
			saveState(owner, RESONANCE, state);
			return;
		}
		state.remove("hits");
		var params = parameters(owner, RESONANCE);
		int duration = params.ticks(ScriptedSkillParameters.DURATION, resonance.duration().get());
		state.putLong(ACTIVE_UNTIL, now + duration);
		state.putLong(READY_AT, now + Math.max(params.ticks(ScriptedSkillParameters.COOLDOWN, resonance.cooldown().get()), duration));
		if (resonance.slowDuration().get() > 0) {
			for (LivingEntity target : LeaderTargeting.offensiveTargets(owner, NEAR)) {
				if (SkillHostility.enabled() || LeaderTargeting.isPlayerSide(target)) {
					long deadline = now + resonance.slowDuration().get();
					putSlow(state, target, deadline);
					BossResistanceSlows.apply(owner, target, resonance.slow().get(), deadline);
				}
			}
		}
		saveState(owner, RESONANCE, state);
		ring(owner, RESONANCE, "pulse", ThreatVisualEntity.IMPACT, (float) NEAR, 1, 14);
		shell(owner, RESONANCE, "hit", ThreatVisualEntity.IMPACT, 1, ACTIVE | REDUCING, 8);
		SkillVisuals.waveClock(owner, RESONANCE, "pulse", now, 0, 14, -1, 0, null);
		SkillVisuals.waveClock(owner, RESONANCE, "hit", now, 0, 8, -1, 0, null);
	}

	private static long[] currentResonanceHits(long[] hits, long now) {
		long oldest = now - resonance.window().get();
		return Arrays.stream(hits).filter(tick -> tick > oldest).toArray();
	}

	private static int previousAdaptiveHits(CompoundTag state, String category, long now) {
		return BossResistanceRules.previousHits(state.getString("category"), state.getInt("count"),
				state.getLong(LAST_HIT), category, now, adaptive.timeout().get());
	}

	private static void adapt(LivingEntity owner, DamageSource source, CompoundTag state, long now) {
		String category = category(owner, source);
		int previousHits = previousAdaptiveHits(state, category, now);
		int nextHits = Math.min(3, previousHits + 1);
		boolean changed = nextHits != state.getInt("count") || !category.equals(state.getString("category"));
		state.putString("category", category);
		state.putLong(LAST_HIT, now);
		state.putInt("count", nextHits);
		saveState(owner, ADAPTIVE, state);
		int level = nextHits - 1;
		if (changed) {
			shell(owner, ADAPTIVE, "hit", ThreatVisualEntity.IMPACT, intensity(level, 2), levels(level) | (level > 0 ? REDUCING : 0), 8);
		}
	}

	private static void tickAfterglow(LivingEntity owner, CompoundTag state, long now) {
		if (!state.contains("renewal_start")) {
			return;
		}
		if (now >= state.getLong("renewal_end")) {
			state.remove("renewal_start");
			state.remove("renewal_end");
			state.remove("pulse");
			state.remove("healed");
			saveState(owner, AFTERGLOW, state);
			return;
		}
		int pulse = BossResistanceRules.renewalPulse(now, state.getLong("renewal_start"),
				state.getLong("renewal_end"));
		double spent = state.getDouble("healed");
		double healPerSecond = afterglow.healPerSecond(owner);
		if (pulse == 0 || spent >= afterglow.cap().get() || healPerSecond <= 0) {
			return;
		}
		if (pulse > state.getInt("pulse")) {
			double percent = Math.min(healPerSecond, afterglow.cap().get() - spent);
			state.putInt("pulse", pulse);
			state.putDouble("healed", spent + percent);
			saveState(owner, AFTERGLOW, state);
			owner.heal(healthPercent(owner, percent));
		}
		ring(owner, AFTERGLOW, "renewal", ThreatVisualEntity.ACTIVE, Math.max(2.2F, owner.getBbWidth()), 0.56F, 2);
		shell(owner, AFTERGLOW, "guard", ThreatVisualEntity.ACTIVE, 0.5F, ACTIVE, 2);
	}

	private static BossCombatRules.Charges charges(CompoundTag state, long now, Charges config) {
		int maximum = config.maximum().get();
		int count = state.contains("charges", Tag.TAG_INT) ? state.getInt("charges") : Math.min(config.initial().get(), maximum);
		return new BossCombatRules.Charges(count, state.getLong("restore_at"))
				.restore(now, maximum, restoreInterval(config));
	}

	private static int restoreInterval(Charges config) {
		return Math.max(1, config.restore().get());
	}

	private static void tickCharges(LivingEntity owner, String id, CompoundTag state, long now, Charges config, boolean active) {
		var charges = charges(state, now, config);
		if (charges.count() != state.getInt("charges") || charges.next() != state.getLong("restore_at")
				|| !state.contains("charges")) {
			saveCharges(owner, id, state, charges);
		}
		shell(owner, id, "charges", ThreatVisualEntity.ACTIVE, intensity(charges.count(), config.maximum().get()),
				BossDefenseVisualState.encodeCharges(charges.count(), active), 2);
	}

	private static void spendWard(LivingEntity owner, DamageSource source, CompoundTag state, long now) {
		var charges = charges(state, now, ward.charges());
		if (charges.count() <= 0) {
			return;
		}
		var next = charges.spend(now, restoreInterval(ward.charges()));
		if (periodic(source)) {
			state.putLong("last_periodic", now);
		}
		saveCharges(owner, WARD, state, next);
		shell(owner, WARD, "hit", ThreatVisualEntity.IMPACT, 1,
				BossDefenseVisualState.encodeCharges(next.count(), false), 8);
	}

	private static void saveCharges(LivingEntity owner, String id, CompoundTag state, BossCombatRules.Charges charges) {
		state.putInt("charges", charges.count());
		state.putLong("restore_at", charges.next());
		saveState(owner, id, state);
	}

	private static void renew(LivingEntity owner, CompoundTag state, long now, float healthBefore) {
		if (now < state.getLong(READY_AT) || !BossResistanceRules.crossed(healthBefore, owner.getHealth(),
				owner.getMaxHealth(), renewal.threshold().get())) {
			return;
		}
		var config = renewal.charges();
		var charges = charges(state, now, config);
		if (charges.count() <= 0) {
			return;
		}
		var next = charges.spend(now, restoreInterval(config));
		state.putLong(ACTIVE_UNTIL, now + renewal.duration().get());
		state.putLong(READY_AT, now + renewal.lock().get());
		saveCharges(owner, RENEWAL, state, next);
		owner.heal(healthPercent(owner, renewal.heal().get()));
		shell(owner, RENEWAL, "hit", ThreatVisualEntity.IMPACT, 1,
				BossDefenseVisualState.encodeCharges(next.count(), true), 12);
	}

	private static void putSlow(CompoundTag state, LivingEntity target, long deadline) {
		var slows = state.getCompound("slows");
		slows.putLong(target.getStringUUID(), deadline);
		state.put("slows", slows);
	}

	private static boolean restoreSlows(LivingEntity owner, String id, CompoundTag state, long now, double multiplier) {
		if (!state.contains("slows") || !(owner.level() instanceof ServerLevel level)) {
			return false;
		}
		var slows = state.getCompound("slows");
		boolean changed = false;
		boolean active = false;
		for (String key : List.copyOf(slows.getAllKeys())) {
			long expiry = slows.getLong(key);
			if (expiry <= now) {
				slows.remove(key);
				changed = true;
				continue;
			}
			active = true;
			if (level.getEntity(UUID.fromString(key)) instanceof LivingEntity target && target.isAlive()) {
				BossResistanceSlows.apply(owner, target, multiplier, expiry);
				if (BLADEBREAK.equals(id)) {
					showBladeMarker(owner, target);
				}
			}
		}
		if (changed) {
			saveState(owner, id, state);
		}
		return active;
	}

	private static void showBladeMarker(LivingEntity owner, LivingEntity attacker) {
		visual(owner, BLADEBREAK, attacker.getStringUUID(), ThreatVisualEntity.MARKER, ThreatVisualEntity.ACTIVE,
				LegendaryActionCombat.groundProjection(attacker, 4), 0.6F, 1, 0.68F, LINKED,
				Vec3.ZERO, 2);
	}

	private static float intensity(int count, int maximum) {
		return 0.18F + 0.76F * count / Math.max(1, maximum);
	}

	private static int levels(int count) {
		return Math.min(15, count) << 2;
	}

	private static int color(String id) {
		return switch (id) {
			case DRAGONHEART -> 0xB76CFF;
			case CROWN -> 0x7CCB6B;
			case RESONANCE -> 0x66E3F5;
			case SCALES -> 0xFF72C4;
			case ADAPTIVE -> 0xC7B27A;
			case AFTERGLOW -> 0xF2C46D;
			case WARD -> 0xFFD45C;
			case RENEWAL -> 0x9DE6AE;
			case PHOENIX -> 0xFF5B3D;
			case BLADEBREAK -> 0xE6B94A;
			default -> 0xFFFFFF;
		};
	}

	private static void shell(LivingEntity owner, String id, String slot, byte phase, float intensity, int flags, int life) {
		BossCombat.showShell(owner, id, slot, color(id), phase, intensity, flags, life);
	}

	private static void ring(LivingEntity owner, String id, String slot, byte phase, float radius, float intensity, int life) {
		Vec3 origin = LegendaryActionCombat.groundProjection(owner, 16);
		visual(owner, id, slot, ThreatVisualEntity.GROUND_RING, phase, origin, radius,
				phase == ThreatVisualEntity.IMPACT ? 0.0F : 1.0F, intensity, 0, Vec3.ZERO, life);
	}

	private static void visual(LivingEntity owner, String id, String slot, byte role, byte phase,
			Vec3 origin, float radius, float progress, float intensity, int flags, Vec3 offset, int life) {
		SkillVisuals.show(owner, ThreatVisualEntity.BOSS, id, color(id), slot, role, phase, origin, radius,
				progress, intensity, flags, offset, life);
	}
}
