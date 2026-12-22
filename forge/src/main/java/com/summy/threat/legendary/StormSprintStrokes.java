package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;

import static com.summy.threat.legendary.ControlBrush.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 电涌冲刺：肩背和腰部短放电，两侧沿实际脚点后掠，旧弧不跟随当前朝向旋转。 */
final class StormSprintStrokes {
    private final ArcStrokes s;
    private final ArcFrame f;
    private final StormSprintTrail trail;
    private final double half, height;

    StormSprintStrokes(ArcStrokes strokes, StormSprintTrail trail) {
        s=strokes; f=s.f; this.trail=trail;
        half=max(.12,trail.width*.5); height=max(.2,trail.height);
    }

    void draw() {
        Vec3 heading=trail.heading();
        double speed=0;
        int now=f.v.tickCount;
        for(var piece:trail.fragments()) {
            Vec3 start=piece.start(),delta=piece.end().subtract(start);
            if(delta.horizontalDistanceSqr()>.00001)heading=new Vec3(delta.x,0,delta.z).normalize();
            double age=f.local-piece.born();
            speed=max(speed,min(1,delta.length()*3.6)*cut(.75,2.7,age));
            Vec3 end=piece.visibleEnd(now,s.a);
            if(start.distanceToSqr(end)<.0001)continue;
            double power=cut(0,piece.expires()-piece.born(),age);
            if(power<.015)continue;
            int seed=f.v.getId()*457+(piece.born()*2+piece.part())*881;
            // 每片用自己的运动法线；越旧越散，腰迹先断成细电，两翼长短不同。
            Vec3 side=heading.cross(Y);
            double lift=height*(.45+.055*(rand(seed)-.5)),spread=half+.04;
            Vec3 p=lift(start,lift),q=lift(end,lift);
            arc(p,q,.083,s.hot,power*1.14,seed,.064,4);
            if(s.cheap)continue;
            s.halo(q,.41,s.c,.32*power);
            if(piece.onGround())s.ground(start,.76,s.edge,.29*power);
            for(int sign=-1;sign<=1;sign+=2) {
                int key=seed+sign*73;
                double gain=power*(.56+.41*rand(key));
                double y=height*(.66+.087*sign+.06*(rand(key+6)-.5));
                Vec3 root=lift(end,y).add(side.scale(sign*spread));
                Vec3 tail=lift(start,y-height*(.045+.06*rand(key+2))).add(side.scale(sign*(spread+.07+.13*rand(key+1))));
                arc(root,tail,.061,s.c,gain,key,.046,4);
                if(rand(key+3)>.57) {
                    Vec3 spark=tail.add(side.scale(sign*(.05+.18*rand(key+4)))).subtract(heading.scale(.09));
                    s.line(tail,spark,.024,s.hot,gain*.82);
                    s.halo(spark,.091,s.c,gain*.55);
                }
            }
        }
        if(!f.ended)body(heading,speed);
    }

    // 贴体用同帧脚点；贴眼时减少笔数和曝光，不把整组识别光切掉。
    private void body(Vec3 heading,double speed) {
        Vec3 side=heading.cross(Y);
        double power=(f.near?.37:1)*(.65+.35*speed);
        Vec3 hip=lift(s.a,height*.45),back=lift(s.a,height*.74).subtract(heading.scale(half*.72));
        if(trail.grounded)s.ground(s.a,half+.91,s.c,.38*power);
        s.halo(hip,.52,s.c,.52*power);
        s.halo(back,.46,s.c,.47*power);
        for(int sign=-1;sign<=1;sign+=2) {
            double phase=f.local*.55+sign*1.3;
            int seed=f.v.getId()*763+(int)floor(phase)*131+sign;
            Vec3 shoulder=back.add(side.scale(sign*(half+.035))).add(0,height*.045*sin(phase),0);
            Vec3 elbow=lift(s.a,height*(.51+.055*cos(phase))).add(side.scale(sign*(half+.105)))
                    .subtract(heading.scale(.05+speed*.24));
            Vec3 ankle=lift(s.a,height*.14).add(side.scale(sign*half*.86)).subtract(heading.scale(half*.76));
            arc(shoulder,elbow,.077,s.c,power,seed,.10,5);
            if(s.cheap || f.near)continue;
            arc(back,shoulder,.073,s.hot,power*.92,seed+367,.058,4);
            arc(elbow,ankle,.048,s.c,power*.75,seed+511,.106,6);
            Vec3 wisp=elbow.subtract(heading.scale(.15+.45*speed)).add(side.scale(sign*.12));
            arc(elbow,wisp,.05,s.c,power*.8,seed+17,.062,4);
            s.halo(shoulder,.235,s.c,.59*power);
        }
    }

    // 原稿 crack 的宽晕、彩线和窄芯；只沿电弧法面抖动，不沿运动方向回折。
    private void arc(Vec3 from,Vec3 to,double width,int color,double brightness,int seed,double jitter,int count) {
        Vec3 axis=to.subtract(from).normalize();
        Vec3 side=ArcStrokes.side(axis),up=axis.cross(side);
        Vec3 last=from;
        if(s.cheap)count=3;
        for(int i=1;i<=count;i++) {
            double u=(double)i/count;
            int k=seed+i*47;
            double amp=jitter*(.45+.55*sin(PI*u));
            Vec3 next=i==count?to:from.lerp(to,u).add(side.scale((rand(k)-.5)*2*amp))
                    .add(up.scale((rand(k+13)-.5)*1.6*amp));
            if(!s.cheap)s.line(last,next,width*2.65,s.edge,brightness*.38);
            s.line(last,next,width,color,brightness);
            if(!s.cheap && width>.064)s.line(last,next,width*.36,s.hot,brightness*.84);
            last=next;
        }
    }
}
