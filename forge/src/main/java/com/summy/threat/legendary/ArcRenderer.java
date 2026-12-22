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
import static com.summy.threat.legendary.ThreatVisualEntity.*;

/** 同一帧所有弧线共用射线笔刷；只有落雷闪亮时追加一次场景受光。 */
final class ArcRenderer {
    private static final ArrayList<ArcFrame> frames=new ArrayList<>();
    private static ShaderInstance light;
    private ArcRenderer() {}
    static void register(RegisterShadersEvent event) {
        light=null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.fromNamespaceAndPath(
                    SummyThreat.MOD_ID,"arc_light"),DefaultVertexFormat.POSITION),s->light=s);
        } catch(IOException e) {SummyThreat.LOGGER.warn("雷光不可用，保留基础弧线",e);}
    }
    static boolean handles(ThreatVisualEntity v) {
        int r=v.role();
        return switch(v.visualId()) {
            case "storm" -> v.category()==EXIMUS && (r==PRIMARY || r==MARKER);
            case "guardian" -> v.category()==EXIMUS && (r==PRIMARY || r==BEAM);
            case "gravity_tether" -> v.category()==BOSS && (r==PRIMARY || r==BEAM);
            case "chain_punishment" -> v.category()==BOSS && (r==MARKER || r==BEAM);
            default -> false;
        };
    }
    static boolean ready(){return light!=null && RayRenderer.inkReady();}
    static void begin(){frames.clear();}
    static boolean pending(){return !frames.isEmpty();}
    static boolean collect(ThreatVisualEntity v,RenderLevelStageEvent event,VfxViewport view) {
        if(!ready())return false;
        double pixel=1.85/Math.abs(event.getProjectionMatrix().m11())/Minecraft.getInstance().getMainRenderTarget().height;
        ArcFrame a=new ArcFrame(v,event.getCamera(),event.getPartialTick(),view,pixel);
        if(!a.visible() || !a.area.visible())return false;
        frames.add(a);
        return true;
    }
    static void surfaces(Minecraft mc,BufferBuilder b,int depth,Matrix4f clip) {
        if(!pending())return;
        frames.sort(Comparator.comparingDouble(a->a.distance));
        boolean low=mc.options.particles().get()==net.minecraft.client.ParticleStatus.MINIMAL;
        int n=0,k=0;
        boolean peripheral=mc.options.getCameraType().isFirstPerson();
        var rect=VfxViewport.Rect.EMPTY;
        for(var a:frames) {
            a.quality=low || n>=6 || a.distance>48?2:n>=3 || a.distance>30?1:0;
            n++;
            if(a.flash<=.002 || k>=12 || a.distance>48)continue;
            // 只允许最近的一处已落雷点提供贴脸侧光，重叠电场不叠屏。
            if(peripheral && a.near && a.quality==0) {
                a.peripheral=true;
                peripheral=false;
            }
            var p=a.o.subtract(a.eye);
            light.safeGetUniform("Bolt"+k++).set((float)p.x,(float)p.y,(float)p.z,(float)a.flash);
            rect=rect.union(a.area);
        }
        if(k==0)return;
        while(k<12)light.safeGetUniform("Bolt"+k++).set(0f,0f,0f,0f);
        var scene=mc.getMainRenderTarget();
        RenderSystem.setShader(()->light);
        light.setSampler("DepthSampler",depth);
        light.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
        light.safeGetUniform("size").set((float)scene.width,(float)scene.height);
        RayRenderer.quad(b,rect);
    }
    static void strokes(BufferBuilder b){for(var a:frames)new ArcStrokes(a,b,null).draw();}
    static void fallback(ThreatVisualEntity v,float partial,VertexConsumer b,Matrix4f model) {
        var a=new ArcFrame(v,Minecraft.getInstance().gameRenderer.getMainCamera(),partial,null,.001);
        a.quality=2;
        if(a.visible())new ArcStrokes(a,b,model).draw();
    }
}
