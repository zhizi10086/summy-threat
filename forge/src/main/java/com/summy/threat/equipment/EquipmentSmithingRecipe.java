package com.summy.threat.equipment;

import com.google.gson.JsonObject;
import com.summy.threat.item.ModItems;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** 单一动态锻造配方，按 operation 执行 B15 的六种事务。 */
public final class EquipmentSmithingRecipe implements SmithingRecipe {
	public static final String RETURN_PRISMS = "summy_threat:return_prisms";
	public static final String RETURN_ID = "summy_threat:return_id";
	private final ResourceLocation id;
	private final EquipmentOperation operation;

	public EquipmentSmithingRecipe(ResourceLocation id, EquipmentOperation operation) {
		this.id = id;
		this.operation = operation;
	}

	public EquipmentOperation operation() {
		return operation;
	}

	@Override
	public boolean matches(Container container, Level level) {
		var rules = ScriptedEquipmentRules.current();
		// 总开关不应锁死已有棱晶的回收。
		if (operation != EquipmentOperation.DISASSEMBLE_ALL && (!rules.equipmentEnabled() || !rules.operationEnabled(operation))) {
			return false;
		}
		ItemStack template = container.getItem(0);
		ItemStack base = container.getItem(1);
		ItemStack addition = container.getItem(2);
		if (!isTemplateIngredient(template) || base.isEmpty() || !isAdditionIngredient(addition)) {
			return false;
		}
		boolean recovery = template.is(Items.ECHO_SHARD) && addition.is(Items.AMETHYST_SHARD)
				&& occupiedSlots(base.getTag()) > 0;
		if (recovery) return operation == EquipmentOperation.DISASSEMBLE_ALL;
		EquipmentCategory category = EquipmentTypeResolver.category(base);
		return switch (operation) {
			case UPGRADE_I -> category != null
					&& EquipmentRules.canUpgrade(base.getTag(), 1, category);
			case UPGRADE_II -> category != null
					&& EximusEquipmentData.upgradeLevel(base) >= 1
					&& EquipmentRules.canUpgrade(base.getTag(), EximusEquipmentData.upgradeLevel(base) + 1, category);
			case EMBED_PRISM -> StarPrismConfig.enabled()
					&& category != null
					&& addition.is(ModItems.ABYSSAL_STAR_PRISM.get())
					&& EquipmentRules.embeddingSlot(base.getTag(), addition.getTag(), category) >= 0;
			case REFRESH_STANDARD -> StarPrismConfig.enabled()
					&& base.is(ModItems.ABYSSAL_STAR_PRISM.get())
					&& StarPrismRoller.hasCandidates(PrismRollMode.STANDARD,
							StarPrismConfig.rollSettings(), StarPrismConfig.weightProvider());
			case REFRESH_ADVANCED -> StarPrismConfig.enabled()
					&& base.is(ModItems.ABYSSAL_STAR_PRISM.get())
					&& StarPrismRoller.hasCandidates(PrismRollMode.ADVANCED,
							StarPrismConfig.rollSettings(), StarPrismConfig.weightProvider());
			case DISASSEMBLE_ALL -> rules.material(operation, "template", template, "minecraft:echo_shard")
					&& rules.material(operation, "addition", addition, "minecraft:amethyst_shard")
					&& occupiedSlots(base.getTag()) > 0;
		};
	}

	@Override
	public ItemStack assemble(Container container, RegistryAccess registries) {
		if (!matches(container, null)) {
			return ItemStack.EMPTY;
		}
		ItemStack base = container.getItem(1);
		ItemStack addition = container.getItem(2);
		return switch (operation) {
			case UPGRADE_I -> EximusEquipmentData.withUpgradeLevel(base, 1);
			case UPGRADE_II -> EximusEquipmentData.withUpgradeLevel(base, EximusEquipmentData.upgradeLevel(base) + 1);
			case EMBED_PRISM -> assembleEmbed(base, addition);
			case REFRESH_STANDARD -> withPendingRefresh(base, "standard");
			case REFRESH_ADVANCED -> withPendingRefresh(base, "advanced");
			case DISASSEMBLE_ALL -> assembleDisassembly(base);
		};
	}

	@Override
	public ItemStack getResultItem(RegistryAccess registries) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean isTemplateIngredient(ItemStack stack) {
		var rules = ScriptedEquipmentRules.current();
		if (operation == EquipmentOperation.DISASSEMBLE_ALL && !rules.operationEnabled(operation)) return false;
		return rules.material(operation, "template", stack, "minecraft:echo_shard")
				|| operation == EquipmentOperation.DISASSEMBLE_ALL && stack.is(Items.ECHO_SHARD);
	}

