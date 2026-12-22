package com.summy.threat.legendary;

/** 判定与渲染共用波次的时序、半径和缺口。 */
enum LegendaryWavePattern {
	DRAGON(65, 40, 0.4, 2, 5, 2.5, Math.PI / 4),
	DECAY(30, 22, 2.0 / 3, 0, 3, 1.2, 0);

	static final int COUNT = 4;
	static final double MAX_RADIUS = 18;
	final int warningTicks, interval, hold;
	final double speed, warningRadius, width, gapHalfWidth;

	LegendaryWavePattern(int warningTicks, int interval, double speed, int hold,
			double warningRadius, double width, double gapHalfWidth) {
		this.interval = interval;
		this.speed = speed;
		this.hold = hold;
		this.warningTicks = warningTicks;
		this.warningRadius = warningRadius;
		this.width = width;
		this.gapHalfWidth = gapHalfWidth;
	}

	int waveAge(int age, int index) {
		return age - warningTicks - index * interval;
	}

	int lastHit(double radius) {
		// 非整刻触边也判一次；潮汐不在边缘追加驻留判定。
		return (int) Math.ceil(radius / speed - 1e-10) + hold;
	}

	int endAge(double maxRadius) {
		return warningTicks + (COUNT - 1) * interval + lastHit(maxRadius) + 1;
	}

	boolean isPresent(int waveAge, double maxRadius) {
		return waveAge >= 0 && waveAge <= lastHit(maxRadius);
	}

	double radiusAt(double waveAge, double maxRadius) {
		return Math.min(maxRadius, waveAge * speed);
	}

	double gapCenter(double baseAngle, int index) {
		return baseAngle + index * Math.PI / 4;
	}

	boolean inDangerAngle(double angle, double baseAngle, int index) {
		return gapHalfWidth == 0.0D
				|| Math.abs(Math.IEEEremainder(angle - gapCenter(baseAngle, index), Math.PI)) > gapHalfWidth + 1e-10;
	}
}
