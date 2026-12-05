package com.summy.threat.potion;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.item.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.crafting.StrictNBTIngredient;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.stream.Stream;

/** 复用原版药瓶、状态同步、效果替换及投掷衰减。 */
public final class ThreatPotions {
	private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, SummyThreat.MOD_ID);
	private static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, SummyThreat.MOD_ID);
	private static final double ARMOR_STEP = 0.20D;
	private static final String MAIL_UP = "11df819b-6d26-4cef-a9d0-94a4c4c432c3";
	private static final String MAIL_DOWN = "6d7741e8-3ea0-4d15-be60-f09339bd67e4";
	public static final Family STONESKIN = family("stoneskin", MobEffectCategory.BENEFICIAL, 0xD3A56C,
			180, 480, 90, MAIL_UP, ARMOR_STEP);
	public static final Family ARMOR_EROSION = family("armor_erosion", MobEffectCategory.HARMFUL, 0xA8C568,
			90, 240, 45, MAIL_DOWN, -ARMOR_STEP);
	public static final Family SPELL_BARRIER = family("spell_barrier", MobEffectCategory.BENEFICIAL, 0x63DCE8,
			180, 480, 90, null, 0);
	public static final Family SPELL_BREAK = family("spell_break", MobEffectCategory.HARMFUL, 0xE17DCF,
			90, 240, 45, null, 0);
	public static final Family ANCHORING = family("anchoring", MobEffectCategory.HARMFUL, 0xB5A1FF,
			480, 960, 0, null, 0);
	public static final Family QUIET_DOMAIN = family("quiet_domain", MobEffectCategory.BENEFICIAL, 0x6EC49C,
			480, 0, 0, null, 0);
	public static final List<Family> FIRST_BATCH = List.of(STONESKIN, ARMOR_EROSION, SPELL_BARRIER,
			SPELL_BREAK, ANCHORING, QUIET_DOMAIN);
	public static final Family STEADINESS = family("steadiness", MobEffectCategory.BENEFICIAL, 0xE9BF62,
			180, 480, 90, Attributes.KNOCKBACK_RESISTANCE, "663aeb64-456a-4147-b0e2-3f2b07eedde3", 0.20D,
			AttributeModifier.Operation.ADDITION);
	public static final Family IMBALANCE = family("imbalance", MobEffectCategory.HARMFUL, 0xC26850,
			90, 240, 45, Attributes.KNOCKBACK_RESISTANCE, "08b9a39b-3ae0-4543-9d78-3bd1f8d6bb0c", -0.20D,
			AttributeModifier.Operation.ADDITION);
	public static final Family VITALITY = family("vitality", MobEffectCategory.BENEFICIAL, 0xF18498,
			180, 480, 90, null, 0);
	public static final Family WITHERED_VITALITY = family("withered_vitality", MobEffectCategory.HARMFUL, 0xA381BC,
			90, 240, 45, null, 0);
	public static final Family SHIELD_BREAK = family("shield_break", MobEffectCategory.HARMFUL, 0x6D9AF4,
			60, 180, 30, null, 0);
	public static final Family UNRANKED = family("unranked", MobEffectCategory.BENEFICIAL, 0x8BCDD2,
			180, 0, 0, null, 0);
	private static final List<Family> FAMILIES = Stream.concat(FIRST_BATCH.stream(),
			Stream.of(STEADINESS, IMBALANCE, VITALITY, WITHERED_VITALITY, SHIELD_BREAK, UNRANKED))
			.toList();

	private ThreatPotions() {}

	public static void register(IEventBus bus) {
		EFFECTS.register(bus);
		POTIONS.register(bus);
		bus.addListener(ThreatPotions::setup);
	}

	private static void setup(FMLCommonSetupEvent event) {
		event.enqueueWork(() -> {
			brew(Potions.AWKWARD, Items.IRON_INGOT, STONESKIN.normal());
			brew(Potions.AWKWARD, Items.AMETHYST_SHARD, SPELL_BARRIER.normal());
			brew(Potions.AWKWARD, Items.CHORUS_FRUIT, ANCHORING.normal());
			brew(Potions.AWKWARD, ModItems.EXIMUS_ESSENCE.get(), QUIET_DOMAIN.normal());
			brew(Potions.AWKWARD, Items.BRICK, STEADINESS.normal());
			brew(Potions.HEALING, Items.GOLDEN_CARROT, VITALITY.normal());
			brew(Potions.AWKWARD, Items.PRISMARINE_SHARD, SHIELD_BREAK.normal());
			brew(QUIET_DOMAIN.normal(), Items.CLOCK, UNRANKED.normal());
			invert(STONESKIN, ARMOR_EROSION);
			invert(SPELL_BARRIER, SPELL_BREAK);
			invert(STEADINESS, IMBALANCE);
			invert(VITALITY, WITHERED_VITALITY);
			for (Family family : FAMILIES) {
				if (family.extended() != null) brew(family.normal(), Items.REDSTONE, family.extended());
				if (family.strong() != null) brew(family.normal(), Items.GLOWSTONE_DUST, family.strong());
			}
		});
	}

	private static void invert(Family positive, Family negative) {
		brew(positive.normal(), Items.FERMENTED_SPIDER_EYE, negative.normal());
		brew(positive.extended(), Items.FERMENTED_SPIDER_EYE, negative.extended());
		brew(positive.strong(), Items.FERMENTED_SPIDER_EYE, negative.strong());
	}

	private static void brew(Potion input, Item ingredient, Potion output) {
		// 标准 Forge 配方可被 JEI 读取；严格匹配药水 NBT，避免跨药效或吞掉自定义效果。
		addBottleRecipe(Items.POTION, input, ingredient, output);
		if (!isDrinkOnly(input) && !isDrinkOnly(output)) {
			addBottleRecipe(Items.SPLASH_POTION, input, ingredient, output);
			addBottleRecipe(Items.LINGERING_POTION, input, ingredient, output);
		}
	}

	private static void addBottleRecipe(Item bottle, Potion input, Item ingredient, Potion output) {
		BrewingRecipeRegistry.addRecipe(StrictNBTIngredient.of(PotionUtils.setPotion(new ItemStack(bottle), input)),
				Ingredient.of(ingredient), PotionUtils.setPotion(new ItemStack(bottle), output));
	}

	public static boolean isQuietDomain(ItemStack stack) {
		return QUIET_DOMAIN.normal() == PotionUtils.getPotion(stack);
	}

	public static boolean isDrinkOnly(ItemStack stack) {
		return isDrinkOnly(PotionUtils.getPotion(stack.getTag()));
	}

	public static boolean isDrinkOnly(Potion potion) {
		return QUIET_DOMAIN.normalEntry().isPresent() && potion == QUIET_DOMAIN.normal()
				|| UNRANKED.normalEntry().isPresent() && potion == UNRANKED.normal();
	}

	public static void hideDrinkOnlyThrowableVariants(BuildCreativeModeTabContentsEvent event) {
		for (Item item : List.of(Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) {
			event.getEntries().remove(PotionUtils.setPotion(new ItemStack(item), QUIET_DOMAIN.normal()));
			event.getEntries().remove(PotionUtils.setPotion(new ItemStack(item), UNRANKED.normal()));
		}
	}

	public static boolean isAnchored(LivingEntity entity) {
		return entity.hasEffect(ANCHORING.effect());
	}

	@SubscribeEvent
	public static void onPotionTooltip(ItemTooltipEvent event) {
		ItemStack stack = event.getItemStack();
		if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION)
				&& !stack.is(Items.LINGERING_POTION) && !stack.is(Items.TIPPED_ARROW)) return;
		Potion potion = PotionUtils.getPotion(stack);
		for (Family family : FAMILIES) {
			if (potion != family.normal() && potion != family.extended() && potion != family.strong()) continue;
			String key = "tooltip.summy_threat.potion." + family.id();
			if (family == SPELL_BARRIER || family == SPELL_BREAK) {
				event.getToolTip().add(Component.translatable(key, PotionClientSettings.current().magicPoints() * (potion == family.strong() ? 2 : 1))
						.withStyle(ChatFormatting.GRAY));
			} else if (family == VITALITY || family == WITHERED_VITALITY || family == SHIELD_BREAK) {
				int step = family == SHIELD_BREAK ? PotionClientSettings.current().shieldDamagePercent()
						: PotionClientSettings.current().healingPercent();
				event.getToolTip().add(Component.translatable(key, step * (potion == family.strong() ? 2 : 1))
						.withStyle(ChatFormatting.GRAY));
			} else if (family == QUIET_DOMAIN) {
				int width = PotionClientSettings.current().sectionRadius() * 2 + 1;
				event.getToolTip().add(Component.translatable(key, width, width, width).withStyle(ChatFormatting.GRAY));
			} else if (family == ANCHORING || family == UNRANKED) {
				event.getToolTip().add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
			}
			return;
		}
	}

	@SubscribeEvent
	public static void onEnderTeleport(EntityTeleportEvent.EnderEntity event) {
		// 此事件也能由模组调用，只拦截已确认的两种原版敌对单位。
		if ((event.getEntity().getType() == EntityType.ENDERMAN || event.getEntity().getType() == EntityType.SHULKER)
				&& event.getEntity() instanceof LivingEntity living && isAnchored(living)) {
			event.setCanceled(true);
		}
	}

	public static int magicResistanceDelta(LivingEntity target) {
		return Config.POTION_MAGIC_POINTS.get() * (effectLevel(target, SPELL_BARRIER) - effectLevel(target, SPELL_BREAK));
	}

	public static double shieldDamageMultiplier(LivingEntity target) {
		return 1.0D + Config.POTION_SHIELD_DAMAGE_PERCENT.get() * effectLevel(target, SHIELD_BREAK) / 100.0D;
	}

	@SubscribeEvent
	public static void onLivingHeal(LivingHealEvent event) {
		LivingEntity target = event.getEntity();
		if (target.level().isClientSide()) return;
		// 同组先按百分比相抵，再乘当前事件量，和其它减疗各自结算。
		int netLevel = effectLevel(target, VITALITY) - effectLevel(target, WITHERED_VITALITY);
		if (netLevel != 0) event.setAmount((float) (event.getAmount() * (1.0D + Config.POTION_HEALING_PERCENT.get() * netLevel / 100.0D)));
	}

	private static int effectLevel(LivingEntity entity, Family family) {
		MobEffectInstance effect = entity.getEffect(family.effect());
		return effect == null ? 0 : Math.min(2, 1 + effect.getAmplifier());
	}

	private static Family family(String id, MobEffectCategory category, int color, int normalSeconds,
			int extendedSeconds, int strongSeconds, String armorId, double armorStep) {
		return family(id, category, color, normalSeconds, extendedSeconds, strongSeconds,
				Attributes.ARMOR, armorId, armorStep, AttributeModifier.Operation.MULTIPLY_BASE);
	}

	private static Family family(String id, MobEffectCategory category, int color, int normalSeconds,
			int extendedSeconds, int strongSeconds, Attribute attribute, String modifierId, double step,
			AttributeModifier.Operation operation) {
		RegistryObject<MobEffect> effect = EFFECTS.register(id, () -> {
			MobEffect result = new ThreatEffect(category, color);
			if (modifierId != null) {
				// 同一组的正负百分比相加；等级替换与移除由原版处理。
				result.addAttributeModifier(attribute, modifierId, step, operation);
			}
			return result;
		});
		return new Family(id, effect, potion(id, id, effect, normalSeconds, 0),
				potion(id, "long_" + id, effect, extendedSeconds, 0),
				potion(id, "strong_" + id, effect, strongSeconds, 1));
	}

	private static RegistryObject<Potion> potion(String name, String id, RegistryObject<MobEffect> effect,
			int seconds, int amplifier) {
		return seconds == 0 ? null : POTIONS.register(id,
				() -> new Potion(SummyThreat.MOD_ID + "." + name, new MobEffectInstance(effect.get(), seconds * 20, amplifier)));
	}

	public record Family(String id, RegistryObject<MobEffect> effectEntry, RegistryObject<Potion> normalEntry,
			RegistryObject<Potion> extendedEntry, RegistryObject<Potion> strongEntry) {
		public MobEffect effect() { return effectEntry.get(); }
		public Potion normal() { return normalEntry.get(); }
		public Potion extended() { return extendedEntry == null ? null : extendedEntry.get(); }
		public Potion strong() { return strongEntry == null ? null : strongEntry.get(); }
	}

	private static final class ThreatEffect extends MobEffect {
		private ThreatEffect(MobEffectCategory category, int color) { super(category, color); }

		@Override
		public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
			return modifier.getAmount() * (1 + Math.min(1, amplifier));
		}
	}

}
