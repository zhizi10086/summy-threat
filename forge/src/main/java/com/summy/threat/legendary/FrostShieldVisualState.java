package com.summy.threat.legendary;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 冰盾的显示槽位不随剩余数量重排；碎片记录破裂当刻的世界坐标。 */
final class FrostShieldVisualState {
	static final int SHATTER_TICKS = 10;
	private static final float TURN_PER_TICK = 3.0F;
	private final Shatter[] shards = new Shatter[3];
	private int count;
	private float lastAmount;
	private int flashTick = -10;

	static int plates(float amount) {
		return amount > 2.0F / 3.0F ? 3 : amount > 1.0F / 3.0F ? 2 : amount > 0.0F ? 1 : 0;
	}

	static float angle(int slot, float age) {
		return (age * TURN_PER_TICK + slot * 120.0F) % 360.0F;
	}

	void sample(float amount, Orbit orbit, int tick) {
		int next = plates(amount);
		if (amount < lastAmount) {
			flashTick = tick;
		}
		for (int slot = 0; slot < shards.length; slot++) {
			if (slot >= next && slot < count) {
				shards[slot] = new Shatter(orbit, tick);
			} else if (slot < next || shards[slot] != null && tick - shards[slot].tick() >= SHATTER_TICKS) {
				shards[slot] = null;
			}
		}
		count = next;
		lastAmount = amount;
	}

	int count() { return count; }
	Shatter shatter(int slot) { return shards[slot]; }
	float flash(float age) { return Math.max(0.0F, 1.0F - (age - flashTick) / 4.0F); }

	AABB includeShards(AABB bounds) {
		for (Shatter shard : shards) {
			if (shard != null) {
				bounds = bounds.minmax(shard.orbit().bounds());
			}
		}
		return bounds;
	}

	record Orbit(Vec3 center, float radius, float halfPlate) {
		AABB bounds() {
			return new AABB(center, center).inflate(radius + halfPlate + 0.6D, halfPlate + 0.4D,
					radius + halfPlate + 0.6D);
		}
	}
	record Shatter(Orbit orbit, int tick) {}
}
