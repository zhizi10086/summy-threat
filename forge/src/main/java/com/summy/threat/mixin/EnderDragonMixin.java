package com.summy.threat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.boss.BossResistanceUpgrades;
import com.summy.threat.reward.BattleExperienceOrbs;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EnderDragon.class)
abstract class EnderDragonMixin {
	// 两个调用点分别负责定时发放和收尾发放；保留原版死亡刻与 Forge 经验事件。
	@WrapOperation(method = "tickDeath()V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"),
			require = 2, allow = 2)
	private void summyThreat$awardDragonExperienceWave(ServerLevel level, Vec3 position, int amount, Operation<Void> original) {
		BattleExperienceOrbs.award(level, position, amount, original);
	}

	// 只跳过阶段判定后的部位折算，保留实际部件、伤害来源和后续结算。
	@ModifyExpressionValue(method = "hurt(Lnet/minecraft/world/entity/boss/EnderDragonPart;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
					target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;head:Lnet/minecraft/world/entity/boss/EnderDragonPart;"),
			require = 1, allow = 1)
	private EnderDragonPart summyThreat$skipScaledDragonPartReduction(EnderDragonPart head, EnderDragonPart hitPart) {
		EnderDragon dragon = (EnderDragon) (Object) this;
		if (hitPart == head || dragon.level().isClientSide() || !ScalingState.enabled()) {
			return head;
		}
		CompoundTag data = dragon.getPersistentData();
		return data.getBoolean(MonsterScaler.TAG_SCALED) && data.getInt(MonsterScaler.TAG_TL) > 0 ? hitPart : head;
	}

	// 原版服务端飞行不读取移速属性，直接调整正常飞行和撞墙分支的当刻位移。
	@ModifyArg(method = "aiStep", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"),
			index = 1, require = 2)
	private Vec3 summyThreat$applyDragonheartSpeed(Vec3 movement) {
		double multiplier = BossResistanceUpgrades.dragonFlightMultiplier((EnderDragon) (Object) this);
		return multiplier == 1.0D ? movement : movement.scale(multiplier);
	}
}
