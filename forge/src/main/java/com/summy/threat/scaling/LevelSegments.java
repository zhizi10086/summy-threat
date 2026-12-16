package com.summy.threat.scaling;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 只保存作者声明的区间；段与段共用端点，逐级覆盖不参与下一段的推算。 */
record LevelSegments(Double base, List<Part> parts) {
	private enum Shape { LINEAR, EXPONENTIAL, CONSTANT }

	private record Part(int from, int to, Shape type, double factor) {
		double evaluate(double start, int distance) {
			return switch (type) {
				case LINEAR -> start + distance * factor;
				case EXPONENTIAL -> start * Math.pow(factor, distance);
				case CONSTANT -> start;
			};
		}
	}

	static LevelSegments parse(Object input, int maximum, double minimum) {
		if (!(input instanceof List<?> rows) || rows.isEmpty()) throw invalid("应为非空区段列表");
		List<Part> parts = new ArrayList<>();
		int next = 21;
		Double base = null;
		for (Object item : rows) {
			if (!(item instanceof Map<?, ?> row)) throw invalid("每段必须是对象");
			int from = level(row.get("from"), maximum);
			int to = row.containsKey("to") ? level(row.get("to"), maximum) : maximum;
			if (from != next || to < from) throw invalid("应从 TL" + next + " 连续声明，不能重叠、倒序或断档");
			Shape type = switch (String.valueOf(row.get("type")).toLowerCase(Locale.ROOT)) {
				case "linear" -> Shape.LINEAR;
				case "exponential" -> Shape.EXPONENTIAL;
				case "constant" -> Shape.CONSTANT;
				default -> throw invalid("未知类型：" + row.get("type"));
			};
			String field = type == Shape.LINEAR ? "slope" : "ratio";
			for (Object key : row.keySet()) {
				if (Set.of("from", "to", "type").contains(key) || from == 21 && "base".equals(key)
						|| type != Shape.CONSTANT && field.equals(key)) continue;
				throw invalid("TL" + from + " 参数无效：" + key);
			}
			if (row.containsKey("base")) base = checked(number(row.get("base")), minimum, 20);
			double factor = type == Shape.CONSTANT ? 0 : number(row.get(field));
			if (type == Shape.EXPONENTIAL && factor <= 0) throw invalid("ratio 必须大于 0");
			if (base == null && (factor < 0 || type == Shape.EXPONENTIAL && factor < 1)) {
				throw invalid("递减段请在首段提供 base，便于加载时验证下界");
			}
			parts.add(new Part(from, row.containsKey("to") ? to : Integer.MAX_VALUE, type, factor));
			next = to + 1;
		}
		var result = new LevelSegments(base, List.copyOf(parts));
		// 各段单调，检查每个端点即可覆盖段内的有限性及取值范围。
		result.evaluate(parts.get(parts.size() - 1).from, 1.0D, minimum);
		return result;
	}

	void validate(int maximum, double minimum) {
		var last = parts.get(parts.size() - 1);
		if (last.from > maximum || last.to != Integer.MAX_VALUE && last.to > maximum) throw invalid("超出当前 TL 上限 " + maximum);
		evaluate(maximum, 1.0D, minimum);
	}

	double evaluate(int tl, double inherited, double minimum) {
		double value = base == null ? inherited : base;
		for (Part part : parts) {
			int end = Math.min(tl, part.to);
			int distance = end - part.from + 1;
			double start = value;
			value = checked(part.evaluate(start, distance), minimum, end);
			if (tl <= end) return value;
			if (part == parts.get(parts.size() - 1)) {
				double slope = value - part.evaluate(start, distance - 1);
				return checked(value + slope * (tl - end), minimum, tl);
			}
		}
		throw invalid("缺少扩展区段");
	}

	private static int level(Object input, int max) {
		double value = number(input);
		if (value < 21 || value > max || value != Math.rint(value)) throw invalid("区间超出当前 TL 上限 " + max);
		return (int) value;
	}

	private static double number(Object input) {
		if (input instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
		throw invalid("需要有限数值：" + input);
	}

	private static double checked(double value, double min, int level) {
		if (!Double.isFinite(value) || value < min || value > 1_000_000_000.0D) throw invalid("TL" + level + " 超出属性范围：" + value);
		return value;
	}

	private static IllegalArgumentException invalid(String reason) {
		return new IllegalArgumentException("成长区段：" + reason);
	}
}
