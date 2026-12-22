package com.summy.threat.legendary;

/** 代理只在第一次动作更新时记录起算刻；迟入和重载不重播起手。 */
final class ZoneClock {
	static void start(ThreatVisualEntity visual, LegendaryActionContext context, int age, int warning,
			int duration, int interval, double radius, double angle, double safeStart, double safeEnd,
			LegendaryWavePattern wave) {
		if (visual == null || visual.isRemoved() || visual.controlData().contains("start")) return;
		var data = SkillVisuals.waveData(context.owner(), context.level().getGameTime() - age, warning, duration);
		data.putInt("interval", interval);
		data.putDouble("outer", radius);
		data.putDouble("axis", angle);
		data.putDouble("from", safeStart);
		data.putDouble("to", safeEnd);
		if (wave != null) {
			data.putDouble("speed", wave.speed);
			data.putDouble("width", wave.width);
			data.putInt("last", wave.lastHit(radius));
		}
		visual.controlData(data);
	}
}
