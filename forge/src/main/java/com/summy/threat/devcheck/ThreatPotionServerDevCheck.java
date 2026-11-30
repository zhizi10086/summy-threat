package com.summy.threat.devcheck;

import com.summy.threat.Config;
import com.summy.threat.combat.MagicResistance;
import com.summy.threat.item.ModItems;
import com.summy.threat.pcf.CdfManager;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.pcf.TlSelector;
import com.summy.threat.potion.QuietDomain;
import com.summy.threat.potion.ThreatPotions;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.List;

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
		quietDomain(level, player, failures);
		anchoring(level, player, failures);
	}

	private static void brewing(ItemStack awkward, List<String> failures) {
		for (var family : ThreatPotions.FAMILIES) {
			ItemStack normal = bottle(Items.POTION, family.normal());
			check(failures, normal.getMaxStackSize() == 16, family.id() + " 新药仍可堆叠 16");
			ItemStack splash = brew(normal, Items.GUNPOWDER);
			if (family == ThreatPotions.QUIET_DOMAIN) {
				check(failures, splash.isEmpty(), "静域无法制成喷溅瓶");
				check(failures, brew(bottle(Items.SPLASH_POTION, family.normal()), Items.DRAGON_BREATH).isEmpty(),
						"静域即使被指令造为喷溅瓶也无法酿滞留瓶");
				check(failures, PotionUtils.getPotion(brew(awkward, ModItems.EXIMUS_ESSENCE.get())) == family.normal(),
						"粗制＋卓越者精华得到静域");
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
			check(failures, empty.is(Items.GLASS_BOTTLE) && player.hasEffect(ThreatPotions.QUIET_DOMAIN.effect())
					&& QuietDomain.activeAt(level, joinPos), "饮用静域返瓶、图标和区域即时生效");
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

	private static ItemStack bottle(Item item, net.minecraft.world.item.alchemy.Potion potion) {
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
