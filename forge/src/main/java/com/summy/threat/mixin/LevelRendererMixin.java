package com.summy.threat.mixin;

import com.summy.threat.legendary.DragonScaleSurface;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void summyThreat$indexDefenseVisuals(CallbackInfo ci) {
		DragonScaleSurface.beginFrame();
	}
}
