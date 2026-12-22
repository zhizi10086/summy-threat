package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import static com.summy.threat.legendary.ThreatVisualEntity.*;
import static java.lang.Math.*;

/** 引力和声场共用深度与笔刷。每个人、每一条线、每一个落点独立裁剪与降档。 */
final class WaveRenderer {
    static final List<Part> frames=new ArrayList<>();
    enum Kind { PULSE, PULL, LIFT, CROWN, ROAR, GUARD, STACKS, BURST, HIT, SLOW, CASTER, LISTENER, POINT, ECHO }
    static boolean handles(ThreatVisualEntity v) {
        int role=v.role();
        return switch(v.visualId()) {
            case "gravity_pulse" -> v.category()==LEADER && (role==PRIMARY || role==BEAM);
            case "reverse_gravity","dragonfall_edict","echo_sentence" -> v.category()==LEGENDARY && role==PRIMARY;
            case "dominion_roar" -> v.category()==BOSS && (role==PRIMARY || role==AURA);
            case "deepdark_resonance" -> v.category()==BOSS && (role==GROUND_RING || role==AURA);
            default -> false;
        };
    }
    static boolean pending(){return !frames.isEmpty();}
    static void begin(){frames.clear();}
    static boolean collect(ThreatVisualEntity v,RenderLevelStageEvent event,VfxViewport view){
        if(!RayRenderer.inkReady())return false;
        var mc=Minecraft.getInstance();
        double pixel=1.85/abs(event.getProjectionMatrix().m11())/mc.getMainRenderTarget().height;
        int before=frames.size();
        new WaveRenderer(v,event.getCamera(),event.getPartialTick(),view,pixel).assemble(frames);
        return frames.size()!=before;
    }
    static boolean hasCrown(){return frames.stream().anyMatch(p->p.kind==Kind.CROWN);}
    static void strokes(VertexConsumer buffer,Minecraft mc,boolean crown){
        frames.sort(Comparator.comparingDouble(p->p.distance));
        int n=mc.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL?6:0;
        for(var p:frames){
            p.quality=n>=6 || p.distance>48?2:n>=3 || p.distance>30?1:0;
            if (crown == (RayRenderer.crownReady() && p.kind==Kind.CROWN)) new WaveStrokes(p,buffer,null).draw();
            n++;
        }
    }
    static void fallback(ThreatVisualEntity v,float partial,VertexConsumer buffer,Matrix4f model){
        var parts=new ArrayList<Part>();
        new WaveRenderer(v,Minecraft.getInstance().gameRenderer.getMainCamera(),partial,null,.001).assemble(parts);
        for(var p:parts){p.quality=2;new WaveStrokes(p,buffer,model).draw();}
    }
    final ThreatVisualEntity v;
    final Vec3 eye,up,right,forward,anchor;
    final double pixel,t,now,r;
    final int wind,duration;
    final CompoundTag tag;
    final float partial;
    final VfxViewport view;
    final Entity owner;
    final boolean fading,warning;
    record Site(Vec3 feet,double height,int id) {}
    static final class Part {
        final WaveRenderer f;
        final Kind kind;
        final Vec3 a,b;
        final double age,distance;
        final int index;
        int quality;
        Part(WaveRenderer f,Kind kind,Vec3 a,Vec3 b,double age,int index){
            this.f=f;this.kind=kind;this.a=a;this.b=b;this.age=age;this.index=index;
            Vec3 span=b.subtract(a);
            distance=f.eye.distanceTo(a.add(span.scale(ControlFrame.clamp(f.eye.subtract(a).dot(span)/max(.0001,span.lengthSqr())))));
        }
    }
    private WaveRenderer(ThreatVisualEntity v,Camera camera,float partial,VfxViewport view,double pixel){
        this.v=v;this.partial=partial;this.view=view;this.pixel=pixel;
        eye=camera.getPosition();forward=new Vec3(camera.getLookVector());up=new Vec3(camera.getUpVector());
        right=forward.cross(up).normalize();anchor=v.getPosition(partial);tag=v.controlData();
        owner=v.level().getEntity(tag.getInt("owner"));
        wind=tag.getInt("wind");duration=tag.getInt("duration");r=max(.01,v.radius());
        now=v.level().getGameTime()+(double)partial;t=now-tag.getLong("start");
        fading=v.phase()==FADING;warning=v.phase()==WARNING;
    }
    private void add(List<Part> out,Kind kind,Vec3 a,Vec3 b,double age,double size,double height,int index){
        Vec3 half=b.subtract(a).scale(.5);
        if(view!=null && !view.box(a.add(half),abs(half.x)+size,abs(half.y)+height,abs(half.z)+size).visible())return;
        out.add(new Part(this,kind,a,b,age,index));
    }
    private void at(List<Part> out,Kind kind,Vec3 a,double age,double size){add(out,kind,a,a,age,size,4,0);}
    private void crown(List<Part> out,Site site,double h){
        double height=max(4.4,site.height+1);
        add(out,Kind.CROWN,site.feet,site.feet.add(0,height,0),h,2.65,1,site.id);
    }
    private void assemble(List<Part> out){
        if(!tag.contains("start"))return;
        Vec3 feet=owner==null?anchor:owner.getPosition(partial);
        double h=t-wind;
        if(fading && v.category()!=LEGENDARY)return;
        switch(v.visualId()){
            case "gravity_pulse" -> {
                if(v.role()==BEAM){
                    var target=v.level().getEntity(tag.getInt("victim"));
                    if(t>=duration || target==null || !target.isAlive() || owner==null || !owner.isAlive())return;
                    add(out,Kind.PULL,target.getPosition(partial).add(0,target.getBbHeight()*.5,0),
                            feet.add(0,owner.getBbHeight()*.5,0),max(0,t),.8,.8,target.getId());
                }else if(warning || h<4.6)at(out,Kind.PULSE,warning?feet:v.position(),h,r+1);
            }
            case "reverse_gravity" -> {
                if(h<duration+6)add(out,Kind.LIFT,v.position(),v.position().add(0,5,0),h,r*1.18+1,5,0);
            }
            case "dragonfall_edict" -> {
                if(fading){
                    if(h>=duration+6)return;
                    for(Tag entry:tag.getList("crowns",Tag.TAG_COMPOUND)){
                        var n=(CompoundTag)entry;
                        crown(out,new Site(EchoSentenceAction.echoPosition(n),n.getFloat("height"),n.getInt("id")),h);
                    }
                }else for(int id:v.targetIds()){
                    var e=v.level().getEntity(id);
                    if(e!=null && e.isAlive())crown(out,new Site(e.getPosition(partial),e.getBbHeight(),id),h);
                }
            }
            case "dominion_roar" -> {
                if(v.role()==AURA){if(t<0 && duration>0)at(out,Kind.GUARD,feet,-t,r+2);}
                else if(warning || h<8)at(out,Kind.ROAR,warning?anchor:v.position(),h,r+1);
            }
            case "deepdark_resonance" -> {
                if(v.phase()==IMPACT){
                    if(t<duration)at(out,v.role()==AURA?Kind.HIT:Kind.BURST,v.role()==AURA?feet:v.position(),max(t,0),r+2);
                }else if(tag.contains("hits"))at(out,Kind.STACKS,feet,0,2);
                else if(t<0 && duration>0)at(out,v.role()==AURA?Kind.GUARD:Kind.SLOW,v.role()==AURA?feet:anchor,-t,r+2);
            }
            case "echo_sentence" -> {
                if(!fading && h<duration+5)add(out,Kind.CASTER,feet,feet,h,owner==null?3:min(7,max(3,owner.getBbWidth()*2.6)),7,0);
                if(!fading && h<duration)for(int id:v.targetIds()){
                    var e=v.level().getEntity(id);if(e!=null && e.isAlive())at(out,Kind.LISTENER,e.getPosition(partial),h,.75);
                }
                // 已确认的爆波可以超过登记窗甚至代理的正常结束点，绝不从淡出时重新计时。
                for(Tag entry:v.echoes()){
                    var n=(CompoundTag)entry;double age=now-n.getLong("tick");
                    boolean hit=n.getBoolean("impact");
                    if(hit?age<8:!fading)at(out,hit?Kind.ECHO:Kind.POINT,EchoSentenceAction.echoPosition(n),age,r+.65);
                }
            }
        }
    }
}
