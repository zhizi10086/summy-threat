package com.summy.threat.legendary;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL30;

/** 在世界合成之后、第一层技能之前冻结底色。独立于深度附件及射线模糊的临时颜色。 */
final class VfxBackdrop {
    private static final boolean CHECK = Boolean.getBoolean("summy_threat.jadevfxcheck");
    private static TextureTarget sample;
    private static float invWidth, invHeight;
    private static int active;
    private static final int[] bindings = new int[3];

    private VfxBackdrop() { }

    static void capture(RenderTarget scene) {
        active = GL30.glGetInteger(GL30.GL_ACTIVE_TEXTURE);
        for (int i = 0; i < bindings.length; i++) {
            RenderSystem.activeTexture(GL30.GL_TEXTURE0 + i);
            bindings[i] = GL30.glGetInteger(GL30.GL_TEXTURE_BINDING_2D);
        }
        RenderSystem.activeTexture(GL30.GL_TEXTURE0);
        int read = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int w = Math.max(1, scene.width / 4), h = Math.max(1, scene.height / 4);
        try {
            if (sample == null || sample.width != w || sample.height != h) {
                if (sample != null) sample.destroyBuffers();
                sample = new TextureTarget(w, h, false, Minecraft.ON_OSX);
                sample.setFilterMode(GL30.GL_LINEAR);
                // 新建目标时清屏会切换视口，随后还原世界目标尺寸。
                scene.bindWrite(true);
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, scene.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sample.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, scene.width, scene.height, 0, 0, w, h,
                    GL30.GL_COLOR_BUFFER_BIT, GL30.GL_LINEAR);
            invWidth = CHECK && Boolean.getBoolean("summy_threat.vfxRawLight") ? 0f : 1f / scene.width;
            invHeight = 1f / scene.height;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    static void bind(ShaderInstance shader) {
        shader.setSampler("VfxBackground", sample.getColorTextureId());
        shader.safeGetUniform("VfxPixel").set(invWidth, invHeight);
    }

    static void restore() {
        // 材质最多同时读取深度、噪声、背景；只还原实际绑定，不覆盖其他模组的着色器槽。
        for (int i = 0; i < bindings.length; i++) {
            RenderSystem.activeTexture(GL30.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(bindings[i]);
        }
        RenderSystem.activeTexture(active);
    }
}
