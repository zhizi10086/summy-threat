package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.*;
import static java.lang.Math.*;

/** 电涌三稿。只有收到实际波次才允许接地；下一次收圈与上一次雷痕可以同时存在。 */
final class StormStrokes {
    private final ArcStrokes s;
    private final ArcFrame f;
    private final Vec3 a;
    private final int c,hot,edge,id;
    private final double t;
    StormStrokes(ArcStrokes s) {
        this.s=s;f=s.f;a=s.a;c=s.c;hot=s.hot;edge=s.edge;t=f.t;id=f.index*8563+10+f.seed;
    }
    void draw() {
        if(f.sprint){
            var trail=f.v.stormTrail();
            if(trail!=null)new StormSprintStrokes(s,trail).draw();
            return;
        }
        if(f.v.phase()==ThreatVisualEntity.WARNING){track();return;}
        double h=f.age,r=f.radius;
        int next=f.wind+f.fired*f.interval;
        if(f.fired<f.count && (f.fired==0 || h>=3)) {
            double u=clamp(1-(next-t)/max(1,f.fired==0?f.wind-f.v.flags():f.interval-3)),shrink=.88*r*(1-u);
            s.ring(a,r,.126,c,1.06);s.ring(a,.98*r,.245,edge,.33);
            for(int i=0;i<4;i++) {
                double angle=i*PI/2;
                s.ring(a,shrink,.103,0xfff2ac,.97,angle+.055,1.46);
                s.line(lift(a,.043).add(rad(angle,.91*r)),lift(a,.043).add(rad(angle,r)),.064,hot,1.1);
            }
            s.ground(a,r*1.033,c,.1+.15*u);
            if(!s.cheap && shrink>.15)for(int i=0;i<12;i++) {
                Vec3 p=a.add(rad(i*TAU/12-.64*u,shrink));double v=frac(rand(id+i)+t/10);
                s.line(lift(p,v*.54),lift(p,v*.54+.069),.034,hot,sin(PI*v)*.91);
            }
            if(t<next)StormBolt.draw(s,id+next*97,t-next);
        }
        if(f.fired==0 || h<0 || h>=8)return;
        int seed=id+(next-f.interval)*97;
        s.ring(a,r,.134,hot,cut(.45,f.fired==f.count?6:3,h));
        StormBolt.draw(s,seed,h);
        double face=f.near?.44:1,flash=face*(.68*cut(.08,.76,h)+.36*cut(.24,2.88,h)+.19*sm(.54,.86,h)*cut(.86,1.46,h));
        s.ground(a,3.8,c,.31*flash);s.glow(lift(a,.16),1.36,1.03,c,.58*flash,false,false);
        s.glow(lift(a,.15),.68,.53,hot,.96*face*cut(.34,2.7,h),false,false);
        s.glow(lift(a,.08),1.76,.091,hot,.69*flash,false,false);
        s.sparks(lift(a,.05),seed,h,2.8,.96,19);
        if(f.peripheral)peripheral(seed,h);
        scars(seed,h);
    }
    // 近眼主干仍裁切。按实际投影把短弧放在两侧下方，保留世界深测与中央视野。
    private void peripheral(int seed,double h) {
        double gain=cut(1.72,2.3,f.distance)*(.86*cut(.1,.83,h)+.39*sm(.54,.86,h)*cut(.86,1.46,h));
        if(gain<.003)return;
        var scene=net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
        double depth=.64,unit=f.pixel*depth/1.85;
        Vec3 center=f.eye.add(f.forward.scale(depth)),x=f.right.scale(unit*scene.width),y=f.up.scale(unit*scene.height);
        for(int side:new int[]{-1,1}) {
            int k=seed+side*67;
            Vec3 p=center.add(x.scale(side*.91)).subtract(y.scale(.14+.18*rand(k)));
            for(int i=1;i<=9;i++) {
                double u=i/9.,alpha=gain*sin(PI*(i-.5)/9);
                Vec3 q=center.add(x.scale(side*(.91-.37*u+.09*(rand(k+i)-.5))))
                        .subtract(y.scale(.24+.57*u+.19*(rand(k+31*i)-.5)));
                s.line(p,q,unit*16,edge,.53*alpha);
                s.line(p,q,unit*4.5,c,alpha);
                p=q;
            }
        }
    }
    private void scars(int seed,double h) {
        double heat=cut(.26,3.6,h);int tint=mix(c,hot,heat*.78);
        Vec3 origin=lift(a,.041);s.ground(a,1.98,c,.23*cut(.4,7.7,h));
        for(int j=0;j<10;j+=s.cheap?2:1) {
            int k=seed+j*199;double angle=TAU*j/10+rand(k+1)*.32,reach=min(f.radius,1.7+1.12*rand(k+6));
            Vec3 prev=origin;
            for(int m=1;m<=10;m++) {
                double u=m*.1,w=.034+.054*(1-u),end=8-2.25*u-.52*rand(k+33*m);
                double alpha=.63*cut(.24,3.68,h)+.37*cut(1.43,end,h);
                Vec3 p=origin.add(rad(angle+(rand(k+32*m)-.5)*.31,u*reach));
                s.line(prev,p,w,tint,alpha*(.84+.36*heat));
                if(!s.cheap) {
                    s.line(prev,p,w*2.28,edge,.38*alpha);
                    if(m==4 || m==7)crack(p,p.add(rad(angle+(m==4?.67:-.67),.34+.38*rand(k+m))),.043,c,alpha*cut(.85,4.05,h),k+55*m,.107,5,true);
                    if(m==6 || m==9) {
                        double v=(h-.92-rand(k+m)*.9)/4.83;
                        if(v>0 && v<1){Vec3 e=lift(p,.08+v*.42);s.halo(e,.134,c,sin(PI*v)*.67);s.line(e,lift(e,.065),.024,hot,sin(PI*v)*.9);}
                    }
                }
                prev=p;
            }
        }
    }
    private void crack(Vec3 p,Vec3 q,double w,int color,double alpha,int seed,double amp,int n,boolean flat) {
        if(alpha<.003)return;
        Vec3 last=p;
        for(int j=1;j<=n;j++) {
            int k=seed+147*j;
            Vec3 v=j==n?q:p.lerp(q,(double)j/n).add(rad(TAU*rand(k),amp*rand(k+3))).add(0,flat?0:amp*(2*rand(k+1)-1),0);
            s.line(last,v,w,color,alpha);last=v;
        }
    }
    private void track() {
        var target=f.v.level().getEntity(f.v.skillTargetId());
        if(target!=null && target==net.minecraft.client.Minecraft.getInstance().getCameraEntity() && f.near) {
            double h=t%4;int sign=(int)(t/4)%2==0?-1:1;
            Vec3 p=f.eye.add(f.forward.scale(.46)).add(f.right.scale(.46*sign)).add(f.up.scale(-.18));
            for(int i=0;i<4;i++) {
                Vec3 q=p.add(f.right.scale(sign*(.08*rand(i+1)-.025*h))).add(f.up.scale(.086*rand(i+4)+.028*h));
                s.line(q,q.add(f.up.scale(.023)),.009,hot,2*cut(1,4,h));s.halo(q,.056,c,.9*cut(1,4,h));
            }
            return;
        }
        boolean attached=target!=null;
        int n=attached?f.v.progress()>=.7?4:f.v.progress()>=.35?3:2:1;
        for(int i=0;i<n;i++) {
            double x=t+2.5*(i%2)+1.25*(i/2),h=x%5;int seed=id+(int)(x/5)*533+i*313,sign=i%2==0?-1:1;
            if(h>=2.5 && attached)continue;
            Vec3 p=attached?a.add(sign*(target.getBbWidth()*.5+.04),target.getBbHeight()*((i<2?.5:.18)+rand(seed)*.265),.16):lift(a,.09);
            Vec3 q=p.add(sign*(attached?.71:.47),(attached?.75:.49)*(rand(seed+6)+.05),rand(seed+3)*.39);
            double alpha=attached?cut(1.3,2.5,h):.38+.42*cut(.3,4,h);
            crack(p,q,attached?.069:.041,c,alpha*1.3,seed,.142,7,false);s.halo(p,.52,c,.36*alpha);s.sparks(p,seed,h,2.5,.34,4);
        }
        if(!attached)for(int i=0;i<3;i++)s.ring(a,.35,.056,c,.58,t*.066+i*TAU/3,1.19);
    }
}
