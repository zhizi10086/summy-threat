package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlBrush.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** drawBarrage 与 traceCircle 共用世界平面笔刷。投影半径恒定，内圈与笔锋只表达时间。 */
final class BurstStrokes extends WorldStrokeBrush {
    private static final int SOUL=0x128bce,CYAN=0x45f2dd,WHITE=0xcefffb;
    private static final int DARK=0x4b724c,TINT=0x94c87d,HOT=0xe4ffbd;
    private final GroundFrame f;
    private final Vec3 o,c;
    private final double r,h,t;
    private final boolean lite;

    BurstStrokes(GroundFrame a,VertexConsumer b,Matrix4f fallback) {
        super(a.eye,a.anchor,a.up,a.forward,a.guard,a.pixel,b,fallback);
        f=a;o=a.o;c=lift(o,.9);r=a.radius;h=a.age;t=a.t;lite=a.quality>0;
    }
    void draw() {
        if(f.type==4)barrage();
        else {
            traceCircle();
            if(h<0)gather();else burst();
        }
    }
    private void glow(Vec3 p,double w,int color,double power) {
        stroke(p,p,fallback!=null?w*.48:w,color,power,9);
    }
    private void arc(double y,double radius,double a,double end,double width,int color,double power,double tail) {
        if(radius<=0 || max(power,tail)<.003 || abs(end-a)<.00001)return;
        double w=min(radius,max(width,f.pixel*f.distance*.47));
        Vec3 center=lift(o,y);
        int n=(int)ceil(abs(end-a)/(lite?.068:.032));
        Vec3 p=center.add(rad(a,radius-w)),q=center.add(rad(a,radius+w));
        for(int j=1;j<=n;j++) {
            double theta=a+(end-a)*j/n;
            Vec3 u=center.add(rad(theta,radius-w)),v=center.add(rad(theta,radius+w));
            // 原版闪电材质剔除背面。正向增角时反转绕序，让地面弧从上方可见。
            double gain=power+(tail-power)*(j-.5)/n;
            if(fallback!=null && end>a)quad(q,p,u,v,color,gain,8);
            else quad(p,q,v,u,color,gain,8);
            p=u;q=v;
        }
    }
    private void ring(double y,double outer,double width,int color,double power) {
        double half=min(width,outer)*.5;
        arc(y,outer-half,0,TAU,half,color,power,power);
    }
    static double travel(int n,double age) {return sm(-.14,4.65+1.86*rand(n+2),age);}
    static Vec3 haze(GroundFrame a,int n,int i,double v) {
        return a.o.add(rad(i*2.399963,a.radius*(.14+(.34+.41*rand(n+1))*v)))
                .add(0,.14+(.32+.52*rand(n+4))*sin(v*PI*.86),0);
    }
    private void barrage() {
        if(h<0) {
            double power=sm(0,3,t)*(.52+.27*sm(.64,1,f.prep));
            ring(.046,r,.093,TINT,power);
            ring(.06,.82*r*(1-f.prep),.13,HOT,power);
            if(!lite) {
                for(int i=0;i<12;i++)arc(.05,r-.29,TAU*i/12-.11,TAU*i/12+.11,.1,DARK,power*.6,power*.6);
                glow(lift(o,.1),.26,HOT,power*.83);
            }
            return;
        }
        double blast=sm(-.15,.23,h)*cut(.95,4.85,h);
        ring(.044,r,.095,TINT,.35*cut(.6,6,h));
        ring(.078,r*(.15+.85*sm(0,3.25,h)),.16,HOT,.92*blast);
        glow(lift(o,.4),.97*(1+.35*sm(0,2.1,h)),HOT,.83*blast);
        if(f.quality==2)return;
        for(int i=0;i<10;i++) {
            int n=(f.index+2)*723+i*57;
            Vec3 p=haze(f,n,i,travel(n,h));
            double d=min(r,sqrt(p.subtract(o).horizontalDistanceSqr())+.26);
            stroke(p,o.add(rad(i*2.399963,d)).add(0,p.y-o.y+.15+.23*rand(n+8),0),.026+.036*rand(n),HOT,.97*blast,1);
        }
    }
    private void boundary(double end,double w,int color,double power) {
        if(!lite)arc(.035,r,-PI/2,end,w*6,SOUL,.17*power,.17*power);
        arc(.035,r,-PI/2,end,w*2.4,CYAN,.37*power,.37*power);
        arc(.035,r,-PI/2,end,w*.63,color,power,power);
    }
    private void traceCircle() {
        double flash=h<0?0:cut(.32,3.5,h),charge=sm(11,20,t),seal=sm(12,12.6,t)*cut(12.6,14.3,t);
        double gain=(.68+.16*charge+.18*seal+.41*flash)*cut(.74,13.8,h),w=.047+.008*charge+.043*flash;
        // 三稿：完整暗圈先落地，单笔从北侧出发，只补亮度差。爆时同一半径一起闪白。
        double u=clamp((t-.5)/12),p=.5-.5*cos(PI*u),angle=-PI/2+TAU*p,dim=f.day?.38:.29;
        int color=mix(CYAN,WHITE,.24+.68*flash);
        if(p<1)boundary(1.5*PI,w,color,gain*dim);
        if(p>0)boundary(angle,w,color,gain*(p==1?1:1-dim));
        if(p>0 && p<1) {
            double strength=sm(0,.07,u)*cut(.91,1,u);
            arc(.035,r,angle-min(1.4/r,p*TAU),angle,w*1.36,WHITE,.026*strength,1.56*strength);
            Vec3 tip=lift(o.add(rad(angle,r)),.035);
            glow(tip,.5,CYAN,.95*strength);glow(tip,.125,WHITE,1.38*strength);
            stroke(tip,lift(tip,.23),.07,WHITE,.9*strength,1);
        }
        if(seal>0)glow(o.add(0,.09,-r),.48,WHITE,.88*seal);
        if(!lite && t<19)for(int i=0;i<68;i++) {
            int n=81*i+4;
            double x=(i+.15+.7*rand(n))/68,when=.5+12*acos(1-2*x)/PI,q=(t-when)/(3.8+rand(n+2)*2.65);
            if(q<0 || q>=1)continue;
            Vec3 tip=o.add(rad(-PI/2+x*TAU+.048*q,r-.12*q*rand(n+5))).add(0,.047+q*(.18+.37*rand(n+4)),0);
            stroke(tip,lift(tip,.036+.055*rand(n+8)),.015+.017*rand(n+3),WHITE,cut(.09,1,q)*.92,1);
        }
        double q=sm(12.5,16,t),g=gain*(.68+.2*charge)*cut(.3,9,h);
        if(q>0 && g>0)for(int j=0;j<8;j++) {
            double d=TAU*j/8;
            for(int sign=-1;sign<=1;sign+=2) {
                double a=d+sign*.042;
                arc(.035,r-.124,a,a+sign*q*(.125+.118*charge),.023,CYAN,.91*q*g,.07*g);
            }
            Vec3 b=lift(o.add(rad(d,r-.051)),.035);
            stroke(b,lift(o.add(rad(d,r-.205)),.035),.026,WHITE,q*g,1);
            glow(b,.21,SOUL,.58*q*g);
        }
        if(h>=0)for(int i=0;i<(lite?12:40);i++) {
            int n=i*193+22;
            double d=i*TAU/(lite?12:40),v=h/(7+rand(n+4)*7.5),a=cut(.01,1,v);
            if(v>=1)continue;
            Vec3 tip=o.add(rad(d,r+.17*v*sin(n))).add(0,.035+v*(.22+rand(n+1)*.59),0);
            glow(tip,.47,CYAN,.59*flash);
            stroke(tip,lift(tip,.062+.092*rand(n+11)),.015+.026*rand(n+7),WHITE,a*.91,1);
            if(!lite && i%2==0)arc(.035,r-.086*rand(n+13),d,d+.07+rand(n+15)*.1,.043,WHITE,.47*a,.07*a);
        }
    }
    private Vec3 filament(int i,int n,double a,double hot,double v) {
        return c.add(rad(a+.88*v+.12*sin(v*6+i),(.1+pow(1-v,1.75)*(1.36+rand(n+9)*1.54))*(1-.68*hot)))
                .add(0,(.92-v)*(rand(n+6)*2.7-.83)+.17*sin(7*v+i),0);
    }
    private void gather() {
        double hot=sm(.5,1,f.prep);
        for(int i=0;i<(lite?5:14);i++) {
            int n=i*73+71;
            double a=i*2.399+rand(n),q=frac(rand(n+2)+t*(.043+rand(n)*.037));
            double gain=sin(q*PI)*(.49+.51*f.prep);
            Vec3 p=filament(i,n,a,hot,q*.37);
            for(int j=1;j<=8;j++) {
                Vec3 tip=filament(i,n,a,hot,q*(.37+.63*j/8));
                stroke(p,tip,.029+.04*rand(n+3),mix(SOUL,CYAN,j/8.),gain*j/8,0);p=tip;
            }
            glow(p,.21,SOUL,.64*gain);glow(p,.058,WHITE,gain);
        }
        glow(c,1.32-.49*f.prep,SOUL,.58+.32*hot);
        glow(c,.46-.21*f.prep,CYAN,.83);glow(c,.12+.095*hot,WHITE,1);
        glitter(.62+1.43*hot,.045,CYAN,.2+.66*hot);
    }
    private void glitter(double length,double w,int color,double gain) {
        for(int sign=-1;sign<=1;sign+=2) {
            stroke(c.add(f.right.scale(sign*length)),c,w,color,gain,1);
            stroke(c.add(f.up.scale(sign*length*.38)),c,w*.72,color,gain*.73,1);
        }
    }
    static Vec3 cloud(GroundFrame a,int i) {
        int n=197*i+110;
        double fly=1-exp(-.31*(a.age+1));
        return a.o.add(rad(i*2.4,(.75+1.44*rand(n+2))*fly)).add(0,.9+max(-.83,(rand(n+8)-.17)*1.85*fly+a.age*.029-.35),0);
    }
    private Vec3 spark(int n,double a,double v) {
        return c.add(rad(a,(1.53+1.92*rand(n+6))*(1-exp(-.34*v)+.018*v)))
                .add(0,max(-.84,(rand(n+1)*2.55-.72)*(1-exp(-v*.38))+.042*v-.006*v*v),0);
    }
    private void burst() {
        double flash=cut(.1,4.2,h),lobe=cut(1.5,10,h);
        glow(c,2.46,CYAN,.72*flash);glow(c,1.34,WHITE,1.2*flash);glitter(4.74,.124,WHITE,flash);
        if(lobe>0) {
            arc(.04,r*.47,0,TAU,r*.47,SOUL,.24*lobe,.24*lobe);
            for(int i=0;i<(lite?7:21);i++)glow(cloud(f,i),.85+.72*rand(197*i+112),i%3==0?CYAN:SOUL,.34*lobe);
        }
        for(int i=0;i<(lite?21:78);i++) {
            int n=i*107;
            double a=2.4*i+.27*rand(n),v=h/(6+9.5*rand(n+5));
            if(v>=1)continue;
            Vec3 tip=spark(n,a,h+.85),tail=spark(n,a,max(.01,h-1.43));
            stroke(tail,tip,.018+.047*rand(n+13),i%3==0?WHITE:CYAN,cut(.16,1,v),1);
            if(i%4==0)glow(tip,.065,WHITE,cut(.16,1,v));
        }
        if(h<5.5)for(int i=0;i<13;i++) {
            double a=i*TAU/13;
            arc(.069+.13*rand(i),min(r,1.14+sm(-2,6,h)*max(.4,r-1.76)),a,a+.394,.046,CYAN,.73*cut(0,5.5,h),0);
        }
    }
}
