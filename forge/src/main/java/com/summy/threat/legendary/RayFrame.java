package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 对应预览 snap()。用游戏时钟恢复晚进入视野的阶段，禁止预警代理自行推演发射。 */
final class RayFrame {
    final Vec3 o, end, dir, u, v, normal, eye, right, up, forward;
    final double length, t, charge, guard, blur, pixel;
    final boolean sonic, verdict, wall, front, cheap, visible;
    // 从相机到真实有限线段的距离；同距时固定按代理排序，避免精细档在重合射线间跳动。
    final double distance;
    final int visualKey;
    final ListTag hits;
    final VfxViewport.Rect area;

    RayFrame(ThreatVisualEntity e, Camera camera, float partial, VfxViewport screen, double pixel) {
        var data = e.controlData();
        o = RayVisuals.point(data);
        Vec3 axis = new Vec3(e.offset());
        end = o.add(axis);
        length = axis.length();
        dir = axis.normalize();
        // 保留原预览横截面朝上，接近竖直时用另一根轴，避免零向量。
        u = abs(dir.y) < .999 ? new Vec3(0,1,0).subtract(dir.scale(dir.y)).normalize() : new Vec3(1,0,0).cross(dir).normalize();
        v = dir.cross(u);
        wall = data.contains("face");
        normal = wall ? Vec3.atLowerCornerOf(Direction.from3DDataValue(data.getInt("face")).getNormal()) : Vec3.ZERO;
        eye = camera.getPosition();
        right = new Vec3(camera.getLeftVector()).scale(-1);
        up = new Vec3(camera.getUpVector());
        forward = new Vec3(camera.getLookVector());
        this.pixel = pixel;
        sonic = e.visualId().equals("sculk_sonic");
        verdict = e.visualId().equals("verdict_ray");
        boolean aim = e.phase() == ThreatVisualEntity.WARNING;
        int wind = data.getInt("wind");
        double g = e.level().getGameTime() - data.getLong("fire") + partial;
        t = RayTiming.age(aim ? max(-wind, min(-.001, g)) : max(0, g), wind, !verdict && !sonic, sonic);
        double w = sonic ? wind : verdict ? 22 : 25;
        charge = sm(-w, -w+3, t) * (.33+.67*sm(verdict ? -13 : -10, -.55, t));
        double along = max(0,min(length,eye.subtract(o).dot(dir)));
        visualKey = e.getId();
        distance = eye.distanceTo(o.add(dir.scale(along)));
        cheap = distance > 28;
        front = distance < 1.1 && forward.dot(dir) < -.65;
        guard = front ? 1 : .75 * cut(.8,2.4,distance);
        hits = data.getList("hits", Tag.TAG_COMPOUND);
        var mc = Minecraft.getInstance();
        boolean hit = false, near = false;
        if (!aim && !sonic && mc.player != null && camera.getEntity() == mc.player && !camera.isDetached()
                && !mc.player.isSpectator() && !mc.player.isCreative() && mc.player.isAlive()) {
            int id = mc.player.getId();
            for (int i=0; i<hits.size(); i++) hit |= hits.getCompound(i).getInt("id") == id;
            for (int p : data.getIntArray("near")) near |= p == id;
        }
        blur = (hit ? .055 : near ? .013 : 0) * (verdict ? 1.07 : .90) * cut(.12,hit ? 2.6 : 1.6,t);
        double margin = sonic ? (aim ? .3 : 2.1) : 6;
        area = screen == null ? VfxViewport.Rect.FULL : screen.box(o.lerp(end,.5),
                abs(axis.x)*.5+margin,abs(axis.y)*.5+margin,abs(axis.z)*.5+margin);
        visible = length > .001 && e.phase()!=ThreatVisualEntity.FADING && data.contains("fire") &&
                (area.visible() || blur>0) && (aim || t < (sonic ? RayTiming.sonicLifetime(length) : verdict ? 10 : 8));
    }
}
