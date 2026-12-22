package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.WeakHashMap;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static java.lang.Math.*;
import static com.summy.threat.legendary.ControlFrame.*;

/** R2 逐波：角段、墙体裁剪和消散共用一份波前，任何预算都不能封闭安全缺口。 */
final class ZoneWaves extends ZoneStrokes {
    private static final WeakHashMap<ThreatVisualEntity,Paths> CACHE=new WeakHashMap<>();
    private final boolean dragon;
    private final int tint,hot,dark;
    private final Paths paths;
    private final LegendaryWavePattern pattern;
    private record Paths(long tick,double[] lengths) {}
    ZoneWaves(ZoneRenderer frame, VertexConsumer buf, Matrix4f model){
        super(frame,buf,model);
        dragon=f.dragon;
        pattern=dragon?LegendaryWavePattern.DRAGON:LegendaryWavePattern.DECAY;
        tint=dragon?f.entity.color():0x91ca57;
        hot=dragon?((tint>>1)&0x7f7f7f)+0x7f7f7f:0xe2ffa5;
        dark=dragon?tint:0x487637;
        // 一刻只计算一次每个方向的碰撞距离。多道浪同时到达也不重复投射。
        long tick=f.entity.level().getGameTime();
        int size=lite?128:320;
        Paths old=CACHE.get(f.entity);
        if(old==null || old.tick!=tick || old.lengths.length!=size){
            old=new Paths(tick,new double[size]);
            CACHE.put(f.entity,old);
        }
        paths=old;
    }
    private double limit(double a){
        int n=paths.lengths.length,k=floorMod((int)round(n*a/TAU),n);
        double d=paths.lengths[k];
        if(d==0){
            Vec3 start=o.add(0,.25,0),end=at(r+.01,k*TAU/n,.25);
            var hit=f.entity.level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,f.entity));
            paths.lengths[k]=d=max(.00001,hit.getLocation().distanceTo(start));
        }
        return d;
    }
    @Override void draw(){
        if(!dragon && t<f.w){
            double g=sm(0,5,t)*(.32+.29*sm(0,f.w,t)),radius=min(r,3),q=radius*(1-t/f.w);
            strip(radius-.1,radius,0,TAU,.045,tint,g);
            strip(q-.13,q,0,TAU,.049,hot,g*.66);
        }
        for(int i=0;i<4;i++){
            double age=f.h-i*f.step,gap=pattern.gapCenter(f.axis,i),rest=age-f.data.getInt("last")-1;
            if(age<0){cue(i,age,gap);continue;}
            double outer=min(r,age*f.data.getDouble("speed"));
            if(outer<.015 || rest>=7)continue;
            if(rest>=0){
                int count=lite?24:64;
                for(int k=0;k<count;k++){
                    double a=(k+.5)*TAU/count,rad=max(0,r-.25-rand(k*23)*.77);
                    if(!pattern.inDangerAngle(a,f.axis,i) || rad>limit(a))continue;
                    fog(at(rad,a,.18*cut(0,7,rest)),.46,.19,cap*.32*cut(0,7,rest)*(.57+.43*rand(480+k)));
                }
                continue;
            }
            double inner=max(0,outer-f.data.getDouble("width"));
            if(dragon)for(int side=0;side<2;side++)wave(i,age,inner,outer,gap+side*PI+PI/4,PI/2);
            else wave(i,age,inner,outer,0,TAU);
        }
    }
    private void fog(Vec3 p,double w,double h,double power){
        Vec3 side=f.look.cross(f.up).scale(w),up=f.up.scale(h);
        quad(p.subtract(side).subtract(up),p.subtract(side).add(up),p.add(side).add(up),p.add(side).subtract(up),tint,power,11);
    }
    private void cue(int index,double age,double gap){
        double length=dragon?(index==0?f.w:23):12;
        if(age < -length)return;
        double u=1+age/length,g=sm(0,dragon?.14:.22,u)*cap;
        if(!dragon){
            double rad=min(r,.65+1.84*(1-u)),h=.16+.62*sm(.15,.95,u);
            for(int i=0;i<8;i++){
                double a=i*TAU/8;
                strip(rad-.035,rad+.12,a-.194,a+.194,.044,tint,g*.8);
                stroke(at(rad,a,.045),at(rad,a,h+.045),.069,hot,g,10);
                if(!lite)fog(at(rad,a,h*.89),.32,.53,g*.49);
            }
            return;
        }
        double radius=min(r,index==0?5:3.85),lift=sm(.65,1,u);
        for(int j=0;j<2;j++){
            double a=gap+j*PI+PI/4,b=a+PI/2;
            if(index==0){
                strip(radius-.13,radius,a,b,.052,tint,g*.93);
                strip(radius*(1-u)-.13,radius*(1-u),a,b,.052,hot,g*.86);
            }
            for(int i=0;i<7;i++){
                double dir=a+(i+.5)*PI/14;
                strip(radius-.54-lift*.29,radius-.10,dir-.037,dir+.037,.044,hot,g*(.77+.22*lift));
            }
            for(int sign=-1;sign<=1;sign+=2){
                double edge=(sign>0?a:b)+.022*sign;
                for(int i=0;i<3;i++){
                    double lo=radius+(i==0?-.54:i==1?1:2.3),hi=min(r,radius+(i==0?.5:i==1?1.66:2.66));
                    if(hi>lo)stroke(at(lo,edge,.078),at(hi,edge,.095),.096,hot,g,10);
                }
                Vec3 p=at(min(r,radius+.31),edge,.075),q=p.add(0,.35+.75*lift,0);
                stroke(p,q,.084,hot,g,10);
                if(!lite)fog(q,.34,.54,g*.6);
            }
        }
    }
    private void wave(int index,double age,double lo,double hi,double start,double span){
        int n=max(18,(int)ceil((lite?1.4:2.55)*hi*span)),layers=lite?2:5;
        double power=cap*(.84+.16*sm(0,3,age))*sm(0,.9,hi)*1.10;
        for(int i=0;i<n;i++){
            double a=start+span*i/n,b=start+span*(i+1)/n,m=(a+b)*.5;
            double bound=min(limit(m),min(limit(a),limit(b))),edge=min(hi,bound);
            if(edge<=lo)continue;
            band(lo,edge,a,b,.025,dark,power*(dragon?.36:.29));
            band(lo,min(edge,lo+.065),a,b,.042,tint,power*.23);
            if(edge<hi)continue;
            band(max(lo,hi-.17),hi,a,b,.045,hot,power*.64);
            if(!lite)band(lo+.18*(hi-lo),hi-.1*(hi-lo),a,b,.037,tint,power*.43*(.2+.8*pow(.5+.5*sin(m*31+index*3-age*.42),2)));
            if(dragon && !lite && rand(i+index*427)<.12)continue;
            double folds=.58+.42*pow(sin(m*(dragon?47:23)+index-age*.33),2);
            Vec3 p=at(hi,a,.05),q=at(hi,b,.05);
            for(int j=1;j<=layers;j++){
                double u=(double)j/layers,v=(j-.5)/layers;
                Vec3 x=crest(a,age,lo,hi,u),y=crest(b,age,lo,hi,u);
                quad(p,x,y,q,j==1?tint:hot,power*folds*(dragon?.41:.63)*(1-.79*v)*cut(.57,1,v),16);
                p=x;q=y;
            }
        }
        if(dragon && hi>.32)for(int j=0;j<2;j++){
            double a=start+j*span;
            if(limit(a)<hi)continue;
            Vec3 p=at(hi,a,.09);
            stroke(at(lo,a,.065),p,.076,hot,.86*power,10);
            stroke(p,p.add(0,.51,0),.073,hot,.93*power,10);
            if(!lite)fog(p,.39,.35,.6*power);
        }
        if(lite || hi-lo<.5)return;
        for(int k=0;k<(dragon?32:21);k++){
            int seed=index*887+k*13+19;
            double u=(age*(.11+.05*rand(seed+2))+rand(seed+9))%1,a=start+.035+(span-.07)*rand(seed);
            double radius=lo+(hi-lo)*(.12+.8*u),next=min(hi,radius+.07+.20*rand(seed+1));
            if(next>limit(a))continue;
            double y=.075+(dragon?.62:.51)*sin(PI*u)*rand(seed+3);
            stroke(at(radius,a,y),at(next,a,y+.07),.022,hot,power*.65*sin(PI*u),1);
        }
    }
    private Vec3 crest(double angle,double age,double lo,double hi,double u){
        double top=dragon?min(.64,hi*.30):min(.8,.05+hi*.46);
        double height=top*(dragon?.51+.49*(.5+.5*sin(angle*12-age*.65)):.92+.065*pow(.5+.5*sin(angle*17-age*.7),2));
        return at(hi-min((hi-lo)*.72,height*(dragon?1.4:.64))*pow(u,1.65),angle,.05+(height-.05)*u);
    }
}
