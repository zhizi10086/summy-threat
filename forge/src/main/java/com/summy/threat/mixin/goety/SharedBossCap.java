package com.summy.threat.mixin.goety;

import com.summy.threat.compat.GoetyBossIntake;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = {
		"com.Polarice3.Goety.common.entities.boss.Apostle",
		"com.Polarice3.Goety.common.entities.boss.Vizier",
		"com.Polarice3.Goety.common.entities.hostile.illagers.HostileRedstoneMonstrosity",
		"com.Polarice3.Goety.common.entities.boss.EnderKeeper"
}, remap = false)
abstract class SharedBossCap {
	// 只换四个敌对实体传入的上限，原生 helper 仍在护甲和魔法减免之后执行限伤。
	@ModifyArg(method = GoetyMixinPlugin.ACTUALLY_HURT,
			at = @At(value = "INVOKE", target = GoetyMixinPlugin.BOSS_HURT),
			remap = false, index = 3, require = 1, allow = 1)
	private float summyThreat$scaleCap(float nativeCap) {
		return GoetyBossIntake.cap((LivingEntity) (Object) this, nativeCap);
	}
}
