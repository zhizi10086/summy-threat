package com.summy.threat.combat;

import java.util.Map;

/** 灾变小 Boss 白名单及完整生态 TL20 的攻击锚点。 */
public final class CataclysmLeaderRules {
	private static final String PROJECTILE = "minecraft:mob_projectile";
	private static final String INDIRECT_MAGIC = "minecraft:indirect_magic";
	private static final String MISSILE = "cataclysm:wither_homing_missile";
	private static final Map<String, Double> ATTRIBUTES = Map.of(
			"cataclysm:ender_golem", 11.50, "cataclysm:ignited_revenant", 14.00,
			"cataclysm:amethyst_crab", 7.20, "cataclysm:the_prowler", 3.20,
			"cataclysm:coralssus", 10.50, "cataclysm:kobolediator", 7.80,
			"cataclysm:wadjet", 8.80, "cataclysm:aptrgangr", 4.00, "cataclysm:clawdian", 5.80);

	private record Hit(String caster, String direct, String type) {}

	private static final Map<Hit, Double> FIXED = Map.ofEntries(
			rule("ender_golem", "void_rune", INDIRECT_MAGIC, 2.60),
			rule("ignited_revenant", "ashen_breath", INDIRECT_MAGIC, 2.30),
			rule("ignited_revenant", "blazing_bone", PROJECTILE, 4.20),
			rule("amethyst_crab", "earthquake", PROJECTILE, 3.00),
			rule("amethyst_crab", "amethyst_cluster_projectile", PROJECTILE, 3.30),
			rule("the_prowler", "wither_homing_missile", PROJECTILE, 3.00),
			rule("the_prowler", "death_laser_beam", "cataclysm:deathlaser", 1.80),
			rule("wadjet", "sandstorm_projectile", PROJECTILE, 4.00),
			rule("wadjet", "ancient_desert_stele", PROJECTILE, 2.80),
			rule("aptrgangr", "axe_blade", PROJECTILE, 4.00),
			rule("clawdian", "wave", PROJECTILE, 4.50));

	private CataclysmLeaderRules() {
	}

	private static Map.Entry<Hit, Double> rule(String caster, String direct, String type, double anchor) {
		return Map.entry(new Hit("cataclysm:" + caster, "cataclysm:" + direct, type), anchor);
	}

	public static boolean isLeader(String id) {
		return ATTRIBUTES.containsKey(id);
	}

	public static double attributeAnchor(String id) {
		return ATTRIBUTES.getOrDefault(id, 1.0D);
	}

	static double hitAnchor(String caster, String direct, String type) {
		if (caster.equals("cataclysm:the_prowler") && direct.equals(MISSILE)
				&& (type.equals("minecraft:explosion") || type.equals("minecraft:player_explosion"))) {
			return 1.35D;
		}
		return FIXED.getOrDefault(new Hit(caster, direct, type), 1.0D);
	}

	public static double progress(double current, double tl20, double ecology) {
		return tl20 > 1.0D ? (current - 1.0D) / (tl20 - 1.0D) * ecology : 0.0D;
	}

	public static double multiplier(double anchor, double progress) {
		return 1.0D + (anchor - 1.0D) * progress;
	}
}
