package com.summy.threat.mixin;

import com.summy.threat.legendary.MagneticArrowStep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import com.summy.threat.legendary.MagneticFlight;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.Vec3;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AbstractArrow.class)
abstract class MagneticArrowMixin implements MagneticArrowStep {
    @Shadow protected boolean inGround;
    @Shadow protected abstract boolean canHitEntity(Entity entity);
    @Unique private double summyThreat$fraction = 1;
    @Unique private Vec3 summyThreat$full;

    @Override public Vec3 summyThreat$guidedVelocity() {
        return MagneticFlight.guided((AbstractArrow) (Object) this) ? summyThreat$full : null;
    }

    // 两次读取分别决定碰撞终点和实际位移。命中函数仍然读原弹的完整速度。
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/projectile/AbstractArrow;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 summyThreat$steer(Vec3 v) {
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        summyThreat$fraction = inGround || arrow.level().isClientSide ? 1 : MagneticFlight.turn(arrow, this::canHitEntity);
        summyThreat$full = arrow.getDeltaMovement();
        return summyThreat$fraction == 1 ? summyThreat$full : summyThreat$full.scale(summyThreat$fraction);
    }
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/projectile/AbstractArrow;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 summyThreat$remaining(Vec3 v) {
        if (v != summyThreat$full) summyThreat$fraction = 1;
        return summyThreat$fraction == 1 ? v : v.scale(summyThreat$fraction);
    }
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 summyThreat$drag(Vec3 v, double drag, Operation<Vec3> original) {
        return original.call(summyThreat$fraction < 1 ? summyThreat$full : v, drag);
    }
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;canHarmPlayer(Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean summyThreat$marked(Player shooter, Player victim, Operation<Boolean> original) {
        return MagneticFlight.marked((AbstractArrow) (Object) this, victim) || original.call(shooter, victim);
    }
}
