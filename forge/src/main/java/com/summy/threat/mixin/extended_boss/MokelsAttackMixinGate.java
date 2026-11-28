package com.summy.threat.mixin.extended_boss;

import com.summy.threat.combat.BossHardcodedDamageScaling;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/** 只接经专服复现、由本体发起的两个固定范围伤害回调。 */
public final class MokelsAttackMixinGate {
	static final String KINORA_CLASS = "net.mcreator.mokelsbossmantyd.procedures.BossMantydAttackPatternProcedure";
	static final String SAPHYRA_CLASS = "net.mcreator.mokelswitchboss.procedures.WitchbossAttackPatternnewProcedure";
	private static final String ARGS = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/LevelAccessor;";
	static final String KINORA_STRIKE = "lambda$execute$114" + ARGS + ")V";
	static final String SAPHYRA_STRIKE = "lambda$execute$51" + ARGS + "DDD)V";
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
			var method = node.methods.stream().filter(m -> (m.name + m.desc).equals(kinora ? KINORA_STRIKE : SAPHYRA_STRIKE)
					&& (m.access & Opcodes.ACC_STATIC) != 0).findFirst().orElse(null);
			if (method == null) return false;
			float expected = kinora ? 14.0F : 18.0F;
			int matches = 0;
			for (var instruction : method.instructions) {
				if (!(instruction instanceof LdcInsnNode constant) || !Float.valueOf(expected).equals(constant.cst)) continue;
				if (!invokes(adjacent(instruction, false), Opcodes.INVOKESPECIAL, DAMAGE_SOURCE, "<init>",
						"(Lnet/minecraft/core/Holder;)V") || !invokes(adjacent(instruction, true), Opcodes.INVOKEVIRTUAL,
						ENTITY, "m_6469_", "(L" + DAMAGE_SOURCE + ";F)Z")) return false;
				matches++;
			}
			return matches == (kinora ? 2 : 1);
		} catch (IOException | IllegalArgumentException error) {
			LoggerFactory.getLogger("summy_threat/extended_boss").info("{} 的固定范围伤害保持原生：{}", id, error.toString());
			return false;
		}
	}

	private static AbstractInsnNode adjacent(AbstractInsnNode from, boolean forward) {
		for (var n = forward ? from.getNext() : from.getPrevious(); n != null;
				n = forward ? n.getNext() : n.getPrevious()) {
			if (n.getOpcode() >= 0) return n;
		}
		return null;
	}

	private static boolean invokes(AbstractInsnNode node, int opcode, String owner, String method, String descriptor) {
		return node instanceof MethodInsnNode call && call.getOpcode() == opcode && owner.equals(call.owner)
				&& method.equals(call.name) && descriptor.equals(call.desc);
	}

	public static float scale(Entity caster, String namespace, String path, float damage) {
		if (!(caster instanceof LivingEntity living) || living.level().isClientSide()) return damage;
		var type = EntityType.getKey(living.getType());
		return namespace.equals(type.getNamespace()) && path.equals(type.getPath()) && MonsterScaler.isBoss(living)
				? BossHardcodedDamageScaling.scaleFixed(living, damage) : damage;
	}
}
