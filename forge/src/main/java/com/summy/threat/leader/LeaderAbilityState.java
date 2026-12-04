package com.summy.threat.leader;

import com.summy.threat.SummyThreat;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScriptedSkillRules;
import com.summy.threat.scaling.ScriptedSkillSelection;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 区域首领能力标签的持久化、迁移和首次抽取。 */
public final class LeaderAbilityState {
	public static final String TAG_LEADER_ABILITIES = "summy_threat:leader_abilities";
	private static final String MANUAL = "summy_threat:explicit_leader_abilities";

	private LeaderAbilityState() {
	}

	public static List<LeaderAbilityId> abilities(LivingEntity entity) {
		String raw = entity.getPersistentData().getString(TAG_LEADER_ABILITIES);
		if (raw.isBlank()) {
			return List.of();
		}
		List<LeaderAbilityId> out = new ArrayList<>(2);
		for (String part : raw.split(",")) {
			LeaderAbilityId id = LeaderAbilityId.byId(part);
			if (id != null && !out.contains(id)) {
				out.add(id);
			}
		}
		return List.copyOf(out);
	}

	public static boolean has(LivingEntity entity, LeaderAbilityId id) {
		return abilities(entity).contains(id);
	}

	public static String csv(LivingEntity entity) {
		return entity.getPersistentData().getString(TAG_LEADER_ABILITIES);
	}

	public static void setAbilities(LivingEntity entity, Collection<LeaderAbilityId> values) {
		entity.getPersistentData().putBoolean(MANUAL, true);
		ScriptedSkillSelection.manualSelectionChanged(entity, ScriptedSkillRules.Family.LEADER);
		writeAbilities(entity, values);
		ensure(entity, Math.max(10, entity.getPersistentData().getInt(MonsterScaler.TAG_TL)));
	}

	private static void writeAbilities(LivingEntity entity, Collection<LeaderAbilityId> values) {
		Map<String, LeaderAbilityId> unique = new LinkedHashMap<>();
		for (LeaderAbilityId id : values) {
			unique.putIfAbsent(id.id().toLowerCase(Locale.ROOT), id);
		}
		entity.getPersistentData().putString(TAG_LEADER_ABILITIES, String.join(",", unique.keySet()));
		LeaderAuraEffects.cleanupLeader(entity);
		LeaderActiveEffects.resetAbilities(entity);
	}

	public static void clear(LivingEntity entity) {
		setAbilities(entity, List.of());
	}

	public static List<LeaderAbilityId> randomize(LivingEntity entity, int tl) {
		int effectiveTl = Math.max(10, tl);
		entity.getPersistentData().remove(MANUAL);
		var policy = ScriptedSkillSelection.policy(entity, ScriptedSkillRules.Family.LEADER);
		List<LeaderAbilityId> rolled = policy.equals(ScriptedSkillRules.Policy.EMPTY) ? LeaderAbilityPool.roll(effectiveTl, entity.getRandom())
				: LeaderAbilityPool.roll(effectiveTl, entity.getRandom(), policy);
		writeAbilities(entity, rolled);
		if (!policy.equals(ScriptedSkillRules.Policy.EMPTY)) ensure(entity, effectiveTl);
		return abilities(entity);
	}

	/**
	 * 首次生成或损坏标签时补抽。已有合法标签（包括调试清空）保持不变。
	 */
	public static void ensure(LivingEntity entity, int tl) {
		if (!com.summy.threat.scaling.ScalingState.enabled()) return;
		if (MonsterScaler.kindOf(entity) != MonsterScaler.Kind.LEADER) {
			entity.getPersistentData().remove(TAG_LEADER_ABILITIES);
			entity.getPersistentData().remove(MANUAL);
			return;
		}
		String raw = entity.getPersistentData().getString(TAG_LEADER_ABILITIES);
		String current = entity.getPersistentData().contains(TAG_LEADER_ABILITIES) ? raw : null;
		var scripted = ScriptedSkillSelection.resolve(entity, ScriptedSkillRules.Family.LEADER, current,
				entity.getPersistentData().getBoolean(MANUAL), id -> LeaderAbilityId.byId(id) != null,
				policy -> LeaderAbilityPool.roll(tl, entity.getRandom(), policy).stream().map(LeaderAbilityId::id).toList());
		if (scripted.controlled()) {
			if (java.util.Objects.equals(current, scripted.csv())) return;
			if (scripted.csv() != null) {
				var previous = abilities(entity);
				entity.getPersistentData().putString(TAG_LEADER_ABILITIES, scripted.csv());
				var selected = abilities(entity);
				LeaderAuraEffects.removeUnselected(entity, previous, selected);
				if (LeaderActiveEffects.activeAbility(previous) != LeaderActiveEffects.activeAbility(selected)) {
					LeaderActiveEffects.cleanupLeader(entity, false);
				}
				return;
			}
			entity.getPersistentData().remove(TAG_LEADER_ABILITIES);
		}
		if (!entity.getPersistentData().contains(TAG_LEADER_ABILITIES)) {
			randomize(entity, tl);
			return;
		}
		if (raw.isBlank()) {
			return;
		}
		for (String part : raw.split(",")) {
			if (LeaderAbilityId.byId(part) == null) {
				SummyThreat.LOGGER.warn("[Summy Threat] 区域首领能力标签包含未知 ID {}；重新抽取组合",
						part);
				randomize(entity, tl);
				return;
			}
		}
	}
}
