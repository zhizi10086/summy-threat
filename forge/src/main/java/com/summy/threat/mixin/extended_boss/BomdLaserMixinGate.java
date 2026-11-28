package com.summy.threat.mixin.extended_boss;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;

/** 上游需要同时具备已知的射线结算和两次错误写入，才启用整套替换。 */
final class BomdLaserMixinGate {
	private static final String PACKAGE = "com.cerbon.bosses_of_mass_destruction.entity.custom.gauntlet.";
	private static final String OWNER = "com/cerbon/bosses_of_mass_destruction/entity/custom/gauntlet/GauntletEntity";
	private static final String ATTRIBUTE = "net/minecraft/world/entity/ai/attributes/AttributeInstance";
	private static final String HIT_DESC = "(Lnet/minecraft/world/entity/Entity;)Z";
	static final String LASER_CLASS = PACKAGE + "LaserAction";
	static final String LASER_METHOD = "applyLaserToEntities(Lnet/minecraft/world/phys/Vec3;)V";
	static final String SET_BASE = "L" + ATTRIBUTE + ";m_22100_(D)V";
	static final String HIT = "L" + OWNER + ";m_7327_" + HIT_DESC;

	private BomdLaserMixinGate() {}

	static boolean shouldApply(String target) {
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById("bosses_of_mass_destruction");
		if (file == null || !LASER_CLASS.equals(target)) return false;
		var logger = LoggerFactory.getLogger("summy_threat/bomd");
		try (var input = Files.newInputStream(file.getFile().findResource(LASER_CLASS.replace('.', '/') + ".class"))) {
			var node = new ClassNode();
			new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			boolean apply = matches(node);
			logger.info("巨拳激光结算：{}", apply ? "已启用" : "目标不匹配，保留原生");
			return apply;
		} catch (IOException | IllegalArgumentException error) {
			logger.info("巨拳激光结算：无法读取目标结构，保留原生（{}）", error.toString());
			return false;
		}
	}

	private static boolean matches(ClassNode node) {
		var method = node.methods.stream().filter(m -> (m.name + m.desc).equals(LASER_METHOD)).findFirst().orElse(null);
		if (method == null) return false;
		int writes = 0;
		int hits = 0;
		for (var n : method.instructions) {
			if (n instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEVIRTUAL) {
				if (ATTRIBUTE.equals(call.owner) && "m_22100_".equals(call.name) && "(D)V".equals(call.desc)) {
					if (++writes == 1) {
						var product = previous(n);
						if (hits != 0 || product == null || product.getOpcode() != Opcodes.DMUL
								|| !(previous(product) instanceof LdcInsnNode coefficient)
								|| !Double.valueOf(0.75D).equals(coefficient.cst)) return false;
					} else if (hits != 1) {
						return false;
					}
				}
				if (OWNER.equals(call.owner) && "m_7327_".equals(call.name) && HIT_DESC.equals(call.desc)) {
					if (writes != 1) return false;
					hits++;
				}
			}
		}
		return hits == 1 && writes == 2;
	}

	private static AbstractInsnNode previous(AbstractInsnNode node) {
		for (var n = node.getPrevious(); n != null; n = n.getPrevious()) if (n.getOpcode() >= 0) return n;
		return null;
	}
}
