package com.summy.threat.mixin.cataclysm;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.summy.threat.potion.ThreatPotions;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.effects.EffectAbyssal_Burn", remap = false)
public abstract class AbyssalBurnAnchoringMixin {
	/** 保留烧灼伤害，仅让已定界的目标跳过后续随机传送分支。 */
	@ModifyExpressionValue(method = "m_6742_(Lnet/minecraft/world/entity/LivingEntity;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private boolean summyThreat$allowBurnTeleport(boolean damageLanded, LivingEntity victim) {
		return damageLanded && !ThreatPotions.isAnchored(victim);
	}
}
