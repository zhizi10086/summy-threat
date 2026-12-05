package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScriptedSkillRules;
import com.summy.threat.scaling.ScriptedSkillSelection;
import net.minecraft.world.entity.LivingEntity;
import java.util.List;

/** Boss 传奇动作的持久选择与冷却入口。 */
public final class LegendaryActionState {
	private static final String EXPLICIT_ACTION = "summy_threat:explicit_legendary_action";
	private static final String SCRIPTED_ACTION = "summy_threat:scripted_legendary_action";

	private LegendaryActionState() {
	}

	public static LegendaryActionId selection(LivingEntity entity) {
		return LegendaryActionStateData.selection(entity.getPersistentData());
	}

	public static LegendaryActionId ensure(LivingEntity entity) {
		if (hasExplicitSelection(entity) || isScripted(entity)) {
			return selection(entity);
		}
		LegendaryBossProfile profile = LegendaryBossProfileResolver.resolve(entity);
		LegendaryActionId before = selection(entity);
		String rawBefore = entity.getPersistentData().getString(LegendaryActionStateData.TAG_ACTION);
		LegendaryActionId selected = LegendaryActionStateData.ensureSelection(
				entity.getPersistentData(), profile, entity.getRandom());
		if (!rawBefore.isBlank() && before == null && profile.eligible()) {
			SummyThreat.LOGGER.warn("[Summy Threat] Boss 传奇动作标签包含未知 ID {}，已重新抽取：{}",
					rawBefore, entity.getUUID());
		}
		return selected;
	}

	public static void refresh(LivingEntity entity) {
		var data = entity.getPersistentData();
		var before = selection(entity);
		var profile = LegendaryBossProfileResolver.resolve(entity);
		String current = before == null ? (isScripted(entity) ? "" : null) : before.id();
		var scripted = ScriptedSkillSelection.resolve(entity, ScriptedSkillRules.Family.ACTION, current,
				hasExplicitSelection(entity), name -> {
					var id = LegendaryActionId.byId(name);
					return id != null && !LegendaryBossProfileResolver.keepsNativeCombat(entity)
							&& LegendaryActionPool.isAllowed(id, profile) && LegendaryActionRuntime.handlers().handler(id).isPresent();
				}, policy -> ScriptedSkillRules.draw(LegendaryActionPool.eligible(profile), 1,
						id -> policy.weight(id.id(), LegendaryActionConfig.weight(id)), entity.getRandom()).stream().map(LegendaryActionId::id).toList());
		var active = ScriptedSkillSelection.policy(entity, ScriptedSkillRules.Family.ACTION);
		if (!active.equals(ScriptedSkillRules.Policy.EMPTY)) data.putBoolean(SCRIPTED_ACTION, true);
		else data.remove(SCRIPTED_ACTION);
		if (scripted.controlled()) LegendaryActionStateData.setSelection(data, LegendaryActionId.byId(scripted.csv()));
		if (MonsterScaler.kindOf(entity) == MonsterScaler.Kind.BOSS || hasExplicitSelection(entity) || isScripted(entity)) {
			ensure(entity);
		}
		if (before != selection(entity)) LegendaryActionRuntime.selectionChanged(entity);
	}

	public static boolean ready(LivingEntity entity, long gameTime) {
		return LegendaryActionStateData.ready(entity.getPersistentData(), gameTime);
	}

	static void markStarted(LivingEntity entity, long gameTime, int cooldown) {
		LegendaryActionStateData.markStarted(entity.getPersistentData(), gameTime, cooldown);
	}

	public static void clear(LivingEntity entity) {
		entity.getPersistentData().remove(EXPLICIT_ACTION);
		entity.getPersistentData().remove(SCRIPTED_ACTION);
		LegendaryActionStateData.clear(entity.getPersistentData());
	}

	static boolean hasExplicitSelection(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(EXPLICIT_ACTION);
	}

	static boolean isScripted(LivingEntity entity) { return entity.getPersistentData().getBoolean(SCRIPTED_ACTION); }

	/** 显式指定的动作绕过默认池，冷却仍由同一套持久状态负责。 */
	static void setExplicitSelection(LivingEntity entity, LegendaryActionId action) {
		var data = entity.getPersistentData();
		data.putBoolean(EXPLICIT_ACTION, true);
		LegendaryActionStateData.setSelection(data, action);
	}
}
