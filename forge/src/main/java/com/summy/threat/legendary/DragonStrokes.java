package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.DoubleFunction;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** dragon-lab 的空间提示和 ember-lab 的躯干触发。时间始终来自服务端当次快照。 */
final class DragonStrokes extends MotionBrush {
    private static final int MOON=0xdfccff,SKY=0x92dbff,PURPLE=0x8f5cff,IRIS=0xb76cff,
            LILAC=0xdd98ff,WHITE=0xfff0ff,ROSE=0xf69dff,LAVENDER=0xa588ff;
    private final double age,focus,snap,flare,finish;
    DragonStrokes(MotionRenderer.Part p,VertexConsumer buf,Matrix4f matrix){
        super(p,buf,matrix);
        age=hit?h:min(-.001,t-f.wind);
        focus=sm(-11,-.7,age)*cut(-.7,2.6,age);
        snap=sm(-.8,1.7,age)*cut(1.7,8,age);
        flare=hit?cut(.28,3.22,age):0;
        finish=cut(.24,5.75,age);
    }
    void draw(){
        switch(part.kind){
            case GALE -> gale();
            case HALO -> halo();
            case SKY -> sky();
            case HEAD -> crown();
            case WARN -> warn();
            case PRESS -> press();
            case FEAR -> fear();
            case HEART -> heart();
            default -> throw new IllegalArgumentException(part.kind.name());
        }
    }
    // 纱雾、柔光与尖芯共用采样，远处保留骨线。避免把离散微粒误画成连续亮墙。
    private void trail(DoubleFunction<Vec3> fn,int steps,double width,int tint,int core,double gain,double soft){
        if(gain<.004)return;
        int n=low?max(3,steps/3):lite?max(4,steps/2):steps;
        Vec3 a=fn.apply(0);double v=0;
        for(int i=1;i<=n;i++){
            double k=(double)i/n,g=pow(max(0,sin(k*PI)),.72),x=(.09+.91*v)*width,y=(.09+.91*g)*width;
            Vec3 b=fn.apply(k);
            silk(a,b,x,y,tint,core,gain*v,gain*g);
            if(!lite && soft>0){
                Vec3 side=b.subtract(a).cross(f.eye.subtract(a)).normalize();
                ribbon(a,side.scale(x*soft),b,side.scale(y*soft),tint,.245*gain*v,.245*gain*g);
            }
            a=b;v=g;
        }
    }
    private void mote(Vec3 p,Vec3 d,double w,double a,int color){
        if(a<.01)return;
        silk(p,p.add(d),w,.003,color,WHITE,a,.05*a);
        if(!lite)glow(p,w*4.6,w*4.6,color,.4*a,false);
    }
    // B15：地面扇区只认起手投影与锁向，所有径向参数按本次 reach 等比缩放。
    private Vec3 fan(double v,double d,double y){
        return pt(r*d/12,atan2(f.v.offset().z(),f.v.offset().x())+(v-.5)*TAU/3,y);
    }
    private void gale(){
        double fade=cut(.6,5,age),peak=hit?cut(.42,2.44,age):0,flow=sm(-7,0,age)*cut(.06,2.4,age);
        double start=atan2(f.v.offset().z(),f.v.offset().x())-PI/3;
        if(fade>0){
            int sections=lite?24:64;
            for(int j=0;j<sections;j++){
                double a=(double)j/sections,b=(double)(j+1)/sections;
                Vec3 x=fan(a,12,.056),y=fan(b,12,.056),root=o.add(0,.056,0);
                if(fallback==null){
                    quad(root,x,y,root,PURPLE,(.086+.17*peak)*fade,5);
                    curtain(x,y,root,root,PURPLE,(.054+.11*peak)*fade,(.054+.11*peak)*fade);
                    if(!lite)curtain(x,y,fan(b,10.96,.056),fan(a,10.96,.056),IRIS,(.22+.09*u)*fade,(.22+.09*u)*fade);
                }
            }
            arc(r,start,start+TAU/3,.071,.116,MOON,fade*(.87+.3*peak));
            for(int j=0;j<2;j++){
                double a=j==0?.014:.986;
                silk(o.add(0,.056,0),fan(j,12,.056),.085,.122,IRIS,MOON,fade,fade);
                if(!lite)trail(v->fan(a,2+v*9.45,.084),8,.04,PURPLE,ROSE,.78*fade,0);
            }
            for(int j=0;j<=16;j++){
                double a=j/16.;boolean wide=j%4==0;
                if(!lite || wide)silk(fan(a,wide?11.32:11.68,.083),fan(a,11.98,.08),.05,.05,MOON,MOON,.85*fade,.85*fade);
                if(wide && j>0 && j<16)for(int d=-1;d<=1;d+=2){double delta=d*.023;trail(v->fan(a+delta*v,11.34-.42*v,.072),4,.059,IRIS,MOON,.97*fade,0);}
            }
            for(int j=0;j<5;j++){
                double a=(j+.5)/5;
                trail(v->fan(a+.03*sin(v*4),.5+11.29*v,.07),12,.057,IRIS,MOON,(.16+.23*u+peak*.6)*fade,0);
            }
        }
        if(!hit){
            int count=lite?7:25;
            for(int i=0;i<count;i++){
                int n=i*79+1,j=i;double a=(i+.5)/count,q=(emberRand(n)+t*.038)%1;
                double d=1.46+9.46*(1-q)*(1-.951*flow),w=min(11.84-d,1.66+2*emberRand(n+8));
                trail(v->fan(max(.01,min(.99,a+.045*sin(v*3.4+j)*(.36+.64*flow))),d+w*v,
                        .1+.46*(1-v)*flow+.14*sin(v*PI)+.25*emberRand(n+19)),10,.043+flow*.04,IRIS,i%2==1?MOON:SKY,(.26+.63*flow)*sin(q*PI),4);
            }
            for(int j=0;j<3;j++){
                double d=(1-flow)*(.8+1.15*j)+.5+.17*j,y=.13+.14*j;
                trail(v->fan(v,d,y+.66*flow*sin(v*PI)),18,.089,IRIS,MOON,.43+.47*flow,3.7);
            }
            glow(o.add(0,.42,0),1.96,.97,IRIS,.16+.71*flow,false);return;
        }
        // 掠地视角只降余风，边界与全扇首判不减亮。
        double life=cut(1.3,8,h)*(.34+.66*sm(2.65,6.2,f.eye.y-o.y)),q=h/8;
        int count=lite?7:23;
        for(int i=0;i<count;i++){
            int n=i*417+9,j=i;double a=(i+.48)/count,shift=emberRand(n)*.32;
            double front=clamp(.59+shift+.85*q),back=min(.995,.025+shift*.42+q*.89),height=.33+1.28*emberRand(n+2);
            DoubleFunction<Vec3> path=x->{double v=back+(front-back)*x;
                return fan(max(.006,min(.994,a+(.013+emberRand(n+9)*.049)*sin(5*v+.65*j-3*q))),v*11.93,
                        .12+height*(.36+.68*x)*(.33+.78*sin(PI*v))+.52*q);};
            trail(path,16,.061+.106*emberRand(n+13),IRIS,i%3==0?SKY:MOON,life*(.73+.19*peak),4.4);
            if(!lite && f.eye.y-o.y>2.65)trail(v->path.apply(v).add(0,.11,0),15,.04,IRIS,ROSE,.65*life,0);
        }
        for(int i=0;i<(lite?14:94);i++){
            int n=43*i+79;double a=emberRand(n),d=min(11.93,emberRand(n+13)*8.72+.41+q*(3.7+emberRand(n+14))),g=life*cut(11.45,12,d);
            Vec3 p=fan(a,d,.14+.46*q);
            if(!lite)glow(p,1.16,.43+q*.57,IRIS,.26*g,false);
            mote(p,fan(a,d-.47,.1+.42*q).subtract(p),.028+.021*emberRand(n+6),g,MOON);
        }
    }
    // B10：地圈始终保留最大水平范围，内收仅发生在两层高空断环。
    private void halo(){
        double a=finish*(.56+.44*sm(0,3,t))*(.52+.24*u+.24*focus);
        arc(r,0,TAU,.066,.17,MOON,a);
        if(!lite)arc(r*.992,0,TAU,.046,.54,PURPLE,.27*a);
        for(int i=0;i<32;i++){
            double angle=i*TAU/32,d=i%4==0?22.7:23.48;
            trail(v->pt((d+(23.98-d)*abs(2*v-1))*r/24,angle+.022*(2*v-1),.078),4,.083,LAVENDER,MOON,a*.84,0);
            if(i%2==0 && !lite)arc(r*.975,angle+.045,angle+.345,.07,.064,LAVENDER,a*.58);
        }
    }
    private void sky(){
        double drop=sm(-.1,4.8,age),birth=cut(0,5,t);
        for(int j=0;j<2;j++){
            double radius=((j==1?19.2:22.56)-5.76*u-1.02*drop)*r/24,base=j*1.1;
            double amp=finish*(.56+.44*sm(0,3,t))*(.46+.28*birth+.22*focus+.31*flare)*(j==1?.62:1);
            for(int i=0;i<10;i++){
                double a=i*TAU/10+(j==1?-1:1)*(.016*t+.25*u)+j*.24;int index=i;
                DoubleFunction<Vec3> path=v->pt(radius+(.31*sin(v*PI)-.56*v)*r/24,a+v*.59,base+.56*v+.38*sin(6*v+index*1.4));
                trail(path,18,.168,LAVENDER,j==1?IRIS:MOON,amp,4.4);
                if(!lite){
                    trail(v->path.apply(v).add(0,.255,0),17,.051,PURPLE,SKY,amp*.95,0);
                    trail(v->path.apply(.07+.46*v).add(0,-.286,0),12,.085,IRIS,ROSE,amp*.64,0);
                    if(j==0)for(int m=0;m<7;m++){
                        int n=(i*7+m)*87;double q=(emberRand(n)+.055*t)%1;
                        mote(path.apply(emberRand(n+2)).add(0,-q*(.3+focus*.57+drop*.76)*1.64,0),new Vec3(0,.17+drop*.93,0),.024+.045*emberRand(n+1),amp*sin(q*PI),MOON);
                    }
                }
            }
        }
    }
    private Vec3 forward(){
        Vec3 axis=DragonFrame.head(f).subtract(DragonFrame.body(f)).multiply(1,0,1);
        return axis.lengthSqr()<.16?Vec3.ZERO:axis.normalize();
    }
    private Vec3 local(Vec3 axis,Vec3 side,double x,double y,double z){return o.add(axis.scale(x)).add(side.scale(z)).add(0,y,0);}
    private void crown(){
        double pulse=.62*cut(.28,5,t)+.41+.65*focus+.52*flare;
        Vec3 axis=forward(),side=new Vec3(axis.z,0,-axis.x);
        if(axis==Vec3.ZERO){star(o,2.8,MOON,finish*pulse);return;}
        for(int d=-1;d<=1;d+=2){
            double sign=d;
            Vec3 eye=local(axis,side,.81,.18,.86*d);
            glow(eye,.78,.78,PURPLE,pulse*.63*finish,false);star(eye,.52+1.07*focus,MOON,pulse*.72*finish);
            for(int i=0;i<(lite?1:4);i++){
                double a=i*1.53+t*.165,extent=(1.2+.47*i)*(1-.55*focus);
                trail(v->local(axis,side,.81-v*(2.6-.72*focus)+.3*sin(a+6*v)*v,
                        .18+1.42*v+v*.65*cos(a+5*v)-snap*v*2,sign*(.86+extent*v+.37*sin(5*v+a)*v)),
                        17,.065+.012*i,IRIS,i%2==1?ROSE:MOON,finish*pulse*.64,4.4);
            }
            if(!lite){
                glow(local(axis,side,-.82,1.03,.86*d),1.44,.95,PURPLE,finish*pulse*.32,false);
                for(int m=0;m<22;m++){
                    int n=m*379+4;double v=(emberRand(n)+t*.096)%1,a=4*v+emberRand(n+3)*TAU;
                    DoubleFunction<Vec3> at=x->local(axis,side,.81-(1-x)*3.32,.17+(1-x)*1.26+.91*cos(a)*(1-x),sign*(.86+(1-x)*(1.01+.81*sin(a))));
                    Vec3 p=at.apply(v);mote(p,at.apply(v-.07).subtract(p),.023+.019*emberRand(n+6),finish*pulse*sin(v*PI)*.84,IRIS);
                }
            }
        }
        Vec3 maw=local(axis,side,1.4,-.24,0);star(maw,3.3,MOON,flare);glow(maw,2.26,2.26,IRIS,.82*flare,false);
    }
    private void warn(){
        double lift=sm(-8,-3.5,age),pull=lift*cut(-3.7,0,age),eye=DragonFrame.own(part.subject)?.19:1;
        for(int d=-1;d<=1;d+=2){
            double phi=d*PI/2+.31*u;
            trail(v->pt(.64+.23*abs(v-.5)-.11*lift,phi+(v-.5)*1.72,.053+.05*sin(v*PI)),12,.068,IRIS,MOON,.64+.28*lift,3.6);
            for(int m=0;m<(lite?1:3);m++){
                double theta=phi+m*1.4,q=clamp((age+8-m*.38)/7),y=.04+2.85*sm(-.07,.86,q),rad=.59+.22*(m%2);
                DoubleFunction<Vec3> at=v->pt(rad*(1-.62*v*q),theta+.45*v,.04+v*y);
                trail(at,11,(.048+.022*m)*(1-q*.65),PURPLE,m==0?WHITE:LAVENDER,eye*pull*(m==0?1:.65),5);
                if(!lite)glow(at.apply(.78),.35,y*.62,IRIS,.22*pull*eye,false);
            }
        }
        if(!lite)for(int i=0;i<23;i++){
            double q=(emberRand(i*29)+t*.143)%1;
            mote(pt(.52+emberRand(i+74)*.31,i*2.4+.26*q,.1+q*(.62+2.33*lift)),new Vec3(.015,-.042-.19*lift,.006),.017+emberRand(i)*.016,.77*eye*sin(q*PI)*(.4+pull),LAVENDER);
        }
        glow(o.add(0,.06,0),1.48,1.48,IRIS,.23+.35*pull,true);
    }
    // 落印停在真正中招的位置，持续留痕才跟人；本人暗角由原有定向包单独控制。
    private void press(){
        double flash=cut(.56,5.85,t),floor=sm(.28,1.9,t)*cut(2.45,8,t),g=DragonFrame.own(part.subject)?.19:1;
        Vec3 back=o.add(0,1.14,0).add(f.forward.scale(.49));
        glow(back,1.92,2.27,PURPLE,.68*flash*g,false);star(back,1.86,WHITE,.8*flash*g);
        for(int i=0;i<(lite?5:13);i++){
            int n=i*77+part.subject.getId()*593;double d=emberRand(n)*TAU,speed=1.8+1.32*emberRand(n+2);
            double lo=1-clamp((t+.14)/speed),hi=cut(-.18,5.1,t),len=3.06+emberRand(n+6)*1.35;
            DoubleFunction<Vec3> path=v->{double x=lo+(hi-lo)*v;return pt(.25+.38*emberRand(n+3)+x*(.36+1.47*emberRand(n+4)),d+.36*x,.051+x*len);};
            trail(path,11,.047+.076*emberRand(n+45),IRIS,i%4==0?WHITE:i%2==1?ROSE:MOON,g*flash*(.58+.33*emberRand(n+21)),4.3);
            if(!lite)glow(path.apply(.37),.68,.91,PURPLE,.16*flash*g,false);
        }
        glow(o.add(0,.065,0),2.26,2.26,IRIS,.56*floor, true);
        for(int j=0;j<(lite?6:34);j++){
            int n=j*178+7;double d=j*2.4,q=sm(.37,6.92+emberRand(n)*1.56,t),dist=.47+q*(.89+emberRand(n+3)*1.29);
            Vec3 p=pt(dist,d,.11+.17*sin(q*3.1));
            if(!lite)glow(p,.59,.194,IRIS,.17*floor*g,false);
            if(j%2==0)trail(v->pt(dist+.36*v,d+v*.24,.133+.2*v),5,.04,IRIS,MOON,floor*.81,0);
            mote(p,dir(d).scale(-.17).add(0,.023,0),.032,cut(1,7,t)*floor*.54,MOON);
        }
        if(!lite)for(int i=0;i<50;i++){
            double v=(t-.42*emberRand(i*45))/(4.1+emberRand(i)*4.9);if(v<0 || v>=1)continue;
            int j=i;DoubleFunction<Vec3> at=x->pt(.26+(.31+emberRand(j*8)*1.18)*x,j*2.4+.23*x,.14+(.62+emberRand(j*44)*2.2)*sin(x*PI));
            Vec3 p=at.apply(v);mote(p,at.apply(v-.057).subtract(p),.011+.036*emberRand(i*42),g*cut(.65,1,v),i%2==1?MOON:ROSE);
        }
    }
    private void fear(){
        double end=f.tag.getLong("end")-f.tag.getLong("start"),wind=sm(1,5,t)*cut(end-10,end,t);
        double height=max(.5,min(4,part.subject.getBbHeight())),scale=max(.68,min(2.6,part.subject.getBbWidth()/.6));
        for(int d=-1;d<=1;d+=2){
            double phi=d*PI/2+.076*t,base=phi*.48+d*1.57;
            trail(v->pt((.4+.47*v)*scale,phi+2.71*v,height*(.755+.079*sin(v*6+t*.13)+.245*v)),16,.035,IRIS,LAVENDER,wind*.79,4.6);
            if((f.v.flags()&1)!=0)trail(v->pt((.48+.13*v)*scale,base+2.32*v,.067+.086*v),12,.038,PURPLE,IRIS,.83*wind,2.5);
        }
    }
    // B18：以躯干部件中心与胸侧表面为锚。俯冲时用对称环代替不稳定的左右轴。
    private void heart(){
        Vec3 axis=forward(),side=new Vec3(axis.z,0,-axis.x);
        DragonBodyShell shell=f.owner instanceof EnderDragon d?DragonBodyShell.of(d,0,f.partial):null;
        double radius=shell==null?min(2.4,max(.52,f.width*.52)):shell.radius();
        double strength=cut(.35,7.8,t),fade=cut(2.8,10,t),flash=cut(.22,2.65,t),open=sm(-.28,2.4,t);
        if(axis==Vec3.ZERO || shell==null || low){
            arc(radius,0,TAU,.08,.097,IRIS,.54+.42*strength);
            for(int j=0;j<4;j++)star(pt(radius,j*PI/2,.08),1.1+flash,IRIS,.48+.48*strength);
            if(fade>0)arc(radius+.6*open,0,TAU,open,.12,LILAC,fade);
            return;
        }
        for(int d=-1;d<=1;d+=2){
            double sign=d;Vec3 normal=side.scale(sign),c=local(axis,side,.36,.068,radius*sign);
            double a=.43+.40*strength;
            for(int layer=0;layer<3;layer++){
                double q=layer*.245,g=(.95-.19*layer)*a;
                for(int k=-1;k<=1;k+=2){
                    Vec3 p=c.add(0,-.56+q*.28,0),e=c.add(axis.scale(k*(.43+q))).add(0,.02+q*.19,0);
                    Vec3 b=c.add(axis.scale(k*(.21+q))).add(0,.41+.39*q,0);
                    silk(p,e,.015,.068,IRIS,LILAC,g*.48,g);silk(e,b,.058,.006,IRIS,WHITE,g,g*.4);
                }
            }
            glow(c,.89,.89,IRIS,.22+.24*strength,false);star(c,1.84+1.59*open,LILAC,flash*.53);
            shard(c.add(normal.scale(.062)),new Vec3(0,1,0),axis,.14,.365,.54+.44*strength,IRIS,WHITE,1.4);
            if(fade<=0)continue;
            for(int j=0;j<(lite?3:8);j++){
                int n=112+63*j;double run=(1.02+emberRand(n+27)*1.37)*(j%2==0?-1:1),az=emberRand(n)*.39+1.7;
                trail(v->{double q=v*(.36+.64*open);return c.add(axis.scale(run*q-.22+q*q*.41))
                        .add(0,-.19+.27*emberRand(n+7)+q*q*az+.25*sm(1,8,t)+sin(q*5+.5*t+n)*q*.17,0)
                        .add(normal.scale(.055+q*.42+.52*sin(q*3+emberRand(n)*.3)));},16,.029+.026*emberRand(n+17),IRIS,j%3==0?WHITE:LILAC,fade*(.19+.41*emberRand(n+64)),0);
            }
            for(int j=0;j<(lite?7:23);j++){
                int n=301+j*19;double dx=emberRand(n)*2-1,q=clamp(t/(5.1+4.9*emberRand(n+78))),g=cut(.26,.99,q);
                Vec3 p=c.add(axis.scale(dx*1.22)).add(0,-.24*sin(n)+.55*emberRand(n+1)+.82*q*q,0).add(normal.scale(.042+.21*emberRand(n+22)));
                Vec3 top=p.add(axis.scale(-.28+1.08*dx*open)).add(0,(.92+2.17*emberRand(n+4))*(.63+.37*open),0).add(normal.scale(.49+.74*emberRand(n+24)));
                if(!lite)glow(p,.97,.97,IRIS,.068*g,false);
                tongue(p,top,.26+.33*emberRand(n+8),j%4==2?0x5400b0:IRIS,.51*g,n);
            }
        }
        if(fade<=0)return;
        for(int j=0;j<(lite?24:160);j++){
            int n=827+j*719;double d=j%2==1?1:-1,q=t/(5+5*emberRand(n+7));if(q>=1)continue;
            DoubleFunction<Vec3> at=x->local(axis,side,(emberRand(n)-.5)*(.8+4.93*x)+.75*x*x,-.24+emberRand(n+3)*.9+(1.07+2.26*emberRand(n+5))*x,d*(radius+(.49+1.54*emberRand(n+22))*sin(x*2.1)));
            Vec3 p=at.apply(q);double g=cut(.29,1,q),w=.009+.044*emberRand(n+1);
            if(j%6==0 && !lite)shard(p,new Vec3(emberRand(n)-.4,1,d*.3),right,.033,.082+.091*emberRand(n+9),g,IRIS,LILAC,n+q*6);
            else{
                Vec3 e=at.apply(q+.049);int hot=j%3==0?WHITE:LILAC;
                silk(p,e,w*.15,w,IRIS,hot,g*.1,g);
                if(!lite){glow(e,3.45*w,3.45*w,IRIS,.31*g,false);glow(e,1.35*w,1.35*w,hot,.84*g,false);}
            }
        }
    }

