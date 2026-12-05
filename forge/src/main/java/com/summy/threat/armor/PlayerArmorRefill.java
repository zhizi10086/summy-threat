package com.summy.threat.armor;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.summy.threat.Config;
import com.summy.threat.api.event.ThreatConfigChangedEvent;
import com.summy.threat.scaling.ScriptedThreatRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.UUID;

/**
 * 玩家护甲重填（交接文档 §3.1）：把原版六套护甲件的护甲 / 韧性改成设计值。
 *
 * <p>逐件表来源《玩家护甲-逐件数值.txt》（首轮核验通过）；列序为 头盔 / 胸甲 / 护腿 / 靴子。
 * 本表只处理原版六套护甲；B15 卓越升级通过物品级属性修正另行叠加。
 *
 * <p><b>UUID 必须按部位各一个</b>（原版 {@code ArmorItem} 用 {@code ARMOR_MODIFIER_UUID_PER_TYPE} 就是这个道理）：
 * 原版的装备变更逻辑是"按 UUID 先移除、再加回"，若四件共用同一个 UUID，后穿上的会顶掉先穿上的，
 * 最终只剩一件生效（实测症状：全套铁只显示 6）。这里为 护甲 / 韧性 × 四个部位 各发一个稳定 UUID。
 *
 * <p><b>还要按栏位过滤</b>：{@code ItemAttributeModifierEvent} 是按 (物品, 栏位) 逐次触发的，
 * 原版 {@code ArmorItem#getDefaultAttributeModifiers} 只在自己那个栏位返回修正符。若不判栏位，
 * 提示会把六个栏位都列一遍，而且**手持护甲件也会真的加护甲**（主手/副手栏位参与属性结算）。
 */
public final class PlayerArmorRefill {
	/** 护甲修饰符 UUID：索引 = 部位（0 头盔 / 1 胸甲 / 2 护腿 / 3 靴子） */
	private static final UUID[] ID_ARMOR = {
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000011"),
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000012"),
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000013"),
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000014"),
	};
	/** 韧性修饰符 UUID：索引同上 */
	private static final UUID[] ID_TOUGHNESS = {
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000021"),
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000022"),
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000023"),
			UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-000000000024"),
	};

	/** 部位名（用于修饰符命名与命令输出） */
	private static final String[] SLOT_NAMES = {"helmet", "chestplate", "leggings", "boots"};
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final UUID[] SCRIPT_ARMOR = scriptIds(31);
	private static final UUID[] SCRIPT_TOUGHNESS = scriptIds(41);
	private static volatile ScriptedArmorRules clientRules = ScriptedArmorRules.EMPTY;

	/** 逐件表 [材质][槽位] = {护甲, 韧性}；材质顺序：皮革 / 锁链 / 黄金 / 铁 / 钻石 / 下界合金。 */
	private static final double[][][] TABLE = {
			{{1, 1}, {3, 3}, {2, 1}, {1, 1}},      // 皮革
			{{2, 2}, {4, 3}, {3, 2}, {1, 1}},      // 锁链
			{{2, 3}, {3, 4}, {2, 3}, {1, 2}},      // 黄金
			{{3, 2}, {6, 3}, {4, 2}, {2, 1}},      // 铁
			{{5, 1}, {9, 2}, {7, 1}, {4, 1}},      // 钻石
			{{5, 3}, {10, 4}, {7, 3}, {4, 2}},     // 下界合金
	};

	private PlayerArmorRefill() {
	}

	@SubscribeEvent
	public static void onItemAttributes(ItemAttributeModifierEvent event) {
		if (!Config.SPEC.isLoaded() || !Config.ENABLE_PLAYER_ARMOR_REFILL.get()) {
			return;
		}
		ItemStack stack = event.getItemStack();
		if (!(stack.getItem() instanceof ArmorItem armor)) {
			return;
		}
		// 只在该件自己的栏位注入（与原版 ArmorItem 的语义一致）：其它栏位既不删也不加，
		// 否则提示会六个栏位全列，手持/错位装备还会白拿属性。
		if (event.getSlotType() != armor.getType().getSlot()) {
			return;
		}
		int material = materialIndex(armor.getMaterial());
		if (material < 0) {
			return;
		}
		int slot = slotIndex(event.getSlotType());
		double[] values = TABLE[material][slot];

		refillBase(event, Attributes.ARMOR, ID_ARMOR[slot], "armor_refill", values[0]);
		refillBase(event, Attributes.ARMOR_TOUGHNESS, ID_TOUGHNESS[slot], "toughness_refill", values[1]);
	}

