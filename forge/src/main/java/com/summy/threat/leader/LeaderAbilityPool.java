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
		List<LeaderAbilityId> auras = new ArrayList<>();
		for (LeaderAbilityId id : LeaderAbilityId.auraValues()) {
			if (id.unlockTl() <= tl) {
				auras.add(id);
			}
		}
		if (auras.isEmpty()) {
			return List.of();
		}
		LeaderAbilityId aura = removeWeighted(auras, random);
		List<LeaderAbilityId> free = eligible(tl);
		free.remove(aura);
		if (free.isEmpty()) {
			return List.of(aura);
		}
		return List.of(aura, removeWeighted(free, random));
	}

	static List<LeaderAbilityId> roll(int tl, RandomSource random, ScriptedSkillRules.Policy policy) {
		var pool = eligible(tl);
		var auras = ScriptedSkillRules.draw(pool.stream().filter(LeaderAbilityId::aura).toList(),
				1, id -> policy.weight(id.id(), id.weight()), random);
		if (auras.isEmpty()) return ScriptedSkillRules.draw(pool, 1, id -> policy.weight(id.id(), id.weight()), random);
		pool.remove(auras.get(0));
		auras.addAll(ScriptedSkillRules.draw(pool, 1, id -> policy.weight(id.id(), id.weight()), random));
		return auras;
	}

	private static LeaderAbilityId removeWeighted(List<LeaderAbilityId> pool, RandomSource random) {
		double total = 0.0D;
		for (LeaderAbilityId id : pool) {
			total += Math.max(0.000001D, id.weight());
		}
		double pick = random.nextDouble() * Math.max(0.000001D, total);
		for (int i = 0; i < pool.size(); i++) {
			LeaderAbilityId id = pool.get(i);
			pick -= Math.max(0.000001D, id.weight());
			if (pick < 0) {
				pool.remove(i);
				return id;
			}
		}
		return pool.remove(pool.size() - 1);
	}
}
