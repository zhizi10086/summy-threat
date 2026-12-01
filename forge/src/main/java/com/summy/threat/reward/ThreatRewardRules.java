package com.summy.threat.reward;

import com.summy.threat.scaling.ThreatLevelTables;

import java.util.function.DoubleSupplier;

/** 掉落和经验共用固定的默认进度，不读取玩家修改过的生命表。 */
public final class ThreatRewardRules {
	static final int ECHO_GOAL = 10_000;

	private ThreatRewardRules() {}

	private static double progress(int tl) {
		int level = Math.max(0, Math.min(20, tl));
		double t = level / 20.0D;
		double p = 0.6D * t + 0.4D * (ThreatLevelTables.normalHealthMultiplier(level) - 1.0D) / 40.0D;
		return 0.3D * Math.sqrt(t) + 0.7D * p;
	}

	public static double materialMultiplier(int tl) {
		return 1.0D + 2.0D * progress(tl);
	}

	public static double experienceMultiplier(int tl) {
		return 1.0D + 1.5D * progress(tl);
	}

	public static double rareChance(double nativeChance, double multiplier) {
		return Math.max(0.0D, Math.min(1.0D, nativeChance * multiplier));
	}

	public static int scaleCount(int amount, double multiplier, DoubleSupplier draw) {
		if (amount <= 0 || multiplier == 1.0D) return amount;
		double scaled = amount * multiplier;
		if (scaled >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
		int whole = (int) scaled;
		double fraction = scaled - whole;
		return fraction > 0.0D && draw.getAsDouble() < fraction ? whole + 1 : whole;
	}

	public static int echoCredit(int tl) {
		// 使用万分点而不是原始击杀计数，混合 TL 不会重算此前的贡献。
		return tl >= 20 ? 800 : tl >= 15 ? 600 : tl >= 10 ? 400 : tl >= 5 ? 100 : 0;
	}
}
