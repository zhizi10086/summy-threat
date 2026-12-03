package com.summy.threat.client.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.summy.threat.Config;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 分类、标签、默认值和限制均取自已有 Forge 配置规范。 */
final class ThreatConfigEntries {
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
		// Configured 的目录序号同时作为内置页的顺序，新增分类沿用同一套翻译。
		children.sort(Comparator.comparing(group ->
				net.minecraft.network.chat.Component.translatable(group.translation()).getString()));
		return new Group(path, Config.SPEC.getLevelTranslationKey(path), Config.SPEC.getLevelComment(path),
				List.copyOf(entries), List.copyOf(children));
	}
}
