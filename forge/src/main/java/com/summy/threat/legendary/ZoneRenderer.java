package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.summy.threat.SummyThreat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import static java.lang.Math.*;
import static com.summy.threat.legendary.ControlFrame.*;

/** 每次施法一个快照；轮盘尾丝和下一片共存，四道浪各自决定起止。 */
final class ZoneRenderer {
    private static ShaderInstance light;
    private static final ArrayList<ZoneRenderer> frames = new ArrayList<>();
    static void register(RegisterShadersEvent event) {
        light = null;
        try {
            var id = ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,"zone_light");
            event.registerShader(new ShaderInstance(event.getResourceProvider(),id,DefaultVertexFormat.POSITION), s -> light=s);
        } catch (IOException ex) {
            SummyThreat.LOGGER.warn("场地流纹不可用，保留安全边和波前",ex);
        }
    }
    static boolean handles(ThreatVisualEntity e) {
        return e.category()==ThreatVisualEntity.LEGENDARY && e.role()==ThreatVisualEntity.PRIMARY && switch(e.visualId()) {
            case "collapsing_horizon","doom_clock","dragon_lair_pulse","decay_tide" -> true;
            default -> false;
        };
    }
    static boolean ready(){return light!=null && RayRenderer.inkReady();}
    static void begin(){frames.clear();}
    static boolean pending(){return !frames.isEmpty();}
    static boolean collect(ThreatVisualEntity e,RenderLevelStageEvent event,VfxViewport view){
        if(!ready() || !e.controlData().contains("start"))return false;
        double px=1.85/abs(event.getProjectionMatrix().m11())/Minecraft.getInstance().getMainRenderTarget().height;
        var frame=new ZoneRenderer(e,event.getCamera(),event.getPartialTick(),view,px);
        if(!frame.area.visible())return false;
        frames.add(frame);
        return true;
    }
    static void fallback(ThreatVisualEntity e,float partial,VertexConsumer buf,Matrix4f model){
        var f=new ZoneRenderer(e,Minecraft.getInstance().gameRenderer.getMainCamera(),partial,null,.001);
        f.lite=true;
        draw(f,buf,model);
    }
    static void strokes(VertexConsumer buf){
        for(var f:frames)draw(f,buf,null);
    }
    private static void draw(ZoneRenderer f,VertexConsumer buf,Matrix4f model){
        if(f.wheel || f.horizon)new ZoneStrokes(f,buf,model).draw();
        else new ZoneWaves(f,buf,model).draw();
    }
    final ThreatVisualEntity entity;
    final CompoundTag data;
    final Vec3 o,eye,up,look;
    final VfxViewport.Rect area;
    final boolean horizon,wheel,dragon;
    final double px,t,r,axis,w,d,step,h,exit,safe,ready,flow,dist;
    boolean lite;
    double cap=1;
    record Slice(int index,double axis,double age,double power,double charge) {}
    final ArrayList<Slice> slices=new ArrayList<>(2);

    private ZoneRenderer(ThreatVisualEntity e,Camera cam,float partial,VfxViewport view,double pixel){
        entity=e; data=e.controlData(); px=pixel;
        o=e.position();eye=cam.getPosition();up=new Vec3(cam.getUpVector());look=new Vec3(cam.getLookVector());
        horizon=e.visualId().equals("collapsing_horizon");wheel=e.visualId().equals("doom_clock");
        dragon=e.visualId().equals("dragon_lair_pulse");
        w=max(1,data.getInt("wind"));d=max(1,data.getInt("duration"));step=max(1,data.getInt("interval"));
        r=max(.01,data.getDouble("outer"));axis=data.getDouble("axis");
        double bounds=max(r+1,dragon?8:4);
        area=view==null?VfxViewport.Rect.FULL:view.box(o.add(0,1,0),bounds,wheel?10:2.5,bounds);
        dist=eye.distanceTo(o);
        t=e.phase()==ThreatVisualEntity.FADING?w+d+e.fadeElapsed(partial):max(0,e.level().getGameTime()-data.getLong("start")+(double)partial);
        h=t-w;exit=h-d;
        double from=data.getDouble("from");
        safe=from-(from-data.getDouble("to"))*max(0,min(h,d-1))/d;
        ready=sm(0,1.7,t)*cut(7.5,10,exit);
        flow=sm(.07,.62,t/w)*(.63+.37*sm(-2,4,h))*cut(0,6,exit);
        if(wheel)for(int i=0;i<4;i++){
            double a=h-i*step;
            if((i>0 && a<4-step) || a*DoomClockAction.RATE>=8.5)continue;
            var cue=DoomClockAction.visualCue((int)t,(int)w,(int)step);
            slices.add(new Slice(i,axis+i*PI/2,a,a>=4?0:cue.intensity(),i>0 && a<0?sm(4,6.55,a+step):1));
        }
    }
    private static void set(String key,double x){light.safeGetUniform(key).set((float)x);}
    static void surfaces(Minecraft mc,BufferBuilder buf,int depth,Matrix4f clip){
        if(frames.isEmpty())return;
        frames.sort(Comparator.comparingDouble(f->f.dist));
        RenderSystem.setShader(()->light);
        light.setSampler("DepthSampler",depth);
        light.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
        var scene=mc.getMainRenderTarget();
        light.safeGetUniform("size").set((float)scene.width,(float)scene.height);
        int n=0;
        for(var f:frames){
            f.lite=n++>=2 || f.dist>42 || mc.options.particles().get()==ParticleStatus.MINIMAL;
            f.cap=frames.size()>1?.72:1;
            if(!f.horizon && !f.wheel)continue;
            Vec3 c=f.o.subtract(f.eye);
            light.safeGetUniform("center").set((float)c.x,(float)c.y,(float)c.z);
            set("kind",f.horizon?0:1);set("age",f.t);set("outer",f.r);set("inner",f.safe);
            set("lite",f.lite?1:0);set("guard",c.horizontalDistance()<f.r && abs(c.y)<3?1:0);
            double gain=f.cap*(mc.level.isDay()?1.13:1);
            if(f.horizon){
                set("wind",-.023*f.t);set("drawSafe",sm(0,.405,f.t/f.w));set("drawOuter",sm(.065,.605,f.t/f.w));
                set("seal",sm(-min(5,.3*f.w),0,f.h));set("releaseArc",sm(0,8.7,f.exit));set("drain",sm(0,6,f.exit));
                set("flow",f.flow);set("locked",f.h>=0 && f.exit<0?1:0);set("gain",gain*f.ready);
                RayRenderer.quad(buf,f.area);
            }else for(var s:f.slices){
                double a=s.age*DoomClockAction.RATE;
                set("angle",s.axis);set("start",a);set("level",s.power);set("chargeIn",s.charge);
                set("front",s.age<0?0:DoomClockAction.front(s.age));set("ease",s.age>=4 || s.index==3 && s.age>=0?0:1);
                set("gain",gain*sm(-1,4,f.t)*cut(5.25,8.5,a));
                RayRenderer.quad(buf,f.area);
            }
        }
    }
}
