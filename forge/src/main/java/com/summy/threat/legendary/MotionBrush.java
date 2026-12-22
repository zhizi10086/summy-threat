package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** motion-lab 与 ember-lab：保留原稿双面镜片、宽尾、窄芯及结构节奏。 */
abstract class MotionBrush extends WorldStrokeBrush {
    static final int ICE=0x89cfff,VIOLET=0x917aff,PEARL=0xe2f9ff,GOLD=0xffba35,SUN=0xffec9b,
            RED=0xff4b31,BLUSH=0xffab74,PALE=0xfff7d6,AMB=0xff9c25;
    static final double TAU=2*PI;
    final MotionRenderer.Part part;
    final MotionRenderer f;
    final Vec3 o,right,up;
    final boolean lite,low,hit;
    final double h,t,r,u;
    MotionBrush(MotionRenderer.Part p,VertexConsumer b,Matrix4f m){
        super(p.f.eye,p.f.anchor,p.f.up,p.f.forward,0,p.f.pixel,b,m);
        part=p; f=p.f; o=p.a; right=f.right; up=f.up;
        lite=p.quality>0; low=p.quality>1; t=f.t;h=f.h;r=f.r;hit=f.fired;
        u=clamp(t/max(1,f.wind));
    }
    static double rnd(double s){double n=sin(s*12.9898+78.233)*43758.5453;return n-floor(n);}
    static Vec3 dir(double a){return new Vec3(cos(a),0,sin(a));}
    Vec3 pt(double d,double a,double y){return o.add(cos(a)*d,y,sin(a)*d);}
    void silk(Vec3 a,Vec3 b,double w,double v,int c,int k,double x,double y){
        if(max(x,y)<.004)return;
        Vec3 side=b.subtract(a).cross(f.eye.subtract(a)).normalize();
        if(side==Vec3.ZERO)return;
        // 裂界近景保留原稿 0.003 格细尾，最小像素宽度仅用于远景和其他技能。
        double minWidth=(part.kind==MotionRenderer.Kind.RING || part.kind.dragon() || part.kind.defense() || part.kind.status()) && !lite?0:min(.067,f.pixel*f.eye.distanceTo(a)*1.32);
        if(!lite)ribbon(a,side.scale(w*4.5),b,side.scale(v*4.5),c,x*.19,y*.19);
        ribbon(a,side.scale(max(w,minWidth)),b,side.scale(max(v,minWidth)),k,x,y);
    }
    void glow(Vec3 p,double w,double v,int c,double a,boolean flat){
        if(a<.003 || fallback!=null)return;
        Vec3 x=flat?new Vec3(w,0,0):right.scale(w),y=flat?new Vec3(0,0,v):up.scale(v);
        quad(p.subtract(x).subtract(y),p.subtract(x).add(y),p.add(x).add(y),p.add(x).subtract(y),c,a,11);
    }
    void star(Vec3 p,double w,int c,double a){
        glow(p,w,w,c,.28*a,false);glow(p,w,.05*w,c,.84*a,false);glow(p,.125*w,.4*w,PALE,.96*a,false);
    }
    void arc(double d,double a,double b,double y,double w,int c,double alpha){
        if(d<.015 || b<=a || alpha<.003)return;
        int n=max(3,min(240,(int)ceil((b-a)*(low?3:lite?5:9)*sqrt(d))));
        Vec3 last=dir(a);
        for(int j=1;j<=n;j++){
            Vec3 next=dir(a+(b-a)*j/n),base=o.add(0,y,0),p=base.add(last.scale(d)),q=base.add(next.scale(d));
            if(!lite)ribbon(p,last.scale(3.5*w),q,next.scale(3.5*w),c,.24*alpha,.24*alpha);
            double thick=max(w,min(.11,f.pixel*part.distance*1.7));
            ribbon(p,last.scale(thick),q,next.scale(thick),c,alpha,alpha);last=next;
        }
    }
    // motion / ember 的 wake：十六片连成一整段，弧高与底边强度使用同一个正弦包络。
    void wake(double d,double a,double y,double height,int color,double amp,double span){
        if(lite || height<.01 || amp<.005)return;
        Vec3 base=pt(d,a-span*.5,y),top=pt(.986*d,a-span*.5,y);
        double last=0;
        for(int j=1;j<=16;j++){
            double angle=a+span*(j/16.-.5),weight=sin(PI*j/16);
            Vec3 next=pt(d,angle,y),upper=pt(.986*d,angle,y+height*weight);
            curtain(base,next,upper,top,color,amp*last,amp*weight);
            base=next;top=upper;last=weight;
        }
    }
    void shard(Vec3 p,Vec3 axis,Vec3 side,double w,double v,double a,int c,int k,double turn){
        if(a<.005)return;
        Vec3 top=p.add(axis.normalize().scale(v)),bot=p.subtract(axis.normalize().scale(.86*v));
        Vec3 left=p.subtract(side.scale(w)),edge=p.add(side.scale(w));double g=.5+.5*sin(turn);
        quad(top,left,bot,bot,c,(.18+.33*g)*a,5);quad(top,edge,bot,bot,k,(.66-.49*g)*a,5);
        silk(top,left,.024,.012,c,k,a,.68*a);silk(left,bot,.012,.002,k,k,a,.26*a);
        if(!lite){silk(top,edge,.019,.009,c,k,.6*a,.34*a);glow(p,w*2.8,v*1.4,c,a*.24,false);}
    }
    // 与预览的 Math.imul 和无符号右移一致，保持每根锋线的起止半径、火舌与碎片寿命。
    static double emberRand(int seed){return ControlBrush.rand(seed);}
    // 根和尖固定在世界坐标；只把横轴转向相机，火焰轮廓交由局部流噪裁切。
    void tongue(Vec3 root,Vec3 tip,double width,int color,double gain,int seed){
        if(gain<=.005)return;
        Vec3 n=tip.subtract(root).cross(f.eye.subtract(root));
        Vec3 axis=(n.lengthSqr()<1e-8?right:n.normalize()).scale(width);
        timed(root.subtract(axis),tip.subtract(axis),tip.add(axis),root.add(axis),color,gain,32+seed%157,t);
    }
}
