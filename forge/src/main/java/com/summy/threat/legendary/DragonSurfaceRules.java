package com.summy.threat.legendary;

/** 每个轮廓通道单独记录亮度，保持金边和龙鳞受击反馈独立。 */
final class DragonSurfaceRules {
	enum Layer { RESISTANCE, SCALES, SHIELD }

	private DragonSurfaceRules() {
	}

	static Layer layer(byte category, byte role, String visualId) {
		if (role != ThreatVisualEntity.AURA) {
			return null;
		}
		if ((category == ThreatVisualEntity.LEADER || category == ThreatVisualEntity.BOSS)
				&& ThreatVisualEntity.BASE_RESISTANCE.equals(visualId)) {
			return Layer.RESISTANCE;
		}
		if (category == ThreatVisualEntity.BOSS && ThreatVisualEntity.DRAGON_SCALES.equals(visualId)) {
			return Layer.SCALES;
		}
		return category == ThreatVisualEntity.EXIMUS && "eximus_shield".equals(visualId) ? Layer.SHIELD : null;
	}

	static final class Layers {
		private float gold;
		private float rose;
		private float cyan;

		void add(Layer layer, byte phase, float opacity) {
			boolean impact = phase == ThreatVisualEntity.IMPACT;
			switch (layer) {
				case RESISTANCE -> gold = Math.max(gold, 0.50F * opacity);
				case SCALES -> rose = Math.max(rose, (impact ? 1.0F : 0.66F) * opacity);
				case SHIELD -> cyan = Math.max(cyan, (impact ? 1.0F : 0.72F) * opacity);
			}
		}

		float gold() { return gold; }
		float rose() { return rose; }
		float cyan() { return cyan; }
	}
}
