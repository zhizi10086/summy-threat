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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/** 04 独立材质。沿用翠玉的同帧深度，先有限束和表面受光，再画深测笔触，最后仅对本地命中做一次模糊。 */
final class RayRenderer {
    private static ShaderInstance light, ink, blur, crown;
    private static final ArrayList<RayFrame> frames = new ArrayList<>();
    private static final Comparator<RayFrame> PRIORITY = Comparator
            .comparingInt((RayFrame a) -> a.blur > 0 ? 0 : 1)
            .thenComparingDouble(a -> a.distance).thenComparingInt(a -> a.visualKey);
    private RayRenderer() {}

    static void register(RegisterShadersEvent event) {
        light = ink = blur = crown = null;
        try {
            event.registerShader(shader(event,"ray_light",DefaultVertexFormat.POSITION), s -> light = s);
            event.registerShader(shader(event,"ray_ink",DefaultVertexFormat.POSITION_TEX_COLOR), s -> ink = s);
            event.registerShader(shader(event,"ray_blur",DefaultVertexFormat.POSITION), s -> blur = s);
            event.registerShader(shader(event,"crown_ink",DefaultVertexFormat.POSITION_TEX_COLOR), s -> crown = s);
        } catch (IOException ex) {
            SummyThreat.LOGGER.warn("射线材质缺失，保留可用的基础提示",ex);
        }
    }
    private static ShaderInstance shader(RegisterShadersEvent event, String name, VertexFormat format) throws IOException {
        return new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,name),format);
    }
    static boolean handles(ThreatVisualEntity e) {
        return e.role()==ThreatVisualEntity.PRIMARY && (e.category()==ThreatVisualEntity.LEADER && e.visualId().equals("hunt_ray")
                || e.category()==ThreatVisualEntity.BOSS && (e.visualId().equals("verdict_ray") || e.visualId().equals("sculk_sonic")));
    }
    static boolean ready() { return light!=null && ink!=null; }
    static void begin() { frames.clear(); }
    static boolean collect(ThreatVisualEntity e,RenderLevelStageEvent event,VfxViewport view) {
        if (!ready()) return false;
        double pixel = 1.85 / Math.abs(event.getProjectionMatrix().m11()) / Minecraft.getInstance().getMainRenderTarget().height;
        var a = new RayFrame(e,event.getCamera(),event.getPartialTick(),view,pixel);
        if (!a.visible) return false;
        frames.add(a);
        return true;
    }
    private static void vector(String name,Vec3 p) {
        light.safeGetUniform(name).set((float)p.x,(float)p.y,(float)p.z);
    }
    static boolean crownReady() { return crown!=null; }
    static boolean inkReady() { return ink!=null; }
    static void quad(BufferBuilder b,VfxViewport.Rect r) {
        b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.vertex(r.left(),r.bottom(),0).endVertex(); b.vertex(r.right(),r.bottom(),0).endVertex();
        b.vertex(r.right(),r.top(),0).endVertex(); b.vertex(r.left(),r.top(),0).endVertex();
        BufferUploader.drawWithShader(b.end());
    }
    static void render(Minecraft mc,RenderLevelStageEvent event,Matrix4f rotation) {
        if (frames.isEmpty() && !FieldRenderer.pending() && !GroundRenderer.pending() && !ArcRenderer.pending() && !WaveRenderer.pending() && !ZoneRenderer.pending() && !MotionRenderer.pending()) return;
        var scene=mc.getMainRenderTarget();
        var depth=JadeVfxRenderer.frameDepth(mc);
        var prev=RenderSystem.getShader();
        var clip=new Matrix4f(event.getProjectionMatrix()).mul(rotation);
        var b=Tesselator.getInstance().getBuilder();
        int read=GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), draw=GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport=new int[4]; GL30.glGetIntegerv(GL30.GL_VIEWPORT,viewport);
        int texture=RenderSystem.getShaderTexture(0);
        int activeUnit=GL30.glGetInteger(GL30.GL_ACTIVE_TEXTURE);
        RenderSystem.activeTexture(GL30.GL_TEXTURE0);
        int bound=GL30.glGetInteger(GL30.GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL30.GL_TEXTURE1);
        int grain=GL30.glGetInteger(GL30.GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL30.GL_TEXTURE0);
        int sr=GL30.glGetInteger(GL30.GL_BLEND_SRC_RGB), dr=GL30.glGetInteger(GL30.GL_BLEND_DST_RGB);
        int sa=GL30.glGetInteger(GL30.GL_BLEND_SRC_ALPHA), da=GL30.glGetInteger(GL30.GL_BLEND_DST_ALPHA);
        boolean blend=GL30.glIsEnabled(GL30.GL_BLEND), cull=GL30.glIsEnabled(GL30.GL_CULL_FACE);
        boolean test=GL30.glIsEnabled(GL30.GL_DEPTH_TEST), mask=GL30.glGetBoolean(GL30.GL_DEPTH_WRITEMASK);
        double peak=0;
        try {
            scene.bindWrite(true);
            RenderSystem.disableCull(); RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest(); RenderSystem.enableBlend();
            ZoneRenderer.surfaces(mc,b,depth.getDepthTextureId(),clip);
            MotionRenderer.surfaces(mc,b,depth.getDepthTextureId(),clip);
            ArcRenderer.surfaces(mc,b,depth.getDepthTextureId(),clip);
            GroundRenderer.surfaces(mc,b,depth.getDepthTextureId(),clip,1/Math.abs(event.getProjectionMatrix().m11()));
            FieldRenderer.surfaces(mc,b,depth.getDepthTextureId(),clip,1/Math.abs(event.getProjectionMatrix().m11()));
            if (!frames.isEmpty()) {
                RenderSystem.setShader(()->light);
                light.setSampler("DepthSampler",depth.getDepthTextureId());
                light.safeGetUniform("InvClip").set(new Matrix4f(clip).invert());
                light.safeGetUniform("ClipMatrix").set(clip);
                light.safeGetUniform("size").set((float)scene.width,(float)scene.height);
                for (var a:frames) {
                    peak=Math.max(peak,a.blur);
                    if (a.sonic || !a.area.visible()) continue;
                    vector("origin",a.o.subtract(a.eye)); vector("goal",a.end.subtract(a.eye));
                    vector("rt",a.right); vector("up",a.up); vector("fw",a.forward); vector("normal",a.normal);
                    light.safeGetUniform("Params").set((float)a.t,(float)a.charge,a.verdict?1f:0f,1/Math.abs(event.getProjectionMatrix().m11()));
                    light.safeGetUniform("View").set(a.front?1f:0f,(float)a.guard,mc.level.isDay()?1f:0f,a.wall?1f:0f);
                    for(int i=0;i<4;i++) {
                        boolean active=i<a.hits.size() && a.t<3.7;
                        Vec3 q=active?RayVisuals.point(a.hits.getCompound(i)).subtract(a.eye):Vec3.ZERO;
                        light.safeGetUniform("Touch"+i).set((float)q.x,(float)q.y,(float)q.z,active?1f:0f);
                    }
                    quad(b,a.area);
                }
            }
            RenderSystem.enableDepthTest();
            depth.bindWrite(false);
            attach(scene.getColorTextureId());
            try {
                // 原稿先铺预乘暗烟，再叠加白芯和环线。共用这一份世界深度，烟不写深度。
                GroundRenderer.burstSmoke(b,clip);
                MotionRenderer.prepare(mc);
                GuardFrame.shadows(b,clip);
                RenderSystem.setShader(()->ink);
                ink.safeGetUniform("ClipMatrix").set(clip);
                var eye=event.getCamera().getPosition();
                ink.safeGetUniform("FogEye").set((float)(eye.x%256),(float)(eye.y%256),(float)(eye.z%256));
                b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                FieldRenderer.strokes(b);
                GroundRenderer.strokes(b);
                ArcRenderer.strokes(b);
                WaveRenderer.strokes(b,mc,false);
                ZoneRenderer.strokes(b);
                MotionRenderer.strokes(b,mc);
                // 只对本帧可见的附属笔触限预算。每束的轴芯、截点、受光和判伤保持独立。
                int detailed = frames.size() <= 2 ? 2 : 1;
                if (frames.size() > 2) frames.sort(PRIORITY);
                for (var a:frames) {
                    if (!a.area.visible()) continue;
                    boolean simplify = detailed == 0;
                    if (!a.cheap && !simplify) detailed--;
                    new RayStrokes(a,b,null,simplify).draw();
                }
                var mesh=b.endOrDiscardIfEmpty();
                if (mesh!=null) BufferUploader.drawWithShader(mesh);
                // 仅龙威冠环保留亮底保色。单独提交，其他发光笔触始终走原加色。
                if (crownReady() && WaveRenderer.hasCrown()) {
                    RenderSystem.setShader(()->crown);
                    VfxBackdrop.bind(crown);
                    crown.safeGetUniform("ClipMatrix").set(clip);
                    crown.safeGetUniform("FogEye").set((float)(eye.x%256),(float)(eye.y%256),(float)(eye.z%256));
                    b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                    WaveRenderer.strokes(b,mc,true);
                    var crowns=b.endOrDiscardIfEmpty();
                    if (crowns!=null) BufferUploader.drawWithShader(crowns);
                }
                // 最后画岩面，只在私有深度副本内自遮挡，不改写世界深度。
                GroundRenderer.rocks(b,clip);
            } finally {
                depth.bindWrite(false);
                attach(depth.getColorTextureId());
            }
            // 深度副本的颜色附件平时闲置；只在受击或擦过时复用，防止读写同一颜色纹理。
            if (peak>.00001 && blur!=null && mc.gameRenderer.currentEffect()==null) {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,scene.frameBufferId);
                GL30.glBlitFramebuffer(0,0,scene.width,scene.height,0,0,scene.width,scene.height,GL30.GL_COLOR_BUFFER_BIT,GL30.GL_NEAREST);
                scene.bindWrite(false);
                RenderSystem.disableDepthTest(); RenderSystem.setShader(()->blur);
                blur.setSampler("src",depth.getColorTextureId());
                blur.safeGetUniform("blur").set((float)peak);
                blur.safeGetUniform("size").set((float)scene.width,(float)scene.height);
                quad(b,VfxViewport.Rect.FULL);
            }
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);
            RenderSystem.viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            RenderSystem.setShaderTexture(0,texture); RenderSystem.setShader(()->prev);
            RenderSystem.activeTexture(GL30.GL_TEXTURE0);
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(bound);
            RenderSystem.activeTexture(GL30.GL_TEXTURE1);
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(grain);
            RenderSystem.activeTexture(activeUnit);
            com.mojang.blaze3d.platform.GlStateManager._blendFuncSeparate(sr,dr,sa,da);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.depthMask(mask);
            if (test) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            frames.clear();
        }
    }
    private static void attach(int texture) {
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL30.GL_TEXTURE_2D,texture,0);
    }
}
