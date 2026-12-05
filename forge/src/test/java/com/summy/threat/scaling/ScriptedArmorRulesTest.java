package com.summy.threat.scaling;

import com.summy.threat.armor.ScriptedArmorRules;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ScriptedArmorRulesTest {

	@Test
	void idAndSlotWinPerFieldAndZeroIsAnExplicitOverride() {
		var draft = new ScriptedThreatRules.Draft();
		draft.armorItem("#probe:metal", Map.of("armor", 12, "toughness", 2));
		draft.armorItem("#probe:metal", Map.of("slot", "chest", "armor", 13, "toughness", 3));
		draft.armorItem("minecraft:diamond_chestplate", Map.of("armor", 0));
		draft.armorItem("#probe:metal", Map.of("armor", 14, "toughness", 4));
		draft.armorItem("minecraft:diamond_chestplate", Map.of("slot", "head", "toughness", 9));
		var items = draft.finish().armorItems();
		var tags = Set.of("probe:metal");
		assertEquals(new ScriptedArmorRules.Values(0.0, 3.0),
				items.resolve("minecraft:diamond_chestplate", "chest", tags::contains));
		assertEquals(new ScriptedArmorRules.Values(13.0, 3.0),
				items.resolve("minecraft:iron_chestplate", "chest", tags::contains));
		assertEquals(ScriptedArmorRules.Values.EMPTY,
				items.resolve("minecraft:leather_boots", "feet", id -> false));
	}

	@Test
	void formulaReceivesInputsAndFallsBackOnInvalidResultsOrExceptions() {
		var draft = new ScriptedThreatRules.Draft();
		draft.armorFormula("player", (armor, toughness, damage, ea, scaledEa, fallback) ->
				armor / 100 + toughness / 100 + damage / 100);
		draft.armorFormula("monster", (armor, toughness, damage, ea, scaledEa, fallback) -> {
			if (damage == 8) throw new IllegalStateException("probe");
			if (damage == 9) return "0.2";
			if (damage == 10) return Double.NaN;
			if (damage == 11) return 1.1;
			return scaledEa / ea;
		});
		var rules = draft.finish();
		assertFalse(rules.isEmpty());
		assertEquals(.16, rules.armorReduction(true, 4, 6, 6, 10, 10, .3), 1e-8);
		assertEquals(.5, rules.armorReduction(false, 4, 6, 6, 10, 5, .3), 1e-8);
		for (int damage = 8; damage <= 11; damage++)
			assertEquals(.3, rules.armorReduction(false, 4, 6, damage, 10, 5, .3), 1e-8);
	}

	@Test
	void invalidItemRulePoisonsTransactionEvenWhenCallerCatchesIt() {
		var draft = new ScriptedThreatRules.Draft();
		assertThrows(IllegalArgumentException.class,
				() -> draft.armorItem("#probe:metal", Map.of("slot", "mainhand", "armor", 20)));
		assertThrows(IllegalArgumentException.class, draft::finish);
	}
}
