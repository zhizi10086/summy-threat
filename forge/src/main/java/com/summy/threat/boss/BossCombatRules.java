package com.summy.threat.boss;

import net.minecraft.world.phys.Vec3;

final class BossCombatRules {
	private BossCombatRules() {
	}

	static boolean inRay(Vec3 point, Vec3 origin, Vec3 end) {
		Vec3 ray = end.subtract(origin);
		Vec3 offset = point.subtract(origin);
		double lengthSq = ray.lengthSqr();
		if (lengthSq < 1.0E-6D) {
			return false;
		}
		double along = offset.dot(ray) / lengthSq;
		return along >= 0.0D && along <= 1.0D
				&& offset.subtract(ray.scale(along)).lengthSqr() <= 0.75D * 0.75D;
	}

	static float damageAfterDefense(float damage, float maxHealth, double regularPercent,
			double combinedCap, double thresholdPercent, double excessPercent) {
		double regularReduction = damage * Math.min(combinedCap, regularPercent) / 100.0D;
		double excess = Math.max(0.0D, damage - regularReduction - maxHealth * thresholdPercent / 100.0D);
		double totalReduction = Math.min(damage * combinedCap / 100.0D,
				regularReduction + excess * excessPercent / 100.0D);
		return (float) (damage - totalReduction);
	}
}
