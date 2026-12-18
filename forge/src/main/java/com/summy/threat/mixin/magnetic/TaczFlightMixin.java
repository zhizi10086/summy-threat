package com.summy.threat.mixin.magnetic;

import com.summy.threat.legendary.MagneticFlight;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 不代算枪械伤害或爆头。跳过已到期的定时爆炸，原生碰撞与位移共用剩余行程。 */
@Pseudo
@Mixin(targets = "com.tacz.guns.entity.EntityKineticBullet", remap = false)
abstract class TaczFlightMixin {
    @Inject(method = "onBulletTick()V", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/tacz/guns/entity/EntityKineticBullet;m_20182_()Lnet/minecraft/world/phys/Vec3;"))
    private void summyThreat$beforeRay(CallbackInfo ci) {
        MagneticFlight.independent((Projectile) (Object) this);
    }
    // 穿透弹仍按原生列表处理后续目标，但不能在下一刻折返再次攻击。
    @Inject(method = "onHitEntity", at = @At("RETURN"))
    private void summyThreat$afterImpact(CallbackInfo ci) {
        MagneticFlight.consumed((Projectile) (Object) this);
    }
    @Inject(method = "m_8119_()V", at = @At(value = "FIELD",
            target = "Lcom/tacz/guns/entity/EntityKineticBullet;friction:F"))
    private void summyThreat$beforeDrag(CallbackInfo ci) {
        MagneticFlight.finishStep((Projectile) (Object) this);
    }
}
