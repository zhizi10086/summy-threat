package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.*;
import static java.lang.Math.*;

/** 原稿 air 的线、地圈、光雾和星芒。全程世界坐标；基础材质没有径向衰减，单独收窄线宽。 */
final class ArcStrokes extends WorldStrokeBrush {
    final ArcFrame f;
    final boolean cheap;
    final int c,hot,edge;
    final Vec3 a,b;
    final double t,d;
    ArcStrokes(ArcFrame f,VertexConsumer buf,Matrix4f fallback) {
        super(f.eye,f.anchor,f.up,f.forward,f.near?1:0,f.pixel,buf,fallback);
        this.f=f; cheap=f.quality!=0; a=f.o; b=f.end; t=f.t; d=a.distanceTo(b);
        c=switch(f.id){case "guardian"->0xffc44d;case "gravity_tether"->0xb76cff;case "storm"->0x57c7ff;default->0xffd45c;};
        edge=switch(f.id){case "guardian"->0xffa239;case "gravity_tether"->0x6939eb;case "storm"->0x2369ef;default->0xff8523;};
        hot=mix(c,0xffffff,.72);
    }
    void draw() {
        switch(f.id) {
            case "storm" -> new StormStrokes(this).draw();
            case "guardian" -> transfer();
            case "gravity_tether" -> tether();
            case "chain_punishment" -> chain();
        }
    }
    static Vec3 side(Vec3 axis){return axis.cross(abs(axis.y)>.98?new Vec3(0,0,1):Y).normalize();}
    void line(Vec3 p,Vec3 q,double width,int color,double alpha) {
        if(alpha<.003 || p.distanceToSqr(q)<1e-10)return;
        Vec3 v=q.subtract(p).cross(f.eye.subtract(p)).normalize().scale(max(f.pixel*f.distance,width*(fallback==null?1:.28)));
        quad(p.subtract(v),p.add(v),q.add(v),q.subtract(v),color,alpha,10);
    }
    void ring(Vec3 p,double r,double w,int color,double alpha){ring(p,r,w,color,alpha,0,TAU);}
    void ring(Vec3 p,double r,double w,int color,double alpha,double start,double span) {
        if(r<.005 || alpha<.003)return;
        p=lift(p,.033);w=min(r*.7,max(w,f.eye.distanceTo(p)*.0066))*(fallback==null?1:.25);
        int n=max(3,(int)ceil(span*max(10,min(48,r*(cheap?2.4:4.6)))));
        Vec3 l=p.add(rad(start,r-w)),h=p.add(rad(start,r+w));
        for(int i=1;i<=n;i++) {
            double angle=start+span*i/n;
            Vec3 m=p.add(rad(angle,r-w)),k=p.add(rad(angle,r+w));
            quad(l,h,k,m,color,alpha,10);l=m;h=k;
        }
    }
    void halo(Vec3 p,double r,int color,double alpha){glow(p,r,r,color,alpha,false,false);}
    void ground(Vec3 p,double r,int color,double alpha){glow(lift(p,.029),r,r,color,alpha,true,false);}
    void glow(Vec3 p,double rx,double ry,int color,double alpha,boolean flat,boolean star) {
        if(alpha<.003 || fallback!=null && !star)return;
        Vec3 x=(flat?new Vec3(1,0,0):f.right).scale(rx),y=(flat?new Vec3(0,0,1):f.up).scale(ry);
        if(fallback!=null){x=x.scale(.32);y=y.scale(.32);}
        quad(p.subtract(x).subtract(y),p.subtract(x).add(y),p.add(x).add(y),p.add(x).subtract(y),color,alpha,star?12:11);
    }
    void sparks(Vec3 p,int seed,double h,double life,double reach,int count) {
        if(cheap || h<0 || h>=life)return;
        for(int i=0;i<count;i++) {
            int k=seed+i*137; double u=clamp(h/life*(1+.45*rand(k)));
            Vec3 dir=lift(rad(TAU*rand(k+1),.35+.65*rand(k+2)),rand(k+3)*1.5-.35).scale(reach);
            Vec3 q=p.add(dir.scale(ease(u)));
            line(q.subtract(dir.scale(.22*(1-u))),q,.032,hot,.88*cut(.16,1,u));
        }
    }
    // 守护二稿：随机的是本路弧面，不是每帧的位置。亮节取同一条中心线。
    private Vec3 along(Vec3 dir,double peak,double u){return a.lerp(b,u).add(dir.scale(sin(PI*u)*peak));}
    private void transfer() {
        if(!f.beam) {
            ring(a,f.radius,.098,c,.75);
            for(int i=0;i<8;i++)ring(a,f.radius*.984,.085,c,.8,i*TAU/8+t*.007,.19);
            return;
        }
        if(d<.01)return;
        Vec3 axis=b.subtract(a).normalize(),side=side(axis),up=side.cross(axis);
        double tilt=(rand(f.seed)*2-1)*.97,peak=min(1.58,d*(.135+.158*rand(f.seed+51)));
        Vec3 dir=up.scale(cos(tilt)).add(side.scale(sin(tilt)));
        double u=t/7,l=cut(.68,1,u);
        for(int j=0;j<(cheap?1:2);j++) {
            Vec3 p=a;
            for(int i=1;i<=24;i++) {
                Vec3 q=along(dir,peak+j*.121,i/24.);
                line(p,q,j==0?.073:.039,j==0?c:hot,l*(j==0?.72:.61));p=q;
            }
        }
        for(int i=0;i<(cheap?1:3);i++) {
            double x=u*1.23-i*.162;if(x<=0 || x>=1)continue;
            Vec3 p=along(dir,peak+.044,x);
            halo(p,.58,c,.64*l);glow(p,.192,.27,hot,1.62*l,false,true);
            line(along(dir,peak,max(0,x-.13)),p,.097,hot,l*.79);
        }
        halo(a,.64,c,.5*cut(0,4,t));halo(b,1.46,c,l*sm(2.7,6,t)*.28);
    }
    // 连锁 R2：不预测下一跳。支线直接取主干节点，短跳只留一个分叉。
    private void chain() {
        if(!f.beam) {
            boolean aim=f.fired==0;
            double u=clamp(t/max(1,f.wind)),l=aim?1:cut(.23,min(3.6,f.interval+.53),t);
            if(!aim)ring(a,f.radius,.115,c,l);
            for(int i=0;i<4;i++) {
                double ang=i*TAU/4;
                if(aim) {
                    Vec3 p=lift(a,.041).add(rad(ang,1.16-.49*u));
                    ring(a,f.radius,.079,c,1.17,ang+.14,1.29);
                    for(int j=-1;j<=1;j+=2)line(p,p.add(rad(ang+.61*j,.29)),.078,c,1.34);
                    if(!cheap)line(p,lift(p,.14+u*.45),.055,hot,.84);
                } else if(!cheap)ring(a,f.radius+.05+.21*sm(0,4,t),.068,hot,l,ang+.5,.62);
            }
            ground(a,aim?1.67:1.46,c,aim?.28+.14*u:.51*l);return;
        }
        if(d<.01)return;
        int id=397*f.index+126,n=max(5,min(384,(int)round(d*2.65)));
        double reach=min(1,d/4),life=min(3.7,f.interval*1.15+.64),main=cut(.12,life,t),branch=cut(.04,min(.76*f.interval,1.42),t);
        Vec3 axis=b.subtract(a).normalize(),side=side(axis),up=side.cross(axis),p=a;
        double w=(.061+.048*reach)*(f.near?.68:1);
        for(int i=1;i<=n;i++) {
            double u=(double)i/n,amp=(.085+.14*reach)*(.54+.46*sin(u*PI));int z=id+i*173;
            Vec3 q=i==n?b:a.lerp(b,u).add(side.scale(amp*(rand(z)-.5)*2.05)).add(up.scale(amp*(sin(i*2.03+.39*t+f.index)*.69+rand(z+7)-.5)));
            if(!cheap)line(p,q,w*2.5,edge,main*.39);
            line(p,q,w,c,main*1.18);line(p,q,w*.45,hot,main*.99);p=q;
            if(cheap || branch<.001)continue;
            for(int j=0;j<(d<2?1:3);j++)if(i==1+(int)((n-2)*(.18+.31*j))) {
                Vec3 x=axis.scale(reach),y=side.scale(reach*(j%2==0?-1:1)),v=up.scale(reach*(j%2==0?-1:1));
                Vec3 bend=p.add(x.scale(.22)).add(y.scale(.31)).add(v.scale(.19));
                Vec3 joint=p.add(x.scale(.4)).add(y.scale(.28)).add(v.scale(.31));
                line(p,bend,w*.5,c,branch*.9);line(bend,joint,w*.5,c,branch*.9);
                line(joint,p.add(x.scale(.56+rand(id+j)*.23)).add(y.scale(.62)).add(v.scale(.64)),w*.5,c,branch*.9);
                if(j==1 && d>3)line(bend,p.add(x.scale(.16)).add(y.scale(.76)).add(v.scale(.26)),w*.32,edge,branch*.78);
            }
        }
        halo(b,.82,c,.57*main);glow(b,.23,.23,hot,.94*main,false,true);sparks(b,id,t,min(life,2.35),.43,6);
    }

