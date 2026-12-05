package com.summy.threat.equipment;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScriptedEquipmentRulesTest {
	@Test
	void syncedRulesRetainStageAvailabilityAndCustomAffixPresentation() {
		var draft = new ScriptedEquipmentRules.Draft();
		draft.edit(Map.of("maxLevel", 3, "slots", Map.of("1", 3, "2", 0),
				"weights", Map.of("test:edge", 0), "abilities", Map.of("star_brand", 1)));
		draft.affix("test:edge", Map.of("category", "melee", "tier", "t3", "name", "Edge"), null);
		var client = ScriptedEquipmentRules.decode(draft.finish().encode());
		assertEquals(3, client.slots(1));
		assertEquals(0, client.slots(3));
		assertEquals(3, client.highestSlotCount());
		assertTrue(client.ability("star_brand", 1));
		assertEquals("Edge", client.customName("test:edge"));
		assertEquals(StarPrismTier.T3, client.affix("test:edge").tier());
		assertEquals(0, client.weight("test:edge", 1));
	}

	@Test
	void invalidReferencesAndDisablingRecoveryRejectTheTransaction() {
		var draft = new ScriptedEquipmentRules.Draft();
		draft.edit(Map.of("weights", Map.of("test:unregistered", 1)));
		assertThrows(IllegalArgumentException.class, draft::finish);
		assertThrows(IllegalArgumentException.class, () -> new ScriptedEquipmentRules.Draft()
				.edit(Map.of("operations", Map.of("disassemble_all", Map.of("enabled", false)))));
	}

	@Test
	void clearingRandomPoolDoesNotDisableAlreadySocketedAffixes() {
		var draft = new ScriptedEquipmentRules.Draft();
		draft.edit(Map.of("pools", Map.of("melee", List.of())));
		var rules = draft.finish();
		assertTrue(rules.pool(EquipmentCategory.MELEE).isEmpty());
		assertNotNull(rules.affix("prism_edge"));
		assertEquals(12, rules.pool(EquipmentCategory.ARMOR).size());
		var invalid = new ScriptedEquipmentRules.Draft();
		invalid.edit(Map.of("pools", Map.of("ranged", List.of("prism_edge"))));
		assertThrows(IllegalArgumentException.class, invalid::finish);
	}
}
