package com.summy.threat.mixin;

import com.summy.threat.reward.BattleExperienceOrbs;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin {
	// 原版的合并查询不得把聚合组与熔炉、交易等来源的球混到一起。
	@Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;II)Z", at = @At("HEAD"), cancellable = true)
	private static void summyThreat$excludeBattleCandidates(ExperienceOrb orb, int group, int value,
			CallbackInfoReturnable<Boolean> result) {
		if (BattleExperienceOrbs.owns(orb)) result.setReturnValue(false);
	}

	@Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;)Z", at = @At("HEAD"), cancellable = true)
	private void summyThreat$excludeBattleSources(ExperienceOrb orb, CallbackInfoReturnable<Boolean> result) {
		if (BattleExperienceOrbs.owns((ExperienceOrb) (Object) this)) result.setReturnValue(false);
	}
}
