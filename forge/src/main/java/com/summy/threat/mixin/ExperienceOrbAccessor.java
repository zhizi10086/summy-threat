package com.summy.threat.mixin;

import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ExperienceOrb.class)
public interface ExperienceOrbAccessor {
	@Accessor("count")
	int summyThreat$getCount();

	@Accessor("count")
	void summyThreat$setCount(int count);

	@Accessor("age")
	void summyThreat$setAge(int age);

}
