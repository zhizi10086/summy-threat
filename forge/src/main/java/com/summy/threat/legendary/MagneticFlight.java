package com.summy.threat.legendary;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.core.particles.ParticleTypes;
import java.util.*;
import java.util.function.Predicate;

/** 改的是原弹碰撞前的方向，不模拟命中，也不更改射手。 */
public final class MagneticFlight {
    private MagneticFlight() {}
    private static final Map<Projectile, Long> OWNED = new WeakHashMap<>();
    private record Remaining(Vec3 step, Vec3 full) {}
    private static final Map<Projectile, Remaining> STEPS = new IdentityHashMap<>();
    static void clear() { OWNED.clear(); STEPS.clear(); }

    // 灾变同时以速度计算碰撞和位置；只截短入场这一刻，不把短行程带进下一刻的加速。
    static void shortenStep(Projectile p, double fraction) {
        if (fraction >= 1) return;
        Vec3 full = p.getDeltaMovement(), step = full.scale(fraction);
        p.setDeltaMovement(step);
        STEPS.put(p, new Remaining(step, full));
    }
    // 原版火球、Iron 法术先移动再计算下一刻速度。只把完整速度交给阻力、重力和加速。
    public static Vec3 fullSpeed(Projectile p, Vec3 step) {
        if (p.level().isClientSide || STEPS.isEmpty()) return step;
        Remaining r = STEPS.remove(p);
        return r != null && step == r.step() ? r.full() : step;
    }
    public static void finishStep(Projectile p) {
        Vec3 v = p.getDeltaMovement(), full = fullSpeed(p, v);
        if (v != full) p.setDeltaMovement(full);
    }
    static void finishSteps() {
        if (STEPS.isEmpty()) return;
        STEPS.forEach((p, v) -> {
            // 命中、反弹或其它模组已经改速时尊重后续结果。
            if (!p.isRemoved() && p.getDeltaMovement() == v.step()) p.setDeltaMovement(v.full());
        });
        STEPS.clear();
    }

    private static TargetedAction tracking(Projectile p) {
        Long token = OWNED.get(p);
        if (token == null) return null;
        for (var a : TargetedAction.claims()) {
            if (a.id == token && a.ctx.level() == p.level() && a.live() && !a.player.isRemoved() && a.player.isAlive()
                    && a.player.level() == p.level() && a.ctx.owner().level() == p.level()
                    && !a.player.isSpectator() && !a.player.isCreative() && a.ctx.owner().isAlive()) return a;
        }
        return null;
    }
    public static boolean guided(Projectile p) {
        return !p.level().isClientSide && tracking(p) != null;
    }
    public static void independent(Projectile p) {
        if (p.level().isClientSide || TargetedAction.claims().isEmpty()) return;
        switch (p.getClass().getName()) {
            case "com.tacz.guns.entity.EntityKineticBullet",
                 "io.redspace.ironsspellbooks.entity.spells.firebolt.FireboltProjectile",
                 "io.redspace.ironsspellbooks.entity.spells.magic_arrow.MagicArrowProjectile" ->
                    shortenStep(p, turn(p, e -> e != p.getOwner() && e.canBeHitByProjectile()));
        }
    }
    public static boolean marked(Projectile p, Entity target) {
        if (p.level().isClientSide) return false;
        var a = tracking(p);
        return a != null && a.player == target;
    }
    public static void consumed(Projectile p) {
        if (!p.level().isClientSide && OWNED.containsKey(p)) OWNED.put(p, -1L);
    }
    private static boolean blocked(Projectile p, Vec3 at, Predicate<Entity> canHit) {
        Vec3 from = p.position();
        if (from.distanceToSqr(at) < 1e-10) return false;
        if (from.distanceToSqr(at) > 256 * 256 || !p.level().hasChunksAt(p.blockPosition(), net.minecraft.core.BlockPos.containing(at))) return true;
        if (p.level().clip(new ClipContext(from, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p))
                .getType() != HitResult.Type.MISS) return true;
        return ProjectileUtil.getEntityHitResult(p.level(), p, from, at,
                p.getBoundingBox().expandTowards(at.subtract(from)).inflate(1), canHit) != null;
    }
    // 只在灾变的发射段切入，不破坏弹幕成形时的预置位置。
    private static final ClassValue<Optional<java.lang.reflect.Field>> FIRED = new ClassValue<>() {
        protected Optional<java.lang.reflect.Field> computeValue(Class<?> type) {
            try {
                var f = type.getDeclaredField("fired");
                if (f.trySetAccessible()) return Optional.of(f);
            } catch (ReflectiveOperationException | SecurityException ignored) {}
            return Optional.empty();
        }
    };
    public static void bullet(Entity e, Predicate<Entity> test) {
        if (e.level().isClientSide || TargetedAction.claims().isEmpty() || !(e instanceof AbstractHurtingProjectile p)) return;
        if (MagneticProjectiles.accelerating(p)) {
            shortenStep(p, turn(p, test));
            return;
        }
        if (!e.getClass().getName().equals(MagneticProjectiles.GUARDIAN)) return;
        var fired = FIRED.get(e.getClass());
        try {
            if (fired.isPresent() && fired.get().getBoolean(e)) {
                shortenStep(p, turn(p, test));
            }
        } catch (IllegalAccessException ignored) {}
    }

