package com.summy.threat.equipment;

import com.summy.threat.Config;
import com.summy.threat.scaling.ScriptedThreatRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.util.thread.EffectiveSide;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 锻造、属性和词条共享的规则；客户端只接收声明数据，回调只在服务端运行。 */
public final class ScriptedEquipmentRules {
	public static final ScriptedEquipmentRules EMPTY = new ScriptedEquipmentRules(new CompoundTag(), Map.of());
	private final CompoundTag data;
	private final Map<String, Hit> callbacks;
	private final Set<String> warned = new HashSet<>();
	private boolean inCallback;

	@FunctionalInterface
	public interface Hit {
		double amount(LivingEntity wearer, LivingEntity other, DamageSource source, double amount, double value);
	}

	private ScriptedEquipmentRules(CompoundTag data, Map<String, Hit> callbacks) {
		this.data = data;
		this.callbacks = callbacks;
	}

	public static ScriptedEquipmentRules current() {
		return EffectiveSide.get().isClient() ? EquipmentClientConfig.rules() : ScriptedThreatRules.active().equipment();
	}

	static ScriptedEquipmentRules decode(CompoundTag tag) { return new ScriptedEquipmentRules(tag.copy(), Map.of()); }
	static ScriptedEquipmentRules decode(CompoundTag tag, boolean equipment, boolean prism) {
		var copy = tag.copy();
		copy.putBoolean("equipment", equipment);
		copy.putBoolean("prism", prism);
		return new ScriptedEquipmentRules(copy, Map.of());
	}
	CompoundTag encode() { return data.copy(); }
	public boolean isEmpty() { return data.isEmpty(); }

	public boolean equipmentEnabled() {
		return flag("equipment", Config.SPEC.isLoaded() ? Config.EXIMUS_EQUIPMENT_ENABLED.get() : Config.EXIMUS_EQUIPMENT_ENABLED.getDefault());
	}

	public boolean prismEnabled() {
		return flag("prism", Config.SPEC.isLoaded() ? Config.STAR_PRISM_ENABLED.get() : Config.STAR_PRISM_ENABLED.getDefault());
	}

	boolean flag(String key, boolean fallback) { return data.contains(key, Tag.TAG_BYTE) ? data.getBoolean(key) : fallback; }
	public int maxLevel() { return data.contains("maxLevel") ? data.getInt("maxLevel") : 2; }
	public int effectiveLevel(int storedLevel) { return Math.min(maxLevel(), storedLevel); }

	public int slots(int storedLevel) {
		int level = effectiveLevel(storedLevel);
		if (level <= 0) return 0;
		if (!data.contains("slots")) return Math.min(level, EximusEquipmentData.SLOT_COUNT);
		var stages = data.getCompound("slots");
		for (int i = level; i > 0; i--) {
			if (stages.contains(Integer.toString(i))) return stages.getInt(Integer.toString(i));
			if (i <= 2) return i;
		}
		return 0;
	}

	public int highestSlotCount() {
		int count = 0;
		for (int stage = 1; stage <= maxLevel(); stage++) count = Math.max(count, slots(stage));
		return count;
	}

	public EquipmentCategory category(ItemStack stack, EquipmentCategory nativeCategory) {
		if (!data.contains("items")) return nativeCategory;
		var items = data.getCompound("items");
		String id = EquipmentTypeResolver.itemId(stack);
		if (items.contains(id)) return categoryOrNull(items.getString(id));
		for (String selector : items.getAllKeys().stream().filter(k -> k.startsWith("#")).sorted().toList()) {
			if (matches(stack, selector)) return categoryOrNull(items.getString(selector));
		}
		return nativeCategory;
	}

	public boolean operationEnabled(EquipmentOperation operation) {
		var ops = data.getCompound("operations");
		var row = ops.getCompound(operation.id());
		return !row.contains("enabled") || row.getBoolean("enabled");
	}

	public boolean material(EquipmentOperation operation, String input, ItemStack stack, String fallback) {
		var row = data.getCompound("operations").getCompound(operation.id());
		String selector = row.contains(input) ? row.getString(input) : fallback;
		return matches(stack, selector);
	}

	private static boolean matches(ItemStack stack, String selector) {
		if (selector.equals("empty")) return stack.isEmpty();
		if (stack.isEmpty()) return false;
		if (selector.startsWith("#")) return stack.is(ItemTags.create(ResourceLocation.tryParse(selector.substring(1))));
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(selector);
	}

	public boolean ability(String key, int level) {
		var abilities = data.getCompound("abilities");
		int threshold = abilities.contains(key) ? abilities.getInt(key) : 2;
		return threshold > 0 && effectiveLevel(level) >= threshold;
	}

