package com.summy.threat.mixin.kubejs;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** 只有安装了 KubeJS 才加载脚本事务入口。 */
public final class KubeJSMixinPlugin implements IMixinConfigPlugin {
	@Override public boolean shouldApplyMixin(String target, String mixin) {
		var mods = LoadingModList.get();
		return mods != null && mods.getModFileById("kubejs") != null;
	}
	@Override public void onLoad(String pkg) { }
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) { }
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
}
