package com.summy.threat.mixin;

import com.summy.threat.boss.BossResistanceUpgrades;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EnderDragon.class)
abstract class EnderDragonMixin {
	// 原版服务端飞行不读取移速属性，直接调整正常飞行和撞墙分支的当刻位移。
	@ModifyArg(method = "aiStep", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"),
			index = 1, require = 2)
	private Vec3 summyThreat$applyDragonheartSpeed(Vec3 movement) {
		double multiplier = BossResistanceUpgrades.dragonFlightMultiplier((EnderDragon) (Object) this);
		return multiplier == 1.0D ? movement : movement.scale(multiplier);
	}
}
