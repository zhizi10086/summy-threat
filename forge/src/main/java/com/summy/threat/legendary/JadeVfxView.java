package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import com.summy.threat.legendary.VfxViewport.Rect;

/** 一束一帧只解算一次。解析场、独立笔触和环境面光分别判断，锁定与真实命中允许远离柱脚。 */
record JadeVfxView(ThreatVisualEntity entity, JadeVfxFrame frame, Vec3 target, boolean first,
                   Rect field, boolean column, boolean crown, boolean sparks, boolean strike, boolean surface,
                   boolean primary) {
    static JadeVfxView collect(ThreatVisualEntity entity, Camera camera, float partial, VfxViewport view, boolean baseline) {
        JadeVfxFrame frame = JadeVfxFrame.of(entity, partial);
        Vec3 foot = frame.foot(), top = JadeSurfaceLight.orbSource(foot);
        Vec3 middle = foot.lerp(top, .5);
        double half = ThreatVisualEntity.JADE_BEAM_HEIGHT * .5;
        Vec3 target = entity.jadeGround().lock(entity, partial);
        boolean first = !camera.isDetached() && camera.getEntity() != null && entity.jadeTargetId() == camera.getEntity().getId();
        boolean hit = !frame.warning() && frame.contact() >= 0 && frame.contact() < 5;
        boolean crownAlive = frame.exit() < 7.8F;
        double shards = frame.exit() > 0 ? 5.6 : 1.5;
        boolean crown = crownAlive && view.box(top, shards, shards, shards).visible();
        // 自检对照保留整屏绘制、球顶裁切和原来的距离排序。常规构建不启用。
        if (baseline) return new JadeVfxView(entity, frame, target, first, Rect.FULL, true, crown,
                !frame.warning(), hit, true, true);

        Rect shaft = view.box(middle, 2.25, half + 2.25, 2.25);
        Rect seal = frame.exit() < 2.65F ? view.box(target, 1.55, .26, 1.55) : Rect.EMPTY;
        // 柱脚地印也在半径 2.25 的柱体内。球晕最大半径为 .303 × 1.045，保留三倍高斯宽度，
        // 外晕尾部低于一个 8 位色阶的百分之一。十字芒用视图 xy，需按视角外扩。
        double r = (frame.warning() ? .093 + .085 * frame.charge() : .27 + .033 * frame.impact()) * 1.045;
        double radius = 3 * r * Math.max(6.7, view.radialExtent(3.9));
        Rect orb = frame.exit() < 2.15F ? view.box(top, radius, radius, radius) : Rect.EMPTY;
        Rect field = first ? Rect.FULL : shaft.union(seal).union(orb);
        boolean primary = first || seal.visible() || view.box(middle, .85, half + .85, .85).visible();
        boolean sparks = !frame.warning() && entity.jadeGround().visible(view, (int)(frame.age() + frame.exit()));
        boolean strike = hit && view.box(entity.jadeStrike(), 1.9, 2.6, 1.9).visible();
        // 缓存允许小幅移动。给重采前的位移及子面的对角再留出一格。
        double light = JadeSurfaceLight.LIGHT_RADIUS + 1;
        boolean surface = view.box(middle, light, half + light, light).visible();
        if (!field.visible() && !crown && !sparks && !strike && !surface) return null;
        return new JadeVfxView(entity, frame, target, first, field, shaft.visible(), crown, sparks, strike, surface, primary || strike);
    }

    boolean needsDepth() { return field.visible() || crown || sparks || strike; }
    int priority() { return first ? 0 : primary ? 1 : 2; }
}