    public static double turn(Projectile p, Predicate<Entity> test) {
        if (!(p.level() instanceof ServerLevel level) || TargetedAction.claims().isEmpty() || p.isRemoved()) return 1;
        if (!MagneticProjectiles.allowed(p)) return 1;
        Vec3 origin = p.position(), v = p.getDeltaMovement();
        double speed = v.length();
        if (!Double.isFinite(speed) || speed < 1e-6) return 1;
        TargetedAction selected = tracking(p);
        double entry = 0;
        if (selected == null) {
            if (OWNED.containsKey(p)) return 1;
            double first = Double.POSITIVE_INFINITY, nearest = Double.POSITIVE_INFINITY;
            for (var a : TargetedAction.claims()) {
                if (!a.field || a.ctx.level() != level || !a.fieldReady() || a.player.isRemoved() || !a.player.isAlive()
                        || a.player.isCreative() || a.player.isSpectator() || !a.ctx.owner().isAlive()) continue;
                Vec3 center = a.anchor();
                Vec3 before = a.center;
                Vec3 rel = origin.subtract(before);
                double t = ActionMath.entry(rel, v.subtract(center.subtract(before)), a.radius);
                if (!Double.isFinite(t)) continue;
                double d = a.player == p.getOwner() ? -1 : rel.lengthSqr();
                if (t < first || t == 0 && first == 0 && d < nearest) {
                    selected = a;
                    first = t;
                    nearest = d;
                }
            }
            if (selected == null) return 1;
            entry = first;
            // 新约命中回调也会直接丢弃射向自己的箭，不能另补一笔伤害。
            if (p.getOwner() == selected.player && MagneticProjectiles.rejectsOwner(p)) return 1;
            if (p.getOwner() == selected.player && p.tickCount <= 3) {
                Vec3 rel = origin.subtract(selected.anchor());
                if (rel.lengthSqr() < 6.25) {
                    double b = rel.dot(v);
                    double exit = (Math.sqrt(b*b + v.lengthSqr() * (6.25 - rel.lengthSqr())) - b) / v.lengthSqr();
                    if (exit > 1) return 1;
                    entry = Math.max(entry, exit);
                }
            }
            Vec3 point = origin.add(v.scale(entry));
            if (blocked(p, point, test)) return 1;
            if (entry > 0 && MagneticProjectiles.intercepted(p, point)) {
                if (p.isRemoved()) p.setDeltaMovement(Vec3.ZERO);
                return 1;
            }
            OWNED.put(p, selected.id);
            p.setPos(point);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 7, .08, .08, .08, .02);
        }
        Vec3 to = selected.anchor().subtract(p.position());
        if (to.lengthSqr() > 1e-10) p.setDeltaMovement(to.normalize().scale(speed));
        p.hasImpulse = true;
        return 1 - entry;
    }

    /** 只在本场标记者受击时替换本笔归因，难度标记沿用原伤源。 */
    public static DamageSource source(Entity victim, DamageSource source) {
        if (!(source.getDirectEntity() instanceof Projectile p) || !marked(p, victim)
                || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return source;
        TargetedAction a = tracking(p);
        if (a == null || a.ctx.test()) return source;
        return new Redirected(source, p, a.ctx.owner());
    }
    public static final class Redirected extends DamageSource {
        private final boolean difficulty;
        private Redirected(DamageSource original, Projectile p, Entity caster) {
            super(original.typeHolder(), p, caster, original.sourcePositionRaw());
            difficulty = original.scalesWithDifficulty();
        }
        @Override public boolean scalesWithDifficulty() { return difficulty; }
    }
}