    // 与地裂共用预乘烟尘批次，只在近景铺低雾。装饰烟不改深度，也不影响其他笔触混合。
    void smoke(com.mojang.blaze3d.vertex.BufferBuilder buffer){
        if(part.kind==MotionRenderer.Kind.GALE && hit){
            double q=h/8,g=cut(1.3,8,h)*(.34+.66*sm(2.65,6.2,f.eye.y-o.y));
            for(int j=0;j<94;j++){
                int n=43*j+79;double d=min(11.93,emberRand(n+13)*8.72+.41+q*(3.7+emberRand(n+14)));
                mist(buffer,fan(emberRand(n),d,.14+.46*q),.86,.47,.4*g*cut(11.45,12,d),j);
            }
        }else if(part.kind==MotionRenderer.Kind.PRESS){
            double floor=sm(.28,1.9,t)*cut(2.45,8,t);
            for(int j=0;j<34;j++){
                int n=j*178+7;double q=sm(.37,6.92+emberRand(n)*1.56,t);
                mist(buffer,pt(.47+q*(.89+emberRand(n+3)*1.29),j*2.4,.11+.17*sin(q*3.1)),.71,.177+.33*emberRand(n+1),floor*.62,j);
            }
        }else if(part.kind==MotionRenderer.Kind.FEAR){
            double g=sm(1,5,t)*cut(-10,0,f.now-f.tag.getLong("end"));
            for(int j=0;j<14;j++){
                double v=(j%7)/7.,a=(j<7?-1:1)*PI/2+.076*t+2.71*v;
                mist(buffer,pt(.4+.47*v,a,part.subject.getBbHeight()*(.755+.079*sin(v*6+t*.13)+.245*v)),.34,.19,.51*g,j);
            }
        }else if(part.kind==MotionRenderer.Kind.HEART && t<10){
            for(int i=0;i<14;i++)mist(buffer,pt(2,i*TAU/14,.32),.89,1.1,.175*cut(2.8,10,t),i);
        }
    }
    private void mist(com.mojang.blaze3d.vertex.BufferBuilder b,Vec3 p,double w,double height,double a,int seed){
        if(a<.004)return;
        Vec3 x=right.scale(w),y=up.scale(height),center=p.subtract(f.eye);
        for(int j=0;j<6;j++){
            int v=j==1 || j==2 || j==4?1:-1,k=j==2 || j>=4?1:-1;
            Vec3 q=center.add(x.scale(v)).add(y.scale(k));
            b.vertex(q.x,q.y,q.z).uv((seed+1)*4+2+v,k).color(13,7,26,(int)(255*clamp(a))).endVertex();
        }
    }
}
