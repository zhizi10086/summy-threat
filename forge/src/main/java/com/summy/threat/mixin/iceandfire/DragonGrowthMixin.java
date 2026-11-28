package com.summy.threat.mixin.iceandfire;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.summy.threat.compat.IceAndFireRoles;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = IceAndFireMixinPlugin.DRAGON, remap = false)
abstract class DragonGrowthMixin {
	@WrapMethod(method = "updateAttributes()V", remap = false)
	private void summyThreat$refreshAfterNativeGrowth(Operation<Void> original) {
		LivingEntity dragon = (LivingEntity) (Object) this;
		if (!IceAndFireRoles.canRefresh(dragon)) {
			original.call();
			return;
		}
		double baseHealth = dragon.getAttributeBaseValue(Attributes.MAX_HEALTH);
		double baseAttack = dragon.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
		double baseArmor = dragon.getAttributeBaseValue(Attributes.ARMOR);
		float fraction = dragon.getHealth() / dragon.getMaxHealth();
		original.call();
		// 自然长龄、龙食与装备刷新都会进这里；只在原生战斗属性确实变化时重算。
		if (dragon.getAttributeBaseValue(Attributes.MAX_HEALTH) != baseHealth
				|| dragon.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) != baseAttack
				|| dragon.getAttributeBaseValue(Attributes.ARMOR) != baseArmor) {
			MonsterScaler.refreshIceAndFireDragon(dragon, fraction);
		}
	}
}
