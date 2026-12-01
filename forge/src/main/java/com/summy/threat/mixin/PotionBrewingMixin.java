package com.summy.threat.mixin;

import com.summy.threat.potion.ThreatPotions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原版瓶型转换默认接受所有药水；排除仅饮用的品种。 */
@Mixin(PotionBrewing.class)
public abstract class PotionBrewingMixin {
	@Inject(method = "hasContainerMix", at = @At("HEAD"), cancellable = true)
	private static void summyThreat$drinkOnlyHasNoThrowableForm(ItemStack input, ItemStack ingredient,
			CallbackInfoReturnable<Boolean> cir) {
		if (summyThreat$isDrinkOnlyBottling(input, ingredient)) cir.setReturnValue(false);
	}

	@Inject(method = "mix", at = @At("HEAD"), cancellable = true)
	private static void summyThreat$keepDrinkOnlyPotionDrinkable(ItemStack ingredient, ItemStack input,
			CallbackInfoReturnable<ItemStack> cir) {
		if (summyThreat$isDrinkOnlyBottling(input, ingredient)) cir.setReturnValue(input);
	}

	@org.spongepowered.asm.mixin.Unique
	private static boolean summyThreat$isDrinkOnlyBottling(ItemStack input, ItemStack ingredient) {
		return (ingredient.is(Items.GUNPOWDER) || ingredient.is(Items.DRAGON_BREATH))
				&& ThreatPotions.isDrinkOnly(input);
	}
}
