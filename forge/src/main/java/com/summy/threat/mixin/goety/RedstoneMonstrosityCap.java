package com.summy.threat.mixin.goety;

import com.summy.threat.compat.GoetyBossIntake;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Pseudo
@Mixin(targets = "com.Polarice3.Goety.common.entities.hostile.illagers.HostileRedstoneMonstrosity", remap = false)
abstract class RedstoneMonstrosityCap {
	// 只替换原生 min 的限伤参数，保留同一方法中的拒伤、头衔和维度规则。
	@ModifyArg(method = GoetyMixinPlugin.ACTUALLY_HURT,
			slice = @Slice(from = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
					target = "L" + GoetyMixinPlugin.CONFIG + ";RedstoneMonstrosityDamageCap:L" + GoetyMixinPlugin.CONFIG_VALUE + ";")),
			at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F"),
			remap = false, index = 1, require = 1, allow = 1)
	private float summyThreat$scaleCap(float nativeCap) {
		return GoetyBossIntake.cap((LivingEntity) (Object) this, nativeCap);
	}
}
