package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 对应震荡 nodes 和地裂 point。负年龄是预警，余波年龄不参与伤害计算。 */
final class GroundFrame {
    final int type, index, count, wind, charge, interval, duration;
    final double t, age, rem, flash, fade, guard, radius, step, distance, pixel, prep;
    final boolean pulse, danger, next, day;
    final Vec3 o, anchor, eye, up, forward, right, axis, owner;
    final VfxViewport.Rect area;
    int quality;
    private final ThreatVisualEntity visual;
    private GroundTerrain terrain;

    GroundTerrain terrain() {
        if(terrain==null)terrain=GroundTerrain.sample(visual,this);
        return terrain;
    }

    GroundFrame(ThreatVisualEntity v, Camera camera, float partial, VfxViewport view, double pixel, int vent) {
        visual=v;
        type=switch(v.visualId()) {
            case "shock" -> -1;
            case "tectonic_rupture" -> 0;
            case "collapse_field" -> 1;
            case "lair_breach" -> 3;
            case "skull_barrage" -> 4;
            case "death_burst" -> 5;
            default -> 2;
        };
        var tag=v.controlData();
        index=type==3?vent:tag.getInt("index");
        day=type==5 && v.level().isDay();
        wind=tag.getInt("wind");
        duration=max(1,tag.getInt("duration"));
        charge=tag.getInt("charge");
        interval=max(1,tag.getInt("interval"));
        count=type>=3?1:max(1,min(16,v.flags()));
        radius=max(.01,v.radius());
        t=max(0,v.level().getGameTime()-tag.getLong("start")+(double)partial);
        // 一份裂变代理对应四个独立的局部年龄。旗标未到时不能把预警推演成命中。
        double elapsed=t-wind-(type==3?index*interval:0);
        boolean waiting=type==3?(v.flags() & (1<<index))==0:type==4 && v.phase()==ThreatVisualEntity.WARNING;
        age=waiting?min(-.001,elapsed):type==3 || type==4?max(0,elapsed):elapsed;
        next=type==3 && waiting && (index==0 || (v.flags() & (1<<(index-1)))!=0);
        prep=wind==0?1:clamp(t/wind);
        danger=age<(type==1?duration:0);
        pulse=type==1 && age>=0 && danger;
        rem=pulse?age%interval:age;
        flash=type==1?(pulse?(interval<6?.54:cut(.1,5.9,rem)):0):age>=0?cut(.16,type==3?2.85:2.35,age):0;
        double end=charge+(count-1)*interval+duration;
        fade=switch(type) {
            case -1 -> sm(0,min(5,wind),t)*cut(end+3,end+9,age);
            case 0 -> cut(5.7,12,age);
            case 1 -> cut(duration,duration+10,age);
            case 3 -> cut(3,8,age);
            case 4,5 -> age>=duration || v.phase()==ThreatVisualEntity.FADING?0:1;
            default -> cut(2.6,10.3,age);
        };
        anchor=new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));
        o=type==3?LairBreachAction.ventCenter(anchor,index):anchor;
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
        if(type==5)pad=max(5.1,pad);
        if(type==3)pad=max(radius+1.8,pad);
        double high=type==5?4.4:type==4?max(2.4,radius+1):2.4;
        var rect=view==null?VfxViewport.Rect.FULL:view.box(o.add(mid).add(0,1,0),abs(mid.x)+pad,high,abs(mid.z)+pad);
        if(view!=null && type<=2)rect=rect.union(view.box(o.add(mid),abs(mid.x)+radius+.08,radius+.08,abs(mid.z)+radius+.08));
        if(view!=null && type<0 && age<5)rect=rect.union(view.box(owner.add(0,1,0),2,2,2));
        area=rect;
    }
    double local(int i) {return age-charge-i*interval;}
    Vec3 point(int i) {return o.add(axis.scale((i+1)*step));}
}
