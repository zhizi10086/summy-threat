package com.summy.threat.mixin.cataclysm;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 未安装灾变时不查找第三方类。每个注入只依据各自的目标类结构启用。 */
public final class CataclysmMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/cataclysm");

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById("cataclysm");
		if (file == null) return false;

		String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		String resource = targetClassName.replace('.', '/') + ".class";
		ClassNode target = new ClassNode();
		try (var stream = Files.newInputStream(file.getFile().findResource(resource))) {
			new ClassReader(stream).accept(target, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.info("灾变适配保留原生：{}，无法读取目标类结构（{}）", mixin, e.toString());
			return false;
		}
		boolean apply = CataclysmTargets.matches(mixin, target);
		if (CataclysmTargets.isIntakeMixin(mixin)) {
			LOGGER.info("灾变入伤桥接：{}，结构={}，{}",
					targetClassName, CataclysmTargets.intakeShape(target), apply ? "已启用" : "保留原生");
		} else {
			LOGGER.info("灾变技能桥接：{}，{}", mixin, apply ? "已启用" : "目标不匹配，保留原生");
		}
		return apply;
	}

	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public String getRefMapperConfig() { return null; }

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public List<String> getMixins() { return List.of(); }

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
