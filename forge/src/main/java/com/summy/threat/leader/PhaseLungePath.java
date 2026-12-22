package com.summy.threat.leader;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 断步突进：沿直线扫过整个实体，不能用逐轴滑墙或腰线射线代替。 */
final class PhaseLungePath {
	private static final double EPS = 1.0E-7;
	private static final double GAP = 0.01;
	private PhaseLungePath() {}

	// end 保留原判伤高度，feet 为安全脚点，contact 是方块表面而非生物中心。
	record Stop(Vec3 end, Vec3 feet, Vec3 contact, Vec3 normal) {
		boolean blocked() { return contact != null; }
	}

	private record Span(AABB block, double enter, double exit, double nx, double nz) {}

	static Stop trace(LivingEntity owner, Vec3 start, Vec3 goal, boolean step) {
		AABB box = owner.getBoundingBox().move(start.subtract(owner.position()));
		Vec3 shift = goal.subtract(start).multiply(1, 0, 1);
		AABB area = box.expandTowards(shift).expandTowards(0, step ? 1 : 0, 0).inflate(EPS);
		var blocks = new ArrayList<AABB>();
		for (var shape : owner.level().getBlockCollisions(owner, area)) blocks.addAll(shape.toAabbs());
		var border = owner.level().getWorldBorder();
		if (area.minX < border.getMinX() || area.maxX > border.getMaxX()
				|| area.minZ < border.getMinZ() || area.maxZ > border.getMaxZ()) {
			blocks.addAll(border.getCollisionShape().toAabbs());
		}
		return sweep(box, start, shift, blocks, step);
	}

	// 分别解 X/Z 的重叠区间。只擦边、不向墙内移动的轴不算撞击。
	private static Span span(AABB box, AABB b, Vec3 d, double length) {
		double x0 = Double.NEGATIVE_INFINITY, x1 = Double.POSITIVE_INFINITY;
		double z0 = x0, z1 = x1;
		if (Math.abs(d.x) < EPS) {
			if (box.maxX <= b.minX + EPS || box.minX >= b.maxX - EPS) return null;
		} else {
			x0 = (d.x > 0 ? b.minX - box.maxX : b.maxX - box.minX) / d.x;
			x1 = (d.x > 0 ? b.maxX - box.minX : b.minX - box.maxX) / d.x;
		}
		if (Math.abs(d.z) < EPS) {
			if (box.maxZ <= b.minZ + EPS || box.minZ >= b.maxZ - EPS) return null;
		} else {
			z0 = (d.z > 0 ? b.minZ - box.maxZ : b.maxZ - box.minZ) / d.z;
			z1 = (d.z > 0 ? b.maxZ - box.minZ : b.minZ - box.maxZ) / d.z;
		}
		double enter = Math.max(x0, z0), exit = Math.min(x1, z1);
		if (enter > length + EPS || exit <= Math.max(0, enter) + EPS) return null;
		return new Span(b, enter, exit, x0 >= enter - EPS ? -Math.signum(d.x) : 0,
				z0 >= enter - EPS ? -Math.signum(d.z) : 0);
	}

	static Stop sweep(AABB box, Vec3 start, Vec3 shift, List<AABB> blocks, boolean step) {
		double length = shift.length();
		Vec3 d = shift.normalize();
		List<Span> steps = new ArrayList<>(), ceilings = new ArrayList<>();
		Span first = null;
		int faces = 0;
		for (AABB b : blocks) {
			if (b.maxY <= box.minY + EPS || b.minY >= box.maxY + (step ? 1 : 0) - EPS) continue;
			if (box.deflate(EPS).intersects(b)) return null; // 起点已被占用，不能强制拉回或从墙内出招。
			Span s = span(box, b, d, length);
			if (s == null) continue;
			if (b.minY >= box.maxY - EPS) ceilings.add(s);
			else steps.add(s);
		}
		// 沿用至多一格的跨阶能力。仅在整箱有净空时放行，不按全列最高方块抬升。
		for (Span s : steps) {
			double rise = s.block.maxY - box.minY;
			if (step && rise <= 1 + EPS && ceilings.stream().noneMatch(c -> c.block.minY < box.maxY + rise - EPS
					&& c.enter <= s.exit + EPS && c.exit >= s.enter - EPS)) continue;
			// 连成一面的方块在接缝处可能同时命中面与棱，优先用面；两个独立法线才是内角。
			int face = s.nx == 0 ? 2 : s.nz == 0 ? 1 : 0;
			if (first == null || s.enter < first.enter - EPS) {
				first = s;
				faces = face;
			} else if (Math.abs(first.enter - s.enter) <= EPS) {
				if (face != 0 && faces == 0) first = s;
				faces |= face;
			}
		}
		double travel = first == null ? length : Math.max(0, first.enter - GAP);
		Vec3 end = first == null ? start.add(shift) : start.add(d.scale(travel));
		double rise = 0;
		if (step) for (Span s : steps) {
			if (s.enter < travel - EPS && s.exit > travel + EPS) rise = Math.max(rise, s.block.maxY - box.minY);
		}
		Vec3 feet = end.add(0, rise, 0);
		AABB landing = box.move(feet.subtract(start)).deflate(EPS);
		for (AABB b : blocks) if (landing.intersects(b)) return null;
		if (first == null) return new Stop(end, feet, null, Vec3.ZERO);
		AABB hit = first.block;
		Vec3 center = start.add(d.scale(first.enter));
		Vec3 point = new Vec3(Mth.clamp(center.x, hit.minX, hit.maxX),
				Mth.clamp(feet.y + box.getYsize() * .48, hit.minY, hit.maxY), Mth.clamp(center.z, hit.minZ, hit.maxZ));
		return new Stop(end, feet, point, faces == 1 || faces == 2 ? new Vec3(first.nx, 0, first.nz) : Vec3.ZERO);
	}

	static Vec3 reflection(Vec3 d, Vec3 normal, double travelled) {
		boolean corner = normal.equals(Vec3.ZERO);
		double dot = d.dot(normal);
		double length = Math.min(.35 * travelled, .75 * (corner ? 1 : Math.abs(dot)));
		if (length < .08) return Vec3.ZERO;
		return (corner ? d.reverse() : d.subtract(normal.scale(2 * dot))).scale(length);
	}
}
