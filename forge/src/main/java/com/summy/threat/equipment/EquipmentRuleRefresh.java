package com.summy.threat.equipment;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.SmithingMenu;

/** 重载后重算已穿戴装备，并让打开的锻造台作废旧预览。 */
public final class EquipmentRuleRefresh {
	private EquipmentRuleRefresh() { }

	public static void refresh(MinecraftServer server) {
		WornArmorState.clearAll();
		MeleeWeaponRuntime.clearAll();
		RangedWeaponRuntime.clearAll();
		EximusArmorAttributes.refreshAll(server);
		for (var level : server.getAllLevels()) {
			for (var entity : level.getAllEntities()) {
				if (entity instanceof LivingEntity living) EximusWeaponAttributes.refresh(living);
			}
		}
		for (var player : server.getPlayerList().getPlayers()) {
			WeaponRuntimeService.clear(player);
			ArmorEquipmentAttributes.refresh(player);
			if (player.containerMenu instanceof SmithingMenu menu) {
				menu.createResult();
				menu.broadcastChanges();
			}
		}
	}
}
