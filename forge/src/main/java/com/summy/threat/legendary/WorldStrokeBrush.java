package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 射线、场域共用的深测笔触与基础材质回退。 */
abstract class WorldStrokeBrush {
    private final Vec3 eye, o, up, forward;
    private final double guard, pixel;
    private final VertexConsumer buf;
    final Matrix4f fallback;
    WorldStrokeBrush(Vec3 eye,Vec3 o,Vec3 up,Vec3 forward,double guard,double pixel,VertexConsumer buf,Matrix4f fallback) {
        this.eye=eye; this.o=o; this.up=up; this.forward=forward; this.guard=guard; this.pixel=pixel;
        this.buf=buf; this.fallback=fallback;
    }
    private void vertex(Vec3 p,int rgb,int alpha,float x,float y) {
        if(fallback==null) buf.vertex(p.x-eye.x,p.y-eye.y,p.z-eye.z).uv(x,y);
        else buf.vertex(fallback,(float)(p.x-o.x),(float)(p.y-o.y),(float)(p.z-o.z));
        buf.color(rgb>>16&255,rgb>>8&255,rgb&255,alpha).endVertex();
    }
    final void quad(Vec3 p,Vec3 q,Vec3 r,Vec3 s,int c,double gain,int kind) {
        if(gain<.003)return;
        int alpha=min(255,(int)round(gain*(fallback==null?127.5:255)));
        // 闪电材质开启剔除，斜扣、竖线和贴地环都按实际视点确定朝向。
        if (fallback!=null && kind>=10 && q.subtract(p).cross(r.subtract(p)).dot(eye.subtract(p))<0) {
            Vec3 swap=q; q=s; s=swap;
        }
        vertex(p,c,alpha,0,kind+.25f); vertex(q,c,alpha,0,kind+.75f);
        vertex(r,c,alpha,1,kind+.75f); vertex(s,c,alpha,1,kind+.25f);
    }
    // 时间编码进 UV 的整数部分，顶点阶段拆开，同批不同动作无需逐个刷新 uniform。
    final void timed(Vec3 p,Vec3 q,Vec3 r,Vec3 s,int color,double gain,int kind,double tick) {
        if(fallback!=null || gain<.003)return;
        float u=2*round((float)(tick*64));
        int a=min(255,(int)round(gain*127.5));
        vertex(p,color,a,u,kind+.25f);vertex(q,color,a,u,kind+.75f);
        vertex(r,color,a,u+1,kind+.75f);vertex(s,color,a,u+1,kind+.25f);
    }
    // 弧幕的两条侧边由相邻面共用。透明度仅从底边向上衰减，不能逐片重复细丝的横向亮芯。
    final void curtain(Vec3 left,Vec3 right,Vec3 topRight,Vec3 topLeft,int color,double a,double b) {
        if(fallback!=null || max(a,b)<.003)return;
        vertex(left,color,min(255,(int)round(a*127.5)),0,5.25f);
        vertex(right,color,min(255,(int)round(b*127.5)),0,5.75f);
        vertex(topRight,color,0,1,5.75f);
        vertex(topLeft,color,0,1,5.25f);
    }
    // 连续带：同一个折点的两侧共用端点亮度。基础材质反绕序时，颜色仍跟着原顶点。
    final void ribbon(Vec3 from,Vec3 left,Vec3 to,Vec3 right,int color,double start,double end) {
        if(max(start,end)<.003)return;
        double scale=fallback==null?127.5:255;
        int a=min(255,(int)round(start*scale)),b=min(255,(int)round(end*scale));
        Vec3 p=from.subtract(left),q=from.add(left),r=to.add(right),s=to.subtract(right);
        boolean reverse=fallback!=null && left.cross(r.subtract(p)).dot(eye.subtract(p))<0;
        vertex(p,color,a,0,10.25f); vertex(reverse?s:q,color,reverse?b:a,0,10.75f);
        vertex(r,color,b,1,10.75f); vertex(reverse?q:s,color,reverse?a:b,1,10.25f);
    }
    // 预览的屏幕笔刷换成带真实深度的相机朝向四边形。近平面只裁靠眼的一头。
    final void stroke(Vec3 p,Vec3 q,double width,int c,double gain,int kind) {
        if(gain<.003)return;
        double z=p.subtract(eye).dot(forward), h=q.subtract(eye).dot(forward);
        if(max(z,h)<.13)return;
        if(z<.13)p=p.lerp(q,(.13-z)/(h-z));
        if(h<.13)q=q.lerp(p,(.13-h)/(z-h));
        double d=max(.13,(z+h)*.5);
        double w=max(pixel*d,min(width,d*(2-1.966*guard)));
        Vec3 side=q.subtract(p).cross(eye.subtract(p));
        Vec3 y=side.lengthSqr()<1e-12?up:side.normalize();
        Vec3 x=forward.cross(y).normalize();
        if (x.dot(q.subtract(p))<0) x=x.scale(-1);
        Vec3 start=p.subtract(x.scale(.72*w)),end=q.add(x.scale(.72*w)),offset=y.scale(w);
        gain*=1-guard*(.12+.54*cut(.2,2.5,d));
        quad(start.subtract(offset),start.add(offset),end.add(offset),end.subtract(offset),c,gain,kind);
    }
}
