package com.summy.threat.mixin.magnetic;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.summy.threat.legendary.MagneticFlight;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** 仅在单弹的碰撞筛选中放开被点名的射手；射手、坐骑和其他实体的关系保持原样。 */
@Pseudo
@Mixin(targets = "com.tacz.guns.util.EntityUtil", remap = false)
abstract class TaczCollisionMixin {
    @ModifyExpressionValue(method = {"findEntityOnPath", "findEntitiesOnPath"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/Projectile;m_19749_()Lnet/minecraft/world/entity/Entity;"))
    private static Entity summyThreat$filterOwner(Entity owner, Projectile bullet) {
        return owner != null && !owner.isPassenger() && !owner.isVehicle() && MagneticFlight.marked(bullet, owner) ? null : owner;
    }
}
