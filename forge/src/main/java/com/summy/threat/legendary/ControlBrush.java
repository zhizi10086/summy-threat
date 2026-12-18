package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import com.mojang.blaze3d.vertex.BufferBuilder;
import static com.summy.threat.legendary.ControlFrame.*;

/** 对应预览的 quad、line、halo。局部位置入缓冲，最后在顶点着色器加相对眼点。 */
abstract class ControlBrush {
    static final Vec3 Y=new Vec3(0,1,0), O=Vec3.ZERO;
    static final double TAU=2*PI;
    final ControlFrame a;
    final BufferBuilder buffer;
    final double t, v;
    final boolean cheap;
    ControlBrush(ControlFrame frame,BufferBuilder buffer) {
        a=frame; this.buffer=buffer; t=a.t; v=a.rel; cheap=a.cheap;
    }
    static double frac(double x) {return x-floor(x);}
    static double ease(double x) {return 1-pow(1-clamp(x),2);}
    static double rand(int seed) {
        int h=(seed+68123)*0x85ebca6b;
        h=(h^(h>>>16))*0x7feb352d;
        h=(h^(h>>>15))*0x846ca68b;
        return Integer.toUnsignedLong(h^(h>>>16))/4294967296.;
    }
    static Vec3 rad(double angle,double r) {return new Vec3(r*cos(angle),0,r*sin(angle));}
    static Vec3 lift(Vec3 p,double y) {return p.add(0,y,0);}
    static int mix(int c,int d,double f) {
        return channel(c>>16,d>>16,f)<<16 | channel(c>>8,d>>8,f)<<8 | channel(c,d,f);
    }
    private static int channel(int x,int y,double f) {return (int)round((x&255)*(1-f)+(y&255)*f);}
    private void vertex(Vec3 p,int c,int alpha,float x,float y) {
        buffer.vertex(p.x,p.y,p.z).uv(x,y).color(c>>16&255,c>>8&255,c&255,alpha).endVertex();
    }
    void quad(Vec3 p,Vec3 q,Vec3 r,Vec3 s,int c,double gain,int kind) {
        if(gain<.003)return;
        int alpha=min(255,(int)round(127.5*gain));
        vertex(p,c,alpha,-1,kind+.25f); vertex(q,c,alpha,-1,kind+.75f);
        vertex(r,c,alpha,1,kind+.75f); vertex(s,c,alpha,1,kind+.25f);
    }
    void line(Vec3 p,Vec3 q,double w,int c,double gain) {line(p,q,w,c,gain,false);}
    void line(Vec3 p,Vec3 q,double w,int c,double gain,boolean flat) {
        if(gain<.003)return;
        Vec3 d=q.subtract(p).cross(flat?Y:a.eye.subtract(p)).normalize().scale(w);
        quad(p.subtract(d),p.add(d),q.add(d),q.subtract(d),c,gain,0);
    }
    void glow(Vec3 p,double r,int c,double gain) {halo(p,r,r,c,gain,1);}
    void halo(Vec3 p,double r,double h,int c,double gain,int kind) {
        if(gain<.003 || cheap && kind!=4)return;
        Vec3 x=kind==3?new Vec3(r,0,0):a.right.scale(r), y=kind==3?new Vec3(0,0,h):a.up.scale(h);
        quad(p.subtract(x).subtract(y),p.subtract(x).add(y),p.add(x).add(y),p.add(x).subtract(y),c,gain,kind);
    }
    void spark(Vec3 p,double r,int c,double gain) {
        glow(p,r*(a.field?3.8:3),c,gain*(a.field?.3:.26));
        halo(p,r,r,c,gain,4);
    }
    void burst(Vec3 o,double age,int count,double radius,double life,int seed,int c) {
        if(age<0||age>life||cheap&&!a.field)return;
        for(int j=0;j<(cheap?5:count);j++) {
            int k=seed+j*(a.field?31:107);
            double f=age/(life*(.52+.48*rand(k+1)));
            if(f>=1)continue;
            Vec3 d=lift(rad(rand(k)*TAU,1),a.field?rand(k+2)*2.18-.81:rand(k+3)*1.8-.72).normalize();
            double len=radius*(.45+.55*rand(k+4)),alpha=cut(.16,1,f);
            Vec3 p=lift(o.add(d.scale(len*ease(f))),-.3*f*f);
            line(p,p.add(d.scale((a.field?-1:1)*(.012+len*.17*pow(1-f,2)))),.015+.015*rand(k+6),c,alpha);
            spark(p,.034,c,.8*alpha);
        }
    }
}
