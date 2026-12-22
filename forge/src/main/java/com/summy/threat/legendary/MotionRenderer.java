package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.summy.threat.SummyThreat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ThreatVisualEntity.*;
import static java.lang.Math.*;

/** 点名、离场、落点、体裂和固定圈分别裁剪。只允许跟身部件读取演员插值。 */
final class MotionRenderer {
    static final List<Part> frames=new ArrayList<>();
    enum Kind { MARK, EXIT, ARRIVE, DASH, BODY, REVENGE, ARMOR, RING,
        GALE, HALO, SKY, HEAD, WARN, PRESS, FEAR, HEART,
        AID, SOUL, FOLD, REVEAL, FURY, RESULT,
        VEIL, SCAR, CROWN, PLATE, MOUTH, INTAKE, PLUME, COAL, SPENT;
        boolean status(){return ordinal()>=AID.ordinal() && ordinal()<=RESULT.ordinal();}
        boolean defense(){return ordinal()>=VEIL.ordinal();}
        boolean dragon(){return switch(this){case GALE,HALO,SKY,HEAD,WARN,PRESS,FEAR,HEART -> true;default -> false;};}
    }
    private static ShaderInstance light;
    static void register(RegisterShadersEvent event) {
        GuardFrame.register(event);
        light=null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.fromNamespaceAndPath(
                    SummyThreat.MOD_ID,"motion_light"),DefaultVertexFormat.POSITION),s->light=s);
        } catch(IOException e) {SummyThreat.LOGGER.warn("受光不可用，保留动作本体",e);}
    }
    // 五项沿用预览的局部受光。只取最近四个有效光源，覆盖区域合并，一帧最多一次提交。
    static void surfaces(Minecraft mc,BufferBuilder b,int depth,Matrix4f clip){
        if(light==null || frames.isEmpty())return;
        frames.sort(Comparator.comparingDouble(p->p.distance));
        int k=0;
        var rect=VfxViewport.Rect.EMPTY;
        for(var p:frames){
            if(k>=4 || p.distance>36)break;
            var f=p.f;double u=ControlFrame.clamp(f.t/max(1,f.wind));
            double gain=f.fired?1.9*ControlFrame.cut(.15,4.2,f.h):switch(p.kind){
                case ARRIVE -> .36+.85*ControlFrame.cut(.1,3,f.t-f.wind);
                case ARMOR -> f.t>=f.duration?0:.1*f.v.flags()+.58*ControlFrame.cut(0,2.6,f.now-f.tag.getLong("last"));
                case REVENGE,RING -> .38*u*u;
                default -> 0;
            };
            if(p.kind.status())gain=p.result!=null?p.result.gain():p.status.gain(p.kind);
            if(p.kind.defense())gain=GuardFrame.gain(p);
            if(p.kind.dragon())gain=DragonFrame.gain(p);
            if(gain<.01 || p.kind==Kind.BODY || p.kind==Kind.EXIT)continue;
            Vec3 world=p.kind.defense()?GuardFrame.light(p):p.a;
            if(p.kind==Kind.DASH)world=f.tag.contains("wallX")?f.impactPoint(p):new Vec3(p.b.x,f.tag.getDouble("foot"),p.b.z);
            double reach=p.kind==Kind.REVENGE?6:p.kind==Kind.RING?min(f.r,9):3.8;
            if(p.kind.status()){
                reach=p.kind==Kind.AID?1.7:p.kind==Kind.FURY?1.85:3.4;
                if(p.result!=null){world=p.result.light();reach=1.25;}
                else world=p.status.light(p);
            }
            if(p.kind.dragon()){
                reach=p.kind==Kind.HEART?8.9:6;
                if(p.kind==Kind.GALE)world=world.add(0,.86,0);
            }
            var box=f.view.box(world,reach,reach+1,reach);
            if(!box.visible())continue;
            Vec3 a=world.subtract(f.eye);int color=p.kind==Kind.ARRIVE?0x89cfff:p.kind==Kind.REVENGE?0xff4b31:p.kind==Kind.RING?0xff9324:0xffba35;
            if(p.kind.status())color=p.kind==Kind.AID?0xd07aff:p.kind==Kind.FURY?0xff492f:0x5aa4ff;
            if(p.result!=null)color=p.result.color();
            if(p.kind.defense())color=GuardFrame.color(p);
            if(p.kind.dragon())color=p.kind==Kind.HEAD?0x8f5cff:p.kind==Kind.HEART?0xa24dff:0xb76cff;
            light.safeGetUniform("Point"+k).set((float)a.x,(float)a.y,(float)a.z,(float)gain);
            light.safeGetUniform("Tint"+k++).set((color>>16)/255f,((color>>8)&255)/255f,(color&255)/255f,(float)reach);
            rect=rect.union(box);
        }
        if(k==0)return;
        while(k<4)light.safeGetUniform("Point"+k++).set(0f,0f,0f,0f);
        var scene=mc.getMainRenderTarget();
        RenderSystem.setShader(()->light);
        light.setSampler("DepthSampler",depth);
        light.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
        light.safeGetUniform("size").set((float)scene.width,(float)scene.height);
        RayRenderer.quad(b,rect);
    }
    static boolean handles(ThreatVisualEntity v) {
        if(GuardFrame.handles(v))return true;
        if(v.category()==BOSS && v.visualId().equals("dragonheart_ignition"))return v.role()==AURA;
        if(v.category()==LEGENDARY && v.visualId().equals("frightful_presence"))return v.role()==PRIMARY || v.role()==MARKER;
        if(v.role()!=PRIMARY)return false;
        return switch(v.visualId()) {
            case "mirror_step","legendary_riposte" -> v.category()==LEGENDARY;
            case "iron_guard","phase_lunge" -> v.category()==LEADER;
            case "wing_gale","sundering_ring" -> v.category()==BOSS;
            default -> false;
        };
    }
    static boolean pending(){return !frames.isEmpty();}
    static void begin(){frames.clear();GuardFrame.begin();}
    static boolean collect(ThreatVisualEntity v,RenderLevelStageEvent event,VfxViewport view){
        if(!RayRenderer.inkReady() || !v.controlData().contains("start"))return false;
        double pixel=1.85/abs(event.getProjectionMatrix().m11())/Minecraft.getInstance().getMainRenderTarget().height;
        int before=frames.size();
        new MotionRenderer(v,event.getCamera(),event.getPartialTick(),view,pixel).assemble(frames);
        return frames.size()!=before;
    }
    static void prepare(Minecraft mc){
        if(light==null)frames.sort(Comparator.comparingDouble(p->p.distance));
        int n=mc.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL?7:0;
        for(var p:frames){
            p.quality=n>=7 || p.distance>44?2:n>=4 || p.distance>27?1:0;

            n++;
        }
    }
    static void strokes(VertexConsumer buffer,Minecraft mc){
        for(var p:frames)draw(p,buffer,null);
    }
    static void fallback(ThreatVisualEntity v,float partial,VertexConsumer buffer,Matrix4f matrix){
        if(!v.controlData().contains("start"))return;
        var parts=new ArrayList<Part>();
        new MotionRenderer(v,Minecraft.getInstance().gameRenderer.getMainCamera(),partial,null,.001).assemble(parts);
        for(var p:parts){p.quality=2;draw(p,buffer,matrix);}
    }
    private static void draw(Part p,VertexConsumer buffer,Matrix4f matrix){
        if(p.kind.status())TlStrokes.brush(p,buffer,matrix,false).draw();
        else if(p.kind.defense())new GuardStrokes(p,buffer,matrix,false).draw();
        else if(p.kind.dragon())new DragonStrokes(p,buffer,matrix).draw();
        else new MotionStrokes(p,buffer,matrix).draw();
    }
    static final class Part {
        final MotionRenderer f;
        final Kind kind;
        final Vec3 a,b;
        final double distance;
        Entity subject;
        TlVisuals.Paint status;
        TlResults.Pose result;
        int quality;
        Part(MotionRenderer f,Kind kind,Vec3 a,Vec3 b){
            this.f=f;this.kind=kind;this.a=a;this.b=b;
            Vec3 d=b.subtract(a);
            distance=f.eye.distanceTo(a.add(d.scale(ControlFrame.clamp(f.eye.subtract(a).dot(d)/max(.0001,d.lengthSqr())))));
        }
    }
    final ThreatVisualEntity v;
    final Vec3 eye,up,right,forward,anchor;
    final double pixel,t,now,r,h,height,width;
    final int wind,duration;
    final CompoundTag tag;
    final VfxViewport view;
    final Entity owner;
    final boolean fired;
    final float partial;
    // TL 状态只有本地观察快照，不创建额外的跟随实体。共用光源、视锥和笔刷预算。
    MotionRenderer(Camera camera,float partial,VfxViewport view,double pixel,TlVisuals.Paint paint){
        this.partial=partial;this.view=view;this.pixel=pixel;
        eye=camera.getPosition();forward=new Vec3(camera.getLookVector());up=new Vec3(camera.getUpVector());
        right=forward.cross(up).normalize();anchor=eye;
        v=null;owner=null;tag=null;wind=duration=0;fired=false;
        t=now=paint.age();h=-1;r=width=paint.width();height=paint.height();
    }
    private MotionRenderer(ThreatVisualEntity v,Camera camera,float partial,VfxViewport view,double pixel){
        this.v=v;this.partial=partial;this.view=view;this.pixel=pixel;
        eye=camera.getPosition();forward=new Vec3(camera.getLookVector());up=new Vec3(camera.getUpVector());
        right=forward.cross(up).normalize();anchor=v.getPosition(partial);tag=v.controlData();
        owner=v.level().getEntity(tag.getInt("owner"));
        height=owner==null?1.95:max(.6,min(5,owner.getBbHeight()));
        width=owner==null?.6:max(.6,min(4,owner.getBbWidth()));
        wind=tag.getInt("wind");duration=tag.getInt("duration");
        r=max(.01,tag.contains("outer")?tag.getFloat("outer"):v.radius());
        now=v.level().getGameTime()+(double)partial;t=max(0,now-tag.getLong("start"));
        // 不用过期推断命中。铁壁到期和突进中断都没有结算快照。
        fired=v.phase()==IMPACT || v.phase()==FADING && switch(v.visualId()) {
            case "iron_guard" -> v.flags()==3;
            case "phase_lunge" -> tag.contains("foot");
            default -> v.progress()>=1;
        };
        h=fired?max(0,t-wind-(tag.contains("outer")?duration:0)):-1;
    }
    void add(List<Part> out,Kind k,Vec3 a,Vec3 b,double size){
        Vec3 half=b.subtract(a).scale(.5);
        if(view==null || view.box(a.add(half),abs(half.x)+size,abs(half.y)+height+2,abs(half.z)+size).visible())
            out.add(new Part(this,k,a,b));
    }
    void at(List<Part> out,Kind k,Vec3 a,double size){add(out,k,a,a,size);}
    Vec3 impactPoint(Part p){
        if(tag.contains("wallX"))return new Vec3(tag.getDouble("wallX"),tag.getDouble("wallY"),tag.getDouble("wallZ"));
        return new Vec3(p.b.x,tag.getDouble("foot")+(tag.getBoolean("wall")?.93:.28),p.b.z);
    }
    private void assemble(List<Part> out){
        var o=new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));
        var end=new Vec3(tag.getDouble("dx"),tag.getDouble("dy"),tag.getDouble("dz"));
        if(GuardFrame.assemble(this,out,o))return;
        if(DragonFrame.assemble(this,out,o))return;
        if(h>=9)return;
        if(v.phase()==FADING && !fired && !v.visualId().equals("iron_guard"))return;
        switch(v.visualId()) {
            case "mirror_step" -> {
                if(v.phase()==WARNING){
                    Entity target=v.level().getEntity(tag.getInt("victim"));
                    at(out,Kind.MARK,target==null?anchor:target.getPosition(partial),1.9);
                }else if(tag.contains("dx")){
                    if(t-wind<7.5 && o.distanceToSqr(end)>.0001)at(out,Kind.EXIT,o,3.6);
                    at(out,Kind.ARRIVE,end,max(3.3,r+.65));
                }
            }
            case "phase_lunge" -> add(out,Kind.DASH,o,end,2.6);
            case "legendary_riposte" -> {
                at(out,Kind.REVENGE,o,r+1);
                if(h<3.8 && owner!=null)at(out,Kind.BODY,owner.getPosition(partial),width+1);
            }
            case "iron_guard" -> {
                if(fired || t<duration+7)at(out,Kind.ARMOR,fired?o:owner!=null?owner.getPosition(partial):anchor,
                        fired?r+1:width+1.8);
            }
            case "sundering_ring" -> at(out,Kind.RING,o,r+.8);
        }
    }
}
