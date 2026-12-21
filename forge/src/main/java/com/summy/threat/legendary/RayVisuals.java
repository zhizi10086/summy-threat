package com.summy.threat.legendary;

import com.summy.threat.leader.LeaderTargeting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** 只传已经发生的判定。一次施法对应一个快照，不用目标当前位置反推历史弹道。 */
public final class RayVisuals {
    private final LivingEntity owner;
    private final String id;
    private final int color;
    private final Vec3 origin, end;
    private final long start;
    private final CompoundTag data = new CompoundTag();
    private final ListTag hits = new ListTag();

    public RayVisuals(LivingEntity owner, String id, int color, Vec3 origin, BlockHitResult block,
                      long start, long impact) {
        this.owner = owner;
        this.id = id;
        this.color = color;
        this.origin = origin;
        this.end = block.getLocation();
        this.start = start;
        data.putLong("fire", impact);
        data.putInt("wind", (int)(impact - start));
        // 代理本身的网络插值不能使已冻结的轴漂移。
        point(data, origin);
        if (block.getType() == HitResult.Type.BLOCK) data.putInt("face", block.getDirection().get3DDataValue());
    }

    public static void aim(LivingEntity owner, String id, int color, Vec3 origin, BlockHitResult block,
                           long start, long impact) {
        new RayVisuals(owner, id, color, origin, block, start, impact).publish(false, 3);
    }

    private static void point(CompoundTag tag, Vec3 p) {
        tag.putDouble("x", p.x);
        tag.putDouble("y", p.y);
        tag.putDouble("z", p.z);
    }

    static Vec3 point(CompoundTag tag) {
        return new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
    }

    // 只在实际撞墙时截掉末端半球；再从束轴横向检查，避免紧贴侧墙的目标隔墙吃伤害。
    public boolean reaches(LivingEntity target) {
        Vec3 mid = target.getBoundingBox().getCenter(), axis = end.subtract(origin);
        double length = axis.lengthSqr();
        if (length < 1e-9) return false;
        double u = mid.subtract(origin).dot(axis) / length;
        if (data.contains("face") && (u < 0 || u > 1)) return false;
        Vec3 foot = origin.add(axis.scale(Math.max(0, Math.min(1, u))));
        return owner.level().clip(new ClipContext(foot, mid, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
    }

    public void hit(LivingEntity target) {
        if (id.equals("sculk_sonic")) return;
        AABB box = target.getBoundingBox();
        Vec3 delta = end.subtract(origin);
        double u = box.getCenter().subtract(origin).dot(delta) / Math.max(1e-9, delta.lengthSqr());
        Vec3 onAxis = origin.add(delta.scale(Math.max(0, Math.min(1, u))));
        Vec3 p = box.clip(origin, end).orElseGet(() -> new Vec3(
                Math.max(box.minX, Math.min(box.maxX, onAxis.x)),
                Math.max(box.minY, Math.min(box.maxY, onAxis.y)),
                Math.max(box.minZ, Math.min(box.maxZ, onAxis.z))));
        var hit = new CompoundTag();
        point(hit, p);
        hit.putInt("id", target.getId());
        hits.add(hit);
    }

    public void fire() {
        if (!(owner.level() instanceof ServerLevel level)) return;
        data.putLong("fire", level.getGameTime());
        boolean sonic = id.equals("sculk_sonic");
        if (!sonic) {
            if (!hits.isEmpty()) data.put("hits", hits);
            // 只给判定宽度外、轴段内的敌对玩家标记擦过。被取消、免疫或藏在墙后的目标不补反馈。
            double radius = id.equals("hunt_ray") ? 1 : .75;
            Vec3 ray = end.subtract(origin);
            if (ray.lengthSqr() > 1e-6) {
                int[] near = level.players().stream().filter(p -> {
                    Vec3 mid = p.getBoundingBox().getCenter();
                    double u = mid.subtract(origin).dot(ray) / ray.lengthSqr();
                    if (u < 0 || u > 1) return false;
                    Vec3 foot = origin.add(ray.scale(u));
                    double d = mid.distanceTo(foot);
                    return d > radius && d <= radius + .5 && LeaderTargeting.isTarget(owner, p)
                            && level.clip(new ClipContext(foot, mid, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
                }).mapToInt(p -> p.getId()).toArray();
                if (near.length > 0) data.putIntArray("near", near);
            }
        }
        publish(true, sonic ? RayTiming.sonicLifetime(origin.distanceTo(end)) : id.equals("hunt_ray") ? 14 : 17);
    }

    private void publish(boolean fired, int life) {
        SkillVisuals.ray(owner, id.equals("hunt_ray") ? ThreatVisualEntity.LEADER : ThreatVisualEntity.BOSS,
                id, color, "ray:" + start, fired ? ThreatVisualEntity.IMPACT : ThreatVisualEntity.WARNING,
                origin, end.subtract(origin), life, data);
    }
}
