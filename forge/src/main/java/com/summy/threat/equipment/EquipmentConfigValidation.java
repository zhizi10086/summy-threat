package com.summy.threat.equipment;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.api.event.ThreatConfigChangedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** B15 跨字段配置校验；非法组合让对应能力安全失效。 */
public final class EquipmentConfigValidation {
	private static boolean lastMendingValid = true;
	private static boolean lastDurabilityValid = true;

	private EquipmentConfigValidation() {
	}

	static boolean scriptedRangesValid(ScriptedEquipmentRules rules, net.minecraft.nbt.CompoundTag values) {
		return (!values.contains("emergency_mending_heal_min") && !values.contains("emergency_mending_heal_max")
				|| rules.number("emergency_mending_heal_min", read(Config.EMERGENCY_MENDING_HEAL_MIN))
				<= rules.number("emergency_mending_heal_max", read(Config.EMERGENCY_MENDING_HEAL_MAX)))
				&& (!values.contains("armor_durability_cap_min") && !values.contains("armor_durability_cap_max")
				|| rules.number("armor_durability_cap_min", read(Config.ARMOR_DURABILITY_CAP_MIN))
				<= rules.number("armor_durability_cap_max", read(Config.ARMOR_DURABILITY_CAP_MAX)));
	}

	static double read(net.minecraftforge.common.ForgeConfigSpec.ConfigValue<? extends Number> field) {
		return (Config.SPEC.isLoaded() ? field.get() : field.getDefault()).doubleValue();
	}

	static double value(String key, net.minecraftforge.common.ForgeConfigSpec.ConfigValue<? extends Number> field) {
		return ScriptedEquipmentRules.current().number(key, read(field));
	}

	public static boolean emergencyMendingValid() {
		if (!Config.SPEC.isLoaded()) {
			return true;
		}
		return value("emergency_mending_heal_min", Config.EMERGENCY_MENDING_HEAL_MIN)
				<= value("emergency_mending_heal_max", Config.EMERGENCY_MENDING_HEAL_MAX);
	}

	public static boolean durabilityCapValid() {
		if (!Config.SPEC.isLoaded()) {
			return true;
		}
		return value("armor_durability_cap_min", Config.ARMOR_DURABILITY_CAP_MIN)
				<= value("armor_durability_cap_max", Config.ARMOR_DURABILITY_CAP_MAX);
	}

	@SubscribeEvent
	public static void onConfigChanged(ThreatConfigChangedEvent event) {
		boolean mending = emergencyMendingValid();
		boolean durability = durabilityCapValid();
		if (!mending && lastMendingValid) {
			SummyThreat.LOGGER.error(
					"[Summy Threat] 应急生息配置非法：治疗下限大于上限，能力已安全失效");
		}
		if (!durability && lastDurabilityValid) {
			SummyThreat.LOGGER.error(
					"[Summy Threat] II 阶护甲耐久保护配置非法：最小值大于最大值，保护已安全失效");
		}
		lastMendingValid = mending;
		lastDurabilityValid = durability;
	}
}
