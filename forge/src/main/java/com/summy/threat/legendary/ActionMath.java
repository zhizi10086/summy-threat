package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;

/** 相对扫段及挣脱进度只使用服务端数据。 */
final class ActionMath {
    private ActionMath() {}

    static double entry(Vec3 offset, Vec3 travel, double radius) {
        double c = offset.lengthSqr() - radius * radius;
        if (c <= 0) return 0;
        double a = travel.lengthSqr(), b = offset.dot(travel);
        double d = b * b - a * c;
        if (a < 1e-12 || b >= 0 || d < 0) return Double.POSITIVE_INFINITY;
        double t = c / (-b + Math.sqrt(d));
        return t <= 1 ? t : Double.POSITIVE_INFINITY;
    }

    static boolean hits(Vec3 offset, double radius) {
        return offset.horizontalDistanceSqr() <= radius * radius && Math.abs(offset.y) <= 1.5;
    }

    // 80 格为满，每格 1.25%。仅在下次输入落账，读取进度不重复扣除。
    static final class Escape {
        private int units, side, sequence;
        private long last = -100;
        int side() { return side; }
        int at(long tick) { return (int) Math.max(0, units - Math.max(0, tick - last - 5)); }
        boolean press(int seq, int key, long now) {
            if (seq <= sequence || Math.abs(key) != 1) return false;
            sequence = seq;
            if (key == side || now - last < 2) return false;
            units = Math.min(80, at(now) + 10);
            last = now;
            side = key;
            return true;
        }
    }
}
