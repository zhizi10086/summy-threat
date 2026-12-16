package com.summy.threat.reward;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.summy.threat.Config;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

public final class ThreatRareLoot {
	private static final Map<ResourceLocation, PoolSpec> SUPPORTED = Map.of(
			id("entities/zombie"), new PoolSpec("pool1", List.of("iron_ingot", "carrot", "potato")),
			id("entities/drowned"), new PoolSpec("pool1", List.of("copper_ingot")),
			id("entities/wither_skeleton"), new PoolSpec("pool2", List.of("wither_skeleton_skull")));
	// 战利品重载每次生成新池，旧池不留引用。物品条目和其函数仍由原池结算。
	private static final Map<LootPool, Rule> RULES = Collections.synchronizedMap(new WeakHashMap<>());

	private ThreatRareLoot() {}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onLootTableLoad(LootTableLoadEvent event) {
		PoolSpec spec = SUPPORTED.get(event.getName());
		if (spec == null) return;
		LootPool pool = event.getTable().getPool(spec.name());
		if (pool == null) return;
		JsonObject json = LootDataType.TABLE.parser().toJsonTree(pool, LootPool.class).getAsJsonObject();
		Rule rule = recognize(event.getName(), spec.items(), json);
		if (rule != null) RULES.put(pool, rule);
	}

	static Rule recognize(ResourceLocation table, List<String> expectedItems, JsonObject json) {
		JsonArray conditions = json.getAsJsonArray("conditions");
		JsonArray entries = json.getAsJsonArray("entries");
		if (conditions == null || conditions.size() != 2 || entries == null || entries.size() != expectedItems.size()
				|| !json.get("rolls").isJsonPrimitive() || json.get("rolls").getAsFloat() != 1.0F
				|| !json.get("bonus_rolls").isJsonPrimitive() || json.get("bonus_rolls").getAsFloat() != 0.0F) return null;
		JsonObject kill = conditions.get(0).getAsJsonObject();
		JsonObject chance = conditions.get(1).getAsJsonObject();
		if (!hasType(kill, "condition", "killed_by_player")
				|| !hasType(chance, "condition", "random_chance_with_looting")) return null;
		for (int i = 0; i < entries.size(); i++) {
			JsonObject entry = entries.get(i).getAsJsonObject();
			if (!hasType(entry, "type", "item") || !hasType(entry, "name", expectedItems.get(i))) return null;
		}
		return new Rule(table, chance.get("chance").getAsFloat(), chance.get("looting_multiplier").getAsFloat());
	}

	public static boolean test(LootPool pool, LootContext context, Predicate<LootContext> original) {
		Rule rule = RULES.get(pool);
		if (rule == null || !(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof LivingEntity victim)
				|| !context.hasParam(LootContextParams.DAMAGE_SOURCE)
				|| !rule.table().equals(victim.getLootTable())) return original.test(context);
		int tl = ThreatRewards.effectiveTl(victim);
		if (tl == 0) return original.test(context);
		double multiplier = ThreatRewardRules.extend(Config.TL_RARE_REWARD[Math.min(tl, 20)].get(), tl, false);
		if (multiplier == 1.0D) return original.test(context);
		// 仅替换已确认的两项池级条件中的概率；玩家击杀条件仍在随机数之前。
		return context.hasParam(LootContextParams.LAST_DAMAGE_PLAYER)
				&& context.getRandom().nextFloat() < ThreatRewardRules.rareChance(
						rule.chance() + context.getLootingModifier() * rule.lootingBonus(), multiplier);
	}

	private static boolean hasType(JsonObject object, String field, String path) {
		return object.has(field) && id(path).equals(ResourceLocation.tryParse(object.get(field).getAsString()));
	}

	private static ResourceLocation id(String path) {
		return new ResourceLocation("minecraft", path);
	}

	record Rule(ResourceLocation table, float chance, float lootingBonus) {}
	private record PoolSpec(String name, List<String> items) {}
}
