package com.summy.threat.boss;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

enum BossAbilityId {
	VERDICT_RAY("verdict_ray", 24.0D, 0xFFB15A),
	COLLAPSE_MARK("collapse_mark", 4.0D, 0xFF8A4C),
	SPELL_EATER("spell_eater", 0.0D, 0x79C8F4);

	final String id;
	final double radius;
	final int color;

	BossAbilityId(String id, double radius, int color) {
		this.id = id;
		this.radius = radius;
		this.color = color;
	}

	static List<BossAbilityId> decode(String raw) {
		if (raw.isEmpty()) {
			return List.of();
		}
		var result = new ArrayList<BossAbilityId>();
		for (String token : raw.split(",", -1)) {
			BossAbilityId found = null;
			for (BossAbilityId ability : values()) {
				if (ability.id.equals(token)) {
					found = ability;
					break;
				}
			}
			if (found == null || result.contains(found)) {
				return null;
			}
			result.add(found);
		}
		return List.copyOf(result);
	}

	boolean ready(CompoundTag state, long now) {
		return now >= state.getLong(id);
	}

	void startCooldown(CompoundTag state, long now, int cooldown) {
		state.putLong(id, now + cooldown);
	}
}
