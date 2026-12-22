package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.function.DoubleFunction;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.ControlBrush.rand;
import static com.summy.threat.legendary.MotionRenderer.Kind.*;
import static java.lang.Math.*;

/** tl-lab-v1：地裂留在世界坐标，肩焰跟随身体，折镜只用消失或重现的快照。 */
class TlStrokes extends MotionBrush {
    private static final int PURPLE=0x8551cf, ORCHID=0xd07aff, LILAC=0xf1d6ff, PLUM=0x230e37,
            IRIS=0x6f56fc, SKY=0x5aa4ff, FROST=0xa4eeff, RUBY=0xe02438, EMBER=0xff492f, FLAME=0xffb259;
    private static final Vec3 Y=new Vec3(0,1,0);
    private static final double[][] FACETS={{0,.25,1.46,1.95,.24},{0,.25,.72,1.46,.14},
            {.25,.49,1.19,1.45,.59},{.012,.24,.025,.72,.15}};
    final boolean dark;
    private final Vec3 xAxis,zAxis;
    private final double sx,sy;
    final double alpha;
    static TlStrokes brush(MotionRenderer.Part part,VertexConsumer buffer,Matrix4f matrix,boolean dark){
        return part.result!=null?new ResultStrokes(part,buffer,matrix,dark):new TlStrokes(part,buffer,matrix,dark);
    }
    TlStrokes(MotionRenderer.Part p,VertexConsumer b,Matrix4f m,boolean dark){
        super(p,b,m);this.dark=dark;
        double yaw=p.status.yaw();xAxis=dir(yaw);zAxis=new Vec3(-sin(yaw),0,cos(yaw));
        sx=p.status.width()/.6;sy=p.status.height()/1.95;
        alpha=.42+.58*sm(.15,1.9,p.distance);
    }
    private Vec3 offset(double x,double y,double z){return xAxis.scale(x*sx).add(0,y*sy,0).add(zAxis.scale(z*sx));}
    private Vec3 body(double x,double y,double z){return o.add(offset(x,y,z));}
    void draw(){
        switch(part.kind){
            case AID -> soil();
            case SOUL -> soul();
            case FOLD,REVEAL -> refract(part.kind==FOLD);
            case FURY -> rage();
            default -> {}
        }
    }
    // 预乘烟底与加色层共一条轴。不同种子的流噪沿根到尖采样，避免雾片横向游泳。
    final void wisp(Vec3 p,Vec3 drift,double w,int color,double gain,int seed,int shade){
        if(gain<.002)return;
        Vec3 end=p.add(drift),side=drift.cross(f.eye.subtract(p)).normalize();
        if(side==Vec3.ZERO)side=right;
        side=side.scale(w*(dark?1.31:1));
        if(fallback!=null){ribbon(p,side.scale(.23),end,side.scale(.03),color,gain*.85,0);return;}
        timed(p.subtract(side),end.subtract(side),end.add(side),p.add(side),dark?shade:color,
                alpha*gain*(dark?.84:1),(dark?240:220)+Math.floorMod(seed,17),(t+(part.kind==FURY?10:part.kind==RESULT?6:8))%4096);
    }
    final void fleck(Vec3 p,Vec3 d,double w,int core,int edge,double a){
        if(a>.007)silk(p,p.add(d),.15*w,w,core,edge,.1*a,a);
    }
    final void thread(DoubleFunction<Vec3> path,int steps,double width,int c,int edge,double a){
        Vec3 prev=path.apply(0);double amp=.12;
        for(int i=1;i<=steps;i++){
            double v=(double)i/steps,q=.12+.88*pow(sin(v*PI),.64);Vec3 next=path.apply(v);
            silk(prev,next,amp*width,q*width,c,edge,a*(.03+.97*amp),a*(.03+.97*q));
            prev=next;amp=q;
        }
    }
    private void soul(){
        Vec3 src=body(0,1.16,.18);
        if(!dark)glow(src,.65,.65,PURPLE,alpha*.41*cut(2,10,t),false);
        for(int j=0;j<(lite?3:7);j++){
            int n=83*j+41+part.status.seed()*391;double k=n*1.15;
            double a=sin(PI*clamp((t+1-rand(n)*2)/10));
            Vec3 p=src.add(dir(k).scale(.23+.39*rand(n+2))).add(0,.03+rand(n+1)*.29,0);
            wisp(p,dir(k).scale(.21).add(0,.64+rand(n)*.47,0),.19,ORCHID,.39*a,j,PLUM);
            if(!dark)fleck(p.add(0,t*.097,0),new Vec3(.08*sin(k+t*.53),.11,0),.02,PURPLE,LILAC,a);
        }
    }
    private void split(int j,double fade){
        int n=83*j+41+part.status.seed()*391;double a=j*2.4;
        double length=(.69+.61*rand(n+4))*(.37+.63*sm(-1,4,t));
        Vec3 p=o.add(0,.027,0),axis=dir(a),side=dir(a+PI*.5);
        for(int i=1;i<=6;i++){
            double u=i/6.;Vec3 q=o.add(0,.027,0).add(axis.scale(length*u)).add(side.scale((rand(n+6*i)-.5)*length*.25));
            silk(p,q,.048*(1.2-u),.048*(1.03-u),PURPLE,ORCHID,fade*(1.1-u*.48),fade*(1-u*.64));
            if(i==3&&!lite)silk(q,q.add(dir(a+(n%2==0?.8:-.8)).scale(length*.33)),.023,.002,PURPLE,ORCHID,fade*.75,.02);
            p=q;
        }
    }
    private void soil(){
        double residual=cut(4,19,t),lift=sm(-2,8,t),fade=cut(7,20,t);
        int shift=part.status.seed()*391;
        if(dark){
            Vec3 b=o.add(0,.04,0),x=new Vec3(1.37,0,0),z=new Vec3(0,0,1.37);
            quad(b.subtract(x).subtract(z),b.subtract(x).add(z),b.add(x).add(z),b.add(x).subtract(z),PLUM,.92*residual,211);
        }else{
            glow(o.add(0,.045,0),1.24,1.24,PURPLE,alpha*.71*residual,true);
            for(int j=0;j<(lite?3:7);j++)split(j,.87*residual);
        }
        Vec3 front=f.eye.subtract(o).multiply(1,0,1).normalize();
        for(int j=0;j<(lite?4:11);j++){
            int n=137*j+8+shift,i=j;double d=j*2.4+rand(n+7)*.24,v=clamp((t-rand(n)*3+.9)/(13+5*rand(n+8)));
            double a=(.42+.58*sm(0,.27,v))*cut(.44,1,v),radius=.44+.36*rand(n+2);
            double y=.02+1.94*sm(.36,1,v),len=(1.45+.99*rand(n+3))*lift*(1-.58*sm(.52,1,v));
            DoubleFunction<Vec3> path=u->pt(radius*(1-.42*u+.16*sin(u*6+v*4+i)),d+.97*u+.11*sin(t*.37+i),y+len*u);
            Vec3 p=path.apply(0);
            wisp(p,path.apply(1).subtract(p),.43+.17*rand(n),j%3!=0?PURPLE:ORCHID,(p.subtract(o).dot(front)>.04?.29:.53)*a,j,PLUM);
            if(dark)continue;
            if(j%2==0)thread(path,10,.023,PURPLE,LILAC,.47*a);
            glow(p,.37,.37,ORCHID,.29*a,false);
        }
        if(dark)return;
        for(int i=0;i<(lite?9:36);i++){
            int n=i*37+shift;double u=clamp((t-rand(n)*5)/(9+rand(n+1)*6)),d=i*2.4+u*.97;
            Vec3 p=pt(.39+.53*rand(n+3),d,u*(1.11+1.83*rand(n+8))+.05);
            double a=sin(u*PI)*fade;
            fleck(p,new Vec3(.04*sin(d),.09+.15*rand(n+19),.022),.015+.015*rand(n+12),PURPLE,LILAC,a);
            if(i%4==0)shard(p,Y,right,.035,.064,a,PURPLE,ORCHID,n+t*.45);
        }
    }
    private Vec3 fold(int side,double x,double y,double z,double v,double f,int seed,int q){
        return body(side*max(0,x+.16*f*sin(q+seed))*v,1.02+(y-1.02)*(.41+.59*v),(z+f*.17*cos(q+side))*v);
    }
    private void facets(int side,double v,double u,double fade){
        for(int i=0;i<FACETS.length;i++){
            var b=FACETS[i];int n=113*i+side*17;double f=sm(.04,.9,u),w=rand(n+2),dy=f*(w-.5)*.35;
            Vec3 mid=fold(side,b[0]+(b[1]-b[0])*(.27+.44*w),.5*(b[2]+b[3])+(b[3]-b[2])*.22*(w-.5)+dy,b[4],v,f,n,8);
            Vec3 prev=fold(side,b[0],b[2]+dy,b[4],v,f,n,0);
            for(int j=0;j<4;j++){
                Vec3 next=fold(side,b[j<2?1:0],b[j==1||j==2?3:2]+dy,b[4],v,f,n,2*((j+1)%4));
                double a=fade*(.35+.65*rand(n+j));
                if(dark)quad(prev,next,mid,mid,0x042039,.86*fade,210);
                else{
                    quad(prev,next,mid,mid,j%2==1?SKY:IRIS,a*.46,5);
                    silk(prev,next,.019,.011,IRIS,FROST,a*.81,a*.42);
                    silk(prev,mid,.009,.002,IRIS,FROST,a*.73,.1);
                }
                prev=next;
            }
        }
    }
    private void refract(boolean enter){
        double u=t/(enter?5:8),v=enter?cut(0,.97,u):.26+.86*(1-exp(-5*u));
        double fade=cut(enter?.37:.17,1,u),peak=enter?exp(-pow(u-.43,2)*33):cut(0,.59,u);
        Vec3 c=body(0,1.02,0);
        for(int side=-1;side<=1;side+=2){
            if(enter)facets(side,v,u,fade);
            if(dark)continue;
            for(int j=0;j<(lite?3:8);j++){
                int n=97*j+7*side+31;double a=j*2.4,tilt=.2+rand(n+7)*.75,b=.14+rand(n+21)*.76;
                double r=(.38+.38*rand(n+3))*v+.08*u;
                Vec3 p=c.add(offset(side*r,.98*(rand(n)*2-1)*(.51+.61*v)+.22*u,.43*sin(a)*v+.04));
                Vec3 axis=offset(side*(enter?-.64:.59)*tilt,cos(a)*.7+1,.31*sin(a)).normalize();
                double size=fade*(.51+.64*rand(n+8));
                shard(p,axis,axis.cross(f.forward),(.041+.043*b)*size,(.096+.116*rand(n+2))*size,fade,IRIS,j%3!=0?FROST:SKY,n+t*.84);
                if(!lite && j%2==1)silk(c.lerp(p,enter?.24:.67),p,.003,.026,IRIS,SKY,.006,.58*fade);
                if(!lite)fleck(c.add(offset(side*(r+.17*b),.95*sin(a)+.22*u,.23)),offset(side*(enter?-.13:.14),.052*sin(a),0),.016,IRIS,FROST,fade*.9);
            }
        }
        if(dark)return;
        glow(c,.91*fade+.22,1.48*fade,IRIS,.42*fade*alpha,false);
        glow(c,.31,1.43,SKY,.47*peak*alpha,false);
        glow(c,1.66,.042,FROST,peak*.81*alpha,false);
        glow(c,.43,.018,0xcefffb,peak*.78*alpha,false);
        glow(c,.056,1.4,FROST,peak*.8*alpha,false);
    }
    private void rage(){
        double time=t+10,hot=part.status.hot(),strength=part.status.strength(),back=part.status.tail()*.092;
        for(int d=-1;d<=1;d+=2){
            if(!dark)glow(body(d*.326,1.13,-.098),.56,.64,RUBY,(.26+.21*hot)*strength*alpha,false);
            for(int j=0;j<(lite?2:5);j++){
                int n=246*j+57*d+30;double v=(time*(.068+.029*rand(n+13))+rand(n))%1;
                double pulse=pow(sin(PI*v),.82),sway=.08*sin(.29*time+n);
                Vec3 root=body(d*(.26+j*.056),.97+.16*rand(n)+.18*v+back,-.19+.053*j);
                double length=(.38+rand(n+3)*.38+.33*hot)*(.49+.66*pulse);
                Vec3 drift=offset(d*(.08+.14*rand(n+4)+sway),length,-.08-.06*rand(n));
                wisp(root,drift,(.213+.068*rand(n+6))*sqrt(sx),j%2==1?RUBY:EMBER,(.19+.26*pulse+.19*hot)*strength,j+5*d+8,0x400b13);
                if(!dark && (j==2||j==0))thread(u->root.add(drift.scale(u)).add(offset(.045*sin(6.5*u+n-time*.42),0,.03*cos(4*u+n))),7,.015+.01*hot,RUBY,EMBER,.69*pulse*strength);
            }
            if(hot>0)wisp(body(d*.14,1.06,.19),offset(d*.31,.69,-.05),.22,EMBER,.49*hot,4,0x400b13);
            if(dark)continue;
            for(int j=0;j<(lite?3:10);j++){
                int n=j*61+d*19;double u=(rand(n)+time*(.049+.044*rand(n+4)))%1;
                Vec3 p=body(d*(.35+.32*u*rand(n+2)+.09*sin(.28*time+n)),.96+u*(.55+.48*rand(n+21))+.09*rand(n+1)+back,.11+.18*cos(n));
                fleck(p,offset(d*.024,.053+.064*rand(n+34),0),.012+.009*rand(n),RUBY,j%3!=0?EMBER:FLAME,.79*sin(PI*u)*strength);
            }
            if(hot>0)for(int i=0;i<6;i++){
                int n=i*12+d,side=d;
                DoubleFunction<Vec3> path=u->body(side*(.12+.68*u),1.11+(.94*rand(n)-.32)*u+.34*u*u,.16+.26*u*rand(n+8));
                double q=(.16+.84*sm(-1,5,t))*(.74+.26*rand(n+4));Vec3 start=path.apply(.68*q);
                fleck(start,path.apply(q).subtract(start),.03,RUBY,FLAME,hot*.83);
            }
        }
        if(!dark)glow(body(0,1.18,.21),.68,.68,RUBY,(.47*hot+.091*strength)*alpha,false);
    }
}
