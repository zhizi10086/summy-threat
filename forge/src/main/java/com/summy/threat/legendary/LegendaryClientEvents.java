package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/** 传奇动作客户端渲染注册。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID,
		bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LegendaryClientEvents {
	private LegendaryClientEvents() {
	}

	@SubscribeEvent
	public static void registerOverlays(RegisterGuiOverlaysEvent event) {
		event.registerAbove(VanillaGuiOverlay.VIGNETTE.id(), "frightful_presence",
				FrightfulPresenceOverlay.OVERLAY);
		// 高生命值玩家的多排红心可能延伸到屏幕中央。
		event.registerAbove(VanillaGuiOverlay.PLAYER_HEALTH.id(), "armor_breaker_lock",
				ArmorBreakerOverlay.OVERLAY);
	}

	@SubscribeEvent
	public static void addDragonLayers(EntityRenderersEvent.AddLayers event) {
		DragonScaleSurface.addLivingLayers(event);
	}

	@SubscribeEvent
	public static void registerDefenseShaders(RegisterShadersEvent event) throws IOException {
		DragonScaleSurface.registerShaders(event);
		JadeVfxRenderer.registerShader(event);
	}

	@SubscribeEvent
	public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerEntityRenderer(ModLegendaryEntities.JADE_LIGHT_BEAM.get(),
				JadeLightBeamRenderer::new);
		event.registerEntityRenderer(ModLegendaryEntities.THREAT_VISUAL.get(),
				ThreatVisualRenderer::new);
	}
}
