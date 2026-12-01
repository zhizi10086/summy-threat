package com.summy.threat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.summy.threat.reward.BattleExperienceOrbs;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin {
	// 整额球属于独立发放；原版的合并查询不得把不同轮次或来源并到一起。
	@Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;II)Z", at = @At("HEAD"), cancellable = true)
	private static void summyThreat$excludeBattleCandidates(ExperienceOrb orb, int group, int value,
			CallbackInfoReturnable<Boolean> result) {
		if (BattleExperienceOrbs.owns(orb)) result.setReturnValue(false);
	}

	@Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;)Z", at = @At("HEAD"), cancellable = true)
	private void summyThreat$excludeBattleSources(ExperienceOrb orb, CallbackInfoReturnable<Boolean> result) {
		if (BattleExperienceOrbs.owns((ExperienceOrb) (Object) this)) result.setReturnValue(false);
	}

	// Forge 递归时原本继续读取整颗球的面值，后续装备只能花剩下的预算。
	@ModifyExpressionValue(method = "repairPlayerItems(Lnet/minecraft/world/entity/player/Player;I)I",
			at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
					target = "Lnet/minecraft/world/entity/ExperienceOrb;value:I"), require = 1, allow = 1)
	private int summyThreat$useRemainingRepairBudget(int value, @Local(argsOnly = true) int remaining) {
		return BattleExperienceOrbs.owns((ExperienceOrb) (Object) this) ? remaining : value;
	}

	// 按实际修补比例扣账；不足一整点的耐久也占一整点经验，避免跨装备重复使用零头。
	@ModifyExpressionValue(method = "repairPlayerItems(Lnet/minecraft/world/entity/player/Player;I)I",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ExperienceOrb;durabilityToXp(I)I"),
			require = 1, allow = 1)
	private int summyThreat$chargeActualRepairCost(int original, @Local ItemStack stack,
			@Local(index = 5) int repaired, @Local(argsOnly = true) int remaining) {
		if (!BattleExperienceOrbs.owns((ExperienceOrb) (Object) this)) return original;
		return Math.min(remaining, Math.max(1, (int) Math.ceil(repaired / (double) stack.getXpRepairRatio())));
	}
}
