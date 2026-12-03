package com.summy.threat.mixin;

import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.client.EquipmentAttributeTooltip;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class EquipmentAttributeTooltipMixin {
	/** 只整理原版提示读取的属性；接管提示的模组仍可自行读取和合并原始修饰符。 */
	@WrapOperation(method = "getTooltipLines", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;getAttributeModifiers(Lnet/minecraft/world/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;"))
	private Multimap<Attribute, AttributeModifier> summyThreat$summarizeArmor(ItemStack stack,
			EquipmentSlot slot, Operation<Multimap<Attribute, AttributeModifier>> original) {
		return EquipmentAttributeTooltip.summarizeArmor(stack, slot, original.call(stack, slot));
	}
}
