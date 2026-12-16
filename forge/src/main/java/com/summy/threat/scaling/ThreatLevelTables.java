package com.summy.threat.scaling;

/** TL0～20 的内置公式默认值；服务端配置逐档覆盖公式结果。 */
public final class ThreatLevelTables {
	/** 标定点和兼容表长度固定；技术上限不参与归一化。 */
	public static final int ANCHOR = 20;
	public static final int LIMIT = 9999;

	public static void validate(int max, int global) {
		if (max < ANCHOR || max > LIMIT || global < -2 || global > max) {
			throw new IllegalArgumentException("全局 TL 必须在 -2～" + max + "，最高 TL 必须在 20～" + LIMIT);
		}
	}

	/** 共享表没有显式第三段，使用内置 TL15～20 的割线，单点覆盖不影响斜率。 */
	public enum Tail {
		NORMAL_HEALTH(3.50), NORMAL_ATTACK(1.56), HEALTH(4.90), ATTACK(1.93),
		ARMOR(3.2), TOUGHNESS(2), EXIMUS(0.075), MAGIC(6), ELITE_MAGIC(1);

		private final double slope;
		Tail(double slope) { this.slope = slope; }

		public double extend(double base, int tl) {
			int n = Math.max(0, tl - ANCHOR);
			if (n == 0) return base;
			return switch (this) {
				case ARMOR -> base + (16 * n / 5);
				case EXIMUS -> java.math.BigDecimal.valueOf(base).add(java.math.BigDecimal.valueOf(75L * n, 3))
						.setScale(2, java.math.RoundingMode.HALF_EVEN).doubleValue();
				case MAGIC, ELITE_MAGIC -> Math.min(100.0D, base + slope * n);
				default -> base + slope * n;
			};
		}
	}
	private static final int[] NORMAL_MAGIC_BREAKPOINTS = {2, 5, 9, 14, 16, 19};

	private ThreatLevelTables() {
	}

	public static double normalHealthMultiplier(int tl) {
		return piecewiseMultiplier(tl, 0, 3.90D, 10.70D, 23.50D, 41.00D, 1.185829316595543D);
	}

	public static double normalAttackMultiplier(int tl) {
		return piecewiseMultiplier(tl, 1, 1.46D, 2.70D, 6.70D, 14.50D, 1.1834517945274372D);
	}

	public static double armor(int tl) {
		int level = clampTl(tl);
		if (level <= 7) {
			return positivePart(level - 1);
		}
		if (level <= 15) {
			return 6.0D + 2.0D * (level - 7);
		}
		return 22.0D + Math.floor(16.0D * (level - 15) / 5.0D);
	}

	public static double toughness(int tl) {
		int level = clampTl(tl);
		return Math.min(6.0D, positivePart(level - 3)) + 2.0D * positivePart(level - 9);
	}

	public static double normalMagicResistance(int tl) {
		int level = clampTl(tl);
		double resistance = 0.0D;
		for (int breakpoint : NORMAL_MAGIC_BREAKPOINTS) {
			resistance += positivePart(level - breakpoint);
		}
		return resistance;
	}

	public static double eximusMagicResistance(int tl) {
		return normalMagicResistance(tl) + 5.0D;
	}

	public static double leaderBossMagicResistance(int tl) {
		return 40.0D + clampTl(tl);
	}

	public static double eximusHealthMultiplier(int tl) {
		int level = clampTl(tl);
		int doubledHundredths = 240 + 2 * level
				+ 2 * positivePart(level - 2)
				+ 3 * positivePart(level - 4)
				+ 3 * positivePart(level - 8)
				+ 10 * positivePart(level - 15)
				- 5 * positivePart(level - 18);
		return roundHalfToEven(doubledHundredths) / 100.0D;
	}

	private static double piecewiseMultiplier(int tl, int start, double tl5, double h,
			double j, double k, double q) {
		int level = clampTl(tl);
		double s10 = (h - 1.0D) * Math.pow(q, 10 - start) * Math.log(q)
				/ (Math.pow(q, 10 - start) - 1.0D);
		double s15 = (k - j) / 5.0D;
		if (level <= 10) {
			return 1.0D + (h - 1.0D)
					* (Math.pow(q, Math.max(0, level - start)) - 1.0D)
					/ (Math.pow(q, 10 - start) - 1.0D);
		}
		if (level <= 15) {
			double u = (level - 10.0D) / 5.0D;
			double delta = j - h;
			return h + 5.0D * s10 * u
					+ (3.0D * delta - 5.0D * (2.0D * s10 + s15)) * u * u
					+ (5.0D * (s10 + s15) - 2.0D * delta) * u * u * u;
		}
		return j + (level - 15.0D) * s15;
	}

	private static int clampTl(int tl) {
		return Math.max(0, Math.min(ANCHOR, tl));
	}

	private static int positivePart(int value) {
		return Math.max(0, value);
	}

	/** 输入为百分之二的整数，精确执行最近整数、半数取偶。 */
	private static int roundHalfToEven(int doubledValue) {
		int lower = Math.floorDiv(doubledValue, 2);
		if (Math.floorMod(doubledValue, 2) == 0 || (lower & 1) == 0) {
			return lower;
		}
		return lower + 1;
	}
}
