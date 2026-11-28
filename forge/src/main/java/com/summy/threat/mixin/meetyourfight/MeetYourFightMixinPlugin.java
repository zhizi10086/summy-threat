package com.summy.threat.mixin.meetyourfight;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 从可选模组的文件核对目标结构，未知的终结与弹幕调用保持原生。 */
public final class MeetYourFightMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/meetyourfight");
	private static final String PREFIX = "lykrast/meetyourfight/entity/";
	static final String FORTUNA_CLASS = "lykrast.meetyourfight.entity.DameFortunaEntity";
	private static final String FORTUNA = PREFIX + "DameFortunaEntity";
	private static final String PARENT = PREFIX + "BossEntity";
	private static final String DAMAGE = "(Lnet/minecraft/world/damagesource/DamageSource;F)Z";
	static final String HURT = "m_6469_" + DAMAGE;
	static final String PARENT_HURT = "L" + PARENT + ";" + HURT;
	static final String PROJECTILE_CLASS = "lykrast.meetyourfight.entity.ProjectileBossAbstract";
	private static final String PROJECTILE = PREFIX + "ProjectileBossAbstract";
	static final String PROJECTILE_HIT = "m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V";
	private static final String GET_DAMAGE_DESC = "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;)F";
	static final String PROJECTILE_AMOUNT = "L" + PROJECTILE + ";getDamage" + GET_DAMAGE_DESC;

	@Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		boolean fortuna = FORTUNA_CLASS.equals(targetClassName);
		if (!fortuna && !PROJECTILE_CLASS.equals(targetClassName)) return false;
		var mods = LoadingModList.get();
		var info = mods == null ? null : mods.getModFileById("meetyourfight");
		if (info == null) return false;
		String path = fortuna ? FORTUNA : PROJECTILE;
		try (var stream = Files.newInputStream(info.getFile().findResource(path + ".class"))) {
			var target = new ClassNode();
			new ClassReader(stream).accept(target, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			boolean apply = fortuna ? hasFinisher(target) : hasAttributedProjectileHit(target);
			LOGGER.info("迎战{}：{}", fortuna ? "福尔图娜女爵终结技" : "固定弹幕伤害",
					apply ? "已启用" : "目标不匹配，保留原生");
			return apply;
		} catch (IOException | IllegalArgumentException exception) {
			LOGGER.info("迎战：无法读取目标结构，保留原生（{}）", exception.toString());
			return false;
		}
	}

	private static boolean hasFinisher(ClassNode target) {
		for (var method : target.methods) {
			if (!(method.name + method.desc).equals(HURT)) continue;
			int parentCalls = 0;
			AbstractInsnNode finisher = null;
			for (var instruction : method.instructions) {
				if (calls(instruction, Opcodes.INVOKESPECIAL, PARENT, "m_6469_", DAMAGE)) {
					if (parentCalls++ == 0) finisher = instruction;
				}
			}
			if (parentCalls != 2 || !calls(previous(finisher), Opcodes.INVOKESTATIC, "java/lang/Math", "max", "(FF)F")) {
				return false;
			}
			for (var instruction = previous(finisher); instruction != null; instruction = previous(instruction)) {
				if (instruction instanceof JumpInsnNode phaseGate) {
					return method.instructions.indexOf(phaseGate.label) > method.instructions.indexOf(finisher)
							&& hasFinisherGuards(phaseGate);
				}
			}
		}
		return false;
	}

	private static boolean hasAttributedProjectileHit(ClassNode target) {
		for (var method : target.methods) {
			if (!(method.name + method.desc).equals(PROJECTILE_HIT)) continue;
			int matched = 0;
			for (var instruction : method.instructions) {
				if (!calls(instruction, Opcodes.INVOKEVIRTUAL, PROJECTILE, "getDamage", GET_DAMAGE_DESC)) continue;
				var successor = instruction.getNext();
				while (successor != null && successor.getOpcode() < 0) successor = successor.getNext();
				if (!calls(successor, Opcodes.INVOKEVIRTUAL, "net/minecraft/world/entity/Entity", "m_6469_", DAMAGE)) {
					return false;
				}
				matched++;
			}
			return matched == 1;
		}
		return false;
	}

	private static boolean hasFinisherGuards(JumpInsnNode phaseGate) {
		if (phaseGate.getOpcode() != Opcodes.IF_ICMPNE || !(previous(phaseGate) instanceof IntInsnNode phase)
				|| phase.operand != 6 || !calls(previous(phase), Opcodes.INVOKEVIRTUAL, FORTUNA, "getPhase", "()I")) {
			return false;
		}
		var amountGate = previous(previous(previous(phase)));
		if (!(amountGate instanceof JumpInsnNode jump) || jump.getOpcode() != Opcodes.IFLE
				|| jump.label != phaseGate.label) return false;
		var comparison = previous(jump);
		var threshold = previous(comparison);
		return isOpcode(comparison, Opcodes.FCMPL) && isOpcode(threshold, Opcodes.FCONST_1)
				&& previous(threshold) instanceof VarInsnNode amount && amount.getOpcode() == Opcodes.FLOAD && amount.var == 2;
	}

	private static AbstractInsnNode previous(AbstractInsnNode instruction) {
		if (instruction == null) return null;
		var previous = instruction.getPrevious();
		while (previous != null && previous.getOpcode() < 0) previous = previous.getPrevious();
		return previous;
	}

	private static boolean calls(AbstractInsnNode instruction, int opcode, String owner, String name, String desc) {
		return instruction instanceof MethodInsnNode method && method.getOpcode() == opcode
				&& method.owner.equals(owner) && method.name.equals(name) && method.desc.equals(desc);
	}

	private static boolean isOpcode(AbstractInsnNode instruction, int opcode) {
		return instruction != null && instruction.getOpcode() == opcode;
	}

	@Override public void onLoad(String pkg) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
