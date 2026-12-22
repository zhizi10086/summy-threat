package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.summy.threat.SummyThreat;
import java.io.IOException;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/** 与翠玉共用一次世界深度复制。解析场先写颜色，笔触只读私有深度。 */
final class ControlRenderer {
    private static ShaderInstance surface, strokes;
    private static final ArrayList<ControlFrame> frames = new ArrayList<>();
    private ControlRenderer() {}

    static void register(RegisterShadersEvent event) throws IOException {
        surface = strokes = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,"control_surface"),
                    DefaultVertexFormat.POSITION), s -> surface = s);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,"control_strokes"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), s -> strokes = s);
        } catch (IOException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("点名特效不可用，保留基础提示", ex);
        }
    }
    static boolean ready() { return surface != null && strokes != null; }
    static boolean handles(ThreatVisualEntity e) {
        return ready() && e.category()==ThreatVisualEntity.LEGENDARY && e.role()==ThreatVisualEntity.PRIMARY
                && ("binding_seal".equals(e.visualId()) || "magnetic_field".equals(e.visualId()));
    }
    static void begin() { frames.clear(); }
    static boolean collect(ThreatVisualEntity e, RenderLevelStageEvent event, VfxViewport v) {
        var a = new ControlFrame(e,event.getCamera(),event.getPartialTick(),v,1/Math.abs(event.getProjectionMatrix().m11()));
        if (!a.visible()) return false;
        frames.add(a);
        return true;
    }
    private static void vector(ShaderInstance s,String name,Vec3 p) {
        s.safeGetUniform(name).set((float)p.x,(float)p.y,(float)p.z);
    }
    static void render(Minecraft mc, RenderLevelStageEvent event, Matrix4f rotation) {
        if (frames.isEmpty() || !ready()) return;
        var depth=JadeVfxRenderer.frameDepth(mc);
        var scene=mc.getMainRenderTarget();
        var prev=RenderSystem.getShader();
        var clip=new Matrix4f(event.getProjectionMatrix()).mul(rotation);
        var builder=Tesselator.getInstance().getBuilder();
        try {
            scene.bindWrite(true);
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.setShader(()->surface);
            VfxBackdrop.bind(surface);
            surface.setSampler("DepthSampler",depth.getDepthTextureId());
            surface.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
            surface.safeGetUniform("size").set((float)scene.width,(float)scene.height);
            for (var a:frames) {
                var rect=a.area;
                if (!rect.visible()) continue;
                if (a.field) MagneticStrokes.flashes(a);
                vector(surface,"center",a.eye.scale(-1));
                vector(surface,"owner",a.focus.subtract(a.eye));
                vector(surface,"touch",a.touch.subtract(a.eye));
                vector(surface,"impact",a.impact.subtract(a.eye));
                surface.safeGetUniform("TimeData").set((float)a.t,(float)a.radius,a.guard?1f:0f,(float)a.height);
                surface.safeGetUniform("LightData").set((float)a.film,(float)a.caught,(float)(a.field?a.hit:a.boom),(float)a.strength);
                surface.safeGetUniform("PowerData").set((float)a.power,(float)a.warning,(float)a.strength,(float)a.pin);
                builder.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
                builder.vertex(rect.left(),rect.bottom(),0).endVertex();
                builder.vertex(rect.right(),rect.bottom(),0).endVertex();
                builder.vertex(rect.right(),rect.top(),0).endVertex();
                builder.vertex(rect.left(),rect.top(),0).endVertex();
                BufferUploader.drawWithShader(builder.end());
            }
            RenderSystem.enableDepthTest();
            RenderSystem.setShader(()->strokes);
            VfxBackdrop.bind(strokes);
            strokes.safeGetUniform("ClipMatrix").set(clip);
            strokes.safeGetUniform("ScreenSize").set((float)scene.width,(float)scene.height);
            depth.bindWrite(false);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,
                    GL30.GL_TEXTURE_2D,scene.getColorTextureId(),0);
            for (var a:frames) {
                vector(strokes,"Origin",a.eye.scale(-1));
                strokes.safeGetUniform("Style").set((float)a.t,a.guard?1f:0f,a.field?1f:0f,0f);
                builder.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                if (a.field) new MagneticStrokes(a,builder).draw();
                else new SealStrokes(a,builder).draw();
                var mesh=builder.endOrDiscardIfEmpty();
                if (mesh!=null) BufferUploader.drawWithShader(mesh);
            }
        } finally {
            depth.bindWrite(false);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,
                    GL30.GL_TEXTURE_2D,depth.getColorTextureId(),0);
            scene.bindWrite(true);
            RenderSystem.setShader(()->prev);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            frames.clear();
        }
    }
}
