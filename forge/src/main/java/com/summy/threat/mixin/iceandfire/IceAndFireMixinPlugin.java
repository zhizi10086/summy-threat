package com.summy.threat.mixin.iceandfire;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 只在找到冰火原包的目标入口时启用接入；未识别的碰撞写法保留原设。 */
public final class IceAndFireMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/iceandfire");
	private static final String ENTITY = "net/minecraft/world/entity/Entity";
	private static final String HURT_ARGS = "(Lnet/minecraft/world/damagesource/DamageSource;F)Z";
	static final String BUBBLE = "com.github.alexthe666.iceandfire.entity.EntitySeaSerpentBubbles";
	static final String DRAGON = "com.github.alexthe666.iceandfire.entity.EntityDragonBase";
	static final String HIT = "m_6532_(Lnet/minecraft/world/phys/HitResult;)V";
	static final String HURT = "L" + ENTITY + ";m_6469_" + HURT_ARGS;

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		var mods = LoadingModList.get();
		var mod = mods == null ? null : mods.getModFileById("iceandfire");
		if (mod == null) return false;
		if (mixinClassName.endsWith(".DragonOwnershipMixin")) return true;
		if (!BUBBLE.equals(targetClassName) && !DRAGON.equals(targetClassName)) return false;
		boolean apply;
		try (var input = Files.newInputStream(mod.getFile().findResource(targetClassName.replace('.', '/') + ".class"))) {
			var node = new ClassNode();
			new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			apply = BUBBLE.equals(targetClassName) ? fixedBubbleHit(node) : node.methods.stream()
					.anyMatch(m -> m.name.equals("updateAttributes") && m.desc.equals("()V") && (m.access & Opcodes.ACC_ABSTRACT) == 0);
		} catch (IOException | IllegalArgumentException error) {
			LOGGER.info("冰火兼容目标不可读，保留原设：{}（{}）", targetClassName, error.toString());
			return false;
		}
		LOGGER.info("{}：{}", BUBBLE.equals(targetClassName) ? "海蛇泡泡固定伤害" : "冰火龙属性刷新",
				apply ? "已启用" : "原生结构不匹配，未注入");
		return apply;
	}

	private static boolean fixedBubbleHit(ClassNode node) {
		var method = node.methods.stream().filter(m -> (m.name + m.desc).equals(HIT)).findFirst().orElse(null);
		if (method == null) return false;
		int hits = 0;
		for (var insn : method.instructions) {
			if (!(insn instanceof MethodInsnNode hit) || hit.getOpcode() != Opcodes.INVOKEVIRTUAL
					|| !ENTITY.equals(hit.owner) || !"m_6469_".equals(hit.name) || !HURT_ARGS.equals(hit.desc)) continue;
			var amount = insn.getPrevious();
			while (amount != null && amount.getOpcode() < 0) amount = amount.getPrevious();
			if (!(amount instanceof LdcInsnNode value) || !Float.valueOf(6.0F).equals(value.cst)) return false;
			hits++;
		}
		return hits == 1;
	}

	@Override public void onLoad(String pkg) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
