package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import net.minecraft.world.entity.LivingEntity;

/** Boss 传奇动作的持久选择与冷却入口。 */
public final class LegendaryActionState {
	private static final String EXPLICIT_ACTION = "summy_threat:explicit_legendary_action";

	private LegendaryActionState() {
	}

	public static LegendaryActionId selection(LivingEntity entity) {
		return LegendaryActionStateData.selection(entity.getPersistentData());
	}

	public static LegendaryActionId ensure(LivingEntity entity) {
		if (hasExplicitSelection(entity)) {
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

	public static boolean ready(LivingEntity entity, long gameTime) {
		return LegendaryActionStateData.ready(entity.getPersistentData(), gameTime);
	}

	public static void markStarted(LivingEntity entity, long gameTime) {
		LegendaryActionStateData.markStarted(entity.getPersistentData(), gameTime);
	}

	public static void clear(LivingEntity entity) {
		entity.getPersistentData().remove(EXPLICIT_ACTION);
		LegendaryActionStateData.clear(entity.getPersistentData());
	}

	static boolean hasExplicitSelection(LivingEntity entity) {
		return entity.getPersistentData().getBoolean(EXPLICIT_ACTION);
	}

	/** 显式指定的动作绕过默认池，冷却仍由同一套持久状态负责。 */
	static void setExplicitSelection(LivingEntity entity, LegendaryActionId action) {
		var data = entity.getPersistentData();
		data.putBoolean(EXPLICIT_ACTION, true);
		LegendaryActionStateData.setSelection(data, action);
	}
}
