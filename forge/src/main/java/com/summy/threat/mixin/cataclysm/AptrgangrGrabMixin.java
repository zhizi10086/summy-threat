package com.summy.threat.mixin.cataclysm;

import com.summy.threat.combat.CataclysmLeaderDamage;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** ChargeGrab 的唯一浮点参数是抓取入口伤害；坐骑上的属性重击另走原逻辑。 */
@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.Draugar.Aptrgangr_Entity", remap = false)
public abstract class AptrgangrGrabMixin {
	@ModifyVariable(method = "ChargeGrab(DDDFIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private float summyThreat$scaleGrab(float amount) {
		return CataclysmLeaderDamage.scaleGrab((LivingEntity) (Object) this, amount);
	}
}
