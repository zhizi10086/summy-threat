package com.summy.threat.boss;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** 复用模组主命令的权限，供单独验证常规能力或抗性。 */
public final class BossCombatCommands {
	private BossCombatCommands() {
	}

	public static ArgumentBuilder<CommandSourceStack, ?> abilities() {
		return Commands.literal("bossability")
				.then(Commands.argument("target", EntityArgument.entity())
						.executes(ctx -> edit(ctx, false, "show"))
						.then(Commands.literal("clear").executes(ctx -> edit(ctx, false, "clear")))
						.then(Commands.literal("random").executes(ctx -> edit(ctx, false, "random")))
						.then(Commands.literal("set")
								.then(Commands.argument("first", StringArgumentType.word())
										.then(Commands.argument("second", StringArgumentType.word())
												.then(Commands.argument("third", StringArgumentType.word())
														.executes(ctx -> edit(ctx, false, "set")))))));
	}

	public static ArgumentBuilder<CommandSourceStack, ?> resistance() {
		return Commands.literal("resistance")
				.then(Commands.argument("target", EntityArgument.entity())
						.executes(ctx -> edit(ctx, true, "show"))
						.then(Commands.literal("clear").executes(ctx -> edit(ctx, true, "clear")))
						.then(Commands.literal("random").executes(ctx -> edit(ctx, true, "random")))
						.then(Commands.literal("set")
								.then(Commands.argument("upgrade_id", StringArgumentType.word())
										.executes(ctx -> edit(ctx, true, "set")))));
	}

	private static int edit(CommandContext<CommandSourceStack> ctx, boolean resistance, String operation)
			throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		var source = ctx.getSource();
		if (!(EntityArgument.getEntity(ctx, "target") instanceof LivingEntity owner) || !BossCombat.boss(owner)) {
			source.sendFailure(Component.literal("目标必须是已数值化的 Boss"));
			return 0;
		}
		if (resistance) {
			switch (operation) {
				case "clear" -> BossCombat.setResistance(owner, null);
				case "random" -> BossCombat.rollResistance(owner);
				case "set" -> {
					String id = StringArgumentType.getString(ctx, "upgrade_id");
					if (!BossCombat.validResistance(id)) {
						source.sendFailure(Component.literal("未接入的 Boss 传奇抗性：" + id));
						return 0;
					}
					if (!BossCombat.supportsResistance(owner, id)) {
						source.sendFailure(Component.literal("目标 Boss 不可使用该专属传奇抗性"));
						return 0;
					}
					BossCombat.setResistance(owner, id);
				}
				default -> { }
			}
		} else {
			switch (operation) {
				case "clear" -> BossCombat.setAbilities(owner, List.of());
				case "random" -> BossCombat.rollAbilities(owner);
				case "set" -> {
					String raw = String.join(",", StringArgumentType.getString(ctx, "first"),
							StringArgumentType.getString(ctx, "second"), StringArgumentType.getString(ctx, "third"));
					List<BossAbilityId> abilities = BossAbilityId.decode(raw);
					if (abilities == null) {
						source.sendFailure(Component.literal("需要三项不同且已接入的 Boss 常规能力"));
						return 0;
					}
					if (!BossCombat.supportsAbilities(owner, abilities)) {
						source.sendFailure(Component.literal("目标 Boss 不可使用指定的专属常规能力"));
						return 0;
					}
					BossCombat.setAbilities(owner, abilities);
				}
				default -> { }
			}
		}
		String result = owner.getPersistentData().getString(resistance ? BossCombat.RESISTANCE : BossCombat.ABILITIES);
		source.sendSuccess(() -> Component.literal((resistance ? "Boss 传奇抗性：" : "Boss 常规能力：")
				+ (result.isEmpty() ? "无" : result)), false);
		return 1;
	}
}
