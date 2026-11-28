package com.summy.threat.mixin.iceandfire;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.summy.threat.compat.IceAndFireRoles;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.entity.TamableAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.UUID;

@Mixin(TamableAnimal.class)
abstract class DragonOwnershipMixin {
	@WrapMethod(method = "setTame")
	private void summyThreat$refreshAfterTame(boolean tame, Operation<Void> original) {
		TamableAnimal animal = (TamableAnimal) (Object) this;
		if (!IceAndFireRoles.canRefresh(animal)) {
			original.call(tame);
			return;
		}
		boolean previouslyOwned = summyThreat$owned(animal);
		float fraction = animal.getHealth() / animal.getMaxHealth();
		original.call(tame);
		if (previouslyOwned != summyThreat$owned(animal)) {
			MonsterScaler.refreshIceAndFireDragon(animal, fraction);
		}
	}

	@WrapMethod(method = "setOwnerUUID")
	private void summyThreat$refreshAfterOwner(UUID owner, Operation<Void> original) {
		TamableAnimal animal = (TamableAnimal) (Object) this;
		if (!IceAndFireRoles.canRefresh(animal)) {
			original.call(owner);
			return;
		}
		boolean previouslyOwned = summyThreat$owned(animal);
		float fraction = animal.getHealth() / animal.getMaxHealth();
		original.call(owner);
		if (previouslyOwned != summyThreat$owned(animal)) {
			MonsterScaler.refreshIceAndFireDragon(animal, fraction);
		}
	}

	@Unique
	private static boolean summyThreat$owned(TamableAnimal animal) {
		return animal.isTame() || animal.getOwnerUUID() != null;
	}
}
