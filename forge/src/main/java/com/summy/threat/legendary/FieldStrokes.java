package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.rand;
import static java.lang.Math.*;

/** 四份 geometry 的有深度附层。种子和出生刻独立于帧率，简化只减少样本，不另起动画。 */
final class FieldStrokes extends WorldStrokeBrush {
    private static final double TAU=PI*2;
    private static final int SUN=0xffe298, GOLD=0xffb92a, EMBER=0xff5914, ACID=0xcbe849, SPORE=0xe4ff66;
    private final FieldFrame a;
    private final boolean lite,mag;
    private final double t,e,age;
    private final int color,white;
    FieldStrokes(FieldFrame a,VertexConsumer buf,Matrix4f fallback) {
        super(a.eye,fallback==null?a.o:a.entity.position(),a.up,a.forward,a.guard,a.pixel,buf,fallback);
        this.a=a; lite=a.quality>0 || fallback!=null; mag=a.magnet;
        t=a.t; e=a.e; age=a.age;
        color=a.fire?GOLD:a.poison?ACID:mag?0x9961ff:0xfa123d;
        white=mag?0xe9d7ff:0xffbbc2;
    }
    private static double phase(double t,double offset,double life) {return t-floor((t-offset)/life)*life-offset;}
    private static double sq(double v) {return v*v;}
    private static Vec3 point(Vec3 o,double r,double y,double theta) {return o.add(r*cos(theta),y,r*sin(theta));}
    private Vec3 locus(double theta,double r,double h) {return point(a.o,r*a.scale,h,theta);}
    private void line(Vec3 p,Vec3 q,double w,int c,double k,int type) {stroke(p,q,w,c,k*a.fade,type);}
    private void dot(Vec3 p,double w,int c,double k) {
        if (!lite) line(p,p,3.2*w,c,k*.22,3);
        line(p,p,w,c,k,2);
    }
    void draw() {
        if (a.fade<=0) return;
        if (!a.primary) {feedback();return;}
        if (fallback!=null) {
            for (int i=0;i<72;i++) {
                double u=TAU*i/72, r=a.radius;
                if (a.poison) r*=.92+.065*sin(9*u-.18*t);
                Vec3 p=point(a.o,r,.048,u);
                if (!a.poison) line(p,point(a.o,r,.048,u+TAU/72),.024,color,.75*cut(0,4,e),0);
                if (a.fire || a.poison) line(p,p.add(0,(a.fire?.74:.16)*rand(i+31),0),.07,color,.35,1);
            }
        }
        if (a.fire) flame(); else if (a.poison) poison(); else cloud();
    }
    // R1 先聚热，双侧上提后回压；火线不受体型影响。
    private Vec3 shoulder(int side,int j,double v) {
        double b=rand(37+j*423+side*113),turn=v*3.68-t*.235+j*.93+side*.06;
        double h=.064+(.28+1.62*a.rise)*(.84+.32*b)*v*(1-a.settle);
        double w=.63+.23*(1-v)+.145*sin(turn)+.055*cos(v*9+turn);
        return a.o.add(new Vec3(side*w*(1-a.settle*.23),h,.1+.25*cos(turn*.93)).scale(a.figure));
    }
    private void flame() {
        if (a.charge>0) for (int side=-1;side<=1;side+=2) {
            for (int j=0;j<(lite?2:6);j++) {
                double b=rand(37+j*423+side*113),ttl=5.9+1.7*b,u=phase(t,5*b,ttl)/ttl;
                int n=lite?5:9;
                for (int i=0;i<n;i++) {
                    double v=(i+.45)/n,trail=cut(.1,.36,abs(v-.29-.71*u)),heat=sin(PI*v)*a.charge*(.35+.65*trail);
                    Vec3 p=shoulder(side,j,(double)i/n),q=shoulder(side,j,(i+1.07)/n);
                    line(p,q,(.087+.082*(1-v))*a.figure,EMBER,heat*.61,4);
                    line(p,q,(.017+.025*(1-v))*a.figure,trail>.64?SUN:GOLD,heat*(lite?1.18:.76),0);
                }
                dot(shoulder(side,j,u),.027*a.figure,SUN,a.charge*sin(PI*u));
            }
            if (!lite) for (int j=0;j<26;j++) {
                int id=j*517+56*side;
                double v=phase(t,rand(id)*9,8)/8;
                Vec3 p=a.o.add(new Vec3(side*(.7+.34*rand(id+2)+.15*sin(6*v+id)),(.53+1.83*a.rise)*v*(1-a.settle),.2+.81*(rand(id+15)-.5)).scale(a.figure));
                line(p.add(0,-.13*a.figure,0),p,.016*a.figure,GOLD,sin(v*PI)*a.charge,1);
            }
        }
        if (a.warning) {
            for (int j=0;j<(lite?10:45);j++) {
                double ttl=8+rand(j+453)*6,u=(phase(t,ttl*rand(j+660),ttl)+e)/ttl;
                if (u>=1 || u*ttl>t+e) continue;
                double theta=j*2.4+.51*rand(j+631)+.39*u,h=(.67+.71*rand(j+321))*u*u;
                Vec3 p=point(a.o,1.76-1.47*u,.062+h,theta);
                double k=sin(u*PI)*(.37+.57*a.power)*cut(.3,4,e);
                line(point(a.o,1.86-1.47*u,.062+.87*h,theta-.03),p,.022,GOLD,k*.82,1);
                dot(p,.022,SUN,k);
            }
            return;
        }
        // 以真实出生半径代替样片固定的每刻 1/3 格。熄灭后只延续旧火星。
        int count=lite?45:215;
        for (int j=0;j<count+(lite?0:244);j++) {
            boolean fine=j>=count;
            int i=fine?j-count:j;
            double ttl=fine?6.7+6.1*rand(i+416):4.3+6.1*rand(i+912);
            double life=phase(age,ttl*rand(i+(fine?632:651)),ttl)+e,birth=age+e-life;
            if (life>=ttl || birth<0) continue;
            double u=life/ttl,theta=fine?i*2.39996+rand(i+28)*.31+.005*life:(i+.43*rand(641+i))*TAU/count+.013*life;
            double speed=fine?.046+.23*rand(i+366):.063+.385*rand(i+167);
            double drift=fine?(.192+.199*rand(i+942))/(1+.023*life):.047+.165*rand(i+660);
            double r=a.range*clamp(birth/a.duration)+life*drift,h=.10+speed*life-(fine?.009:.005)*life*life;
            if (h<.025) continue;
            double gain=pow(max(0,sin(PI*u)),.6)*sm(0,.86,birth)*(.36+.82*rand(1022+i)),w=fine?.008+.013*rand(i+714):.012+.019*rand(78+i);
            int c=u<.34?SUN:u<.63 || fine?GOLD:EMBER;
            Vec3 p=point(a.o,r,h,theta);
            double lag=fine?.27:.67;
            line(point(a.o,r-drift*lag,h-speed*lag,theta-.01*lag),p,w,c,gain,1);
            dot(p,w*.8,c,gain);
        }
        if (!lite && t<26.8) for (int i=0;i<113;i++) {
            double u=t-20-.69*rand(i+330);
            if (u<=0) continue;
            double r=.21+u*(.14+.62*rand(i+165))/(1+.17*u),h=.58+.49*rand(164+i)+(.17+.25*rand(i+331))*u-.057*u*u;
            if (h>.02) line(point(a.o,r*.8,h-.04,i*2.4),point(a.o,r,h,i*2.4),.032,i%2==0?GOLD:SUN,sm(0,.32,u)*cut(1,5.7,u),1);
        }
    }

