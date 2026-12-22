package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 原版位置更新会合并突进与头两刻回弹。只平移绘制矩阵，绝不改客户端实体和碰撞箱。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class LungePose {
    private static final WeakHashMap<Entity, WeakReference<ThreatVisualEntity>> TRACKS = new WeakHashMap<>();
    private LungePose() {}

    static void receive(ThreatVisualEntity v) {
        var data = v.controlData();
        var owner = v.level().getEntity(data.getInt("owner"));
        if (owner == null) return;
        if (data.getInt("step") < 0) TRACKS.remove(owner);
        else TRACKS.put(owner, new WeakReference<>(v));
    }

    private static Vec3 point(CompoundTag data, int i) {
        return i == 0 ? new Vec3(data.getDouble("dx"), data.getDouble("foot"), data.getDouble("dz"))
                : new Vec3(data.getDouble("rx"+i), data.getDouble("ry"+i), data.getDouble("rz"+i));
    }

    static Vec3 position(Entity owner, float partial) {
        Vec3 raw = owner.getPosition(partial);
        var ref = TRACKS.get(owner);
        if (ref == null) return raw;
        var v = ref.get();
        if (v == null || v.isRemoved() || !owner.isAlive() || owner.isPassenger()) {
            TRACKS.remove(owner);
            return raw;
        }
        var data = v.controlData();
        long trigger = data.getLong("start") + data.getInt("wind");
        double h = owner.level().getGameTime() - trigger + (double) partial;
        if (h >= 8 || v.firstSnapshot > trigger + 1 || !data.contains("wallX")) {
            TRACKS.remove(owner);
            return raw;
        }
        if (h < 0) return raw;
        // 给撞点保留一刻。若中间包合并，则从最新快照中的历史脚点恢复，不越过服务端最后确认点。
        double age = Math.min(data.getInt("step"), Math.max(0, h-1));
        int a = (int) age;
        Vec3 foot = point(data, a);
        if (age > a) foot = foot.lerp(point(data, a+1), age-a);
        if (h >= 6 && raw.distanceToSqr(foot) > 2.25 || Math.abs(raw.y-foot.y) > 1.5) return raw;
        return foot.lerp(raw, ControlFrame.sm(6, 8, h));
    }

    // Forge 的 Pre 位于调度器的实体矩阵作用域内；Post 在渲染附加层后撤销偏移。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void before(RenderLivingEvent.Pre<?, ?> e) { shift(e, 1); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void after(RenderLivingEvent.Post<?, ?> e) { shift(e, -1); }
    private static void shift(RenderLivingEvent<?, ?> e, int sign) {
        Entity owner = e.getEntity();
        if (TRACKS.isEmpty() || !TRACKS.containsKey(owner)) return;
        float partial = e.getPartialTick();
        Vec3 delta = position(owner, partial).subtract(owner.getPosition(partial));
        e.getPoseStack().translate(sign*delta.x, sign*delta.y, sign*delta.z);
    }
}