	public double number(String key, double fallback) {
		var values = data.getCompound("values");
		return values.contains(key) ? values.getDouble(key) : fallback;
	}

	public double weight(String key, double fallback) {
		var weights = data.getCompound("weights");
		return weights.contains(key) ? weights.getDouble(key) : fallback;
	}

	public StarPrismAffix affix(String id) {
		if (id == null || !flag("affix." + id, true)) return null;
		if (!data.contains("definitions") && !data.contains("tiers")) return StarPrismAffixes.find(id);
		var custom = data.getCompound("definitions").getCompound(id);
		var tiers = data.getCompound("tiers");
		if (!custom.isEmpty()) return new StarPrismAffix(id, categoryOrNull(custom.getString("category")),
				tiers.contains(id) ? tier(tiers.getString(id)) : tier(custom.getString("tier")));
		var builtin = StarPrismAffixes.find(id);
		return builtin == null || !tiers.contains(id) ? builtin
				: new StarPrismAffix(id, builtin.category(), tier(tiers.getString(id)));
	}

	public List<StarPrismAffix> pool(EquipmentCategory category) {
		if (isEmpty()) return StarPrismAffixes.byCategory(category);
		var pools = data.getCompound("pools");
		if (pools.contains(category.id())) {
			return pools.getList(category.id(), Tag.TAG_STRING).stream()
					.map(entry -> affix(entry.getAsString())).filter(java.util.Objects::nonNull).toList();
		}
		var result = new ArrayList<StarPrismAffix>();
		for (var builtin : StarPrismAffixes.byCategory(category)) {
			var active = affix(builtin.id());
			if (active != null) result.add(active);
		}
		for (String id : data.getCompound("definitions").getAllKeys().stream().sorted().toList()) {
			var active = affix(id);
			if (active != null && active.category() == category) result.add(active);
		}
		return result;
	}

	public String customName(String id) { return data.getCompound("definitions").getCompound(id).getString("name"); }
	public String customDescription(String id) { return data.getCompound("definitions").getCompound(id).getString("description"); }

	public double applyHits(Collection<String> active, LivingEntity wearer, LivingEntity other, DamageSource source, double amount) {
		if (callbacks.isEmpty() || inCallback || wearer.level().isClientSide()) return amount;
		inCallback = true;
		try {
			for (String id : active) {
				Hit callback = callbacks.get(id);
				if (callback == null || affix(id) == null) continue;
				try {
					double result = callback.amount(wearer, other, source, amount,
						number("custom." + id, data.getCompound("definitions").getCompound(id).getDouble("value")));
					if (!Double.isFinite(result) || result < 0 || result > Float.MAX_VALUE) throw invalid("回调伤害越界");
					amount = result;
				} catch (RuntimeException error) {
					if (warned.add(id)) com.summy.threat.SummyThreat.LOGGER.warn("[Summy Threat] 星渊词条 {} 回调失败：{}", id, error.getMessage());
				}
			}
			return amount;
		} finally { inCallback = false; }
	}

	private record Range(double min, double max, boolean integer) { }
	private static final Map<String, Range> VALUES = valueRanges();
	private static Map<String, Range> valueRanges() {
		var out = new HashMap<String, Range>();
		for (String key : List.of("armor_bonus", "toughness_bonus", "melee_damage_multiplier", "ranged_damage_multiplier", "ranged_velocity_multiplier")) out.put(key, new Range(0, 1000, false));
		out.put("knockback_bonus", new Range(0, 1, false));
		out.put("melee_attack_speed_bonus", new Range(0, 10, false));
		out.put("emergency_mending_cooldown_ticks", new Range(1, 200, true));
		out.put("emergency_mending_heal_percent", new Range(0, 10, false));
		for (String key : List.of("emergency_mending_heal_min", "emergency_mending_heal_max")) out.put(key, new Range(0, 20, false));
		for (String key : List.of("slowness_guard_floor_percent", "star_stride_speed_percent", "shared_mark_damage_percent")) out.put(key, new Range(0, 100, false));
		out.put("star_stride_step_height", new Range(0, 2, false));
		out.put("shared_mark_duration_ticks", new Range(20, 400, true));
		out.put("armor_durability_cap_divisor", new Range(1, 1000, true));
		for (String key : List.of("armor_durability_cap_min", "armor_durability_cap_max")) out.put(key, new Range(1, 100, true));
		for (var def : StarPrismConfigDefinitions.DOUBLE_VALUES) out.put(def.key(), new Range(def.min(), def.max(), false));
		for (var def : StarPrismConfigDefinitions.INT_VALUES) out.put(def.key(), new Range(def.min(), def.max(), true));
		for (String mode : List.of("standard", "advanced")) for (String tier : List.of("i", "ii", "iii"))
			out.put(mode + "_tier_" + tier + "_weight", new Range(0, 1000, false));
		return Map.copyOf(out);
	}

