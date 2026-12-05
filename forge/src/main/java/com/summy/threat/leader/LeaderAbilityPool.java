package com.summy.threat.leader;

import net.minecraft.util.RandomSource;
import com.summy.threat.scaling.ScriptedSkillRules;

import java.util.ArrayList;
import java.util.List;

/** 区域首领抽取：先锁一项光环，再从剩余全部能力抽第二项。 */
public final class LeaderAbilityPool {
	private LeaderAbilityPool() {
	}

	public static List<LeaderAbilityId> eligible(int tl) {
		List<LeaderAbilityId> out = new ArrayList<>();
		for (LeaderAbilityId id : LeaderAbilityId.values()) {
			if (id.unlockTl() <= tl) {
				out.add(id);
			}
		}
		return out;
	}

	public static List<LeaderAbilityId> roll(int tl, RandomSource random) {
		return roll(tl, random, ScriptedSkillRules.Policy.EMPTY);
	}

	static List<LeaderAbilityId> roll(int tl, RandomSource random, ScriptedSkillRules.Policy policy) {
		var pool = eligible(tl);
		var auras = ScriptedSkillRules.draw(pool.stream().filter(LeaderAbilityId::aura).toList(),
				1, id -> policy.weight(id.id(), LeaderSkillConfig.weight(id)), random);
		if (auras.isEmpty()) return ScriptedSkillRules.draw(pool, 1, id -> policy.weight(id.id(), LeaderSkillConfig.weight(id)), random);
		pool.remove(auras.get(0));
		auras.addAll(ScriptedSkillRules.draw(pool, 1, id -> policy.weight(id.id(), LeaderSkillConfig.weight(id)), random));
		return auras;
	}
}
