package com.summy.threat.equipment;

import com.summy.threat.Config;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.UUID;

/** I 阶卓越武器的物品级固定攻速；对实际使用该物品的实体同样生效。 */
public final class EximusWeaponAttributes {
	private static final UUID FIXED_ATTACK_SPEED =
			UUID.fromString("6f5c1a2e-0019-4a0b-9d1e-000000000901");

	public static void refresh(net.minecraft.world.entity.LivingEntity entity) {
		var instance = entity.getAttribute(Attributes.ATTACK_SPEED);
		if (instance == null) return;
		instance.removeModifier(FIXED_ATTACK_SPEED);
		var stack = entity.getMainHandItem();
		if (EximusEquipmentData.upgradeLevel(stack) == 0) return;
		stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED).stream()
				.filter(value -> value.getId().equals(FIXED_ATTACK_SPEED)).findFirst().ifPresent(instance::addTransientModifier);
	}

	private EximusWeaponAttributes() {
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onItemAttributes(ItemAttributeModifierEvent event) {
		if (!Config.SPEC.isLoaded() || !ScriptedEquipmentRules.current().equipmentEnabled()
				|| event.getSlotType() != EquipmentSlot.MAINHAND) {
			return;
		}
		ItemStack stack = event.getItemStack();
		if (EquipmentTypeResolver.category(stack) != EquipmentCategory.MELEE
				|| ScriptedEquipmentRules.current().effectiveLevel(EximusEquipmentData.upgradeLevel(stack)) < 1) {
			return;
		}
		event.addModifier(Attributes.ATTACK_SPEED, new AttributeModifier(FIXED_ATTACK_SPEED,
				"summy_threat:eximus_weapon_speed",
				ScriptedEquipmentRules.current().number("melee_attack_speed_bonus", EximusUpgradeValues.MELEE_ATTACK_SPEED_BONUS),
				AttributeModifier.Operation.MULTIPLY_TOTAL));
	}
}
