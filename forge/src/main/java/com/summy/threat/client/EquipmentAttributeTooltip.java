package com.summy.threat.client;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.summy.threat.armor.PlayerArmorRefill;
import com.summy.threat.equipment.EquipmentClientConfig;
import com.summy.threat.equipment.EximusEquipmentData;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class EquipmentAttributeTooltip {
	private EquipmentAttributeTooltip() {
	}

	public static Multimap<Attribute, AttributeModifier> summarizeArmor(ItemStack stack,
			EquipmentSlot slot, Multimap<Attribute, AttributeModifier> modifiers) {
		var preview = PlayerArmorRefill.playerPreview(stack, slot, modifiers, true);
		if (preview == modifiers && (!(stack.getItem() instanceof ArmorItem armor) || armor.getType().getSlot() != slot
				|| EximusEquipmentData.upgradeLevel(stack) < 1
				|| !EquipmentClientConfig.equipmentEnabled())) {
			return modifiers;
		}
		// 使用 Forge 处理后的当前栏位属性；副本只给工具提示，实际装备仍保留各修饰符。
		var summary = LinkedHashMultimap.<Attribute, AttributeModifier>create();
		for (var entry : preview.asMap().entrySet()) {
			Attribute attribute = entry.getKey();
			var values = entry.getValue();
			summary.putAll(attribute, attribute == Attributes.ARMOR || attribute == Attributes.ARMOR_TOUGHNESS
					|| attribute == Attributes.KNOCKBACK_RESISTANCE ? combineAdditions(values) : values);
		}
		return summary;
	}

	static List<AttributeModifier> combineAdditions(Collection<AttributeModifier> modifiers) {
		List<AttributeModifier> result = new ArrayList<>(modifiers.size());
		int first = -1;
		int count = 0;
		double total = 0;
		for (AttributeModifier modifier : modifiers) {
			if (modifier.getOperation() == AttributeModifier.Operation.ADDITION) {
				if (count++ == 0) {
					first = result.size();
					result.add(modifier);
				}
				total += modifier.getAmount();
			} else {
				result.add(modifier);
			}
		}
		if (count > 1) {
			var base = result.get(first);
			result.set(first, new AttributeModifier(base.getId(), base.getName(), total,
					AttributeModifier.Operation.ADDITION));
		}
		return result;
	}
}
