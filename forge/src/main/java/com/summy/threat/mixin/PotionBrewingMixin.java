package com.summy.threat.mixin;

import com.summy.threat.potion.ThreatPotions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原版瓶型转换默认接受所有药水；只排除静域。 */
@Mixin(PotionBrewing.class)
public abstract class PotionBrewingMixin {
	@Inject(method = "hasContainerMix", at = @At("HEAD"), cancellable = true)
	private static void summyThreat$quietDomainHasNoThrowableForm(ItemStack input, ItemStack ingredient,
			CallbackInfoReturnable<Boolean> cir) {
		if (summyThreat$isQuietDomainBottling(input, ingredient)) cir.setReturnValue(false);
	}

	@Inject(method = "mix", at = @At("HEAD"), cancellable = true)
	private static void summyThreat$keepQuietDomainDrinkable(ItemStack ingredient, ItemStack input,
			CallbackInfoReturnable<ItemStack> cir) {
		if (summyThreat$isQuietDomainBottling(input, ingredient)) cir.setReturnValue(input);
	}

	@org.spongepowered.asm.mixin.Unique
	private static boolean summyThreat$isQuietDomainBottling(ItemStack input, ItemStack ingredient) {
		return (ingredient.is(Items.GUNPOWDER) || ingredient.is(Items.DRAGON_BREATH))
				&& ThreatPotions.isQuietDomain(input);
	}
}
