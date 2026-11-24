package com.summy.threat.compat.jade;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ThreatTooltipLinesTest {
	@Test
	void packsCompleteNamesAndLeavesNoSeparatorAtTheLineBreak() {
		var lines = ThreatTooltipLines.wrap(Component.empty(), List.of(
				Component.literal("Verdict Ray"), Component.literal("Collapse Mark"),
				Component.literal("Withering Shroud")), 28, c -> c.getString().length());

		assertEquals(List.of("Verdict Ray · Collapse Mark", "  Withering Shroud"),
				lines.stream().map(Component::getString).toList());
	}

	@Test
	void movesALongNameAsAUnitAndKeepsItsStyleIndependentOfTheLabel() {
		var label = Component.literal("Legendary Resistance:").withStyle(s -> s.withColor(0xFFC247));
		var name = Component.literal("Ancient Dragon Scales");
		var lines = ThreatTooltipLines.wrap(label, List.of(name), 26, c -> c.getString().length());

		assertEquals(List.of("Legendary Resistance:", "  Ancient Dragon Scales"),
				lines.stream().map(Component::getString).toList());
		lines.get(0).visit((style, s) -> {
			assertEquals(0xFFC247, style.getColor().getValue());
			return Optional.empty();
		}, Style.EMPTY);
		lines.get(1).visit((style, s) -> {
			assertNull(style.getColor());
			return Optional.empty();
		}, Style.EMPTY);
	}

	@Test
	void doesNotEmitAnEmptyCategory() {
		assertEquals(List.of(), ThreatTooltipLines.wrap(Component.literal("传奇动作："),
				List.of(), 176, c -> c.getString().length()));
	}
}
