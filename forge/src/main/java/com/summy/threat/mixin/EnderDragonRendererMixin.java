package com.summy.threat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.summy.threat.legendary.DragonScaleSurface;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonRenderer.class)
abstract class EnderDragonRendererMixin {
	private static EnderDragonRenderer.DragonModel summyThreat$model(Object renderer) {
		try {
			for (var field : renderer.getClass().getDeclaredFields()) {
				if (!EnderDragonRenderer.DragonModel.class.isAssignableFrom(field.getType())) continue;
				field.setAccessible(true);
				return (EnderDragonRenderer.DragonModel) field.get(renderer);
			}
		} catch (Throwable ignored) {
			// ??????????????????????????
		}
		return null;
	}

	// 原皮和发光眼睛已提交，龙体坐标系尚未弹出。
	@Inject(method = "render(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", shift = At.Shift.AFTER, ordinal = 3,
					target = "Lnet/minecraft/client/renderer/entity/EnderDragonRenderer$DragonModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"))
	private void summyThreat$renderScales(EnderDragon dragon, float yaw, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, CallbackInfo ci) {
		var model = summyThreat$model(this);
		if (model != null) DragonScaleSurface.renderEnderDragon(dragon, model, pose, partialTick);
	}
}
