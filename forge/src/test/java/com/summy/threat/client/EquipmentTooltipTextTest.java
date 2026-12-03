package com.summy.threat.client;

import com.summy.threat.equipment.EquipmentCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EquipmentTooltipTextTest {
	@Test
	void armorSummaryAddsThirdPartyModifiersAndKeepsMultipliersSeparate() {
		var base = new AttributeModifier("base", 5, AttributeModifier.Operation.ADDITION);
		var upgrade = new AttributeModifier("upgrade", 2, AttributeModifier.Operation.ADDITION);
		var other = new AttributeModifier("other", 3, AttributeModifier.Operation.ADDITION);
		var multiplier = new AttributeModifier("multiplier", 0.2, AttributeModifier.Operation.MULTIPLY_TOTAL);
		var source = List.of(base, upgrade, other, multiplier);
		var summary = EquipmentAttributeTooltip.combineAdditions(source);
		assertEquals(2, summary.size());
		assertEquals(10, summary.get(0).getAmount());
		assertEquals(AttributeModifier.Operation.ADDITION, summary.get(0).getOperation());
		assertEquals(multiplier, summary.get(1));
		assertEquals(5, source.get(0).getAmount());
	}

	@Test
	void weaponBonusesAddOnlyTheLinesMissingFromVanilla() {
		assertEquals(List.of(), EquipmentTooltipHandler.fixedWeaponLines(EquipmentCategory.ARMOR));
		assertEquals(List.of("melee_damage"), weaponBonusKeys(EquipmentCategory.MELEE));
		assertEquals(List.of("arrow_damage", "arrow_speed"), weaponBonusKeys(EquipmentCategory.RANGED));
	}

	private static List<String> weaponBonusKeys(EquipmentCategory category) {
		return EquipmentTooltipHandler.fixedWeaponLines(category).stream().map(line -> {
			assertEquals(ChatFormatting.BLUE.getColor(), line.getStyle().getColor().getValue());
			var modifier = (TranslatableContents) line.getContents();
			assertEquals("attribute.modifier.plus.1", modifier.getKey());
			assertEquals("10", modifier.getArgs()[0]);
			var label = (net.minecraft.network.chat.Component) modifier.getArgs()[1];
			return ((TranslatableContents) label.getContents()).getKey()
					.replace("summy_threat.tooltip.attribute.", "");
		}).toList();
	}

	@Test
	void fixedAbilityKeysCoverArmorSlotsAndWeapons() {
		assertEquals("summy_threat.tooltip.fixed_ability.clear_sight",
				EquipmentTooltipHandler.fixedAbilityNameKey(
						EquipmentCategory.ARMOR, EquipmentSlot.HEAD));
		assertEquals("summy_threat.tooltip.fixed_ability.emergency_mending",
				EquipmentTooltipHandler.fixedAbilityNameKey(
						EquipmentCategory.ARMOR, EquipmentSlot.CHEST));
		assertEquals("summy_threat.tooltip.fixed_ability.star_brand",
				EquipmentTooltipHandler.fixedAbilityNameKey(
						EquipmentCategory.MELEE, EquipmentSlot.MAINHAND));
		assertEquals("summy_threat.tooltip.fixed_ability.far_star_mark",
				EquipmentTooltipHandler.fixedAbilityNameKey(
						EquipmentCategory.RANGED, EquipmentSlot.MAINHAND));
	}

	@Test
	void fixedAbilityEffectKeysCoverAllFixedAbilities() {
		assertEquals("summy_threat.tooltip.fixed_ability.effect.clear_sight",
				EquipmentTooltipHandler.fixedAbilityEffectKey(
						EquipmentCategory.ARMOR, EquipmentSlot.HEAD));
		assertEquals("summy_threat.tooltip.fixed_ability.effect.emergency_mending",
				EquipmentTooltipHandler.fixedAbilityEffectKey(
						EquipmentCategory.ARMOR, EquipmentSlot.CHEST));
		assertEquals("summy_threat.tooltip.fixed_ability.effect.slowness_guard",
				EquipmentTooltipHandler.fixedAbilityEffectKey(
						EquipmentCategory.ARMOR, EquipmentSlot.LEGS));
		assertEquals("summy_threat.tooltip.fixed_ability.effect.star_stride",
				EquipmentTooltipHandler.fixedAbilityEffectKey(
						EquipmentCategory.ARMOR, EquipmentSlot.FEET));
		assertEquals("summy_threat.tooltip.fixed_ability.effect.star_brand",
				EquipmentTooltipHandler.fixedAbilityEffectKey(
						EquipmentCategory.MELEE, EquipmentSlot.MAINHAND));
		assertEquals("summy_threat.tooltip.fixed_ability.effect.far_star_mark",
				EquipmentTooltipHandler.fixedAbilityEffectKey(
						EquipmentCategory.RANGED, EquipmentSlot.MAINHAND));
	}

	@Test
	void fixedAbilityEffectArgumentsUsePlayerFacingUnitsAndValues() {
		assertEquals(List.of(),
				EquipmentTooltipHandler.fixedAbilityEffectArguments(
						EquipmentCategory.ARMOR, EquipmentSlot.HEAD));
		assertEquals(List.of("3", "1", "4", "1.5"),
				EquipmentTooltipHandler.fixedAbilityEffectArguments(
						EquipmentCategory.ARMOR, EquipmentSlot.CHEST));
		assertEquals(List.of("70"),
				EquipmentTooltipHandler.fixedAbilityEffectArguments(
						EquipmentCategory.ARMOR, EquipmentSlot.LEGS));
		assertEquals(List.of("8", "0.4"),
				EquipmentTooltipHandler.fixedAbilityEffectArguments(
						EquipmentCategory.ARMOR, EquipmentSlot.FEET));
		assertEquals(List.of("4", "10"),
				EquipmentTooltipHandler.fixedAbilityEffectArguments(
						EquipmentCategory.MELEE, EquipmentSlot.MAINHAND));
		assertEquals(List.of("4", "10"),
				EquipmentTooltipHandler.fixedAbilityEffectArguments(
						EquipmentCategory.RANGED, EquipmentSlot.MAINHAND));
	}
}
