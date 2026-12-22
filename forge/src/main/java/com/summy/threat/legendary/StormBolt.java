package com.summy.threat.legendary;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlBrush.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 三稿 dischargeTree。一槽只缓存最近一波局部折点，先导、回击与回亮共用同一路径。 */
final class StormBolt {
    private record Fork(List<Vec3> points,int tier,double strength) {}
    private static final WeakHashMap<ThreatVisualEntity,StormBolt> cache=new WeakHashMap<>();
    private final List<Fork> forks=new ArrayList<>();
    private final int seed;
    private double n(int k){return rand(seed*1789+k);}
    private static void section(Vec3 a,Vec3 b,int seed,int level,double wiggle,List<Vec3> out) {
        if(level==0){out.add(b);return;}
        Vec3 v=b.subtract(a),axis=v.normalize(),side=axis.cross(abs(axis.y)>.89?new Vec3(.5,0,.8):Y).normalize();
        Vec3 bend=side.scale(rand(seed+27)*2-1).add(axis.cross(side).scale(rand(seed+35)*2-1));
        Vec3 p=a.lerp(b,.362+.276*rand(seed)).add(bend.scale(v.length()*wiggle));
        p=new Vec3(p.x,max(b.y-.11*v.y,min(a.y+.11*v.y,p.y)),p.z);
        section(a,p,seed*2+131,level-1,wiggle*.86,out);
        section(p,b,seed*2+207,level-1,wiggle*.86,out);
    }
    private StormBolt(int seed) {
        this.seed=seed;
        Vec3 base=lift(O,.045),top=lift(rad(TAU*n(1),1.14+1.56*n(4)),12.8),prev=top;
        double bearing=TAU*n(810);
        double[] heights={10.9,9.12,7.1,5.24,3.57,2.05,.83};
        var spine=new ArrayList<Vec3>(65);spine.add(top);
        for(int i=0;i<8;i++) {
            Vec3 q=base;
            if(i<7) {
                double h=heights[i]+(n(98+i)-.5)*(i<5?1.13:.59),e=min(1,h*.66);
                Vec3 p=base.lerp(top,h/12.8).add(rad(bearing+2.2*i+1.9*n(819+i),(.23+n(329+i)*.49)*e))
                        .add(rad(bearing,sin(h*.78)*.39*e));
                q=new Vec3(p.x,h,p.z);
            }
            section(prev,q,seed*23+499*(i+1),3,.235,spine);prev=q;
        }
        forks.add(new Fork(spine,0,1));
        for(int i=0;i<7;i++) {
            int k=6+i*8+(int)(n(600+i)*5);
            double y=spine.get(k).y,r=min(1.98,y*.81)*(.46+.71*n(135+i));
            double drop=min(y*.82,.59+r*(.48+.96*n(99+i))),angle=bearing+2.42*i+(n(201+i)-.5)*1.36;
            split(spine.get(k),angle,drop,r,i);
            if(i%2==1)split(spine.get(k-2),angle+3.1,drop*.61,r*.69,i+41);
        }
    }
    private void split(Vec3 p,double angle,double drop,double r,int i) {
        Vec3 q=lift(p.add(rad(angle,r)),-min(drop,p.y-.39));
        Vec3 elbow=lift(p.lerp(q,.42).add(rad(angle+1.57,(n(i+610)-.5)*r*.44)),drop*.12*(n(i+96)-.5));
        var branch=new ArrayList<Vec3>(17);branch.add(p);
        section(p,elbow,seed*893+i*233,3,.191,branch);section(elbow,q,seed*749+i*1367,3,.2,branch);
        forks.add(new Fork(branch,1,.54+.41*n(i+36)));
        for(int j=0;j<(i%3==0?2:1);j++) {
            int k=570+i*413+j*113;
            Vec3 hook=branch.get(3+(int)(n(k)*7));
            Vec3 tip=lift(hook.add(rad(angle+(j==0?-1:1)*(.57+.78*n(k+23)),r*(.23+.38*n(k+284)))),
                    -min(hook.y-.25,drop*(.12+.32*n(k+81))));
            var end=new ArrayList<Vec3>(9);end.add(hook);section(hook,tip,seed*791+k,3,.18,end);
            forks.add(new Fork(end,2,.47+.24*n(k+41)));
        }
    }
    static void draw(ArcStrokes s,int seed,double h) {
        if(h<-.92 || h>2.92)return;
        var tree=cache.get(s.f.v);
        if(tree==null || tree.seed!=seed){tree=new StormBolt(seed);cache.put(s.f.v,tree);}
        for(var fork:tree.forks)if(fork.tier==0 || h<=1.41 && (!s.cheap || h>=0 && fork.tier==1 && s.f.quality==1))
            tree.strip(s,fork,h);
    }
    // boltStrip：折点共用斜切边；宽晕以等弧长采样，在锐角处不叠出亮三角。
    private void strip(ArcStrokes s,Fork fork,double h) {
        boolean pre=h<0;
        double front=sm(-.92,0,h),strike=pre?0:cut(.08,.76,h),after=pre?0:cut(.24,2.88,h),echo=sm(.54,.86,h)*cut(.86,1.46,h);
        double power=fork.strength*(s.f.near?.44:1),delay=.16*(fork.strength-.5)+.042*sin(seed+fork.points.get(0).y*18.9);
        Vec3 last=null,normal=null,offset=null;
        double carry=0,old=0,oldFlash=0;int tier=fork.tier;
        for(int i=0;i<fork.points.size();i++) {
            Vec3 p=fork.points.get(i),world=s.a.add(p);
            double f=1-p.y/12.8,r=(double)i/(fork.points.size()-1),d=s.f.eye.distanceTo(world);
            double ret=pre?0:cut(0,.39,abs(h-.175*(1-f)));
            double fil=sm(f,f+.065,.971*front)*(.31+.56*cut(0,.17,abs(front-f)));
            double flow=tier==0?.46*strike+.57*ret+.48*after+.53*echo:(.78*strike+.43*ret+.33*after)*cut(.29,1.54-.29*tier,h-delay);
            double branch=tier==0?1:pow(1-r,.68),clip=s.f.near?sm(.15,1.48,d):1;
            double size=(tier==0?.094+.023*f:tier==1?.069:.042)*(.94+.11*sin(45.7*f+seed)+.09*sin(61*f+seed*7))
                    *(pre?.39:1+.29*strike+.18*ret)*(.24+.76*branch);
            double w=max(.00235*d,size),gain=power*(pre?fil:flow)*(.41+.59*branch)*clip*size/w;
            Vec3 next=i==fork.points.size()-1?normal:fork.points.get(i+1).subtract(p).cross(s.f.eye.subtract(world)).normalize();
            Vec3 dir=normal==null?next:normal.add(next).normalize();
            Vec3 side=dir.scale(w*(s.fallback==null?1:.3)/max(.68,dir.dot(next)));
            // 与原稿 boltStrip 相同：先导没有白芯；回击和回亮沿同一对斜切边插值。
            double flash=pre?0:(ret+.64*strike+.36*echo)*power*clip;
            if(last!=null && (!pre || p.y>.05)) {
                double body=tier==2?1.09:1.23;
                s.ribbon(last,offset,world,side,tier==0?s.hot:s.c,old*body,gain*body);
                if(tier==0 && max(oldFlash,flash)>.002)
                    s.ribbon(last,offset.scale(.46),world,side.scale(.46),mix(s.hot,0xffffff,.84),oldFlash,flash);
                if(!s.cheap && tier==0) {
                    // 沿主干累计距离，暗段也推进采样相位；近眼保留原曝光。
                    double length=last.distanceTo(world);
                    for(;carry<length;carry+=.098) {
                        double e=(old+(gain-old)*carry/length)*(s.f.near?1:1.2);
                        if(e<.003)continue;
                        Vec3 q=last.lerp(world,carry/length);
                        s.halo(q,.75,s.edge,e*.031);s.halo(q,.251,s.c,e*.088);
                    }
                    carry-=length;
                } else if(!s.cheap && tier==1 && max(old,gain)>.008) {
                    double rim=s.f.near?.29:.38;
                    s.ribbon(last,offset.scale(1.58),world,side.scale(1.58),s.edge,old*rim,gain*rim);
                }
            }
            last=world;normal=next;offset=side;old=gain;oldFlash=flash;
        }
    }
}
