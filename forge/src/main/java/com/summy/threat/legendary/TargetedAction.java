package com.summy.threat.legendary;

import com.summy.threat.combat.SkillHostility;
import com.summy.threat.network.ModNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.tags.DamageTypeTags;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.lang.reflect.Method;
import java.util.*;

/** 每个目标仅一份点名。动作实例保留到效果结束，常规技能只在前摇期间让位。 */
public final class TargetedAction implements LegendaryActionInstance {
    private static final Map<UUID, TargetedAction> CLAIMS = new LinkedHashMap<>();
    private static final Map<UUID, Long> RECOVERY = new HashMap<>(), IMMUNITY = new HashMap<>();
    private static final Method DOWN = downMethod();
    private static long nextId;
    final LegendaryActionContext ctx;
    final ServerPlayer player;
    final long id = ++nextId;
    final double radius;
    final int windup, duration;
    final boolean field;
    private final ActionMath.Escape escape = new ActionMath.Escape();
    private final long started;
    private int distant, presses;
    private ThreatVisualEntity visual;
    private boolean active, closed;
    private Vec3 frozen, chest;
    Vec3 center;
    private long until;

    private static Method downMethod() {
        try {
            return Class.forName("net.blay09.mods.hardcorerevival.api.HardcoreRevivalAPI", false,
                    TargetedAction.class.getClassLoader()).getMethod("isKnockedOut", Player.class);
        } catch (ReflectiveOperationException | LinkageError absent) { return null; }
    }

    private static boolean legal(LivingEntity owner, ServerPlayer p) {
        if (p instanceof FakePlayer || !p.isAlive() || p.isRemoved() || p.hasDisconnected()
                || SkillHostility.excludedPlayer(p) || p.level() != owner.level()) return false;
        try { return DOWN == null || !Boolean.TRUE.equals(DOWN.invoke(null, p)); }
        catch (ReflectiveOperationException | LinkageError failed) { return false; }
    }

    private static boolean free(ServerPlayer p, LegendaryActionId action) {
        UUID key = p.getUUID();
        long now = p.level().getGameTime();
        return !CLAIMS.containsKey(key) && now >= RECOVERY.getOrDefault(key, 0L)
                && (action != LegendaryActionId.BINDING_SEAL || now >= IMMUNITY.getOrDefault(key, 0L));
    }

    static LivingEntity choose(LivingEntity owner, LegendaryActionId action) {
        return find(owner, action, false);
    }
    static LivingEntity availableTarget(LivingEntity owner, LegendaryActionId action) {
        return find(owner, action, true);
    }
    private static LivingEntity find(LivingEntity owner, LegendaryActionId action, boolean casting) {
        LivingEntity current = SkillHostility.currentTarget(owner);
        double limit = casting ? Math.pow(new LegendaryActionContext((ServerLevel) owner.level(), owner,
                current, action, owner.position(), false).parameters().get("range", 32), 2) : Double.MAX_VALUE;
        double best = limit;
        ServerPlayer candidate = null;
        for (ServerPlayer p : ((ServerLevel) owner.level()).players()) {
            double d = owner.distanceToSqr(p);
            if ((p != current && d > best) || !SkillHostility.hates(owner, p) || !legal(owner, p)) continue;
            if (casting && (!free(p, action) || !owner.hasLineOfSight(p))) continue;
            if (d > limit) continue;
            if (p == current) return p;
            candidate = p;
            best = d;
        }
        return candidate;
    }

    static LegendaryActionInstance start(LegendaryActionContext c) {
        if (!(c.target() instanceof ServerPlayer p) || !legal(c.owner(), p) || !free(p, c.action())
                || !c.test() && (!SkillHostility.hates(c.owner(), p) || !c.owner().hasLineOfSight(p)
                || c.owner().distanceTo(p) > c.parameters().get("range", 32))) return null;
        TargetedAction action = new TargetedAction(c, p);
        CLAIMS.put(p.getUUID(), action);
        return action;
    }

    private TargetedAction(LegendaryActionContext c, ServerPlayer p) {
        ctx = c;
        player = p;
        center = anchor();
        started = c.level().getGameTime();
        field = c.action() == LegendaryActionId.MAGNETIC_FIELD;
        radius = c.parameters().get("radius", field ? 4.5 : 0.9);
        windup = field ? c.parameters().ticks("windup_ticks", 40) : 34;
        duration = c.parameters().ticks("duration_ticks", field ? 200 : 240);
    }

