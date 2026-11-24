package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.summy.threat.SummyThreat;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** 第一人称下用同一张锁定贴图提示被选中的玩家。 */
final class ArmorBreakerOverlay {
	static final ResourceLocation LOCK = new ResourceLocation(SummyThreat.MOD_ID,
			"textures/effect/threat_armor_breaker_lock.png");
	static final int COPPER = 0xFFAC73;

	static final IGuiOverlay OVERLAY = (gui, graphics, partialTick, width, height) -> {
		var client = Minecraft.getInstance();
		var player = client.player;
		if (client.level == null || player == null || !player.isAlive() || client.options.hideGui
				|| client.getCameraEntity() != player || !client.options.getCameraType().isFirstPerson()) {
			return;
		}
		float alpha = 0.0F;
		float progress = 0.0F;
		for (var visual : client.level.getEntitiesOfClass(ThreatVisualEntity.class,
				player.getBoundingBox().inflate(3.0D))) {
			if (visual.category() == ThreatVisualEntity.LEADER && "armor_breaker".equals(visual.visualId())
					&& visual.drawnPhase() == ThreatVisualEntity.WARNING && visual.skillTargetId() == player.getId()) {
				alpha = Math.max(alpha, visual.opacity(partialTick));
				progress = Math.max(progress, visual.progress());
			}
		}
		if (alpha <= 0.0F) {
			return;
		}
		int size = Math.round(Mth.lerp(progress, 70.0F, 46.0F));
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		graphics.setColor(((COPPER >>> 16) & 255) / 255.0F, ((COPPER >>> 8) & 255) / 255.0F,
				(COPPER & 255) / 255.0F, alpha * 0.9F);
		graphics.blit(LOCK, (width - size) / 2, (height - size) / 2, size, size,
				0.0F, 0.0F, 32, 32, 32, 32);
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.disableBlend();
	};

	private ArmorBreakerOverlay() {
	}
}
