package com.summy.threat.devcheck;

import com.summy.threat.Config;
import com.summy.threat.SummyThreat;
import com.summy.threat.mixin.ExperienceOrbAccessor;
import com.summy.threat.reward.BattleExperienceOrbs;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundAddExperienceOrbPacket;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 专服探针使用真实战利品表、Forge 事件和原版经验拾取。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.DEDICATED_SERVER)
public final class ThreatRewardServerDevCheck {
	private static RegistryObject<Item> repairRatioProbe;

	private ThreatRewardServerDevCheck() {}

	@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.DEDICATED_SERVER,
			bus = Mod.EventBusSubscriber.Bus.MOD)
	public static final class Fixtures {
		private Fixtures() {}

		@SubscribeEvent
		public static void register(net.minecraftforge.registries.RegisterEvent event) {
			if (!Boolean.getBoolean("summy_threat.rewardcheck") || !event.getRegistryKey().equals(net.minecraft.core.registries.Registries.ITEM)) return;
			var key = new ResourceLocation(SummyThreat.MOD_ID, "repair_ratio_probe");
			event.register(net.minecraft.core.registries.Registries.ITEM, key,
					() -> new Item(new Item.Properties().durability(100)) {
						@Override
						public float getXpRepairRatio(ItemStack stack) { return 4F; }
					});
			repairRatioProbe = RegistryObject.create(key, ForgeRegistries.ITEMS);
		}
	}

	@SubscribeEvent
	public static void start(ServerStartedEvent event) {
		if (!Boolean.getBoolean("summy_threat.rewardcheck")) return;
		try {
			ServerLevel level = event.getServer().overworld();
			ServerPlayer player = FakePlayerFactory.getMinecraft(level);
			Vec3 pos = Vec3.atCenterOf(level.getSharedSpawnPos()).add(0, 20, 0);
			player.setPos(pos);
			level.getChunkAt(level.getSharedSpawnPos());
			int previous = ScalingState.globalTl();
			Config.TierMode oldTier = Config.ENVIRONMENT_TIER_MODE.get();
			Config.ENVIRONMENT_TIER_MODE.set(Config.TierMode.FREE);
			ScalingState.refresh();
			ScalingState.setGlobalTl(20);
			try {
				loot(level, player);
				echo(level, player, pos);
				experience(level, player, pos.add(10, 0, 0));
			} finally {
				Config.ENVIRONMENT_TIER_MODE.set(oldTier);
				ScalingState.refresh();
				ScalingState.setGlobalTl(previous);
			}
			SummyThreat.LOGGER.info("[REWARD_CHECK] PASS");
		} catch (Throwable failure) {
			SummyThreat.LOGGER.error("[REWARD_CHECK] FAIL", failure);
		} finally {
			event.getServer().halt(false);
		}
	}

	private static void loot(ServerLevel level, ServerPlayer player) {
		LivingEntity skeleton = EntityType.SKELETON.create(level);
		for (int tl : new int[]{0, 1, 5, 10, 15, 20}) {
			setTl(skeleton, tl);
			int total = 0;
			for (int i = 0; i < 8000; i++) total += count(roll(skeleton, player, false, i + 100), Items.BONE);
			double mean = total / 8000.0D;
			double expected = switch (tl) { case 0 -> 1; case 1 -> 1.182; case 5 -> 1.551;
				case 10 -> 1.980; case 15 -> 2.465; default -> 3; };
			SummyThreat.LOGGER.info("[REWARD_CHECK] bones tl={} mean={}", tl, mean);
			require(Math.abs(mean - expected) < 0.09D, "骨头倍率 TL" + tl + " 实测=" + mean);
		}
		for (var entityType : List.of(EntityType.ZOMBIE, EntityType.DROWNED, EntityType.WITHER_SKELETON)) {
			LivingEntity victim = entityType.create(level);
			boolean drowned = entityType == EntityType.DROWNED;
			Item key = drowned ? Items.COPPER_INGOT : Items.WITHER_SKELETON_SKULL;
			for (boolean looting : new boolean[]{false, true}) {
				ItemStack weapon = new ItemStack(Items.DIAMOND_SWORD);
				if (looting) weapon.enchant(Enchantments.MOB_LOOTING, 3);
				player.setItemSlot(EquipmentSlot.MAINHAND, weapon);
				for (int tl : new int[]{0, 20}) {
					setTl(victim, tl);
					int successes = 0;
					for (int i = 0; i < 10000; i++) {
						var drops = roll(victim, player, true, 1_000_000L + i * 319L);
						int rare = entityType == EntityType.ZOMBIE ? count(drops, Items.IRON_INGOT)
								+ count(drops, Items.CARROT) + count(drops, Items.POTATO) : count(drops, key);
						require(rare <= 1, "同一个稀有池抽出了多份");
						successes += rare;
					}
					double expected = (drowned ? looting ? .17 : .11 : looting ? .055 : .025) * (tl == 20 ? 2.5 : 1);
					double actual = successes / 10000.0D;
					SummyThreat.LOGGER.info("[REWARD_CHECK] rare {} tl={} looting={} actual={}", entityType, tl, looting, actual);
					require(Math.abs(actual - expected) < .02D, "稀有池概率偏差 " + entityType + " " + actual);
				}
				for (int i = 0; i < 100; i++) {
					var drops = roll(victim, player, false, i + 20L);
					require(count(drops, key) + count(drops, Items.IRON_INGOT) + count(drops, Items.CARROT)
							+ count(drops, Items.POTATO) == 0, "无玩家击杀标记触发稀有池");
				}
			}
		}
		player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
	}

	private static void echo(ServerLevel level, ServerPlayer player, Vec3 pos) {
		AABB box = AABB.ofSize(pos, 8, 8, 8);
		LivingEntity warden = EntityType.WARDEN.create(level);
		warden.setPos(pos);
		int previous = ScalingState.globalTl();
		ScalingState.setGlobalTl(-2);
		try {
			level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false, level.getServer());
			postDrops(warden, player);
			require(shards(level, box) == 0, "doMobLoot 关闭仍发碎片");
			level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(true, level.getServer());
			postDrops(warden, player);
			postDrops(warden, player);
			require(shards(level, box) == 1, "监守者关闭强化的保底或去重失败");
		} finally {
			ScalingState.setGlobalTl(previous);
			level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(true, level.getServer());
		}
		for (int i = 0; i < 13; i++) {
			LivingEntity victim = EntityType.SKELETON.create(level);
			setTl(victim, 20);
			victim.setPos(pos);
			postDrops(victim, player);
			postDrops(victim, player);
			require(shards(level, box) == (i == 12 ? 2 : 1), "普通 TL20 累计或去重失败，第 " + i + " 只");
		}
		for (int i = 0; i < 13; i++) {
			LivingEntity spawner = EntityType.SKELETON.create(level);
			setTl(spawner, 20);
			spawner.getPersistentData().putString(SpawnRegion.TAG_SPAWN_TYPE, MobSpawnType.SPAWNER.name());
			spawner.setPos(pos);
			postDrops(spawner, player);
		}
		require(shards(level, box) == 2, "刷怪笼不应增加碎片进度");
		for (int tl : new int[]{14, 15}) {
			LivingEntity leader = EntityType.SKELETON.create(level);
			LivingEntity boss = EntityType.WARDEN.create(level);
			leader.getPersistentData().putBoolean(MonsterScaler.TAG_LEADER, true);
			setTl(leader, tl);
			setTl(boss, tl);
			int before = shards(level, box);
			leader.setPos(pos);
			boss.setPos(pos);
			postDrops(leader, player);
			require(shards(level, box) - before == (tl == 14 ? 1 : 2), "区域首领碎片档位错误");
			before = shards(level, box);
			postDrops(boss, player);
			require(shards(level, box) - before == (tl == 14 ? 2 : 3), "监守者碎片档位应取高而不是相加");
		}
		SummyThreat.LOGGER.info("[REWARD_CHECK] Echo guard, 13-kill pity, spawner exclusion and tiered boss rewards passed");
	}

	private static void experience(ServerLevel level, ServerPlayer player, Vec3 pos) throws Exception {
		LivingEntity victim = EntityType.SKELETON.create(level);
		setTl(victim, 20);
		for (int n = 0; n < 50; n++) {
			int amount = ForgeEventFactory.getExperienceDrop(victim, player, 5);
			require(amount == 12 || amount == 13, "经验应为 12／13，实际 " + amount);
		}
		if (ModList.get().isLoaded("summy_reliquary")) bundle(level, player);
		boolean clumps = ModList.get().isLoaded("clumps");
		ServerPlayer second = FakePlayerFactory.get(level, new GameProfile(
				UUID.fromString("2ccfb085-f17c-4e4e-bcc9-a41d603b3bdd"), "STRewardProbe"));
		second.setPos(pos);
		// 固定 5 × 3 = 15 XP，使死亡、修补及双人拾取可以按确定的总数对账。
		double oldMultiplier = Config.TL_XP_REWARD[20].get();
		Config.TL_XP_REWARD[20].set(3.0D);
		try {
			int startXp = player.totalExperience + second.totalExperience;
			int firstXp = player.totalExperience;
			int secondXp = second.totalExperience;
			for (int i = 0; i < 8; i++) killSkeleton(level, player, pos);
			List<ExperienceOrb> orbs = orbsAt(level, pos);
			require(!orbs.isEmpty() && orbs.stream().allMatch(orb ->
					orb.getPersistentData().getBoolean(BattleExperienceOrbs.TAG_BATTLE) != clumps), "Clumps 退让／战斗标记异常");
			if (!clumps) require(orbs.size() == 8 && orbs.stream().allMatch(orb -> orb.getValue() == 15)
					&& orbSum(orbs) == 120, "每只怪物应各发一颗 15 XP 球，实际 " + orbs.size() + " 颗");
			int[] cursor = {0};
			collect(orbs, cursor, player, second);
			int firstReceived = player.totalExperience - firstXp;
			int secondReceived = second.totalExperience - secondXp;
			require(player.totalExperience + second.totalExperience - startXp == 120,
					"双人拾取不守恒 " + firstReceived + "+" + secondReceived);
			if (!clumps) require(firstReceived > 0 && secondReceived > 0, "两人应均拾到经验");
			SummyThreat.LOGGER.info("[REWARD_CHECK] xp clumps={} orbs={} picked={}+{}", clumps, orbs.size(), firstReceived, secondReceived);
			if (!clumps) verifyIsolation(level, player, pos);

			ItemStack mending = new ItemStack(Items.DIAMOND_SWORD);
			mending.enchant(Enchantments.MENDING, 1);
			mending.setDamageValue(12);
			player.setItemSlot(EquipmentSlot.MAINHAND, mending);
			killSkeleton(level, player, pos);
			startXp = player.totalExperience;
			collect(orbsAt(level, pos), new int[]{0}, player);
			require(mending.getDamageValue() == 0 && player.totalExperience - startXp == 9,
					"修补应消耗 6 XP 修 12 耐久，剩余经验=" + (player.totalExperience - startXp));
			player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			SummyThreat.LOGGER.info("[REWARD_CHECK] mending repaired=12 remainingXp=9");
			if (!clumps) {
				verifyMendingBudget(level, player, pos);
				verifyOrbLimit(level, pos);
				verifyDragonWaves(level, pos, false);
				verifyDragonWaves(level, pos, true);
				level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false, level.getServer());
				try {
					verifyDragonWaves(level, pos, false);
				} finally {
					level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(true, level.getServer());
				}
			}

			if (ModList.get().isLoaded("summy_enchantment")) {
				var enchantment = ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("summy_enchantment", "scholar"));
				require(enchantment != null, "找不到经验学者附魔");
				ItemStack helmet = new ItemStack(Items.DIAMOND_HELMET);
				helmet.enchant(enchantment, 3);
				player.setItemSlot(EquipmentSlot.HEAD, helmet);
				// 专服启动钩子在第一个 tick 之前；SE 会忽略尚未 tick 的实体装备。
				player.tickCount = Math.max(1, player.tickCount);
				killSkeleton(level, player, pos);
				startXp = player.totalExperience;
				collect(orbsAt(level, pos), new int[]{0}, player);
				int scholar = player.totalExperience - startXp;
				SummyThreat.LOGGER.info("[REWARD_CHECK] SE scholar clumps={} picked={}", clumps, scholar);
				require(scholar == 19, "经验学者 III 应把 15 XP 提到 19，实收 " + scholar);
				mending.setDamageValue(12);
				player.setItemSlot(EquipmentSlot.MAINHAND, mending);
				killSkeleton(level, player, pos);
				startXp = player.totalExperience;
				collect(orbsAt(level, pos), new int[]{0}, player);
				require(mending.getDamageValue() == 0 && player.totalExperience - startXp == 11,
						"经验学者只能给修补剩余的 9 XP 加成一次，实收 " + (player.totalExperience - startXp));
				SummyThreat.LOGGER.info("[REWARD_CHECK] scholar after mending clumps={} remainingXp=9 picked=11", clumps);
				player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				startXp = player.totalExperience;
				player.giveExperiencePoints(15);
				require(player.totalExperience - startXp == 15, "直接发经验不应触发经验学者");
				player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
			}
		} finally {
			Config.TL_XP_REWARD[20].set(oldMultiplier);
		}
	}

	private static void verifyMendingBudget(ServerLevel level, ServerPlayer player, Vec3 pos) {
		ItemStack one = new ItemStack(Items.DIAMOND_SWORD);
		ItemStack two = new ItemStack(Items.DIAMOND_BOOTS);
		one.enchant(Enchantments.MENDING, 1);
		two.enchant(Enchantments.MENDING, 1);
		one.setDamageValue(20);
		two.setDamageValue(20);
		player.setItemSlot(EquipmentSlot.MAINHAND, one);
		player.setItemSlot(EquipmentSlot.FEET, two);
		killSkeleton(level, player, pos);
		int startXp = player.totalExperience;
		collect(orbsAt(level, pos), new int[]{0}, player);
		int repaired = 40 - one.getDamageValue() - two.getDamageValue();
		require(repaired == 30 && player.totalExperience == startXp, "15 XP 的修补预算为 30，实际 " + repaired);
		one.setDamageValue(1);
		two.setDamageValue(1);
		killSkeleton(level, player, pos);
		startXp = player.totalExperience;
		collect(orbsAt(level, pos), new int[]{0}, player);
		require(one.getDamageValue() == 0 && two.getDamageValue() == 0 && player.totalExperience - startXp == 13,
				"两件装备各修 1 耐久应各消耗 1 XP");
		ItemStack custom = new ItemStack(repairRatioProbe.get());
		custom.enchant(Enchantments.MENDING, 1);
		custom.setDamageValue(20);
		player.setItemSlot(EquipmentSlot.MAINHAND, custom);
		killSkeleton(level, player, pos);
		startXp = player.totalExperience;
		collect(orbsAt(level, pos), new int[]{0}, player);
		require(custom.getDamageValue() == 0 && player.totalExperience - startXp == 10,
				"4 耐久/点的装备修 20 耐久应只消耗 5 XP");
		player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
		SummyThreat.LOGGER.info("[REWARD_CHECK] whole orb mending repaired={} remainingXp=0, odd=13, ratio4=10", repaired);
	}

	private static void verifyOrbLimit(ServerLevel level, Vec3 pos) {
		BattleExperienceOrbs.award(level, pos, 65_535, args -> { throw new AssertionError("超限战斗球走了原版拆分"); });
		var orbs = orbsAt(level, pos);
		require(orbs.size() == 2 && orbSum(orbs) == 65_535, "超上限拆分不守恒");
		var full = orbs.stream().filter(orb -> orb.getValue() == 32_767).findFirst().orElseThrow();
		require(full.getIcon() == 10 && ((ExperienceOrbAccessor) full).summyThreat$getCount() == 2,
				"上限面值应保留两个拾取单位和最大外观档");
		var saved = new CompoundTag();
		full.saveWithoutId(saved);
		var reloaded = new ExperienceOrb(level, pos.x, pos.y, pos.z, 1);
		reloaded.load(saved);
		require(reloaded.getValue() == 32_767 && ((ExperienceOrbAccessor) reloaded).summyThreat$getCount() == 2
				&& BattleExperienceOrbs.owns(reloaded), "整额球重载丢失面值、数量或标记");
		var buffer = new FriendlyByteBuf(Unpooled.buffer());
		try {
			new ClientboundAddExperienceOrbPacket(full).write(buffer);
			require(new ClientboundAddExperienceOrbPacket(buffer).getValue() == 32_767, "经验球发包上限溢出");
		} finally {
			buffer.release();
		}
		orbs.forEach(ExperienceOrb::discard);
		SummyThreat.LOGGER.info("[REWARD_CHECK] 65535 splits as 32767 x 2 + 1; NBT and packet preserved");
	}

	private static void verifyDragonWaves(ServerLevel level, Vec3 pos, boolean previouslyKilled) {
		class DragonProbe extends EnderDragon {
			DragonProbe() { super(EntityType.ENDER_DRAGON, level); }
			void stepDeath() { super.tickDeath(); }
		}
		var dragon = new DragonProbe();
		var data = new EndDragonFight.Data(false, false, previouslyKilled, false,
				Optional.empty(), Optional.empty(), Optional.empty());
		dragon.setDragonFight(new EndDragonFight(level, 0, data));
		Vec3 origin = pos.add(0, 30, 0);
		dragon.setPos(origin);
		dragon.dragonDeathTime = 150;
		AABB area = AABB.ofSize(origin, 8, 16, 8);
		List<Integer> pulses = new ArrayList<>();
		boolean loot = level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT);
		for (int tick = 151; tick <= 200; tick++) {
			dragon.stepDeath();
			var balls = level.getEntitiesOfClass(ExperienceOrb.class, area);
			if (loot && tick % 5 == 0) pulses.add(previouslyKilled ? 40 : 960);
			if (loot && tick == 200) pulses.add(previouslyKilled ? 100 : 2400);
			var actual = balls.stream().map(ExperienceOrb::getValue).sorted().toList();
			require(actual.equals(pulses) && orbSum(balls) == pulses.stream().mapToInt(Integer::intValue).sum(),
					"末影龙在死亡刻 " + tick + " 的分波错误: " + actual + "，应为 " + pulses);
		}
		level.getEntitiesOfClass(ExperienceOrb.class, area).forEach(ExperienceOrb::discard);
		SummyThreat.LOGGER.info("[REWARD_CHECK] dragon previouslyKilled={} doMobLoot={} waves={}", previouslyKilled, loot, pulses);
	}

	private static void bundle(ServerLevel level, ServerPlayer player) throws Exception {
		Class<?> bundle = Class.forName("com.summy.reliquary.loot.HumbleingBundleLoot");
		var mark = bundle.getMethod("markKillSuccessForTest", ServerPlayer.class, LivingEntity.class, LootContext.class, ResourceLocation.class);
		var state = bundle.getMethod("killTransactionStateForTest", LivingEntity.class);
		LivingEntity baseline = EntityType.SKELETON.create(level);
		var tableId = baseline.getLootTable();
		long seed = 541L;
		int expected;
		for (;;) {
			var source = new LootContext.Builder(buildParams(baseline, player, true)).withOptionalRandomSeed(seed).create(tableId);
			int predicted = count(roll(baseline, player, true, source.getRandom().nextLong()), Items.BONE);
			if (seed == 541L) SummyThreat.LOGGER.info("[REWARD_CHECK] SR original replay seed={} vanilla bones={}", seed, predicted);
			if (predicted > 0) { expected = predicted; break; }
			require(++seed < 641L, "找不到会产出骨头的固定重掷种子");
		}
		for (int tl : new int[]{0, 20}) {
			LivingEntity mob = EntityType.SKELETON.create(level);
			setTl(mob, tl);
			var context = new LootContext.Builder(buildParams(mob, player, true)).withOptionalRandomSeed(seed).create(tableId);
			mark.invoke(null, player, mob, context, tableId);
			int amount = ForgeEventFactory.getExperienceDrop(mob, player, 5);
			require(tl == 0 ? amount == 10 : amount == 24 || amount == 26, "SR 应在 TL 奖励后翻倍，实际 " + amount);
			int bones = postDrops(mob, player).getDrops().stream().map(ItemEntity::getItem)
					.filter(s -> s.is(Items.BONE)).mapToInt(ItemStack::getCount).sum();
			require(bones == expected * (tl == 0 ? 1 : 3), "SR 骨头重掷的增量异常，实际 " + bones);
			int stateBits = (int) state.invoke(null, mob);
			require(stateBits == 15 && postDrops(mob, player).getDrops().isEmpty(), "SR 击杀事务应只消费一次");
			SummyThreat.LOGGER.info("[REWARD_CHECK] SR seed={} tl={} xp={} rerolledBones={} flags={}", seed, tl, amount, bones, stateBits);
		}
	}

	private static void killSkeleton(ServerLevel level, ServerPlayer player, Vec3 pos) {
		LivingEntity victim = EntityType.SKELETON.create(level);
		setTl(victim, 20);
		victim.setPos(pos);
		victim.setLastHurtByPlayer(player);
		victim.hurt(victim.damageSources().playerAttack(player), Float.MAX_VALUE);
		require(victim.isDeadOrDying(), "骷髅未被实际击杀");
	}

	private static List<ExperienceOrb> orbsAt(ServerLevel level, Vec3 pos) {
		return level.getEntitiesOfClass(ExperienceOrb.class, AABB.ofSize(pos, 4, 4, 4));
	}

	private static int orbSum(List<ExperienceOrb> orbs) {
		return orbs.stream().mapToInt(o -> o.getValue() * ((ExperienceOrbAccessor) o).summyThreat$getCount()).sum();
	}

	private static void collect(List<ExperienceOrb> orbs, int[] cursor, ServerPlayer... players) {
		for (ExperienceOrb orb : orbs) {
			for (int attempt = 0; !orb.isRemoved() && attempt < 256; attempt++) {
				ServerPlayer player = players[cursor[0]++ % players.length];
				player.takeXpDelay = 0;
				orb.playerTouch(player);
			}
			require(orb.isRemoved(), "经验球未在限定次数内拾完");
		}
	}

	private static void verifyIsolation(ServerLevel level, ServerPlayer player, Vec3 pos) {
		ExperienceOrb.award(level, pos, 7);
		killSkeleton(level, player, pos);
		for (int i = 0; i < 64; i++) ExperienceOrb.award(level, pos, 7);
		var orbs = orbsAt(level, pos);
		var battle = orbs.stream().filter(o -> o.getPersistentData().getBoolean(BattleExperienceOrbs.TAG_BATTLE)).toList();
		require(orbSum(battle) == 15 && orbSum(orbs) == 470, "非战斗球不得合入 ST 战斗组");
		orbs.forEach(ExperienceOrb::discard);
		SummyThreat.LOGGER.info("[REWARD_CHECK] independent orb sources battle=15 vanilla=455");
	}

	private static LivingDropsEvent postDrops(LivingEntity victim, ServerPlayer player) {
		var event = new LivingDropsEvent(victim, victim.damageSources().playerAttack(player), new ArrayList<>(), 0, true);
		MinecraftForge.EVENT_BUS.post(event);
		return event;
	}

	private static LootParams buildParams(LivingEntity victim, ServerPlayer player, boolean credited) {
		return new LootParams.Builder(player.serverLevel()).withParameter(LootContextParams.THIS_ENTITY, victim)
				.withParameter(LootContextParams.ORIGIN, victim.position())
				.withParameter(LootContextParams.DAMAGE_SOURCE, credited ? victim.damageSources().playerAttack(player) : victim.damageSources().fall())
				.withOptionalParameter(LootContextParams.KILLER_ENTITY, credited ? player : null)
				.withOptionalParameter(LootContextParams.DIRECT_KILLER_ENTITY, credited ? player : null)
				.withOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER, credited ? player : null)
				.create(LootContextParamSets.ENTITY);
	}

	private static List<ItemStack> roll(LivingEntity victim, ServerPlayer player, boolean credit, long seed) {
		return player.getServer().getLootData().getLootTable(victim.getLootTable()).getRandomItems(buildParams(victim, player, credit), seed);
	}

	private static void setTl(LivingEntity mob, int tl) {
		mob.getPersistentData().putBoolean(MonsterScaler.TAG_SCALED, true);
		mob.getPersistentData().putInt(MonsterScaler.TAG_TL, tl);
	}

	private static int shards(ServerLevel level, AABB box) {
		return level.getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(Items.ECHO_SHARD))
				.stream().mapToInt(e -> e.getItem().getCount()).sum();
	}

	private static int count(List<ItemStack> loot, Item item) {
		return loot.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static void require(boolean test, String message) {
		if (!test) throw new AssertionError(message);
	}
}
