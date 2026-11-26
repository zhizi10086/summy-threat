package com.summy.threat.combat;

import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** 仅调整灾变原生技能的定值段，在原版难度、盾与受伤帧判定前运行。 */
public final class CataclysmLeaderDamage {
	private CataclysmLeaderDamage() {
	}

	public static float scaleNativeHit(LivingEntity victim, DamageSource source, float amount) {
		Entity direct = source.getDirectEntity();
		if (victim.level().isClientSide() || amount <= 0.0F || direct == null) {
			return amount;
		}
		ResourceLocation directId = EntityType.getKey(direct.getType());
		if (!directId.getNamespace().equals("cataclysm")) {
			return amount;
		}
		LivingEntity owner = BossHardcodedDamageScaling.causingOwner(source);
		if (owner == null || owner == victim) {
			return amount;
		}
		double progress = MonsterScaler.cataclysmAttackProgress(owner);
		if (progress == 0.0D) {
			return amount;
		}
		String type = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
		double anchor = CataclysmLeaderRules.hitAnchor(
				EntityType.getKey(owner.getType()).toString(), directId.toString(), type);
		return (float) (amount * CataclysmLeaderRules.multiplier(anchor, progress));
	}

	/** 两个原生抓取入口与后续属性重击共用伤害类型，调用点单独处理。 */
	public static float scaleGrab(LivingEntity owner, float amount) {
		return (float) (amount * CataclysmLeaderRules.multiplier(1.20D,
				MonsterScaler.cataclysmAttackProgress(owner)));
	}
}
