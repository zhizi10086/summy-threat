package com.summy.threat.mixin.cataclysm;

import com.summy.threat.combat.CataclysmLeaderDamage;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** HoldAttack 中唯一的 1.0F 是上马判定；保留同方法第二次 hurt 的属性倍率。 */
@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.AcropolisMonsters.Clawdian_Entity", remap = false)
public abstract class ClawdianGrabMixin {
	@ModifyConstant(method = "HoldAttack(FFFFI)V", constant = @Constant(floatValue = 1.0F), allow = 1)
	private float summyThreat$scaleGrab(float amount) {
		return CataclysmLeaderDamage.scaleGrab((LivingEntity) (Object) this, amount);
	}
}
