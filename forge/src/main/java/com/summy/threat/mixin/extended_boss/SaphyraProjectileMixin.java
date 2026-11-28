package com.summy.threat.mixin.extended_boss;

import com.summy.threat.compat.mokels.MokelsDamageScaling;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = MokelsAttackMixinGate.SAPHYRA_CLASS, remap = false)
abstract class SaphyraProjectileMixin {
	// 玩家法杖使用另一套生成过程，不经过这里。
	@WrapOperation(method = {"lambda$execute$38", "lambda$execute$37", "lambda$execute$36"},
			at = @At(value = "INVOKE", target = MokelsProjectileMixinGate.ADD_LEVEL), require = 3, allow = 3)
	private static boolean summyThreat$scaleBolt(Level level, Entity arrow, Operation<Boolean> original,
			@Local(argsOnly = true, ordinal = 0) Entity caster) {
		MokelsDamageScaling.scaleSaphyraArrow(caster, arrow, false);
		return original.call(level, arrow);
	}

	@WrapOperation(method = {
			"lambda$execute$83", "lambda$execute$82", "lambda$execute$81", "lambda$execute$80", "lambda$execute$79",
			"lambda$execute$78", "lambda$execute$77", "lambda$execute$76", "lambda$execute$75", "lambda$execute$74",
			"lambda$execute$73", "lambda$execute$72", "lambda$execute$71", "lambda$execute$70", "lambda$execute$69",
			"lambda$execute$68", "lambda$execute$67", "lambda$execute$66", "lambda$execute$65", "lambda$execute$64",
			"lambda$execute$63", "lambda$execute$62", "lambda$execute$61", "lambda$execute$60", "lambda$execute$59",
			"lambda$execute$58", "lambda$execute$31", "lambda$execute$30", "lambda$execute$29", "lambda$execute$28",
			"lambda$execute$27", "lambda$execute$26", "lambda$execute$25", "lambda$execute$24", "lambda$execute$23",
			"lambda$execute$22", "lambda$execute$21", "lambda$execute$20", "lambda$execute$19", "lambda$execute$18",
			"lambda$execute$17", "lambda$execute$16", "lambda$execute$15", "lambda$execute$14", "lambda$execute$13",
			"lambda$execute$12", "lambda$execute$11", "lambda$execute$10", "lambda$execute$9", "lambda$execute$8",
			"lambda$execute$7", "lambda$execute$6"
	}, at = @At(value = "INVOKE", target = MokelsProjectileMixinGate.ADD_SERVER), require = 104, allow = 104)
	private static boolean summyThreat$scaleFallingBolt(ServerLevel level, Entity arrow, Operation<Boolean> original,
			@Local(argsOnly = true, ordinal = 0) Entity caster) {
		MokelsDamageScaling.scaleSaphyraArrow(caster, arrow, true);
		return original.call(level, arrow);
	}

	@WrapOperation(method = "execute", at = @At(value = "INVOKE", target = MokelsProjectileMixinGate.SPAWN))
	private static Entity summyThreat$tagMoonbeam(EntityType<?> type, ServerLevel level, BlockPos pos, MobSpawnType kind,
			Operation<Entity> original, @Local(argsOnly = true, ordinal = 0) Entity caster) {
		Entity moonbeam = original.call(type, level, pos, kind);
		MokelsDamageScaling.rememberMoonbeamCaster(caster, moonbeam);
		return moonbeam;
	}
}
