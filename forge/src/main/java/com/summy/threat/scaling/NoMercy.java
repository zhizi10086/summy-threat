package com.summy.threat.scaling;

import com.summy.threat.scaling.MonsterScaler.Kind;

/** 无赦只处理正等级。人数倍率在压缩后应用，三种规则互斥。 */
public enum NoMercy {
	OFF, CONQUEST, SHARED_DOOM, CATACLYSM;

	public static final double HEALTH_CAP = 16_000_000;
	public static final double ATTACK_CAP = 100_000_000;

	public int maximum(int configured) {
		return this == OFF ? configured : ThreatLevelTables.LIMIT;
	}

	public int automatic(int base) {
		return this == OFF ? base : Math.min(ThreatLevelTables.LIMIT,
				Math.max(40, base) + (this == CONQUEST ? 100 : 0));
	}

	public int partyLimit() {
		return this == SHARED_DOOM ? 4 : this == CATACLYSM ? 6 : 1;
	}

	public double multiplier(int players) {
		int count = Math.min(partyLimit(), Math.max(1, players));
		return switch (this) {
			case OFF -> 1;
			case CONQUEST -> 2.5;
			case SHARED_DOOM -> 2 + count * 0.5;
			case CATACLYSM -> 3 + count;
		};
	}

	/** 在过渡带外直接取对应曲线，避免高等级时两项大数相减。 */
	private static double blend(int q, int start, int end, double low, double high) {
		if (q <= start) return low;
		if (q >= end) return high;
		double t = (double) (q - start) / (end - start);
		return low + (high - low) * t * t * (3 - 2 * t);
	}

	private static double growth(int tl) {
		int q = tl - 1;
		return 1 + blend(q, 70, 80, 0.0225 * Math.pow(q, 2.12), 16.0998 * Math.pow(q, 0.72));
	}

	private static double elite(int tl) {
		if (tl <= 15) return 1;
		if (tl <= 25) return 1 + (tl - 15) * 0.025;
		if (tl <= 35) return 1.25 + (tl - 25) * 0.125;
		if (tl <= 50) return 2.5 + (tl - 35) * (2.0 / 15);
		return 4.5 + (Math.min(100, tl) - 50) * 0.03;
	}

	/** 分身份一次压缩，再对超高原生生命做二次保护。两个接点斜率均为 1。 */
	static double compress(double raw, double threshold) {
		double y = raw <= threshold ? raw : threshold * (4 * Math.sqrt(Math.sqrt(raw / threshold)) - 3);
		if (y <= 1_550_000) return y;
		return 1_750_000 - 200_000.0 * 200_000.0 / (y - 1_350_000);
	}

	public double health(Kind kind, double base, int tl, int players) {
		if (tl <= 0 || this == OFF || base <= 0) return base;
		double h = growth(tl);
		double raw = switch (kind) {
			case NORMAL -> h * base;
			case EXIMUS -> h * Math.max(1.1 * base, 0.25 * (base + 900) * elite(tl));
			case LEADER, BOSS -> {
				double anchor = kind == Kind.LEADER ? Math.max(9000, Math.min(12000, 8000 + 50 * base))
						: Math.max(25000, Math.min(45000, 21000 + 40 * base));
				yield Math.max(h * base, anchor * h * elite(tl) / (growth(20) * elite(20)));
			}
		};
		double threshold = kind == Kind.BOSS ? 50_000 : kind == Kind.LEADER ? 25_000 : 10_000;
		return Math.max(1, Math.round(compress(raw, threshold) * multiplier(players)));
	}

	public double shield(int tl, int players) {
		if (tl <= 0 || this == OFF) return 0;
		int q = tl - 1;
		double raw = 12 * (1 + blend(q, 45, 50, 0.0015 * Math.pow(q, 4), 260 * Math.pow(q, 0.9)));
		return compress(raw, 10_000) * multiplier(players);
	}

	public static double attack(int tl) {
		return tl <= 0 ? 1 : 3 * (1 + 0.015 * Math.pow(tl - 1, 1.55));
	}

	private static double defense(int tl) {
		int q = tl - 1;
		return 1 + blend(q, 70, 80, 0.005 * Math.pow(q, 1.75), 0.4 * Math.pow(q, 0.75));
	}

	private static int armorBase(Kind kind) {
		return kind == Kind.BOSS ? 600 : kind == Kind.LEADER ? 400 : 200;
	}

	/** 保留原有穿甲、削甲与韧性协同路径，基础有效甲为 b×m/27。 */
	public static double armorFactor(Kind kind, int tl) {
		return Math.sqrt(Math.min(defense(tl), 2700.0 / armorBase(kind)));
	}

	public static double armor(Kind kind, double factor) {
		return armorBase(kind) * factor / 27.0;
	}

	public static double magic(Kind kind, int tl) {
		int base = kind == Kind.NORMAL ? 100 : armorBase(kind);
		return tl <= 0 ? 0 : 90 * Math.sqrt(Math.min(1, base * defense(tl) / 2700));
	}
}
