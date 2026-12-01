package com.summy.threat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.threat.reward.ThreatRareLoot;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

@Mixin(LootPool.class)
public abstract class ThreatLootPoolMixin {
	@WrapOperation(method = "addRandomItems(Ljava/util/function/Consumer;Lnet/minecraft/world/level/storage/loot/LootContext;)V",
			at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z", remap = false))
	private boolean summyThreat$scaleRecognizedRarePool(Predicate<LootContext> predicate, Object context,
			Operation<Boolean> original) {
		return ThreatRareLoot.test((LootPool) (Object) this, (LootContext) context,
				value -> original.call(predicate, value));
	}
}
