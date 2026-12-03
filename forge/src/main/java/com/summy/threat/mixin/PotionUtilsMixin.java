package com.summy.threat.mixin;

import com.summy.threat.potion.ThreatPotions;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** 饮用专属药水被指令放入其他瓶型时，不携带标准药效。 */
@Mixin(PotionUtils.class)
public abstract class PotionUtilsMixin {
	@Inject(method = "getPotion(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/alchemy/Potion;",
			at = @At("RETURN"), cancellable = true)
	private static void summyThreat$restrictDrinkOnlyBottle(ItemStack stack, CallbackInfoReturnable<Potion> cir) {
		if (summyThreat$isInvalidBottle(stack, cir.getReturnValue())) cir.setReturnValue(Potions.EMPTY);
	}

	@Inject(method = "getMobEffects", at = @At("RETURN"), cancellable = true)
	private static void summyThreat$restrictDrinkOnlyEffects(ItemStack stack,
			CallbackInfoReturnable<List<MobEffectInstance>> cir) {
		if (summyThreat$isInvalidBottle(stack, PotionUtils.getPotion(stack.getTag()))) {
			cir.setReturnValue(PotionUtils.getCustomEffects(stack));
		}
	}

	@Unique
	private static boolean summyThreat$isInvalidBottle(ItemStack stack, Potion potion) {
		return !stack.is(Items.POTION) && ThreatPotions.isDrinkOnly(potion);
	}
}