	public static final class Draft {
		private final CompoundTag data = new CompoundTag();
		private final Map<String, Hit> callbacks = new HashMap<>();

		private boolean invalidDeclaration;

		public void invalidate() { invalidDeclaration = true; }

		public void edit(Map<?, ?> fields) {
			for (var entry : fields.entrySet()) {
				String key = String.valueOf(entry.getKey());
				Object raw = entry.getValue();
				switch (key) {
					case "equipment", "prism" -> data.putBoolean(key, bool(raw));
					case "maxLevel" -> data.putInt(key, integer(raw, 0, EximusEquipmentData.MAX_LEVEL));
					case "slots" -> object(raw, key).forEach((stage, value) -> {
						String index = String.valueOf(stage);
						if (!index.matches("[1-9]|1[0-6]")) throw invalid("槽位阶段应为 1～16：" + index);
						section(data, key).putInt(index, integer(value, 0, EximusEquipmentData.MAX_SLOTS));
					});
					case "items" -> object(raw, key).forEach((item, value) -> {
						String selector = selector(item, false);
						String category = string(value, 24);
						if (!category.equals("disabled") && categoryOrNull(category) == null) throw invalid("未知装备分类：" + category);
						section(data, key).putString(selector, category);
					});
					case "operations" -> object(raw, key).forEach((op, fieldsForOp) -> {
						String id = String.valueOf(op);
						var operation = EquipmentOperation.byId(id);
						if (operation == null) throw invalid("未知锻造操作：" + id);
						var row = section(section(data, key), id);
						object(fieldsForOp, id).forEach((name, value) -> {
							switch (String.valueOf(name)) {
								case "enabled" -> {
									if (operation == EquipmentOperation.DISASSEMBLE_ALL && !bool(value)) throw invalid("拆卸必须保留为棱晶回收入口");
									row.putBoolean("enabled", bool(value));
								}
								case "template" -> row.putString("template", selector(value, false));
								case "addition" -> {
									if (operation == EquipmentOperation.EMBED_PRISM) throw invalid("镶嵌材料必须是棱晶");
									row.putString("addition", selector(value, true));
								}
								default -> throw invalid("未知锻造字段：" + name);
							}
						});
					});
					case "abilities" -> object(raw, key).forEach((name, value) -> {
						String id = String.valueOf(name);
						if (!Set.of("clear_sight", "emergency_mending", "slowness_guard", "star_stride", "durability", "star_brand", "far_star_mark").contains(id)) throw invalid("未知固定能力：" + id);
						section(data, key).putInt(id, integer(value, 0, EximusEquipmentData.MAX_LEVEL));
					});
					case "values" -> object(raw, key).forEach((name, value) -> {
						String id = String.valueOf(name);
						Range range = VALUES.get(id);
						if (range == null && id.startsWith("custom.")) range = new Range(-1_000_000, 1_000_000, false);
						if (range == null) throw invalid("未知装备数值键：" + id);
						double parsed = number(value, range.min, range.max);
						if (range.integer && parsed != Math.rint(parsed)) throw invalid("应为整数：" + id);
						section(data, key).putDouble(id, parsed);
					});
					case "weights" -> object(raw, key).forEach((id, value) -> section(data, key).putDouble(String.valueOf(id), number(value, 0, 1_000_000)));
					case "pools" -> object(raw, key).forEach((name, value) -> {
						String category = String.valueOf(name);
						if (categoryOrNull(category) == null || !(value instanceof List<?> list) || list.size() > 162) throw invalid("词条池需要有效分类和至多 162 项的数组");
						var ids = new HashSet<String>();
						var pool = new ListTag();
						for (Object item : list) {
							String id = string(item, 96);
							if (!ids.add(id)) throw invalid("词条池重复：" + id);
							pool.add(StringTag.valueOf(id));
						}
						section(data, key).put(category, pool);
					});
					case "affixes" -> object(raw, key).forEach((id, value) -> data.putBoolean("affix." + id, bool(value)));
					case "tiers" -> object(raw, key).forEach((id, value) -> section(data, key).putString(String.valueOf(id), tier(string(value, 8)).name()));
					default -> throw invalid("未知装备规则字段：" + key);
				}
			}
		}

