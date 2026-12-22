package com.summy.threat.legendary;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 终末轮盘：以目标方向为起点，顺时针引爆四个扇区。 */
final class DoomClockAction implements LegendaryActionHandler {
	private static final int WARNING_TICKS = 30;
	private static final int STEP_TICKS = 15;
	private static final double OUTER_RADIUS = 20.0D;

	static int detonationAt(int age, int warning, int step) {
		int activeAge = age - warning;
		return age < warning || age >= warning + step * 4 || activeAge % step != 0
				? -1 : activeAge / step;
	}

	/** 余闪结束后转到下一扇区。第四次引爆后不再预警。 */
	static Cue visualCue(int age, int warning, int step) {
		int activeAge = age - warning;
		if (activeAge >= 0) {
			int sector = activeAge / step;
			int sinceBurst = activeAge % step;
			if (sector < 4 && sinceBurst < 4) {
				return new Cue(sector, ThreatVisualEntity.IMPACT, 1.0F - sinceBurst * 0.14F);
			}
		}
		int next = activeAge < 0 ? 0 : Math.min(4, activeAge / step + 1);
		if (next == 4) {
			return new Cue(3, ThreatVisualEntity.ACTIVE, 0.0F);
		}
		int remaining = warning + step * next - age;
		float intensity = remaining <= 5 ? (remaining % 2 == 1 ? 0.84F : 0.48F) : 0.32F;
		return new Cue(next, ThreatVisualEntity.WARNING, intensity);
	}

	record Cue(int sector, byte phase, float intensity) {}

	@Override
	public LegendaryActionInstance start(LegendaryActionContext context) {
		LivingEntity target = context.target();
		if (target == null || !target.isAlive()) {
			return null;
		}
		Vec3 center = LegendaryActionCombat.groundProjection(context.owner(), 20.0D);
		double baseAngle = angle(center, target.position());
		var params = context.parameters();
		int warning = params.ticks("windup_ticks", WARNING_TICKS);
		int step = params.ticks("sector_interval_ticks", STEP_TICKS);
		double radius = params.get("radius", OUTER_RADIUS);
		return new Instance(center, baseAngle, warning, step, radius, new HashSet<>(), new HashMap<>(), ThreatVisualEntity.spawnGround(context.level(),
				LegendaryActionId.DOOM_CLOCK, center, warning + step * 4 + 20, (float) radius,
				(float) baseAngle, visualCue(0, warning, step).intensity()));
	}

	private record Instance(Vec3 center, double baseAngle, int warning, int step, double radius,
			Set<UUID> hit, Map<UUID, Vec3> previous,
			@javax.annotation.Nullable ThreatVisualEntity visual) implements LegendaryActionInstance {

		@Override
		public boolean tick(LegendaryActionContext context, int age) {
			if (age >= warning + step * 4) {
				return false;
			}
			if (visual != null && !visual.isRemoved()) {
				ZoneClock.start(visual, context, age, warning, step * 4, step, radius, baseAngle, 0, 0, null);
				Cue cue = visualCue(age, warning, step);
				float direction = (float) (baseAngle + LegendaryActionMath.clockwiseSectorOffset(cue.sector()));
				visual.update(cue.phase(), age / (float) (warning + step * 4), (float) radius,
						direction, cue.intensity(), 0, Vec3.ZERO);
			}
			if (age < warning && age % 6 == 0) {
				LegendaryVisuals.sound(context.level(), center, SoundEvents.BELL_BLOCK,
						0.55F, 0.7F + age * 0.012F);
			}
			int sector = detonationAt(age, warning, step);
			if (sector >= 0) {
				hit.clear();
				previous.clear();
				LegendaryVisuals.sound(context.level(), center, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.65F, 1.45F);
			}
			if (age >= warning && (age - warning) % step <= 4) {
				sweep(context, (age - warning) / step, (age - warning) % step);
			}
			return true;
		}

		@Override
		public void stop(LegendaryActionContext context, StopReason reason) {
			if (visual != null) {
				visual.finish(reason);
			}
		}

		private void sweep(LegendaryActionContext context, int sector, int lag) {
			var points = new HashMap<UUID, Vec3>();
			double axis = baseAngle + LegendaryActionMath.clockwiseSectorOffset(sector);
			// 捕获刚离开柱域的连续位移。只串联相邻两刻都在本维度、可受击的脚点。
			for (var target : LegendaryActionCombat.cylinderTargets(context, center, radius + 8, 16, 16)) {
				UUID id = target.getUUID();
				if (hit.contains(id)) continue;
				Vec3 p = target.position().subtract(center);
				points.put(id, p);
				Vec3 contact = contact(previous.get(id), p, axis, radius, lag);
				if (contact != null && LegendaryActionCombat.hit(context, target,
						LegendaryActionCombat.DamageKind.INDIRECT_MAGIC, 55.0D)) {
					hit.add(id);
					flash(context.level().getGameTime(), sector, contact);
				}
			}
			previous.clear();
			if (lag < 4) previous.putAll(points);
		}

		private void flash(long now, int sector, Vec3 p) {
			if (visual == null || visual.isRemoved()) return;
			var data = visual.controlData().copy();
			ListTag contacts = data.getList("contacts", Tag.TAG_COMPOUND);
			contacts.removeIf(v -> now - ((CompoundTag)v).getLong("tick") > 3);
			if (contacts.size() >= 64) return;
			var point = new CompoundTag();
			point.putLong("tick", now);
			point.putInt("sector", sector);
			point.putDouble("x", p.x);
			point.putDouble("y", p.y);
			point.putDouble("z", p.z);
			contacts.add(point);
			data.put("contacts", contacts);
			visual.controlData(data);
		}
	}

