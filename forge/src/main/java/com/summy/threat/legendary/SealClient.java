package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import com.summy.threat.network.ModNetwork;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 仅在本地接管受控镜头和操作；不修改玩家保存的视角设置。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class SealClient {
    private static LocalPlayer target, cameraTarget;
    private static CameraType saved;
    private static long token;
    private static int lastReceived, units, side, seq, age, remaining, exitAge, successAge;
    private static float orbitYaw, orbitPitch, yawOld, pitchOld;
    private static boolean left, right, successful;

    private SealClient() {}

    public static void sync(long id, int ticks, int value, int last) {
        Minecraft mc = Minecraft.getInstance();
        if (id < token || id == token && (target == null || ticks > lastReceived)) return;
        if (ticks == 0) {
            token = id;
            successful = value >= 80;
            target = null;
            units = value >= 80 ? 80 : units;
            remaining = 0;
            if (cameraTarget != null) exitAge = 0;
            successAge = 0;
            return;
        }
        if (target != mc.player || token != id) {
            clear(mc);
            if (mc.player == null) return;
            target = cameraTarget = mc.player;
            saved = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            token = id;
            age = exitAge = seq = 0;
            successful = false;
            orbitYaw = yawOld = mc.player.getYRot() + 180f - 12.9f;
            orbitPitch = pitchOld = 10.62f;
            left = mc.options.keyLeft.isDown();
            right = mc.options.keyRight.isDown();
            target.stopUsingItem();
        }
        units = value;
        side = last;
        remaining = lastReceived = ticks;
    }

    private static void clear(Minecraft mc) {
        if (saved != null) mc.options.setCameraType(saved);
        saved = null;
        target = cameraTarget = null;
        exitAge = 0;
        successful = false;
    }

    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        clear(Minecraft.getInstance());
        token = 0;
    }

    public static boolean locked(Object entity) { return target != null && target == entity; }
    public static boolean controlled() { return cameraTarget != null; }
    public static boolean successful() { return successful; }
    public static int units() { return units; }
    public static int nextSide() { return side < 0 ? 1 : side > 0 ? -1 : 0; }
    public static int remaining() { return remaining; }
    public static LocalPlayer cameraTarget() { return cameraTarget; }
    public static float hudOpacity(float partial) {
        return (float)(target != null ? Mth.smoothstep(Mth.clamp((age + partial - 1) / 3, 0, 1))
                : 1 - Mth.smoothstep(Mth.clamp((successAge + partial) / 3, 0, 1)));
    }
    public static float returnProgress(float partial) {
        return target != null ? 0 : (float)ease((exitAge + partial) / 13);
    }
    public static float yaw(float partial) {
        if (target != null) return Mth.rotLerp(partial, yawOld, orbitYaw);
        if (cameraTarget == null) return 0;
        return Mth.rotLerp(returnProgress(partial), orbitYaw,
                cameraTarget.getViewYRot(partial) + (saved != null && saved.isMirrored() ? 180 : 0));
    }
    public static float pitch(float partial) {
        if (target != null) return Mth.lerp(partial, pitchOld, orbitPitch);
        if (cameraTarget == null) return 0;
        return Mth.lerp(returnProgress(partial), orbitPitch,
                cameraTarget.getViewXRot(partial) * (saved != null && saved.isMirrored() ? -1 : 1));
    }
    public static double distance(float partial) {
        if (cameraTarget == null) return 0;
        if (target != null) return 5.6 * ease((age + partial) / 7.0);
        return Mth.lerp(returnProgress(partial), 5.6, saved != null && !saved.isFirstPerson() ? 4 : 0);
    }
    private static double ease(double t) { return 1 - Math.pow(1 - Math.max(0, Math.min(1, t)), 3); }

    public static void orbit(double dx, double dy) {
        if (target == null) return;
        Minecraft mc = Minecraft.getInstance();
        double sensitivity = mc.options.sensitivity().get() * .6 + .2;
        double scale = sensitivity * sensitivity * sensitivity * 8.0 * .15;
        yawOld = orbitYaw;
        pitchOld = orbitPitch;
        orbitYaw += (float)(dx * scale);
        double invert = mc.options.invertYMouse().get() ? -1 : 1;
        orbitPitch = (float)Math.max(-5, Math.min(75, orbitPitch + dy * scale * invert));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        var mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (cameraTarget != null && (mc.player != cameraTarget || !cameraTarget.isAlive())) {
            clear(mc);
            return;
        }
        if (target != null) {
            if (--remaining < -10) { target = null; exitAge = 0; }
            else {
                age = Math.min(7, age + 1);
                yawOld = orbitYaw;
                pitchOld = orbitPitch;
                var keys = mc.options;
                while (keys.keyInventory.consumeClick()) {}
                while (keys.keyDrop.consumeClick()) {}
                while (keys.keySwapOffhand.consumeClick()) {}
                for (var key : keys.keyHotbarSlots) while (key.consumeClick()) {}
                boolean l = keys.keyLeft.isDown(), r = keys.keyRight.isDown();
                if (mc.screen == null && l != r && (l && !left || r && !right))
                    ModNetwork.press(token, ++seq, l ? -1 : 1);
                left = l;
                right = r;
                target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            }
        } else if (cameraTarget != null && ++exitAge >= 13) clear(mc);
        if (target == null && successful && ++successAge >= 3) successful = false;
    }

    @SubscribeEvent public static void input(MovementInputUpdateEvent e) {
        if (!locked(e.getEntity())) return;
        var m = e.getInput();
        m.leftImpulse = m.forwardImpulse = 0;
        m.left = m.right = m.up = m.down = m.jumping = m.shiftKeyDown = false;
    }

    @SubscribeEvent public static void fov(net.minecraftforge.client.event.ViewportEvent.ComputeFov e) {
        if (!controlled()) return;
        double original = Minecraft.getInstance().options.fov().get();
        e.setFOV(Mth.lerp(returnProgress((float)e.getPartialTick()), 52.21, original));
    }

    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e) {
        if (target != null && Minecraft.getInstance().screen == null) e.setCanceled(true);
    }

    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (target != null) { e.setSwingHand(false); e.setCanceled(true); }
    }
}
