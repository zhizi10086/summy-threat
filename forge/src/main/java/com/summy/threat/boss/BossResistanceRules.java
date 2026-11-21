package com.summy.threat.boss;

final class BossResistanceRules {
	private BossResistanceRules() {
	}

	static boolean crossed(float before, float after, float maximum, double thresholdPercent) {
		double threshold = maximum * thresholdPercent / 100.0D;
		return before > threshold && after <= threshold;
	}

	static int previousHits(String saved, int count, long last, String incoming, long now, int timeout) {
		return saved.equals(incoming) && now - last < timeout ? count : 0;
	}

	static int renewalPulse(long now, long start, long end) {
		return now >= start && now < end ? (int) ((now - start) / 20) + 1 : 0;
	}
}
