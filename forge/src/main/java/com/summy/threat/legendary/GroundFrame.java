package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 对应震荡 nodes 和地裂 point。负年龄是预警，余波年龄不参与伤害计算。 */
final class GroundFrame {
    final int type, count, wind, charge, interval, duration;
    final double t, age, rem, flash, fade, guard, radius, step, distance, pixel, prep;
    final boolean pulse, danger;
    final Vec3 o, eye, up, forward, right, axis, owner;
    final VfxViewport.Rect area;
    int quality;

    GroundFrame(ThreatVisualEntity v, Camera camera, float partial, VfxViewport view, double pixel) {
        type=switch(v.visualId()) {
            case "shock" -> -1;
            case "tectonic_rupture" -> 0;
            case "collapse_field" -> 1;
            default -> 2;
        };
        var tag=v.controlData();
        wind=tag.getInt("wind");
        duration=max(1,tag.getInt("duration"));
        charge=tag.getInt("charge");
        interval=max(1,tag.getInt("interval"));
        count=max(1,min(16,v.flags()));
        radius=max(.01,v.radius());
        t=max(0,v.level().getGameTime()-tag.getLong("start")+(double)partial);
        age=t-wind;
        prep=wind==0?1:clamp(t/wind);
        danger=age<(type==1?duration:0);
        pulse=type==1 && age>=0 && danger;
        rem=pulse?age%interval:age;
        flash=type==1?(pulse?(interval<6?.54:cut(.1,5.9,rem)):0):age>=0?cut(.16,2.35,age):0;
        double end=charge+(count-1)*interval+duration;
        fade=switch(type) {
            case -1 -> sm(0,min(5,wind),t)*cut(end+3,end+9,age);
            case 0 -> cut(5.7,12,age);
            case 1 -> cut(duration,duration+10,age);
            default -> cut(2.6,10.3,age);
        };
        o=new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));
        var caster=v.level().getEntity(tag.getInt("owner"));
        owner=caster==null?o:caster.getPosition(partial);
        Vec3 path=new Vec3(v.offset());
        axis=path.normalize();step=path.length()/count;
        eye=camera.getPosition();forward=new Vec3(camera.getLookVector());up=new Vec3(camera.getUpVector());
        right=forward.cross(up).normalize();this.pixel=pixel;
        distance=eye.distanceTo(o.add(axis.scale(max(0,min(path.length(),eye.subtract(o).dot(axis))))));
        guard=distance<radius+2 && abs(eye.y-o.y)<2.6?1:.22;
        var mid=path.scale(.5);
        double pad=type<0?max(3.8,2.4*radius):max(radius*1.32,radius+1.3);
        var rect=view==null?VfxViewport.Rect.FULL:view.box(o.add(mid).add(0,1,0),abs(mid.x)+pad,2.4,abs(mid.z)+pad);
        if(view!=null && type<0 && age<5)rect=rect.union(view.box(owner.add(0,1,0),2,2,2));
        area=rect;
    }
    double local(int i) {return age-charge-i*interval;}
    Vec3 point(int i) {return o.add(axis.scale((i+1)*step));}
}
