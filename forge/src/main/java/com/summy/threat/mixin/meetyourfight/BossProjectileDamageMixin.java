package com.summy.threat.mixin.meetyourfight;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.combat.BossHardcodedDamageScaling;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = MeetYourFightMixinPlugin.PROJECTILE_CLASS, remap = false)
abstract class BossProjectileDamageMixin {

	// 原生伤源已有施法者和弹体，直接缩放本次固定伤害，保留难度、盾牌与无敌帧。
	@WrapOperation(method = MeetYourFightMixinPlugin.PROJECTILE_HIT, at = @At(value = "INVOKE",
			target = MeetYourFightMixinPlugin.PROJECTILE_AMOUNT), remap = false, require = 1, allow = 1)
	private float summyThreat$scaleOwnedProjectile(@Coerce Projectile projectile, LivingEntity owner, Entity target,
			Operation<Float> original) {
		float amount = original.call(projectile, owner, target);
		var bossId = EntityType.getKey(owner.getType());
		var projectileId = EntityType.getKey(projectile.getType());
		if (!bossId.getNamespace().equals("meetyourfight") || !projectileId.getNamespace().equals("meetyourfight")) {
			return amount;
		}
		boolean scaled = switch (bossId.getPath()) {
			case "dame_fortuna" -> amount == 16.0F && (projectileId.getPath().equals("projectile_line")
					|| projectileId.getPath().equals("projectile_targeted"));
			case "bellringer" -> amount == 10.0F && projectileId.getPath().equals("projectile_line");
			default -> false;
		};
		return scaled ? BossHardcodedDamageScaling.scaleFixed(owner, amount) : amount;
	}
}
