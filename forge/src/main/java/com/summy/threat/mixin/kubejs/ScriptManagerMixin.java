package com.summy.threat.mixin.kubejs;

import com.summy.threat.compat.kubejs.ThreatRuleReload;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 全量数据包重载和 KubeJS 的快捷重载共用这一入口。 */
@Mixin(targets = "dev.latvian.mods.kubejs.script.ScriptManager", remap = false)
abstract class ScriptManagerMixin {
	@Shadow @Final public ScriptType scriptType;

	@Inject(method = "reload", at = @At("HEAD"))
	private void summyThreat$beginRules(ResourceManager resources, CallbackInfo ci) {
		if (scriptType == ScriptType.SERVER) ThreatRuleReload.beginReload();
	}

	@Inject(method = "reload", at = @At("RETURN"))
	private void summyThreat$commitRules(ResourceManager resources, CallbackInfo ci) {
		if (scriptType == ScriptType.SERVER) ThreatRuleReload.finishReload();
	}
}
