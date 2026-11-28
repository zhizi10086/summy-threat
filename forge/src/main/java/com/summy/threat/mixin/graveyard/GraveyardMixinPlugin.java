package com.summy.threat.mixin.graveyard;

import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.forgespi.locating.IModFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 两个目标必须同时符合已核实的原生阶段与治疗结构，避免只接通半套成长比例。 */
public final class GraveyardMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/graveyard");
	static final String LICH_CLASS = "com.lion.graveyard.entities.LichEntity";
	static final String HEAL_GOAL_CLASS = LICH_CLASS + "$TeleportAndHealGoal";
	private static final String OWNER = "com/lion/graveyard/entities/LichEntity";
	static final String SET_HEALTH = "L" + OWNER + ";m_21153_(F)V";
	static final String GET_HEALTH = "L" + OWNER + ";m_21223_()F";
	static final String HEAL = "L" + OWNER + ";m_5634_(F)V";

	@Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		var mods = LoadingModList.get();
		var info = mods == null ? null : mods.getModFileById("graveyard");
		if (info == null || !LICH_CLASS.equals(targetClassName) && !HEAL_GOAL_CLASS.equals(targetClassName)) return false;
		try {
			boolean apply = phaseStructure(read(info.getFile(), LICH_CLASS)) && healStructure(read(info.getFile(), HEAL_GOAL_CLASS));
			LOGGER.info("墓园阶段成长 {}：{}", targetClassName, apply ? "已启用" : "目标不匹配，保留原生");
			return apply;
		} catch (IOException | IllegalArgumentException exception) {
			LOGGER.info("墓园阶段成长：无法读取目标结构，保留原生（{}）", exception.toString());
			return false;
		}
	}

	private static ClassNode read(IModFile file, String className) throws IOException {
		var node = new ClassNode();
		try (var stream = Files.newInputStream(file.findResource(className.replace('.', '/') + ".class"))) {
			new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		}
		return node;
	}

	static boolean phaseStructure(ClassNode node) {
		var respawn = method(node, "respawn()V");
		var phaseMax = method(node, "getMaxHealthPerPhase()F");
		var melee = method(node, "canMeeleAttack()Z");
		return respawn != null && phaseMax != null && melee != null
				&& countCalls(respawn, "m_21153_", "(F)V") == 1
				&& feedsFloatField(respawn, "HEALTH_PHASE_02", "m_21153_", "(F)V")
				&& countFields(phaseMax, "HEALTH_PHASE_01") == 1 && countFields(phaseMax, "HEALTH_PHASE_02") == 1
				&& countReturns(phaseMax) == 2
				&& countCalls(melee, "m_21223_", "()F") == 1 && countConstant(melee, 35.0F) == 1;
	}

	static boolean healStructure(ClassNode node) {
		var ready = method(node, "m_8036_()Z");
		var tick = method(node, "m_8037_()V");
		return ready != null && tick != null
				&& countCalls(ready, "m_21223_", "()F") == 1 && countConstant(ready, 300.0F) == 1
				&& countCalls(tick, "m_5634_", "(F)V") == 1 && countConstant(tick, 0.2F) == 1;
	}

	private static MethodNode method(ClassNode node, String descriptor) {
		return node.methods.stream().filter(m -> (m.name + m.desc).equals(descriptor)).findFirst().orElse(null);
	}

	private static int countCalls(MethodNode method, String name, String descriptor) {
		int count = 0;
		for (var instruction : method.instructions)
			if (invokes(instruction, name, descriptor)) count++;
		return count;
	}

	private static int countFields(MethodNode method, String name) {
		int count = 0;
		for (var instruction : method.instructions)
			if (reads(instruction, name)) count++;
		return count;
	}

	private static int countReturns(MethodNode method) {
		int count = 0;
		for (var instruction : method.instructions)
			if (instruction.getOpcode() == Opcodes.FRETURN) count++;
		return count;
	}

	private static int countConstant(MethodNode method, float amount) {
		int count = 0;
		for (var instruction : method.instructions)
			if (instruction instanceof LdcInsnNode constant && Float.valueOf(amount).equals(constant.cst)) count++;
		return count;
	}

	private static boolean feedsFloatField(MethodNode method, String name, String setter, String descriptor) {
		for (var instruction : method.instructions) {
			if (!reads(instruction, name)) continue;
			var next = instruction.getNext();
			while (next != null && next.getOpcode() < 0) next = next.getNext();
			if (invokes(next, setter, descriptor)) return true;
		}
		return false;
	}

	private static boolean reads(AbstractInsnNode instruction, String name) {
		return instruction instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD
				&& f.owner.equals(OWNER) && f.name.equals(name) && f.desc.equals("F");
	}

	private static boolean invokes(AbstractInsnNode instruction, String name, String descriptor) {
		return instruction instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKEVIRTUAL
				&& m.owner.equals(OWNER) && m.name.equals(name) && m.desc.equals(descriptor);
	}

	@Override public void onLoad(String pkg) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
