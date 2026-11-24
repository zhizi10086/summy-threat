package com.summy.threat.compat.jade;

import com.summy.threat.ability.AbilityTexts;
import com.summy.threat.eximus.EximusArchetype;
import com.summy.threat.leader.LeaderAbilityTexts;
import com.summy.threat.legendary.LegendaryActionId;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 客户端提示：类型、护盾与已有能力沿用原样，Boss 能力和两类传奇信息独立排版。
 */
public enum EntityAbilityTooltip implements IEntityComponentProvider {
	INSTANCE;

	private static final int BOSS_ABILITY_COLOR = 0xCCD3DB;
	private static final int ACTION_LABEL_COLOR = 0xFF8075;
	private static final int RESISTANCE_LABEL_COLOR = 0xFFC247;
	private static final int NEW_ROW_WIDTH = 176;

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
		if (data.contains(EntityAbilityDataProvider.KEY_ABILITIES)) {
			String csv = data.getString(EntityAbilityDataProvider.KEY_ABILITIES);
			if (!csv.isEmpty()) {
				tooltip.add(AbilityTexts.join(csv, "·"));
			}
		}
		String leader = data.getString(EntityAbilityDataProvider.KEY_LEADER_ABILITIES);
		if (!leader.isEmpty()) {
			tooltip.add(LeaderAbilityTexts.joinCsv(leader, "·"));
		}
		addBossAndLegendaryRows(tooltip, data);
	}

	private static void addBossAndLegendaryRows(ITooltip tooltip, CompoundTag data) {
		var client = Minecraft.getInstance();
		int maxWidth = Math.min(NEW_ROW_WIDTH, Math.max(1, client.getWindow().getGuiScaledWidth() - 24));
		String bossAbilities = data.getString(EntityAbilityDataProvider.KEY_BOSS_ABILITIES);
		if (!bossAbilities.isEmpty()) {
			List<Component> names = Arrays.stream(bossAbilities.split(","))
					.<Component>map(id -> Component.translatable("summy_threat.boss_ability." + id)
							.withStyle(style -> style.withColor(BOSS_ABILITY_COLOR)))
					.toList();
			tooltip.addAll(ThreatTooltipLines.wrap(Component.empty(), names, maxWidth, client.font::width));
		}
		var action = LegendaryActionId.byId(data.getString(EntityAbilityDataProvider.KEY_LEGENDARY_ACTION));
		if (action != null) {
			Component label = Component.translatable("summy_threat.jade.legendary_action")
					.withStyle(style -> style.withColor(ACTION_LABEL_COLOR));
			tooltip.addAll(ThreatTooltipLines.wrap(label, List.of(Component.translatable(action.translationKey())),
					maxWidth, client.font::width));
		}
		if (data.contains(EntityAbilityDataProvider.KEY_LEGENDARY_RESISTANCE)) {
			String upgrade = data.getString(EntityAbilityDataProvider.KEY_LEGENDARY_RESISTANCE);
			Component label = Component.translatable("summy_threat.jade.legendary_resistance")
					.withStyle(style -> style.withColor(RESISTANCE_LABEL_COLOR));
			Component name = Component.translatable("summy_threat.legendary_resistance."
					+ (upgrade.isEmpty() ? "base" : upgrade));
			tooltip.addAll(ThreatTooltipLines.wrap(label, List.of(name), maxWidth, client.font::width));
		}
	}

	private static String fmt(double value) {
		return value > 0.0D && value < 10.0D ? String.format("%.1f", value) : String.format("%,.0f", value);
	}

	@Override
	public ResourceLocation getUid() {
		return new ResourceLocation("summy_threat", "entity_status");
	}
}
