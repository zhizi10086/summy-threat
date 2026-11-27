package com.summy.threat.mixin.goety;

import com.summy.threat.compat.GoetyBossIntake;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Pseudo
@Mixin(targets = "com.Polarice3.Goety.common.entities.boss.EnderKeeper", remap = false)
abstract class EnderKeeperCap {

	@ModifyArg(method = "m_6475_(Lnet/minecraft/world/damagesource/DamageSource;F)V",
			slice = @Slice(from = @At(value = "FIELD", opcode = 178,
					target = "Lcom/Polarice3/Goety/config/AttributesConfig;EnderKeeperDamageCap:Lnet/minecraftforge/common/ForgeConfigSpec$ConfigValue;")),
			at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F"),
			remap = false, index = 1, require = 1, allow = 1)
	private float summyThreat$scaleDamageCap(float nativeCap) {
		// 仍在原生的护甲前钳制点结算，保留距离、登场、旁路与无敌刻。
		return GoetyBossIntake.cap((LivingEntity) (Object) this, nativeCap);
	}
}
