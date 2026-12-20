package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import com.mojang.blaze3d.vertex.BufferBuilder;
import static com.summy.threat.legendary.ControlFrame.*;

/** 四方缚印三稿：锁定只画身侧，命中后才执行二稿方阵和断链。 */
final class SealStrokes extends ControlBrush {
    private static final int PLUM=0x7135ff,LILAC=0xae80ff,ICE=0x81dcff,MILK=0xfff2ed,GOLD=0xffc677,SILVER=0xe1d5ff;
    private final double u,hold,theta,pop,pin;
    SealStrokes(ControlFrame a,BufferBuilder b) {
        super(a,b);
        u=a.age; hold=t-max(0,v); theta=frac((hold-34)/104);
        pop=sm(.3,1.7,u)*cut(2.4,6.8,u); pin=a.pin;
    }
    private void ray(Vec3 p,Vec3 q,double w,int c,double gain,boolean flat) {
        if(!cheap)line(p,q,w*3.4,PLUM,gain*.31,flat);
        line(p,q,w,c,gain,flat);
    }
    private void flare(Vec3 p,double r,double f) {
        glow(p,1.45*r,PLUM,f*.58); glow(p,.64*r,LILAC,.78*f); glow(p,.3*r,MILK,f);
        halo(p,1.72*r,.045*r,SILVER,.72*f,1); halo(p,.049*r,.68*r,MILK,.87*f,4);
    }
    private Vec3 screen(double angle,double r) {return a.right.scale(cos(angle)*r).add(a.up.scale(sin(angle)*r));}
    private void mark() {
        for(int k=0;k<46;k++) {
            int id=23+k*93;
            double ph=frac(rand(id)+t*(.018+.02*rand(id+1))),angle=rand(id+3)*TAU+ph*1.53;
            double d=.52+.45*rand(id+8),al=a.warning*sin(ph*PI);
            Vec3 p=a.guard?a.eye.add(a.look.scale(d)).add(a.right.scale((k%2==0?-1:1)*d*a.lens*(1.04+rand(id+6)*.88)))
                    .add(a.up.scale(d*a.lens*(ph*2.55-1.32))):lift(rad(angle,.41+.35*rand(id+2)+ph*.17),.24+1.94*ph);
            if(k%3==0)halo(p,a.guard?.16:.33,a.guard?.33:.65,LILAC,.33*al,1);
            else {
                ray(p,lift(p,a.guard?.024:.068),a.guard?.009:.022,k%4==0?MILK:ICE,al,false);
                spark(p,a.guard?.014:.044,SILVER,al);
            }
        }
        if(!a.guard)for(int side=-1;side<=1;side+=2)for(int i=0;i<19;i++) {
            double f=i/19.;
            ray(spiral(f,side),spiral(f+.055,side),.028,LILAC,.64*a.warning*sin(PI*f),false);
        }
    }
    private Vec3 spiral(double f,int side){return lift(rad(f*1.98+t*.11+side*1.54,.66+.12*sin(f*5)),.28+1.66*f);}
    private void palms() {
        double converge=sm(23,32.4,t),g=a.power,charge=g*sm(11,27,t),pulse=charge*(.32+.68*a.peak);
        Vec3 center=lift(a.focus,.44*(1-a.raised)*(1-converge));
        int hue=mix(LILAC,0xffab3d,converge);
        for(int s=-1;s<=1;s+=2) {
            Vec3 hand=s<0?a.hand:a.other;
            double own=g*(1-(s>0?.76:.34)*converge);
            flare(hand,.41+g*.18,own*1.08*(1-.87*converge));
            for(int i=0;i<(cheap?8:30);i++) {
                int k=991+s*183+i*7;
                double f=frac(t*.038+rand(k)),angle=rand(k+2)*TAU+f*2.5;
                Vec3 p=hand.add(lift(rad(angle,(1-f)*(.5+rand(k+4))),(.5-rand(k+6))*1.85*(1-f)));
                spark(p,.025+.048*f,i%3==0?GOLD:LILAC,own*sm(0,.24,f));
                line(p,p.lerp(hand,.17),.021,ICE,own*.53);
            }
            for(int h=0;h<3;h++) {
                Vec3 last=hand;
                for(int i=1;i<=12;i++) {
                    double f=i/12.;
                    Vec3 p=lift(hand.lerp(center,f),(.19*h-.18)*sin(PI*f)+.043*sin(f*9+t*.65+h));
                    ray(last,p,.025+h*.009,h==1?MILK:LILAC,g*sm(10,27,t)*(.41+.26*sin(i*.54-t*.8+h))*(1-converge),false);
                    last=p;
                }
            }
        }
        flare(center,.48+.37*a.peak,charge*(1-.91*converge));
        if(t<=19)return;
        for(int i=0;i<(cheap?4:7);i++) {
            int id=704+i*83;
            double angle=i*2.399+.31*rand(id)+.046*t,span=(.67+.66*rand(id+8))*(1-.53*a.peak);
            Vec3 last=center;
            for(int k=1;k<=13;k++) {
                double f=k/13.,amp=sm(19,26,t)*cut(30.4,32.7,t)*g*(1-f)*(.4+.6*sm(.38,1,frac(f+t*.143+rand(id))));
                Vec3 p=center.add(screen(angle+.36*sin(f*4+.17*t+i)+.11*sin(10*f+i)+.12*f,span*f));
                ray(last,p,.013+.025*(1-f),mix(hue,LILAC,f),amp,false);
                if(!cheap)line(last,p,.16,LILAC,.14*amp);
                last=p;
            }
        }
        glow(center,1.57,hue,pulse*.7*(a.guard?.8:1));glow(center,.73,hue,.95*pulse);
        halo(center,.255,.29,MILK,1.44*pulse,4);
    }
    // 引线两端分别取施法掌和冻结上身。散弧只在服务端确认命中后出现。
    private Vec3 mid(double f,double k) {
        double flow=min(5,max(0,u))-.5*(1-clamp((t-32.4)/1.6)),bend=sm(33.55,36.5,t);
        double w=sin(PI*f),p=f*TAU,angle=p*2.75-flow*.39;
        double curl=.088*sin(2.15*p+.4-flow*.4)+.048*sin(p*5.6+.37*flow)+.02*sin(p*14.5-flow*.7);
        double loop=exp(-pow((f-.69)*6,2)),shift=w*(.065*cos(p*2.74+flow*.35)+.08*k*cos(angle));
        double h=w*(.14+.19*sin(p*1.39-flow*.15)+.135*cos(angle*1.3)*k+curl*(.55+bend));
        return lift(a.focus.lerp(a.goal,f).add(a.side.scale(shift*(.19+.81*bend)))
                .add(a.forward.scale(-.16*loop*sin(9*p+.2*flow)*bend)),h*(.18+.82*bend)+.15*loop*cos(9*p+.2*flow)*bend);
    }
    private double guard(double f) {
        return a.guard?(.17+.62*sm(1,4.5,u))*cut(.63+.27*sm(1,4,u),.95+.05*sm(1,4,u),f):1;
    }
    private void bridge() {
        double front=clamp((t-32.4)/1.6),decay=sm(1.2,10,u),power=sm(32.4,32.9,t)*cut(3.7,9.7,u);
        double flash=power*cut(.45,4.1,u);
        glow(a.focus,1.35,0xffa14b,flash*.55);glow(a.focus,.54,0xffa14b,flash*.86);halo(a.focus,.23,.22,MILK,flash*1.3,4);
        if(a.active&&u<6.4) {
            burst(a.focus,u,16,.89,6.4,6581,GOLD);
            for(int k=0;k<3;k++)for(int i=0;i<18;i++) {
                double f=i/18.,angle=k*TAU/3+1.76*f+.15*u,r=(.126+.52*ease(u/5))*(1+.057*sin(angle*6-.45*u));
                ray(a.focus.add(screen(angle,r)),a.focus.add(screen(angle+.105,r)),.037,LILAC,
                        .58*sin(f*PI)*sm(0,.92,u)*cut(1.6,5.3,u),false);
            }
        }
        int n=cheap?42:86;
        for(int i=0;i<n;i++) {
            double f=i/(double)n,end=min(front,(i+1.25)/n);
            if(f>=front)break;
            double seed=rand(390+i),breakup=cut(.23+seed*.49,.74+seed*.25,decay);
            double width=.034+.018*sin(6*TAU*f-.48*max(0,u))+.026*seed;
            double g=power*guard(f)*breakup*cut(.12+f*5,2.52+6.8*f,u)*(.8+seed*.33)*cut(.4+.4*f,1,decay);
            if(g<.003)continue;
            Vec3 x=mid(f,0),y=mid(end,0);
            if(!cheap) {
                line(x,y,width*5.3,PLUM,g*.24);line(x,y,width*2.4,LILAC,.43*g);
                if(i%2==0)for(int k=-1;k<=1;k+=2)line(mid(f,k),mid(end,k),.022,k>0?SILVER:LILAC,g*(.26+.48*seed));
            }
            ray(x,y,width,mix(mix(MILK,GOLD,.6*cut(.05,.46,f)),LILAC,.22+.19*sin(f*19)),g*1.08,false);
            if(i%8==0)spark(x,.06,SILVER,g*.95);
        }
        if(front<1)flare(mid(front,0),.53,guard(front)*power);
        if(cheap||!a.active)return;
        for(int id=9000;id<9214;id++) {
            double f=rand(id+57),age=clamp(u/(3.5+rand(id)*6.5)),angle=rand(7+id)*TAU;
            double g=guard(f)*sm(0,.9,u)*cut(.4,1,age)*(.36+.64*sm(.08,.58,f))*(.3+rand(id+141)*.64);
            if(g<.002)continue;
            double drift=(.014+rand(id+645)*.35)*(age*age+.05);
            Vec3 p=lift(mid(f,.62*sin(angle)).add(rad(angle,drift)),-.05*age*age);
            line(p,p.add(mid(f+.012,0).subtract(mid(f,0)).normalize().scale(.008+.076*pow(1-age,2))),.02,ICE,g);
            spark(p,.018+.026*rand(id+17),id%4==0?MILK:LILAC,g);
        }
        for(int k=0;k<4;k++) {
            Vec3 last=a.goal;
            for(int i=1;i<=31;i++) {
                double f=i/31.,vis=sm(.4+f,1.8+f,u)*cut(3.4+f,7.6+f,u)*sin(f*PI)*guard(1-.28*f);
                Vec3 p=lift(mid(1-f*.32,0).add(a.side.scale(.1*sin(f*8+.6*k))).add(a.forward.scale(.24*sin(f*6+k*.12))),
                        .05+sin(f*PI)*(.38+.73*sm(1,5,u)-.10*k));
                ray(last,p,.036+k*.005,k%2==0?GOLD:MILK,.23*vis,false);last=p;
            }
        }
    }
    private void impact() {
        Vec3 torso=Y.scale(1.34),ground=Y.scale(.058);
        double near=a.guard?.27+.73*sm(1.8,4.1,u):1;
        if(!a.guard||u>=1.72) {
            flare(torso.add(a.eye.subtract(torso).normalize().scale(.44)),1.21,a.boom*near);
            double r=.19+1.46*ease(u/6);
            for(int i=0;i<44;i++)ray(torso.add(screen(i*TAU/44,r)),torso.add(screen((i+1)*TAU/44,r)),.062,ICE,a.boom*.43*near,false);
            burst(torso,u,60,1.9,11,162,SILVER);
            Vec3 p=Y.scale(1.47);double f=a.boom*(a.guard?.12:1);
            halo(p,3.1,1.9,PLUM,f*.65,1);halo(p,3.54,.044,LILAC,f*.96,1);halo(p,2.87,.018,MILK,f*.66,1);
            halo(Y.scale(1.28),.35,2.7,MILK,.6*pop*near,1);
        }
        double r=.36+1.78*ease(u/3.9),gain=sm(.3,.94,u)*cut(1.6,4,u)*(a.guard?.62:1);
        halo(ground,2.96,2.96,PLUM,.62*pop*near,3);
        for(int i=0;i<60&&gain>0;i++) {
            double d=i*TAU/60;
            ray(ground.add(rad(d,r)),ground.add(rad(d+.108,r)),.062,mix(LILAC,MILK,.72),gain*(.66+.25*sin(5*d)),true);
            if(i%3==0)line(ground.add(rad(d,r*.82)),ground.add(rad(d,r*1.08)),.047,LILAC,.55*gain,true);
        }
    }
    // 竖向雾片的下边固定在描线位置，相位随周长连续越过角点。
    private void curtain(Vec3 p,Vec3 axis,double w,double h,int c,double f,int kind,double drift) {
        if(f<.002||h<=0)return;
        Vec3 x=axis.scale(w),top=lift(p,h).add(axis.scale(drift));
        quad(p.subtract(x),top.subtract(x),top.add(x),p.add(x),c,f,kind);
    }
    private void mist(Vec3 p,Vec3 axis,double w,double h,double f,double phase,boolean corner) {
        double warmth=.75*pop+.10*(1+sin(phase)),nudge=.06*sin(t*.19+phase);
        int c=mix(0x7d57f0,0xffa152,warmth);
        curtain(p,axis,w,h,c,f*(cheap?.67:.83),corner?5:6,nudge);
        if(cheap)return;
        curtain(p,axis,w*.45,h*.82,mix(SILVER,MILK,warmth),f*.5,5,nudge*.38);
        halo(p,w*1.32,w*1.32,c,f*.58,3);halo(lift(p,.11*h),w*.97,h*.66,LILAC,.18*f,1);
    }
    private static Vec3 corner(int i) {return new Vec3(i==0||i==3?-1.55:1.55,.042,i<2?-1.55:1.55);}
    private static final double[][] SYMBOLS={
        {1.33,0,1.55,-.128,1.77,0,1.55,.128,1.33,0},
        {1.55,-.19,1.55,.035,1.43,.18,1.55,.265,1.67,.18,1.61,.13},
        {-.18,.03,0,.21,.25,.21,.37,.095,.46,.095},
        {.03,-.18,.21,0,.21,.25,.095,.37,.095,.46},
        {-.18,0,0,-.18,.18,0,0,.18,-.18,0}};
    private void edge(int j) {
        Vec3 base=corner(j),next=corner((j+1)%4),axis=next.subtract(base).normalize(),in=base.add(next).scale(-1).normalize();
        int color=pin>0&&a.data.getInt("count")%4==j?GOLD:SILVER;
        double appear=sm(.68,2.68,u),lit=a.strength*cut(4,14,v)*(1+.29*sm(-.1,1.6,v)*cut(1.6,4,v));
        for(int i=0;i<40;i++) {
            double f=i/40.,d=frac(theta*2-(f+j)*.5),seed=rand(i*27+j);
            double power=cut(1+4*seed,7+6*seed,v)*sm(f*.67,f*.67+.33,appear),head=cut(0,.115,d);
            double intensity=power*(.67+head*.42+pop*.41);
            if(abs(f-.5)<.039)continue;
            Vec3 p=base.lerp(next,f),q=base.lerp(next,f+.0255);
            ray(p,q,.032+head*.031+pop*.019,mix(color,MILK,pop),intensity,true);
            if(!cheap&&i%10<6&&i>3&&i<37)ray(p.add(in.scale(.074)),q.add(in.scale(.074)),.013,LILAC,intensity*.59,true);
            if(head>.4)halo(p,.19,.19,LILAC,.21*power,3);
        }
        for(int k=0;k<SYMBOLS.length;k++) {
            Vec3 last=null;double[] path=SYMBOLS[k];
            for(int i=0;i<path.length;i+=2) {
                Vec3 p=base.add(axis.scale(path[i])).add(in.scale(path[i+1]));
                if(last!=null)ray(last,p,k==1?.022:.025,k==4?ICE:k==1?LILAC:color,lit*(k==2||k==3?.8:1),true);
                last=p;
            }
        }
        double flame=lit*(.61+.14*sin(t*.233+1.57*j)+.13*pin);
        halo(lift(base,.02),.84,.84,PLUM,.36*flame,3);halo(lift(base,.21),.28,.82,LILAC,.33*flame,1);
        spark(lift(base,.047),.12,MILK,flame);
        for(int i=0;i<(cheap?2:13);i++) {
            int seed=i+97*j;
            double phase=frac(hold*(.016+.009*rand(seed+4))+rand(seed)),h=(.25+.89*rand(seed+12))*(.48+.56*phase);
            Vec3 loc=lift(base,.02).add(rad(rand(seed+1)*TAU,rand(seed+24)*.166)),top=lift(loc,h*a.strength);
            line(loc,top,.023+rand(seed+10)*.04,i%2==0?SILVER:LILAC,flame*sin(phase*PI)*.28);
            if(i%2!=0)spark(lift(top,phase*.32),.032,ICE,flame*cut(.67,1,phase));
        }
        double crest=1.11+.18*sin(hold*.19+j*2.7)+.48*pop,cp=flame*(.79+pop*.29);
        mist(base,a.right,.45,crest*1.12,cp,j,true);
        if(!cheap)mist(base,axis,.25,crest*.89,.37*cp,j+.3,true);
        for(int k=0;k<13;k+=cheap?2:1) {
            double f=(k+.5)/13,d=frac(theta*2-j*.5-f*.5),ph=t*.21+4.7*j+k*.57;
            double pass=max(exp(-pow((frac(d+.5)-.5)/.048,2)),cut(.03,.21,d)*.84),swell=.6+.4*sin(ph);
            double h=.28+.25*swell+pass*(.41+.22*swell)+.46*pop;
            mist(base.lerp(next,f).add(in.scale(.01)),axis,.35,h*1.12,lit*(.057+.57*pass+.12*pop)*(.72+.4*swell),ph,false);
        }
        if(!cheap)for(int i=0;i<12;i++) {
            double f=frac(hold*.013+.5*i/12+rand(j*13+i)*.36),k=frac(hold*.041+rand(i+j*53));
            Vec3 p=base.lerp(next,f).add(in.scale(.054));
            double h=(.23+.71*rand(721+j*23+i))*k,al=sin(k*PI)*lit;
            line(lift(p,h*.62),lift(p,h),.015,SILVER,.53*al);spark(lift(p,h),.029,MILK,.72*al);
        }
        if(v>=0)burst(lift(base,.1),v,12,.61,14,295*j,LILAC);
    }
    private static final double[] X={-.58,.58,1,1,.58,-.58,-1,-1}, Z={-1,-1,-.46,.46,1,1,.46,-.46};
    // 地链四处开扣，活动链翻转，拘束链由身侧逐节回弹。退出后不跟随已自由移动的目标。
    private void link(Vec3 p,Vec3 along,Vec3 across,double length,double width,double gain,int color,int id) {
        if(gain<.006)return;
        boolean tether=id>=540,ground=id<300;
        int index=tether?(id-540)%21:ground?id-147:id-362;
        double delay=tether?.1+(9-index)*.26:ground?1.4+abs(index%8-4)*.45:2-.7*index/35;
        double delta=v-delay,f=clamp(delta/(7.7+rand(id+42)*2.2));
        Vec3 x=along.normalize().scale(length),z=across.normalize().scale(width);
        if(v>=0) {
            double pulse=sm(-.67,.1,delta)*cut(.12,1.42,delta),twist=rand(id*19)*2-1;
            gain*=cut(.17,1,f)*(1+.46*pulse);
            if(gain<.006)return;
            if((tether?index==8:ground?index%8==4:index%9==0)&&delta>=0) {
                burst(p,delta,13,tether?.53:.35,5.4,id+920,SILVER);glow(p,.42,MILK,.48*pulse);
            }
            Vec3 out=p.multiply(1,0,1).normalize();
            Vec3 dir=out.scale(tether?.41+rand(id)*.24:.18+rand(id)*.33).add(out.cross(Y).scale(twist*.38));
            p=lift(p.add(dir.scale(ease(f))),(.13+.46*rand(id+87))*sin(f*PI)+.1*f);
            double angle=(.54+rand(id*5)*2.6)*f*signum(twist);
            Vec3 normal=x.cross(z).normalize();
            x=x.scale(cos(angle)).add(normal.cross(x).scale(sin(angle))).scale(1-.34*f);
            z=z.scale(cos(angle)).add(normal.cross(z).scale(sin(angle))).scale(1-.41*f);
            if(pulse>0){color=mix(color,MILK,pulse);spark(p,.109,SILVER,pulse*.88);}
        }
        Vec3 last=p.add(x.scale(X[0])).add(z.scale(Z[0]));
        for(int i=0;i<8;i++) {
            int k=(i+1)%8;
            Vec3 next=p.add(x.scale(X[k])).add(z.scale(Z[k]));
            if(delta<=.24||!(i==(index%2==0?1:6)||f>.43&&i==4||f>.56&&i==0)) {
                line(last,next,.031,color,gain*(i==0||i==4?1:.79));
                if(!cheap)line(last,next,.086,PLUM,gain*.22);
            }
            last=next;
        }
    }
    private void groundChain(int j) {
        double f=j/32.,angle=f*TAU,light=cut(.02,.32,frac(2*theta-2*f));
        Vec3 out=rad(angle,1),axis=rad(angle+PI/2,1),p=lift(out.scale(1.085),.085);
        double power=sm(.53+.36*(j%8)/8,1.92+.52*(j%8)/8,u)*(1+.5*pop);
        double pulse=frac(2*theta-2*f+.195),wind=max(exp(-pow((frac(pulse+.5)-.5)/.068,2)),cut(.012,.29,pulse));
        double stretch=.85+.16*sin(5*angle-t*.23);
        if(!cheap&&wind>.001) {
            Vec3 o=lift(p,-.029);double gain=wind*power*cut(.15,5.6,v);
            curtain(o,axis,.31,(.54+.26*wind)*stretch,0xffb178,gain*.57,6,.025);
            curtain(o,axis,.23,.57*stretch,SILVER,gain*.42,5,.016);
            halo(lift(o,.063),.42,.32,0xffb887,.23*gain,1);
            line(lift(o,.03),lift(o,.32*stretch),.036,MILK,.4*gain);
        }
        link(p,axis,lift(out,j%2==0?.14:1.49),.143,.064,power*(.59+.42*light),mix(LILAC,MILK,.38+light*.55),147+j);
    }
    private Vec3 sweep(double f) {
        return lift(rad(f*TAU*1.14+.46,1.085-.26*sm(.06,.36,f)+.06*sin(f*12)),.092+1.38*sm(.02,.91,f)+.14*sin(f*7.4));
    }
    private Vec3 tether(int j,double f) {
        // 链条从方阵角点斜向连接躯干中心，并在中段低于端点弦线自然下垂。
        Vec3 torsoAnchor = a.goal.add(0, .38, 0);
        Vec3 path = corner(j).lerp(torsoAnchor, f);
        return lift(path, -.24 * sin(PI * f) + .035 * pin * sin(f * 5));
    }
    private void chains() {
        for(int j=0;j<32;j++)groundChain(j);
        double cycle=frac((hold-36)/75)*75;
        for(int j=0;j<36&&hold>=36;j++) {
            double f=j/35.,front=cycle-24*f,gain=sm(-.2,1.45,front)*cut(10,17,front);
            if(gain<=.001)continue;
            Vec3 p=sweep(f),d=sweep(f+.002).subtract(sweep(f-.002)).normalize(),right=d.cross(Y).normalize();
            link(p,d,right.cross(d).scale(j%2==0?.97:.43).add(right.scale(j%2==0?-.25:.91)),.138,.066,gain*.96,j%2==0?SILVER:ICE,362+j);
            if(front<2.3)spark(p,.116,MILK,gain);
        }
        for(int j=0;j<4;j++) {
            for(int i=0;i<10;i++) {
                double f=(i+.5)/10,gain=sm(1.5+f*2.6,2.85+f*2.6,u);
                Vec3 d=tether(j,f+.01).subtract(tether(j,f-.01)).normalize(),x=d.cross(Y).normalize();
                link(tether(j,f),d,x.lerp(x.cross(d),i%2==0?.87:.09),.134,.054,gain*(.54+.37*pin+.18*pop),mix(SILVER,GOLD,pin),540+j*21+i);
            }
            if(pin>0&&j%2==a.data.getInt("count")%2)burst(tether(j,.93),t-a.data.getInt("press"),10,.34,3.8,j*300,GOLD);
        }
    }
    void draw() {
        if(a.body&&a.warning>0)mark();
        if(a.caster&&a.power>0)palms();
        if(a.bridge)bridge();
        if(!a.body||!a.active)return;
        if(u<11&&v<0)impact();
        if(u<=.65)return;
        for(int j=0;j<4;j++)edge(j);
        chains();
        if(!cheap)for(int j=0;j<61;j++) {
            double f=frac(hold*(.008+rand(j+3)*.016)+rand(j+1));
            Vec3 p=lift(rad(j*2.4+f*.68,.89+.87*rand(j+12)),.08+f*1.89+sm(0,12,v)*.63);
            spark(p,.022+.024*rand(j+24),j%4==0?GOLD:SILVER,sin(f*PI)*a.strength*cut(0,16,v)*.85);
        }
        if(v>=0){burst(Y.scale(.83),v,22,1.12,12,613,SILVER);glow(Y.scale(.65),1.36,LILAC,.23*cut(0,8,v));}
    }
}
