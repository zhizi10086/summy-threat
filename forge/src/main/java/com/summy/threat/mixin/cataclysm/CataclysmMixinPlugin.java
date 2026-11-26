package com.summy.threat.mixin.cataclysm;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** 未安装灾变时不查找任何第三方实体类。 */
public final class CataclysmMixinPlugin implements IMixinConfigPlugin {
	public static String supportedVersion() {
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById("cataclysm");
		if (file == null) {
			return "";
		}
		for (var mod : file.getMods()) {
			if ("cataclysm".equals(mod.getModId())) {
				String version = mod.getVersion().toString();
				return "3.16".equals(version) || "3.31".equals(version) ? version : "";
			}
		}
		return "";
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return !supportedVersion().isEmpty();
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
