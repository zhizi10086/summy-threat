package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import com.summy.threat.network.ModNetwork;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 只改变受控玩家的输入与视角。保留按键映射本身，不写入玩家设置。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class SealClient {
    private static LocalPlayer target;
    private static CameraType saved;
    private static long token;
    private static int lastReceived;
    private static int units, side, seq, age, remaining;
    private static boolean left, right;
    private SealClient() {}

    public static void sync(long id, int ticks, int value, int last) {
        Minecraft mc = Minecraft.getInstance();
        // 同一连接的编号只增不减。已退场的旧包不得重新切镜，也不能覆盖新一轮的进度。
        if (id < token || id == token && (target == null || ticks > lastReceived)) return;
        if (ticks == 0) {
            token = id;
            release(mc);
            return;
        }
        if (target != mc.player || token != id) {
            release(mc);
            if (mc.player == null) return;
            target = mc.player;
            saved = mc.options.getCameraType();
            token = id;
            age = seq = 0;
            left = mc.options.keyLeft.isDown();
            right = mc.options.keyRight.isDown();
            target.stopUsingItem();
        }
        units = value;
        side = last;
        remaining = lastReceived = ticks;
    }

    private static void release(Minecraft mc) {
        if (saved != null) mc.options.setCameraType(saved);
        saved = null;
        target = null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        release(Minecraft.getInstance());
        token = 0;
    }
    public static boolean locked(Object entity) { return target != null && target == entity; }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (target == null || event.phase != TickEvent.Phase.START) return;
        var mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.player != target || !target.isAlive() || target.isSpectator() || target.isCreative() || --remaining < -10) {
            release(mc);
            return;
        }
        var keys = mc.options;
        // 消费被锁期间的快捷操作，防止解控后补执行；左右移动键仍按实际绑定读取。
        while (keys.keyInventory.consumeClick()) {}
        while (keys.keyDrop.consumeClick()) {}
        while (keys.keySwapOffhand.consumeClick()) {}
        for (var key : keys.keyHotbarSlots) while (key.consumeClick()) {}
        if (++age >= 7) keys.setCameraType(CameraType.THIRD_PERSON_BACK);
        boolean l = keys.keyLeft.isDown(), r = keys.keyRight.isDown();
        if (mc.screen == null && l != r && (l && !left || r && !right)) ModNetwork.press(token, ++seq, l ? -1 : 1);
        left = l;
        right = r;
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
    }
    @SubscribeEvent public static void input(MovementInputUpdateEvent e) {
        if (!locked(e.getEntity())) return;
        var m = e.getInput();
        m.leftImpulse = m.forwardImpulse = 0;
        m.left = m.right = m.up = m.down = m.jumping = m.shiftKeyDown = false;
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e) {
        if (target != null && Minecraft.getInstance().screen == null) e.setCanceled(true);
    }
    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (target != null) { e.setSwingHand(false); e.setCanceled(true); }
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (target == null || mc.options.hideGui) return;
        var g = e.getGuiGraphics();
        // 多排红心与吸收盾会占用底部空间。上移时让开准星，极端血量下用深色底托住提示。
        int x = g.guiWidth() / 2;
        int occupied = mc.gui instanceof net.minecraftforge.client.gui.overlay.ForgeGui gui
                ? Math.max(gui.leftHeight, gui.rightHeight) : 0;
        int y = g.guiHeight() - Math.max(67, occupied + 14);
        if (y < g.guiHeight() / 2 + 32) y = Math.max(22, g.guiHeight() / 2 - 30);
        var l = mc.options.keyLeft.getTranslatedKeyMessage();
        var r = mc.options.keyRight.getTranslatedKeyMessage();
        var next = side == 0 ? l.copy().append(" / ").append(r) : side > 0 ? l : r;
        var text = Component.translatable("summy_threat.seal.escape", next, (units * 125 / 100.0) + "%", Math.max(0, remaining + 19)/20);
        int half = Math.max(82, mc.font.width(text) / 2 + 5);
        g.fill(x-half,y-17,x+half,y-3,0xEF201715);
        g.fill(x-82,y-2,x+82,y+7,0xDF261A17);
        g.fill(x-80,y,x-80+2*units,y+5,0xFFFFBF45);
        g.drawCenteredString(mc.font, text, x, y-14, 0xFFFFDA85);
    }
}
