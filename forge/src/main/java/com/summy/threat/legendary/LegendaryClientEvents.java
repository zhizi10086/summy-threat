package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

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
	}

	@SubscribeEvent
	public static void addDragonLayers(EntityRenderersEvent.AddLayers event) {
		// 冰火是可选模组，通过已核对的实体与渲染器注册名接入。
		for (String id : new String[] {"fire_dragon", "ice_dragon", "lightning_dragon"}) {
			var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.fromNamespaceAndPath("iceandfire", id));
			if (type != null && event.getEntityRenderer(type) instanceof LivingEntityRenderer<?, ?> renderer
					&& DragonScaleSurface.isIceAndFireRenderer(renderer)) {
				DragonScaleSurface.addIceAndFireLayer(renderer);
			}
		}
	}

	@SubscribeEvent
	public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerEntityRenderer(ModLegendaryEntities.JADE_LIGHT_BEAM.get(),
				JadeLightBeamRenderer::new);
		event.registerEntityRenderer(ModLegendaryEntities.THREAT_VISUAL.get(),
				ThreatVisualRenderer::new);
	}
}