	private static void refillBase(ItemAttributeModifierEvent event, Attribute attr, UUID id, String name, double value) {
		// 仅接管盔甲本身的固定加值。保留栈 NBT 或其他监听器提供的独立修饰符。
		var defaults = event.getItemStack().getItem().getDefaultAttributeModifiers(event.getSlotType()).get(attr);
		for (var base : defaults) {
			if (base.getOperation() != AttributeModifier.Operation.ADDITION) continue;
			var applied = event.getModifiers().get(attr).stream().filter(m -> m.getId().equals(base.getId())
					&& m.getOperation() == AttributeModifier.Operation.ADDITION).findFirst().orElse(null);
			if (applied != null) {
				event.removeModifier(attr, applied);
				value += applied.getAmount() - base.getAmount();
			}
		}
		event.addModifier(attr, new AttributeModifier(id, "summy_threat:" + name + "/" + event.getSlotType().getName(),
				value, AttributeModifier.Operation.ADDITION));
	}

	public static void setClientRules(ScriptedArmorRules rules) { clientRules = rules; }

	/** 合并玩家试穿时的加值；不改变物品修饰符或其他生物的装备属性。 */
	public static Multimap<Attribute, AttributeModifier> playerPreview(ItemStack stack, EquipmentSlot slot,
			Multimap<Attribute, AttributeModifier> modifiers, boolean client) {
		var rules = client ? clientRules : ScriptedThreatRules.active().armorItems();
		var values = lookup(rules, stack, slot);
		if (values == ScriptedArmorRules.Values.EMPTY) return modifiers;
		var result = LinkedHashMultimap.create(modifiers);
		if (values.armor() != null) result.put(Attributes.ARMOR,
				scriptModifier(slot, false, delta(stack, slot, Attributes.ARMOR, modifiers, values.armor())));
		if (values.toughness() != null) result.put(Attributes.ARMOR_TOUGHNESS,
				scriptModifier(slot, true, delta(stack, slot, Attributes.ARMOR_TOUGHNESS, modifiers, values.toughness())));
		return result;
	}

