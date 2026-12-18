package com.summy.threat.legendary;

import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 原稿可直接回查时间表，实机仅缓存最长 8.7 刻的柱脚接触历史。空槽不补造火花。 */
final class JadeGroundTrail {
    private final int[] ticks = new int[10];
    private final Vec3[] feet = new Vec3[10];

    void sample(int tick, Vec3 floor) {
        int slot = Math.floorMod(tick, ticks.length);
        ticks[slot] = tick;
        feet[slot] = floor;
    }

    Vec3 at(int tick) {
        int slot = Math.floorMod(tick, ticks.length);
        return ticks[slot] == tick ? feet[slot] : null;
    }

    // 只接收紧贴柱脚的上表面；飞行、跨坑和墙侧不凭空生成地印。
    static Vec3 surface(Level level, Vec3 anchor) {
        var hit = level.clip(new ClipContext(anchor.add(0, .125, 0), anchor.add(0, -.22, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        return hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP ? hit.getLocation() : null;
    }
}
