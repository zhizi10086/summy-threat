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

/** 每个固定场独立裁剪。体积层先合成，短丝和火星与射线共用同一批深测笔触。 */
final class FieldRenderer {
    private static final ResourceLocation NOISE=ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,"textures/effect/field_noise.png");
    private static ShaderInstance light;
    private static final ArrayList<FieldFrame> frames=new ArrayList<>();
    private static final Comparator<FieldFrame> ORDER=Comparator.comparingInt((FieldFrame a)->a.front?0:a.warning?1:2)
            .thenComparingDouble(a->a.distance).thenComparingInt(a->a.entity.getId());
    private FieldRenderer() {}
    static void register(RegisterShadersEvent event) {
        light=null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,"field_light"),DefaultVertexFormat.POSITION),s->light=s);
        } catch (IOException ex) {
            SummyThreat.LOGGER.warn("卓越场域材质不可用，改用基础笔触",ex);
        }
    }
    static boolean handles(ThreatVisualEntity e) {
        return e.category()==ThreatVisualEntity.EXIMUS && switch(e.visualId()) {
            case "flame", "poison" -> e.role()==ThreatVisualEntity.PRIMARY;
            case "vampire", "magnet" -> e.role()==ThreatVisualEntity.PRIMARY || e.role()==ThreatVisualEntity.BEAM
                    || e.role()==ThreatVisualEntity.MARKER;
            default -> false;
        };
    }
    static boolean ready() {return light!=null && RayRenderer.inkReady();}
    static void begin() {frames.clear();}
    static boolean pending() {return !frames.isEmpty();}
    static boolean collect(ThreatVisualEntity v,RenderLevelStageEvent event,VfxViewport view) {
        if (!ready() || !v.controlData().contains("start")) return false;
        double pixel=1.85/Math.abs(event.getProjectionMatrix().m11())/Minecraft.getInstance().getMainRenderTarget().height;
        var a=new FieldFrame(v,event.getCamera(),event.getPartialTick(),view,pixel);
        if (a.fade<=0 || !a.area.visible()) return false;
        frames.add(a);
        return true;
    }
    private static void param(String key,double w,double x,double y,double z) {
        light.safeGetUniform(key).set((float)w,(float)x,(float)y,(float)z);
    }
    static void surfaces(Minecraft mc,BufferBuilder b,int depth,Matrix4f clip,float lens) {
        if (!pending()) return;
        var scene=mc.getMainRenderTarget();
        RenderSystem.setShader(()->light);
        VfxBackdrop.bind(light);
        light.setSampler("DepthSampler",depth);
        light.setSampler("grain",mc.getTextureManager().getTexture(NOISE).getId());
        light.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
        light.safeGetUniform("size").set((float)scene.width,(float)scene.height);
        frames.sort(ORDER);
        int count=0, feedback=0;
        double coverage=0;
        boolean low=mc.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL;
        for (var a:frames) {
            if (!a.primary) {
                a.quality=low || feedback++>=6 || a.distance>32 ? 2 : 0;
                continue;
            }
            // 默认三团保留全档；更多重叠场先减半步数，再仅留软边和流向。
            a.quality=low || a.distance>48 || count>=6 || count>=3 && coverage>=4 ? 2
                    : a.distance>32 || count>=3 && coverage>=1.5 ? 1 : 0;
            count++;
            coverage+=a.area.fraction();
            var p=a.o.subtract(a.eye);
            light.safeGetUniform("origin").set((float)p.x,(float)p.y,(float)p.z);
            light.safeGetUniform("drift").set((float)a.drift.x,(float)a.drift.y,(float)a.drift.z);
            param("Time",a.t,a.e,a.fade,a.age);
            param("Shape",a.radius,a.figure,a.nozzle,a.born);
            param("Mode",a.type%2,a.warning?1:0,a.quality,a.uptime);
            param("Heat",a.charge,a.settle,a.flash,a.power);
            param("Scene",a.guard,a.front?1:0,mc.level.isDay()?1:0,lens);
            param("Cue",a.rise,a.seed,1/a.scale,a.type);
            RayRenderer.quad(b,a.area);
        }
    }
    static void strokes(BufferBuilder b) {
        for (var a:frames) new FieldStrokes(a,b,null).draw();
        frames.clear();
    }
}
