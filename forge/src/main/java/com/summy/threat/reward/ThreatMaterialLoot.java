package com.summy.threat.reward;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class ThreatMaterialLoot extends LootModifier {
	public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> SERIALIZERS =
			DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, SummyThreat.MOD_ID);
	private static final Codec<ThreatMaterialLoot> CODEC = RecordCodecBuilder.create(
			instance -> codecStart(instance).apply(instance, ThreatMaterialLoot::new));
	private static final TagKey<Item> MATERIALS = TagKey.create(Registries.ITEM,
			new ResourceLocation(SummyThreat.MOD_ID, "threat_reward_materials"));

	static {
		SERIALIZERS.register("threat_materials", () -> CODEC);
	}

	private ThreatMaterialLoot(LootItemCondition[] conditions) {
		super(conditions);
	}

	@Override
	protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
		if (!(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof LivingEntity victim)
				|| !context.hasParam(LootContextParams.DAMAGE_SOURCE)
				|| !victim.getLootTable().equals(context.getQueriedLootTableId())) return loot;
		int tl = ThreatRewards.effectiveTl(victim);
		if (tl == 0) return loot;
		double multiplier = ThreatRewardRules.extend(Config.TL_MATERIAL_REWARD[Math.min(tl, 20)].get(), tl, true);
		if (multiplier == 1.0D) return loot;
		// Forge 已拆过原始物品栈；新增部分仍须按物品自身的最大堆叠拆开。
		ObjectArrayList<ItemStack> result = new ObjectArrayList<>(loot.size());
		for (ItemStack stack : loot) {
			if (stack.isEmpty() || !stack.is(MATERIALS)) {
				result.add(stack);
				continue;
			}
			int remaining = ThreatRewardRules.scaleCount(stack.getCount(), multiplier, context.getRandom()::nextDouble);
			while (remaining > 0) {
				int count = Math.min(stack.getMaxStackSize(), remaining);
				result.add(stack.copyWithCount(count));
				remaining -= count;
			}
		}
		return result;
	}

	@Override
	public Codec<? extends IGlobalLootModifier> codec() {
		return CODEC;
	}
}
