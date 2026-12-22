package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.*;
import static com.summy.threat.legendary.WaveRenderer.Kind.*;
import static java.lang.Math.*;

/** 引力实验与声场实验的世界坐标笔触。圆形计时与实际结算分开，不由波前发起判定。 */
final class WaveStrokes extends WorldStrokeBrush {
    final WaveRenderer.Part p;
    final WaveRenderer f;
    final Vec3 a;
    final double h,t,r,guard;
    final boolean cheap;
    final int c,edge,hot,ice;
    WaveStrokes(WaveRenderer.Part p,VertexConsumer buffer,Matrix4f model){
        super(p.f.eye,p.f.anchor,p.f.up,p.f.forward,p.distance<2?1:0,p.f.pixel,buffer,model);
        this.p=p;f=p.f;a=p.a;t=max(0,f.t);h=p.age;r=f.r;cheap=p.quality!=0;
        guard=.37+.63*sm(.24,1.9,p.distance);
        int base,deep,light=0;
        switch(f.v.visualId()){
            case "gravity_pulse" -> {base=0xa56be8;deep=0x6238dc;}
            case "reverse_gravity" -> {base=0xb88cff;deep=0x9164ef;}
            case "dragonfall_edict" -> {base=0x7952da;deep=0x5736cd;}
            case "dominion_roar" -> {base=0xce9850;deep=0x855731;light=0xffddaa;}
            case "deepdark_resonance" -> {base=0x2d98a5;deep=0x28667b;light=0xa6f4e7;}
            default -> {base=0x3d9cae;deep=0x2f6f7e;light=0xb2f2e2;}
        }
        c=base;edge=deep;hot=light==0?mix(c,0xffffff,.78):light;ice=mix(c,0xa3e8ff,.7);
    }
    void draw(){
        switch(p.kind){
            case PULSE -> pulse();
            case PULL -> pull();
            case LIFT -> rising();
            case CROWN -> crown();
            case ROAR -> roar();
            case HIT,BURST,GUARD,SLOW,STACKS -> resonance();
            case CASTER -> caster();
            case LISTENER -> {for(int i=0;i<3;i++)arc(lift(a,.09),.467,.033,edge,.46,i*TAU/3+.2,.71,15);}
            case POINT,ECHO -> echo();
        }
    }
    static Vec3 at(Vec3 o,double u,double radius,double y){return lift(o.add(rad(u,max(0,radius))),y);}
    private void line(Vec3 x,Vec3 y,double w,int color,double alpha){
        if(alpha<.003 || x.distanceToSqr(y)<1e-10)return;
        Vec3 side=y.subtract(x).cross(f.eye.subtract(x)).normalize().scale(max(f.pixel*p.distance,w*(fallback==null?1:.28)));
        quad(x.subtract(side),x.add(side),y.add(side),y.subtract(side),color,alpha*guard,10);
    }
    private void bar(Vec3 x,Vec3 y,double w,int color,double alpha){
        if(!cheap)line(x,y,w*3.3,c,.22*alpha);
        line(x,y,w,color,alpha);
    }
    private void fog(Vec3 x,Vec3 y,double w,int color,double alpha){
        if(cheap || alpha<.003)return;
        Vec3 side=y.subtract(x).cross(f.eye.subtract(x)).normalize().scale(w);
        timed(x.subtract(side),x.add(side),y.add(side),y.subtract(side),color,alpha*guard,14,t);
    }
    private void glow(Vec3 o,double w,double height,int color,double alpha,boolean flat){
        if(cheap || alpha<.003)return;
        Vec3 x=(flat?new Vec3(1,0,0):f.right).scale(w),y=(flat?new Vec3(0,0,1):f.up).scale(height);
        quad(o.subtract(x).subtract(y),o.subtract(x).add(y),o.add(x).add(y),o.add(x).subtract(y),color,alpha*guard,11);
    }
    private void star(Vec3 o,double w,int color,double alpha){
        glow(o,w*2.7,w*2.7,c,.39*alpha,false);
        Vec3 x=f.right.scale(w*.7),y=f.up.scale(w*1.69);
        quad(o.subtract(x).subtract(y),o.subtract(x).add(y),o.add(x).add(y),o.add(x).subtract(y),color,alpha*guard,12);
        if(!cheap)line(o.subtract(x.scale(1.8)),o.add(x.scale(1.8)),w*.37,color,.82*alpha);
    }
    private void facet(Vec3 o,double phi,double w,double b,int color,double alpha){
        Vec3 x=rad(phi,w),y=rad(phi+PI/2,b);
        quad(o.add(x),o.add(y),o.subtract(x),o.subtract(y),color,alpha,16);
    }
    private void arc(Vec3 o,double radius,double w,int color,double alpha,double start,double span,int kind){
        if(radius<.005 || alpha<.003)return;
        double density=kind==15?(cheap?9:16):max(10,min(48,radius*(cheap?2.4:4.6)));
        int n=max(3,(int)ceil(span*density));
        w=min(radius*.7,max(w,f.eye.distanceTo(o)*(kind==15?.0018:.0066)))*(fallback==null?1:.28);
        Vec3 x=o.add(rad(start,radius-w)),y=o.add(rad(start,radius+w));
        for(int i=1;i<=n;i++){
            double u=start+span*i/n;
            Vec3 m=o.add(rad(u,radius-w)),k=o.add(rad(u,radius+w));
            quad(x,y,k,m,color,alpha,kind);x=m;y=k;
        }
    }
    private void rim(Vec3 o,double radius,double w,int color,double alpha){
        arc(o,radius,w,color,alpha,0,TAU,10);
        if(!cheap)arc(o,radius-.08,w*2.8,edge,alpha*.20,0,TAU,10);
    }
    // B03：整圈收完即结束；后续的断丝只来自真实牵引槽。
    private void pulse(){
        Vec3 o=lift(a,.048);double scale=min(1,r/3);
        if(f.warning){
            double radius=.92*r*clamp(-h/max(1,f.wind)),power=.62+.38*sm(0,4,t);
            rim(o,r,.095,c,power);glow(o,r*1.14,r*1.14,edge,.053,true);
            for(int i=0;i<4;i++){
                double u=i*PI/2;
                arc(o,r-.31*scale,.075,ice,.88*power,u-.19,.38,10);
                for(int z:new int[]{-1,1}){
                    bar(at(o,u+z*.078,r-.23*scale,0),at(o,u,r-1.09*scale,0),.123*scale,hot,.93*power);
                    bar(at(o,u+z*.235,r-.38*scale,0),at(o,u+z*.235,r-.05*scale,0),.085*scale,c,1.15*power);
                }
                arc(o,radius,.097,hot,power,u+.046,PI/2-.092,10);
                if(!cheap && radius>.4)facet(at(o,u,radius,0),u,.198,.097,hot,power);
            }
            if(!cheap)for(int i=0;i<24;i++){
                double u=i*2.39996,q=frac(t*.055+rand(87+i));Vec3 x=at(o,u,(.96-q*.135)*r,.06+.24*sin(q*PI));
                line(x,x.add(rad(u,.23*scale)),.056,ice,.86*sin(q*PI));
            }
            return;
        }
        double alpha=cut(2.35,4.6,h);
        glow(o,3.34*scale,3.34*scale,c,(.19+.45*sm(.35,2.8,h))*alpha,true);
        glow(lift(o,.64),2.2*scale,1.28,c,.21*alpha,false);
        int count=cheap?14:46;
        for(int j=0;j<count;j++){
            int k=j*203+17;double u=TAU*(j+.58*rand(k))/count,d=rand(k+1)*.78,q=clamp((h+.3-d)/(3.75-d));
            if(h<d*.42 || q>=1)continue;
            double dist=(.77+.23*rand(k+18))*r*(1-sm(0,1,q)),y=.06+rand(k+6)*.64,power=alpha*(.36+.64*sin(q*PI));
            Vec3 x=at(o,u,dist+.1*scale,y*(1-.9*sm(0,1,q))),end=at(o,u,min(r,dist+scale*(.19+(.42+1.38*sin(q*PI))*cut(.66,1,q))),y*.77);
            fog(x,end,.84*scale,edge,power*.65);glow(x,.69*scale,.34,c,power*.28,false);
            Vec3 mid=x.lerp(end,.38);line(mid,end,.065,edge,power*.55);bar(x,mid,.069,j%3==0?hot:c,power*.84);
            star(x,.165*scale,hot,1.15*power);
        }
        dust(1.4,3,.96*scale,14,.78);
    }
    private void pull(){
        Vec3 side=p.b.subtract(a).cross(Y).normalize();int n=cheap?2:3;
        for(int i=0;i<n;i++){
            double q=clamp(frac(h*.15+(double)i/n+(p.index%11)*.117)*1.15);
            if(q<.02 || q>=1)continue;
            double alpha=cut(f.duration-1.6,f.duration,h)*(.48+.5*sin(q*PI));
            Vec3 off=side.scale((i-1)*.164),end=lift(a.lerp(p.b,q).add(off),.085*sin(q*5+i));
            bar(a.lerp(p.b,max(0,q-.21)).add(off),end,.078,i==1?hot:c,alpha);star(end,.185,hot,alpha);
        }
    }
    // A07 二次精修：贴地折翼在首判上翻，末十刻收窄转白，撤界后才让碎屑下落。
    private void rising(){
        double after=h-f.duration,scale=min(1,r/3),pulse=.5+.5*sin(t*.29);
        boolean warm=f.warning,close=f.v.phase()==ThreatVisualEntity.IMPACT,ended=f.fading || after>=0;
        boolean rising=f.tag.getBoolean("rising");
        double u=warm?0:.24+.76*sm(0,2.1,h),end=close?sm(-10,0,after):0;
        double power=warm?.52+.36*sm(0,f.wind,t):1,shine=close?.815+.185*cos((after+10)*PI/2):0;
        int white=mix(c,0xfffbff,shine),tint=close?white:ice;
        Vec3 o=lift(a,.042);
        if(!ended){
            rim(o,r,.146,close?mix(c,hot,.39+.53*end):c,power);
            glow(o,r*1.18,r*1.18,edge,(warm?.058:.136)+.09*shine,true);
            for(int j=0;j<6;j++){
                double phi=j*TAU/6+.13,height=u*(1.64+.18*pulse+.22*end),width=.117-.038*end;
                Vec3 base=at(o,phi,r-.74*scale,0),head=at(o,phi,r-(1.68-.8*u)*scale,height);
                arc(o,r-.37*scale,.11,tint,power*(.55+.22*pulse+.7*shine),phi-.295,.59,10);
                for(int sign:new int[]{-1,1}){
                    Vec3 root=at(o,phi+sign*.24,r-.46*scale,0),heel=at(o,phi+sign*width,r-.57*scale,.11*u);
                    Vec3 elbow=at(o,phi+sign*width*.65,r-.61*scale,height*.52);
                    bar(root,heel,.064*scale,tint,.67*power);bar(heel,elbow,.093*scale,tint,.9*power);
                    bar(elbow,head,.1*scale,mix(ice,hot,.25+.7*end),1.05*power);
                    if(!cheap){bar(root,at(o,phi+sign*.16,r-.28*scale,.048),.043,tint,.6*power);glow(heel,.72,.72,white,.25*power,false);}
                    if(!warm)bar(at(o,phi+sign*.043,r-.66*scale,height*.26),lift(head,-.47*u),.06*scale,ice,.85);
                }
                if(!warm){
                    double q=frac(h/8+j*.18);Vec3 x=lift(base,.14+q*height);
                    bar(lift(x,-.23),x,.072,hot,.7*sin(PI*q));glow(head,.78,.78,c,.46,false);
                }
                facet(base,phi,.33*scale,.235*scale,hot,power);
                if(!cheap){
                    arc(o,r-.17*scale,.067,hot,.68*power,phi+.4+frac(t*.013)*TAU,.108,10);
                    double q=frac(t*.057+j*.415),g=(warm?.092:.215)*sin(q*PI);
                    glow(at(o,phi,r-.92*scale,.25+(warm?.24:.82)*q),1.6*scale,.37+q*.4,white,g,false);
                    if(!warm)for(int sign:new int[]{-1,1}){
                        Vec3 x=at(o,phi+sign*.082,r-1.1*scale,.11);
                        fog(x,lift(x,.46+q).add(rad(phi,-.32*scale)),.68,white,g*1.4);
                    }
                }
            }
            if((f.v.flags()&ThreatVisualEntity.LOCKED)!=0){
                Vec3 foot=o.add(new Vec3(f.v.offset()));
                for(int i=0;i<4;i++){
                    double phi=i*PI/2+t*.011;arc(foot,.86,.077,hot,power*.96,phi+.19,1.17,10);
                    facet(at(foot,phi,.765,.036),phi,.161,.104,white,power);
                }
                glow(foot,1.43,1.43,c,.29,true);
            }
        }
        double tm=min(f.wind+f.duration,t);
        for(int i=0;i<(cheap?9:24);i++){
            int k=666+i*313;double period=22+rand(k+1)*14,q=frac(max(0,tm-f.wind)/period+rand(k+8));
            double height=warm?.10+.27*(.5+.5*sin(t*.19+i)):.32+(rising?5.08*q*sm(-2,10,tm-f.wind):0);
            double y=height-pow(max(0,after),2)*.045;if(y<.02)continue;
            Vec3 x=at(o,i*2.39996323+.019*sin(tm*.13+i),(.196+.72*sqrt(rand(k)))*r,y);
            double glow=cut(0,6,after)*(warm?.69*(.47+.23*sin(t*.16+i)):1.16*(.67+.39*shine)*(.15+.85*pow(sin(q*PI),.72)));
            int col=i%3==0?ice:white;double w=(.125+.14*rand(k+2))*(warm?.67:1);
            if(i%3==0 && !cheap){
                Vec3 axis=rad(i+tm*.093,w*1.21),across=Y.add(rad(i+tm*.061+PI/2,cos(tm*.14+i)*1.6)).normalize().scale(w*1.28);
                quad(x.subtract(axis),x.add(across),x.add(axis),x.subtract(across),col,glow*.93,16);
                line(x.add(across),x.add(axis),.041,hot,glow);glow(x,.43,.43,col,.42*glow,false);
            }else star(x,w,col,glow);
            if(!warm && !ended && rising){
                Vec3 tail=lift(x,-min(height-.1,(.58+rand(k+35)*1.12)*(close?.49:1)));
                bar(tail,x,.045,col,glow*.82);fog(tail,x,.48,c,.33*glow);
            }
        }
    }
    // A08：四帘沿各自的真实目标向下，冠环时钟与检测时钟互相独立。
    private Vec3 path(Vec3 lip,double u,double width,int i,double v,double x){
        return at(lip,u+.08*v+.025*sin(v*4+h*.18+i)+x*width*(1-.89*v),1.59-.21*v,-v*(3.9+.12*sin(i*6+h*.13)));
    }
    private void crown(){
        Vec3 top=p.b,lip=lift(top,-.48);
        boolean gone=f.fading || h>=f.duration;
        double flash=gone || f.warning?0:clamp(f.v.intensity()-f.partial*.2);
        double alpha=(.63+.37*sm(0,6,t))*cut(0,6,h-f.duration),radius=2.04-.09*flash;
        double rot=.69+.215*sin(min(t,f.wind+f.duration)*.052+p.index*.65);
        int sheen=mix(c,hot,.23+.59*flash);
        rim(top,radius,.08,sheen,alpha*(1.02+.31*flash));
        if(!f.warning && !gone)arc(lip,1.59,.054,hot,.7+.35*flash,0,TAU,10);
        for(int i=0;i<8;i++){
            double u=rot+i*PI/4;
            facet(at(top,u,radius-.145,0),u,.165,.104,hot,alpha);
            arc(top,radius-.151,.052,ice,alpha*.86,u+.056,.67,10);
            if(f.warning)arc(lip,1.83*clamp(-h/max(1,f.wind)),.068,hot,alpha,u+.07,.628,10);
            if(i%2==1)continue;
            Vec3 tip=at(lip,u,1.59,.04);
            for(int z:new int[]{-1,1})bar(at(top,u+z*.146,radius,0),tip,.059,sheen,alpha*(.77+flash*.57));
            star(tip,.141,hot,alpha*.7);
        }
        if(gone || f.warning)return;
        for(int i=0;i<4;i++){
            double u=rot+i*PI/2,w=(.335+.06*sin(h*.28+i))*(p.distance<1?.81:1);
            double strength=(.83+.36*flash)*(p.distance<1?.61:1),q=max(.035,sm(-1.55,3.55,h));
            Vec3 high=at(lip,u,1.59,0),end=path(lip,u,w,i,q,0);
            if(!cheap){
                timed(path(lip,u,w,i,0,-1),path(lip,u,w,i,0,1),path(lip,u,w,i,q,1),path(lip,u,w,i,q,-1),mix(c,ice,.20+i*.025),.72*strength,13,t);
                fog(high,end,.68,edge,.34*strength);glow(high,.83,.83,c,.28*strength,false);
            }else bar(high,end,.085,ice,strength*.83);
            for(int n=0;n<(cheap?1:4);n++){
                double side=switch(n){case 1->-.78;case 2->.78;case 3->-.43;default->0;};
                double v=frac(h*.10+i*.263+.25*n),from=max(0,v-.27),to=min(q,v);if(from>=to)continue;
                double power=(.52+.52*sin(PI*v))*strength*cut(.79,1,v)*sm(0,.22,v);
                Vec3 x=path(lip,u,w,i,to,side);
                bar(path(lip,u,w,i,from,side),x,n==0?.053:.032,n%2==0?hot:ice,power);
                if(n==0)star(x,.13,hot,power);
            }
            if(!cheap && q>.65)for(int j=0;j<5;j++){
                double v=frac(h*.078+rand(235+i*873+j*31));
                Vec3 x=at(a,u+(rand(176+i*210+j)-.5)*.46,1.41+.42*v,1.35-v*1.82);
                line(x,lift(x,-.22),.047,ice,.72*sin(v*PI));
            }
        }
    }
    // 声场原稿的圆取外径与向内宽度，区别于引力稿的中心线半宽。
    private void circle(Vec3 o,double radius,double w,int col,double power,double y,double start,double span){
        w=min(radius,w);arc(lift(o,y),radius-w*.5,w*.5,col,power,start,span,15);
    }
    private void dust(double delay,double life,double radius,int count,double low){
        double age=h-delay;if(cheap || age<0 || age>=life)return;
        for(int i=0;i<count;i++){
            int k=32+i*143;double u=clamp((age-.55*rand(k))/(life*(.79+.21*rand(k+4))));
            double theta=i*2.399963,dist=radius*(.28+(.50+.19*rand(k+7))*(1-pow(1-u,2.35)));
            double y=.09+sin(PI*u)*low*(.21+.78*rand(k+11)),power=cut(.24,1,u)*sm(-.12,.22,age);
            Vec3 x=at(a,theta,dist,y),to=at(a,theta,min(radius,dist+.1+.31*rand(k+5)),y*.66);
            line(x,to,.03+.036*rand(k+14),hot,.43*power);glow(x,.20,.12,c,.19*power,false);
        }
    }
    private void roar(){
        if(f.warning){
            circle(a,r,.15,c,.87,.064,0,TAU);
            double rad=.88125*r*clamp(-h/max(1,f.wind));
            for(int i=0;i<4;i++){
                double u=i*PI/2;line(at(a,u,r-.46,.075),at(a,u,r-.02,.075),.035,hot,.87);
                if(rad>.06)circle(a,rad,.22,hot,.91,.072,u+.17,1.10);
            }
            return;
        }
        double v=sm(0,4.4,h),fade=cut(1.42,8,h),radius=r*(.1375+.8625*v);
        circle(a,radius,.72-.18*v,c,fade*.81,.08,0,TAU);
        circle(a,radius,.20,hot,fade*1.06,.115+.18*sin(PI*v),0,TAU);
        if(!cheap)for(int i=0;i<8;i++)circle(a,max(min(.35,r),radius-.22),.32,edge,fade*.72,.17+.48*v,i*PI/4+.19,.51);
        dust(0,8,r,40,.49);
    }
    private Vec3 flankPoint(double u,double radius,double tilt){
        double height=f.owner==null?.96:f.owner.getBbHeight()*.51;
        return at(a,u,radius,height+sin(u)*radius*tilt);
    }
    private void flank(double tilt,double radius,double width,int color,double power){
        int n=cheap?28:50;radius=max(radius,r);
        Vec3 x=flankPoint(0,radius,tilt),y=flankPoint(0,radius-width,tilt);
        for(int i=1;i<=n;i++){
            Vec3 m=flankPoint(TAU*i/n,radius,tilt),k=flankPoint(TAU*i/n,radius-width,tilt);
            quad(y,x,m,k,color,power,15);x=m;y=k;
        }
    }
    private void resonance(){
        switch(p.kind){
            case HIT -> glow(lift(a,.98),1.6,1.4,c,.43*cut(.3,8,h),false);
            case GUARD -> {
                boolean roar=f.v.visualId().equals("dominion_roar");double power=sm(0,roar?7:6,h);
                flank(roar?.27:.18,roar?1.37:1.15,roar?.135:.114,c,(roar?.81:.56)*power);
                if(!cheap)flank(roar?-.23:-.14,roar?1.42:1.24,.053,hot,.29*power);
            }
            case STACKS -> {
                int n=min(64,f.tag.getInt("need"));long[] ticks=f.tag.getLongArray("hits");
                int first=0;while(first<ticks.length && f.now-ticks[first]>=f.wind)first++;
                if(first==ticks.length)return;
                for(int i=0;i<n;i++){
                    double span=min(.54,TAU*.77/n),u=i*TAU/n-.5*span;boolean lit=i+first<ticks.length;
                    double power=lit?.63+.29*cut(0,6,f.now-ticks[i+first]):.27;
                    circle(a,1.11,.13,lit?hot:edge,power,.09,u,span);
                    if(lit)line(at(a,u+span*.5,.92,.1),at(a,u+span*.5,1.10,.1),.035,c,.83);
                }
            }
            case BURST -> {
                double q=sm(0,5,h),fade=cut(1,14,h),radius=.70+(r-.70)*q;
                for(int i=0;i<8;i++){
                    double u=i*PI/4+.13;
                    circle(a,radius,.23,hot,fade*1.05,.12+.17*q,u,.64);
                    if(!cheap)circle(a,max(.44,radius-.38),.30,c,fade*.63,.115,u+.05,.53);
                }
                dust(0,9,r,28,.33);
            }
            case SLOW -> {for(int i=0;i<8;i++)circle(a,r,.09,c,.31*sm(0,6,h),.065,i*PI/4+.12,.43);}
            default -> { }
        }
    }
    private void echo(){
        if(p.kind==POINT){
            double remaining=clamp(-h/max(1,f.v.angle()));
            circle(a,r,.105,hot,.89,.07,0,TAU);
            for(int i=0;i<6;i++)line(at(a,i*PI/3,r*.844,.077),at(a,i*PI/3,r*.98,.077),.035,c,.79);
            circle(a,.9*r*remaining,.14,hot,.84,.08,0,TAU);
            if(!cheap)for(int i=0;i<12;i++){
                double u=i*PI/6+(1-remaining)*.68,rad=(.072+.824*remaining)*r;
                line(at(a,u,rad,.12+.11*sin(i*1.4+(1-remaining)*4)),at(a,u,max(.024*r,rad-.25),.12),.036,c,.56);
            }
            return;
        }
        double v=sm(0,3.5,h),fade=cut(.5,8,h),radius=r*(.148+.852*v);
        circle(a,r,.12,c,.62*cut(.95,5.1,h),.068,0,TAU);
        circle(a,radius,.28-.15*v,hot,1.11*fade,.1+.29*sin(PI*v),0,TAU);
        for(int i=0;i<5;i++)circle(a,radius*.71,.20,c,.51*fade,.15+.74*v,i*TAU/5,.64);
        glow(lift(a,.45+.37*v),min(1.25,r*.5),.83,edge,.39*fade,false);dust(0,7,r,20,.52);
    }
    // A10 精修稿：局部前方跟随身体偏航，胸前声柱仅在允许登记时常亮。
    private static final int BLUE=0x1496b7,MINT=0x48f3dc,WHITE=0xc7fff1;
    private Vec3 body(double x,double y,double z,double yaw,double sx,double sy){
        return a.add(new Vec3(x*sx,y*sy,z*sx).yRot((float)-yaw));
    }
    private void silk(Vec3 x,Vec3 y,double w,int color,double power){
        line(x,y,w,color,power);if(!cheap)line(x,y,w*3.2,BLUE,power*.21);
    }
    private void caster(){
        double stop=h-f.duration,fall=sm(0,5,stop),u=sm(0,max(1,f.wind),t),coil=sm(.56,1,u);
        boolean live=stop<0,open=live && f.tag.getBoolean("accepting");
        double born=sm(0,2.8,h),peak=sm(-.18,.46,h)*cut(.55,5.1,h);
        double yaw=f.owner instanceof LivingEntity e?toRadians(net.minecraft.util.Mth.rotLerp(f.partial,e.yBodyRotO,e.yBodyRot)):0;
        double sx=f.owner==null?1:max(1,min(3,f.owner.getBbWidth()/.84));
        double sy=f.owner==null?1:max(.46,min(3,f.owner.getBbHeight()/1.96));
        if(live){
            double radius=(h<0?1.52-.67*u:.85-.11*born)*sx;
            for(int j=0;j<4;j++){
                double angle=j*PI/2+.23+.51*u;
                circle(a,radius,.073,MINT,open?.52:.29+.39*u,.062,angle,.48+.64*u);
                if(!cheap)circle(a,radius+.045,.16,BLUE,.21,.058,angle,.48+.64*u);
            }
            glow(lift(a,.031),1.82*sx,1.82*sx,BLUE,.13+.12*u+.36*peak,true);
            double y0=.21+.43*u+.53*born,span=.31+.22*coil+.16*born,x0=1.35-.59*u+.09*born+.14*peak;
            for(int sign:new int[]{-1,1}){
                for(int j=0;j<(cheap?2:3);j++){
                    double bright=(.18+.45*u+.4*born+.42*peak)*(j==0?1:j==1?.66:.37);
                    Vec3 last=null;
                    for(int i=0;i<=13;i++){
                        double v=i/6.5-1;
                        Vec3 q=body(sign*(x0+j*.175+.203*(1-v*v)+.02*sin(3.9*v-.18*t+j)),
                                y0+span*(1-j*.216)*v,.06+.15*(1-v*v)+v*.155,yaw,sx,sy);
                        double shine=.52+.47*exp(-pow((v+1-2*frac(t*.047+j*.15))*3.9,2));
                        if(last!=null)silk(last,q,(.058-.009*j)*(.82-.33*v*v),j==0?mix(MINT,WHITE,shine):MINT,bright*shine);
                        last=q;
                    }
                    if(j==0)glow(last,.127,.127,hot,bright,false);
                }
                glow(body(sign*(x0+.23),y0,.04,yaw,sx,sy),.62,.92,BLUE,.1+.17*coil+.39*peak,false);
            }
        }
        if(open){
            double power=.72+.07*sin(t*.235)+peak*.77;
            glow(body(0,1.16,.49,yaw,sx,sy),.33,.33,BLUE,.32+.3*peak,false);
            for(int j=-3;j<=3;j++){
                double ht=(.245-.048*abs(j))*(.85+.17*cos(t*.36-j*1.4)+.31*peak);
                silk(body(j*.066,1.16-ht,.49,yaw,sx,sy),body(j*.066,1.16+ht,.49,yaw,sx,sy),.036,j==0?WHITE:MINT,power);
            }
        }
        if(cheap)return;
        for(int i=0;i<34;i++){
            double theta=i*2.39996,k=rand(214+i),j=frac(t*.048+rand(i+49)),rad,alpha,y,dy;
            if(!live){rad=.77+.45*k+.25*fall;y=.5+1.15*rand(i+103)-.57*fall;dy=-.12;alpha=.64*(1-fall);}
            else if(h<0){rad=1.67-.76*j-.28*u;alpha=sin(j*PI)*(.14+.72*coil);y=.02+(.18+.89*coil)*j*j;dy=.024+.114*coil;}
            else{double g=sm(0,5.5,h);rad=.78+.59*k*g;y=.16+g*(.72+1.44*k);dy=.13+.38*k;alpha=peak*.68;}
            if(alpha<.01)continue;
            Vec3 x=at(a,theta,rad*sx,y*sy);line(x,lift(x,dy),.032,MINT,alpha);glow(x,.063,.063,WHITE,alpha,false);
        }
    }
}
