package com.summy.threat.mixin.iceandfire;

import com.summy.threat.combat.BossHardcodedDamageScaling;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = IceAndFireMixinPlugin.BUBBLE, remap = false)
abstract class SeaSerpentBubbleMixin {
	// 泡泡把直接来源填为海蛇本身，因此只在它原生的命中调用点调整伤害。
	@ModifyArg(method = IceAndFireMixinPlugin.HIT, at = @At(value = "INVOKE", target = IceAndFireMixinPlugin.HURT, remap = false),
			index = 1, remap = false, require = 1, allow = 1)
	private float summyThreat$scaleBubble(float amount) {
		return ((Projectile) (Object) this).getOwner() instanceof LivingEntity serpent
				? BossHardcodedDamageScaling.scaleFixed(serpent, amount) : amount;
	}
}
