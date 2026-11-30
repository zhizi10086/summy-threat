package com.summy.threat.ability;

import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

/** 亡灵增援在有限召唤范围内查找候选落点。 */
final class ReinforcementSpawnSearch {
	static final double SUMMON_RADIUS = 8.0D;
	static final int MAX_COLUMN_ATTEMPTS = 24;
	static final int[] VERTICAL_OFFSETS = {0, -1, 1, -2, 2, -3, 3, -4, 4};

	private ReinforcementSpawnSearch() {
	}

	static Optional<BlockPos> findCandidate(double centerX, int centerY, double centerZ,
			RandomSource random, Predicate<BlockPos> isSafe) {
		double radiusSquared = SUMMON_RADIUS * SUMMON_RADIUS;
		for (int attempt = 0; attempt < MAX_COLUMN_ATTEMPTS; attempt++) {
			double distance = Math.sqrt(random.nextDouble()) * SUMMON_RADIUS;
			double angle = random.nextDouble() * Math.PI * 2.0D;
			int blockX = (int) Math.floor(centerX + Math.cos(angle) * distance);
			int blockZ = (int) Math.floor(centerZ + Math.sin(angle) * distance);
			double dx = blockX + 0.5D - centerX;
			double dz = blockZ + 0.5D - centerZ;
			if (dx * dx + dz * dz > radiusSquared) {
				continue;
			}

			for (int verticalOffset : VERTICAL_OFFSETS) {
				BlockPos candidate = new BlockPos(blockX, centerY + verticalOffset, blockZ);
				if (isSafe.test(candidate)) {
					return Optional.of(candidate);
				}
			}
		}
		return Optional.empty();
	}
}
