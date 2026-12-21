package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 对应四页 snap。施法、停场和独立反馈各自计时，迟入视野不重播；服务端预警不能提前越过首判。 */
final class FieldFrame {
    final ThreatVisualEntity entity;
    final Vec3 o, end, eye, up, forward, drift;
    final double t, age, e, radius, range, scale, power, fade, flash, uptime, charge, rise, settle;
    final double figure, nozzle, born, pixel, guard, distance, seed;
    final int type, duration;
    final boolean fire, poison, magnet, primary, marker, warning, front;
    final VfxViewport.Rect area;
    int quality;

    FieldFrame(ThreatVisualEntity v, Camera camera, float partial, VfxViewport view, double pixel) {
        entity=v;
        type=switch(v.visualId()) {case "flame" -> 0; case "poison" -> 1; case "vampire" -> 2; default -> 3;};
        fire=type==0; poison=type==1; magnet=type==3;
        primary=v.role()==ThreatVisualEntity.PRIMARY;
        marker=v.role()==ThreatVisualEntity.MARKER;
        var data=v.controlData();
        boolean fading=v.phase()==ThreatVisualEntity.FADING;
        warning=v.drawnPhase()==ThreatVisualEntity.WARNING;
        int wind=data.getInt("wind");
        duration=max(1,data.getInt("duration"));
        long now=v.level().getGameTime();
        double elapsed=max(0,now-data.getLong("start")+(double)partial);
        double stop=wind+duration+1.;
        e=fading && primary ? (poison || elapsed<stop ? v.fadeElapsed(partial) : elapsed-stop) : 0;
        double g=max(0,elapsed-e);
        age=primary ? max(0,g-wind) : elapsed;
        double prep=clamp(g/max(1,wind));
        t=!primary || poison ? g : fire ? (warning ? 20*prep : 20+30*clamp(age/duration)+min(1,max(0,age-duration)))
                : warning ? 30*prep : 30+age;
        fade=!primary ? (magnet ? (fading ? 0 : 1) : cut(6.6,7,elapsed))
                : type<2 ? cut(0,10,e) : sm(0,5,t)*cut(7.65,10,e);
        range=max(.01,v.radius());
        radius=fire ? (warning ? .8 : range*clamp(age/duration)) : range;
        scale=fire ? 1 : range/3;
        power=fire ? sm(0,19.75,t) : sm(.2,30,t);
        rise=sm(3,18.85,t);
        settle=warning && fading ? 0 : sm(18.6,21.18,t);
        charge=fire ? sm(1,13,t)*cut(20.08,21.62,t)*cut(0,3.25,e) : 0;
        figure=max(.65,min(2.5,data.getFloat("height")/1.95));
        nozzle=.1+.06*clamp((figure-1)/.8);
        seed=data.getInt("index")*1.73;
        uptime=warning ? 0 : (.49+.51*sm(0,2.5,age))*(magnet?cut(8,10,e):cut(5,9.66,e));
        flash=warning ? 0 : fire ? cut(.15,4.75,t-20) : type==2 ? cut(.12,4,age%max(1,data.getInt("interval")))*cut(0,3,e) : 0;
        var owner=v.level().getEntity(data.getInt("owner"));
        var victim=v.level().getEntity(data.getInt("victim"));
        Vec3 base=v.position(), finish=base.add(new Vec3(v.offset()));
        if (primary && (fire || poison) && !fading && owner!=null) base=feet(owner,partial);
        if (marker && owner!=null) base=chest(owner,partial);
        if (!primary && !marker) {
            if (magnet && victim!=null) base=chest(victim,partial);
            if (!magnet && owner!=null) finish=chest(owner,partial);
        }
        o=base; end=primary || marker ? base : finish;
        born=v.jump==Long.MIN_VALUE ? g : min(g,max(0,now-v.jump+(double)partial-e));
        drift=poison ? o.subtract(v.fieldPast(5,o)).scale(1/scale) : Vec3.ZERO;
        eye=camera.getPosition(); forward=new Vec3(camera.getLookVector()); up=new Vec3(camera.getUpVector());
        this.pixel=pixel;
        distance=eye.distanceTo(o);
        front=distance<(fire?radius+1.8:range+1) && abs(eye.y-o.y)<2.6;
        guard=front ? 1 : type<2 ? .26 : .22;
        double pad=fire ? max(3*figure,radius+4.3) : range*1.4;
        Vec3 half=end.subtract(o).scale(.5);
        area=view==null ? VfxViewport.Rect.FULL : primary ? view.box(o.add(0,fire?2:1,0),pad,fire?5:2.8,pad)
                : view.box(o.add(half),abs(half.x)+1,abs(half.y)+1,abs(half.z)+1);
    }
    private static Vec3 feet(Entity entity,float f) {
        Vec3 pos=position(entity,f);
        return pos.distanceToSqr(entity.position())>4 ? entity.position() : pos;
    }
    private static Vec3 chest(Entity entity,float f) { return feet(entity,f).add(0,entity.getBbHeight()*.52,0); }
}
