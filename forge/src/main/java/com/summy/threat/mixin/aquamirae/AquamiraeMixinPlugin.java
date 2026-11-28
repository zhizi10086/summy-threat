package com.summy.threat.mixin.aquamirae;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 只接入原包中已核实的深渊低语固定值；缺少模组或原版分支改变时保留原生。 */
public final class AquamiraeMixinPlugin implements IMixinConfigPlugin {
	static final String CORNELIA_CLASS = "com.obscuria.aquamirae.common.entities.CaptainCornelia";
	static final String NATIVE_SWING = "m_7327_(Lnet/minecraft/world/entity/Entity;)Z";
	private static final String CORNELIA_OWNER = CORNELIA_CLASS.replace('.', '/');
	private static final String WHISPER = "com/obscuria/aquamirae/common/items/weapon/WhisperOfTheAbyssItem";
	private static final String DAMAGE_SOURCE = "Lnet/minecraft/world/damagesource/DamageSource;";
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/aquamirae");

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		var mods = LoadingModList.get();
		var mod = mods == null ? null : mods.getModFileById("aquamirae");
		if (mod == null || !CORNELIA_CLASS.equals(targetClassName)) return false;
		boolean apply;
		try (var input = Files.newInputStream(mod.getFile().findResource(CORNELIA_OWNER + ".class"))) {
			var node = new ClassNode();
			new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			apply = whisperStructure(node);
		} catch (IOException | IllegalArgumentException error) {
			LOGGER.info("科妮莉亚深渊低语：无法读取目标结构，保留原生（{}）", error.toString());
			return false;
		}
		LOGGER.info("科妮莉亚深渊低语：{}", apply ? "已启用" : "目标不匹配，保留原生");
		return apply;
	}

	static boolean whisperStructure(ClassNode node) {
		var method = node.methods.stream().filter(m -> (m.name + m.desc).equals(NATIVE_SWING)).findFirst().orElse(null);
		if (method == null) return false;
		int constants = 0;
		int matches = 0;
		for (var n : method.instructions) {
			if (n instanceof LdcInsnNode ldc && Float.valueOf(8.0F).equals(ldc.cst)) constants++;
			if (!(n instanceof TypeInsnNode type) || type.getOpcode() != Opcodes.INSTANCEOF || !WHISPER.equals(type.desc)
					|| !(next(n) instanceof JumpInsnNode jump) || jump.getOpcode() != Opcodes.IFEQ) continue;
			// 认定的是「若持深渊低语，则原生 magic + 8、击中后返回」这一完整分支。
			for (var q = jump.getNext(); q != null && q != jump.label; q = q.getNext()) {
				if (!(q instanceof LdcInsnNode ldc) || !Float.valueOf(8.0F).equals(ldc.cst)) continue;
				if (invokes(previous(q), "net/minecraft/world/damagesource/DamageSources", "m_269425_", "()" + DAMAGE_SOURCE)
						&& invokes(next(q), CORNELIA_OWNER, "doHurtTarget", "(Lnet/minecraft/world/entity/LivingEntity;" + DAMAGE_SOURCE + "F)Z")
						&& next(next(q)) != null && next(next(q)).getOpcode() == Opcodes.IRETURN) matches++;
			}
		}
		return constants == 1 && matches == 1;
	}

	private static AbstractInsnNode next(AbstractInsnNode n) {
		for (var q = n.getNext(); q != null; q = q.getNext()) if (q.getOpcode() >= 0) return q;
		return null;
	}

	private static AbstractInsnNode previous(AbstractInsnNode n) {
		for (var q = n.getPrevious(); q != null; q = q.getPrevious()) if (q.getOpcode() >= 0) return q;
		return null;
	}

	private static boolean invokes(AbstractInsnNode n, String owner, String name, String desc) {
		return n instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKEVIRTUAL
				&& m.owner.equals(owner) && m.name.equals(name) && m.desc.equals(desc);
	}

	@Override public void onLoad(String pkg) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
