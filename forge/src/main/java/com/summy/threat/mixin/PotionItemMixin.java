package com.summy.threat.mixin;

import com.summy.threat.potion.QuietDomain;
import com.summy.threat.potion.ThreatPotions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 修复堆叠药水饮用后，背包满时空瓶被原版逻辑丢弃的问题。 */
@Mixin(PotionItem.class)
public abstract class PotionItemMixin {
	/** 固定场地由实际饮用种下；指令加图标或投掷瓶不会创建区域。 */
	@Inject(method = "finishUsingItem", at = @At("HEAD"))
	private void summyThreat$activateQuietDomain(ItemStack stack, Level level, LivingEntity entity,
			CallbackInfoReturnable<ItemStack> cir) {
		if (entity instanceof ServerPlayer player && stack.is(Items.POTION) && ThreatPotions.isQuietDomain(stack)) {
			QuietDomain.activate(player, ThreatPotions.QUIET_DOMAIN.normal().getEffects().get(0).getDuration());
		}
	}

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
