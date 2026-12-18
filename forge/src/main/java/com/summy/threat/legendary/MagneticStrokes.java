package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import com.mojang.blaze3d.vertex.BufferBuilder;
import static com.summy.threat.legendary.ControlFrame.*;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.nbt.Tag;

/** 磁吸二稿光迹。空间弧线沿世界纬带运动，壳层只负责薄膜。 */
final class MagneticStrokes extends ControlBrush {
    private static final int JADE=0x14d680,MINT=0x58ffbe,LIME=0xb1ff64,WHITE=0xdafff6,GOLD=0xffeaa0;
    MagneticStrokes(ControlFrame a,BufferBuilder buffer){super(a,buffer);}

    // 共享边向量，避免长尾转折处断笔。第二层为 4.8 倍软晕。
    private void trail(DoubleFunction<Vec3> path,int n,double w,int c,double gain,
                       DoubleUnaryOperator width,DoubleUnaryOperator alpha,double glow,int tint) {
        if(gain<.003)return;
        Vec3 p=path.apply(0),prev=p,side=O;
        double opacity=alpha.applyAsDouble(0);
        for(int i=0;i<=n;i++) {
            double u=i/(double)n;
            Vec3 next=i==n?p:path.apply((i+1.)/n);
            Vec3 d=next.subtract(prev).cross(a.eye.subtract(p)).normalize().scale(w*width.applyAsDouble(u));
            double value=alpha.applyAsDouble(u),amount=gain*.5*(opacity+value);
            if(i>0) {
                quad(prev.subtract(side),prev.add(side),p.add(d),p.subtract(d),c,amount,0);
                if(!cheap) {
                    Vec3 x=side.scale(4.8),y=d.scale(4.8);
                    quad(prev.subtract(x),prev.add(x),p.add(y),p.subtract(y),tint,amount*glow,5);
                }
            }
            prev=p;p=next;side=d;opacity=value;
        }
    }
    private void flash(Vec3 p,double f,double r,int c) {
        glow(p,r*1.12,c,.44*f); glow(p,r*.44,c,.74*f); glow(p,r*.19,WHITE,1.24*f);
        halo(p,r*.92,r*.052,c,.78*f,1); halo(p,r*.077,r*.58,WHITE,.9*f,4);
    }
    private void warn() {
        if(a.caster) for(Vec3 hand:new Vec3[]{a.hand,a.other}) {
            flash(hand,a.power,.35+a.power*.38,MINT);
            for(int i=0;i<7;i++) {
                double f=frac(t*.057+rand(220+i)),angle=i*2.4+t*.095,h=(rand(i+1)-.42)*1.1;
                trail(u->{double k=.035+(1-f+.17*u)*.75;
                    return hand.add(lift(rad(angle+k*1.9,k*.56),h*k));},5,.02,MINT,a.power*sin(f*PI),u->1-.8*u,u->1-u,.2,JADE);
            }
        }
        if(!a.body||a.warning<.01)return;
        for(int i=0;i<(cheap?4:14);i++) {
            double theta=TAU*rand(300+i)+t*.049,r=1.12+.75*rand(901+i)-.46*a.warning,f=frac(rand(i+84)+t*.038);
            DoubleFunction<Vec3> path=k->lift(rad(theta+.59*k,r*(1-.3*k)),.1+2.32*k-a.height);
            trail(u->path.apply(f+.21*(u-1)),6,.024,MINT,a.warning*sin(f*PI),u->.31+.69*u,u->u,.14,JADE);
            spark(path.apply(f),.038,MINT,a.warning*.75);
        }
    }
    private void arc(int i) {
        int seed=1417+67*i;
        double bright=rand(seed+3),delay=rand(seed+8)*4.2,cycle=frac(rand(seed)+t*(.006+.004*rand(seed+1)));
        double wave=sm(0,.14,cycle)*cut(.74,1,cycle),fold=sm(delay,delay+9.5,v);
        double gain=(a.strength+.35*a.warning*sm(16+delay,39,t))*wave*(1-fold);
        if(gain<.002)return;
        double speed=(i%3==0?.048:i%3==1?.057:.067)+.004*rand(seed+4),angle=i*2.39996+speed*t;
        double span=(.94+1.32*rand(seed+2))*(1-.83*fold),base=-.125+1.14*((i*7)%18)/18,tilt=.105+.23*rand(seed+5);
        class Track {
            Vec3 at(double f,double delta) {
                double az=angle+(f-1)*span+.6*fold;
                double lat=base+tilt*sin(az*2+i*3.77)+.068*cos(3*az-seed+t*.012)+delta;
                return lift(rad(az,cos(lat)),sin(lat)).scale((a.radius-.018)*(1-.12*fold*(1-f)));
            }
        }
        Track track=new Track();
        double near=track.at(.62,0).normalize().dot(a.eye.normalize()),alpha=gain*(.47+.53*sm(-.7,.45,near))*(.4+.49*bright);
        int c=i%4==0?LIME:i%3==0?WHITE:MINT;
        trail(u->track.at(u,0),cheap?22:44,.024+bright*.014,c,alpha,
                u->.16+.84*sm(0,.44,u)+.19*sm(.66,.94,u)-.61*sm(.93,1,u),
                u->.055+.57*sm(.01,.68,u)+.55*sm(.68,.985,u),.126,i%4==0?LIME:JADE);
        if(!cheap&&i%3!=1)trail(u->track.at(.14+.82*u,.01+.02*(1-u)),29,.015,MINT,.4*alpha,
                u->.24+sin(PI*u),u->sin(PI*u),.066,JADE);
        double sweep=frac(rand(seed+11)+t*(.017+.007*rand(seed+12))),front=.015+.985*sweep,tail=max(0,front-.31);
        double power=alpha*sm(.01,.19,sweep)*cut(.84,1,sweep);
        trail(u->track.at(tail+(front-tail)*u,0),12,.029,WHITE,.83*power,u->.12+.93*u,u->u*u,.26,MINT);
        spark(track.at(front,0),.068,WHITE,power*.94);
        spark(track.at(1,0),.048+bright*.02,c,alpha*.96);
        if(!cheap)spark(track.at(frac(sweep+.48),.021),.039,MINT,alpha*sin(PI*frac(sweep+.48)));
    }
    private void inward(int i) {
        double cycle=(t-40+rand(791+i)*9)/(7.3+3.6*rand(172+i)),f=frac(cycle);
        int id=i*931+(int)floor(cycle)*177+31;
        double angle=TAU*rand(id),h=(.16+3.83*rand(id+1)-1.04)*a.radius/4.5;
        double r=(.63+.35*rand(id+2))*sqrt(max(0,a.radius*a.radius-h*h)),sw=(rand(id+3)-.5)*1.49;
        DoubleFunction<Vec3> path=g->lift(rad(angle+sw*g+.08*sin(g*3.4),.18+(1-g)*r),
                (1-g)*h+.31*sin(g*PI)*(rand(id+4)-.42));
        double head=min(1,f*1.34),tail=max(0,f*1.34-.18-.24*rand(id+6));
        double alpha=a.strength*sm(0,.12,f)*cut(.68,.97,f)*(.62+.32*rand(id+7));
        if(tail>=head)return;
        trail(u->path.apply(tail+u*(head-tail)),10,.021+rand(id+8)*.019,i%3==0?MINT:WHITE,alpha,
                u->.11+.89*pow(u,.6),u->.08+.92*pow(u,.8),.155,MINT);
        spark(path.apply(head),.047,MINT,alpha*.75);
    }
    // 表面仅取最新闪光，独立弹迹逐笔采样。仅使用已走过的线段，不延伸到预计命中点。
    static void flashes(ControlFrame a) {
        for(var tag:a.data.getList("shots",Tag.TAG_COMPOUND)) {
            var e=(net.minecraft.nbt.CompoundTag)tag;
            double k=a.t-40+a.data.getInt("windup")-e.getInt("at");
            if(e.getBoolean("hit")){a.hit=cut(.1,5,k);a.impact=a.point(e,"p");}
            else {a.caught=cut(0,4.5,k);a.touch=a.point(e,"p");}
        }
    }
    private void shots() {
        for(var tag:a.data.getList("shots",Tag.TAG_COMPOUND)) {
            var e=(net.minecraft.nbt.CompoundTag)tag;
            double k=t-40+a.data.getInt("windup")-e.getInt("at");
            if(k<0||k>7)continue;
            Vec3 p=a.point(e,"p"),from=a.point(e,"from");
            boolean hit=e.getBoolean("hit");
            double f=hit?cut(.1,5,k):cut(0,4.5,k);
            if(from.distanceToSqr(p)>1e-5) {
                Vec3 start=p.add(from.subtract(p).normalize().scale(min(8,p.distanceTo(from))));
                trail(u->start.lerp(p,u),12,hit?.067:.047,hit?WHITE:GOLD,f,u->.17+.83*u,u->u,.26,hit?MINT:0xff8832);
            }
            if(hit) {
                flash(p,f,.88,GOLD); burst(p,k,24,.99,7,746,GOLD);
            } else {
                flash(p,f,.73,MINT); burst(p,k,13,.61,4.8,192,MINT);
                Vec3 normal=p.normalize(),x=normal.cross(abs(normal.y)>.98?a.right:Y).normalize(),y=normal.cross(x);
                double r=.09+.59*ease(k/4.6);
                trail(u->p.add(x.scale(r*cos(TAU*u))).add(y.scale(r*sin(TAU*u))),32,.031,WHITE,.83*f,
                        u->1,u->.71+.29*cos(5*u*TAU),.13,JADE);
                var shot=a.entity.level().getEntity(e.getInt("id"));
                if(shot instanceof net.minecraft.world.entity.projectile.Projectile && v<0) {
                    Vec3 head=position(shot,a.partial).subtract(a.center);
                    if(head.length()<a.radius+.5)flash(head,.8,.39,MINT);
                }
            }
        }
    }
    void draw() {
        if(a.power>.001)warn();
        if(!a.body)return;
        for(int i=0;i<(cheap?9:18);i++)arc(i);
        if(a.active&&v<0) {
            for(int i=0;i<(cheap?6:15);i++)inward(i);
            shots();
        }
        if(v>=0&&!cheap)for(int i=680;i<737;i++) {
            double f=(v-rand(i)*5.8)/8.8;
            if(f<0||f>1)continue;
            double theta=rand(i+151)*TAU+.72*f,h=rand(i+22)*1.39-.19;
            spark(lift(rad(theta,cos(h)),sin(h)).scale((1-.55*f*f)*a.entity.radius()*.96),.056,MINT,.89*sin(PI*f));
        }
    }
}
