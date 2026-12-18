package com.summy.threat.legendary;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/** 标签只给复用原版箭碰撞的实体扩容。特殊弹道必须有自己的运动入口。 */
final class MagneticProjectiles {
    private static final TagKey<EntityType<?>> ARROWS = tag("magnetic_arrows");
    private static final TagKey<EntityType<?>> EXCLUDED = tag("magnetic_excluded");
    private static final String NEW_TESTAMENT = "com.summy.reliquary.apocrypha.entity.NewTestamentArrow";
    private static final String CAT = "com.github.L_Ender.cataclysm.entity.projectile.";
    static final String GUARDIAN = CAT + "Ender_Guardian_Bullet_Entity";
    private static final Method BARRIER = lookup("com.summy.reliquary.effect.DivineIntervention",
            "blockProjectileImpact", Projectile.class, Vec3.class);
    private static final Method VISUAL = lookup(NEW_TESTAMENT, "isVisualOnly");
    private static final Method FIRED = lookup(CAT + "Ignis_Fireball_Entity", "getFired");

    private MagneticProjectiles() {}
    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("summy_threat", name));
    }
    private static Method lookup(String type, String name, Class<?>... params) {
        try {
            return Class.forName(type, false, MagneticProjectiles.class.getClassLoader()).getMethod(name, params);
        } catch (ReflectiveOperationException | LinkageError absent) { return null; }
    }
    static boolean rejectsOwner(Projectile p) {
        return p.getClass().getName().equals(NEW_TESTAMENT)
                || p.getClass().getName().equals("com.tacz.guns.entity.EntityKineticBullet")
                && (p.getOwner().isPassenger() || p.getOwner().isVehicle());
    }
    static boolean allowed(Projectile p) {
        if (p.getType().is(EXCLUDED) || !LegendaryActionConfig.modProjectiles()
                && p.getClass() != Arrow.class && p.getClass() != SpectralArrow.class) return false;
        if (!(p instanceof AbstractArrow arrow)) return true;
        if (arrow.isNoPhysics() || arrow instanceof ThrownTrident || !p.getType().is(ARROWS)) return false;
        if (p.getClass().getName().startsWith("blusunrize.immersiveengineering.") && !(p instanceof EngineeringProjectile)) return false;
        if (p.getClass().getName().equals(NEW_TESTAMENT)) {
            // 新约实箭基础伤害也为零。无法分辨是否已结算时一律放行。
            try { return VISUAL != null && Boolean.FALSE.equals(VISUAL.invoke(p)); }
            catch (ReflectiveOperationException | LinkageError failed) { return false; }
        }
        return arrow.getBaseDamage() > 0;
    }
    static boolean accelerating(Projectile p) {
        return switch (p.getClass().getName()) {
            case "com.Polarice3.Goety.common.entities.projectiles.SoulBullet" -> true;
            case CAT + "Ignis_Fireball_Entity" -> {
                try { yield FIRED != null && Boolean.TRUE.equals(FIRED.invoke(p)); }
                catch (ReflectiveOperationException | LinkageError failed) { yield false; }
            }
            default -> false;
        };
    }
    // 原弹即将跳过起点至球面的路径，先交还 SR 检查这一段，SR 自身按弹体去重。
    static boolean intercepted(Projectile p, Vec3 entry) {
        if (BARRIER == null) return false;
        try { return Boolean.TRUE.equals(BARRIER.invoke(null, p, entry)); }
        catch (ReflectiveOperationException | LinkageError failed) { return true; }
    }
}
