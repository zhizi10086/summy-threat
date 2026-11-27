package com.summy.threat.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只为旧档迁移取生命数据槽，不经过实体的战斗减血路径。 */
@Mixin(LivingEntity.class)
public interface LivingHealthAccessor {
	@Accessor("DATA_HEALTH_ID")
	static EntityDataAccessor<Float> summyThreat$healthData() {
		throw new AssertionError("Mixin 未加载");
	}
}
