package com.summy.threat.legendary;

import com.summy.threat.scaling.ScriptedSkillRules;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/** 按 Boss 类别构建传奇动作候选池并执行加权抽取。 */
public final class LegendaryActionPool {
	private LegendaryActionPool() {
	}

	public static List<LegendaryActionId> eligible(LegendaryBossProfile profile) {
		if (profile == null || !profile.eligible()) {
			return List.of();
		}
		List<LegendaryActionId> out = new ArrayList<>(10);
		for (LegendaryActionId action : LegendaryActionId.values()) {
			if (!action.targetedOnly() && isAllowed(action, profile)) {
				out.add(action);
			}
		}
		return List.copyOf(out);
	}

	public static LegendaryActionId roll(LegendaryBossProfile profile, RandomSource random) {
		return ScriptedSkillRules.draw(eligible(profile), 1, LegendaryActionConfig::weight, random)
				.stream().findFirst().orElse(null);
	}

	static boolean isAllowed(LegendaryActionId action, LegendaryBossProfile profile) {
		return switch (action.pool()) {
			case GENERIC -> true;
			case DRAGON_EXCLUSIVE -> profile.dragonFamily();
			case BOSS_EXCLUSIVE -> switch (action) {
				case DRAGONFALL_EDICT -> profile.enderDragonBoss();
				case DECAY_TIDE -> profile.witherBoss();
				case ECHO_SENTENCE -> profile.wardenBoss();
				default -> false;
			};
		};
	}
}
