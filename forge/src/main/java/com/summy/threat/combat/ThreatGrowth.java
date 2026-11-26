package com.summy.threat.combat;

/** 在两个锚点之间插值，档位系数由调用者只应用一次。 */
public final class ThreatGrowth {
	private ThreatGrowth() {
	}

	public static double interpolate(double start, double end, double current, double curveStart, double curveEnd) {
		if (curveEnd <= curveStart) {
			return start;
		}
		double progress = Math.max(0.0D, Math.min(1.0D, (current - curveStart) / (curveEnd - curveStart)));
		return start + (end - start) * progress;
	}

	public static double regionalHealthProgress(int tl) {
		return 0.35D + 0.065D * (tl - 10);
	}
}