    private Vec3 spore(Vec3 base,double theta,double span,double u,int j) {
        return point(base,(.22+(2-u)*u*span)*a.scale,a.nozzle+(.045+.178*rand(642+j))*sin(u*2.87)
                +.077*u*sin(u*5.5+rand(j+631)*4),theta+.19*u);
    }
    private double inside(Vec3 p) {return cut(2.52,2.95,hypot(p.x-a.o.x,p.z-a.o.z)/a.scale);}
    // 三稿的脚边短雾脊与出生点拖曳。伤害间隔不进入颜色计算。
    private void poison() {
        for (int j=0;j<(lite?24:99);j++) {
            double ttl=11.6+7.8*rand(237+j),life=phase(t,rand(640+j)*ttl,ttl)+e;
            if (life>a.born+e || life>=ttl) continue;
            double u=life/ttl,theta=j*2.4+.58*rand(711+j)+.087*(t+e-life),span=.61+1.86*rand(117+j);
            var base=a.o.lerp(a.entity.fieldPast((int)(life-e),a.o),.74*sm(0,.86,u));
            Vec3 p=spore(base,theta,span,u,j),q=spore(base,theta,span,max(0,u-.075),j);
            double gain=sm(0,.13,u)*cut(.53,1,u)*inside(p)*inside(q)*(.55+.45*rand(j+352));
            if (lite || j%9==1) line(q,p,.008+.009*rand(310+j),SPORE,gain*(lite?.79:.57),1);
            dot(p,.007+.011*rand(j+233),j%3==0?SPORE:ACID,gain*(.77+.15*u)*(.56+.76*cut(.22,.78,u)));
        }
        for (int i=0;i<(lite?6:9);i++) {
            double life=phase(t,i*2.87,14)+e;
            if (life>=14 || life>a.born+e) continue;
            Vec3 past=a.entity.fieldPast((int)(life-e),a.o),p=null;
            double seed=i*2.4+floor((t-i*2.87)/14)*1.71,peak=.65+.31*rand(741+i);
            for (int j=0;j<=10;j++) {
                double u=clamp((life-5.7+j*.57)/10),theta=seed+.11*sin(.23*t+seed)+u*.24;
                Vec3 q=point(a.o.lerp(past,.53*u),(.21+u*2.19*peak)*a.scale,a.nozzle+.08*u+.053*u*sin(seed+u*5+t*.09),theta);
                if (p!=null && u>0 && !p.equals(q)) {
                    double k=sin(j*.314)*sm(0,2.4,life)*cut(5,13.4,life)*.63*inside(q),w=(.095+.235*u)*(.68+.32*sin(6.8*u+seed+life*.45));
                    line(p,q,w,0x82aa1c,k*(lite?.22:.045),3);
                    line(p,q,w*.51,ACID,k*(lite?.135:.028),3);
                }
                p=q;
            }
        }
    }
    // 与 disk 共享同一对数相位。只收水平半径，不把牵引画成向下坠落。
    private Vec3 debris(double u,double lag,double arm,int n) {
        double dt=max(0,e-lag),r0=2.82-2.28*(u*.66+.34*u*u);
        double r=.59*cut(7.55,9.96,dt)+(r0-.59)*cut(1.45,8.35,dt);
        double base=(age+e*.52)*.035+a.seed+.026*dt*dt;
        double theta=base+arm+2.20*log(3.1/(r0+.21))-.035*lag;
        double h=.024+sm(.535,1.41,r)*(.112+.065*exp(-sq((r-1.64)/.84))+.031*sin(base*2+cos(theta)*3+sin(theta)*1.2+r0*2/3)+sin(PI*u)*(.19*rand(n+327)-.067));
        return locus(theta,r,h);
    }
    private void cloud() {
        if (!a.warning) for (int j=0;j<(mag?(lite?9:52):(lite?12:60));j++) {
            double ttl=mag?16+12*rand(87+j):11+9*rand(42+j),off=rand(451+j)*ttl;
            double life=phase(age,off,ttl)+e,u=life/ttl;
            if (life>=ttl || life>age+e) continue;
            int n=j+(int)floor((age-off)/ttl)*89+(int)round(a.seed*86);
            if (mag) {
                double arm=(j%3)*TAU/3+(rand(n+380)-.5)*(.16+.95*rand(n+303));
                double k=cut(6.6,8.27,e)*sm(0,.14,u)*cut(.80,.98,u)*(.37+.52*rand(n+262));
                Vec3 p=debris(u,0,arm,n);
                dot(p,.007+.013*rand(n+238),j%4==0?white:0xde99ff,k);
                for (int i=1;i<=(lite?1:4);i++) {
                    Vec3 q=debris(max(0,u-i*.3/ttl),i*.3,arm,n);
                    line(q,p,.018,color,k*(5-i)*.17,0);
                    if (i==1) line(q,p,.009,white,k,1);
                    p=q;
                }
            } else {
                double theta=TAU*rand(50+n)+.17*u,h=.15+.68*rand(n+249),s=cut(.4,9.55,e);
                double r=(1.37+1.53*rand(n+134)-(.22+rand(n+61)*.62)*u)*s;
                double gain=sm(0,.27,u)*cut(.43,.99,u)*(.32+.57*rand(n+81));
                var p=locus(theta,r,(.055+h*u+.046*sin(u*3))*s);
                dot(p,.010+.010*rand(n+1114),j%4==1?white:0xff4058,gain);
                if (j%5==2) line(locus(theta-.04,r+.12*s,.06*s),p,.019,color,.75*gain,1);
            }
        }
        int count=mag?12:8;
        if (e==0) for (int j=0;j<count;j++) {
            double ph=(j*.618+t/(mag?16:21)+a.seed)%1,theta=TAU*(j+a.seed*.3)/count+t*.029;
            double gain=sq(sin(ph*PI))*(a.warning?.73:.41)*(.38+.62*a.power);
            Vec3 p=locus(theta,2.96,.045);
            for (int i=1;i<=7;i++) {
                double u=i/7.;
                var q=locus(theta+(mag?.21:.42)*u,2.96-(mag?.26:.08)*u,(mag?.52:.16)*(1-ph)*sin(u*PI)+.045);
                line(p,q,mag?.025:.029,color,gain*sin(u*PI)*.75,0);
                if (i==4) dot(q,.014,white,gain);
                p=q;
            }
        }
        if (e<=0) return;
        // 原边沿分批剥落，血滴回场心，紫色碎丝落入坑口。
        count=lite?17:81;
        for (int i=0;i<count;i++) {
            int j=i+(int)(a.seed*58.4);
            double u=(e-.12-rand(j+323)*2.5)/(4.2+rand(164+j)*1.53);
            if (u<=0 || u>=1) continue;
            double theta=TAU*(i+.57*rand(j+91))/count+a.seed+.025*t,r0=2.78+.21*rand(j+60),tip=mag?.49:.016;
            double k=(.31+.78*rand(j+552))*sm(0,.13,u)*cut(.82,1,u);
            Vec3 head=null;
            for (int m=0;m<=6;m++) {
                double q=max(0,u-m*.014),r=tip+(r0-tip)*(1-pow(q,1.38));
                double b=theta+(mag?2.2*log((r0+.21)/(r+.21))+.31*q:.11*sin(3*theta)*q+.20*q);
                var p=locus(b,r,.023+sin(q*PI)*(.08+.37*rand(j+48))*(mag?sm(.51,1.3,r):1));
                if (m==0) dot(p,.009+.014*rand(j+220),i%3==0?white:color,k);
                else line(p,head,.014,color,k*(7-m)/6,0);
                head=p;
            }
        }
    }

