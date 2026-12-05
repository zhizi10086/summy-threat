package com.summy.threat.ability;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReinforcementSpawnSearchTest {
	@Test
	void skipsUnsafeCandidatesAndKeepsTheChosenPointInsideConfiguredRadius() {
		List<BlockPos> checked = new ArrayList<>();
		Optional<BlockPos> result = ReinforcementSpawnSearch.findCandidate(15.6D, 64, -2.4D, 3.0D,
				RandomSource.create(20261130L), candidate -> {
					checked.add(candidate);
					return checked.size() == 4;
				});

		assertTrue(result.isPresent());
		assertEquals(4, checked.size());
		assertEquals(checked.get(3), result.orElseThrow());
		double dx = result.orElseThrow().getX() + 0.5D - 15.6D;
		double dz = result.orElseThrow().getZ() + 0.5D + 2.4D;
		assertTrue(dx * dx + dz * dz <= 9.0D);
	}

	@Test
	void stopsAfterTheConfiguredNumberOfCandidateColumnsWhenNoneAreSafe() {
		int[] checked = {0};
		Optional<BlockPos> result = ReinforcementSpawnSearch.findCandidate(0.0D, 64, 0.0D, 8.0D,
				RandomSource.create(17L), candidate -> {
					checked[0]++;
					return false;
				});

		assertTrue(result.isEmpty());
		assertTrue(checked[0] > 0);
		assertTrue(checked[0] <= ReinforcementSpawnSearch.MAX_COLUMN_ATTEMPTS
				* ReinforcementSpawnSearch.VERTICAL_OFFSETS.length);
	}
}
