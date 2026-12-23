package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static java.lang.Math.*;
import static com.summy.threat.legendary.ControlBrush.*;
import static com.summy.threat.legendary.ControlFrame.*;

/** 对应二稿 geometry；尘浪和地纹交给地表材质，粒子按局部年龄解析，不维护屏外历史。 */
final class GroundStrokes extends WorldStrokeBrush {
    private static final int IVORY=0xfff6c1,GOLD=0xffbd43,ORANGE=0xff6218,FIRE=0xff9626;
    private final GroundFrame f;
    private final double scale;
    GroundStrokes(GroundFrame a,VertexConsumer b,Matrix4f fallback) {
        super(a.eye,a.anchor,a.up,a.forward,a.guard,a.pixel,b,fallback);
        f=a;scale=a.radius/1.3;
    }
    private void dot(Vec3 p,double w,int c,double g) {
        stroke(p,p,w*3.42,c,g*.22,3);stroke(p,p,w,c,g,2);
    }
    private Vec3 ring(Vec3 o,double a,double r,double h) {
        return o.add(rad(a,r*scale)).add(0,h,0);
    }
    void draw() {
        if(f.fade<=0)return;
        if(f.type<=2) {
            surfaceHints();
            if(fallback!=null)return;
        }
        if(f.type==3)vent();
        if(fallback!=null) {
            double gain=(f.next?1:.32)*f.fade;
            for(int j=0;j<64;j++)stroke(f.o.add(rad(TAU*j/64,f.radius)).add(0,.035,0),
                    f.o.add(rad(TAU*(j+1)/64,f.radius)).add(0,.035,0),.034,GroundDebris.COLORS[3],.92*gain,0);
            if(f.age>=0 && f.age<4)dot(f.o.add(0,.16,0),.31,IVORY,cut(0,4,f.age));
            return;
        }
        if(f.type>=0){glints();return;}
        if(f.age<5)caster();
        for(int i=0;i<f.count;i++) {
            double a=f.local(i);Vec3 p=f.point(i);
            if(a<0 && a>=-f.charge) {
                double power=sm(-f.charge,0,a);
                for(int j=0;j<16;j+=1+f.quality) {
                    double theta=TAU*j/16+.27*rand(i*517+j),r=1.24-.88*power;
                    stroke(ring(p,theta,r+.23,.04+.29*power*rand(i*517+j+41)),ring(p,theta,r,.055),.021,GOLD,power*.86,1);
                }
            } else if(a>=0 && a<min(21,f.duration+8))burst(p,i,a);
        }
    }
    private void surfaceHints() {
        var terrain=f.terrain();
        boolean shock=f.type<0;
        int color=shock?GOLD:GroundDebris.COLORS[f.type];
        for(int i=0;i<f.count;i++) {
            double age=shock?f.local(i):f.age;
            double gain=f.fade*(shock?cut(f.duration,f.duration+4,age):f.danger?1:cut(0,4,age));
            if(gain<.003)continue;
            Vec3 c=shock?f.point(i):f.o;
            if(!terrain.supported(i)) {
                // 整个球内都没有支撑面才保留一个空间轮廓，不在台阶上方叠旧平面。
                for(int j=0;j<64;j++)stroke(c.add(rad(TAU*j/64,f.radius)),c.add(rad(TAU*(j+1)/64,f.radius)),.032,color,.92*gain,0);
            } else {
                for(var e:terrain.edges)if(e.index()==i && f.eye.y>e.from().y())stroke(e.from(),e.to(),.025,color,gain*.91,0);
                if(fallback!=null)for(var face:terrain.tops) {
                    double dy=face.y()-c.y,rr=f.radius*f.radius-dy*dy;
                    if(f.eye.y<=face.y() || face.near(c.x,c.z)>=rr)continue;
                    // 按横截线裁切短弧；整块位于圈内时仍留一笔浅色提示。
                    double z0=max(face.z()-c.z,-sqrt(rr)),z1=min(face.endZ()-c.z,sqrt(rr));
                    double y=face.y()+.024;
                    for(int j=0;j<=8;j++) {
                        double dz=z0+(z1-z0)*j/8,dx=sqrt(max(0,rr-dz*dz));
                        if(j==4) {
                            double left=max(face.x(),c.x-dx),right=min(face.endX(),c.x+dx);
                            if(left<right)stroke(new Vec3(left,y,c.z+dz),new Vec3(right,y,c.z+dz),.018,color,.35*gain,0);
                        }
                        if(j==8)break;
                        double next=dz+(z1-z0)/8,nx=sqrt(max(0,rr-next*next));
                        for(int sign=-1;sign<=1;sign+=2) {
                            double x=c.x+sign*dx,to=c.x+sign*nx;
                            if(max(x,to)<face.x() || min(x,to)>face.endX())continue;
                            double t0=0,t1=1;
                            if(abs(to-x)>1e-8) {
                                double l=(face.x()-x)/(to-x),r=(face.endX()-x)/(to-x);
                                t0=max(0,min(l,r));t1=min(1,max(l,r));
                            }
                            Vec3 a=new Vec3(x,y,c.z+dz),b=new Vec3(to,y,c.z+next);
                            if(t1>t0)stroke(a.lerp(b,t0),a.lerp(b,t1),.034,color,gain,0);
                        }
                    }
                }
            }
            if(fallback!=null && (f.type==1?f.flash>0:age>=0 && age<4))dot(c.add(0,.16,0),.31,IVORY,f.type==1?f.flash:cut(0,4,age));
        }
    }
    private void caster() {
        double t=f.prep*20+max(0,f.age),power=sm(0,18,t)*cut(19.8,24.5,t);
        double lift=sm(2,18,t)*cut(18,20,t)-1.19*sm(18,20,t)*cut(20,24,t);
        Vec3 flank=new Vec3(f.axis.z,0,-f.axis.x);
        for(int sign=-1;sign<=1;sign+=2) {
            Vec3 fist=f.owner.add(flank.scale(.476*sign)).add(0,1.15+lift*.535,0).add(f.axis.scale(.57+.091*lift));
            dot(fist,.164,GOLD,power*1.21);
            if(f.quality==0)for(int j=0;j<23;j++) {
                double u=frac(rand(j+31)+t*.083),theta=rand(j+29)*TAU+sign*t*.193,y=.67-.83*rand(j+24);
                stroke(fist.add(rad(theta+u-.15,.121+.42*(1.15-u))).add(0,y*(1.15-u),0),
                        fist.add(rad(theta+u,.121+.42*(1-u))).add(0,y*(1-u),0),.018,j%2==0?ORANGE:GOLD,power*sin(u*PI),1);
            }
            if(t>17)stroke(f.o.add(flank.scale(sign*.48)).add(0,1.59,0).add(f.axis.scale(.51)),
                    f.o.add(flank.scale(sign*.38)).add(0,.02,0).add(f.axis.scale(.57)),.13,ORANGE,sm(17.7,19.3,t)*cut(19.5,21.5,t),1);
        }
    }
    private Vec3 jet(Vec3 c,double a,double extent,double h,double v) {
        return ring(c,a,.036+extent*(.08+.67*v),.05+h*(1-pow(1-v,2.6))).add(f.axis.scale(.43*v*scale));
    }
    private Vec3 spark(Vec3 c,double a,double r,double h,double v) {
        return ring(c,a,r*(.17+.92*v),.037+h*(3.21*v-2.91*v*v)).add(f.axis.scale(.31*v*scale));
    }
    private void burst(Vec3 c,int i,double a) {
        int seed=i*517;
        dot(c.add(0,.21,0),.28,IVORY,cut(0,2.7,a)*1.74);
        for(int j=0;a<6.6 && j<19;j+=1+f.quality) {
            int n=j+seed;double u=(a-rand(n+19)*.59)/(2.33+rand(n+306)*3.03);
            if(u<0 || u>=1)continue;
            double angle=j*2.4+rand(n+232),extent=.41+rand(n+15)*1.39,h=.56+pow(rand(n+172),1.59)*2.25;
            double g=sm(0,.11,u)*cut(.35,1,u),w=.025+.096*rand(n+75);
            Vec3 head=jet(c,angle,extent,h,u),tail=jet(c,angle,extent,h,pow(u,3.3));
            stroke(tail,head,w*2.4,ORANGE,.38*g,0);stroke(tail,head,w,GOLD,g*1.23,6);
            stroke(tail,head,.017,IVORY,g*.87,1);dot(head,.015,IVORY,.75*g);
        }
        if(f.quality==2)return;
        for(int j=0;a<4.56 && j<14;j+=1+f.quality) {
            int n=j+seed;double r=.17+(1.03+.13*rand(n+631))*(1-exp(-a*.91));
            double g=sm(0,.46,a)*cut(.88,4.56,a)*(.5+.59*rand(n+223));
            for(int m=0;m<5;m++) {
                double phi=j*TAU/14+.057*m,h=.068+.11*rand(n+4)*a;
                Vec3 p=ring(c,phi,r,h),q=ring(c,phi+.057,r+.02,h+.026);
                stroke(p,q,.042+.048*a,FIRE,g*.32,0);stroke(p,q,.016,GOLD,g*.56,0);
            }
        }
        for(int j=0;j<13;j+=1+f.quality) {
            int n=seed+j;double u=(a-.061*j)/(6.4+rand(n+81)*5.75);if(u<0 || u>=1)continue;
            double r=.24+rand(n+23)*1.19,theta=TAU*rand(n+401),h=.26+1.61*pow(rand(n+171),2),turn=.54*a+theta;
            Vec3 p=ring(c,theta,.27*r+r*u,.087+4*h*u*(1-u)).add(f.axis.scale(.25*u));
            double w=(.033+.083*rand(n+125))*cut(.77,1,u);
            Vec3 v=new Vec3(cos(turn),sin(turn),sin(theta)).scale(w*.65);
            stroke(p.subtract(v),p.add(v),w,mix(0x534b47,0xfaac53,.46*cut(0,6,a)),sm(0,.09,u),7);
        }
        for(int j=0;j<64;j+=1+f.quality*2) {
            int n=seed+j;double u=(a-rand(n+393)*1.53)/(4.3+6.89*rand(n+511));if(u<0 || u>=1)continue;
            double theta=j*2.4+i*.7,r=.51+rand(n+21)*1.51,h=.31+pow(rand(n+508),2)*1.92,g=sm(0,.1,u)*cut(.36,.99,u);
            Vec3 p=spark(c,theta,r,h,u);
            stroke(spark(c,theta,r,h,max(0,u-.094)),p,.012+.014*rand(410+n),j%4==0?IVORY:GOLD,.93*g,1);
            dot(p,.009+.009*rand(303+n),j%3==0?GOLD:ORANGE,.91*g);
        }
        for(int j=0;j<29;j+=1+f.quality) {
            int n=seed+j;double u=(a-1.39*rand(n+931))/(9+11.6*rand(n+341));if(u<0 || u>=1)continue;
            Vec3 p=ring(c,j*2.4,(.42+rand(n+392)*1.03)*sm(0,.79,u),.062+.68*rand(n+173)*u);
            double g=sin(PI*u)*cut(.22,1,u)*f.fade;
            stroke(p,p,.18+.36*u,mix(0x87786a,FIRE,cut(1,4.79,a)),.235*g,3);
            if(j%3==0)dot(p,.016,ORANGE,.57*g*cut(5,12,a));
        }
    }
    // 双头沿地面引信向同一落点收敛，低档保留两端与下一口的方向。
    private void vent() {
        double r=f.radius, size=min(1,r/3.2);
        if(f.next) {
            double phi=PI*clamp(-f.age/f.interval);
            for(int sign:new int[]{-1,1}) {
                if(fallback!=null)for(int j=0;j<36;j++) {
                    double a=sign*phi*j/36;
                    stroke(lift(f.o.add(rad(a,.805*r)),.05),lift(f.o.add(rad(a+sign*phi/36,.805*r)),.05),.044,IVORY,.9,0);
                }
                for(int i=0;i<(f.quality==2?1:6) && phi+.04*i<=PI;i++) {
                    Vec3 p=f.o.add(rad(sign*(phi+.04*i),.805*r)).add(0,.08+.072*sin(i*PI/6),0);
                    stroke(p,p,size*(.145-.018*i),GOLD,1.31*(1-i/6.),9);
                }
            }
        } else if(f.age>=0 && f.age<2.8) {
            for(int j=0;j<12;j++) {
                double w=(.45+.65*rand(1038+270*f.index+j))*size;
                Vec3 p=f.o.add(rad(TAU*j/12,(.08+.36*sm(0,1.25,f.age))*r)).add(0,.17+w*.11,0);
                stroke(p,p,w,FIRE,.52*cut(.18,2.7,f.age),9);
            }
        }
    }
    private void glints() {
        if(f.quality==2)return;
        int k=f.type,color=GroundDebris.COLORS[k];
        if(f.next || f.pulse || k!=1 && f.age<0 && f.age>(k==0?-6:-5)) {
            for(var site:GroundDebris.SITES[k]) {
                int id=site.id();double v=frac(rand(id+8)+f.t*(k==1?.029:.078));
                Vec3 p=f.o.add(site.x()*f.radius,0,site.z()*f.radius);
                if(k==2)p=p.lerp(f.o,sm(-5,0,f.age)*.59);
                p=p.add(.07*cos(id+f.t*.19),.04+v*(k==1?1.76:.52),.074*sin(id+f.t*.16));
                stroke(p,p.add(0,.037,0),.019,color,.74*sm(.01,.23,v)*cut(.52,1,v),2);
            }
        }
        if(k==1 || f.age<0 || f.age>=7)return;
        for(int j=1;j<(k==3?32:46);j+=2+2*f.quality) {
            int id=1038+f.index*270+j*59;double angle=TAU*(j*.618+rand(id)*.19),v=(f.age-.58*rand(id+32))/(2.7+3.37*rand(id));
            if(v<0 || v>=1)continue;
            Vec3 p=GroundDebris.fragment(f,id,angle,v,min(1,f.radius/3.2));
            stroke(p,p.add(cos(angle)*.044,.067,0),.022,mix(color,0xfff2b5,.5),cut(.37,.99,v)*1.68,2);
        }
    }
}
