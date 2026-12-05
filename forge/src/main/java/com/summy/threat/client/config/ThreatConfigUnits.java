package com.summy.threat.client.config;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** 配置注释里的单位只影响展示，输入仍按 TOML 的原始数值解释。 */
final class ThreatConfigUnits {
	private static final Pattern UNIT = Pattern.compile("\\((%|百分点|秒|刻|游戏日|点|格/刻|格|倍|层|次|个|子区块|级)(?=[),、:;])");
	private static final Pattern DECIMAL_PERCENT = Pattern.compile("\\([+-]?\\d+(?:\\.\\d+)?\\s*=\\s*[+-]?\\d+(?:\\.\\d+)?%\\)");

	private ThreatConfigUnits() {}

	static String fromComment(String comment) {
		var text = Normalizer.normalize(comment, Normalizer.Form.NFKC);
		// 数值说明取末尾正文，前面的分组说明和 Forge 生成的范围不参与识别。
		String value = text.lines().filter(line -> !line.isBlank() && !line.stripLeading().startsWith("Range:")
				&& !line.stripLeading().startsWith("Default:")).reduce((first, last) -> last).orElse("");
		var marker = UNIT.matcher(value);
		if (marker.find()) return switch (marker.group(1)) {
			case "%" -> "percent";
			case "百分点" -> "percentage_points";
			case "秒" -> "seconds";
			case "刻" -> "ticks";
			case "游戏日" -> "days";
			case "点" -> "points";
			case "格" -> "blocks";
			case "格/刻" -> "blocks_per_tick";
			case "倍" -> "multiplier";
			case "层" -> "stacks";
			case "次" -> "times";
			case "个" -> "items";
			case "子区块" -> "sections";
			case "级" -> "levels";
			default -> throw new IllegalStateException(marker.group(1));
		};
		if (DECIMAL_PERCENT.matcher(value).find()) return "ratio";
		if (value.contains("倍率")) return "multiplier";
		return null;
	}
}
