package com.summy.threat.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 修复堆叠药水饮用后，背包满时空瓶被原版逻辑丢弃的问题。 */
@Mixin(PotionItem.class)
public abstract class PotionItemMixin {
	@Redirect(method = "finishUsingItem",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean summyThreat$returnBottleWhenInventoryFull(Inventory inventory, ItemStack bottle,
			ItemStack potionStack, Level level, LivingEntity entity) {
		boolean added = inventory.add(bottle);
		if (!added && !level.isClientSide && entity instanceof Player player) {
			player.drop(bottle, false);
		}
		return added;
	}
}
