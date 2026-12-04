package com.summy.threat.mixin.kubejs;

import com.summy.threat.compat.kubejs.ThreatRuleReload;
import dev.latvian.mods.kubejs.script.ConsoleLine;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.regex.Pattern;

/** 快捷重载默认不收集 ConsoleJS.errors，直接记录 KubeJS 报出的脚本异常。 */
@Mixin(value = ConsoleJS.class, remap = false)
abstract class ConsoleScriptErrorMixin {
	@Shadow @Final public ScriptType scriptType;

	@Inject(method = "error(Ljava/lang/String;Ljava/lang/Throwable;Ljava/util/regex/Pattern;)Ldev/latvian/mods/kubejs/script/ConsoleLine;",
			at = @At("HEAD"))
	private void summyThreat$recordFailure(String message, Throwable error, Pattern pattern, CallbackInfoReturnable<ConsoleLine> cir) {
		if (scriptType == ScriptType.SERVER) ThreatRuleReload.onScriptError();
	}
}
