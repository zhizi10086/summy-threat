package com.summy.threat.compat.kubejs;

import com.summy.threat.armor.ScriptedArmorRules;
import com.summy.threat.pcf.ScriptedDifficultyRules;

import java.util.Map;

/** 只向脚本公开规则声明，不暴露重载事务的开始与提交。 */
public final class SummyThreatRuleBindings {
	public static void equipment(Map<?, ?> options) {
		var draft = ThreatRuleReload.draft().equipment();
		try { draft.edit(options); }
		catch (IllegalArgumentException error) { draft.invalidate(); throw error; }
	}
	public static void prismAffix(String id, Map<?, ?> options) { prismAffix(id, options, null); }
	public static void prismAffix(String id, Map<?, ?> options, com.summy.threat.equipment.ScriptedEquipmentRules.Hit hit) {
		var draft = ThreatRuleReload.draft().equipment();
		try { draft.affix(id, options, hit); }
		catch (IllegalArgumentException error) { draft.invalidate(); throw error; }
	}
	private SummyThreatRuleBindings() { }

	public static void category(String kind, Map<?, ?> options) { ThreatRuleReload.draft().category(kind, options); }
	public static void entity(String id, Map<?, ?> options) { ThreatRuleReload.draft().entity(id, options); }
	public static void armorFormula(String side, ScriptedArmorRules.Formula formula) {
		ThreatRuleReload.draft().armorFormula(side, formula);
	}
	public static void armorItem(String idOrTag, Map<?, ?> options) { ThreatRuleReload.draft().armorItem(idOrTag, options); }

	public static void cdf(Map<?, ?> options) { cdf(options, null, null, null, null); }
	public static void cdf(Map<?, ?> options, ScriptedDifficultyRules.Rise rise) { cdf(options, rise, null, null, null); }
	public static void cdf(Map<?, ?> options, ScriptedDifficultyRules.Rise rise, ScriptedDifficultyRules.Decay decay,
			ScriptedDifficultyRules.Kill kill, ScriptedDifficultyRules.Death death) {
		ThreatRuleReload.draft().cdf(options, rise, decay, kill, death);
	}

	public static void pcf(Map<?, ?> options) { pcf(options, null, null); }
	public static void pcf(Map<?, ?> options, ScriptedDifficultyRules.Score score) { pcf(options, score, null); }
	public static void pcf(Map<?, ?> options, ScriptedDifficultyRules.Score score, ScriptedDifficultyRules.Group group) {
		ThreatRuleReload.draft().pcf(options, score, group);
	}

	public static void tl(ScriptedDifficultyRules.Level formula) { ThreatRuleReload.draft().tl(formula); }
}
