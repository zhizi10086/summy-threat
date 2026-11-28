package com.summy.threat.mixin.extended_boss;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/** 只接经专服复现、由本体发起的固定范围伤害回调。 */
public final class MokelsAttackMixinGate {
	static final String KINORA_CLASS = "net.mcreator.mokelsbossmantyd.procedures.BossMantydAttackPatternProcedure";
	static final String SAPHYRA_CLASS = "net.mcreator.mokelswitchboss.procedures.WitchbossAttackPatternnewProcedure";
	static final int KINORA_HITS = 60;
	static final int SAPHYRA_HITS = 14;
	private static final String ARGS = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/LevelAccessor;";
	private static final String CALLBACK = "lambda$execute$";
	private static final String DAMAGE_SOURCE = "net/minecraft/world/damagesource/DamageSource";
	private static final String ENTITY = "net/minecraft/world/entity/Entity";

	private MokelsAttackMixinGate() {}

	static boolean isTarget(String target) {
		return KINORA_CLASS.equals(target) || SAPHYRA_CLASS.equals(target);
	}

	static boolean shouldApply(String target) {
		boolean kinora = KINORA_CLASS.equals(target);
		String id = kinora ? "mokels_boss_mantyd" : "mokels_witch_boss";
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById(id);
		if (file == null || file.getMods().stream().noneMatch(mod -> id.equals(mod.getModId())
				&& "1.0.0".equals(mod.getVersion().toString()))) return false;
		try {
			var node = ExtendedBossMixinPlugin.readClass(file.getFile(), target.replace('.', '/'));
			int total = 0;
			for (var method : node.methods) {
				if (!method.name.startsWith(CALLBACK)) continue;
				float expected = damageFor(kinora, method.name.substring(CALLBACK.length()));
				if (expected == 0.0F) continue;
				if (!method.desc.equals(ARGS + (kinora ? ")V" : "DDD)V"))
						|| (method.access & Opcodes.ACC_STATIC) == 0) return false;
				int matches = 0;
				for (var instruction : method.instructions) {
					if (!(instruction instanceof LdcInsnNode constant) || !(constant.cst instanceof Float value)
							|| !isSelectedConstant(kinora, value)) continue;
					if (value != expected || !isUnownedMobHit(instruction)) return false;
					matches++;
				}
				if (matches != (kinora ? 2 : 1)) return false;
				total += matches;
			}
			return total == (kinora ? KINORA_HITS : SAPHYRA_HITS);
		} catch (IOException | IllegalArgumentException error) {
			LoggerFactory.getLogger("summy_threat/extended_boss").info("{} 的固定范围伤害保持原生：{}", id, error.toString());
			return false;
		}
	}

	private static boolean isSelectedConstant(boolean kinora, float value) {
		return value == 12.0F || value == 16.0F
				|| (kinora ? value == 14.0F || value == 20.0F : value == 18.0F || value == 22.0F);
	}

	private static float damageFor(boolean kinora, String callback) {
		if (kinora) {
			return switch (callback) {
				case "75", "74", "73", "72", "71", "70", "17", "16", "15", "14", "13", "12" -> 12.0F;
				case "114", "87", "56", "29" -> 14.0F;
				case "111", "108", "103", "98", "94", "53", "50", "45", "40", "36" -> 16.0F;
				case "82", "79", "24", "21" -> 20.0F;
				default -> 0.0F;
			};
		}
		return switch (callback) {
			case "96", "93", "90", "54", "48", "45", "42", "2" -> 12.0F;
			case "57", "5" -> 16.0F;
			case "99", "51" -> 18.0F;
			case "87", "35" -> 22.0F;
			default -> 0.0F;
		};
	}

	private static boolean isUnownedMobHit(AbstractInsnNode amount) {
		var constructor = adjacent(amount, false);
		var registryGet = adjacent(constructor, false);
		var damageType = adjacent(registryGet, false);
		// 原包只传伤害类型 Holder，不带施害者；弹体工厂不属于这个出伤点。
		return damageType instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
				&& field.owner.equals("net/minecraft/world/damagesource/DamageTypes") && field.name.equals("f_268566_")
				&& invokes(constructor, Opcodes.INVOKESPECIAL, DAMAGE_SOURCE, "<init>", "(Lnet/minecraft/core/Holder;)V")
				&& invokes(adjacent(amount, true), Opcodes.INVOKEVIRTUAL, ENTITY, "m_6469_", "(L" + DAMAGE_SOURCE + ";F)Z");
	}

	private static AbstractInsnNode adjacent(AbstractInsnNode from, boolean forward) {
		for (var n = from == null ? null : (forward ? from.getNext() : from.getPrevious()); n != null;
				n = forward ? n.getNext() : n.getPrevious()) {
			if (n.getOpcode() >= 0) return n;
		}
		return null;
	}

	private static boolean invokes(AbstractInsnNode node, int opcode, String owner, String method, String descriptor) {
		return node instanceof MethodInsnNode call && call.getOpcode() == opcode && owner.equals(call.owner)
				&& method.equals(call.name) && descriptor.equals(call.desc);
	}

}
