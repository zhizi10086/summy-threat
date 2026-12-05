package com.summy.threat.client.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.summy.threat.Config;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** 分类、标签、默认值和限制均取自已有 Forge 配置规范。 */
final class ThreatConfigEntries {
	private static final Pattern GROUP_NUMBER = Pattern.compile("^([0-9]{2}) ");

	record Group(List<String> path, String translation, String comment, List<Entry> entries, List<Group> children) {
	}

	record Entry(List<String> path, ForgeConfigSpec.ValueSpec spec) {
		String key() {
			return String.join(".", path);
		}

		boolean accepts(Object candidate) {
			return candidate != null && spec.test(candidate);
		}

		Object parseText(String text) {
			try {
				Object candidate;
				if (spec.getDefault() instanceof Integer) {
					candidate = Integer.valueOf(text.strip());
				} else if (spec.getDefault() instanceof Double) {
					double number = Double.parseDouble(text.strip());
					if (!Double.isFinite(number)) return null;
					candidate = number;
				} else {
					candidate = text;
				}
				return accepts(candidate) ? candidate : null;
			} catch (NumberFormatException invalid) {
				return null;
			}
		}

		String range() {
			var range = spec.getRange();
			return range == null ? "" : range.getMin() + " – " + range.getMax();
		}
	}

	static List<Group> groups() {
		return loadGroup(List.of(), Config.SPEC.getSpec()).children();
	}

	private static Group loadGroup(List<String> path, UnmodifiableConfig values) {
		var children = new ArrayList<Group>();
		var entries = new ArrayList<Entry>();
		values.valueMap().forEach((key, node) -> {
			var next = new ArrayList<>(path);
			next.add(key);
			List<String> elementPath = List.copyOf(next);
			if (node instanceof UnmodifiableConfig folder) {
				children.add(loadGroup(elementPath, folder));
			} else if (node instanceof ForgeConfigSpec.ValueSpec spec) {
				entries.add(new Entry(elementPath, spec));
			}
		});
		// 复用已有的目录序号。同序号或没有序号时，保留 Forge 规范的声明顺序。
		children.sort(Comparator.comparingInt(ThreatConfigEntries::groupNumber));
		entries.sort(Comparator.comparingInt(entry -> entryOrder(path, entry.path().get(path.size()))));
		return new Group(path, Config.SPEC.getLevelTranslationKey(path), Config.SPEC.getLevelComment(path),
				List.copyOf(entries), List.copyOf(children));
	}

	private static int groupNumber(Group group) {
		var matcher = GROUP_NUMBER.matcher(net.minecraft.network.chat.Component.translatable(group.translation()).getString());
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : Integer.MAX_VALUE;
	}

	private static int entryOrder(List<String> path, String key) {
		if (path.size() == 3 && path.get(0).equals("skills")) {
			return position(key, "enabled", "weight", "damage_base", "windup_ticks", "duration_ticks",
					"cooldown_ticks", "radius", "range", "target_range", "first_target_range", "jump_range",
					"corrosion_per_stack_percent", "corrosion_max_stacks", "corrosion_duration_seconds",
					"regeneration_percent_per_second", "reduced_regeneration_percent_per_second", "reduced_regeneration_entity_ids");
		}
		return switch (String.join(".", path)) {
			case "growth.regional_leader" -> position(key, "pcf_base_factor", "pcf_scale_divisor",
					"leader_zombie", "leader_zombie_attack", "piglin_brute", "piglin_brute_attack",
					"elder_guardian", "elder_guardian_attack");
			case "growth.boss" -> position(key, "auto_calculate_mod_boss", "default_mod_boss_attack",
					"warden", "warden_melee_attack", "ender_dragon", "ender_dragon_attack", "wither", "wither_attack");
			case "rewards.equipment_drops" -> position(key, "enable", "require_player_kill", "boss_prism_tl_threshold",
					"eximus_essence_chance_percent", "leader_essence_chance_percent", "boss_essence_count_low_tl",
					"boss_prism_chance_low_tl_percent", "boss_essence_count_high_tl", "boss_prism_count_high_tl");
			default -> 0;
		};
	}

	private static int position(String key, String... order) {
		for (int i = 0; i < order.length; i++) if (order[i].equals(key)) return i;
		return order.length;
	}
}
