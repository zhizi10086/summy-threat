package com.summy.threat.legendary;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 原稿可直接回查时间表，实机仅缓存最长 8.7 刻的柱脚接触历史。空槽不补造火花。 */
final class JadeGroundTrail {
    private final int[] ticks = new int[10];
    private final Vec3[] feet = new Vec3[10];

    private Vec3 lastLock;

    // 对齐 LevelRenderer.renderEntity 的上一帧基准（xOld 等），不是代理的网络位置或 xo。
    // 只更新锁定图案；服务端追踪柱脚、已出生的火花与结算位置都不使用此插值。
    Vec3 lock(ThreatVisualEntity beam, float partial) {
        if (beam.phase() == ThreatVisualEntity.FADING && lastLock != null) return lastLock;
        if (beam.phase() != ThreatVisualEntity.FADING
                && beam.level().getEntity(beam.jadeTargetId()) instanceof LivingEntity target && target.isAlive()) {
            lastLock = new Vec3(Mth.lerp(partial, target.xOld, target.getX()),
                    Mth.lerp(partial, target.yOld, target.getY()),
                    Mth.lerp(partial, target.zOld, target.getZ()));
        } else {
            lastLock = beam.getPosition(partial);
        }
        return lastLock;
    }

    void sample(int tick, Vec3 floor) {
        int slot = Math.floorMod(tick, ticks.length);
        ticks[slot] = tick;
        feet[slot] = floor;
    }

    Vec3 at(int tick) {
        int slot = Math.floorMod(tick, ticks.length);
        return ticks[slot] == tick ? feet[slot] : null;
    }

    // 快速移动时，旧火花仍能留在视野中。只检查仍在寿命内的出生点，不按当前柱脚一并裁掉。
    boolean visible(VfxViewport view, int now) {
        for (int i = 0; i < feet.length; i++) {
            if (feet[i] != null && ticks[i] <= now && now - ticks[i] < ticks.length
                    && view.box(feet[i], 1.7, 1, 1.7).visible()) return true;
        }
        return false;
    }

    // 只接收紧贴柱脚的上表面；飞行、跨坑和墙侧不凭空生成地印。
    static Vec3 surface(Level level, Vec3 anchor) {
        var hit = level.clip(new ClipContext(anchor.add(0, .125, 0), anchor.add(0, -.22, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        return hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP ? hit.getLocation() : null;
    }
}
