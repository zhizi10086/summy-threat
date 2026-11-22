package com.summy.threat.legendary;

/** 贴体轮廓只跟随明确提供持续防护层的同步代理。 */
final class DragonSurfaceRules {
	static final int DRAGON_RIM_COLOR = 0xFF72C4;
	static final int EXIMUS_RIM_COLOR = 0x8FD3FF;

	private DragonSurfaceRules() {
	}

	static boolean needsOwnerVisualLookup(boolean supportedDragon, boolean eximus) {
		return supportedDragon || eximus;
	}

	static float rimStrength(float facing) {
		float edge = Math.max(0.0F, Math.min(1.0F, (0.58F - Math.abs(facing)) / 0.58F));
		return edge * edge;
	}

	static boolean tracksSurfaceOwner(byte category, byte role, String visualId) {
		return role == ThreatVisualEntity.AURA
				&& (category == ThreatVisualEntity.BOSS && ThreatVisualEntity.DRAGON_SCALES.equals(visualId)
						|| category == ThreatVisualEntity.EXIMUS && "eximus_shield".equals(visualId));
	}

	static int color(byte category, String visualId, int fallback) {
		if (category == ThreatVisualEntity.BOSS && ThreatVisualEntity.DRAGON_SCALES.equals(visualId)) {
			return DRAGON_RIM_COLOR;
		}
		if (category == ThreatVisualEntity.EXIMUS && "eximus_shield".equals(visualId)) {
			return EXIMUS_RIM_COLOR;
		}
		return fallback;
	}
}
