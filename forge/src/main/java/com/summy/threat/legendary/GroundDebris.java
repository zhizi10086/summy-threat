package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.ArrayList;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.*;

/** 地裂原稿 mask → debris。用相同种子重建裂缝上每隔三节的锚点，避免另存坐标表。 */
final class GroundDebris {
    record Site(double x,double z,double angle,int id) {}
    static final Site[][] SITES={sites(0),sites(1),sites(2),sites(3)};
    static final int[] COLORS={0xd29a45,0x976749,0xff7439,0xe78132};
    private final GroundFrame f;
    private final BufferBuilder b;
    private final int k;
    private final double r,u,scale;
    private final Vec3 tint;
    private final Vec3[] cap=new Vec3[5],foot=new Vec3[5];
    private static final Vec3 BLACK=new Vec3(.083,.064,.065);
    private static Site[] sites(int k) {
        var result=new ArrayList<Site>();
        int count=k==1?10:k==3?7:8;
        for(int n=0;n<count;n++) {
            int seed=900*k+n*113;
            double a=TAU*(n+.31+rand(seed)*.52)/count,dist=695+rand(seed+2)*260;
            Vec3 last=rad(a,28+rand(seed+4)*53);
            for(int j=1;j<=11;j++) {
                int id=seed+7*j;
                double u=j/11.,theta=a+(rand(id)-.5)*(.33-.08*u)+.075*sin(1.2*j+seed);
                Vec3 p=rad(theta,dist*u+rand(id+1)*32);
                if(j%3==1)result.add(new Site(p.x/1000,p.z/1000,atan2(p.x-last.x,last.z-p.z),id));
                last=p;
            }
        }
        return result.toArray(Site[]::new);
    }
    GroundDebris(GroundFrame frame,BufferBuilder buffer) {
        f=frame;b=buffer;k=f.type;r=f.radius;u=k==1?f.rem:f.age;scale=min(1,r/3.2);
        int c=k>=4?0:COLORS[k];tint=new Vec3(c>>16,c>>8&255,c&255).scale(1./255);
    }
    private static int channel(double x) {return (int)min(255,max(0,x*127.5+.5));}
    private void vertex(Vec3 p,Vec3 c,double a,double x,double y) {
        b.vertex(p.x-f.eye.x,p.y-f.eye.y,p.z-f.eye.z).uv((float)x,(float)y)
                .color(channel(c.x),channel(c.y),channel(c.z),(int)(255*clamp(a))).endVertex();
    }
    private void face(Vec3 p,Vec3 q,Vec3 s,Vec3 c,double alpha) {
        vertex(p,c,alpha,2,0);vertex(q,c,alpha,2,0);vertex(s,c,alpha,2,0);
    }
    private void shard(Vec3 pivot,double angle,double radius,double width,double height,double tilt,double hot,int id,double alpha) {
        if(alpha<.005 || height<.001)return;
        alpha*=1-f.guard*.78*cut(.23,2.15,pivot.distanceTo(f.eye));
        Vec3 ax=rad(angle,1),az=new Vec3(-ax.z,0,ax.x);
        Vec3 top=new Vec3(.75,.78,.89).scale(.17+rand(id+4)*.13).add(tint.scale(.2*hot));
        Vec3 edge=tint.scale(.86*hot);
        for(int j=0;j<5;j++) {
            double a=TAU*j/5,x=radius*(cos(a)+.36*(rand(id+j)-.5)),z=width*(sin(a)+.36*(rand(id+56+j)-.5));
            cap[j]=pivot.add(ax.scale(x)).add(az.scale(z)).add(0,height*(.88+.24*rand(id+j))+tilt*x,0);
            foot[j]=pivot.add(ax.scale(x*.88)).add(az.scale(z*.89)).add(0,-.12*height+tilt*x*.88,0);
        }
        Vec3 mid=pivot.add(0,height*1.04,0);
        for(int j=0;j<5;j++) {
            int n=(j+1)%5;
            face(cap[j],cap[n],mid,top.scale(.77+.37*rand(id+200+j)),alpha);
            Vec3 c=BLACK.add(edge.scale(.28+.75*rand(id+65+j)));
            face(cap[j],cap[n],foot[n],c,alpha);face(cap[j],foot[n],foot[j],c.scale(.8),alpha);
            face(foot[j],foot[n],pivot,BLACK,alpha);
        }
    }
    void draw(boolean dust) {
        if(k>=4){if(dust)burstSmoke();return;}
        if(k==3 && u<0)return;
        if(dust){smoke();return;}
        double h=f.age;
        if(k==0 && (h<-.45 || h>=6.3) || k==1 && !f.pulse || k==2 && (h< -5 || h>=8))return;
        int j=0;
        for(var s:SITES[k]) {
            double x=s.x,z=s.z,a=s.angle,d=hypot(x,z);int id=s.id;
            Vec3 p=f.o.add(x*r,0,z*r);double amount=(.55+.52*rand(id+41))*scale;
            if(k<3) {
                p=f.terrain().debris(p);
                if(p==null || p.distanceToSqr(f.o)>f.radius*f.radius)continue;
            }
            if(k==0 && d>.225) {
                // 两面沿裂缝法线反向翘起，中央保留观察目标的空隙。
                double amp=sm(-.45,1.04,h)*cut(1.22,6.3,h),lev=(.44+.56*rand(id+700))*amp*scale;
                double w=(.14*scale+amount*.125)*sqrt(amp);
                for(int sign=-1;sign<=1;sign+=2)shard(p.add(rad(a,sign*(w+.02))).add(0,.01,0),a,w,
                        .47*amount*sqrt(amp),lev*.72,-sign*.98*lev,f.flash+.74*amp,id+sign,1);
            } else if(k==2) {
                if(h>=0) {
                    double v=cut(.62,7.7,h);
                    shard(p.lerp(f.o,.82*sm(0,5,h)).add(0,.013,0),atan2(z,x),.33*amount*v,.29*amount*v,
                            .26*amount*v,.92*v,f.flash+.13*v,id,v);
                }
                if(h<1) {
                    double v=sm(-5,1,h);
                    shard(p.lerp(f.o,.8*v).add(0,.08+sin(v*PI)*.15,0),a,.062,.045,.057,.36,1-v*.45,id,sm(-5,-3.5,h));
                }
            } else if(k==1 && j++%2==0) {
                double delay=.31+d*3.8,amp=f.interval<6?.4+.16*sin(id+f.t):sm(delay-.3,delay+.22,u)*cut(delay+.26,delay+2.5,u);
                if(amp>.02)shard(p,a,.16*amount,.22*amount,.16*amp*scale,.28*amp,.64*amp,id,min(1,amp*3));
            }
        }
        if(k==1 || u<0 || f.quality>0)return;
        for(j=0;j<(k==3?32:46);j+=2) {
            int id=1038+270*f.index+j*59;double a=TAU*(j*.618+rand(id)*.19),v=(u-.58*rand(id+32))/(2.7+3.37*rand(id));
            if(v<0 || v>=1)continue;
            double size=scale*(.021+.091*rand(id+17))*cut(.62,1,v);
            Vec3 p=fragment(f,id,a,v,scale);
            shard(p,a+v*6,size*1.58,size*.94,size*1.4,.65*sin(v*11+a),1.22*cut(.01,1,v),id,1);
        }
    }
    static Vec3 fragment(GroundFrame f,int id,double a,double v,double scale) {
        double d=f.type==2?.79-.72*ease(v):.064+.35*rand(id+1)+ease(v)*(.15+.42*rand(id+2));
        double h=scale*(f.type==0?.34+1.13*rand(id+5):f.type==3?.24+.82*rand(id+5):.14+.36*rand(id+5));
        return f.o.add(rad(a,d*f.radius)).add(0,.026+h*4*v*(1-v),0);
    }
    private static final int[] X={-1,1,1,-1,1,-1},YV={-1,-1,1,-1,1,1};
    // 齐射低烟与尸爆暗雾走已有预乘透明通道，远场由调用方直接省略。
    private void burstSmoke() {
        double h=f.age;
        if(k==4 && h<0 || h>=10)return;
        Vec3 ink=new Vec3(.016,.125,.224),mist=new Vec3(.263,.361,.294);
        if(h<0){puff(lift(f.o,.9),1.33-.29*f.prep,.97,ink,.43,31);return;}
        for(int j=0;j<(k==4?15:21);j+=1+f.quality) {
            if(k==4) {
                int n=(f.index+2)*723+j*57;
                double v=BurstStrokes.travel(n,h);
                puff(BurstStrokes.haze(f,n,j,v),.69+.45*v,.39+.2*v,mist,.28*sm(-.12,1.25,h)*cut(2.8+rand(n),8.75,h),n);
            } else {
                double s=rand(197*j+112);
                puff(BurstStrokes.cloud(f,j),.94+.72*s,.87+.88*s,ink,.44*cut(1.5,10,h),j+31);
            }
        }
    }
    private void puff(Vec3 p,double w,double h,Vec3 color,double opacity,int id) {
        double alpha=opacity*(1-f.guard*.78*cut(.23,2.15,p.distanceTo(f.eye)));
        if(alpha<.006)return;
        for(int i=0;i<6;i++)vertex(p.add(f.right.scale(w*X[i])).add(f.up.scale(h*YV[i])),color,alpha,4*(1+id%61)+2+X[i],YV[i]);
    }
    private void smoke() {
        if(u<0 || u>10 || k==1 && !f.pulse)return;
        for(int j=0;j<(k==1?19:40);j+=1+f.quality) {
            int id=1038+270*f.index+71*j;double a=TAU*(rand(id)+j*.381966),delay=(k==1?3.6:.68)*rand(id+3);
            double v=(u-delay)/((k==1?6:k==3?8:10)*(.62+.35*rand(id+7)));
            if(v<0 || v>1)continue;
            double start=k==1?.16+.73*rand(id+2):k==2?.73:.18+rand(id+4)*.36;
            double stop=k==2?.14:k==1?start+.043:.7+.31*rand(id+6);
            Vec3 p=f.o.add(rad(a,(start+(stop-start)*ease(v))*r)).add(0,(k==1?.15:k==2?.18:k==3?.48:.25)*scale*(.51+v),0);
            double size=scale*(k==1?.16:k==3?.98:.59)*(.45+.67*rand(id+29))*(.57+.9*ease(v));
            double alpha=(k==1?.24:k==3?.98:.50)*sm(0,.12,v)*cut(.21,1,v)*f.fade*(1-f.guard*.78*cut(.23,2.15,p.distanceTo(f.eye)));
            if(alpha<.006)continue;
            Vec3 c=new Vec3(.29,.267,.246).lerp(new Vec3(.75,.52,.33),(.26+.55*f.flash)*rand(id+55));
            for(int i=0;i<6;i++)vertex(p.add(f.right.scale(size*X[i])).add(f.up.scale(.63*size*YV[i])),c,alpha,4*(1+id%61)+2+X[i],YV[i]);
        }
    }
}
