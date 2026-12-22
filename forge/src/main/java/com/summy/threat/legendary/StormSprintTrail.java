package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 只保存客户端看见的三维位移，生成后每段留在原来的世界坐标。 */
final class StormSprintTrail {
	static final int LIFETIME = 5;
	// 直接采脚点，身体高度和脚下晕不再共用人形的固定偏移。
	double height = 1.8D;
	double width = 0.6D;
	boolean grounded;
	private static final int BUDGET = 10;
	private static final double MIN_STEP_SQR = 0.035D * 0.035D;
	private static final double MAX_STEP_SQR = 3.0D * 3.0D;
	private static final double MERGE_RADIUS_SQR = 0.24D * 0.24D;

	record Fragment(Vec3 start, Vec3 end, int born, int expires, int part, boolean onGround) {
		// 当前刻的两段只显示身体已经走过的部分；旧段始终冻结在原地。
		Vec3 visibleEnd(int now, Vec3 foot) {
			if (born != now) return end;
			Vec3 delta = end.subtract(start);
			double u = foot.subtract(start).dot(delta) / delta.lengthSqr();
			return u <= 0 ? start : u >= 1 ? end : start.lerp(end, u);
		}

		Vec3 center() {
			return start.lerp(end, 0.5D);
		}
	}

	private final List<Fragment> fragments = new ArrayList<>(BUDGET);
	private Vec3 previous;
	private Vec3 direction;

	Vec3 heading() {
		return direction == null ? new Vec3(0, 0, 1) : new Vec3(direction.x, 0, direction.z).normalize();
	}

	List<Fragment> fragments() {
		return fragments;
	}

	void tick(int now, Vec3 position, boolean active) {
		fragments.removeIf(fragment -> fragment.expires() <= now);
		if (!active || position == null) {
			previous = null;
			direction = null;
			return;
		}

		Vec3 start = previous;
		previous = position;
		if (start == null) {
			return;
		}
		Vec3 step = position.subtract(start);
		double distanceSqr = step.lengthSqr();
		if (distanceSqr > MAX_STEP_SQR) {
			fragments.clear();
			direction = null;
			return;
		}
		if (distanceSqr < MIN_STEP_SQR) {
			return;
		}

		// 只用水平夹角识别急转，碎电本身仍保留台阶与落差。
		if (step.horizontalDistanceSqr() >= MIN_STEP_SQR) {
			if (direction != null && step.x * direction.x + step.z * direction.z <= 0.0D) {
				fragments.replaceAll(fragment -> new Fragment(fragment.start(), fragment.end(),
						fragment.born(), Math.min(fragment.expires(), now + 2), fragment.part(), fragment.onGround()));
			}
			direction = step;
		}

		int count = distanceSqr > 0.52D * 0.52D ? 2 : 1;
		for (int i = 0; i < count; i++) {
			// 每段留一点间隔，急转时不会出现横跨转角的连续亮带。
			Vec3 from = start.lerp(position, (i + 0.12D) / count);
			Vec3 to = start.lerp(position, (i + 0.90D) / count);
			Fragment next = new Fragment(from, to, now, now + LIFETIME, i, grounded);
			Vec3 center = next.center();
			fragments.removeIf(fragment -> fragment.born() < now
					&& fragment.center().distanceToSqr(center) < MERGE_RADIUS_SQR);
			if (fragments.size() == BUDGET) {
				fragments.remove(0);
			}
			fragments.add(next);
		}
	}
}