    public static boolean windingUp(LivingEntity owner) {
        for (var a : CLAIMS.values()) if (a.ctx.owner() == owner && !a.active) return true;
        return false;
    }
    static Collection<TargetedAction> claims() { return CLAIMS.values(); }
    boolean live() { return active && !closed && ctx.level().getGameTime() < until; }
    static TargetedAction seal(LivingEntity victim) {
        if (!(victim instanceof ServerPlayer)) return null;
        var a = CLAIMS.get(victim.getUUID());
        return a != null && a.player == victim && !a.field && a.live() ? a : null;
    }
    public static boolean bound(LivingEntity victim) { return seal(victim) != null; }
    public static boolean immobile(Player player) {
        return player.level().isClientSide ? SealClient.locked(player) : bound(player);
    }
    public static void release(Player p) {
        var a = seal(p);
        if (a != null) a.close();
    }
    public static float amplify(Player target, DamageSource source, float amount) {
        var a = seal(target);
        if (a == null || !(source.getEntity() instanceof LivingEntity attacker) || attacker == target
                || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.BYPASSES_RESISTANCE)
                || com.summy.threat.ability.AbilityEffects.secondaryHit()) return amount;
        boolean combat = source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.SONIC_BOOM)
                || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)
                || com.summy.threat.equipment.ThreatHitContext.current(target, source) != null;
        return combat ? (float) (amount * (1 + a.ctx.parameters().get("vulnerability", .15))) : amount;
    }
    // 保护模组取消首碰时，弹体即使幸存也不能再折返重试。
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.MONITOR, receiveCanceled = true)
    public static void cancelledImpact(net.minecraftforge.event.entity.ProjectileImpactEvent event) {
        if (event.isCanceled()) MagneticFlight.consumed(event.getProjectile());
    }
    @SubscribeEvent public static void knockback(net.minecraftforge.event.entity.living.LivingKnockBackEvent e) {
        if (e.getEntity() instanceof Player p && immobile(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void teleport(net.minecraftforge.event.entity.EntityTeleportEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !bound(p)) return;
        if (e instanceof net.minecraftforge.event.entity.EntityTeleportEvent.TeleportCommand) release(p);
        else if (e.isCancelable()) e.setCanceled(true);
    }
    // 实体碰撞早于服务端刻末调度；首个有效刻也要在原弹移动前成场。
    boolean fieldReady() {
        if (!field || closed) return false;
        if (active) return live();
        if (ctx.level().getGameTime() < started + windup || !legal(ctx.owner(), player)
                || !ctx.owner().isAlive() || ctx.owner().level() != ctx.level()
                || !ctx.test() && (ctx.owner().isAlliedTo(player) || !SkillHostility.hates(ctx.owner(), player)
                || !ctx.owner().hasLineOfSight(player))) return false;
        active = true;
        until = started + windup + duration;
        // 异常退出也预留完整冷却，正常退出按实际结束刻修正。
        if (!ctx.test()) LegendaryActionState.markStarted(ctx.owner(), until, ctx.parameters().ticks("cooldown_ticks", 600));
        return live();
    }

    // 锁链视觉目标锚定人物几何中心，避免指向手臂或肩侧。
    Vec3 anchor() { return player.position().add(0, player.getBbHeight() * 0.5, 0); }

    @Override public boolean tick(LegendaryActionContext c, int ignored) {
        long now = c.level().getGameTime();
        int age = (int) (now - started);
        if (closed || !legal(c.owner(), player) || !c.owner().isAlive() || c.owner().level() != c.level()
                || !c.test() && c.owner().isAlliedTo(player) || active && now >= until) return false;
        if (!active && !c.test() && (!SkillHostility.hates(c.owner(), player)
                || (field || age < 20) && !c.owner().hasLineOfSight(player))) return false;
        if (field) {
            center = anchor();
            if (age >= windup) {
                if (!fieldReady()) return false;
                distant = c.owner().distanceToSqr(player) > 4096 ? distant + 1 : 0;
                if (distant >= 20) return false;
            }
        } else {
            if (age >= 20 && frozen == null) {
                // 平视时常看不见脚下圆圈，冻结刻单独提示受术者。
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("summy_threat.seal.dodge")
                        .withStyle(net.minecraft.ChatFormatting.GOLD), true);
                frozen = player.position();
                chest = anchor();
            }
            if (!active && age >= windup) {
                if (!ActionMath.hits(player.position().subtract(frozen), radius)
                        || c.level().clip(new ClipContext(c.owner().getEyePosition(), chest, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, c.owner())).getType() != HitResult.Type.MISS) return false;
                active = true;
                until = started + windup + duration;
                player.displayClientMessage(net.minecraft.network.chat.Component.empty(), true);
                if (player.containerMenu != player.inventoryMenu) player.closeContainer();
                player.stopUsingItem();
                player.stopRiding();
                player.stopFallFlying();
                player.setSprinting(false);
                player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
                player.hurtMarked = true;
            }
            center = active || frozen == null ? player.position() : frozen;
            if (active) ModNetwork.binding(player, id, (int) (until - now), escape.at(now), escape.side());
        }
        // 用独立场地代理，施法者死亡后仍能在最后位置播完断链。进度取源刻，不依赖实体跟踪开始时间。
        if (visual == null || visual.isRemoved()) {
            visual = ThreatVisualEntity.spawnGround(c.level(), c.action(), center, 3, (float) radius, 0, 1);
            if (visual != null) {
                visual.setSkillTarget(player.getId());
                var data = visual.controlData().copy();
                data.putInt("caster", c.owner().getId());
                data.putInt("windup", windup);
                visual.controlData(data);
            }
        }
        if (visual != null) {
            if (chest != null && !visual.controlData().contains("lockX")) {
                var data = visual.controlData().copy();
                point(data, "lock", chest);
                visual.controlData(data);
            }
            visual.refreshSkill(active ? ThreatVisualEntity.ACTIVE : ThreatVisualEntity.WARNING,
                    center, (float) radius, age, 1, frozen == null ? 0 : age >= 32 ? 2 : 1,
                    c.owner().getEyePosition().subtract(center), 3);
        }
        return true;
    }

    private static void point(net.minecraft.nbt.CompoundTag data, String name, Vec3 p) {
        data.putDouble(name + "X", p.x);
        data.putDouble(name + "Y", p.y);
        data.putDouble(name + "Z", p.z);
    }

    // 只同步原弹的真实折点与实伤，不按瞄准方向猜测；限制同屏弹幕的表现开销。
    void shot(int projectile, Vec3 from, Vec3 at, boolean hit) {
        if (visual == null || visual.isRemoved()) return;
        var data = visual.controlData().copy();
        var events = data.getList("shots", net.minecraft.nbt.Tag.TAG_COMPOUND);
        int age = (int)(ctx.level().getGameTime() - started);
        while (!events.isEmpty() && (events.size() >= 12 || age - events.getCompound(0).getInt("at") > 8)) events.remove(0);
        var e = new net.minecraft.nbt.CompoundTag();
        e.putInt("at", age);
        e.putInt("id", projectile);
        e.putBoolean("hit", hit);
        point(e, "p", at);
        point(e, "from", from);
        events.add(e);
        data.put("shots", events);
        visual.controlData(data);
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.MONITOR)
    public static void impact(net.minecraftforge.event.entity.living.LivingDamageEvent e) {
        if (e.getAmount() > 0 && e.getEntity() instanceof ServerPlayer p
                && e.getSource().getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile shot
                && !e.getSource().is(DamageTypeTags.IS_EXPLOSION) && MagneticFlight.marked(shot, p)) {
            var a = CLAIMS.get(p.getUUID());
            Vec3 start = shot.position();
            Vec3 hit = p.getBoundingBox().clip(start, start.add(shot.getDeltaMovement())).orElse(a.anchor());
            a.shot(shot.getId(), start, hit, true);
        }
    }

    public static void input(ServerPlayer player, long token, int sequence, int side) {
        var a = seal(player);
        if (a == null || a.id != token) return;
        long now = player.level().getGameTime();
        if (!a.escape.press(sequence, side, now)) return;
        if (a.visual != null) {
            var data = a.visual.controlData().copy();
            data.putInt("press", (int)(now - a.started));
            data.putInt("count", ++a.presses);
            a.visual.controlData(data);
        }
        if (a.escape.at(now) == 80) a.close(true);
    }

    @Override public void stop(LegendaryActionContext c, StopReason reason) { close(); }
    private void close() { close(false); }
    private void close(boolean escaped) {
        if (closed) return;
        closed = true;
        UUID key = player.getUUID();
        CLAIMS.remove(key, this);
        long now = ctx.level().getGameTime();
        if (field && !ctx.test() && ctx.owner().isAlive() && LegendaryActionState.selection(ctx.owner()) == ctx.action()) {
            LegendaryActionState.markStarted(ctx.owner(), now, active ? ctx.parameters().ticks("cooldown_ticks", 600)
                    : ctx.parameters().ticks("retry_ticks", 100));
        }
        if (!field && !active && frozen != null && !player.hasDisconnected())
            player.displayClientMessage(net.minecraft.network.chat.Component.empty(), true);
        if (active) {
            RECOVERY.put(key, now + 40);
            if (!field) {
                IMMUNITY.put(key, now + ctx.parameters().ticks("immunity_ticks", 240));
                // 终包沿用进度字段：仅主动挣脱带满条，到期和中断均不得触发成功反馈。
                if (!player.hasDisconnected()) ModNetwork.binding(player, id, 0, escaped ? 80 : 0, 0);
            }
        }
        if (visual != null && !visual.isRemoved()) {
            if (visual.phase() == ThreatVisualEntity.ACTIVE) visual.releaseControl();
            else visual.discard();
        }
    }
    static void expire(long now) {
        if (now % 40 != 0) return;
        RECOVERY.values().removeIf(end -> end <= now);
        IMMUNITY.values().removeIf(end -> end <= now);
    }
    static void reset() {
        CLAIMS.clear();
        RECOVERY.clear();
        IMMUNITY.clear();
        MagneticFlight.clear();
    }
}
