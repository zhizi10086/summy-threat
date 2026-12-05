package com.summy.threat.equipment;

import com.summy.threat.Config;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/** II 阶护甲在原始耐久损耗入口截断单次损失。 */
public final class ArmorDurabilityProtection {
	private ArmorDurabilityProtection() {
	}

	public static int capLoss(int maxDamage, int requested, int upgradeLevel,
			int divisor, int min, int max) {
		if (upgradeLevel < 2 || requested <= 0 || maxDamage <= 0) {
			return requested;
		}
		int perHit = Math.max(1, (maxDamage + divisor - 1) / divisor);
		int capped = Math.max(min, Math.min(max, perHit));
		return Math.min(requested, capped);
	}

	public static int capFor(ItemStack stack, int requested, ServerPlayer player) {
		return capFor(stack, requested, (LivingEntity) player);
	}

	public static int capFor(ItemStack stack, int requested, LivingEntity entity) {
		if (entity == null || stack.isEmpty() || !Config.SPEC.isLoaded()
				|| !ScriptedEquipmentRules.current().equipmentEnabled()
				|| !EquipmentConfigValidation.durabilityCapValid()
				|| !(stack.getItem() instanceof ArmorItem)
				|| EquipmentTypeResolver.category(stack) != EquipmentCategory.ARMOR
				|| !ScriptedEquipmentRules.current().ability("durability", EximusEquipmentData.upgradeLevel(stack))) {
			return requested;
		}
		return capForState(stack.getMaxDamage(), requested,
				entity instanceof ServerPlayer, true,
				2,
				(int) EquipmentConfigValidation.value("armor_durability_cap_divisor", Config.ARMOR_DURABILITY_CAP_DIVISOR),
				(int) EquipmentConfigValidation.value("armor_durability_cap_min", Config.ARMOR_DURABILITY_CAP_MIN),
				(int) EquipmentConfigValidation.value("armor_durability_cap_max", Config.ARMOR_DURABILITY_CAP_MAX));
	}

	static int capForState(int maxDamage, int requested, boolean serverPlayer,
			boolean armorItem, int upgradeLevel, int divisor, int min, int max) {
		if (!serverPlayer || !armorItem) {
			return requested;
		}
		return capLoss(maxDamage, requested, upgradeLevel, divisor, min, max);
	}
}
