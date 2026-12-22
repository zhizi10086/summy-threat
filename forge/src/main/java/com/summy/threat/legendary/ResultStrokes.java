package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.function.DoubleFunction;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.rand;
import static java.lang.Math.*;

/** tl-lab-v2 的五种结算笔触。横轴取两人连线，纵深取其朝向观察者的一侧。 */
final class ResultStrokes extends TlStrokes {
    private static final int WINE=0xbd002d,ROSE=0xff174f,PINK=0xff96a9,THORN=0xa348f8,EDGE=0xf3b7ff,
            ACID=0x93df13,LEMON=0xe8ff6c,OXIDE=0x35451b,FIRE=0xfd3813,AMBER=0xff9412,BRASS=0xffe9a1,
            JADE=0x0eb873,LEAF=0x71ffa8,DEW=0xedffcf;
    private final TlResults.Pose shot;
    private final Vec3 a,b;
    ResultStrokes(MotionRenderer.Part part,VertexConsumer buffer,Matrix4f matrix,boolean dark){
        super(part,buffer,matrix,dark);shot=part.result;a=shot.a();b=shot.b();
    }
    private Vec3 axis(double x,double y,double z){return shot.axis().scale(x).add(0,y,0).add(shot.normal().scale(z));}
    private Vec3 at(Vec3 p,double x,double y,double z){return p.add(axis(x,y,z));}
    private void dot(Vec3 p,double r,int c,double g){if(!dark)glow(p,r,r,c,g,false);}
    private void spark(Vec3 p,Vec3 d,double w,int c,int core,double g){
        if(dark || g<.007)return;
        fleck(p,d,w,c,core,g);dot(p.add(d),w*3.45,c,.31*g);dot(p.add(d),w*1.35,core,.84*g);
    }
    @Override void draw(){
        for(int i=0;i<5;i++){
            double m=shot.weight()[i]*alpha;if(m<=0)continue;
            int n=shot.seed()+97*i;
            switch(i){
                case 0 -> {if(!dark)siphon(m,n);}
                case 1 -> {if(a!=null)briar(m,n,0);if(b!=null)briar(m,n,1);}
                case 2 -> erode(m,n);
                case 3 -> molten(m,n);
                case 4 -> {if(!dark)sprout(m,n);}
            }
        }
    }
    // 已回复后再收束，远端或失去对手时不向其方向连线。
    private void siphon(double m,int n){
        if(b!=null && t<4){
            dot(b,.36,ROSE,.58*m*cut(0,4,t));
            for(int j=0;j<(lite?3:7);j++){
                double d=j*2.4;
                spark(at(b,-.028*t,.064*t*sin(d),.05+.023*t),axis(-.09,.08*sin(d),.031),.021,ROSE,PINK,m*cut(.1,4,t));
            }
        }
        if(a==null)return;
        Vec3 c=at(a,.025,0,.075);double hot=sm(3.5,7,t)*cut(7,12,t)*m;
        for(int j=0;j<(lite?2:3);j++){
            int k=j;Vec3 start=shot.linked()?b:at(c,.52-.12*j,j==0?-.26:j==1?.45:.08,.04+.1*j);
            DoubleFunction<Vec3> path=x->{double w=sin(PI*x);return at(start.lerp(c,x),.043*w*sin(4*x+k),
                    w*((k==0?-.39:k==1?.34:-.11)+.041*sin(6*x+k+n)),w*(.32+k*.14+.046*sin(6*x)));};
            double u=clamp((t-j*.77)/6.55),head=1-pow(1-u,1.38),lo=.99*sm(2.7+j*.77,8+j*.77,t);
            double v=m*(j==0?1:.81)*cut(6.35+j*.77,8.1+j*.77,t);
            if(u<=0 || v<.01)continue;
            double tail=min(head,max(lo,head-.56));Vec3 prev=path.apply(tail);int steps=lite?6:14;
            for(int i=1;i<=steps;i++){
                double x=(i-1.)/steps,y=(double)i/steps;Vec3 next=path.apply(tail+(head-tail)*y);
                silk(prev,next,.042*x,.042*y,WINE,ROSE,x*v*1.12,y*v*1.12);
                if(!lite)silk(prev,next,.013*x,.013*y,ROSE,PINK,x*x*v*.83,y*y*v*.83);
                prev=next;
            }
            dot(prev,.143,ROSE,v);dot(prev,.05,PINK,v);
            if(!lite)for(int i=0;i<6;i++){
                int z=n+17*i+j*137;double h=max(0,head-rand(z)*.62);
                if(h>=lo)dot(at(path.apply(h),0,(rand(z+1)-.5)*.18,.05*(rand(z+3)-.4)),.019+.027*rand(z+2),PINK,v*.91);
            }
        }
        dot(c,.45,ROSE,.79*hot);dot(c,.119,PINK,hot);
        for(int j=0;j<(lite?4:9);j++){
            double d=j*2.4+n,r=.037+.39*cut(3,9,t);
            spark(at(c,r*cos(d),r*sin(d),.086),axis(-.067*cos(d),-.067*sin(d),0),.016,ROSE,PINK,hot);
        }
    }
    private static final double[] ANGLE={1.19,-1.04,.23,1.94,-1.82,-.48,.77};
    private void briar(double m,int n,int side){
        boolean big=side==1;
        Vec3 root=(big?b:a).add(0,shot.multi()?(big?.31:.39):.08,0);
        double d=big?-1:1,power=m*(big?.92:.74),bright=power*cut(.5,5,t);
        dot(root,.47,THORN,.67*bright);dot(root,.119,EDGE,.73*bright);
        for(int j=0;j<(big?(lite?4:7):(lite?3:5));j++){
            int z=n+j*19+21*side;double angle=ANGLE[j]+.22*(rand(z)-.5);
            double length=(big?.62:.39)*(j<3?1:.69)*(.87+.21*rand(z+1))*(shot.multi()?.79:1);
            Vec3 dir=axis(d*cos(angle),sin(angle),.38+.42*rand(z+2)).normalize(),tan=axis(-d*sin(angle),cos(angle),0);
            double life=t-.86*rand(z+4),v=power*cut(1.7,6.95,life),front=.07+.91*sm(-.1,1.9,life)+.22*sm(1.9,7,life),base=.025+.95*sm(1.35,6.75,life);
            if(life<0||v<.005)continue;
            double bend=j%2==1?.091:-.091;
            DoubleFunction<Vec3> path=q->root.add(dir.scale(q*length)).add(tan.scale(bend*q*q));
            Vec3 foot=path.apply(base),tip=path.apply(front),mid=path.apply(base+(front-base)*.28);
            Vec3 half=tan.scale((big?.055:.038)*sm(0,.7,life)*cut(2,6,life)),left=mid.add(half),right=mid.subtract(half);
            if(dark){quad(foot,left,tip,tip,0x340d58,.87*v,210);continue;}
            quad(foot,right,tip,tip,THORN,.56*v,5);quad(foot,left,tip,tip,THORN,.21*v,5);
            silk(foot,tip,.043,.003,THORN,EDGE,.99*v,.77*v);silk(left,tip,.018,.004,THORN,EDGE,.98*v,.66*v);
            silk(foot,left,.008,.017,THORN,EDGE,.35*v,.98*v);silk(right,tip,.018,.003,THORN,0xd07aff,.89*v,.54*v);
            if(!lite){dot(tip,.073,EDGE,v*.54);Vec3 start=path.apply(.3*front+.7*base);
                silk(start,start.add(dir.scale(length*.12)).add(tan.scale(-.081)),.026,.002,THORN,EDGE,.9*v,.36*v);
                spark(path.apply(front+.16),dir.scale(.069),.018,THORN,EDGE,v*sm(1,3,t));}
        }
    }
    private static final double[][] SLITS={{.148,.256,-.08,.076,.017,.015,-.136,-.26},
            {.009,.141,.167,.08,.18,.024,.304,-.049},{-.05,-.097,.065,-.162,.057,-.273}};
    private void edge(Vec3 p,Vec3 q,double width,double g){silk(p,q,width,width,ACID,LEMON,g,g);}
    private void erode(double m,int n){
        Vec3 p=at(b,.056,shot.multi()?-.19:0,.051);
        int count=min(3,shot.stacks());boolean renew=shot.renew();
        double gain=m*(.57+.06*count),fx=gain*cut(2,10,t);
        if(!renew){
            dot(p,.51,ACID,fx*.58);dot(p,.21,LEMON,fx*.37);
            if(!dark)for(int j=0;j<count;j++){
                var line=SLITS[j];Vec3 last=null;
                for(int i=0;i<line.length;i+=2){
                    Vec3 next=at(p,line[i],line[i+1],.036+.71*line[i]);
                    if(last!=null){edge(last,next,.031,fx);if(!lite)silk(last,next,.095,.095,OXIDE,ACID,.18*fx,.18*fx);}
                    last=next;
                }
            }
            for(int j=0;j<(lite?3:5+count);j++){
                int z=n+j*41;double q=clamp((t-1.54*rand(z))/10.1),v=gain*sm(0,.13,q)*cut(.33,1,q);
                if(v<.01)continue;
                Vec3 pt=at(p,(rand(z+4)*2-1)*(.09+.48*q),.26*(rand(z+2)-.5)+(.18+rand(z+9)*1.09)*q-1.52*q*q,.11+.38*q);
                double w=(.029+.044*rand(z+7))*(1-q*.45),d=q*5+j;
                Vec3 x=axis(cos(d),sin(d),.24).scale(w),y=axis(-sin(d),cos(d),.5).scale(w*1.27);
                Vec3 l=pt.subtract(x),top=pt.add(y),r=pt.add(x),low=pt.subtract(y).subtract(x.scale(.52));
                if(dark){quad(l,top,r,low,OXIDE,.92*v,210);continue;}
                quad(l,top,r,r,ACID,.49*v,5);edge(l,top,.022,v);edge(top,r,.022,v);edge(r,low,.022,v);
                if(!lite){dot(pt,.167,ACID,.21*v);spark(pt,axis(0,.07,.007),.014,ACID,LEMON,v*.58);}
            }
        }
        double fade=m*cut(1,renew?6:11,t)*(renew?1.05:1);
        for(int j=0;j<(lite?3:renew?6:13);j++){
            int z=n+73*j;double d=rand(z+1)*6.28,r=(renew?.167:.19)+.012*t;
            Vec3 q=at(p,cos(d)*r,.089*sin(d)+t*(.016+rand(z+2)*.039),.11+r*sin(d));
            double w=(renew?.033:.018)+.022*rand(z+3);
            dot(q,w*3.5,ACID,.42*fade);dot(q,w,LEMON,fade*1.09);
            if(!lite&&j%3==0)wisp(q,axis(.025,.12,.039),.062,ACID,.28*fade,z,OXIDE);
            if(fallback!=null)edge(q,q.add(0,w,0),w*.45,fade);
        }
    }
    // 独立熔星按各自寿命落尽，后半程不拉回施法点。
    private void molten(double m,int n){
        Vec3 p=at(b,-.094,shot.multi()?.04:0,.06);double flash=m*cut(.3,3.65,t),f=m*cut(1.1,5.7,t);
        dot(p,.64,FIRE,.88*flash);dot(p,.305,AMBER,flash);dot(p,.129,BRASS,flash);
        for(int j=0;j<(lite?2:5);j++){
            int z=n+j*17;double d=rand(z+4);Vec3 root=at(p,.11*(d-.5)-t*.021,.027*t,(rand(z)-.36)*.18);
            wisp(root,axis(-.16-.31*d,.061+.48*rand(z+2),.185),.12+.09*rand(z+3),j%2==1?FIRE:AMBER,.61*f,z,0x400b13);
        }
        if(dark)return;
        for(int j=0;j<(lite?8:25);j++){
            int z=n+j*53;double d=rand(z+1)*3.5-1.27,dx=-cos(d)*(.41+.46*rand(z+3)),dy=sin(d)*.59+.34;
            double len=4.7+rand(z+6)*5.22,v=clamp((t-.77*rand(z))/len),g=m*cut(.31,1,v)*sm(-1.025,-.93,dy*v-.74*v*v);
            if(v<=0||v>=1)continue;
            DoubleFunction<Vec3> path=x->at(p,dx*(x*1.37-x*x*.37),max(-1.025,dy*x-.74*x*x),(.17+rand(z+5)*.57)*x);
            Vec3 tip=path.apply(v),foot=path.apply(max(0,v-.22*(1-v)));
            double w=.017+.025*rand(z+7);silk(foot,tip,w*.06,w,FIRE,AMBER,.04,g);
            dot(tip,3.71*w,FIRE,.5*g);dot(tip,1.44*w,j%3!=0?BRASS:AMBER,g*1.23);
        }
    }
    private static final double[] CROSS={.205,-.34,.52,-.109};
    private void sprout(double m,int n){
        double strength=m*cut(5,14,t);boolean weak=shot.weak();Vec3 owner=shot.foot();
        dot(a,.6,JADE,.29*strength*sm(0,3,t));
        for(int side=-1;side<=1;side+=2){
            if(weak&&side==1)continue;
            int d=side;Vec3 base=owner.add(0,shot.multi()?.99:.63,0);
            DoubleFunction<Vec3> path=x->{double r=d*(.6+.18*sin(4*x))-.17-.75*x;
                return at(base,sin(r)*(.4+.33*x)+.19*d,1.02*x,.39+.13*cos(r)-.28*x);};
            double v=clamp((t-(side+1)*.862)/11),lo=max(0,v-.51),amp=strength*sm(0,.23,v);
            if(v>0){thread(q->path.apply(lo+(v-lo)*q),lite?5:12,.019,JADE,LEAF,amp*.78);dot(path.apply(v),.19,JADE,amp*.46);}
            for(int j=0;j<(lite?1:3);j++){
                double q=clamp((t-(side+1)*.63-j*1.41)/9.5),g=m*sm(0,.24,q)*cut(.31,1,q);
                if(g<.005)continue;
                Vec3 pt=at(path.apply(q),side*(j*.089-.069),-.135*j,.062*j);
                Vec3 vec=axis(side*(j%2==1?-.74:.66),.87,.12).normalize(),cross=vec.cross(f.eye.subtract(pt)).normalize();
                double len=(.148-.022*j)*(.71+.32*sin(PI*q)),w=.35*len;
                Vec3 top=pt.add(vec.scale(len)),bottom=pt.subtract(vec.scale(len));
                // 弯曲的叶脉与不对称叶缘，避免看起来像绿色荆棘。
                DoubleFunction<Vec3> rib=r->bottom.lerp(top,r).add(cross.scale(d*w*.57*sin(PI*r)));
                int steps=lite?3:6;
                for(int i=0;i<steps;i++){
                    double k=(double)i/steps,h=(i+1.)/steps;Vec3 start=rib.apply(k),end=rib.apply(h);
                    for(int sign=-1;sign<=1;sign+=2){
                        Vec3 x=start.add(cross.scale(sign*w*pow(sin(PI*k),.81)*(1.39-k*.69)));
                        Vec3 y=end.add(cross.scale(sign*w*pow(sin(PI*h),.81)*(1.39-h*.69)));
                        quad(start,x,y,end,sign==d?LEAF:JADE,(sign==d?.44:.79)*g,5);
                        silk(x,y,.008,.008,JADE,LEAF,.68*g,.71*g);
                    }
                    silk(start,end,.014*(1-k),.014*(1-h),JADE,DEW,.79*g,.75*g);
                }
                dot(pt,.14,JADE,.25*g);
            }
        }
        for(int j=0;j<(lite||weak?1:4);j++){
            double x=clamp((t-j*1.71)/8.34),amp=m*sm(0,.2,x)*cut(.44,1,x);
            Vec3 q=at(owner,CROSS[j],.87+x*.69+.13*j,.39+.11*sin(n+j+x));
            double w=(j==0?.082:.048)*(.7+.3*sin(x*3.14));if(amp<.009)continue;
            dot(q,.19,JADE,.56*amp);
            for(int i=0;i<2;i++){
                Vec3 d=(i==1?right:up).scale(w),h=(i==1?up:right).scale(w*.27);
                quad(q.subtract(d).subtract(h),q.add(d).subtract(h),q.add(d).add(h),q.subtract(d).add(h),i==1?LEAF:DEW,amp*.96,5);
            }
        }
        if(!lite&&!weak)for(int j=0;j<12;j++){
            int z=n+j*37;double x=clamp((t-3*rand(z))/10),r=.48+.14*x,d=rand(z+16)*3.14;
            spark(at(owner,r*cos(d),.63+x*(.5+.86*rand(z+3)),r*sin(d)),axis(.004,.066,.009),.014,JADE,LEAF,sin(x*PI)*m);
        }
    }
}
