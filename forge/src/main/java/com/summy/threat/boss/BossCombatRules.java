package com.summy.threat.boss;

import com.summy.threat.legendary.DragonBossPolicy;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

final class BossCombatRules {
	private BossCombatRules() {
	}

	static ShellDimensions shellDimensions(String entityTypeId, double horizontalRadius, double verticalOffset) {
		if ("minecraft:ender_dragon".equals(entityTypeId)) {
			return new ShellDimensions(1.8D, 6.0D);
		}
		if (DragonBossPolicy.isKnownIceFireDragon(entityTypeId)) {
			return new ShellDimensions(horizontalRadius * 1.1D, verticalOffset * 1.1D);
		}
		return new ShellDimensions(horizontalRadius, verticalOffset);
	}

	record ShellDimensions(double horizontalRadius, double verticalOffset) {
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

	static List<Vec3> sonicWavePoints(Vec3 origin, Vec3 end) {
		Vec3 path = end.subtract(origin);
		double length = path.length();
		double limit = length - 0.1D;
		if (limit < 0.25D) {
			return List.of();
		}
		Vec3 direction = path.scale(1.0D / length);
		var points = new ArrayList<Vec3>();
		for (double distance = 1.0D; distance < limit - 0.35D; distance += 1.0D) {
			points.add(origin.add(direction.scale(distance)));
		}
		points.add(origin.add(direction.scale(limit)));
		return points;
	}

	static boolean inWingGale(Vec3 offset, Vec3 direction, double radius) {
		if (offset.horizontalDistanceSqr() > radius * radius + 1.0E-8D || Math.abs(offset.y) > radius) {
			return false;
		}
		double horizontal = offset.horizontalDistance();
		return horizontal > 1.0E-6D && offset.dot(direction) + 1.0E-8D >= horizontal * 0.5D;
	}

	static List<Vec3> skullBarragePoints(Vec3 center, Vec3 direction) {
		Vec3 side = new Vec3(-direction.z, 0, direction.x).normalize().scale(3.5D);
		if (side.lengthSqr() < 1.0D) {
			side = new Vec3(3.5D, 0, 0);
		}
		return List.of(center, center.add(side), center.subtract(side));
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

	record Tempo(List<Long> hits, long activeUntil, long readyAt) {
		static final Tempo EMPTY = new Tempo(List.of(), 0, 0);

		boolean active(long now) {
			return now < activeUntil;
		}

		Tempo hit(long now, int window, int required, int duration, int cooldown) {
			if (now < readyAt || hits.contains(now)) {
				return this;
			}
			// 滑动窗口只保留当前窗口内的命中，避免旧命中阻断后续有效组合。
			List<Long> current = Stream.concat(hits.stream().filter(tick -> tick > now - window),
					Stream.of(now)).toList();
			return current.size() >= required
					? new Tempo(List.of(), now + duration, now + Math.max(cooldown, duration))
					: new Tempo(current, 0, 0);
		}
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