		public void affix(String id, Map<?, ?> options, Hit hit) {
			if (!id.matches("[a-z0-9_.-]+:[a-z0-9/._-]+") || id.length() > 96) throw invalid("自定义词条必须使用命名空间 ID：" + id);
			for (Object key : options.keySet()) if (!Set.of("category", "tier", "name", "description", "weight", "value").contains(key)) throw invalid("未知自定义词条字段：" + key);
			var row = new CompoundTag();
			String category = string(options.get("category"), 24);
			if (categoryOrNull(category) == null) throw invalid("未知词条分类：" + category);
			row.putString("category", category);
			row.putString("tier", tier(string(options.get("tier"), 8)).name());
			row.putString("name", string(options.containsKey("name") ? options.get("name") : id, 96));
			row.putString("description", string(options.containsKey("description") ? options.get("description") : "", 192));
			row.putDouble("weight", number(options.containsKey("weight") ? options.get("weight") : 0, 0, 1_000_000));
			row.putDouble("value", number(options.containsKey("value") ? options.get("value") : 0, -1_000_000, 1_000_000));
			var definitions = section(data, "definitions");
			if (definitions.contains(id) || definitions.size() >= 128) throw invalid("自定义词条重复或超过 128 项：" + id);
			definitions.put(id, row);
			if (hit != null) callbacks.put(id, hit);
		}

		public ScriptedEquipmentRules finish() {
			if (invalidDeclaration) throw invalid("本次装备声明包含无效字段");
			var definitions = data.getCompound("definitions");
			var ids = new HashSet<>(data.getCompound("weights").getAllKeys());
			ids.addAll(data.getCompound("tiers").getAllKeys());
			for (String key : data.getAllKeys()) if (key.startsWith("affix.")) ids.add(key.substring(6));
			for (String key : data.getCompound("values").getAllKeys()) if (key.startsWith("custom.")) ids.add(key.substring(7));
			for (String id : ids) if (StarPrismAffixes.find(id) == null && !definitions.contains(id)) throw invalid("未知星渊词条：" + id);
			if (data.getCompound("items").size() > 512) throw invalid("装备选择器最多 512 项");
			var out = new ScriptedEquipmentRules(data.copy(), Map.copyOf(callbacks));
			var pools = data.getCompound("pools");
			for (String category : pools.getAllKeys()) {
				for (Tag entry : pools.getList(category, Tag.TAG_STRING)) {
					String id = entry.getAsString();
					var builtin = StarPrismAffixes.find(id);
					String actual = builtin == null ? definitions.getCompound(id).getString("category") : builtin.category().id();
					if (!category.equals(actual)) throw invalid("词条不属于 " + category + " 池：" + id);
				}
			}
			if (!EquipmentConfigValidation.scriptedRangesValid(out, data.getCompound("values"))) throw invalid("装备数值下限大于上限");
			return out;
		}
	}

	double customWeight(String id) { return data.getCompound("definitions").getCompound(id).getDouble("weight"); }
	private static CompoundTag section(CompoundTag root, String key) {
		if (!root.contains(key, Tag.TAG_COMPOUND)) root.put(key, new CompoundTag());
		return root.getCompound(key);
	}
	private static EquipmentCategory categoryOrNull(String name) {
		for (var value : EquipmentCategory.values()) if (value.id().equals(name)) return value;
		return null;
	}
	private static StarPrismTier tier(String name) {
		try { return StarPrismTier.valueOf(name.toUpperCase(Locale.ROOT)); }
		catch (IllegalArgumentException error) { throw invalid("未知星渊品级：" + name); }
	}
	private static Map<?, ?> object(Object raw, String key) {
		if (raw instanceof Map<?, ?> map) return map;
		throw invalid(key + " 应为对象");
	}
	private static String selector(Object raw, boolean allowEmpty) {
		String id = string(raw, 160);
		if (allowEmpty && id.equals("empty")) return id;
		if (!id.matches("#?[a-z0-9_.-]+:[a-z0-9/._-]+")) throw invalid("无效物品 ID 或标签：" + id);
		return id;
	}
	private static String string(Object raw, int max) {
		if (raw instanceof CharSequence value && value.length() <= max) return value.toString();
		throw invalid("无效文本：" + raw);
	}
	private static boolean bool(Object raw) {
		if (raw instanceof Boolean value) return value;
		throw invalid("开关应为 true 或 false");
	}
	private static double number(Object raw, double min, double max) {
		if (raw instanceof Number value && Double.isFinite(value.doubleValue()) && value.doubleValue() >= min && value.doubleValue() <= max) return value.doubleValue();
		throw invalid("数值应在 " + min + "～" + max + "：" + raw);
	}
	private static int integer(Object raw, int min, int max) {
		double value = number(raw, min, max);
		if (value != Math.rint(value)) throw invalid("应为整数：" + raw);
		return (int) value;
	}
	private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
