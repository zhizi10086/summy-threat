package com.summy.threat.mixin;

import com.summy.threat.equipment.ArmorDurabilityProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 在 Unbreaking 随机处理之前限制 II 阶护甲原始耐久损失。 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@ModifyVariable(method = "hurt", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private int summyThreat$capArmorDurabilityLoss(int amount, int originalAmount,
			RandomSource random, ServerPlayer player) {
		return ArmorDurabilityProtection.capFor((ItemStack) (Object) this, amount, player);
	}

	/** 原版药水瓶可在背包中堆叠，酿造台各槽仍由原版容器限制为单瓶。 */
	@Inject(method = "getMaxStackSize", at = @At("RETURN"), cancellable = true)
	private void summyThreat$stackVanillaPotionBottles(CallbackInfoReturnable<Integer> cir) {
		Item item = ((ItemStack) (Object) this).getItem();
		if (item == Items.POTION || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) {
			cir.setReturnValue(16);
		}
	}
}
