package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** motion-lab 与 ember-lab：保留原稿双面镜片、宽尾、窄芯及结构节奏。 */
final class MotionStrokes extends WorldStrokeBrush {
    static final int ICE=0x89cfff,VIOLET=0x917aff,PEARL=0xe2f9ff,GOLD=0xffba35,SUN=0xffec9b,
            RED=0xff4b31,BLUSH=0xffab74,PALE=0xfff7d6,AMB=0xff9c25;
    static final double TAU=2*PI;
    final MotionRenderer.Part part;
    final MotionRenderer f;
    final Vec3 o,right,up;
    final boolean lite,low,hit;
    final double h,t,r,u;
    MotionStrokes(MotionRenderer.Part p,VertexConsumer b,Matrix4f m){
        super(p.f.eye,p.f.anchor,p.f.up,p.f.forward,0,p.f.pixel,b,m);
        part=p; f=p.f; o=p.a; right=f.right; up=f.up;
        lite=p.quality>0; low=p.quality>1; t=f.t;h=f.h;r=f.r;hit=f.fired;
        u=clamp(t/max(1,f.wind));
    }
    void draw(){
        switch(part.kind){
            case MARK -> mark();
            case EXIT -> mirrors(true);
            case ARRIVE -> mirrors(false);
            case DASH -> dash();
            case BODY -> body();
            case REVENGE -> revenge();
            case ARMOR -> armor();
            case RING -> ring();
        }
    }
    static double rnd(double s){double n=sin(s*12.9898+78.233)*43758.5453;return n-floor(n);}
    static Vec3 dir(double a){return new Vec3(cos(a),0,sin(a));}
    Vec3 pt(double d,double a,double y){return o.add(cos(a)*d,y,sin(a)*d);}
    void silk(Vec3 a,Vec3 b,double w,double v,int c,int k,double x,double y){
        if(max(x,y)<.004)return;
        Vec3 side=b.subtract(a).cross(f.eye.subtract(a)).normalize();
        if(side==Vec3.ZERO)return;
        // 裂界近景保留原稿 0.003 格细尾，最小像素宽度仅用于远景和其他技能。
        double minWidth=part.kind==MotionRenderer.Kind.RING && !lite?0:min(.067,f.pixel*f.eye.distanceTo(a)*1.32);
        if(!lite)ribbon(a,side.scale(w*4.5),b,side.scale(v*4.5),c,x*.19,y*.19);
        ribbon(a,side.scale(max(w,minWidth)),b,side.scale(max(v,minWidth)),k,x,y);
    }
    void glow(Vec3 p,double w,double v,int c,double a,boolean flat){
        if(a<.003 || fallback!=null)return;
        Vec3 x=flat?new Vec3(w,0,0):right.scale(w),y=flat?new Vec3(0,0,v):up.scale(v);
        quad(p.subtract(x).subtract(y),p.subtract(x).add(y),p.add(x).add(y),p.add(x).subtract(y),c,a,11);
    }
    void star(Vec3 p,double w,int c,double a){
        glow(p,w,w,c,.28*a,false);glow(p,w,.05*w,c,.84*a,false);glow(p,.125*w,.4*w,PALE,.96*a,false);
    }
    void arc(double d,double a,double b,double y,double w,int c,double alpha){
        if(d<.015 || b<=a || alpha<.003)return;
        int n=max(3,min(240,(int)ceil((b-a)*(low?3:lite?5:9)*sqrt(d))));
        Vec3 last=dir(a);
        for(int j=1;j<=n;j++){
            Vec3 next=dir(a+(b-a)*j/n),base=o.add(0,y,0),p=base.add(last.scale(d)),q=base.add(next.scale(d));
            if(!lite)ribbon(p,last.scale(3.5*w),q,next.scale(3.5*w),c,.24*alpha,.24*alpha);
            double thick=max(w,min(.11,f.pixel*part.distance*1.7));
            ribbon(p,last.scale(thick),q,next.scale(thick),c,alpha,alpha);last=next;
        }
    }
    // motion / ember 的 wake：十六片连成一整段，弧高与底边强度使用同一个正弦包络。
    void wake(double d,double a,double y,double height,int color,double amp,double span){
        if(lite || height<.01 || amp<.005)return;
        Vec3 base=pt(d,a-span*.5,y),top=pt(.986*d,a-span*.5,y);
        double last=0;
        for(int j=1;j<=16;j++){
            double angle=a+span*(j/16.-.5),weight=sin(PI*j/16);
            Vec3 next=pt(d,angle,y),upper=pt(.986*d,angle,y+height*weight);
            curtain(base,next,upper,top,color,amp*last,amp*weight);
            base=next;top=upper;last=weight;
        }
    }
    void shard(Vec3 p,Vec3 axis,Vec3 side,double w,double v,double a,int c,int k,double turn){
        if(a<.005)return;
        Vec3 top=p.add(axis.normalize().scale(v)),bot=p.subtract(axis.normalize().scale(.86*v));
        Vec3 left=p.subtract(side.scale(w)),edge=p.add(side.scale(w));double g=.5+.5*sin(turn);
        quad(top,left,bot,bot,c,(.18+.33*g)*a,5);quad(top,edge,bot,bot,k,(.66-.49*g)*a,5);
        silk(top,left,.024,.012,c,k,a,.68*a);silk(left,bot,.012,.002,k,k,a,.26*a);
        if(!lite){silk(top,edge,.019,.009,c,k,.6*a,.34*a);glow(p,w*2.8,v*1.4,c,a*.24,false);}
    }
    void burst(Vec3 pivot,double span,double age,double life,int c,int k,int count,int seed){
        if(age<0 || age>=life || fallback!=null)return;
        for(int j=0;j<(low?count/6:lite?count/3:count);j++){
            int id=seed+j*711;double x=clamp(age/(life*(.52+.48*rnd(id+84)))),y=max(0,x-.097),a=cut(.21,.98,x);
            if(a<.003)continue;
            Vec3 d=dir(rnd(id)*TAU).scale(span*(.12+.85*rnd(id+2)));
            if(part.kind==MotionRenderer.Kind.DASH && f.tag.getBoolean("wall")){
                Vec3 axis=part.b.subtract(o).normalize();d=d.subtract(axis.scale(max(0,d.dot(axis)-.31)));
            }
            double jump=.18+rnd(id+3)*1.02;
            Vec3 p=pivot.add(d.scale(y*(2-y))).add(0,.09+sin(y*PI)*jump,0);
            Vec3 q=pivot.add(d.scale(x*(2-x))).add(0,.09+sin(x*PI)*jump,0);
            silk(p,q,.002,.023,c,k,.09*a,.87*a);glow(q,.096,.096,k,.86*a,false);
        }
    }
    // B08 只有受点名者的第一人称使用两侧折光；旁观者看目标周围四片。
    void mark(){
        double a=sm(-.65,3,t);
        boolean self=f.eye.distanceToSqr(o.add(0,1.6,0))<.72 && f.v.level().getEntity(f.tag.getInt("victim"))==net.minecraft.client.Minecraft.getInstance().getCameraEntity();
        for(int i=0;i<4;i++){
            double phi=u*2.9+i*PI/2,d=1.17-.32*u,y=.69+.45*u+.14*sin(phi*2+t*.24);
            arc(1.16,phi-.58,phi+.16,.052,.062,ICE,.88*a);
            if(self)continue;
            Vec3 p=pt(d,phi,y);
            shard(p,dir(phi).scale(.18).add(0,1,0),dir(phi+PI/2),.157,.29+.09*u,a,VIOLET,PEARL,phi+t*.2);
            if(!lite)silk(pt(d,phi-.52,y-.11),p,.02,.065,VIOLET,ICE,0,.57*a);
        }
        glow(o.add(0,.04,0),1.62,1.62,VIOLET,.21*a,true);
        if(self)for(int k=-1;k<=1;k+=2){
            Vec3 p=f.eye.add(f.forward.scale(.86)).add(right.scale(k*(.69-.14*u))).add(up.scale(-.19+.08*sin(.28*t+k)));
            shard(p,up.add(right.scale(k*.22)),right,.041,.121,.73*a,ICE,PEARL,k+t*.2);
            silk(p,p.add(up.scale(.17)),.012,.001,ICE,PEARL,.57*a,.03);
        }
    }
    void mirrors(boolean exit){
        double age=max(0,t-f.wind);
        for(int j=0;j<(lite?7:17);j++){
            double phi=TAU*rnd(1211+j*58),start=.29+1.45*rnd(j*51+2),size=.13+.41*rnd(j*66+8),v=sm(-1.24,5.2+rnd(93+j)*2.15,age);
            if(exit){
                double a=phi+v*.8;
                Vec3 p=pt(.54+v*(1.17+rnd(773+j)*1.22),a,start*(1-.58*v)+.51*sin(v*PI));
                shard(p,dir(a).scale(v*1.7).add(0,1,0),dir(a+PI/2),size*.49,size*1.12,cut(.28,1,v),ICE,PEARL,age*.8+j);
            }else{
                double a=phi+.43*(1-v)+age*.043,d=.92+(1-v)*1.34+(r-.92)*sm(-.94,3.6,h)*(.45+.55*rnd(660+j));
                Vec3 p=pt(d,a,.25+start*.83+.43*(1-v)+.21*sin(a*3+t*.27)+.61*sm(0,4,h));
                shard(p,dir(a).scale(sm(-1,3,h)).add(.19*sin(a*3),1,.14),dir(a+PI/2),.43*size,1.14*size,(.65+.38*v)*cut(1,7,h),VIOLET,PEARL,t*.36+phi);
            }
        }
        if(exit){
            star(o.add(0,1.03,0),2.57,ICE,1.34*cut(.24,4.75,age));
            for(int k=-1;k<=1;k+=2){
                Vec3 b=o.add(right.scale(k*(.16+age*.14)));double a=cut(.36,5.5,age);
                silk(b.add(0,.09,0),b.add(0,2.55,0),.077,.014,VIOLET,PEARL,1.22*a,.33*a);
                glow(b.add(0,1.07,0),.59,1.72,ICE,.76*a,false);
            }
            burst(o,1.77,age,5.28,ICE,PEARL,25,71);return;
        }
        double a=cut(.09,8,h);
        star(o.add(0,.82,0),2.85,PEARL,.74*cut(0,3.1,age)+(hit?.93*cut(.14,3.55,h):0));
        arc(r,0,TAU,.049,.065,ICE,(hit?1.39:.57)*a);
        if(!hit)arc(.75+(r-.75)*clamp(age/max(1,f.duration)),0,TAU,.079,.095,PEARL,.96);
        glow(o.add(0,.056,0),r*.89,r*.89,VIOLET,a*(hit?.67:.34),true);
        for(int j=0;j<8;j++){
            double x=j*PI/4;
            shard(pt(r-.24,x,.07),dir(x),dir(x+PI/2),.104,.215,a,ICE,PEARL,j+t*.14);
            if(hit)wake(r-.03,x,.052,.9*cut(.1,4.6,h),ICE,.68*a,.53);
        }
        burst(o,r,h,8,ICE,PEARL,71,1237);
    }
    // B11 起止均来自最后一份有效采样；端点补查只针对原目标，不画范围圈。
    static final double[][] FIGURE={{-.25,.04},{-.09,.54},{-.19,.76},{-.34,1.34},{-.27,1.49},{-.05,1.51},{0,1.95},{.52,1.95},{.51,1.47},{.36,1.39},{.56,1.23},{.49,.98},{.21,.98},{.19,.73},{.41,.1},{.18,.12},{-.03,.47}};
    void dash(){
        Vec3 end=part.b,axis=end.subtract(o).normalize();double len=end.distanceTo(o);
        if(len<.001)axis=new Vec3(1,0,0);
        Vec3 side=new Vec3(-axis.z,0,axis.x),start=o.add(0,.067,0);
        if(!hit){
            boolean lock=t>=8;int n=lock?1:max(1,(int)ceil(len/.52));
            if(len>.02)for(int i=0;i<n;i++)silk(start.add(axis.scale(i*len/n)),start.add(axis.scale((i+(lock?1:.62))*len/n)),.042,.042,GOLD,lock?SUN:GOLD,lock?1:.76,lock?1:.76);
            for(int k=-1;k<=1;k+=2){
                for(int j=0;j<3;j++){
                    double d=len*(.17+.63*u)+j*.49-.55;
                    if(d>.42 && d<len)silk(start.add(axis.scale(d-.4)).add(side.scale(k*.23)),start.add(axis.scale(d)),.024,.057,GOLD,PALE,.28,1);
                }
                if(lock && !low)for(double i=.25;i<len-.05;i+=1.22){
                    Vec3 p=start.add(axis.scale(i)).add(side.scale(k*.42));silk(p,p.add(axis.scale(min(.33,len-i))),.03,.03,GOLD,GOLD,.55,.14);
                }
                Vec3 p=end.add(side.scale(k*(.085+.4*clamp((f.wind-t)/max(1,f.wind-8)))));
                silk(p.add(0,.055,0),p.add(0,.42+.68*u,0),.073,.012,GOLD,SUN,.93,.14);
            }
            glow(end.add(0,.08,0),.61,.61,GOLD,.37+.41*u,false);glow(o.add(0,.4,0),.68,.68,GOLD,sm(.6,1,u)*.56,false);return;
        }
        double fade=cut(.1,5.8,h);
        if(len>.05 && fade>0){
            for(int i=0;i<(lite?4:21);i++){
                double z=i==0?0:rnd(62+i)-.5,y=i==0?.65:.09+1.37*rnd(i*9),w=i==0?.125:.012+rnd(117+i)*.091;
                double back=len*((i==0?0:rnd(722+i)*.44)+.45*sm(0,4,h)),front=len*(i==0?1:1-.25*rnd(i*97));
                Vec3 p=o.add(side.scale(z)).add(0,y,0);
                if(front>back)silk(p.add(axis.scale(back)),p.add(axis.scale(front)).add(0,.11,0),w*.2,w,GOLD,i%3>0?GOLD:PALE,fade*(i==0?.39:.05),fade*(i==0?1.04:.51));
            }
            if(!lite)for(int i=1;i<=min(5,floor(len/1.14));i++){
                double d=len-i*1.14,a=.97*cut(0,5-i*.54,h)*(1-i*.092);
                if(a<.003)continue;
                Vec3 center=o.add(axis.scale(d)).add(0,1.06,0),prev=null;
                for(int j=0;j<=FIGURE.length;j++){
                    var xy=FIGURE[j%FIGURE.length];Vec3 p=o.add(axis.scale(max(0,d+xy[0]))).add(0,xy[1],0);
                    if(prev!=null){quad(prev,p,center,center,GOLD,a*.26,5);if(j>3 && j<14)silk(prev,p,.012,.014,GOLD,SUN,a*.72,a*.39);}
                    if(j%3==0)silk(p.subtract(axis.scale(min(.49,max(0,d+xy[0])))),p,.003,.062,GOLD,SUN,0,.68*a);prev=p;
                }
            }
        }
        Vec3 foot=new Vec3(end.x,f.tag.getDouble("foot"),end.z);
        boolean wall=f.tag.getBoolean("wall");star(foot.add(0,wall?.93:.28,0),1.46,GOLD,cut(.05,2.73,h));
        burst(foot,wall?1.76:2.48,h,7.8,GOLD,SUN,36,794);
    }
    // B09 体裂贴在面向相机的躯干切面，原点的六道地裂不取宿主朝向。
    void body(){
        Vec3 normal=f.eye.subtract(o).multiply(1,0,1).normalize(),side=new Vec3(normal.z,0,-normal.x);
        Vec3 base=o.add(0,f.height*.58,0).add(normal.scale(f.width*.72));
        double glow=(.36+.64*u)*cut(.04,3.8,h);
        glow(base,.75,.92,RED,.58*glow,false);
        for(int i=0;i<6;i++){
            Vec3 prev=base;
            for(int j=1;j<=6;j++){
                double a=i*TAU/6+.32*(rnd(i*311+j*458)-.5),w=j/6.,alpha=glow*cut(u+.02,u+.37,w);
                Vec3 p=base.add(side.scale(cos(a)*w*max(.72,f.width*.7))).add(0,sin(a)*w*f.height*.45,0);
                silk(prev,p,.036,.017,RED,BLUSH,alpha*1.43,alpha*1.12);prev=p;
            }
        }
    }
    void revenge(){
        double power=cut(1.05,9,h),start=sm(-.9,2.9,t),fall=sm(.72,8.36,h);
        arc(r,0,TAU,.048,.116,RED,(hit?1.85:.57+.45*u)*power);
        glow(o.add(0,.06,0),r*.56,r*.56,RED,(hit?.86:.12+.18*u)*power,true);
        for(int i=0;i<6;i++){
            double bias=i*TAU/6,base=bias+.28*fall,b=base+.08+.96*u,active=(.42+.52*u)*power*start;
            arc(r-.13,base+.025+fall*.62,b,.077,.084,BLUSH,active);
            if(!hit)star(pt(r-.13,b,.12),.42,BLUSH,.92*active);
            wake(r-.065,b-.24,.061,hit?1.34*cut(.41,6,h):.12+.44*sm(.58,1,u),RED,(hit?1.09:.33)*active,.54);
            Vec3 last=o.add(0,.08,0);
            for(int j=1;j<=10;j++){
                double k=rnd(633+i*831+j*973),dist=r*(hit?.8+.18*rnd(i+13):.057+.16*u)*j/10;
                Vec3 next=pt(dist,bias+.3*(k-.5)+.06*sin(i*8+j*2.1),.064);
                double a=(1.11-j*.074)*(hit?1.51:.4+.48*u)*cut(.12,8-j*.31,h)*start;
                silk(last,next,.083-.006*j,.061-.0056*j,RED,hit?BLUSH:RED,a,a*.85);
                if(!lite && j%3==0)silk(next,pt(dist*1.21,bias+(k-.4)*.71,.062),.033,.002,RED,BLUSH,a*.83,0);
                last=next;
            }
        }
        if(!lite)for(int j=0;j<51;j++){
            int id=431*j+501;double v=(t*.067+rnd(id))%1;
            Vec3 p=pt(r*(.16+.815*rnd(id+71)),rnd(id+1)*TAU,.1+(.36+.73*rnd(id+22))*v);
            silk(p,p.add(0,.06+.19*rnd(id+63),0),.033,.003,RED,BLUSH,power*u*sin(v*PI),.03);
        }
        if(hit){star(o.add(0,.36,0),4.2,BLUSH,cut(.44,3.4,h));burst(o,r,h,8.3,RED,BLUSH,90,970);}
    }
    // B12 甲片从实际命中蓄势。自然结束收向内侧，与满蓄崩解互斥。
    void armor(){
        int flags=f.v.flags();double age=hit?h:f.tag.contains("last")?f.now-f.tag.getLong("last"):100;
        double fade=hit?cut(.12,3.23,h):cut(0,6.8,t-f.duration),gather=hit?0:sm(0,6,t-f.duration);
        double crush=hit?sm(-.6,3.7,h):0,energy=cut(0,3.2,age),rise=hit?1:sm(-1.3,4,t);
        Vec3 face=f.eye.subtract(o).multiply(1,0,1).normalize();if(face.lengthSqr()<.5)face=new Vec3(0,0,1);
        Vec3 across=new Vec3(face.z,0,-face.x);
        for(int j=0;j<3;j++){
            int k=j-1;boolean charged=j<flags;double kick=j==flags-1?energy:0;
            double dx=k*(.76+.23*crush+.095*kick)*(1-gather),y=(j==1?.58:.71)*f.height+.045*sin(t*.14+k)-.29*(1-rise)-.33*gather;
            Vec3 at=o.add(across.scale(dx)).add(0,y,0).add(face.scale(f.width*.6+.32-.37*abs(k)+.28*crush));
            Vec3 side=across.add(0,k*.175,0).add(face.scale(-k*.44)).normalize().scale(1-.66*gather);
            Vec3 axis=across.scale(-k*.25).add(0,1,0).normalize();double a=fade*(.42+.58*rise);
            int metal=charged?0xd88429:0x50647c,edge=charged?SUN:0x96a7bf;
            for(int sign=-1;sign<=1;sign+=2){
                Vec3[] v={at.add(axis.scale(.23)),at.add(side.scale(sign*.242)).add(axis.scale(.377)),
                        at.add(side.scale(sign*.208)).subtract(axis.scale(.129)),at.subtract(axis.scale(.364))};
                quad(v[0],v[1],v[2],v[3],metal,a*(charged?.45:.33)*(sign==1?.7:1),5);
                for(int i=0;i<3;i++)silk(v[i],v[i+1],.034,.022,metal,edge,a*(charged?1.12:.68),a*(charged?.97:.5));
                silk(at.subtract(axis.scale(.097)),at.add(side.scale(sign*.158)).add(axis.scale(.062)),.036,.018,metal,edge,a,.55*a);
            }
            glow(at,.41,.72,GOLD,(charged?.31+.42*kick:.08)*a,false);if(kick>0)star(at,.89,GOLD,kick*a);
            if(!hit){double x=j*TAU/3+.48;arc(max(.91,r),x,x+1.24,.055,.064,charged?GOLD:0x889aae,.72*fade);}
        }
        if(!hit){if(t<f.duration)burst(o.add(0,.9,0),1.15,age,3.2,GOLD,SUN,16,711+flags);return;}
        double burn=cut(.09,7.5,h);arc(r,0,TAU,.066,.095,GOLD,1.24*burn);
        for(int j=0;j<12;j++){
            double a=j*TAU/12+.24,b=.18+.68*sm(-.4,3.67,h);
            silk(pt(r*(b-.15),a,.07),pt(r*b,a,.08),.005,.127,GOLD,PALE,0,burn);
            shard(pt(r-.17,a,.057),dir(a),dir(a+PI/2),.122,.18,burn,GOLD,SUN,j);
        }
        for(int i=0;i<(lite?8:30);i++){
            int id=i*413;double phi=rnd(id+56)*TAU,v=sm(-.43,4.3+rnd(id+3)*3.41,h),a=phi+v*4;
            Vec3 p=pt(.71+v*r*(.26+.47*rnd(id+68)),phi,.88*(1-v)+.11+.96*sin(PI*v)*rnd(id+43));
            shard(p,dir(a).add(0,.45-v,0),dir(a+PI/2),.11*(1-v),.21*(1-v),burn,GOLD,SUN,a);
        }
        glow(o.add(0,.06,0),r,r,GOLD,.5*burn,true);star(o.add(0,.68,0),2.86,SUN,cut(.23,3.24,h));burst(o,r,h,8.22,GOLD,SUN,63,1771);
    }
    // 与预览的 Math.imul 和无符号右移一致，保持每根锋线的起止半径、火舌与碎片寿命。
    private static double emberRand(int seed){
        int v=(seed+68123)*0x85ebca6b;
        v=(v^(v>>>16))*0x7feb352d;
        v=(v^(v>>>15))*0x846ca68b;
        return Integer.toUnsignedLong(v^(v>>>16))/4294967296.;
    }
    private static final int EMBER_SUN=0xffdb75,EMBER_PALE=0xfff4ba;
    private void fleck(Vec3 from,Vec3 to,double width,int hot,double alpha){
        if(alpha<.007)return;
        silk(from,to,width*.15,width,AMB,hot,.1*alpha,alpha);
        if(!lite){
            glow(to,3.45*width,3.45*width,AMB,.31*alpha,false);
            glow(to,1.35*width,1.35*width,hot,.84*alpha,false);
        }
    }
    // 根和尖固定在世界坐标；只把横轴转向相机，火焰轮廓交由局部流噪裁切。
    private void tongue(Vec3 root,Vec3 tip,double width,double gain,int seed){
        if(gain<=.005)return;
        Vec3 n=tip.subtract(root).cross(f.eye.subtract(root));
        Vec3 axis=(n.lengthSqr()<1e-8?right:n.normalize()).scale(width);
        timed(root.subtract(axis),tip.subtract(axis),tip.add(axis),root.add(axis),AMB,gain,32+seed%157,t);
    }
    // B14 十二断锋始终标示真外缘，内线只计时。碎金分布起飞，不画移动伤害墙。
    void ring(){
        if(h>=8)return;
        double k=hit?1.14*cut(0,4,h):.65+.32*u,lin=r*(.38+.62*(1-pow(1-u,1.32)));
        arc(r,0,TAU,.032,.082,AMB,k);arc(r,0,TAU,.036,.026,EMBER_PALE,k*.87);
        if(!hit){arc(lin,0,TAU,.043,.051,EMBER_SUN,.48+.36*u);if(!lite)arc(lin-.102,0,TAU,.04,.022,AMB,.56*u);}
        for(int j=0;j<12;j++){
            double a=j*TAU/12,b=TAU/12,q=.059+.016*(j%2);
            arc(r-.16,a+.047,a+b-.047,.045,.039,AMB,k*.81);
            Vec3 p=pt(r-.525,a,.042);
            for(int sign=-1;sign<=1;sign+=2){
                Vec3 edge=pt(r-.18,a+sign*q,.042),tip=pt(r-.07,a,.042),base=pt(r-.26,a,.042);
                silk(p,edge,.034,.06,AMB,EMBER_SUN,.66*k,.9*k);silk(edge,tip,.042,.021,AMB,EMBER_PALE,.68*k,.31*k);
                quad(p,edge,base,base,AMB,.19*k,5);
            }
            glow(pt(r-.23,a,.042),.36,.36,AMB,k*.64,true);
            if(!lite && !hit)for(int i=0;i<4;i++)arc(lin-.055*i,a+u*1.7,a+u*1.7+.105+i*.026,.046,.021,EMBER_SUN,(.94-.2*i)*u);
            double open=sm(.35,1,u)*cut(0,4,h);wake(r-.066,a+PI/12,.027,.25+.31*open,AMB,.4*open,.295);
        }
        if(!hit){
            for(int j=0;j<(lite?16:90);j++){
                double a=j*2.399+t*.026+emberRand(6+j)*.4,b=(u*1.95+emberRand(j+412))%1;
                Vec3 p=pt(lin*(.96+.03*emberRand(26+j)),a,.067+b*b*.76);
                fleck(p,p.add(.01,b*.078,.015),.023,EMBER_SUN,sin(b*PI)*(.41+.54*u));
            }
            return;
        }
        double flash=cut(.08,2.15,h),fan=cut(.23,4.2,h),out=1-pow(1-clamp(h/4),2);
        if(!lite){
            glow(o.add(0,.048,0),r,r,AMB,.49*flash,true);
            glow(o.add(0,.053,0),r*.57,r*.57,EMBER_SUN,.29*flash,true);
            Vec3 center=o.add(0,.41,0);double w=r*.88,gain=.72*flash;
            glow(center,w,w,AMB,.28*gain,false);glow(center,.98*w,.05*w,AMB,.84*gain,false);
            Vec3 x=right.scale(.125*w),y=up.scale(.4*w);
            quad(center.subtract(x).subtract(y),center.subtract(x).add(y),center.add(x).add(y),center.add(x).subtract(y),EMBER_PALE,.96*gain,12);
        }
        if(fan>0)for(int j=0;j<(lite?32:142);j++){
            int id=741+j*59;double a=j*2.39996+.083*emberRand(id),e=emberRand(id+13),tall=emberRand(id+22),x=.076+.54*e;
            double end=.74+.246*emberRand(id+31),d=r*(x+(end-x)*out),tip=r*(end-(1-out)*.13*e),z=.045+.048*emberRand(id+155);
            Vec3 p=pt(tip,a+.015*e,z+.02);
            silk(pt(d,a,z),p,.003,(.045+.112*tall)*(1-out*.5),AMB,j%4==0?EMBER_PALE:AMB,.03*fan,(.27+.68*tall)*fan);
            if(!lite && j%2==0){
                Vec3 top=pt(tip+.025,a,z+(.35+.77*tall)*(.91+out*.44));
                tongue(pt(tip-.52,a,z-.03),top,.22+.43*e,.89*fan,id);
                glow(p,.25+.38*tall,.28,AMB,fan*.44,true);
            }
        }
        for(int j=0;j<(lite?40:260);j++){
            int n=518+j*61;double a=j*2.399+emberRand(n)*.3,q=h/(3+5*emberRand(n+4));if(q>=1)continue;
            double w=.012+.042*emberRand(n+3),rx=.04+.66*emberRand(n+8),y=.25+1.47*pow(emberRand(n+9),2),b=max(0,q-.042);
            Vec3 p=pt(r*(rx+(.98-rx)*q*(2-q)),a,.076+y*sin(q*PI));
            if(j%5==0 && !lite)shard(p,dir(a).add(0,.73,0),dir(a+PI/2),w*1.4,w*2.3,cut(.2,1,q),AMB,EMBER_SUN,n+q*6);
            else fleck(pt(r*(rx+(.98-rx)*b*(2-b)),a,.076+y*sin(b*PI)),p,w,j%3==0?EMBER_PALE:EMBER_SUN,cut(.31,.99,q));
        }
    }
}