	static final double RATE = 5.5 * (1 - Math.pow(1 - .945 / 1.025, 1 / 1.16)) / 4;

	static double front(double age) {
		return age >= 4 ? 1 : .055 + 1.025 * (1 - Math.pow(1 - RATE * age / 5.5, 1.16));
	}

	private static boolean inside(Vec3 p, double axis) {
		return Math.abs(p.y) <= 8 && (p.horizontalDistanceSqr() < 1e-16
				|| angleDistance(Math.atan2(p.z, p.x), axis) <= Math.PI / 4 + 1e-10);
	}

	// 静止、初见和单刻跃迁超过八格时只核落点，不能凭空补一条横穿扇区的轨迹。
	static Vec3 contact(Vec3 from, Vec3 to, double axis, double radius, int lag) {
		if (lag < 0 || lag > 4) return null;
		double r = to.horizontalDistance();
		if (lag == 0 || from == null || from.equals(to) || from.distanceToSqr(to) > 64) {
			return (lag == 0 || r > radius * front(lag - 1)) && r <= radius * front(lag) + 1e-9
					&& inside(to, axis) ? to : null;
		}
		// 脚点距离减波前半径为凸函数。快速向外时也可能先被追上再穿出，分别检查两根。
		double a = from.horizontalDistance() - radius * front(lag - 1);
		double b = r - radius * front(lag);
		if (a < 0 && b < 0) return null;
		double mid = 1;
		if (b > 0 && a > 0) {
			if (Math.min(a,b) > from.distanceTo(to) + radius * (front(lag) - front(lag-1))) return null;
			double lo = 0, hi = 1;
			for (int i = 0; i < 32; i++) {
				double u = (lo*2+hi)/3, v = (lo+hi*2)/3;
				if (delta(from,to,radius,lag,u) < delta(from,to,radius,lag,v)) hi = v; else lo = u;
			}
			mid = (lo + hi) / 2;
			if (delta(from,to,radius,lag,mid) > 1e-9) return null;
		}
		if (a > 0) {
			var p = crossing(from,to,radius,lag,0,mid);
			if (inside(p, axis)) return p;
		}
		if (b >= 0 && (a <= 0 || mid < 1)) {
			var p = crossing(from,to,radius,lag,1,a <= 0 ? 0 : mid);
			if (inside(p, axis)) return p;
		}
		return null;
	}

	private static double delta(Vec3 a, Vec3 b, double r, int lag, double t) {
		return a.lerp(b,t).horizontalDistance() - r * front(lag - 1 + t);
	}

	private static Vec3 crossing(Vec3 a, Vec3 b, double r, int lag, double outside, double inside) {
		for (int i = 0; i < 36; i++) {
			double t = (outside + inside) / 2;
			if (delta(a,b,r,lag,t) > 0) outside = t; else inside = t;
		}
		return a.lerp(b,inside);
	}

	private static double angle(Vec3 center, Vec3 point) {
		return Math.atan2(point.z - center.z, point.x - center.x);
	}

	private static double angleDistance(double first, double second) {
		double delta = first - second;
		return Math.abs(Math.atan2(Math.sin(delta), Math.cos(delta)));
	}
}
