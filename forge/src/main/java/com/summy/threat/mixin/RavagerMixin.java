package com.summy.threat.mixin;

import com.summy.threat.combat.BossHardcodedDamageScaling;
import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** 咆哮与近战复用 mob_attack，只有咆哮常量需要补倍率。 */
@Mixin(Ravager.class)
public abstract class RavagerMixin {
	@ModifyConstant(method = "roar()V", constant = @Constant(floatValue = 6.0F))
	private float summyThreat$scaleRoar(float amount) {
		return BossHardcodedDamageScaling.scaleFixed((Ravager) (Object) this, amount);
	}
}