	@SubscribeEvent
	public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
		if (event.getEntity() instanceof ServerPlayer player && slotIndex(event.getSlot()) >= 0) {
			refreshSlot(player, event.getSlot(), event.getTo());
		}
	}

	@SubscribeEvent
	public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) refresh(player);
	}

	@SubscribeEvent
	public static void onClone(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) refresh(player);
	}

	@SubscribeEvent
	public static void onTagsReload(OnDatapackSyncEvent event) {
		if (event.getPlayer() == null && !ScriptedThreatRules.active().armorItems().isEmpty()) {
			refreshAll(event.getPlayerList().getServer());
		}
	}

	@SubscribeEvent
	public static void onConfigReload(ThreatConfigChangedEvent event) {
		if (!ScriptedThreatRules.active().armorItems().isEmpty()) refreshAll(ServerLifecycleHooks.getCurrentServer());
	}

	public static void refreshAll(MinecraftServer server) {
		if (server != null) server.getPlayerList().getPlayers().forEach(PlayerArmorRefill::refresh);
	}

	private static void refresh(ServerPlayer player) {
		for (var slot : SLOTS) refreshSlot(player, slot, player.getItemBySlot(slot));
	}

	private static void refreshSlot(ServerPlayer player, EquipmentSlot slot, ItemStack stack) {
		var values = lookup(ScriptedThreatRules.active().armorItems(), stack, slot);
		int index = slotIndex(slot);
		if (values == ScriptedArmorRules.Values.EMPTY) {
			update(player, Attributes.ARMOR, SCRIPT_ARMOR[index], null);
			update(player, Attributes.ARMOR_TOUGHNESS, SCRIPT_TOUGHNESS[index], null);
			return;
		}
		var modifiers = stack.getAttributeModifiers(slot);
		update(player, Attributes.ARMOR, SCRIPT_ARMOR[index], values.armor() == null ? null :
				scriptModifier(slot, false, delta(stack, slot, Attributes.ARMOR, modifiers, values.armor())));
		update(player, Attributes.ARMOR_TOUGHNESS, SCRIPT_TOUGHNESS[index], values.toughness() == null ? null :
				scriptModifier(slot, true, delta(stack, slot, Attributes.ARMOR_TOUGHNESS, modifiers, values.toughness())));
	}

	private static ScriptedArmorRules.Values lookup(ScriptedArmorRules rules, ItemStack stack, EquipmentSlot slot) {
		if (rules.isEmpty() || stack.isEmpty() || slotIndex(slot) < 0 || LivingEntity.getEquipmentSlotForItem(stack) != slot) {
			return ScriptedArmorRules.Values.EMPTY;
		}
		var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
		if (id == null) return ScriptedArmorRules.Values.EMPTY;
		return rules.resolve(id.toString(), slot.getName(), tag ->
				stack.is(TagKey.create(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation(tag))));
	}

	private static double delta(ItemStack stack, EquipmentSlot slot, Attribute attr,
			Multimap<Attribute, AttributeModifier> modifiers, double desired) {
		int i = slotIndex(slot);
		boolean armor = attr == Attributes.ARMOR;
		// 重填后的数值里可能仍有同 UUID 的堆叠加值；只扣掉 ST 表里的基础值。
		if (stack.getItem() instanceof ArmorItem piece && materialIndex(piece.getMaterial()) >= 0
				&& modifiers.get(attr).stream().anyMatch(mod -> mod.getId().equals((armor ? ID_ARMOR : ID_TOUGHNESS)[i]))) {
			return desired - TABLE[materialIndex(piece.getMaterial())][i][armor ? 0 : 1];
		}
		for (var base : stack.getItem().getDefaultAttributeModifiers(slot).get(attr)) {
			if (base.getOperation() == AttributeModifier.Operation.ADDITION
					&& modifiers.get(attr).stream().anyMatch(mod -> mod.getId().equals(base.getId())
							&& mod.getOperation() == AttributeModifier.Operation.ADDITION)) desired -= base.getAmount();
		}
		return desired;
	}

	private static void update(ServerPlayer player, Attribute attr, UUID id, AttributeModifier modifier) {
		var instance = player.getAttribute(attr);
		if (instance == null) return;
		var existing = instance.getModifier(id);
		if (modifier != null && existing != null && existing.getAmount() == modifier.getAmount()) return;
		if (existing != null) instance.removeModifier(id);
		if (modifier != null && modifier.getAmount() != 0.0D) instance.addTransientModifier(modifier);
	}

	private static AttributeModifier scriptModifier(EquipmentSlot slot, boolean toughness, double value) {
		return new AttributeModifier((toughness ? SCRIPT_TOUGHNESS : SCRIPT_ARMOR)[slotIndex(slot)],
				"summy_threat:scripted_" + (toughness ? "toughness" : "armor") + "/" + slot.getName(),
				value, AttributeModifier.Operation.ADDITION);
	}

	private static int slotIndex(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> 0;
			case CHEST -> 1;
			case LEGS -> 2;
			case FEET -> 3;
			default -> -1;
		};
	}

	private static UUID[] scriptIds(int start) {
		UUID[] ids = new UUID[SLOTS.length];
		for (int i = 0; i < ids.length; i++) ids[i] = UUID.fromString("6f5c1a2e-0008-4a0b-9d1e-%012d".formatted(start + i));
		return ids;
	}

	private static int materialIndex(ArmorMaterial material) {
		if (material == ArmorMaterials.LEATHER) {
			return 0;
		}
		if (material == ArmorMaterials.CHAIN) {
			return 1;
		}
		if (material == ArmorMaterials.GOLD) {
			return 2;
		}
		if (material == ArmorMaterials.IRON) {
			return 3;
		}
		if (material == ArmorMaterials.DIAMOND) {
			return 4;
		}
		if (material == ArmorMaterials.NETHERITE) {
			return 5;
		}
		return -1;
	}
}
