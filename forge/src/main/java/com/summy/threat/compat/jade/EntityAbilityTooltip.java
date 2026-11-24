package com.summy.threat.compat.jade;

import com.summy.threat.ability.AbilityId;
import com.summy.threat.ability.AbilityTexts;
import com.summy.threat.eximus.EximusArchetype;
import com.summy.threat.leader.LeaderAbilityId;
import com.summy.threat.leader.LeaderAbilityTexts;
import com.summy.threat.legendary.LegendaryActionId;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * 客户端按类别独立组行，能力列表共享换行规则。
 */
public enum EntityAbilityTooltip implements IEntityComponentProvider {
	INSTANCE;

	private static final int BOSS_ABILITY_COLOR = 0xCCD3DB;
	private static final int ACTION_COLOR = 0xFF8075;
	private static final int RESISTANCE_COLOR = 0xFFC247;
	private static final int ABILITY_ROW_WIDTH = 176;

	@Override
	public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
		CompoundTag data = accessor.getServerData();
		if (!data.contains(EntityAbilityDataProvider.KEY_TL)) {
			return;
		}
		int tl = data.getInt(EntityAbilityDataProvider.KEY_TL);
		String kind = data.getString(EntityAbilityDataProvider.KEY_KIND).toLowerCase(Locale.ROOT);
		if ("normal".equals(kind)) {
			tooltip.add(Component.translatable("summy_threat.jade.status_normal", tl));
		} else {
			Component type = Component.translatable("summy_threat.jade.kind." + kind);
			String archetype = data.getString(EntityAbilityDataProvider.KEY_ARCHETYPE);
			if (!archetype.isEmpty()) {
				EximusArchetype value = EximusArchetype.byId(archetype);
				Component archetypeText = value == null
						? Component.literal(archetype)
						: value.translated()
								? Component.translatable("summy_threat.jade.archetype." + archetype)
								: Component.literal(value.displayName())
										.withStyle(Style.EMPTY.withColor(TextColor.fromRgb(value.color())));
				type = type.copy().append("·").append(archetypeText);
			}
			tooltip.add(Component.translatable("summy_threat.jade.status", tl, type));
		}
		if (data.contains(EntityAbilityDataProvider.KEY_SHIELD)) {
			tooltip.add(Component.translatable("summy_threat.jade.eximus_shield",
					fmt(data.getDouble(EntityAbilityDataProvider.KEY_SHIELD)),
					fmt(data.getDouble(EntityAbilityDataProvider.KEY_SHIELD_MAX)))
					.withStyle(ChatFormatting.AQUA));
		}
		tooltip.addAll(abilityRows(data));
	}

	private static List<Component> abilityRows(CompoundTag data) {
		var client = Minecraft.getInstance();
		int maxWidth = Math.min(ABILITY_ROW_WIDTH, Math.max(1, client.getWindow().getGuiScaledWidth() - 24));
		var rows = new ArrayList<Component>();
		Component noLabel = Component.empty();
		rows.addAll(ThreatTooltipLines.wrap(noLabel, names(data, EntityAbilityDataProvider.KEY_ABILITIES, id -> {
			AbilityId ability = AbilityId.byId(id);
			// 自定义能力的名称同步可能稍晚，先沿用原来的灰色 ID。
			return ability == null ? Component.literal(id).withStyle(style -> style.withColor(0x777777))
					: AbilityTexts.name(ability);
		}), maxWidth, client.font::width));
		rows.addAll(ThreatTooltipLines.wrap(noLabel, names(data, EntityAbilityDataProvider.KEY_LEADER_ABILITIES, id -> {
			LeaderAbilityId ability = LeaderAbilityId.byId(id);
			return ability == null ? null : LeaderAbilityTexts.name(ability);
		}), maxWidth, client.font::width));
		rows.addAll(ThreatTooltipLines.wrap(noLabel, names(data, EntityAbilityDataProvider.KEY_BOSS_ABILITIES,
				id -> text("summy_threat.boss_ability." + id, BOSS_ABILITY_COLOR)), maxWidth, client.font::width));

		var action = LegendaryActionId.byId(data.getString(EntityAbilityDataProvider.KEY_LEGENDARY_ACTION));
		if (action != null) {
			rows.addAll(ThreatTooltipLines.wrap(text("summy_threat.jade.legendary_action", ACTION_COLOR),
					List.of(text(action.translationKey(), ACTION_COLOR)),
					maxWidth, client.font::width));
		}
		if (data.contains(EntityAbilityDataProvider.KEY_LEGENDARY_RESISTANCE, Tag.TAG_STRING)) {
			String upgrade = data.getString(EntityAbilityDataProvider.KEY_LEGENDARY_RESISTANCE);
			if (upgrade.isEmpty()) {
				// 空字符串表示基础抗性；缺少该字段才表示没有抗性。
				rows.add(text("summy_threat.jade.legendary_resistance_base", RESISTANCE_COLOR));
			} else {
				rows.addAll(ThreatTooltipLines.wrap(text("summy_threat.jade.legendary_resistance", RESISTANCE_COLOR),
						List.of(text("summy_threat.legendary_resistance." + upgrade, RESISTANCE_COLOR)),
						maxWidth, client.font::width));
			}
		}
		return rows;
	}

	private static List<Component> names(CompoundTag data, String key, Function<String, Component> toName) {
		return Arrays.stream(data.getString(key).split(","))
				.map(String::strip).filter(id -> !id.isEmpty())
				.map(toName).filter(Objects::nonNull).toList();
	}

	private static Component text(String key, int color) {
		return Component.translatable(key).withStyle(style -> style.withColor(color));
	}

	private static String fmt(double value) {
		return value > 0.0D && value < 10.0D ? String.format("%.1f", value) : String.format("%,.0f", value);
	}

	@Override
	public ResourceLocation getUid() {
		return new ResourceLocation("summy_threat", "entity_status");
	}
}
