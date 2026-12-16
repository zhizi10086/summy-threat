package com.summy.threat.compat.kubejs;

import com.summy.threat.SummyThreat;
import com.summy.threat.Config;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.scaling.ThreatLevelTables;
import com.summy.threat.api.AbilityDefinition;
import com.summy.threat.api.ArchetypeDefinition;
import com.summy.threat.api.SummyThreatApi;
import com.summy.threat.armor.PlayerArmorRefill;
import com.summy.threat.network.ModNetwork;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScriptedThreatRules;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.List;

/** 每次服务端脚本加载单独收集；存量脚本规则与 TOML 互不写回。 */
public final class ThreatRuleReload {
	private static final ThreadLocal<Transaction> CURRENT = new ThreadLocal<>();

	private static volatile Transaction pending;

	private static final class Transaction {
		final ScriptedThreatRules.Draft rules = new ScriptedThreatRules.Draft(
				Config.SPEC.isLoaded() ? ScalingState.maxTl() : ThreatLevelTables.LIMIT);
		final List<AbilityDefinition> abilities = SummyThreatApi.customAbilities();
		final List<ArchetypeDefinition> archetypes = SummyThreatApi.customArchetypes();
		boolean failed;

		void restoreContent() {
			SummyThreatApi.clearCustomContent();
			abilities.forEach(SummyThreatApi::registerAbility);
			archetypes.forEach(SummyThreatApi::registerArchetype);
		}
	}

	private ThreatRuleReload() { }

	static ScriptedThreatRules.Draft draft() {
		var transaction = CURRENT.get();
		if (transaction == null) throw new IllegalStateException("请在 server_scripts 顶层声明 SummyThreatRules");
		return transaction.rules;
	}

	public static void beginReload() {
		CURRENT.set(new Transaction());
		SummyThreatApi.clearCustomContent();
	}

	public static void onScriptError() {
		var transaction = CURRENT.get();
		if (transaction != null) transaction.failed = true;
	}

	public static void finishReload() {
		var transaction = CURRENT.get();
		CURRENT.remove();
		if (transaction == null) return;
		if (!Config.SPEC.isLoaded()) {
			pending = transaction;
			return;
		}
		publish(transaction);
	}

	public static void applyPending() {
		var transaction = pending;
		pending = null;
		if (transaction != null) publish(transaction);
	}

	private static void publish(Transaction transaction) {
		if (transaction.failed) {
			transaction.restoreContent();
			SummyThreat.LOGGER.warn("[Summy Threat] 服务端脚本存在错误，继续使用上一份难度规则");
			return;
		}
		final ScriptedThreatRules rules;
		try {
			rules = transaction.rules.finish(ScalingState.maxTl());
		} catch (IllegalArgumentException error) {
			transaction.restoreContent();
			SummyThreat.LOGGER.warn("[Summy Threat] 难度规则无效，继续使用上一份：{}", error.getMessage());
			return;
		}
		var previous = ScriptedThreatRules.active();
		boolean refreshMonsters = rules.hasMonsterRules() || previous.hasMonsterRules();
		boolean refreshArmor = !rules.armorItems().isEmpty() || !previous.armorItems().isEmpty();
		boolean refreshEquipment = !rules.equipment().isEmpty() || !previous.equipment().isEmpty();
		ScriptedThreatRules.install(rules);
		var server = ServerLifecycleHooks.getCurrentServer();
		if (server != null && (refreshMonsters || refreshArmor || refreshEquipment)) server.execute(() -> {
			if (ServerLifecycleHooks.getCurrentServer() == server && ScriptedThreatRules.active() == rules) {
				if (refreshMonsters) MonsterScaler.refreshScriptedRules(server);
				if (refreshArmor) PlayerArmorRefill.refreshAll(server);
				if (refreshEquipment) com.summy.threat.equipment.EquipmentRuleRefresh.refresh(server);
				if (refreshArmor || refreshEquipment) ModNetwork.broadcastRegistry(server);
			}
		});
	}
}
