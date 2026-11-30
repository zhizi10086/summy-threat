package com.summy.threat.devcheck;

import com.summy.threat.SummyThreat;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 专用专服回归：核对药水堆叠、酿造槽限制与容器返还。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID,
		bus = Mod.EventBusSubscriber.Bus.FORGE,
		value = net.minecraftforge.api.distmarker.Dist.DEDICATED_SERVER)
public final class PotionStackServerDevCheck {
	private static boolean ran;

	private PotionStackServerDevCheck() {
	}

	@SubscribeEvent
	public static void onServerStarted(ServerStartedEvent event) {
		if (ran || !Boolean.getBoolean("summy_threat.potionstackcheck")) {
			return;
		}
		ran = true;
		ServerLevel level = event.getServer().overworld();
		PotionStackTestPlayer player = new PotionStackTestPlayer(level);
		List<String> failures = run(level, player);
		if (failures.isEmpty()) {
			SummyThreat.LOGGER.info("[POTION-STACK] 药水堆叠专服自检通过");
		} else {
			SummyThreat.LOGGER.error("[POTION-STACK] 药水堆叠专服自检失败：{}", failures);
		}
		event.getServer().halt(false);
	}

	static List<String> run(ServerLevel level, PotionStackTestPlayer player) {
		List<String> failures = new ArrayList<>();
		checkStackLimit(Items.POTION, failures);
		checkStackLimit(Items.SPLASH_POTION, failures);
		checkStackLimit(Items.LINGERING_POTION, failures);
		check(failures, "玻璃瓶仍可堆叠 64 个",
				new ItemStack(Items.GLASS_BOTTLE).getMaxStackSize() == 64);

		checkPotionContents(failures, Potions.WATER, "水瓶");
		checkPotionContents(failures, Potions.MUNDANE, "平凡药水");
		checkPotionContents(failures, Potions.THICK, "浓稠药水");
		checkPotionContents(failures, Potions.AWKWARD, "粗制药水");
		checkPotionVariantsRemainSeparate(failures);

		checkBrewingMenuSlots(player, failures);
		checkBrewingAutomationSlots(failures);
		checkDrinkingBottleReturn(level, player, failures);
		checkThrownPotionsConsumeOne(level, player, Items.SPLASH_POTION, failures);
		checkThrownPotionsConsumeOne(level, player, Items.LINGERING_POTION, failures);
		if (Boolean.getBoolean("summy_threat.threatpotionscheck")) {
			ThreatPotionServerDevCheck.run(level, player, failures);
		}
		player.getInventory().clearContent();
		return failures;
	}

	private static void checkStackLimit(Item item, List<String> failures) {
		check(failures, item.toString() + " 堆叠上限为 16",
				new ItemStack(item).getMaxStackSize() == 16);
	}

	private static void checkPotionContents(List<String> failures,
			net.minecraft.world.item.alchemy.Potion potion, String name) {
		ItemStack stack = PotionUtils.setPotion(new ItemStack(Items.POTION, 16), potion);
		check(failures, name + "中间药水可堆叠 16 个",
				stack.getMaxStackSize() == 16);
	}

	private static void checkPotionVariantsRemainSeparate(List<String> failures) {
		ItemStack water = PotionUtils.setPotion(new ItemStack(Items.POTION, 16), Potions.WATER);
		ItemStack sameWater = PotionUtils.setPotion(new ItemStack(Items.POTION, 16), Potions.WATER);
		ItemStack awkward = PotionUtils.setPotion(new ItemStack(Items.POTION, 16), Potions.AWKWARD);
		check(failures, "相同药效的药水可相互堆叠",
				ItemStack.isSameItemSameTags(water, sameWater));
		check(failures, "不同药效的药水仍保持分堆",
				!ItemStack.isSameItemSameTags(water, awkward));
	}

	private static void checkBrewingMenuSlots(ServerPlayer player, List<String> failures) {
		BrewingStandMenu menu = new BrewingStandMenu(1, player.getInventory(),
				new SimpleContainer(5), new SimpleContainerData(2));
		for (int slot = 0; slot < 3; slot++) {
			check(failures, "酿造界面药水槽 " + slot + " 的上限为 1",
					menu.getSlot(slot).getMaxStackSize() == 1
							&& menu.getSlot(slot).getMaxStackSize(
									new ItemStack(Items.POTION, 16)) == 1);
		}
	}

