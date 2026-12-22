package com.summy.threat.legendary;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ThreatVisualEntity.*;
import static java.lang.Math.*;

/** 电涌用逐波时钟，惩戒用命中快照，守护和锁链只有连接期间追踪两端。 */
final class ArcFrame {
    final ThreatVisualEntity v;
    final String id;
    final boolean beam, ended, sprint, near;
    final int wind, interval, index, fired, count, seed, links;
    final double t, age, fade, radius, flash, pixel, distance, local;
    final Vec3 o, end, foot, eye, up, forward, right, anchor;
    final VfxViewport.Rect area;
    int quality;
    boolean peripheral;

    ArcFrame(ThreatVisualEntity v,Camera camera,float partial,VfxViewport view,double pixel) {
        this.v=v; this.pixel=pixel; id=v.visualId();
        var tag=v.controlData();
        beam=v.role()==BEAM; ended=v.phase()==FADING; sprint=id.equals("storm") && v.role()==PRIMARY;
        wind=tag.getInt("wind"); interval=max(1,tag.getInt("interval")); index=tag.getInt("index");
        count=max(1,tag.getInt("count")); fired=tag.getInt("fired"); links=max(14,min(15,tag.getInt("links")));
        seed=83455+index*1349+(int)tag.getLong("born")*743+tag.getInt("owner")*6659;
        local=v.tickCount+partial;
        t=tag.contains("start")?max(0,v.level().getGameTime()-tag.getLong("start")+(double)partial):local;
        age=id.equals("storm") && !sprint?t-wind-(fired-1)*interval:t;
        fade=v.fadeElapsed(partial); radius=max(.01,v.radius());
        eye=camera.getPosition(); up=new Vec3(camera.getUpVector()); forward=new Vec3(camera.getLookVector());
        right=forward.cross(up).normalize(); anchor=v.getPosition(partial);
        var source=v.level().getEntity(tag.getInt("owner"));
        var target=v.level().getEntity(tag.contains("victim")?tag.getInt("victim"):v.skillTargetId());
        Vec3 a=v.position(),b=a.add(new Vec3(v.offset()));
        boolean tether=id.equals("gravity_tether"),guardian=id.equals("guardian");
        if(beam && (tether || guardian)) {
            if(tether){Vec3 tmp=b; b=a; a=tmp;}
            // 断开后使用服务器最后一次真实两端，碎扣不再追人。
            if(!ended) {
                double factor=guardian?.52:.5;
                if(target!=null)a=target.getPosition(partial).add(0,target.getBbHeight()*factor,0);
                if(source!=null)b=source.getPosition(partial).add(0,source.getBbHeight()*factor,0);
            }
        } else if(!beam) {
            // 冲刺电弧和 LevelRenderer 的实体使用同一组插值起点。
            if(sprint && target!=null)a=new Vec3(target.xOld,target.yOld,target.zOld).lerp(target.position(),partial);
            else if(target!=null && (guardian || v.phase()==WARNING && id.equals("storm")))a=target.getPosition(partial);
            else if(v.phase()==WARNING && !id.equals("storm"))a=anchor;
            b=a;
        }
        o=a; end=b; foot=target!=null?target.getPosition(partial):a.add(0,-1,0);
        Vec3 span=b.subtract(a),half=span.scale(.5);
        distance=eye.distanceTo(a.add(span.scale(clamp(eye.subtract(a).dot(span)/max(.0001,span.lengthSqr())))));
        near=distance<2.3;
        boolean bolt=id.equals("storm") && !sprint && v.phase()!=WARNING;
        flash=bolt && fired>0 && age>=0?cut(.08,1.88,age)*(near?.44:1):0;
        double pad=beam?2.4:sprint?2:bolt?max(radius+1,5):max(radius+.6,2.5);
        var rect=view==null?VfxViewport.Rect.FULL:view.box(a.add(half).add(0,bolt?4.5:0,0),
                abs(half.x)+pad,abs(half.y)+(bolt?9:3.5),abs(half.z)+pad);
        if(view!=null && sprint && v.stormTrail()!=null)for(var f:v.stormTrail().fragments())
            rect=rect.union(view.box(f.center().add(0,v.stormTrail().height*.4,0),3,1.6+v.stormTrail().height*.5,3));
        area=rect;
    }
    boolean visible() {
        if(ended)return sprint?fade<5:beam && id.equals("gravity_tether") && fade<4.5;
        return switch(id) {
            case "guardian" -> !beam || t<7;
            case "gravity_tether" -> beam?t<interval:t<wind && v.phase()==WARNING;
            case "chain_punishment" -> fired==0?t<wind:t<(beam?min(3.7,interval*1.15+.64):min(3.6,interval+.53));
            default -> sprint || fired<count || age<8;
        };
    }
}