    private Vec3 flow(double u,int j) {
        double sweep=sin(PI*u),theta=mag?4.8*u-t*.41+j*2.094:2.89*u+j*1.63+t*.114;
        var p=a.o.lerp(a.end,u);
        return mag?p.add(.074*sweep*cos(theta),(.127*sin(theta)+.106)*sweep,(-.35+.093*sin(theta))*sweep)
                :p.add(.17*sin(theta)*sweep,(.22+.221*cos(theta))*sweep,(-.42+.24*sin(theta))*sweep);
    }
    // 独立事件：受击、实回和牵引互不推断。每个回流的头尾都由该笔命中时间推进。
    private void feedback() {
        if (a.marker) {
            double k=cut(2,7,t);
            dot(a.o,.51,0xff4058,.46*k);
            for (int i=0;i<(lite?8:22);i++) {
                double theta=i*2.4+t*.19,r=(.72+.53*rand(i+179))*cut(1,7,t);
                var p=point(a.o,r,-.91+.105*t,theta);
                line(point(a.o,r+.05,-.93+.085*t,theta-.39),p,.042,0xff4058,k*.88,1);
                dot(p,.023,white,k*.82);
            }
            return;
        }
        if (!mag && t<4 && !lite && a.distance>1.2) for (int i=0;i<28;i++) {
            Vec3 v=new Vec3(.14*cos(i*2.4),.11*(rand(i+398)-.21),.14*sin(i*2.4));
            var p=a.o.add(0,-.45+rand(i+14)*.62,0).add(v.scale(t+.91));
            line(p.subtract(v.scale(.83)),p,.022,color,cut(0,4,t),1);
            dot(p,.016,i%3==0?white:color,cut(0,4,t)*.78);
        }
        for (int j=0;j<(lite?1:mag?3:4);j++) {
            double head=mag?(age*.115+.333*j)%1:clamp((t+.64-.39*j)/5.26);
            double tail=mag?0:clamp((t-1.85-.44*j)/5.11);
            double live=mag?.64:sm(0,1.45,t+.49)*cut(5.42,7,t);
            if (!mag && head-tail<.001) continue;
            var p=flow(tail,j);
            for (int i=1;i<=20;i++) {
                double u=i/20.,k=live*pow(sin(PI*u),.43)*(mag?.35+.48*exp(-sq((u-head)/.162)):.74);
                var q=flow(mag?u:tail+(head-tail)*u,j);
                line(p,q,mag?.029:.042,color,k*.84,0);
                line(p,q,mag?.068:.112,color,k*.32,3);
                p=q;
            }
            dot(flow(head,j),mag?.024:.047,white,.91*live);
            line(flow(max(0,head-.17),j),flow(head,j),mag?.017:.034,white,live,1);
            if (!lite) for (int i=0;i<13;i++) {
                double u=mag?(head+rand(i+431*j))%1:tail+(head-tail)*rand(i+430*j);
                var q=flow(u,j).add(new Vec3(rand(i+7*j)-.5,rand(i+32*j)-.5,rand(i+j*4+22)-.5).scale(mag?.076:.17));
                dot(q,.009+.012*rand(i+41*j),i%2==0?white:color,live*.79);
            }
        }
    }
}
