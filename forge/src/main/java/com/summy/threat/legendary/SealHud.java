package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** 缚印期间用挣脱提示替代常规 HUD；聊天和全屏画面效果照常绘制。 */
@Mod.EventBusSubscriber(modid = com.summy.threat.SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class SealHud {
    private static final int[] BACKDROP = {0x000C0A1B, 0xC8100B23, 0xDC100B23, 0xC8100B23, 0x000C0A1B};
    private SealHud() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hideVanillaHud(RenderGuiOverlayEvent.Pre event) {
        if (!SealClient.locked(Minecraft.getInstance().player)) return;
        var id = event.getOverlay().id();
        if (id.equals(VanillaGuiOverlay.CHAT_PANEL.id()) || id.equals(VanillaGuiOverlay.VIGNETTE.id())
                || id.equals(VanillaGuiOverlay.SPYGLASS.id()) || id.equals(VanillaGuiOverlay.HELMET.id())
                || id.equals(VanillaGuiOverlay.FROSTBITE.id()) || id.equals(VanillaGuiOverlay.PORTAL.id())
                || id.equals(VanillaGuiOverlay.SLEEP_FADE.id())) return;
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean held = SealClient.locked(mc.player);
        if ((!held && !SealClient.successful()) || mc.options.hideGui
                || mc.screen != null && !(mc.screen instanceof ChatScreen)) return;
        var g = event.getGuiGraphics();
        // 映射三稿 1280×720 坐标：保留底幕、A/D 和八段条的比例；实机统一上移到屏高 75%。
        float scale = Math.min(1f, Math.min(g.guiWidth() / 1280f, g.guiHeight() / 720f));
        float opacity = SealClient.hudOpacity(event.getPartialTick());
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(g.guiWidth() * .5f, Math.round(g.guiHeight() * .75f), 1000);
            pose.scale(scale, scale, 1);
            var vertices = g.bufferSource().getBuffer(RenderType.gui());
            var matrix = pose.last().pose();
            for (int i = 0; i < 4; i++) {
                float x = -264 + 132 * i;
                quad(vertices, matrix, x, -37, x + 132, 53, 0,
                        alpha(BACKDROP[i], opacity), alpha(BACKDROP[i + 1], opacity));
            }
            int next = SealClient.nextSide();
            key(vertices, matrix, -168, held && next <= 0, opacity);
            key(vertices, matrix, 168, held && next >= 0, opacity);
            float left = -135, right = 135, top = 8, bottom = 20, skew = -.26f;
            float fillRight = Mth.lerp(Mth.clamp(SealClient.units() / 80f, 0, 1), left + 1.5f, right - 1.5f);
            int frame = alpha(0xFFBBA0E5, opacity);
            int empty = alpha(0xFF100B23, opacity);
            int progress = alpha(0xFFC1EFFF, opacity);
            // 单体底槽与连续填充，内部只用平行斜线标记八等分。
            quad(vertices, matrix, left, top, right, bottom, skew, frame, frame);
            quad(vertices, matrix, left + 1.4f, top + 1.4f, right - 1.4f, bottom - 1.4f, skew, empty, empty);
            if (fillRight > left + 1.4f)
                quad(vertices, matrix, left + 1.4f, top + 1.4f, fillRight, bottom - 1.4f, skew, progress, progress);
            int divider = alpha(0xFFBBA0E5, opacity);
            for (int i = 1; i < 8; i++) {
                float x = left + 270f * i / 8f;
                quad(vertices, matrix, x - .85f, top + 1.1f, x + .85f, bottom - 1.1f,
                        skew, divider, divider);
            }
            g.flush();
            text(g, mc, Component.translatable(held ? "summy_threat.seal.escape" : "summy_threat.seal.escaped"),
                    0, -13, 17, 420, 0xFFF5EFFF, opacity);
            text(g, mc, mc.options.keyLeft.getTranslatedKeyMessage(), -168, 13, 22, 34,
                    held && next <= 0 ? 0xFF231839 : 0xFFAB9ABB, opacity);
            text(g, mc, mc.options.keyRight.getTranslatedKeyMessage(), 168, 13, 22, 34,
                    held && next >= 0 ? 0xFF231839 : 0xFFAB9ABB, opacity);
        } finally {
            pose.popPose();
        }
    }

    private static void key(VertexConsumer v, Matrix4f m, float x, boolean active, float opacity) {
        if (active) {
            rounded(v, m, x, 14, 26, 25, 10, alpha(0x22B795FF, opacity));
            rounded(v, m, x, 14, 23, 22, 8, alpha(0x40B795FF, opacity));
        }
        rounded(v, m, x, 14, 20, 19, 5, alpha(active ? 0xFFF5F1FF : 0xFF9F8DB5, opacity));
        rounded(v, m, x, 14, 18.4f, 17.4f, 4, alpha(active ? 0xFFCFBFFF : 0xFF211633, opacity));
    }

    private static void rounded(VertexConsumer v, Matrix4f m, float x, float y,
                                float halfWidth, float halfHeight, int r, int color) {
        quad(v, m, x - halfWidth, y - halfHeight + r, x + halfWidth, y + halfHeight - r, 0, color, color);
        for (int i = 0; i < r; i++) {
            float d = r - i - .5f;
            float w = halfWidth - r + Mth.sqrt(r * r - d * d);
            quad(v, m, x - w, y - halfHeight + i, x + w, y - halfHeight + i + 1, 0, color, color);
            quad(v, m, x - w, y + halfHeight - i - 1, x + w, y + halfHeight - i, 0, color, color);
        }
    }

    private static void quad(VertexConsumer v, Matrix4f m, float x1, float y1, float x2, float y2,
                             float skew, int left, int right) {
        float d = (y2 - y1) * skew * .5f;
        // 保持与原版 GuiGraphics.fill 一致的正面顺序，GUI 投影的 Y 轴朝下。
        point(v, m, x2 + d, y2, right);
        point(v, m, x2 - d, y1, right);
        point(v, m, x1 - d, y1, left);
        point(v, m, x1 + d, y2, left);
    }

    private static void point(VertexConsumer v, Matrix4f m, float x, float y, int color) {
        v.vertex(m, x, y, 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }

    private static int alpha(int color, float opacity) {
        return color & 0xFFFFFF | Math.round((color >>> 24) * opacity) << 24;
    }

    private static void text(GuiGraphics g, Minecraft mc, Component text, float x, float y,
                             float size, float width, int color, float opacity) {
        if (opacity < .02f) return;
        int length = mc.font.width(text);
        float scale = Math.min(size / 9, width / Math.max(1, length));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        g.drawString(mc.font, text.getString(), -length / 2f, -4, alpha(color, opacity), false);
        pose.popPose();
    }
}
