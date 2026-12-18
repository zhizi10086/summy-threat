package com.summy.threat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.summy.threat.combat.ArmorDamageFormula;
import com.summy.threat.combat.BossHardcodedDamageScaling;
import com.summy.threat.equipment.ArmorAffixEffects;
import com.summy.threat.equipment.ArmorReductionContext;
import com.summy.threat.legendary.FrightfulPresenceService;
import com.summy.threat.legendary.LegendaryDamageSettlement;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.reward.BattleExperienceOrbs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 用自定义公式替换原版护甲减伤那一步。
 *
 * <p>只包住 {@code getDamageAfterArmorAbsorb} 内对 {@code CombatRules.getDamageAfterAbsorb} 的
 * 这一次调用，所以：
 * <ul>
 *     <li>{@code hurtArmor}（护甲耐久消耗）与 {@code DamageTypeTags.BYPASSES_ARMOR} 闸门都在
 *         调用点之外，行为完全保持原版；</li>
 *     <li>不改 {@code CombatRules} 本体，与其它改 CombatRules 的模组冲突面最小；</li>
 *     <li>后续的保护附魔、抗性、伤害吸收、无敌帧全都照原版走。</li>
 * </ul>
 *
 * <p>关闭总开关（{@code damage_reduction.enable_custom_armor_formula}）时原样返回原版结果。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@WrapOperation(method = "dropExperience()V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"))
	private void summyThreat$groupBattleXp(ServerLevel level, Vec3 position, int amount, Operation<Void> original) {
		if ((Object) this instanceof Player) {
			original.call(level, position, amount);
		} else {
			BattleExperienceOrbs.award(level, position, amount, original);
		}
	}

	@ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
	private float summyThreat$scaleFixedAttack(float amount, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		// 玩家在 Player.hurt 里先算难度，因此在那个入口调整一次。
		return self instanceof Player ? amount : BossHardcodedDamageScaling.scaleNativeHit(self, source, amount);
	}

	@ModifyExpressionValue(
			method = "getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/damagesource/CombatRules;getDamageAfterAbsorb(FFF)F"
			)
	)
	private float summyThreat$customArmorFormula(float original, DamageSource source, float amount) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (MonsterScaler.isNativeOnly(self)) {
			return original;
		}
		if (!ArmorDamageFormula.enabled()) {
			double points = ArmorReductionContext.consume(self, source);
			return (float) (original + amount * points / 100.0D);
		}
		if (source == null) {
			return original;
		}
		return (float) ArmorDamageFormula.armorAbsorb(self, source, amount);
	}

	@ModifyReturnValue(
			method = "getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F",
			at = @At("RETURN")
	)
	private float summyThreat$applySpellwardPrism(float original, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		return original * ArmorAffixEffects.spellwardMultiplier(self, source);
	}

	@ModifyExpressionValue(
			method = "actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"
			)
	)
	private float summyThreat$capturePreAbsorptionDamage(float original,
			DamageSource source, float amount) {
		LivingEntity self = (LivingEntity) (Object) this;
		float adjusted = FrightfulPresenceService.modifyPreAbsorptionDamage(
				self, source, original);
		adjusted = com.summy.threat.boss.BossCombat.reduceDamage(self, source, adjusted);
		return LegendaryDamageSettlement.beforeAbsorption(
				self, source, adjusted);
	}
	@Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
	private void summyThreat$saveScaledMaximum(CompoundTag tag, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!self.level().isClientSide()) MonsterScaler.savePresetMaximum(self, tag);
	}

	@Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
	private void summyThreat$restoreLegacyScaledHealth(CompoundTag tag, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!self.level().isClientSide() && tag.contains("Health", 99)
				&& com.summy.threat.Config.SPEC.isLoaded()) {
			MonsterScaler.restoreLegacyAttributes(self, tag.getFloat("Health"));
			MonsterScaler.restorePresetFraction(self, tag);
		}
	}

	@WrapMethod(method = "actuallyHurt")
	private void summyThreat$observeSettledDamage(DamageSource source, float amount, Operation<Void> original) {
		LegendaryDamageSettlement.observe((LivingEntity) (Object) this, source,
				() -> original.call(source, amount));
	}
    // 只隐藏 travel 内的飘浮分支，不移除状态，不影响持续时间。
    @WrapOperation(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z"))
    private boolean summyThreat$gravity(LivingEntity entity, net.minecraft.world.effect.MobEffect effect, Operation<Boolean> original) {
        if (effect == net.minecraft.world.effect.MobEffects.LEVITATION && entity instanceof Player p
                && com.summy.threat.legendary.TargetedAction.immobile(p)) return false;
        return original.call(entity, effect);
    }
}
