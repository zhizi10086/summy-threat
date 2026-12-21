package com.summy.threat.legendary;

/** 时间以贯通为零。双射线用批准的 12 源刻/秒，声爆则直接使用游戏刻。 */
final class RayTiming {
    private RayTiming() {}
    static double age(double g, int wind, boolean hunt, boolean sonic) {
        if (sonic) return g;
        if (g >= 0) return .6 * g;
        if (!hunt) return 22 * g / Math.max(1, wind);
        return g >= -10 ? g : -10 + 15 * (g + 10) / Math.max(1, wind - 10);
    }
    static double travel(double length) { return Math.max(0, (length - .8) / 4); }
    static double birth(int index) { return 2.85 * index / 4; }
    static double distance(int index) { return 2.07 + 2.85 * index; }
    static int count(double length) {
        return Math.max(0, (int)Math.ceil((length - 3.0) / 2.85));
    }
    static int sonicLifetime(double length) {
        int count = count(length);
        return (int)Math.ceil(Math.max(travel(length) + 3.8, count == 0 ? 0 : birth(count-1) + 5.5));
    }
}
