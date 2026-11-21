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
		return damageAfterDefense(damage, maxHealth, regularPercent, combinedCap, thresholdPercent, excessPercent, 0);
	}

	static float damageAfterDefense(float damage, float maxHealth, double regularPercent,
			double combinedCap, double thresholdPercent, double excessPercent, double upgradePercent) {
		double regularReduction = damage * Math.min(combinedCap, regularPercent) / 100.0D;
		double remaining = damage - regularReduction;
		double excess = Math.max(0.0D, remaining - maxHealth * thresholdPercent / 100.0D);
		double totalReduction = Math.min(damage * combinedCap / 100.0D,
				regularReduction + excess * excessPercent / 100.0D + damage * upgradePercent / 100.0D);
		return (float) (damage - totalReduction);
	}

	static boolean pressured(boolean active, double health, double maxHealth, double enter, double exit) {
		return maxHealth > 0 && health <= maxHealth * (active ? Math.max(enter, exit) : enter) / 100.0D;
	}

	static boolean distantBastion(double distanceSq, long now, long disabledUntil) {
		return distanceSq > 12.0D * 12.0D && now >= disabledUntil;
	}

	record Charges(int count, long next) {
		Charges spend(long now, int interval) {
			return new Charges(count - 1, next == 0 ? now + interval : next);
		}

		Charges restore(long now, int maximum, int interval) {
			if (count >= maximum) {
				return new Charges(maximum, 0);
			}
			if (next == 0) {
				return new Charges(count, now + interval);
			}
			if (now < next) {
				return this;
			}
			int restored = (int) Math.min(maximum - count, 1 + (now - next) / interval);
			return new Charges(count + restored, count + restored == maximum ? 0 : next + (long) restored * interval);
		}
	}
}