	@Override
	public boolean isBaseIngredient(ItemStack stack) {
		if (operation == EquipmentOperation.REFRESH_STANDARD
				|| operation == EquipmentOperation.REFRESH_ADVANCED) {
			return stack.is(ModItems.ABYSSAL_STAR_PRISM.get());
		}
		if (operation == EquipmentOperation.DISASSEMBLE_ALL) return occupiedSlots(stack.getTag()) > 0;
		EquipmentCategory category = EquipmentTypeResolver.category(stack);
		return category != null && EquipmentRules.categoryEnabled(category);
	}

	@Override
	public boolean isAdditionIngredient(ItemStack stack) {
		String fallback = switch (operation) {
			case UPGRADE_I, UPGRADE_II, REFRESH_ADVANCED -> "summy_threat:eximus_essence";
			case EMBED_PRISM -> "summy_threat:abyssal_star_prism";
			case REFRESH_STANDARD -> "empty";
			case DISASSEMBLE_ALL -> "minecraft:amethyst_shard";
		};
		return ScriptedEquipmentRules.current().material(operation, "addition", stack, fallback)
				|| operation == EquipmentOperation.DISASSEMBLE_ALL && stack.is(Items.AMETHYST_SHARD);
	}

	@Override
	public boolean isSpecial() {
		return true;
	}

	@Override
	public boolean isIncomplete() {
		return false;
	}

	@Override
	public ResourceLocation getId() {
		return id;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return ModRecipes.EQUIPMENT_SMITHING.get();
	}

	private static ItemStack assembleEmbed(ItemStack base, ItemStack prism) {
		EquipmentCategory category = EquipmentTypeResolver.category(base);
		int slot = EquipmentRules.embeddingSlot(base.getTag(), prism.getTag(), category);
		return slot < 0 ? ItemStack.EMPTY : EximusEquipmentData.withPrism(base, slot, prism);
	}

	private static ItemStack withPendingRefresh(ItemStack base, String pending) {
		StarPrismData current = StarPrismData.read(base).orElse(
				new StarPrismData(StarPrismData.SCHEMA, false, null,
						null, null, null));
		ItemStack out = base.copy();
		out.setCount(1);
		StarPrismData.write(out, new StarPrismData(StarPrismData.SCHEMA,
				current.revealed(), pending, current.armorAffix(),
				current.meleeAffix(), current.rangedAffix()));
		return out;
	}

	private static ItemStack assembleDisassembly(ItemStack base) {
		CompoundTag tag = base.getTag();
		ListTag returns = new ListTag();
		for (int slot = 0; slot < EximusEquipmentData.prismCount(tag); slot++) {
			ItemStack prism = EximusEquipmentData.prism(base, slot);
			if (!prism.isEmpty()) {
				prism.setCount(1);
				returns.add(prism.save(new CompoundTag()));
			}
		}
		ItemStack out = EximusEquipmentData.clearPrisms(base);
		CompoundTag root = out.getOrCreateTag().getCompound(EximusEquipmentData.EQUIPMENT_ROOT);
		root.put(RETURN_PRISMS, returns);
		root.putString(RETURN_ID, UUID.randomUUID().toString());
		return out;
	}

	private static int occupiedSlots(CompoundTag equipment) {
		if (!EximusEquipmentData.isValid(equipment)) {
			return 0;
		}
		int count = 0;
		for (int slot = 0; slot < EximusEquipmentData.prismCount(equipment); slot++) {
			if (!EximusEquipmentData.prismTag(equipment, slot).isEmpty()) {
				count++;
			}
		}
		return count;
	}

	public static final class Serializer implements RecipeSerializer<EquipmentSmithingRecipe> {
		@Override
		public EquipmentSmithingRecipe fromJson(ResourceLocation id, JsonObject json) {
			EquipmentOperation operation = EquipmentOperation.byId(
					json.has("operation") ? json.get("operation").getAsString() : "");
			if (operation == null) {
				throw new IllegalArgumentException("未知装备锻造操作：" + id);
			}
			return new EquipmentSmithingRecipe(id, operation);
		}

		@Override
		public EquipmentSmithingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
			EquipmentOperation operation = EquipmentOperation.byId(buffer.readUtf());
			if (operation == null) {
				throw new IllegalArgumentException("未知装备锻造操作：" + id);
			}
			return new EquipmentSmithingRecipe(id, operation);
		}

		@Override
		public void toNetwork(FriendlyByteBuf buffer, EquipmentSmithingRecipe recipe) {
			buffer.writeUtf(recipe.operation.id());
		}
	}
}
