package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 服务端相位决定是否能画阵，所有笔触都相对于同一个场心或脚底。 */
final class ControlFrame {
    final ThreatVisualEntity entity;
    final boolean field, guard, active, cheap, body, caster, bridge;
    final Vec3 center, eye, focus, hand, other, goal, forward, side, right, up, look;
    final double t, age, rel, radius, height, power, warning, peak, strength, film, pin, boom, raised;
    final VfxViewport.Rect area;
    final CompoundTag data;
    final float partial;
    Vec3 touch = Vec3.ZERO, impact = Vec3.ZERO;
    double caught, hit;

    ControlFrame(ThreatVisualEntity e, Camera camera, float partial, VfxViewport view, double lens) {
        entity = e;
        this.partial = partial;
        this.lens = lens;
        data = e.controlData();
        field = e.visualId().equals("magnetic_field");
        active = e.phase() != ThreatVisualEntity.WARNING;
        boolean ended = e.phase() == ThreatVisualEntity.FADING;
        rel = ended ? e.fadeElapsed(partial) : -1;
        double ageNow = e.progress() + (ended ? rel + 1 : partial);
        int windup = max(1, data.getInt("windup"));
        // 仅将可配置前摇缩放到预览 40 刻，场内流速和退场均按真实刻。
        t = field ? (active ? 40 + ageNow - windup : min(40, ageNow * 40 / windup)) : ageNow;
        age = t - 34;
        var player = ended ? null : e.level().getEntity(e.skillTargetId());
        var owner = ended ? null : e.level().getEntity(data.getInt("caster"));
        height = player == null ? 1.04 : .58 * player.getBbHeight();
        center = player == null || (!field && !active && e.flags()!=0) ? e.position()
                : position(player, partial).add(0, field ? height : 0, 0);
        eye = camera.getPosition().subtract(center);
        guard = field ? eye.length() < e.radius() : player == camera.getEntity() && (!camera.isDetached() || eye.lengthSqr() < 5);
        cheap = eye.lengthSqr() > 36*36 || net.minecraft.client.Minecraft.getInstance().options.particles().get()
                == net.minecraft.client.ParticleStatus.MINIMAL;
        right = new Vec3(camera.getLeftVector()).scale(-1);
        up = new Vec3(camera.getUpVector());
        look = new Vec3(camera.getLookVector());
        goal = data.contains("lockX") ? point(data,"lock") : new Vec3(0, height, 0);
        // 多部件龙用头部实体，其他模型以眼位为准；未跟踪施法者时使用服务端眼位快照。
        Entity part = owner instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon ? dragon.head : owner;
        Vec3 head = part == null ? new Vec3(e.offset()) : position(part,partial)
                .add(0,part == owner ? part.getEyeHeight() : part.getBbHeight() * .5,0).subtract(center);
        Vec3 aim = goal.subtract(head).multiply(1,0,1);
        forward = aim.lengthSqr() < 1e-5 ? new Vec3(0,0,1) : aim.normalize();
        side = new Vec3(forward.z,0,-forward.x);
        raised = field ? sm(0,30,t)*cut(40,51,t) : sm(1,26,t)*cut(33,46,t);
        double scale = part == null ? 1 : min(2.5,max(.52,part.getBbHeight()/2.9));
        // 双侧只作蓄光；达到峰值时统一收束在头部前上方，光源和引线不再偏到假想手掌。
        double reach = part == null ? .65 : min(2.4,part.getBbWidth()*.5 + .28*scale);
        focus = head.add(forward.scale(reach)).add(0,.22*scale,0);
        double spread = (field ? cut(24,39,t) : cut(23,32,t))*.65*scale;
        hand = focus.subtract(side.scale(spread));
        other = focus.add(side.scale(spread));
        peak = sm(27,32,t)*cut(32,34,t);
        power = field ? sm(0,19,t)*(.46+.53*sm(15,39,t))*cut(40,47,t)
                : sm(0,8,t)*(.34+.33*sm(13,30,t)+.33*peak)*cut(32,34,t);
        warning = field ? sm(5,36,t)*cut(40,42,t) : sm(0,6,t)*cut(20,31,t);
        strength = !active ? 0 : field ? sm(40,42,t)*cut(0,15,rel) : sm(.7,2.55,age)*cut(0,16,rel);
        radius = field ? e.radius()*(1-.68*sm(1,16,rel)) : 0;
        film = field ? (.21*warning+strength)*(1+.44*sm(39,40,t)*cut(40,47,t)) : 0;
        pin = !field && !ended && data.contains("press") ? cut(0,4.5,t-data.getInt("press")) : 0;
        boom = !field && active ? sm(-.3,1.35,age)*cut(1.35,6.7,age) : 0;
        double margin = field ? max(radius+1.6, 5.4) : 4;
        var base = view.box(center,margin,margin,margin);
        body = base.visible();
        var source = power > 0 ? view.box(center.add(focus),5*scale,5*scale,5*scale) : VfxViewport.Rect.EMPTY;
        caster = source.visible();
        Vec3 span = focus.subtract(goal).scale(.5);
        bridge = !field && t>32.4 && t<45 && rel<0 && view.box(center.add(goal).add(span),
                abs(span.x)+2,abs(span.y)+2,abs(span.z)+2).visible();
        area = base.union(source);
    }

    final double lens;
    boolean visible() { return rel < (field?15:16) && (area.visible() || bridge); }
    Vec3 point(CompoundTag n, String key) {
        return new Vec3(n.getDouble(key+"X"),n.getDouble(key+"Y"),n.getDouble(key+"Z")).subtract(center);
    }
    static Vec3 position(Entity e,double f) {
        return new Vec3(e.xOld,e.yOld,e.zOld).lerp(e.position(),f);
    }
    static double clamp(double v) { return max(0,min(1,v)); }
    static double sm(double a,double b,double x) {
        double f=clamp((x-a)/(b-a));
        return f*f*(3-2*f);
    }
    static double cut(double a,double b,double x) { return 1-sm(a,b,x); }
}
