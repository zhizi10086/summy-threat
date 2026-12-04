package com.summy.threat.compat.kubejs;

import java.util.Map;

/** 只向脚本公开规则声明，不暴露重载事务的开始与提交。 */
public final class SummyThreatRuleBindings {
	private SummyThreatRuleBindings() { }

	public static void category(String kind, Map<?, ?> options) { ThreatRuleReload.draft().category(kind, options); }
	public static void entity(String id, Map<?, ?> options) { ThreatRuleReload.draft().entity(id, options); }
}
