package com.summy.threat.armor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** 只同步盔甲数值和选择条件；伤害公式留在服务端。 */
public final class ScriptedArmorRules {
	@FunctionalInterface
	public interface Formula {
		Object reduce(double armor, double toughness, double damage, double ea, double scaledEa, double fallback);
	}

	public record Values(Double armor, Double toughness) {
		public static final Values EMPTY = new Values(null, null);
	}

	public record Row(String id, boolean tag, String slot, Values values) {
		private int priority() { return (tag ? 0 : 2) + (slot == null ? 0 : 1); }
	}

	public static final ScriptedArmorRules EMPTY = new ScriptedArmorRules(List.of());
	private final List<Row> rows;

	public ScriptedArmorRules(List<Row> rows) {
		this.rows = rows.stream().sorted(Comparator.comparingInt(Row::priority)).toList();
	}

	public boolean isEmpty() { return rows.isEmpty(); }

	public Values resolve(String id, String slot, Predicate<String> hasTag) {
		Double armor = null, toughness = null;
		for (Row row : rows) {
			if (row.slot != null && !row.slot.equals(slot)) continue;
			if (row.tag ? !hasTag.test(row.id) : !row.id.equals(id)) continue;
			if (row.values.armor != null) armor = row.values.armor;
			if (row.values.toughness != null) toughness = row.values.toughness;
		}
		return armor == null && toughness == null ? Values.EMPTY : new Values(armor, toughness);
	}

	public ListTag encode() {
		var list = new ListTag();
		for (Row row : rows) {
			var tag = new CompoundTag();
			tag.putString("id", row.id);
			tag.putBoolean("tag", row.tag);
			if (row.slot != null) tag.putString("slot", row.slot);
			if (row.values.armor != null) tag.putDouble("armor", row.values.armor);
			if (row.values.toughness != null) tag.putDouble("toughness", row.values.toughness);
			list.add(tag);
		}
		return list;
	}

	public static ScriptedArmorRules decode(ListTag list) {
		if (list.isEmpty()) return EMPTY;
		return new ScriptedArmorRules(list.stream().map(CompoundTag.class::cast).map(tag -> new Row(
				tag.getString("id"), tag.getBoolean("tag"), tag.contains("slot") ? tag.getString("slot") : null,
				new Values(tag.contains("armor", Tag.TAG_DOUBLE) ? tag.getDouble("armor") : null,
						tag.contains("toughness", Tag.TAG_DOUBLE) ? tag.getDouble("toughness") : null))).toList());
	}
}
