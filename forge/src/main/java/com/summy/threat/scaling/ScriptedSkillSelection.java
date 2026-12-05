package com.summy.threat.scaling;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/** 保存技能覆盖前的选择，避免重载重抽或把固定授予写成永久指令授予。 */
public final class ScriptedSkillSelection {
	private static final String TAG = "summy_threat:script_skills";
	private ScriptedSkillSelection() { }

	public static ScriptedSkillRules.Policy policy(LivingEntity entity, ScriptedSkillRules.Family family) {
		return fullPolicy(entity, family).selection();
	}

	static ScriptedSkillRules.Policy fullPolicy(LivingEntity entity, ScriptedSkillRules.Family family) {
		var rules = ScriptedThreatRules.active();
		if (!rules.hasSkills() || entity.level().isClientSide() || !ScalingState.enabled()
				|| !entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| entity.getPersistentData().getBoolean(MonsterScaler.TAG_QUIET_SPAWN)) return ScriptedSkillRules.Policy.EMPTY;
		var role = ScriptedThreatRules.Role.valueOf(MonsterScaler.kindOf(entity).name());
		return rules.skills(ScriptedMobScaling.rule(entity, null), role).getOrDefault(family, ScriptedSkillRules.Policy.EMPTY);
	}

	public record Selection(String csv, boolean controlled) { }

	/** 空串是有意不授予；null 则交还原生首次抽取。 */
	public static Selection resolve(LivingEntity entity, ScriptedSkillRules.Family family, String current, boolean manual,
			Predicate<String> supports, Function<ScriptedSkillRules.Policy, List<String>> draw) {
		return resolve(entity.getPersistentData(), family, policy(entity, family), current, manual, supports, draw);
	}

	static Selection resolve(CompoundTag data, ScriptedSkillRules.Family family, ScriptedSkillRules.Policy policy,
			String current, boolean manual, Predicate<String> supports, Function<ScriptedSkillRules.Policy, List<String>> draw) {
		var managed = data.getCompound(TAG);
		String key = family.name();
		boolean hadRule = managed.contains(key, Tag.TAG_COMPOUND);
		var state = managed.getCompound(key);
		String last = state.getString("applied");
		boolean unchanged = hadRule && last.equals(current);
		if (policy.equals(ScriptedSkillRules.Policy.EMPTY)) {
			if (hadRule) {
				managed.remove(key);
				if (managed.isEmpty()) data.remove(TAG);
			}
			boolean restore = unchanged && state.getBoolean("changed") && (state.contains("base", Tag.TAG_STRING)
					|| state.getBoolean("ever_fixed") || current.isEmpty());
			return new Selection(restore ? validCsv(state.contains("base", Tag.TAG_STRING) ? state.getString("base") : null, supports)
					: current, hadRule);
		}
		if (!unchanged) {
			if (current == null) state.remove("base");
			else state.putString("base", current);
			state.putBoolean("changed", false);
			state.putBoolean("ever_fixed", false);
		}
		String signature = policy.signature();
		String selected;
		if (policy.fixed() != null) {
			state.putBoolean("ever_fixed", true);
			selected = String.join(",", policy.fixed().stream().filter(id -> supports.test(id) && policy.enabled(id)).toList());
		} else {
			Predicate<String> eligible = id -> supports.test(id) && (manual ? policy.enabled(id) : policy.accepts(id));
			String candidate = unchanged && (manual || state.getBoolean("fixed"))
					? (state.contains("base", Tag.TAG_STRING) ? state.getString("base") : null) : current;
			selected = validCsv(candidate, eligible);
			// 候选变动只影响无合法选择的自动槽；权重 0 不移除已授予的技能。
			if (!manual && (candidate == null || selected.isEmpty() && (!candidate.isEmpty()
					|| unchanged && !signature.equals(state.getString("rule"))))) {
				// 撤去禁用或固定时优先恢复旧选择，避免在线换规则让幸存怪物无故变招。
				var original = validCsv(state.getString("base"), eligible);
				selected = original.isEmpty() ? String.join(",", draw.apply(policy)) : original;
			}
			if (selected == null) selected = "";
		}
		state.putBoolean("changed", state.getBoolean("changed") || !selected.equals(current));
		state.putString("applied", selected);
		state.putString("rule", signature);
		state.putBoolean("fixed", policy.fixed() != null);
		managed.put(key, state);
		data.put(TAG, managed);
		return new Selection(selected, true);
	}

	private static String validCsv(String csv, Predicate<String> supports) {
		return csv == null ? null : String.join(",", Arrays.stream(csv.split(",")).filter(id -> !id.isEmpty() && supports.test(id)).toList());
	}

	static void clear(LivingEntity entity) { entity.getPersistentData().remove(TAG); }

	/** 手动选择与当前显示相同也算一次写入，撤去覆盖时应恢复这次选择。 */
	public static void manualSelectionChanged(LivingEntity entity, ScriptedSkillRules.Family family) {
		var data = entity.getPersistentData();
		var managed = data.getCompound(TAG);
		managed.remove(family.name());
		if (managed.isEmpty()) data.remove(TAG);
	}
}
