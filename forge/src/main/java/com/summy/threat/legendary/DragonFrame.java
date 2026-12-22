package com.summy.threat.legendary;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.MotionRenderer.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ThreatVisualEntity.*;
import static java.lang.Math.*;

/** 龙体只驱动装饰。翼压用起手快照，威仪按候选、落印和持续状态分别裁剪。 */
final class DragonFrame {
    private DragonFrame() {}
    static boolean assemble(MotionRenderer f,List<Part> out,Vec3 origin){
        var v=f.v;
        switch(v.visualId()){
            case "wing_gale" -> {
                if(f.h<8 && (v.phase()!=FADING || f.fired))
                    part(f,out,Kind.GALE,origin,f.r+1,4,null);
            }
            case "frightful_presence" -> {
                if(v.role()==MARKER){
                    Entity target=v.level().getEntity(v.skillTargetId());
                    if(f.now>=f.tag.getLong("end") || v.phase()==FADING || target==null || !target.isAlive())return true;
                    if(f.t<9)part(f,out,Kind.PRESS,origin,4,5,target);
                    if(!own(target))part(f,out,Kind.FEAR,target.getPosition(f.partial),2,4,target);
                }else if(f.h<5.75){
                    part(f,out,Kind.HALO,f.anchor,f.r+1,1,null);
                    double y=v.intensity(),drop=sm(-.1,4.8,f.h);
                    part(f,out,Kind.SKY,f.anchor.add(0,y-(y-1.7)*drop,0),f.r+2,4,null);
                    if(f.owner!=null)part(f,out,Kind.HEAD,head(f),7,6,f.owner);
                    if(!f.fired)for(int id:v.targetIds()){
                        Entity target=v.level().getEntity(id);
                        if(target!=null && target.isAlive())part(f,out,Kind.WARN,target.getPosition(f.partial),2,4,target);
                    }
                }
            }
            case "dragonheart_ignition" -> {
                if(v.phase()!=FADING && f.t<f.duration && f.owner!=null && f.owner.isAlive())
                    part(f,out,Kind.HEART,body(f),7,6,f.owner);
            }
            default -> {return false;}
        }
        return true;
    }
    private static void part(MotionRenderer f,List<Part> out,Kind kind,Vec3 a,double radius,double height,Entity actor){
        if(f.view!=null && !f.view.box(a,radius,height,radius).visible())return;
        Part p=new Part(f,kind,a,a);p.subject=actor;out.add(p);
    }
    static boolean own(Entity target){
        Minecraft mc=Minecraft.getInstance();
        return target==mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }
    static Vec3 head(MotionRenderer f){
        if(f.owner instanceof EnderDragon d && d.head.position().distanceToSqr(d.position())<256)
            return d.head.getBoundingBox().getCenter().add(d.head.getPosition(f.partial).subtract(d.head.position()));
        return f.owner.getPosition(f.partial).add(0,f.owner.getBbHeight()*.94,0);
    }
    static Vec3 body(MotionRenderer f){
        if(f.owner instanceof EnderDragon d){
            DragonBodyShell shell=DragonBodyShell.of(d,0,f.partial);
            if(shell!=null && shell.center().distanceToSqr(d.getPosition(f.partial))<256)return shell.center();
        }
        return f.owner.getPosition(f.partial).add(0,f.owner.getBbHeight()*.5,0);
    }
    static double gain(Part p){
        var f=p.f;
        return switch(p.kind){
            case GALE -> f.fired?1.7*cut(.49,4.6,f.h):.34*sm(-11,-.7,f.t-f.wind);
            case HEAD -> f.fired?1.37*cut(.22,5,f.h):.25+.32*sm(4,24,f.t)+1.33*sm(-11,-.7,f.t-f.wind);
            case HEART -> .52+2.45*cut(.85,8.5,f.t);
            default -> 0;
        };
    }
}
