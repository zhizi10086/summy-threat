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
    private static int units, side, seq, age, remaining;
    private static boolean left, right;
    private SealClient() {}

    public static void sync(long id, int ticks, int value, int last) {
        Minecraft mc = Minecraft.getInstance();
        if (ticks == 0) { if (token == id) release(mc); return; }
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
        remaining = ticks;
    }

    private static void release(Minecraft mc) {
        if (saved != null) mc.options.setCameraType(saved);
        saved = null;
        target = null;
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
    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (target != null) { e.setSwingHand(false); e.setCanceled(true); }
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (target == null || mc.options.hideGui) return;
        var g = e.getGuiGraphics();
        int x = g.guiWidth()/2, y = g.guiHeight()-67;
        var l = mc.options.keyLeft.getTranslatedKeyMessage();
        var r = mc.options.keyRight.getTranslatedKeyMessage();
        var next = side == 0 ? l.copy().append(" / ").append(r) : side > 0 ? l : r;
        var text = Component.translatable("summy_threat.seal.escape", next, (units * 125 / 100.0) + "%", Math.max(0, remaining + 19)/20);
        g.fill(x-82,y-2,x+82,y+7,0xDF261A17);
        g.fill(x-80,y,x-80+2*units,y+5,0xFFFFBF45);
        g.drawCenteredString(mc.font, text, x, y-14, 0xFFFFDA85);
    }
}
