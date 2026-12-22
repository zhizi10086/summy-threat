package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import java.util.function.DoubleFunction;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.GuardFrame.*;
import static java.lang.Math.*;

/** 防护原稿的局部笔刷。暗底和加色面共顶点，避免转身时出现两层外壳。 */
final class GuardStrokes extends MotionBrush {
    static final int JADE=0x33a76a,LEAF=0x7ccb6b,SAGE=0xcdffac,LICHEN=0x1b5228,LIME=0xbff55e,
            TEAL=0x14c798,WATER=0x59ffcf,FOAM=0xc9fff0,SEAM=0xffdc7c,BRONZE=0xd98026,
            BLUE=0x298fff,AZURE=0x79c8f4,FROST=0xcbf7ff,RUBY=0xff540f,YELLOW=0xffdb75;
    private static final double[] FACE={.29,.34,.09,.15,.075,.18};
    private static final Vec3 Y=new Vec3(0,1,0);
    final boolean dark;
    final Vec3 xAxis,zAxis;
    final double sx,sy;
    GuardStrokes(MotionRenderer.Part p,VertexConsumer b,Matrix4f m,boolean dark){
        super(p,b,m);this.dark=dark;
        double yaw=f.owner instanceof LivingEntity e?toRadians(Mth.rotLerp(f.partial,e.yBodyRotO,e.yBodyRot)):0;
        if(p.kind==MotionRenderer.Kind.CROWN)yaw=atan2(o.x-f.eye.x,f.eye.z-o.z);
        xAxis=dir(yaw);zAxis=new Vec3(-sin(yaw),0,cos(yaw));
        sx=wide(f);sy=tall(f)/2.5;
    }
    Vec3 d(double x,double y,double z){return xAxis.scale(x).add(0,y,0).add(zAxis.scale(z));}
    Vec3 body(double x,double y,double z){return o.add(d(x*sx,y*sy,z*max(sx,f.r*.93)));}
    void draw(){
        switch(part.kind){
            case VEIL -> {mist(-1);mist(1);}
            case SCAR -> scar();
            case CROWN -> crown();
            case PLATE -> {for(int i=0;i<3;i++){plate(-1,i);plate(1,i);}}
            case MOUTH -> mouth();
            case INTAKE -> {
                long old=f.tag.getLong("previous");
                if(f.tag.contains("previous") && !late(f,old) && f.now-old<8)spirals(f.now-old,.29);
                spirals(t,1);
            }
            case PLUME -> rebirth();
            case COAL -> coal();
            case SPENT -> ember();
        }
    }
    private static double env(double v){return .12+.88*pow(max(0,sin(PI*v)),.64);}
    void line(DoubleFunction<Vec3> path,int steps,double w,int c,int k,double alpha){
        if(alpha<.004)return;
        int n=low?max(3,steps/3):lite?max(4,steps/2):steps;
        Vec3 a=path.apply(0);double g=.12;
        for(int i=1;i<=n;i++){
            double v=(double)i/n,e=env(v);Vec3 b=path.apply(v);
            silk(a,b,g*w,e*w,c,k,alpha*(.03+.97*g),alpha*(.03+.97*e));a=b;g=e;
        }
    }
    void edges(int c,int k,double w,double a,Vec3... v){
        for(int i=1;i<v.length;i++)silk(v[i-1],v[i],w,w,c,k,a,a);
    }
    void fleck(Vec3 a,Vec3 b,double w,int c,int k,double g){
        if(g<.007)return;
        silk(a,b,w*.15,w,c,k,g*.1,g);
        if(!lite)glow(b,w*3.45,w*3.45,c,.31*g,false);
        glow(b,w*1.35,w*1.35,k,.84*g,false);
    }
    // 帷幕沿肩后垂下，折动只取命中槽；击中与成功反施互不推断。
    Vec3 sheet(int sign,double v,double j,double fall,double exit,double pulse,double fold){
        return body(sign*(.57+.41*sm(0,.35,v)+.25*v+.195*j+.088*sin(7*v-t*.185+.78*j+sign)*v-.26*fold*sin(v*PI)),
                2.08+.085*j-(1.91-.29*sin(2.5*j+.95))*v*fall-.39*exit+.082*sin(4*j+t*.16)*v,
                -.29+.68*cos(1.83*j+.66)*sin(v*2.24)+.33*j+.10*sin(v*6-t*.19)+.15*pulse);
    }
    void mist(int s){
        double q=f.wind==0?1:sm(0,f.wind,t),age=fold(f),pulse=flash(age,6),fold=pulse*sin(.4+age*.8);
        double end=f.wind+(double)f.duration,exit=sm(end,end+6,t),fall=.08+.92*q;
        double g=(.21+.32*q+(active(f)?.31:0))*(1-exit);
        for(int j=0;j<(lite?2:7);j++){
            int n=89*j+477;double a=2.*j/(lite?1:6)-1,w=lite?.32:.42+.125*emberRand(n);
            DoubleFunction<Vec3> path=v->sheet(s,v,a,fall,exit,pulse,fold);
            Vec3 root=path.apply(0),tail=path.apply(1),side=d(w*s,0,w*(.44+a*.8)).scale(sx),top=side.scale(.6);
            timed(root.subtract(top),tail.subtract(side),tail.add(side),root.add(top),dark?0x041a19:j%2==0?JADE:LEAF,
                    g*(dark?.94:lite?.59:.193+.089*pulse),(dark?200:190)+j,t);
            if(dark)continue;
            line(path,19,.021+.013*emberRand(n+9),JADE,j%2==0?SAGE:LEAF,(lite?.9:j%2==0?.63:.25)*g);
            if(!lite)for(int i=0;i<4;i++){
                double v=(t*(.036+.014*emberRand(n+i))+emberRand(n+i*202))%1;
                fleck(path.apply(v),path.apply(v+.046),.012+.012*emberRand(n+7*i),LEAF,SAGE,sin(PI*v)*g*.77);
            }
        }
        if(dark)return;
        glow(sheet(s,.13,0,fall,exit,pulse,fold),.65,.65,LEAF,.31*g+.32*pulse,false);
        if(active(f))line(v->sheet(s,.06+v*.7,.15+.7*sin(v*PI),fall,exit,pulse,fold),15,.06,LEAF,SAGE,.32+.48*pulse);
        if(!lite)for(int j=0;j<21;j++){
            int n=j*311;double a=emberRand(n)*2-1,v=(t*.029+emberRand(n+1))%1;
            Vec3 b=sheet(s,v,a,fall,exit,pulse,fold).add(d(s*.39*v*emberRand(n+6),0,.19*emberRand(n+5)));
            if(j%3==0)shard(b,d(-.24*s,1,0),d(1,0,.34*s),.021,.051+.05*emberRand(n),g*sin(PI*v)*.86,JADE,LEAF,t*.21+j);
            else glow(b,.13+.34*emberRand(n+3),.38,JADE,g*.12*sin(v*PI),false);
        }
    }
    void scar(){
        double a=cut(2,8,t),step=sm(-.43,2.5,t);
        glow(o.add(0,.048,0),.83,.83,JADE,.56*a,true);
        for(int i=0;i<9;i++){
            int n=(int)(i*77.6);double angle=i*2.4+.11,w=.54+.19*emberRand(n),len=.45+.48*emberRand(n+31);
            DoubleFunction<Vec3> path=v->pt(w-.17*v+.03*v*v,angle+v*.44,.043+v*len*(.23+.77*step)+.09*t*(1-a));
            line(path,7,.054,JADE,i%2==1?LEAF:SAGE,a);
            shard(path.apply(.63),path.apply(1).subtract(path.apply(.4)),dir(angle-PI/2),.059,.25*step,a,JADE,LIME,n);
            if(!lite)fleck(path.apply(1),path.apply(1).add(.03,.14,0),.03,LEAF,SAGE,a);
        }
    }
    // 冠座只在水平面朝向观察者；变档时独立读取每根冠尖的生长或脱落时钟。
    Vec3 cap(double x,double y,double z){return o.add(0,tall(f)+.26+.028*sin(t*.18),0).add(d(x,y,z));}
    void crown(){
        int count=f.tag.getInt("points");
        if(!dark && count>0){base(-1);base(1);}
        for(int i=0;i<3;i++){
            String key="tip"+i;
            long when=f.tag.getLong(key);
            double age=!f.tag.contains(key)||late(f,when)?99:max(0,f.now-when);
            int s=i==0?0:i==1?-1:1;
            if(i<count)tip(s,i,age);
            else if(!dark && !lite && age<6)for(int j=0;j<17;j++){
                int n=j*51+i*91;double k=age/6;
                Vec3 a=cap(s*.405+.45*(emberRand(n)-.5)*(1+k),.012*s*s+emberRand(n+7)*.6-.39*k*k,.1+.3*emberRand(n+1));
                fleck(a,a.add(d(.011,-.08*k,0)),.022,LICHEN,LIME,.8*cut(.06,1,k));
            }
        }
    }
    void base(int s){
        DoubleFunction<Vec3> path=v->cap(s*v*.69,-.106+.147*v*v,.21-v*v*.28);
        line(path,13,.043,LEAF,LIME,.89);line(v->path.apply(v).add(0,.087,0),13,.014,JADE,SAGE,.64);
        shard(path.apply(.91),d(s*.83,1,-.2),d(.86,-s*.49,-.24),.037,.099,.86,JADE,LIME,t*.19);
    }
    interface Point { Vec3 at(double x,double y,double z); }
    void tip(int s,int i,double age){
        double rise=sm(-.52,2.72,age),pulse=flash(age,4.6),len=(i==0?.781:.535)*(.31+.69*rise),fade=.72+.23*rise;
        Point p=(x,y,z)->cap(s*.405+x+.146*s*y,.012*s*s+y*len,.28-.17*s*s-.085*y+z);
        Vec3 b=p.at(0,-.1,0),tip=p.at(0,1,0),m=p.at(0,.42,.105);
        for(int j=0;j<2;j++){
            int sign=j==0?-1:1;Vec3 edge=p.at(sign*.166,.42,0);
            if(dark){quad(b,edge,tip,tip,0x0f381f,.77,210);continue;}
            quad(m,edge,tip,tip,j==1?LICHEN:LEAF,.53*fade,5);quad(m,edge,b,b,j==1?LEAF:LIME,.26*fade,5);
            edges(LEAF,j==1?SAGE:LIME,.031,.82*fade,b,edge,tip);
            edges(LIME,SAGE,.017,.88,p.at(0,.14,.095),p.at(sign*.061,.42,.12),p.at(0,.79,.056));
            if(!lite)line(v->p.at(sign*(.08+.156*sin(PI*v))+.016*sin(t*.21+v*6),.22+v*.72,.002),11,.018,JADE,LIME,.31+.62*pulse);
        }
        if(dark)return;
        glow(m,.52,.52,LIME,.22+.29*pulse,false);glow(tip,.165,.165,LIME,.49+pulse*.3,false);
        if(!lite)for(int j=0;j<17;j++){
            int n=i*71+j*151;double v=(emberRand(n+8)+t*.048)%1;
            Vec3 a=p.at((emberRand(n)-.5)*(.4+.24*pulse),v,.056+.08*emberRand(n+1));
            fleck(a,a.add(d(.021*s,.024+.09*pulse,0)),.009+.016*emberRand(n+6),LEAF,LIME,(.4+.5*pulse)*sin(v*PI));
        }
    }
    // 六面前甲绕向两肋和背部。余量只控制金缝，不影响片数。
    void plate(int s,int j){
        double q=f.wind==0?1:sm(0,f.wind,t),end=f.wind+(double)f.duration,exit=sm(end,end+6,t),flash=glint(f);
        boolean on=active(f);
        double a=(.22+.41*q+(on?.37:0))*(1-exit),open=1-q+.7*exit;
        Point p=(x,y,z)->body(s*(.105+(.375+.18*j)*open+x*(1-j*.076)),1.79-j*.295+y-.028*j+.06*open*(1-j)-exit*.24,.519-.08*j+z+.103*open);
        Vec3 A=p.at(.005,-.13,.091),B=p.at(.33,.067,.102),C=p.at(.89,.232,-.226),E=p.at(.82,-.04,-.155),
                G=p.at(.49,-.178,.045),W=p.at(.211,-.31,.089),M=p.at(.428,-.056,.161);
        Vec3[] fins={A,B,C,E,G,W,A};
        for(int i=0;i<6;i++)quad(fins[i],fins[i+1],M,M,dark?0x03272f:i%2==1?TEAL:WATER,a*(dark?.69:FACE[i]),dark?210:5);
        Vec3 tail=p.at(.774,.128,-.70),heel=p.at(.693,-.057,-.744),back=p.at(.297,-.143,-.922),wing=p.at(.35,.075,-.944);
        flap(C,E,heel,tail,a);flap(tail,heel,back,wing,a);
        if(dark)return;
        edges(TEAL,on?SEAM:WATER,.022,a*.73,back,wing);
        edges(TEAL,WATER,.027,.78*a,fins);
        if(!low)edges(TEAL,FOAM,.017,.5*a,A,M,C);
        if(on){
            edges(BRONZE,SEAM,.039,.27+.35*clamp((end-t)/max(1,f.duration))+flash*.65,W,A,B);
            shard(p.at(.42,-.045,.176),d(s*.41,1,0),d(s,-.41,0),.039,.086,.81,TEAL,SEAM,0);
        }
        if(lite)return;
        glow(M,.47,.47,TEAL,.105*a+.37*flash,false);glow(A,.19,.19,SEAM,flash*.68,false);
        if(flash>0||exit>0)for(int i=0;i<8;i++){
            int n=21*j+i*719;double v=exit>0?exit:1-flash;
            Vec3 b=p.at(.16+.84*emberRand(n)+.35*v,(emberRand(n+37)-.46)*v,.12);
            fleck(b,b.add(d(.108*s,.06*(emberRand(n+823)-.5),.07)),.019,TEAL,SEAM,exit>0?a:flash);
        }
    }
    void flap(Vec3 a,Vec3 b,Vec3 c,Vec3 e,double g){
        quad(a,b,c,e,dark?0x042933:TEAL,g*(dark?.58:.14),dark?210:5);
        if(!dark){edges(TEAL,WATER,.024,g*.74,a,e);edges(TEAL,WATER,.018,g*.53,b,c);}
    }
    void mouth(){
        double glow=cut(4,8,intake(f));
        for(int s=-1;s<=1;s+=2){
            Vec3 a=body(s*.292,1.522,.624);
            edges(BLUE,AZURE,.032,.68+.22*glow,body(s*.199,1.728,.656),a,body(s*.199,1.316,.656));
            glow(a,.186,.186,BLUE,.31,false);shard(a,Y,xAxis,.043,.089,.89,BLUE,FROST,s);
        }
    }
    void spirals(double age,double weight){
        double run=sm(.54,6.96,age),rise=sm(-.32,1.82,age),len=.46+.54*sm(0,4.7,age);
        double fade=cut(3.92,7.37,age)*weight*(.92-.60*run)*(armored(f)?.78:1);
        for(int j=0;j<3 && fade>.003;j++){
            double az=TAU*j/3-.48+.43*rise,w=(1.81-.29*j)*(.43+.57*rise);
            Point path=(v,off,unused)->{
                double k=run+(1-run)*v,angle=az+2.67*k+off+.083*age,rad=w*pow(max(0,1-k),1.16);
                return body(rad*cos(angle),1.532+.63*rad*sin(angle),.485+.21*sin(k*PI)+.31*rad*cos(az+1.4));
            };
            line(v->path.at(v*len,0,0),23,.099,BLUE,AZURE,fade);
            if(!lite){
                line(v->path.at(v*len,.079,0),21,.026,BLUE,FROST,.69*fade);
                line(v->path.at(v*len,-.17,0),21,.031,BLUE,AZURE,.69*fade);
                for(int i=0;i<10;i++)glow(path.at(i*.085,0,0),.41,.41,BLUE,.047*fade,false);
            }
            glow(path.at(.75*len,0,0),.38,.38,BLUE,.39*fade,false);
            for(int i=0;i<(lite?6:27);i++){
                int n=71*j+i*259;double v=(emberRand(n)+age*.157)%1,off=(emberRand(n+4)-.5)*.52;
                Vec3 p=path.at(v,off,0);
                fleck(p,path.at(min(v+.065,1),off,0),.009+.028*emberRand(n+23),BLUE,FROST,sin(PI*v)*fade);
                if(i%6==1)shard(p,d(.5,1,0),d(1,-.5,0),.041,.092,fade,BLUE,FROST,n+age);
            }
        }
        Vec3 p=body(0,1.528,.66);double focus=sm(1,4.6,age)*cut(5,8,age)*weight;
        glow(p,.65,.65,BLUE,.37*focus,false);glow(p,.211,.211,FROST,.59*focus,false);glow(p,1.15,.049,AZURE,.7*focus,false);
    }
    // 原稿前八刻为展示留白。真实抗死当刻起算，保护时钟与十二刻火羽相互独立。
    void ember(){
        boolean on=(f.v.flags()&1)!=0;
        Vec3 chest=body(0,1.17,.59);
        glow(chest,.29,.29,RUBY,on?.42:.22,false);
        shard(chest.add(zAxis.scale(.03)),Y,xAxis,.051,on?.141:.095,on?.68:.49,RUBY,YELLOW,.54);
        for(int i=0;i<2;i++){
            int s=i*2-1;
            if(on)line(v->chest.add(d(s*(.055+.52*v),-.14+.12*v+.37*v*v,.1*sin(v*3)+.14)),9,.037,RUBY,YELLOW,.47);
            else {
                Vec3 tip=chest.add(d(.24*s,.036,.09));
                silk(chest.add(d(0,-.19,.087)),tip,.024,.039,RUBY,AMB,.4,.51);glow(tip,.094,.094,RUBY,.53,false);
            }
        }
    }
    void coal(){
        if(!lite)glow(o.add(0,.048,0),1.95,1.33,RUBY,.22*cut(7.5,20,t),true);
        for(int i=0;i<(lite?10:33);i++){
            int n=i*75+32;double life=9.6+10.4*emberRand(n+22),e=cut(life*.33,life,t);
            if(e<=.003)continue;
            Vec3 b=pt(.41+1.41*emberRand(n),2.4*i,.023);
            double y=.13+(.4+.54*emberRand(n+5))*(.34+.66*e);
            glow(b,.25+.36*emberRand(n+31),.27,RUBY,e*.52,true);
            Vec3 tip=b.add(-.23*(b.x-o.x),y,-.19*(b.z-o.z));
            if(fallback==null)tongue(b,tip,.085+.25*emberRand(n+2),RUBY,e*.78,n);
            else silk(b,tip,.072,.009,RUBY,YELLOW,e,.18*e);
            if(!lite){Vec3 p=b.add(0,.025+emberRand(n+66)*.59*t/life,0);fleck(p,p.add(.013,.084,0),.028,RUBY,YELLOW,e*.78);}
        }
    }
    void feather(int s,int j,double rise){
        double n=j/6.,tau=sm(2.55+.27*j,8.3+.42*j,t),w=(.31+.69*rise)*(1-.93*tau),amp=cut(6,12,t)*cut(.73,1,tau);
        if(amp<.003)return;
        DoubleFunction<Vec3> path=v->{
            double x=.04+.38*v+w*(.58+v*(1.31-.05*n+.29*sin(n*3.1))+.21*sin(v*PI));
            double y=-.58+.6*tau+.22*n+(.09+1.64*n)*v*v*w+.54*v*w-.13*sin(v*4.3+n*3.1)+.78*tau*v;
            return body(s*x,1.17+y,-.05+tau*.52-.43*v*w+.15*sin(v*3+n*2));
        };
        line(path,15,(.054+.025*n)*(.45+.55*w),RUBY,j%2==1?AMB:YELLOW,amp*.75);
        if(!lite)for(int i=1;i<7;i++){
            double m=i/7.,width=(.16+.13*w)*(1-.46*m);
            tongue(path.apply(m).add(0,-.17,0),path.apply(m+.136).add(d(s*.13,.21+width,0)),width,RUBY,amp*.67,177+j*7+i);
        }
        glow(path.apply(.5),.64,.38,RUBY,.15*amp,false);
        shard(path.apply(.89),path.apply(1).subtract(path.apply(.81)),up,.047,.117*w,amp,RUBY,YELLOW,j);
    }
    void rebirth(){
        double rise=sm(0,2.4,t);Vec3 chest=body(0,1.17,.59);
        for(int j=0;j<7;j++){feather(-1,j,rise);feather(1,j,rise);}
        for(int i=0;i<(lite?20:148);i++){
            int n=i*63+499;double a=2.39996*i,span=.78+1.55*emberRand(n+3),u=t/(8+emberRand(n)*4);
            if(u>=1)continue;
            DoubleFunction<Vec3> path=v->{
                double back=sm(.24,.96,v),q=span*(.26+.74*sm(-.08,.233,v))*(1-.93*back);
                Vec3 p=part.b.lerp(o,back).add(dir(a+v*1.24).scale(q)).add(0,.45+.53*emberRand(n+33)+sin(v*2.87)*(.39+1.67*emberRand(n+21)),0);
                return p.lerp(chest,sm(.62,1,v));
            };
            fleck(path.apply(max(0,u-.047)),path.apply(u),.009+.034*emberRand(n+72),RUBY,i%3==0?AMB:YELLOW,cut(.74,1,u));
        }
        if(!lite){double light=cut(.09,2.57,t)+.86*sm(3.3,7.54,t)*cut(7.54,11.8,t);
            glow(chest,.82,1.36,RED,.48*light,false);star(chest,1.34+.77*rise,YELLOW,.71*light);}
    }
}
