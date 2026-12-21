package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.rand;
import static java.lang.Math.*;

/** 对应双射线 geometry() 与声爆 axialRing()。普通材质回退也使用同一时钟、截点和环出生位置。 */
final class RayStrokes {
    private static final double TAU = 2*PI;
    private final RayFrame a;
    private final VertexConsumer buf;
    private final Matrix4f fallback;
    private final boolean lite, verdict;
    private final double t;
    private final int hue, core, outer;

    RayStrokes(RayFrame a, VertexConsumer buf, Matrix4f fallback) {
        this(a,buf,fallback,false);
    }
    RayStrokes(RayFrame a, VertexConsumer buf, Matrix4f fallback, boolean simplify) {
        this.a=a; this.buf=buf; this.fallback=fallback;
        lite=simplify || a.cheap || fallback!=null;
        verdict=a.verdict; t=a.t;
        hue=a.sonic ? 0x299fae : verdict ? 0xffaa32 : 0xffe05a;
        core=a.sonic ? 0xc9fff6 : verdict ? 0xfff6de : 0xfffce1;
        outer=verdict ? 0xff541b : 0xffac28;
    }
    private void vertex(Vec3 p,int rgb,int alpha,float x,float y) {
        if(fallback==null) buf.vertex(p.x-a.eye.x,p.y-a.eye.y,p.z-a.eye.z).uv(x,y);
        else buf.vertex(fallback,(float)(p.x-a.o.x),(float)(p.y-a.o.y),(float)(p.z-a.o.z));
        buf.color(rgb>>16&255,rgb>>8&255,rgb&255,alpha).endVertex();
    }
    private void quad(Vec3 p,Vec3 q,Vec3 r,Vec3 s,int c,double gain,int kind) {
        if(gain<.003)return;
        int alpha=min(255,(int)round(gain*(fallback==null?127.5:255)));
        vertex(p,c,alpha,0,kind+.25f); vertex(q,c,alpha,0,kind+.75f);
        vertex(r,c,alpha,1,kind+.75f); vertex(s,c,alpha,1,kind+.25f);
    }
    private Vec3 point(double f,double r,double theta) {
        return a.o.lerp(a.end,f).add(a.u.scale(r*cos(theta))).add(a.v.scale(r*sin(theta)));
    }
    // 预览的屏幕笔刷换成带真实深度的相机朝向四边形。近平面只裁靠眼的一头。
    private void stroke(Vec3 p,Vec3 q,double width,int c,double gain,int kind) {
        if(gain<.003)return;
        double z=p.subtract(a.eye).dot(a.forward), h=q.subtract(a.eye).dot(a.forward);
        if(max(z,h)<.13)return;
        if(z<.13)p=p.lerp(q,(.13-z)/(h-z));
        if(h<.13)q=q.lerp(p,(.13-h)/(z-h));
        double d=max(.13,(z+h)*.5);
        double w=max(a.pixel*d,min(width,d*(2-1.966*a.guard)));
        Vec3 side=q.subtract(p).cross(a.eye.subtract(p));
        Vec3 y=side.lengthSqr()<1e-12?a.up:side.normalize();
        Vec3 x=a.forward.cross(y).normalize();
        if (x.dot(q.subtract(p))<0) x=x.scale(-1);
        Vec3 start=p.subtract(x.scale(.72*w)),end=q.add(x.scale(.72*w)),offset=y.scale(w);
        gain*=1-a.guard*(.12+.54*cut(.2,2.5,d));
        quad(start.subtract(offset),start.add(offset),end.add(offset),end.subtract(offset),c,gain,kind);
    }
    private void shard(Vec3 p,Vec3 q,double w,int c,double gain) {
        if(!lite)stroke(p,q,w*3.1,c,gain*.18,1);
        stroke(p,q,w,c,gain,1);
    }
    private void fleck(Vec3 p,double w,int c,double gain) {
        if(!lite)stroke(p,p,w*2.3,c,gain*.18,0);
        stroke(p,p,w,c,gain,2);
    }
    void draw() {
        if(a.sonic){sonic();return;}
        if(fallback!=null) {
            double power=t<0?.75:cut(1,verdict?8:6,t);
            stroke(a.o,a.end,t<0?.018:verdict?.115:.06,hue,power,0);
            if(t>=0)stroke(a.o,a.end,.03,core,power,0);
            if(a.wall)fleck(a.end.add(a.normal.scale(.04)),t<0?.04:.18,core,power);
            return;
        }
        if(t<0){charge();return;}
        if(verdict)ribbons(); else needles();
        scatter();
        if(a.wall)wall();
        for(int i=0;i<a.hits.size();i++)contact(RayVisuals.point(a.hits.getCompound(i)));
    }
    private void charge() {
        for(int i=0;i<(verdict?32:14);i++) {
            double f=ControlBrush.frac(t/(verdict?8:6)+rand(i)*2);
            double theta=TAU*rand(109+i)+f*(verdict?2.85:.55);
            double r=(1-f)*(.30+.53*rand(i+330))*(.48+.58*a.charge), k=.003+(1-f)*(.045+rand(i+490)*.028);
            Vec3 p=point(k,r,theta),v=point(k*.8,r*.75,theta+(verdict?.16:.04)).subtract(p);
            stroke(p,p.add(v.normalize().scale(min(.18,v.length()))),.016+.021*rand(i+71),i%3==0?core:hue,sin(f*PI)*a.charge*1.12,0);
        }
        if(verdict)for(int j=0;j<3;j++)for(int i=0;i<23;i++)
            stroke(curl(i/23.,j),curl((i+1.28)/23,j),.035,outer,.81*sin(PI*i/23)*a.charge,0);
    }
    private Vec3 curl(double k,int j) {
        return point(.012+.017*k,(.12+.65*k)*(.53+.5*a.charge)*(1-.46*sm(-2,0,t)),t*.27+j*TAU/3+2.91*k);
    }
    private void needles() {
        for(int i=0;i<11;i++) {
            double h=clamp(t*(.22+.06*rand(i+53))+.94*rand(i+4)-.42),k=min(.998,h+.16+.22*rand(i+65));
            double theta=TAU*rand(i+14)+t*.34,r=.073+.159*rand(i+93);
            if(k>h)shard(point(h,r*sin(PI*h),theta),point(k,r*sin(PI*k),theta+.17),.012+.019*rand(i+72),
                    i%3==0?core:hue,(.66+.55*rand(i))*cut(.62,3.8,t));
        }
    }
    // 双带并非等距弹簧：外缘的折叠、宽度和旋转相位各自变化，退锋沿正轴向前扫过。
    private Vec3 ribbon(double f,int j,double side) {
        double theta=TAU*(1.89*f+.49*f*f)-t*1.31+j*2.23+.49*sin(13*f-t*1.4+j*1.67)+.195*sin(28*f-2.33*t+j*2.09);
        double fold=.25*sin(36*f-t*3.2+j)+.118*cos(73*f-5*t),taper=.23+.77*pow(max(0,sin(PI*f)),.47);
        double r=(.095+(.235+.53*f)*sm(.05,3.75,t))*(.7+.38*f)*(.89+.2*sin(f*11-1.1*t+j*1.25)+fold*.54)*taper*(j==1?.86:1.12);
        r*=(.35+.65*sm(.03,.68,f))*(1+side*(.13+.095*sin(f*41-t*3.6)));
        theta+=side*(.16+.34*cos(25*f-t*1.98+j)+fold*.44);
        return point(f,r,theta);
    }
    private Vec3 crescent(double x) {
        return point(.024+.012*t+.009*cos(x*3+t),(.18+.67*sm(0,3.9,t))*(1+.021*sin(x*5-t)),x);
    }
    private void ribbons() {
        if(t>=8)return;
        double edge=.201*t-.337;
        int steps=lite?80:178;
        for(int j=0;j<2;j++)for(int i=0;i<steps;i++) {
            double u=(double)i/steps,f=min(1,(i+1.56)/steps);
            if(u<edge-.35)continue;
            double crest=.5+.5*sin(28*u-t*2.44+j*2.2+.39*cos(u*62-4*t));
            double melt=sm(edge-.32,edge+.065,u)*cut(4.3+u*1.74,5.75+u*2.25,t);
            double gain=(.22+.67*sm(.24,2.35,t))*(.68+.37*crest)*melt*(j==1?.85:1)*(a.forward.dot(a.dir)>.85?.78:1);
            if(gain<.006)continue;
            double w=(.042+.12*crest)*(.69+.41*u)*(.73+.27*sin(45*u-3.4*t+j));
            Vec3 p=ribbon(u,j,0),q=ribbon(f,j,0);
            if(!lite){
                double sheer=.12*(.5+.5*sin(24*u-2.91*t+j))*gain;
                if(sheer>.006)stroke(ribbon(u,j,.52),ribbon(f,j,.52),.19+.14*crest,outer,sheer,4);
                stroke(p,q,w*3.4+.043,outer,gain*.115,4);
            }
            stroke(p,q,w*1.43,outer,gain*.48,4); stroke(p,q,w*.47+.007,hue,gain*.61,4);
            if(!lite)for(int side=-1;side<=1;side+=2){
                p=ribbon(u,j,side); q=ribbon(f,j,side);
                stroke(p,q,w*1.04,outer,gain*.14,4);
                stroke(p,q,.013+.017*crest,side<0?hue:core,gain*(side<0?.42:.26)*(.59+.41*cos(u*39-t*2.67+j)),4);
            }
        }
        if(t<4.4)for(int i=0;i<104;i++){
            double x=i*TAU/104,power=(.5+.5*cos(2*x-t*1.86))*sm(0,.72,t)*cut(.9,4.4,t);
            Vec3 p=crescent(x),q=crescent(x+.092);
            stroke(p,q,.171,outer,.18*power,4);stroke(p,q,.033,hue,.43*power,4);
        }
    }
    private void scatter() {
        if(t>1.26)for(int i=0;i<(verdict?1730:152);i+=lite?5:1){
            double u=rand(i+381)*.967+.015,e=t-(verdict?1.33:1.26)-u*(verdict?4.42:1.32)-rand(i+200)*1.13;
            if(e<=0 || e>=3.8)continue;
            double cell=.68+.32*cos(u*39.4+1.2),r=(.037+rand(i+190)*.186)*e+.045;
            Vec3 p=point(min(.993,u+.011*e),r*cell,rand(i+119)*TAU).add(0,-.009*e*e,0);
            fleck(p,.007+.017*rand(i+101),i%3==0?core:hue,sm(0,.35,e)*cut(.52,verdict?3.8:2.6,e)*(.35+.79*rand(i+301))*cell);
        }
        double age=t/(verdict?4:2.7),k=.08+.14*age;
        if(age<.9)for(int i=0;i<(verdict?19:10);i++)stroke(point(.006,k,i*2.4),point(.01+.057*age,k+.33*age,i*2.4+.22),.046,hue,.6*cut(.06,.9,age),0);
        if(t<4.4)for(int i=0;i<(verdict?86:26);i++){
            double e=t-rand(3009+i)*.55;
            if(e>0)fleck(point(.014+.047*e*rand(i+5001),(.15+.89*rand(i+2041))*e/(1+.51*e),TAU*rand(3081+i)),
                    .012+.022*rand(i+2917),i%3==0?core:hue,sm(0,.32,e)*cut(.54,2.23+rand(i+3743)*1.57,e));
        }
    }
    private void wall() {
        Vec3 n=a.normal, x=abs(n.y)>.5?new Vec3(1,0,0):new Vec3(0,1,0),y=x.cross(n);
        int count=verdict?21:16;
        // 光尖保持向外，尾端从 0.69 源刻起追上光尖，不把整条线缩回墙内。
        if(t<3.3)for(int i=0;i<count;i++){
            double theta=TAU*(i+rand(960+i)*.92)/count;
            Vec3 d=n.scale(.16+1.78*rand(i+1033)).add(x.scale(cos(theta))).add(y.scale(sin(theta))).normalize();
            double k=.63+rand(i+2009)*.92,e=t+.085,glide=.55*(.08+k*e/(1+.44*e));
            double reach=(.52+1.46*rand(i+405))*sm(-.08,.69,t),tail=glide+reach*sm(.69,3.04+.31*rand(i+3012),t);
            Vec3 base=a.end.add(n.scale(.05));
            shard(base.add(d.scale(tail)),base.add(d.scale(glide+reach)),(.042+.065*rand(i+335))*(1-.68*sm(.75,3.2,t)),
                    i%3==0?core:hue,1.22*cut(.53,2.96+.27*rand(i+380),t));
        }
        // 不能以 3 为步长：下方用 i%3 区分点与线，步长相同时会丢掉所有线状火星。
        for(int i=0;i<(verdict?190:148);i+=lite?4:1){
            double e=t-rand(i+432)*(verdict?1.26:.83);
            if(e<0)continue;
            double theta=TAU*rand(i+210),r=.035+(.16+.84*rand(i+914))*e/(1+.12*e);
            Vec3 d=n.scale(.15+1.6*rand(i+708)).add(x.scale(cos(theta))).add(y.scale(sin(theta))).normalize();
            double span=.12+.59*rand(i+142),len=span*(.04+.96*cut(.06,2.7,e));
            Vec3 p=a.end.add(d.scale(r+(i%3==0?0:span-len))).add(0,-.018*e*e,0);
            double power=cut(1.2,(verdict?8:6)*(.64+.42*rand(i+400)),e)*(.55+.69*rand(i+641));
            if(i%3!=0)shard(p,p.add(d.add(0,-.036*e,0).scale(len)),.016+.044*rand(i+333),i%4==0?core:i%2==1?hue:outer,power);
            else fleck(p,.012+.025*rand(i+401),i%2==1?hue:core,power);
        }
        if(!lite)for(int i=0;i<27;i++){
            double e=t-rand(i+800)*1.17;
            if(e<=0)continue;
            Vec3 p=a.end.add(n.scale(.22+.22*e*rand(i+133))).add(x.scale(cos(i*2.41)*(.23+.12*e)+e*.045)).add(y.scale(sin(i*2.41)*(.25+.22*e)));
            stroke(p,p,.32+.186*e,0xf0b880,(.042+.038*rand(216+i))*sm(.03,1.81,e)*cut(2,verdict?9.5:7.85,t),3);
        }
    }
    private void contact(Vec3 p) {
        if(t>6)return;
        fleck(p.subtract(a.dir.scale(.08)),verdict?.31:.22,core,1.25*exp(-t)+.34*cut(.2,3,t));
        for(int i=0;i<(verdict?82:57);i+=lite?2:1){
            double e=t+.09-rand(i+531)*.53;
            if(e<=0)continue;
            double theta=i*2.4+rand(139+i)*1.55;
            Vec3 d=a.dir.scale(-.12-.96*rand(735+i)).add(a.u.scale(sin(theta))).add(a.v.scale(cos(theta))).normalize();
            Vec3 q=p.add(d.scale(.068+e*(.119+rand(i+366)*.68)/(1+.28*e))).add(0,-.023*e*e,0);
            double amp=(.81+.52*rand(i+264))*cut(.57,2.3+rand(i+456)*(verdict?3:2),e),w=(.014+.031*rand(i+391))*(a.front?.52:1);
            int c=i%4==0?core:i%2==1?hue:outer;
            if(i%3==1)fleck(q,w,c,amp);else shard(q,q.add(d.scale((.045+.43*rand(i+901))*cut(.22,3.1,e))),w,c,amp);
        }
    }
    private void sonic() {
        if(t<0){
            double power=.37+.27*a.charge;
            Vec3 p=a.o.add(a.dir.scale(min(.26,a.length*.2))),q=a.end.subtract(a.dir.scale(min(.08,a.length*.1)));
            stroke(p,q,.024,hue,power,0);stroke(p,q,.008,core,power*.56,0);
            if(a.wall)stroke(q.subtract(a.u.scale(.1)),q.add(a.u.scale(.1)),.018,core,.56,0);
            return;
        }
        double near=a.front?.71:1;
        // 每帧计算全部存活波环；间隔小于一刻，逐刻只生成一个会丢环。
        for(int i=0;i<RayTiming.count(a.length);i++){
            double e=t-RayTiming.birth(i);
            if(e<0 || e>=5.5)continue;
            double r=(i==0?.6:.45+.085*(i%2))+1.16*(1-pow(1-e/5.5,1.38));
            double alpha=near*(a.front?1-.40*sm(1.05,3.8,e):1)*(i==0?1.12:1)*sm(-.18,.24,e)*cut(.95,5.5,e);
            ring(i,RayTiming.distance(i),r,.065+(i==0?.22:.18)*cut(0,5,e),e,alpha);
        }
        if(!a.wall)return;
        if(t<.83)ring(9,a.length-.13,.22+.26*sm(0,.8,t),.062,t,near*.62*cut(.15,.83,t));
        double e=t-RayTiming.travel(a.length);
        if(e>=0 && e<3.8)ring(11,a.length-.22-.12*sm(0,3.8,e),.36+.65*sm(0,3.8,e),.135,e,near*.70*cut(.42,3.8,e));
    }
    private Vec3 rim(double theta,double s,double r,double seed,double back) {
        r*=1+.026*sin(theta*3+seed)+.015*sin(theta*5-seed);
        double axial=s+r*(.14*sin(theta+seed)+.048*sin(theta*3-seed))-back;
        Vec3 p=a.o.add(a.dir.scale(max(0,min(a.length-.065,axial)))).add(a.u.scale(r*cos(theta)+.022*sin(seed))).add(a.v.scale(r*sin(theta)+.024*cos(seed)));
        // 斜墙要再按真实法线裁一次，不能只按轴向距离截断。
        if(a.wall)p=p.add(a.normal.scale(max(0,.014-p.subtract(a.end).dot(a.normal))));
        return p;
    }
    private void ring(int index,double s,double radius,double w,double elapsed,double power){
        if(power<.003)return;
        int count=lite?40:76;
        double life=clamp(elapsed/5.5),seed=.78+index*1.83;
        for(int i=0;i<count;i++) {
            double p=TAU*i/count,q=TAU*(i+1)/count,m=(p+q)*.5;
            double opacity=power*(.5+.5*pow(sin(m*2-seed+elapsed*.18),2))*(1-.78*sm(.38,.84,life)*pow(max(0,sin(m*3+seed+.38)),4));
            for(int k=0;k<(lite?2:5);k++) {
                double from,to,recess,gain;
                switch(k){
                    case 0 -> {from=0;to=-w*.48;recess=0;gain=.66;}
                    case 1 -> {from=-w*.04;to=-min(.043,w*.27);recess=0;gain=.036+.64*cut(.23,.76,life)*pow(max(0,cos(m*2+seed)),2);}
                    case 2 -> {from=.055;to=-w*.88;recess=.04;gain=.23;}
                    case 3 -> {from=-w*.30;to=-w;recess=.09;gain=.22;}
                    default -> {from=w*.34;to=w*.17;recess=.14;gain=.12+.13*pow(sin(m*2+seed),2);}
                }
                quad(rim(p,s,radius+from,seed,recess),rim(q,s,radius+from,seed,recess),
                        rim(q,s,radius+to,seed,recess+.022),rim(p,s,radius+to,seed,recess+.022),k==1?core:hue,gain*opacity,5);
            }
        }
    }
}
