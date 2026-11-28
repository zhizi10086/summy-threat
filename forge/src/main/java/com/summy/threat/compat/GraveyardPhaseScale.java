package com.summy.threat.compat;

import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.world.entity.LivingEntity;

/** 墓园的阶段血量与回血数值按实体实际获得的 ST 生命比例成长。 */
public final class GraveyardPhaseScale {
	private GraveyardPhaseScale() {}

	public static float ratio(LivingEntity lich) {
		// 客户端动画也调用原生的近战血线判定；同步属性已包含 ST 生命修饰。
		if (!lich.level().isClientSide && (!ScalingState.enabled()
				|| !lich.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| lich.getPersistentData().getInt(MonsterScaler.TAG_TL) <= 0)) return 1.0F;
		if (MonsterScaler.appliedHealthMultiplier(lich) == 1.0D) return 1.0F;
		float original = MonsterScaler.healthWithoutThreatMultiplier(lich);
		return original > 0.0F ? lich.getMaxHealth() / original : 1.0F;
	}

	public static float amount(LivingEntity lich, float nativeAmount) {
		return nativeAmount * ratio(lich);
	}
}
