package com.summy.threat.boss;

import com.summy.threat.legendary.LegendaryBossProfile;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

enum BossAbilityId {
	VERDICT_RAY("verdict_ray", 24.0D, 0xFFB15A),
	COLLAPSE_MARK("collapse_mark", 4.0D, 0xFF8A4C),
	SPELL_EATER("spell_eater", 0.0D, 0x79C8F4),
	SUNDERING_RING("sundering_ring", 7.0D, 0xFFC77D),
	UNYIELDING_PRESSURE("unyielding_pressure", 0.0D, 0xB287EF),
	GRAVITY_TETHER("gravity_tether", 10.0D, 0xB76CFF),
	REACTIVE_CARAPACE("reactive_carapace", 0.0D, 0x7EDC91),
	CHAIN_PUNISHMENT("chain_punishment", 6.0D, 0xFFD45C),
	DOMINION_ROAR("dominion_roar", 8.0D, 0xFFD45C),
	WING_GALE("wing_gale", 12.0D, 0xB76CFF, LegendaryBossProfile::enderDragonBoss),
	PRISMATIC_SCALE("prismatic_scale", 0.0D, 0xB76CFF, LegendaryBossProfile::enderDragonBoss),
	SKULL_BARRAGE("skull_barrage", 2.5D, 0x7CCB6B, LegendaryBossProfile::witherBoss),
	WITHERING_SHROUD("withering_shroud", 4.0D, 0x7CCB6B, LegendaryBossProfile::witherBoss),
	SCULK_SONIC("sculk_sonic", 24.0D, 0x66E3F5, LegendaryBossProfile::wardenBoss),
	SCULK_CARAPACE("sculk_carapace", 0.0D, 0x2FD6C8, LegendaryBossProfile::wardenBoss);

	final String id;
	final double radius;
	final int color;
	private final Predicate<LegendaryBossProfile> profile;

	BossAbilityId(String id, double radius, int color) {
		this(id, radius, color, null);
	}

	BossAbilityId(String id, double radius, int color, Predicate<LegendaryBossProfile> profile) {
		this.id = id;
		this.radius = radius;
		this.color = color;
		this.profile = profile;
	}

	boolean exclusive() {
		return profile != null;
	}

	boolean supports(LegendaryBossProfile boss) {
		return !exclusive() || profile.test(boss);
	}

	static List<BossAbilityId> pool(LegendaryBossProfile boss) {
		return Arrays.stream(values()).filter(ability -> ability.supports(boss)).toList();
	}

	boolean ray() {
		return this == VERDICT_RAY || this == SCULK_SONIC;
	}

	boolean exclusiveGuard() {
		return this == PRISMATIC_SCALE || this == WITHERING_SHROUD || this == SCULK_CARAPACE;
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

	boolean active() {
		return this != SPELL_EATER && this != UNYIELDING_PRESSURE;
	}
}
