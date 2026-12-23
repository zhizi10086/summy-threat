package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.summy.threat.SummyThreat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** 地表按场次裁剪。震荡整路一次提交，另三种技能共用原稿的分色遮罩、岩面及尘层。 */
final class GroundRenderer {
    private static final ArrayList<GroundFrame> frames=new ArrayList<>();
    private static final ResourceLocation[] masks={texture("field_noise"),texture("fracture_0"),texture("fracture_1"),texture("fracture_2"),texture("fracture_3")};
    private static ShaderInstance light, rock;
    private GroundRenderer() {}
    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,"textures/effect/"+name+".png");
    }
    static void register(RegisterShadersEvent event) {
        GroundTerrain.clear();
        light=rock=null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.fromNamespaceAndPath(
                    SummyThreat.MOD_ID,"ground_light"),DefaultVertexFormat.POSITION),s->light=s);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.fromNamespaceAndPath(
                    SummyThreat.MOD_ID,"ground_rock"),DefaultVertexFormat.POSITION_TEX_COLOR),s->rock=s);
        } catch(IOException e) {SummyThreat.LOGGER.warn("地裂材质不可用，保留基础提示",e);}
    }
    static boolean handles(ThreatVisualEntity v) {
        if(v.role()==ThreatVisualEntity.MARKER)return v.category()==ThreatVisualEntity.BOSS && "skull_barrage".equals(v.visualId());
        return v.role()==ThreatVisualEntity.PRIMARY && switch(v.visualId()) {
            case "lair_breach" -> v.category()==ThreatVisualEntity.LEGENDARY;
            case "death_burst" -> v.category()==ThreatVisualEntity.TL;
            case "shock" -> v.category()==ThreatVisualEntity.EXIMUS;
            case "tectonic_rupture","collapse_field" -> v.category()==ThreatVisualEntity.LEADER;
            case "collapse_mark" -> v.category()==ThreatVisualEntity.BOSS;
            default -> false;
        };
    }
    static int points(ThreatVisualEntity v) {return "lair_breach".equals(v.visualId())?4:1;}
    // 只在静默验收端统计真实的顶面提交；屏幕尘浪不重复计为一条路径。
    private static final boolean CHECK=Boolean.getBoolean("summy_threat.jadevfxcheck");
    private static int devTopDraws;
    static void begin() {frames.clear();if(CHECK)devTopDraws=0;}
    static boolean pending() {return !frames.isEmpty();}
    static boolean ready() {return light!=null && RayRenderer.inkReady();}
    static boolean collect(ThreatVisualEntity v, RenderLevelStageEvent event,VfxViewport view) {
        if(!ready() || !v.controlData().contains("start"))return false;
        double pixel=1.85/Math.abs(event.getProjectionMatrix().m11())/Minecraft.getInstance().getMainRenderTarget().height;
        int before=frames.size();
        for(int i=0;i<points(v);i++) {
            var a=new GroundFrame(v,event.getCamera(),event.getPartialTick(),view,pixel,i);
            if(a.fade>0 && a.area.visible())frames.add(a);
        }
        return before!=frames.size();
    }
    private static void param(String key,double x,double y,double z,double w) {
        light.safeGetUniform(key).set((float)x,(float)y,(float)z,(float)w);
    }
    static void surfaces(Minecraft mc,BufferBuilder b,int depth,Matrix4f clip,float lens) {
        if(!pending())return;
        var scene=mc.getMainRenderTarget();
        RenderSystem.setShader(()->light);
        light.setSampler("DepthSampler",depth);
        light.safeGetUniform("GroundClip").set(clip);
        light.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
        light.safeGetUniform("size").set((float)scene.width,(float)scene.height);
        frames.sort(Comparator.comparingDouble(a->a.distance));
        boolean low=mc.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL;
        int n=0;
        for(var a:frames) {
            a.quality=low || n>=6 || a.distance>48?2:n>=3 || a.distance>30?1:0;
            n++;
            // 远场优先省略局部受光，保留计时笔触。
            if(a.type==5 && (a.quality==2 || a.age>=7))continue;
            light.setSampler("grain",mc.getTextureManager().getTexture(masks[a.type>3?0:a.type+1]).getId());
            var p=a.o.subtract(a.eye);
            light.safeGetUniform("origin").set((float)p.x,(float)p.y,(float)p.z);
            light.safeGetUniform("drift").set((float)a.axis.x,0F,(float)a.axis.z);
            param("Shape",a.radius,a.count,a.type==3?a.interval:a.step*1.3/a.radius,a.charge);
            param("Scene",a.guard,lens,(a.type==3?a.next:a.guard==1)?1:0,a.index);
            param("Mode",a.type,a.t>=a.charge?1:0,a.interval<6?1:0,a.type<0?a.quality:a.quality==2?1:0);
            if(a.type<0) {
                param("Time",a.t,a.wind,a.charge,a.prep*20+Math.max(0,a.age));
                param("Heat",a.interval,a.duration,a.fade,0);
            } else {
                param("Time",a.t,a.age,a.rem,1-a.fade);
                param("Heat",a.flash,a.danger?1:0,a.pulse?1:0,a.prep);
            }
            // 地纹只铺在露出的顶面，场景深度负责遮挡。震荡的烟柱、受光仍只走一次屏幕通道。
            if(a.type<=2) {
                light.safeGetUniform("OnTop").set(1F);
                b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
                for(var face:a.terrain().tops) {
                    if(a.eye.y<=face.y())continue;
                    double y=face.y()-a.eye.y, x=face.x()-a.eye.x,z=face.z()-a.eye.z;
                    double x1=face.endX()-a.eye.x,z1=face.endZ()-a.eye.z;
                    b.vertex(x,y,z).endVertex();b.vertex(x,y,z1).endVertex();
                    b.vertex(x1,y,z1).endVertex();b.vertex(x1,y,z).endVertex();
                }
                var mesh=b.endOrDiscardIfEmpty();
                if(mesh!=null) {
                    RenderSystem.enableDepthTest();
                    try { BufferUploader.drawWithShader(mesh);if(CHECK)devTopDraws++; }
                    finally { RenderSystem.disableDepthTest(); }
                }
            }
            if(a.type<0 || a.type>=3) {
                light.safeGetUniform("OnTop").set(0F);
                RayRenderer.quad(b,a.area);
            }
        }
    }
    static void strokes(BufferBuilder b) {
        for(var a:frames)draw(a,b,null);
    }
    static void draw(GroundFrame a,VertexConsumer b,Matrix4f fallback) {
        if(a.fade<=0)return;
        if(a.type>=4)new BurstStrokes(a,b,fallback).draw();
        else new GroundStrokes(a,b,fallback).draw();
    }
    static void burstSmoke(BufferBuilder b,Matrix4f clip) {
        debris(b,clip,true,true);
    }
    static void rocks(BufferBuilder b,Matrix4f clip) {
        debris(b,clip,false,false);
        debris(b,clip,false,true);
        frames.clear();
    }
    private static void debris(BufferBuilder b,Matrix4f clip,boolean burst,boolean dust) {
        if(rock==null)return;
        boolean started=false;
        for(var a:frames) {
            if(a.type<0 || (a.type>=4)!=burst || a.quality>=2)continue;
            // 只在本层有候选时开批，地裂岩面仍先写私有深度，再叠岩尘。
            if(!started) {
                RenderSystem.setShader(()->rock);
                rock.safeGetUniform("ClipMatrix").set(clip);
                RenderSystem.depthMask(!dust);
                b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
                started=true;
            }
            new GroundDebris(a,b).draw(dust);
        }
        if(burst && dust && net.minecraft.client.Minecraft.getInstance().options.particles().get()!=net.minecraft.client.ParticleStatus.MINIMAL){
            int budget=4;
            for(var p:MotionRenderer.frames){
                if(budget==0)break;
                if(p.distance>27 || !switch(p.kind){case GALE -> p.f.fired;case PRESS,FEAR,HEART -> true;default -> false;})continue;
                if(!started){
                    RenderSystem.setShader(()->rock);
                    rock.safeGetUniform("ClipMatrix").set(clip);
                    RenderSystem.depthMask(false);
                    b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
                    started=true;
                }
                new DragonStrokes(p,b,null).smoke(b);
                budget--;
            }
        }
        if(started) {
            var mesh=b.endOrDiscardIfEmpty();
            if(mesh!=null)BufferUploader.drawWithShader(mesh);
        }
    }
}