    // 重力 R1：带圆角的扁链扣，奇偶面错开。接入角只随切线变化，不重排链节。
    private double rounded(double x){return copySign(pow(abs(x),.76),x);}
    private void clasp(Vec3 p,Vec3 axis,Vec3 normal,double size,double power,double gap) {
        if(f.near)power*=.29+.36*sm(1,5,p.distanceTo(f.eye));
        double w=min(.1,size*.24);Vec3 last=null;
        for(int i=0;i<=14;i++) {
            double u=gap+(TAU-2*gap)*i/14;
            Vec3 q=p.add(axis.scale(size*rounded(cos(u)))).add(normal.scale(.52*size*rounded(sin(u))));
            if(last!=null) {
                if(!cheap && !f.near)line(last,q,w*2.85,edge,power*.27);
                line(last,q,w,c,power*.83);line(last,q,w*.45,0xf5ebff,power*.64);
            }
            last=q;
        }
    }
    private Vec3 path(double u,double sag,double taut){return lift(a.lerp(b,u),-sag*4*u*(1-u)+.044*taut*sin(u*PI));}
    private void tether() {
        if(!f.beam) {
            double u=clamp(t/f.wind),charge=sm(0,1,u),rise=sm(.06,.88,charge),grip=sm(.7,1,charge);
            ring(a,f.radius,.14,c,1);ring(a,.9*f.radius*(1-u),.106,0xd0a5ff,1);
            for(int h=-1;h<=1;h+=2) {
                Vec3 p=a.add(h*(.73+.135*rise),.38+.81*rise,.17),axis=new Vec3(h*(.3+.76*grip),1-.66*grip,.03).normalize();
                Vec3 normal=axis.cross(new Vec3(0,0,1)).normalize();
                for(int i=0;i<(cheap?1:2);i++) {
                    double roll=(i==0?.27:.97)+.29*sin(.23*t+i);
                    Vec3 q=p.add(axis.scale(.43*i));
                    clasp(q,axis,normal.scale(cos(roll)).add(0,0,sin(roll)),.31,.32+.76*rise,.33*(1-grip));
                    halo(q,.6,c,.14+.21*rise);
                }
                if(!cheap)for(int k=0;k<9;k++) {
                    double z=frac(t/11+rand(k+32));
                    Vec3 q=p.add(h*(rand(k+8)-.5)*.46,-.86*(1-z),.4*(rand(k+62)-.5));
                    line(q,lift(q,.08),.034,0xd0a5ff,.78*sin(z*PI)*rise);
                }
            }
            return;
        }
        if(d<.08)return;
        Vec3 axis=b.subtract(a).normalize(),side=side(axis);
        if(f.ended) {
            if(!cheap)for(int j=0;j<6;j++) {
                double h=f.fade,angle=TAU*rand(j+f.seed)+.41*h;
                Vec3 p=(j<3?a:b).add(rad(angle,.12+.105*h)).add(0,.17*h-.065*h*h,0);
                clasp(p,rad(angle,1),Y,.17,cut(.13,4.5,h),.74+.2*h);
            }
            return;
        }
        double sag=min(.78,d*.109)*cut(0,1.92,t),taut=sm(.46,1.87,t)*cut(1.9,4.3,t),beat=frac(t/8+f.index*.13);
        if(cheap) {
            for(int i=0;i<9;i++)line(path(i/9.,sag,taut),path((i+1)/9.,sag,taut),.082,0xd0a5ff,1);
        } else for(int i=0;i<f.links;i++) {
            double u=(i+.5)/f.links,tilt=(i%2==1?.32:1.39)+.185*sin(t*.366-i*.49)+.44*taut;
            Vec3 p=path(u,sag,taut),dir=path(u+.006,sag,taut).subtract(path(u-.006,sag,taut)).normalize();
            Vec3 face=side.scale(cos(tilt)).add(side.cross(dir).normalize().scale(sin(tilt)));
            double accent=cut(.018,.22,abs(beat-u));
            clasp(p,dir,face,.65*d/f.links,.9+.61*accent+.31*taut,0);
            halo(p,.39,c,(f.near?.29:1)*(.35*accent+.13*taut));
        }
        Vec3 p=path(beat,sag,taut);
        for(int h=-1;h<=1;h+=2) {
            line(p,lift(p.add(axis.scale(-.235)),h*.12),.067,hot,.84);
            Vec3 q=path(h<0?.07:.92,sag,taut);
            halo(q,.84,c,(f.near?.36:1)*(.33+.44*taut));sparks(q,f.index*128+15,t,3.65,.36,9);
        }
        for(int j=0;j<3;j++)ring(f.foot,.58,.071,c,.85,j*TAU/3-t*.11,1.39);
    }
}
