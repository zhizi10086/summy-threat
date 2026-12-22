package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static java.lang.Math.*;
import static com.summy.threat.legendary.ControlFrame.*;

/** 三稿的立体棱和流线、R2 的雾膜与接触。所有顶点用场心世界坐标。 */
class ZoneStrokes extends WorldStrokeBrush {
    static final double TAU=2*PI;
    final ZoneRenderer f;
    final Vec3 o;
    final boolean lite;
    final double t,r,cap;
    ZoneStrokes(ZoneRenderer frame,VertexConsumer buf,Matrix4f model){
        super(frame.eye,frame.o,frame.up,frame.look,0,frame.px,buf,model);
        f=frame; o=f.o; lite=f.lite; t=f.t; r=f.r; cap=f.cap;
    }
    void draw(){
        if(f.horizon)horizon();
        else if(f.wheel){
            for(var s:f.slices)wheel(s);
            contacts();
        }
    }
    static double rand(int seed){double n=sin(seed*12.9898+78.233)*43758.5453;return n-floor(n);}
    Vec3 at(double radius,double a,double y){return o.add(radius*cos(a),y,radius*sin(a));}
    void strip(double lo,double hi,double a,double b,double y,int c,double g){
        if(hi<=0 || g<.003)return;
        int n=max(1,(int)ceil((b-a)*max(hi,3)*(lite?1.3:2.6)));
        for(int i=0;i<n;i++)band(max(0,lo),hi,a+(b-a)*i/n,a+(b-a)*(i+1)/n,y,c,g);
    }
    void band(double lo,double hi,double a,double b,double y,int c,double g){
        quad(at(lo,a,y),at(hi,a,y),at(hi,b,y),at(lo,b,y),c,g,16);
    }
    void silk(Vec3 a,Vec3 b,double w,int color,double g){
        if(g<.003)return;
        stroke(a,b,w,color,g,10);
        if(!lite)stroke(a,b,w*3,color,g*.17,8);
    }
    private void horizon(){
        double span=r-f.safe, gain=f.ready*cap;
        if(gain<=0)return;
        if(fallback!=null || span<.18){
            strip(r-.12,r,0,TAU,.052,0xffbf68,.72*gain);
            strip(f.safe,f.safe+.10,0,TAU,.058,0x53edef,.82*gain);
        }
        if(span<.05)return;
        // 起笔和退弧的碎光冻结在出生位置，不随下一帧笔尖滑动。
        if(!lite && (t<.61*f.w || f.exit>=0))for(int layer=0;layer<2;layer++){
            boolean inner=layer==1,leave=f.exit>=0;
            double start=leave?f.w+f.d:inner?0:.065*f.w,duration=leave?8.25:(inner?.405:.54)*f.w;
            int count=leave?11:15;
            for(int arm=0;arm<3;arm++)for(int j=0;j<count;j++){
                int seed=459*layer+79*arm+3*j;
                double v=(j+.65*rand(seed))/count,age=t-start-v*duration,life=(leave?1.6:2.1)+rand(seed+1)*1.55;
                if(age<0 || age>=life)continue;
                double pen=leave?sm(0,8.7,v*duration)*1.12:sm(0,1,v);
                double a=-PI/2+(arm-pen+(inner?.5:0))*TAU/3-age*.009;
                double radius=(inner?f.safe:r)+(inner?1:-1)*min(.7*span,.1+age*(.045+.14*rand(seed+5)));
                double y=.084+age*(.1+.2*rand(seed+3))*(1-.27*age/life);
                stroke(at(radius,a+.006,y-.069),at(radius,a,y),.045,inner?0x87ffff:0xffefbd,gain*cut(.06,1,age/life),1);
            }
        }
        if(f.h>=0 && f.exit<0){
            double scale=min(1,min(span/2,r/12)),fold=sm(0,2.3,f.h),radius=r-.19*scale;
            for(int i=0;i<12;i++){
                double a=i*TAU/12,w=(i%4==1?.31:.23)*scale;
                double y=(.16+.67*fold-.32*sm(2.3,6.6,f.h))*scale*(i%4==1?1.21:1);
                Vec3 apex=at(radius,a,y),foot=at(radius-.09*scale,a,.05);
                for(int side=-1;side<=1;side+=2){
                    Vec3 pin=at(radius,a+side*w/radius,y*.44);
                    silk(pin,apex,.039*scale,0xffefc8,gain*(.69+.18*fold));
                    silk(pin,foot,.039*scale,0xffbc56,gain*.79);
                    if(!lite)silk(pin,at(radius-.02,a+side*(w+1.02*scale)/radius,.064),.032,0xff9436,.34*gain);
                }
            }
        }
        if(f.flow<=0 || fallback!=null)return;
        int n=lite?7:18;
        for(int i=0;i<(lite?6:27);i++){
            int seed=i*73+122;
            double turn=t*(.011+.005*rand(seed+10))+rand(seed+2),phi=i%3*TAU/3+(rand(seed+3)-.5)*.77;
            Vec3 prev=null;
            for(int j=0;j<=n;j++){
                double v=(double)j/n,q=turn%1-(1-v)*(.052+.221*rand(seed+7)),u=clamp(q);
                double radius=f.safe+span*(.984-.953*u),a=phi-.023*t+2.1*log(radius/r)+.031*sin(23*u+seed);
                double y=.066+(.13+.48*rand(seed+6))*sin(PI*u)*(.64+.32*cos(14*u+seed));
                Vec3 p=at(radius,a,y);
                double power=sm(0,.16,q)*cut(.78,1,q)*pow(sin(v*PI),.55)*gain*f.flow;
                if(prev!=null)silk(prev,p,.026+.045*rand(seed+5),0xffcf75,power*.79);
                prev=p;
            }
        }
        if(!lite)for(int i=0;i<24;i++){
            int seed=87*i+8;
            double u=(rand(seed)+t*(.021+.008*rand(seed+1)))%1,rad=f.safe+span*(.98-.93*u);
            double a=TAU*rand(seed+2)-.023*t+2.1*log(rad/r),y=.1+(.16+.45*rand(seed+4))*sin(u*PI);
            stroke(at(rad,a,y),at(rad+.062,a+.016,y+.034),.033,0xffe3a3,sin(PI*u)*gain*f.flow,1);
        }
    }
    private void wheel(ZoneRenderer.Slice s){
        double a=s.age()*DoomClockAction.RATE,theta=s.axis(),gain=cap*sm(-1,4,t);
        boolean active=a>=0;
        double front=active?DoomClockAction.front(s.age()):0;
        if(active && s.age()<=4){
            double tip=r*front;
            strip(max(0,tip-.16),tip,theta-PI/4,theta+PI/4,.074,0xf1dbff,.9*gain);
            for(int k=0;k<=16;k+=lite?4:1){
                double dir=theta-PI/4+k*PI/32;
                stroke(at(max(0,tip-.46),dir,.06),at(tip,dir,.115),.045,0x96cffa,.82*gain,10);
            }
        }
        if(fallback!=null){
            if(!active){
                strip(r-.15,r,theta-PI/4,theta+PI/4,.05,0xffc775,.48+s.power()*.55);
                for(int sign=-1;sign<=1;sign+=2){
                    double edge=theta+sign*PI/4;
                    stroke(at(0,edge,.06),at(r,edge,.06),.078,0xdeb0ff,.48+s.power()*.55,10);
                }
            }
            return;
        }
        // 只允许膜面起伏，判定亮边始终在真实波前。
        if(active && a<5.9 && !lite){
            var row=new Vec3[7];
            for(int k=0;k<=60;k++){
                double u=k/60.,phase=u*TAU;
                double ripple=.54*sin(phase*4.5-a*.91)+.33*sin(phase*8+a*.72)+.13*sin(phase*15.5+a*.84);
                Vec3 last=null;
                for(int j=0;j<=6;j++){
                    double v=j/6.,p=front-.178*v+.028*ripple,rad=r*max(.012,min(.996,p));
                    double y=.067+min(1,rad*.36)*(.83+.35*ripple)*(.30+1.26*pow(sin(PI*v),2))*(1-.73*v);
                    Vec3 q=at(rad,theta+(u-.5)*1.54,y);
                    double power=sm(.01,.18,p)*cut(.965,1.075,p)*sm(0,.06,u)*cut(.94,1,u)*(.5+.49*ripple);
                    if(k>0 && j>0)quad(last,row[j-1],q,row[j],j==1?0x96cffa:j<4?0xf1dbff:0xaf7aff,
                            .265*gain*power*(1.08-v)*cut(4.65,5.9,a),5);
                    last=row[j];row[j]=q;
                }
            }
        }
        int count=lite?7:24,n=lite?12:32;
        for(int i=0;i<count;i++){
            int seed=71*(i+1)+23*s.index();
            double strand=rand(seed+6),root=(i+.54)/count,end=active?min(.996,front*(.91+.15*strand)):.97;
            double start=active?clamp((a-1.2)*.117+.13*rand(seed+7)-.155):.048;
            if(end<=start)continue;
            Vec3 prev=null;
            for(int j=0;j<=n;j++){
                double v=(double)j/n,u=start+(end-start)*v,k=rand(seed+9)*TAU;
                double wiggle=.03*sin(10*u+.072*t+k)+.018*sin(22*u+.13*t+seed)+.045*sin(6*u+k*.4+seed);
                double dir=theta+(clamp(root+wiggle*(.35+.65*sin(root*PI)))-.5)*1.54;
                double y=.084+sm(0,.21,u)*(.5+.5*sin(10*u+seed+.15*t))*(active?(.21+1.75*strand)*(.31+.6*sm(0,1,a))*cut(5.35,8.35,a):.27*strand);
                Vec3 p=at(r*u,dir,y);
                double l=.5+.5*sin(17*u-t*.28+seed),taper=pow(sin(PI*v),.62);
                double width=(active?.053:.031)*(.52+.52*strand)*(.45+.71*l)*(.34+.84*taper);
                double pulse=active?(.31+.74*l*l+.32*exp(-pow(u-front,2)/.015))*cut(4,8.45,a):(.06+.33*l*l*l)*(.64+.88*s.power())*s.charge();
                if(prev!=null)silk(prev,p,width,i%5==0?0x96cffa:i%4==0?0xff8dc9:0xf1dbff,gain*taper*pulse);
                prev=p;
            }
        }
    }
    private void contacts(){
        var points=f.data.getList("contacts",Tag.TAG_COMPOUND);
        for(int i=0;i<points.size();i++){
            var hit=points.getCompound(i);
            double age=t-(hit.getLong("tick")-f.data.getLong("start"));
            if(age<0 || age>=2.45)continue;
            Vec3 p=o.add(hit.getDouble("x"),hit.getDouble("y"),hit.getDouble("z"));
            double gain=cut(.27,2.45,age)*cap;
            if(p.distanceTo(f.eye)>2)for(int sign=-1;sign<=1;sign+=2){
                Vec3 side=f.look.cross(f.up),q=p.add(0,1.12,0).add(side.scale(sign*(.71+.09*age)));
                double h=.51*cut(.9,2.45,age);
                stroke(q.add(0,-h,0),q.add(0,h,0),.082,0xffefde,1.23*gain,10);
                stroke(q.subtract(side.scale(.21)),q.add(side.scale(.21)),.049,0xffefde,.77*gain,10);
            }
            for(int j=0;j<(lite?6:12);j++){
                double a=j*2.39996,x=.44+.51*sm(0,1.8,age),y=.42+.79*rand(721+j)+.5*age;
                stroke(p.add(.8*x*cos(a),y-.23,.8*x*sin(a)),p.add((x+.24)*cos(a),y+.18,(x+.24)*sin(a)),.073,0xffd9a0,gain,1);
            }
        }
    }
}
