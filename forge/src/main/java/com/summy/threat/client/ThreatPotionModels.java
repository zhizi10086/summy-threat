package com.summy.threat.client;

import com.summy.threat.SummyThreat;
import com.summy.threat.potion.ThreatPotions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** ST 药瓶增加专用徽记，原版和其他模组药水仍使用各自的模型。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ThreatPotionModels {
	private static final List<String> BOTTLES = List.of("potion", "splash_potion", "lingering_potion");

	private ThreatPotionModels() {}

	@SubscribeEvent
	public static void register(ModelEvent.RegisterAdditional event) {
		for (String bottle : BOTTLES) {
			for (var family : ThreatPotions.FIRST_BATCH) {
				if (hasModel(bottle, family)) event.register(modelId(bottle, family));
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void bake(ModelEvent.ModifyBakingResult event) {
		for (String bottle : BOTTLES) {
			var normalModel = new ModelResourceLocation(ResourceLocation.withDefaultNamespace(bottle), "inventory");
			Map<Potion, BakedModel> alternatives = new HashMap<>();
			for (var family : ThreatPotions.FIRST_BATCH) {
				if (!hasModel(bottle, family)) continue;
				BakedModel model = event.getModels().get(modelId(bottle, family));
				if (model == null) continue;
				alternatives.put(family.normal(), model);
				if (family.extended() != null) alternatives.put(family.extended(), model);
				if (family.strong() != null) alternatives.put(family.strong(), model);
			}
			event.getModels().computeIfPresent(normalModel,
					(id, vanilla) -> new PotionBottleModel(vanilla, Map.copyOf(alternatives)));
		}
	}

	private static boolean hasModel(String bottle, ThreatPotions.Family family) {
		return bottle.equals("potion") || family != ThreatPotions.QUIET_DOMAIN;
	}

	private static ResourceLocation modelId(String bottle, ThreatPotions.Family family) {
		return ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID, "item/threat_potions/" + family.id() + "_" + bottle);
	}

	private static final class PotionBottleModel extends BakedModelWrapper<BakedModel> {
		private final ItemOverrides overrides;

		private PotionBottleModel(BakedModel original, Map<Potion, BakedModel> alternatives) {
			super(original);
			this.overrides = new ItemOverrides() {
				@Override
				public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
					BakedModel alternate = alternatives.get(PotionUtils.getPotion(stack));
					return alternate == null ? original.getOverrides().resolve(original, stack, level, entity, seed) : alternate;
				}
			};
		}

		@Override
		public ItemOverrides getOverrides() { return overrides; }
	}
}