	private static void checkBrewingAutomationSlots(List<String> failures) {
		BrewingStandBlockEntity stand = new BrewingStandBlockEntity(BlockPos.ZERO,
				Blocks.BREWING_STAND.defaultBlockState());
		IItemHandler handler = stand.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH)
				.orElse(null);
		check(failures, "酿造台侧面物品接口可用", handler != null && handler.getSlots() >= 3);
		if (handler == null || handler.getSlots() < 3) {
			return;
		}
		for (int slot = 0; slot < 3; slot++) {
			check(failures, "酿造台漏斗药水槽 " + slot + " 的上限为 1",
					handler.getSlotLimit(slot) == 1);
			ItemStack remainder = handler.insertItem(slot,
					new ItemStack(Items.POTION, 16), false);
			check(failures, "漏斗每个药水槽最多插入一瓶",
					stand.getItem(slot).getCount() == 1 && remainder.getCount() == 15);
		}
	}

	private static void checkDrinkingBottleReturn(ServerLevel level, PotionStackTestPlayer player,
			List<String> failures) {
		player.getInventory().clearContent();
		ItemStack stackedPotion = new ItemStack(Items.POTION, 2);
		ItemStack remaining = Items.POTION.finishUsingItem(stackedPotion, level, player);
		check(failures, "饮用堆叠药水只消耗一瓶",
				remaining == stackedPotion && remaining.getCount() == 1);
		check(failures, "饮用堆叠药水返还一只空瓶",
				countItem(player, Items.GLASS_BOTTLE) == 1);

		player.getInventory().clearContent();
		ItemStack singlePotionResult = Items.POTION.finishUsingItem(
				new ItemStack(Items.POTION), level, player);
		check(failures, "饮用最后一瓶药水时空瓶作为手持结果返还",
				singlePotionResult.is(Items.GLASS_BOTTLE) && singlePotionResult.getCount() == 1);

		player.getInventory().clearContent();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
		}
		int droppedBefore = player.getDroppedBottleCount();
		Items.POTION.finishUsingItem(new ItemStack(Items.POTION, 2), level, player);
		check(failures, "背包已满时仍掉落堆叠药水返还的空瓶",
				player.getDroppedBottleCount() == droppedBefore + 1);
	}

	private static void checkThrownPotionsConsumeOne(ServerLevel level, ServerPlayer player,
			Item potionItem, List<String> failures) {
		player.getInventory().clearContent();
		ItemStack stack = new ItemStack(potionItem, 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		AABB nearby = new AABB(player.blockPosition()).inflate(16.0D);
		int projectilesBefore = level.getEntitiesOfClass(ThrownPotion.class, nearby).size();
		potionItem.use(level, player, InteractionHand.MAIN_HAND);
		check(failures, potionItem + " 投掷时发射药水并只消耗一瓶",
				stack.getCount() == 1
						&& level.getEntitiesOfClass(ThrownPotion.class, nearby).size() == projectilesBefore + 1);
	}

	private static int countItem(ServerPlayer player, Item item) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static void check(List<String> failures, String name, boolean passed) {
		if (!passed) {
			failures.add(name);
		}
	}

	/** 假玩家记录掉落调用，避免测试依赖其是否被加入区块实体列表。 */
	private static final class PotionStackTestPlayer extends FakePlayer {
		private static final ResourceKey<net.minecraft.world.damagesource.DamageType> ABYSSAL_BURN =
				ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("cataclysm", "abyssal_burn"));
		private int droppedBottleCount;

		private PotionStackTestPlayer(ServerLevel level) {
			super(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-000000000016"),
					"PotionStackCheck"));
		}

		@Override
		public boolean isInvulnerableTo(DamageSource source) {
			return !source.is(ABYSSAL_BURN) && super.isInvulnerableTo(source);
		}

		@Override
		public void teleportTo(double x, double y, double z) {
			// Forge 假玩家的网络处理器会忽略传送包；把到达坐标留给测试读取。
			setPos(x, y, z);
		}

		@Override
		public net.minecraft.world.entity.item.ItemEntity drop(ItemStack stack, boolean randomThrow) {
			if (stack.is(Items.GLASS_BOTTLE)) {
				droppedBottleCount += stack.getCount();
			}
			return null;
		}

		private int getDroppedBottleCount() {
			return droppedBottleCount;
		}
	}
}
