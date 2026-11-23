package com.summy.threat.legendary;

import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 末影龙的体积护层锚定在原版躯干部件，宽度和高度分别由部件决定。 */
record DragonBodyShell(Vec3 center, float radius, float halfHeight) {
	static DragonBodyShell of(EnderDragon dragon, int layer, float partialTick) {
		for (EnderDragonPart part : dragon.getSubEntities()) {
			if ("body".equals(part.name)) {
				return fromBounds(part.getBoundingBox(), part.getPosition(partialTick).subtract(part.position()), layer);
			}
		}
		return null;
	}

	static DragonBodyShell fromBounds(AABB bounds, Vec3 interpolation, int layer) {
		int shellLayer = Math.max(0, layer);
		return new DragonBodyShell(bounds.getCenter().add(interpolation),
				(float) (Math.max(bounds.getXsize(), bounds.getZsize()) * 0.5D + 0.18D + 0.08D * shellLayer),
				(float) (bounds.getYsize() * 0.5D + 0.12D + 0.06D * shellLayer));
	}
}
