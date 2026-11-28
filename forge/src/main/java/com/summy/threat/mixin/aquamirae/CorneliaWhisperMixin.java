package com.summy.threat.mixin.aquamirae;

import com.summy.threat.combat.BossHardcodedDamageScaling;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = AquamiraeMixinPlugin.CORNELIA_CLASS, remap = false)
public abstract class CorneliaWhisperMixin {

	// 只缩放深渊低语固定的 8 点，保留无归属魔法伤源和分割者的半血公式。
	@ModifyConstant(method = AquamiraeMixinPlugin.NATIVE_SWING, constant = @Constant(floatValue = 8.0F), allow = 1)
	private float summyThreat$scaleWhisper(float amount) {
		return BossHardcodedDamageScaling.scaleFixed((LivingEntity) (Object) this, amount);
	}
}
