package com.summy.threat.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取生命数据槽与死亡标志，供旧档迁移和外部伤害计量使用。 */
@Mixin(LivingEntity.class)
public interface LivingHealthAccessor {
	@Accessor("DATA_HEALTH_ID")
	static EntityDataAccessor<Float> summyThreat$healthData() {
		throw new AssertionError("Mixin 未加载");
	}

	@Accessor("dead")
	boolean summyThreat$isDead();
}
