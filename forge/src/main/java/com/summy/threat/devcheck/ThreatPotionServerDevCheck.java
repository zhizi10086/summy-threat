package com.summy.threat.devcheck;

import com.mojang.authlib.GameProfile;
import com.summy.threat.Config;
import com.summy.threat.combat.MagicResistance;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.item.ModItems;
import com.summy.threat.pcf.CdfManager;
import com.summy.threat.pcf.PcfManager;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.pcf.TlSelector;
import com.summy.threat.potion.QuietDomain;
import com.summy.threat.potion.PotionClientSettings;
import com.summy.threat.api.ThreatConfigApi;
import com.summy.threat.potion.ThreatPotions;
import com.summy.threat.scaling.CombatMeter;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.List;
import java.util.UUID;

/** 在 Forge 的真实注册表和酿造链上核对新增药水。 */
final class ThreatPotionServerDevCheck {
	private ThreatPotionServerDevCheck() {}

	static void run(ServerLevel level, ServerPlayer player, List<String> failures) {
		for (String id : List.of("stoneskin", "armor_erosion", "spell_barrier", "spell_break",
				"anchoring", "quiet_domain")) {
			check(failures, ForgeRegistries.POTIONS.containsKey(new ResourceLocation("summy_threat", id)),
					"新增药水已注册：" + id);
		}
		ItemStack awkward = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.AWKWARD);
		ItemStack rock = BrewingRecipeRegistry.getOutput(awkward, new ItemStack(Items.IRON_INGOT));
		check(failures, recipeIs(rock, "stoneskin"), "粗制＋铁锭酿成岩肤");
		brewing(awkward, failures);
		armorAndMagic(level, player, failures);
		mixedLevels(level, failures);
		quietDomain(level, player, failures);
		anchoring(level, player, failures);
		secondBatch(level, player, failures);
		configuredPotions(level, player, failures);
	}

	private static void configuredPotions(ServerLevel level, ServerPlayer player, List<String> failures) {
		var changed = java.util.Map.of(
				"difficulty.mode", "FREE",
				"potions.combat.magic_points_per_level", 9,
				"potions.combat.healing_percent_per_level", 35,
				"potions.combat.shield_damage_percent_per_level", 40,
				"potions.quiet_domain.section_radius", 0,
				"defense.eximus_shield.break_guard_ticks", 4);
		var previous = new java.util.LinkedHashMap<String, Object>();
		changed.keySet().forEach(key -> previous.put(key, ThreatConfigApi.get(key)));
		var mob = EntityType.ZOMBIE.create(level);
		var oldPos = player.position();
		var worldData = (net.minecraft.world.level.storage.ServerLevelData) level.getLevelData();
		long tick = level.getGameTime();
		try {
			var center = new BlockPos(240, 80, 240);
			var adjacent = center.east(16);
			player.setPos(center.getX(), center.getY(), center.getZ());
			QuietDomain.activate(player, 120);
			ThreatConfigApi.setMany(changed);
			check(failures, QuietDomain.activeAt(level, adjacent), "新半径不追改已存在的静域");
			var drink = bottle(Items.POTION, ThreatPotions.QUIET_DOMAIN.normal());
			drink.getItem().finishUsingItem(drink, level, player);
			check(failures, QuietDomain.activeAt(level, center) && !QuietDomain.activeAt(level, adjacent),
					"半径 0 仅覆盖饮用点所在子区块");

			applyPotion(mob, "strong_spell_barrier");
			applyPotion(mob, "spell_break");
			applyPotion(mob, "vitality");
			applyPotion(mob, "strong_withered_vitality");
			check(failures, ThreatPotions.magicResistanceDelta(mob) == 9 && near(heal(mob, 10), 6.5D),
					"自定义 9/35 按强弱等级差结算法抗与实际治疗");
			mob.removeAllEffects();
			mob.getPersistentData().putBoolean(MonsterScaler.TAG_EXIMUS, true);
			EximusShield.refresh(mob, 20, true);
			applyPotion(mob, "strong_shield_break");
			mob.getPersistentData().putDouble(EximusShield.TAG_SHIELD, 25);
			float hp = mob.getHealth();
			var damage = new net.minecraftforge.event.entity.living.LivingDamageEvent(mob,
					level.damageSources().playerAttack(player), 10);
			EximusShield.onLivingDamage(damage);
			double shieldLeft = EximusShield.current(mob);
			check(failures, near(shieldLeft, 7) && near(damage.getAmount(), 0),
					"破卫 II 的自定义 40% 每级实扣 18 盾且无生命伤害");
			damage.setAmount(10);
			EximusShield.onLivingDamage(damage);
			worldData.setGameTime(tick + 3);
			check(failures, EximusShield.isGuarded(mob) && near(damage.getAmount(), 0) && near(mob.getHealth(), hp),
					"保护 4 刻的配置在第 3 刻仍生效，破盾当击无溢伤");
			worldData.setGameTime(tick + 4);
			check(failures, !EximusShield.isGuarded(mob), "保护 4 刻的配置在第 4 刻结束");
			ThreatConfigApi.set("defense.eximus_shield.break_guard_ticks", 0);
			mob.getPersistentData().putDouble(EximusShield.TAG_SHIELD, 2);
			damage.setAmount(10);
			EximusShield.onLivingDamage(damage);
			check(failures, near(damage.getAmount(), 0) && !EximusShield.isGuarded(mob),
					"保护 0 刻关闭后续无敌，仍阻挡破盾当击的溢伤");
			var snapshot = com.summy.threat.network.RegistrySyncPacket.current().data().getCompound("potion_config");
			PotionClientSettings.apply(snapshot);
			check(failures, PotionClientSettings.current().equals(new PotionClientSettings(9, 35, 40, 0)),
					"提示快照传递当前服端配置");
			com.summy.threat.SummyThreat.LOGGER.info("[POTION-CONFIG] 25 点护盾首次受击后余量={}；已对账法抗、治疗、静域半径及破盾期限", shieldLeft);
		} finally {
			PotionClientSettings.clear();
			worldData.setGameTime(tick);
			QuietDomain.activate(player, 0);
			player.setPos(oldPos);
			EximusShield.clear(mob);
			ThreatConfigApi.setMany(previous);
		}
	}

	private static void mixedLevels(ServerLevel level, List<String> failures) {
		var mob = EntityType.ZOMBIE.create(level);
		mob.getAttribute(Attributes.ARMOR).setBaseValue(20);
		mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5D);
		for (int sign : new int[]{-1, 1}) {
			String positive = sign > 0 ? "strong_" : "";
			String negative = sign < 0 ? "strong_" : "";
			String label = sign > 0 ? "II＋I" : "I＋II";
			applyPotion(mob, positive + "stoneskin");
			applyPotion(mob, negative + "armor_erosion");
			applyPotion(mob, positive + "spell_barrier");
			applyPotion(mob, negative + "spell_break");
			applyPotion(mob, positive + "steadiness");
			applyPotion(mob, negative + "imbalance");
			applyPotion(mob, positive + "vitality");
			applyPotion(mob, negative + "withered_vitality");
			double armor = mob.getAttributeValue(Attributes.ARMOR);
			int magic = ThreatPotions.magicResistanceDelta(mob);
			double knockback = mob.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
			double healed = heal(mob, 10);
			check(failures, near(armor, 20 + 4 * sign), "岩肤／蚀甲 " + label);
			check(failures, magic == 15 * sign, "法障／破法 " + label);
			check(failures, near(knockback, 0.5D + 0.2D * sign), "定势／失衡 " + label);
			check(failures, near(healed, 10 + 2 * sign), "润生／枯生 " + label);
			com.summy.threat.SummyThreat.LOGGER.info(
					"[POTION-MIXED] {} 护甲={} 法抗修正={} 击退抗性={} 实际治疗={}", label, armor, magic, knockback, healed);
			mob.removeAllEffects();
		}
	}

	private static void secondBatch(ServerLevel level, ServerPlayer player, List<String> failures) {
		var ids = List.of("steadiness", "imbalance", "vitality", "withered_vitality", "shield_break", "unranked");
		boolean registered = ids.stream().allMatch(id -> ForgeRegistries.POTIONS.containsKey(potionId(id)));
		check(failures, registered, "次批六款药水已注册");
		if (!registered) return;
		secondBatchBrewing(level, failures);
		for (String id : ids.subList(0, 5)) {
			var normal = ForgeRegistries.POTIONS.getValue(potionId(id));
			var extended = ForgeRegistries.POTIONS.getValue(potionId("long_" + id));
			var strong = ForgeRegistries.POTIONS.getValue(potionId("strong_" + id));
			check(failures, normal != null && extended != null && strong != null
					&& extended.getEffects().get(0).getDuration() > normal.getEffects().get(0).getDuration()
					&& strong.getEffects().get(0).getDuration() < normal.getEffects().get(0).getDuration()
					&& strong.getEffects().get(0).getAmplifier() == 1, id + " 普通、延长和强效档有效");
		}
		var oldMode = Config.ENVIRONMENT_TIER_MODE.get();
		int oldTl = ScalingState.globalTl();
		try {
			Config.ENVIRONMENT_TIER_MODE.set(Config.TierMode.FREE);
			ScalingState.refresh();
			ScalingState.setGlobalTl(20);
			var mob = EntityType.ZOMBIE.create(level);
			var resistance = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
			resistance.setBaseValue(0.5D);
			applyPotion(mob, "steadiness");
			check(failures, near(resistance.getValue(), 0.7), "定势 I 增加 20 个百分点");
			applyPotion(mob, "strong_steadiness");
			check(failures, near(resistance.getValue(), 0.9), "定势 II 增加 40 个百分点");
			applyPotion(mob, "strong_imbalance");
			check(failures, near(resistance.getValue(), 0.5), "定势 II 与失衡 II 抵消");
			mob.removeEffect(potionEffect("steadiness"));
			check(failures, near(resistance.getValue(), 0.1), "失衡 II 单独降低 40 个百分点");
			resistance.setBaseValue(0.0D);
			check(failures, near(resistance.getValue(), 0), "失衡不会产生负击退抗性");
			mob.removeAllEffects();
			resistance.setBaseValue(0.9D);
			applyPotion(mob, "strong_steadiness");
			check(failures, near(resistance.getValue(), 1), "定势不超过满击退抗性");
			mob.removeAllEffects();

			applyPotion(mob, "vitality");
			check(failures, near(heal(mob, 10), 12), "润生 I 对真实治疗增加 20%");
			applyPotion(mob, "strong_vitality");
			check(failures, near(heal(mob, 10), 14), "润生 II 对真实治疗增加 40%");
			applyPotion(mob, "strong_withered_vitality");
			check(failures, near(heal(mob, 10), 10), "同等级润生与枯生在同一乘区抵消");
			mob.removeEffect(potionEffect("vitality"));
			check(failures, near(heal(mob, 10), 6), "枯生 II 对真实治疗降低 40%");
			if (ModList.get().isLoaded("summy_reliquary_apocrypha")) {
				// 只布置凋亡内部状态，真实 SRA 治疗监听仍由 Forge 调用。
				var state = new net.minecraft.nbt.CompoundTag();
				state.putLong("apoptosis_injured_until", level.getGameTime() + 100);
				mob.getPersistentData().put("summy_reliquary_apocrypha", state);
				for (int reduction : new int[]{50, 95}) {
					state.putDouble("apoptosis_heal_reduction", reduction);
					check(failures, near(heal(mob, 10), 6 * (1D - reduction / 100D)),
							"枯生 II 与 SRA 凋亡 " + reduction + "% 减疗相乘");
				}
			}
			shieldBreak(level, player, failures);
			unranked(level, player, failures);
		} finally {
			Config.ENVIRONMENT_TIER_MODE.set(oldMode);
			ScalingState.refresh();
			ScalingState.setGlobalTl(oldTl);
		}
	}

	private static void secondBatchBrewing(ServerLevel level, List<String> failures) {
		var steadiness = ThreatPotions.STEADINESS;
		var imbalance = ThreatPotions.IMBALANCE;
		var vitality = ThreatPotions.VITALITY;
		var withered = ThreatPotions.WITHERED_VITALITY;
		var shieldBreak = ThreatPotions.SHIELD_BREAK;
		var quietDomain = ThreatPotions.QUIET_DOMAIN.normal();
		var unranked = ThreatPotions.UNRANKED.normal();
		for (Item type : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
			checkBrew(failures, type, Potions.AWKWARD, Items.BRICK, steadiness.normal(), "粗制＋砖块→定势");
			checkBrew(failures, type, Potions.HEALING, Items.GOLDEN_CARROT, vitality.normal(), "治疗＋金胡萝卜→润生");
			checkBrew(failures, type, Potions.AWKWARD, Items.PRISMARINE_SHARD, shieldBreak.normal(), "粗制＋海晶碎片→破卫");
			for (var family : List.of(steadiness, imbalance, vitality, withered, shieldBreak)) {
				checkBrew(failures, type, family.normal(), Items.REDSTONE, family.extended(), family.id() + " 红石延时");
				checkBrew(failures, type, family.normal(), Items.GLOWSTONE_DUST, family.strong(), family.id() + " 萤石强效");
			}
			for (var pair : List.of(List.of(steadiness, imbalance), List.of(vitality, withered))) {
				var from = pair.get(0);
				var to = pair.get(1);
				checkBrew(failures, type, from.normal(), Items.FERMENTED_SPIDER_EYE, to.normal(), to.id() + " 普通反转");
				checkBrew(failures, type, from.extended(), Items.FERMENTED_SPIDER_EYE, to.extended(), to.id() + " 延时反转");
				checkBrew(failures, type, from.strong(), Items.FERMENTED_SPIDER_EYE, to.strong(), to.id() + " 强效反转");
			}
		}
		for (var family : List.of(steadiness, imbalance, vitality, withered, shieldBreak)) {
			for (Potion variant : List.of(family.normal(), family.extended(), family.strong())) {
				var splash = brew(bottle(Items.POTION, variant), Items.GUNPOWDER);
				var lingering = brew(splash, Items.DRAGON_BREATH);
				check(failures, splash.is(Items.SPLASH_POTION) && PotionUtils.getPotion(splash) == variant
						&& lingering.is(Items.LINGERING_POTION) && PotionUtils.getPotion(lingering) == variant,
						ForgeRegistries.POTIONS.getKey(variant) + " 原版瓶型转换保留药效和档位");
			}
		}
		checkBrew(failures, Items.POTION, quietDomain, Items.CLOCK, unranked, "静域＋时钟→无阶");
		check(failures, brew(bottle(Items.POTION, unranked), Items.REDSTONE).isEmpty()
				&& brew(bottle(Items.POTION, unranked), Items.GLOWSTONE_DUST).isEmpty(), "无阶无延时与强效档");
		for (Item type : List.of(Items.SPLASH_POTION, Items.LINGERING_POTION)) {
			check(failures, brew(bottle(type, quietDomain), Items.CLOCK).isEmpty()
					&& PotionUtils.getMobEffects(bottle(type, unranked)).isEmpty(), "无阶禁止投掷瓶型：" + type);
		}
		check(failures, brew(bottle(Items.SPLASH_POTION, unranked), Items.DRAGON_BREATH).isEmpty(), "无阶不支持龙息转换");
		checkBrew(failures, Items.POTION, Potions.AWKWARD, Items.TURTLE_HELMET, Potions.TURTLE_MASTER, "原版神龟配方");
		checkBrew(failures, Items.POTION, Potions.AWKWARD, Items.GLISTERING_MELON_SLICE, Potions.HEALING, "原版治疗配方");
		checkBrew(failures, Items.POTION, Potions.AWKWARD, Items.GOLDEN_CARROT, Potions.NIGHT_VISION, "原版夜视配方");
		checkBatchBrewStand(level, steadiness.normal(), failures);
	}

	private static void checkBatchBrewStand(ServerLevel level, Potion expected, List<String> failures) {
		BlockPos pos = level.getSharedSpawnPos().above(5);
		var saved = level.getBlockState(pos);
		level.setBlockAndUpdate(pos, Blocks.BREWING_STAND.defaultBlockState());
		try {
			if (!(level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand)) {
				check(failures, false, "测试世界放置真实酿造台");
				return;
			}
			var types = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
			for (int slot = 0; slot < types.size(); slot++) stand.setItem(slot, bottle(types.get(slot), Potions.AWKWARD));
			stand.setItem(3, new ItemStack(Items.BRICK));
			stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
			for (int tick = 0; tick <= 400; tick++) {
				BrewingStandBlockEntity.serverTick(level, pos, level.getBlockState(pos), stand);
			}
			for (int slot = 0; slot < types.size(); slot++) {
				var output = stand.getItem(slot);
				check(failures, output.is(types.get(slot)) && output.getCount() == 1 && PotionUtils.getPotion(output) == expected,
						"真实酿造台产出一瓶定势：" + types.get(slot));
			}
			check(failures, stand.getItem(3).isEmpty(), "三槽定势恰好消耗一块砖");
		} finally {
			level.setBlockAndUpdate(pos, saved);
		}
	}

	private static void checkBrew(List<String> failures, Item type, Potion from, Item ingredient, Potion to, String label) {
		var output = brew(bottle(type, from), ingredient);
		check(failures, output.is(type) && output.getCount() == 1 && PotionUtils.getPotion(output) == to, label + "：" + type);
	}

	private static void shieldBreak(ServerLevel level, ServerPlayer player, List<String> failures) {
		var mob = EntityType.ZOMBIE.create(level);
		mob.setPos(player.position());
		// 僵尸原有 2 点护甲；先归零，避免把减伤前伤害误当成入盾值。
		mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
		mob.getPersistentData().putBoolean(MonsterScaler.TAG_EXIMUS, true);
		EximusShield.refresh(mob, 20, true);
		mob.getPersistentData().putDouble(EximusShield.TAG_SHIELD, 100);
		check(failures, EximusShield.isActive(mob) && !applyPotion(mob, "imbalance")
				&& !applyPotion(mob, "withered_vitality") && applyPotion(mob, "shield_break"),
				"盾存在时只允许破卫，其他负面药水仍被拦截");
		float hp = mob.getHealth();
		var attack = level.damageSources().playerAttack(player);
		var damage = new net.minecraftforge.event.entity.living.LivingDamageEvent(mob, attack, 20);
		EximusShield.onLivingDamage(damage);
		check(failures, near(EximusShield.current(mob), 77) && near(damage.getAmount(), 0)
				&& near(EximusShield.consumeAbsorbed(mob), 23), "破卫 I 只提高扣盾及其计量至 23");
		applyPotion(mob, "strong_shield_break");
		var bypass = level.damageSources().genericKill();
		damage = new net.minecraftforge.event.entity.living.LivingDamageEvent(mob, bypass, 20);
		EximusShield.onLivingDamage(damage);
		check(failures, bypass.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && near(damage.getAmount(), 20)
				&& near(EximusShield.current(mob), 77), "破卫不干预绕盾来源");
		mob.getPersistentData().putDouble(EximusShield.TAG_SHIELD, 24);
		mob.getPersistentData().putBoolean(MonsterScaler.TAG_SCALED, true);
		mob.getPersistentData().putInt(MonsterScaler.TAG_TL, 20);
		double beforeMeter = CombatMeter.stats(player).windowDealt;
		boolean landed = mob.hurt(attack, 20);
		com.summy.threat.SummyThreat.LOGGER.info("[POTION-SHIELD] 破卫 II：命中={} 护甲={} 盾=24→{} 生命={}→{} 计量={}",
				landed, mob.getArmorValue(), EximusShield.current(mob), hp, mob.getHealth(),
				CombatMeter.stats(player).windowDealt - beforeMeter);
		check(failures, near(mob.getHealth(), hp) && near(EximusShield.current(mob), 0)
				&& EximusShield.isGuarded(mob), "破卫 II 的真实攻击击碎 24 盾且不漏血");
		check(failures, near(CombatMeter.stats(player).windowDealt - beforeMeter, 24),
				"破卫只将实际扣掉的 24 点护盾交给 CombatMeter");
		mob.hurt(attack, 1);
		check(failures, near(mob.getHealth(), hp), "破盾同刻后续攻击仍被保护");
		long tick = level.getGameTime();
		var worldData = (net.minecraft.world.level.storage.ServerLevelData) level.getLevelData();
		try {
			worldData.setGameTime(tick + 9);
			mob.hurt(attack, 1);
			check(failures, near(mob.getHealth(), hp) && EximusShield.isGuarded(mob), "破盾第 9 刻仍保护");
			worldData.setGameTime(tick + 10);
			mob.hurt(attack, 1);
			check(failures, mob.getHealth() < hp && hp - mob.getHealth() <= 1,
					"第 10 刻恢复受伤且破卫不放大生命伤害");
		} finally {
			worldData.setGameTime(tick);
			EximusShield.clear(mob);
		}
	}

	private static void unranked(ServerLevel level, ServerPlayer player, List<String> failures) {
		ScalingState.setGlobalTl(-1);
		var oldPos = player.position();
		var pcfBefore = player.getPersistentData().getCompound(PcfManager.ROOT).copy();
		var mob = EntityType.ZOMBIE.create(level);
		var existing = EntityType.ZOMBIE.create(level);
		var other = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("151d9299-212b-44a7-8fa2-fcf2a50677ba"),
				"UnrankedPartner"));
		BlockPos pos = level.getSharedSpawnPos().above();
		player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
		other.setPos(player.position());
		mob.setPos(player.position());
		existing.setPos(player.position());
		MonsterScaler.scaleNow(existing, 12);
		CdfManager.setCurrent(level, pos, 20);
		PcfManager.setValue(player, 18);
		PcfManager.setValue(other, 18);
		level.players().add(player);
		try {
			var potion = ForgeRegistries.POTIONS.getValue(potionId("unranked"));
			var drink = bottle(Items.POTION, potion);
			check(failures, brew(drink, Items.GUNPOWDER).isEmpty()
					&& PotionUtils.getMobEffects(bottle(Items.SPLASH_POTION, potion)).isEmpty(), "无阶只提供饮用瓶");
			var returned = drink.getItem().finishUsingItem(drink, level, player);
			check(failures, returned.is(Items.GLASS_BOTTLE) && player.hasEffect(potionEffect("unranked")),
					"无阶真实饮用返瓶并建立个人状态");
			check(failures, near(PcfManager.value(player), 18) && near(CdfManager.current(level, pos), 20)
					&& existing.getPersistentData().getInt(MonsterScaler.TAG_TL) == 12, "无阶保留 PCF、CDF 和旧实体 TL");
			check(failures, TlSelector.select(level, mob, MonsterScaler.Kind.NORMAL, MobSpawnType.NATURAL) <= 1
					&& TlSelector.selectExisting(level, mob, MonsterScaler.Kind.NORMAL) >= 8
					&& TlSelector.select(level, mob, MonsterScaler.Kind.NORMAL, MobSpawnType.COMMAND) >= 8,
					"无阶只屏蔽新生自动选级，不改加载或手动召唤");
			level.players().add(other);
			try {
				for (var kind : List.of(MonsterScaler.Kind.LEADER, MonsterScaler.Kind.BOSS)) {
					TlSelector.select(level, mob, kind, MobSpawnType.NATURAL);
					check(failures, near(mob.getPersistentData().getDouble(MonsterScaler.TAG_PCF), 18),
							"无阶保留另一名玩家的 " + kind + " 最高 PCF");
				}
				check(failures, TlSelector.select(level, mob, MonsterScaler.Kind.NORMAL, MobSpawnType.NATURAL) <= 4
						&& TlSelector.select(level, mob, MonsterScaler.Kind.EXIMUS, MobSpawnType.NATURAL) <= 6,
						"无阶与队友 PCF 仍按普通/卓越规则加权");
			} finally {
				level.players().remove(other);
			}
			ScalingState.setGlobalTl(12);
			check(failures, TlSelector.select(level, mob, MonsterScaler.Kind.NORMAL) == 12, "手动全局 TL 优先于无阶");
			ScalingState.setGlobalTl(-1);
			player.removeEffect(potionEffect("unranked"));
			check(failures, TlSelector.select(level, mob, MonsterScaler.Kind.NORMAL, MobSpawnType.NATURAL) >= 8,
					"无阶结束后自动恢复使用原 PCF");
		} finally {
			level.players().remove(player);
			player.removeEffect(potionEffect("unranked"));
			player.getPersistentData().put(PcfManager.ROOT, pcfBefore);
			player.setPos(oldPos);
		}
	}

	private static ResourceLocation potionId(String id) { return ResourceLocation.fromNamespaceAndPath("summy_threat", id); }

	private static MobEffect potionEffect(String id) { return ForgeRegistries.MOB_EFFECTS.getValue(potionId(id)); }

	private static boolean applyPotion(LivingEntity entity, String id) {
		var potion = ForgeRegistries.POTIONS.getValue(potionId(id));
		return potion != null && potion.getEffects().size() == 1
				&& entity.addEffect(new MobEffectInstance(potion.getEffects().get(0)));
	}

	private static double heal(LivingEntity entity, float amount) {
		entity.setHealth(1);
		entity.heal(amount);
		return entity.getHealth() - 1;
	}

	private static void brewing(ItemStack awkward, List<String> failures) {
		for (var family : ThreatPotions.FIRST_BATCH) {
			ItemStack normal = bottle(Items.POTION, family.normal());
			check(failures, normal.getMaxStackSize() == 16, family.id() + " 新药仍可堆叠 16");
			ItemStack splash = brew(normal, Items.GUNPOWDER);
			if (family == ThreatPotions.QUIET_DOMAIN) {
				check(failures, splash.isEmpty(), "静域无法制成喷溅瓶");
				check(failures, brew(bottle(Items.SPLASH_POTION, family.normal()), Items.DRAGON_BREATH).isEmpty(),
						"静域即使被指令造为喷溅瓶也无法酿滞留瓶");
				check(failures, PotionUtils.getPotion(brew(awkward, ModItems.EXIMUS_ESSENCE.get())) == family.normal(),
						"粗制＋卓越者精华得到静域");
				for (Item type : List.of(Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) {
					check(failures, PotionUtils.getMobEffects(bottle(type, family.normal())).isEmpty(),
							"异常瓶型不携带静域效果：" + type);
				}
				continue;
			}
			check(failures, splash.is(Items.SPLASH_POTION) && PotionUtils.getPotion(splash) == family.normal(),
					family.id() + " 转换喷溅瓶保留药效");
			ItemStack cloud = brew(splash, Items.DRAGON_BREATH);
			check(failures, cloud.is(Items.LINGERING_POTION) && PotionUtils.getPotion(cloud) == family.normal(),
					family.id() + " 转换滞留瓶保留药效");
			check(failures, PotionUtils.getPotion(brew(cloud, Items.REDSTONE)) == family.extended(),
					family.id() + " 滞留瓶可红石延时");
			if (family.strong() != null) {
				ItemStack strong = brew(splash, Items.GLOWSTONE_DUST);
				check(failures, strong.is(Items.SPLASH_POTION) && PotionUtils.getPotion(strong) == family.strong()
							&& family.strong().getEffects().get(0).getAmplifier() == 1
							&& family.strong().getEffects().get(0).getDuration() < family.normal().getEffects().get(0).getDuration(),
						family.id() + " 萤石提高等级且缩短时间");
			}
		}
		check(failures, recipeIs(brew(bottle(Items.POTION, ThreatPotions.STONESKIN.normal()),
				Items.FERMENTED_SPIDER_EYE), "armor_erosion"), "发酵蛛眼反转岩肤");
		check(failures, recipeIs(brew(bottle(Items.SPLASH_POTION, ThreatPotions.SPELL_BARRIER.strong()),
				Items.FERMENTED_SPIDER_EYE), "strong_spell_break"), "发酵蛛眼反转强效法障且保留瓶型");
	}

	private static void armorAndMagic(ServerLevel level, ServerPlayer player, List<String> failures) {
		var armor = player.getAttribute(Attributes.ARMOR);
		double oldArmor = armor.getBaseValue();
		try {
			armor.setBaseValue(0);
			apply(player, ThreatPotions.STONESKIN, 0);
			check(failures, near(armor.getValue(), 0), "岩肤不凭空生成护甲");
			armor.setBaseValue(20);
			check(failures, near(armor.getValue(), 24), "岩肤 +20% 护甲");
			apply(player, ThreatPotions.STONESKIN, 1);
			check(failures, near(armor.getValue(), 28), "强效岩肤替换普通岩肤，+40% 护甲");
			apply(player, ThreatPotions.ARMOR_EROSION, 1);
			check(failures, near(armor.getValue(), 20), "强效岩肤蚀甲共存时相抵");
			player.removeEffect(ThreatPotions.STONESKIN.effect());
			check(failures, near(armor.getValue(), 12), "强效蚀甲 -40% 护甲");
			player.removeEffect(ThreatPotions.ARMOR_EROSION.effect());
			check(failures, near(armor.getValue(), 20), "移除药效后恢复原护甲");

			apply(player, ThreatPotions.SPELL_BARRIER, 0);
			check(failures, near(MagicResistance.resistancePercent(player), 15), "玩家普通法障抗性 15%");
			apply(player, ThreatPotions.SPELL_BARRIER, 1);
			LivingHurtEvent magic = new LivingHurtEvent(player, player.damageSources().magic(), 100);
			MagicResistance.onLivingHurt(magic);
			check(failures, near(magic.getAmount(), 70), "强效法障将 100 点 ST 法伤减至 70");
			for (var source : List.of(player.damageSources().playerAttack(player), player.damageSources().sonicBoom(player),
					player.damageSources().onFire(), player.damageSources().genericKill())) {
				var hit = new LivingHurtEvent(player, source, 100);
				MagicResistance.onLivingHurt(hit);
				check(failures, near(hit.getAmount(), 100), "法障不改变 " + source.getMsgId());
			}
			apply(player, ThreatPotions.SPELL_BREAK, 1);
			check(failures, near(MagicResistance.resistancePercent(player), 0), "强效法障和破法按百分点相抵");
			player.removeEffect(ThreatPotions.SPELL_BARRIER.effect());
			check(failures, near(MagicResistance.resistancePercent(player), 0), "破法不产生负法抗");
			var mob = EntityType.ZOMBIE.create(level);
			var oldMode = Config.ENVIRONMENT_TIER_MODE.get();
			int oldTl = ScalingState.globalTl();
			try {
				Config.ENVIRONMENT_TIER_MODE.set(Config.TierMode.FREE);
				ScalingState.refresh();
				ScalingState.setGlobalTl(20);
				MonsterScaler.scaleNow(mob, 20);
				double base = MagicResistance.resistancePercent(mob);
				apply(mob, ThreatPotions.SPELL_BREAK, 0);
				check(failures, base > 15 && near(MagicResistance.resistancePercent(mob), base - 15),
						"已缩放敌人的破法从当前法抗减 15 个百分点");
				mob.removeEffect(ThreatPotions.SPELL_BREAK.effect());
				apply(mob, ThreatPotions.SPELL_BARRIER, 1);
				check(failures, near(MagicResistance.resistancePercent(mob),
						Math.min(base + 30, Config.MAGIC_RESISTANCE_HARD_CAP_PERCENT.get())), "法障服从法抗硬上限");
			} finally {
				Config.ENVIRONMENT_TIER_MODE.set(oldMode);
				ScalingState.refresh();
				ScalingState.setGlobalTl(oldTl);
			}
		} finally {
			player.removeAllEffects();
			armor.setBaseValue(oldArmor);
		}
	}

	private static void quietDomain(ServerLevel level, ServerPlayer player, List<String> failures) {
		var joinPos = new BlockPos(-1, 80, -1);
		int oldTl = ScalingState.globalTl();
		var oldMode = Config.ENVIRONMENT_TIER_MODE.get();
		var oldPos = player.position();
		try {
			Config.ENVIRONMENT_TIER_MODE.set(Config.TierMode.FREE);
			ScalingState.refresh();
			ScalingState.setGlobalTl(-1);
			player.setPos(joinPos.getX() + 0.5, joinPos.getY(), joinPos.getZ() + 0.5);
			var existing = EntityType.ZOMBIE.create(level);
			existing.setPos(player.position());
			MonsterScaler.scaleNow(existing, 12);
			level.addFreshEntity(existing);
			ItemStack drink = bottle(Items.POTION, ThreatPotions.QUIET_DOMAIN.normal());
			ItemStack empty = drink.getItem().finishUsingItem(drink, level, player);
			check(failures, empty.is(Items.GLASS_BOTTLE) && !player.hasEffect(ThreatPotions.QUIET_DOMAIN.effect())
					&& QuietDomain.activeAt(level, joinPos), "饮用静域返瓶并即时布场，玩家没有静域状态");
			check(failures, QuietDomain.activeAt(level, new BlockPos(-48, 48, -48))
					&& QuietDomain.activeAt(level, new BlockPos(31, 127, 31))
					&& !QuietDomain.activeAt(level, new BlockPos(32, 80, 0))
					&& !QuietDomain.activeAt(level, new BlockPos(0, 128, 0))
					&& !QuietDomain.activeAt(level, new BlockPos(0, 80, -49)), "静域覆盖精确的五层子区块及负坐标");
			var spawned = EntityType.ZOMBIE.create(level);
			spawned.setPos(player.position());
			spawned.getPersistentData().putString(SpawnRegion.TAG_SPAWN_TYPE, MobSpawnType.NATURAL.name());
			// 验收选级路径使用真实 PCF/CDF，固定给 CDF 一组可复算的高值。
			CdfManager.setCurrent(level, joinPos, 20D);
			var outsidePos = new BlockPos(32, 80, -1);
			CdfManager.setCurrent(level, outsidePos, 20D);
			com.summy.threat.pcf.PcfManager.setValue(player, 20D);
			var outside = EntityType.ZOMBIE.create(level);
			outside.setPos(outsidePos.getX() + 0.5D, 80, outsidePos.getZ() + 0.5D);
			level.players().add(player);
			try {
				// 出生保护区倍率为 0.5，原版选级的随机浮动可把 10 降到 9。
				check(failures, TlSelector.selectExisting(level, spawned, MonsterScaler.Kind.NORMAL) >= 9
						&& TlSelector.select(level, outside, MonsterScaler.Kind.NORMAL) >= 9
						&& TlSelector.select(level, spawned, MonsterScaler.Kind.NORMAL, MobSpawnType.COMMAND) >= 9,
						"区域外与手动召唤按原规则选级，区域内有正 TL 对照");
			} finally {
				level.players().remove(player);
			}
			level.addFreshEntity(spawned);
			check(failures, spawned.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
					&& spawned.getPersistentData().getInt(MonsterScaler.TAG_TL) == 0
					&& existing.getPersistentData().getInt(MonsterScaler.TAG_TL) == 12, "静域只抑制新生敌人的自动 TL");
			spawned.discard();
			existing.discard();
			player.setPos(96, 80, 0);
			check(failures, QuietDomain.activeAt(level, joinPos) && !QuietDomain.activeAt(level, player.blockPosition()),
					"静域留在饮用地，不随玩家移动");
			ScalingState.setGlobalTl(12);
			check(failures, TlSelector.select(level, existing, MonsterScaler.Kind.NORMAL) == 12, "显式全局 TL 优先");
			ScalingState.setGlobalTl(-1);
			QuietDomain.activate(player, 0);
			check(failures, !QuietDomain.activeAt(level, joinPos) && !QuietDomain.activeAt(level, player.blockPosition()),
					"同一玩家重饮替换旧场，到期后解除");
		} finally {
			player.removeEffect(ThreatPotions.QUIET_DOMAIN.effect());
			player.setPos(oldPos);
			Config.ENVIRONMENT_TIER_MODE.set(oldMode);
			ScalingState.refresh();
			ScalingState.setGlobalTl(oldTl);
		}
	}

	private static void anchoring(ServerLevel level, ServerPlayer player, List<String> failures) {
		EnderMan ender = EntityType.ENDERMAN.create(level);
		apply(ender, ThreatPotions.ANCHORING, 0);
		check(failures, ForgeEventFactory.onEnderTeleport(ender, 1, 80, 1).isCanceled(), "定界阻止末影人瞬移");
		ender.removeEffect(ThreatPotions.ANCHORING.effect());
		check(failures, !ForgeEventFactory.onEnderTeleport(ender, 1, 80, 1).isCanceled(), "定界结束恢复末影人瞬移");
		apply(player, ThreatPotions.ANCHORING, 0);
		check(failures, !ForgeEventFactory.onChorusFruitTeleport(player, 1, 80, 1).isCanceled(), "定界保留玩家主动紫颂果");
		if (ModList.get().isLoaded("cataclysm")) {
			var burn = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("cataclysm", "abyssal_burn"));
			check(failures, burn != null, "灾变深渊烧灼已注册");
			if (burn != null) {
				// 测试玩家不经过正常登录；清除专服入场保护以便测到真正的扣血。
				ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "f_8921_");
				checkBurn(level, player, burn, failures);
				checkBurn(level, EntityType.ZOMBIE.create(level), burn, failures);
			}
		}
		player.removeEffect(ThreatPotions.ANCHORING.effect());
	}

	private static void checkBurn(ServerLevel level, LivingEntity target, MobEffect burn, List<String> failures) {
		var pos = level.getSharedSpawnPos();
		var current = target.position();
		var origin = new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, level.getHeight(
				Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) + 1, pos.getZ() + 0.5);
		float savedHealth = target.getHealth();
		int savedInvulnerability = target.invulnerableTime;
		for (boolean protectedByPotion : new boolean[]{false, true}) {
			target.removeEffect(ThreatPotions.ANCHORING.effect());
			if (protectedByPotion) apply(target, ThreatPotions.ANCHORING, 0);
			int damaged = 0;
			int moved = 0;
			for (int i = 0; i < 48; i++) {
				target.setPos(origin);
				target.setHealth(6);
				target.invulnerableTime = 0;
				burn.applyEffectTick(target, 0);
				if (target.getHealth() < 6) damaged++;
				if (target.position().distanceToSqr(origin) > 1.0E-6) moved++;
			}
			var label = target.getType() + " 定界=" + protectedByPotion + " 扣血=" + damaged + "/48 位移=" + moved + "/48";
			com.summy.threat.SummyThreat.LOGGER.info("[POTION-BURN] {}", label);
			check(failures, damaged == 48 && (protectedByPotion ? moved == 0 : moved > 0), label);
		}
		target.removeEffect(ThreatPotions.ANCHORING.effect());
		target.setPos(current);
		target.setHealth(savedHealth);
		target.invulnerableTime = savedInvulnerability;
	}

	private static void apply(net.minecraft.world.entity.LivingEntity entity, ThreatPotions.Family family, int level) {
		entity.addEffect(new MobEffectInstance(family.effect(), 1200, level));
	}

	private static boolean near(double actual, double expected) { return Math.abs(actual - expected) < 1.0E-5; }

	private static ItemStack brew(ItemStack input, Item ingredient) {
		return BrewingRecipeRegistry.getOutput(input, new ItemStack(ingredient));
	}

	private static ItemStack bottle(Item item, Potion potion) {
		return PotionUtils.setPotion(new ItemStack(item), potion);
	}

	private static boolean recipeIs(ItemStack stack, String id) {
		return !stack.isEmpty() && new ResourceLocation("summy_threat", id)
				.equals(ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(stack)));
	}

	private static void check(List<String> failures, boolean pass, String name) {
		if (!pass) failures.add(name);
	}
}
