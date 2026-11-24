package com.summy.threat.compat.jade;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** 按实际字宽组行，优先整项换行；标签色不会传给技能名。 */
final class ThreatTooltipLines {
	private ThreatTooltipLines() {
	}

	static List<Component> wrap(Component label, List<Component> names, int maxWidth,
			ToIntFunction<Component> width) {
		if (names.isEmpty()) {
			return List.of();
		}
		List<Component> lines = new ArrayList<>();
		var line = Component.empty().append(label);
		boolean hasLabel = width.applyAsInt(label) > 0;
		boolean hasName = false;
		for (Component name : names) {
			var candidate = line.copy().append(hasName ? " · " : hasLabel ? " " : "").append(name);
			if ((hasName || hasLabel) && width.applyAsInt(candidate) > maxWidth) {
				lines.add(line);
				var indent = Component.literal("  ").append(name);
				line = width.applyAsInt(indent) <= maxWidth ? indent : Component.empty().append(name);
			} else {
				line = candidate;
			}
			hasLabel = false;
			hasName = true;
		}
		lines.add(line);
		return lines;
	}
}
