package com.summy.threat.scaling;

import com.summy.threat.SummyThreat;
import com.summy.threat.armor.ScriptedArmorRules;
import com.summy.threat.equipment.ScriptedEquipmentRules;
import com.summy.threat.pcf.ScriptedDifficultyRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** 服务端脚本生成的不可变覆盖层；这里只解析数据，不接触配置文件或实体。 */
public final class ScriptedThreatRules {
	public enum Role { NORMAL, EXIMUS, LEADER, BOSS }
	public enum Participation { NATIVE, SCALED }
	private enum ArmorSide { PLAYER, MONSTER }
	private enum Attribute { HEALTH, ATTACK, ARMOR, TOUGHNESS }
	private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
	private static final ScriptedThreatRules EMPTY = new ScriptedThreatRules(Map.of(), Map.of(), Map.of(),
			Map.of(), ScriptedArmorRules.EMPTY, ScriptedDifficultyRules.DEFAULT, ScriptedEquipmentRules.EMPTY);
	private static volatile ScriptedThreatRules active = EMPTY;

	public record Facts(String id, String dimension, String source, int dragonStage) { }

	public record Value(Double value, boolean multiplier) {
		private static final Value INHERIT = new Value(null, false);

		public double target(double base, double fallback) {
			return value == null ? fallback : multiplier ? base * value : value;
		}
	}

	public record Values(Value health, Value attack, Value armor, Value toughness) {
		static final Values EMPTY = new Values(Value.INHERIT, Value.INHERIT, Value.INHERIT, Value.INHERIT);
	}

	private record Selector(String dimension, String source, Integer minStage, Integer maxStage) {
		boolean matches(Facts f) {
			return (dimension == null || dimension.equals(f.dimension)) && (source == null || source.equals(f.source))
					&& (minStage == null && maxStage == null || f.dragonStage > 0
							&& (minStage == null || f.dragonStage >= minStage)
							&& (maxStage == null || f.dragonStage <= maxStage));
		}

		int specificity() {
			return (dimension == null ? 0 : 1) + (source == null ? 0 : 1)
					+ (minStage == null && maxStage == null ? 0 : 1);
		}
	}

	private record Row(Selector selector, Participation participation, Role role, Integer tl,
			Map<Attribute, Curve> curves, Map<Attribute, Double> attributes,
			Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy> skills) { }

	public static final class EntityRule {
		private static final EntityRule NONE = new EntityRule(null, null, null, Map.of(), Map.of(), Map.of());
		private final Participation participation;
		private final Role role;
		private final Integer tl;
		private final Map<Attribute, Curve> curves;
		private final Map<Attribute, Double> attributes;
		private final Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy> skills;

		private EntityRule(Participation participation, Role role, Integer tl,
				Map<Attribute, Curve> curves, Map<Attribute, Double> attributes,
				Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy> skills) {
			this.participation = participation;
			this.role = role;
			this.tl = tl;
			this.curves = curves;
			this.attributes = attributes;
			this.skills = skills;
		}

		public Participation participation() { return participation; }
		public Role role() { return role; }
		public Integer tl() { return tl; }
		boolean hasValues() { return !curves.isEmpty() || !attributes.isEmpty(); }
	}

	private final Map<Role, Map<Attribute, Curve>> categories;
	private final Map<String, List<Row>> entities;
	private final Map<Role, Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy>> categorySkills;
	private final boolean hasSkills;
	private final Map<ArmorSide, ArmorFormula> armorFormulas;
	private final ScriptedArmorRules armorItems;
	private final ScriptedDifficultyRules difficulty;
	private final ScriptedEquipmentRules equipment;
	public ScriptedEquipmentRules equipment() { return equipment; }

	private record ArmorFormula(ScriptedArmorRules.Formula callback, AtomicBoolean warned) { }

	private ScriptedThreatRules(Map<Role, Map<Attribute, Curve>> categories,
			Map<String, List<Row>> entities, Map<Role, Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy>> categorySkills,
			Map<ArmorSide, ArmorFormula> armorFormulas, ScriptedArmorRules armorItems, ScriptedDifficultyRules difficulty,
			ScriptedEquipmentRules equipment) {
		this.equipment = equipment;
		this.categories = categories;
		this.entities = entities;
		this.categorySkills = categorySkills;
		this.hasSkills = !categorySkills.isEmpty() || entities.values().stream().flatMap(List::stream).anyMatch(row -> !row.skills.isEmpty());
		this.armorFormulas = armorFormulas;
		this.armorItems = armorItems;
		this.difficulty = difficulty;
	}

	public static ScriptedThreatRules active() { return active; }
	public static void install(ScriptedThreatRules rules) { active = rules; }
	public static void reset() { active = EMPTY; }
	public boolean isEmpty() { return !hasMonsterRules() && armorFormulas.isEmpty() && armorItems.isEmpty() && difficulty == ScriptedDifficultyRules.DEFAULT; }
	public boolean hasMonsterRules() { return !categories.isEmpty() || !entities.isEmpty() || hasSkills; }
	public ScriptedArmorRules armorItems() { return armorItems; }
	public ScriptedDifficultyRules difficulty() { return difficulty; }

	public double armorReduction(boolean player, double armor, double toughness, double damage,
			double ea, double scaledEa, double fallback) {
		ArmorSide side = player ? ArmorSide.PLAYER : ArmorSide.MONSTER;
		var formula = armorFormulas.get(side);
		if (formula == null) return fallback;
		String error;
		try {
			Object result = formula.callback.reduce(armor, toughness, damage, ea, scaledEa, fallback);
			if (result instanceof Number number) {
				double value = number.doubleValue();
				if (value >= 0.0D && value <= 1.0D) return value;
			}
			error = "应返回 0～1 的数值";
		} catch (RuntimeException exception) {
			error = exception.toString();
		}
		if (formula.warned.compareAndSet(false, true)) {
			SummyThreat.LOGGER.warn("[Summy Threat] {} 脚本护甲公式失效，本笔沿用默认公式：{}", side, error);
		}
		return fallback;
	}
	boolean hasSkills() { return hasSkills; }
	public boolean hasEntity(String id) { return entities.containsKey(id); }
	boolean hasCategory(Role role) { return categories.containsKey(role); }

	public EntityRule entity(Facts facts) {
		var rows = entities.get(facts.id);
		if (rows == null) return EntityRule.NONE;
		Participation participation = null;
		Role role = null;
		Integer tl = null;
		var curves = new EnumMap<Attribute, Curve>(Attribute.class);
		var attributes = new EnumMap<Attribute, Double>(Attribute.class);
		var skills = new EnumMap<ScriptedSkillRules.Family, ScriptedSkillRules.Policy>(ScriptedSkillRules.Family.class);
		for (var row : rows) {
			if (!row.selector.matches(facts)) continue;
			if (row.participation != null) participation = row.participation;
			if (row.role != null) role = row.role;
			if (row.tl != null) tl = row.tl;
			mergeCurves(curves, row.curves);
			attributes.putAll(row.attributes);
			ScriptedSkillRules.merge(skills, row.skills);
		}
		return new EntityRule(participation, role, tl, curves, attributes, skills);
	}

	public Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy> skills(EntityRule entity, Role role) {
		var inherited = categorySkills.getOrDefault(role, Map.of());
		if (entity.skills.isEmpty()) return inherited;
		var resolved = new EnumMap<ScriptedSkillRules.Family, ScriptedSkillRules.Policy>(ScriptedSkillRules.Family.class);
		resolved.putAll(inherited);
		ScriptedSkillRules.merge(resolved, entity.skills);
		return resolved;
	}

	public Values resolve(Facts facts, Role role, int tl) { return resolve(entity(facts), role, tl); }

	private record Curve(Map<Integer, Double> points, LevelSegments segments) {
		Curve merge(Curve later) {
			var merged = new HashMap<>(points);
			merged.putAll(later.points);
			return new Curve(Map.copyOf(merged), later.segments != null ? later.segments : segments);
		}

		Double at(int tl, Attribute attr, java.util.function.Supplier<MonsterScaler.ScalingValues> anchor) {
			Double point = points.get(tl);
			if (point != null || tl <= 20 || segments == null) return point;
			double inherited = segments.base() == null ? switch (attr) {
				case HEALTH -> anchor.get().healthMultiplier();
				case ATTACK -> anchor.get().attackMultiplier();
				case ARMOR -> anchor.get().armor();
				case TOUGHNESS -> anchor.get().toughness();
			} : segments.base();
			try {
				return segments.evaluate(tl, inherited, attr == Attribute.HEALTH ? 0.01D : 0.0D);
			} catch (IllegalArgumentException error) {
				// 仅在实际实体的基准与预检不同时可能到这里，保留原生回退路径。
				SummyThreat.LOGGER.warn("[Summy Threat] {} 使用下层曲线：{}", attr, error.getMessage());
				return null;
			}
		}
	}

	public Values resolve(EntityRule entity, Role role, int tl) {
		return resolve(entity, role, tl, () -> {
			if (role != Role.NORMAL) throw invalid("非普通曲线需要实体锚点或指定 base");
			return new MonsterScaler.ScalingValues(ThreatLevelTables.armor(20), ThreatLevelTables.toughness(20),
					ThreatLevelTables.normalHealthMultiplier(20), ThreatLevelTables.normalAttackMultiplier(20));
		});
	}

	Values resolve(EntityRule entity, Role role, int tl, java.util.function.Supplier<MonsterScaler.ScalingValues> source) {
		var category = categories.getOrDefault(role, Map.of());
		// 需要隐式锚点时才求值一次，避免低级或纯单点配置重复计算属性。
		var anchor = new java.util.function.Supplier<MonsterScaler.ScalingValues>() {
			private MonsterScaler.ScalingValues cached;
			public MonsterScaler.ScalingValues get() {
				if (cached == null) cached = source.get();
				return cached;
			}
		};
		return new Values(value(entity, category, Attribute.HEALTH, tl, anchor), value(entity, category, Attribute.ATTACK, tl, anchor),
				value(entity, category, Attribute.ARMOR, tl, anchor), value(entity, category, Attribute.TOUGHNESS, tl, anchor));
	}

	private static Value value(EntityRule entity, Map<Attribute, Curve> category, Attribute attr, int tl,
			java.util.function.Supplier<MonsterScaler.ScalingValues> anchor) {
		Double absolute = entity.attributes.get(attr);
		if (absolute != null) return new Value(absolute, false);
		Curve local = entity.curves.get(attr);
		Double value = local == null ? null : local.at(tl, attr, anchor);
		if (value == null && category.containsKey(attr)) value = category.get(attr).at(tl, attr, anchor);
		return value == null ? Value.INHERIT : new Value(value, attr == Attribute.HEALTH || attr == Attribute.ATTACK);
	}

	private static void mergeCurves(Map<Attribute, Curve> into, Map<Attribute, Curve> additions) {
		additions.forEach((attr, curve) -> into.merge(attr, curve, Curve::merge));
	}

	/** 一次重载只提交一份草稿；即使脚本捕获输入错误，草稿仍然标记为无效。 */
	public static final class Draft {
		private final int maximum;

		public Draft() { this(ScalingState.maxTl()); }

		public Draft(int maximum) {
			ThreatLevelTables.validate(maximum, -1);
			this.maximum = maximum;
		}
		private final Map<Role, Map<Attribute, Curve>> categories = new EnumMap<>(Role.class);
		private final Map<String, List<Row>> entities = new HashMap<>();
		private final Map<Role, Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy>> categorySkills = new EnumMap<>(Role.class);
		private final Map<ArmorSide, ArmorFormula> armorFormulas = new EnumMap<>(ArmorSide.class);
		private final List<ScriptedArmorRules.Row> armorItems = new ArrayList<>();
		private final ScriptedDifficultyRules.Draft difficulty = new ScriptedDifficultyRules.Draft();
		private final ScriptedEquipmentRules.Draft equipment = new ScriptedEquipmentRules.Draft();
		public ScriptedEquipmentRules.Draft equipment() { return equipment; }
		private IllegalArgumentException failure;

		public void category(String kind, Map<?, ?> options) {
			validate("category " + kind, () -> {
				knownKeys(options, Set.of("health", "attack", "armor", "toughness", "segments", "skills"));
				Role role = parseEnum(Role.class, kind);
				var curves = new HashMap<>(options);
				curves.remove("skills");
				curves.remove("segments");
				mergeCurves(categories.computeIfAbsent(role, ignored -> new EnumMap<>(Attribute.class)), parseCurves(curves, optionalMap(options, "segments"), maximum));
				ScriptedSkillRules.merge(categorySkills.computeIfAbsent(role, ignored -> new EnumMap<>(ScriptedSkillRules.Family.class)),
						ScriptedSkillRules.parse(optionalMap(options, "skills")));
			});
		}

		public void entity(String key, Map<?, ?> options) {
			validate("entity " + key, () -> {
				String id = resourceId(key);
				knownKeys(options, Set.of("when", "participation", "kind", "tl", "curves", "segments", "attributes", "skills"));
				var when = optionalMap(options, "when");
				knownKeys(when, Set.of("dimension", "source", "minDragonStage", "maxDragonStage"));
				String dimension = when.containsKey("dimension") ? resourceId(when.get("dimension")) : null;
				String source = when.containsKey("source") ? source(when.get("source")) : null;
				Integer min = optionalInt(when, "minDragonStage", 1, 5);
				Integer max = optionalInt(when, "maxDragonStage", 1, 5);
				if (min != null && max != null && min > max) throw invalid("冰火龙阶段下界大于上界");
				var participation = options.containsKey("participation") ? parseEnum(Participation.class, options.get("participation")) : null;
				var role = options.containsKey("kind") ? parseEnum(Role.class, options.get("kind")) : null;
				var tl = optionalInt(options, "tl", 0, maximum);
				if (role == Role.LEADER && tl != null && tl < 10) throw invalid("区域首领固定 TL 至少为 10");
				var curves = parseCurves(optionalMap(options, "curves"), optionalMap(options, "segments"), maximum);
				var attributes = new EnumMap<Attribute, Double>(Attribute.class);
				optionalMap(options, "attributes").forEach((attr, input) -> {
					var name = parseEnum(Attribute.class, attr);
					attributes.put(name, amount(name, input, true));
				});
				entities.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new Row(
						new Selector(dimension, source, min, max), participation, role, tl, curves, attributes,
						ScriptedSkillRules.parse(optionalMap(options, "skills"))));
			});
		}

		public void armorFormula(String side, ScriptedArmorRules.Formula formula) {
			validate("armorFormula " + side, () -> {
				ArmorSide parsed = parseEnum(ArmorSide.class, side);
				if (formula == null) throw invalid("需要公式函数");
				armorFormulas.put(parsed, new ArmorFormula(formula, new AtomicBoolean()));
			});
		}

		public void armorItem(String key, Map<?, ?> options) {
			validate("armorItem " + key, () -> {
				knownKeys(options, Set.of("slot", "armor", "toughness"));
				boolean tag = key != null && key.startsWith("#");
				String id = resourceId(tag ? key.substring(1) : key);
				String slot = options.containsKey("slot") ? String.valueOf(options.get("slot")) : null;
				if (slot != null && !Set.of("head", "chest", "legs", "feet").contains(slot)) throw invalid("无效的盔甲槽位");
				Double armor = options.containsKey("armor") ? amount(Attribute.ARMOR, options.get("armor"), true) : null;
				Double toughness = options.containsKey("toughness") ? amount(Attribute.TOUGHNESS, options.get("toughness"), true) : null;
				if (armor == null && toughness == null) throw invalid("至少指定一个属性");
				armorItems.add(new ScriptedArmorRules.Row(id, tag, slot, new ScriptedArmorRules.Values(armor, toughness)));
			});
		}

		public void cdf(Map<?, ?> options, ScriptedDifficultyRules.Rise rise, ScriptedDifficultyRules.Decay decay,
				ScriptedDifficultyRules.Kill kill, ScriptedDifficultyRules.Death death) {
			validate("cdf", () -> difficulty.cdf(options, rise, decay, kill, death));
		}

		public void pcf(Map<?, ?> options, ScriptedDifficultyRules.Score score, ScriptedDifficultyRules.Group group) {
			validate("pcf", () -> difficulty.pcf(options, score, group));
		}

		public void tl(ScriptedDifficultyRules.Level formula) {
			validate("tl", () -> difficulty.level(formula));
		}

		private void validate(String context, Runnable action) {
			try {
				action.run();
			} catch (IllegalArgumentException error) {
				var wrapped = invalid(context + ": " + error.getMessage());
				if (failure == null) failure = wrapped;
				throw wrapped;
			}
		}

		public ScriptedThreatRules finish() { return finish(maximum); }

		// KubeJS 冷启动先于世界 SERVER 配置，此时才按实际存档收紧等级域。
		public ScriptedThreatRules finish(int limit) {
			if (failure != null) throw failure;
			ThreatLevelTables.validate(limit, -1);

			var frozenCategories = new EnumMap<Role, Map<Attribute, Curve>>(Role.class);
			categories.forEach((kind, curves) -> {
				if (!curves.isEmpty()) frozenCategories.put(kind, Map.copyOf(curves));
			});
			var frozenEntities = new HashMap<String, List<Row>>();
			entities.forEach((id, rows) -> {
				rows.forEach(row -> row.skills.forEach((family, policy) -> policy.validate(family)));
				frozenEntities.put(id, rows.stream().sorted(Comparator.comparingInt(row -> row.selector.specificity())).toList());
			});
			var frozenSkills = new EnumMap<Role, Map<ScriptedSkillRules.Family, ScriptedSkillRules.Policy>>(Role.class);
			categorySkills.forEach((role, skills) -> {
				skills.forEach((family, policy) -> policy.validate(family));
				if (!skills.isEmpty()) frozenSkills.put(role, Map.copyOf(skills));
			});
			var result = new ScriptedThreatRules(Map.copyOf(frozenCategories), Map.copyOf(frozenEntities), Map.copyOf(frozenSkills),
					Map.copyOf(armorFormulas), new ScriptedArmorRules(armorItems), difficulty.finish(), equipment.finish());
			validate("TL", () -> result.validateMaximum(limit));
			return result;
		}
	}

	/** 调整世界上限前检查已发布规则，避免写出下次开服无法加载的组合。 */
	public void validateMaximum(int limit) {
		categories.forEach((role, curves) -> checkLevels(role.name(), curves, limit));
		entities.forEach((id, rows) -> rows.forEach(row -> {
			if (row.tl != null && row.tl > limit) throw invalid(id + " 固定 TL 超出上限 " + limit);
			checkLevels(id, row.curves, limit);
		}));
	}

	private static void checkLevels(String owner, Map<Attribute, Curve> curves, int limit) {
		curves.forEach((attr, curve) -> {
			for (int level : curve.points.keySet()) if (level > limit) throw invalid(owner + " " + attr + " TL" + level + " 超出上限 " + limit);
			if (curve.segments != null) {
				try {
					curve.segments.validate(limit, attr == Attribute.HEALTH ? 0.01D : 0.0D);
				} catch (IllegalArgumentException e) {
					throw invalid(owner + " " + attr + " " + e.getMessage());
				}
			}
		});
	}

	private static Map<Attribute, Curve> parseCurves(Map<?, ?> input, Map<?, ?> segments, int maximum) {
		if (input == null) throw invalid("需要对象形式的成长表");
		var curves = new EnumMap<Attribute, Curve>(Attribute.class);
		input.forEach((name, points) -> {
			var attr = parseEnum(Attribute.class, name);
			if (!(points instanceof Map<?, ?> table)) throw invalid("成长表应以 TL 为键：" + name);
			var values = new HashMap<Integer, Double>();
			table.forEach((tl, value) -> values.put(integer(tl, 0, maximum), amount(attr, value, false)));
			if (!values.isEmpty()) curves.put(attr, new Curve(Map.copyOf(values), null));
		});
		segments.forEach((name, list) -> {
			var attr = parseEnum(Attribute.class, name);
			var curve = new Curve(Map.of(), LevelSegments.parse(list, maximum, attr == Attribute.HEALTH ? 0.01D : 0.0D));
			curves.merge(attr, curve, Curve::merge);
		});
		return Map.copyOf(curves);
	}

	private static double amount(Attribute attr, Object input, boolean absolute) {
		if (!(input instanceof Number number) || !Double.isFinite(number.doubleValue())) throw invalid("属性必须为有限数值：" + attr);
		double value = number.doubleValue();
		double minimum = attr == Attribute.HEALTH ? (absolute ? 1.0D : 0.01D) : 0.0D;
		if (value < minimum || value > (absolute && attr == Attribute.HEALTH ? 1_000_000_000.0D : 1_000_000.0D)) throw invalid("属性超出可用范围：" + attr + " = " + value);
		return value;
	}

	private static int integer(Object value, int min, int max) {
		double n;
		try {
			n = value instanceof Number number ? number.doubleValue() : Integer.parseInt(String.valueOf(value));
		} catch (NumberFormatException error) {
			throw invalid("需要整数：" + value);
		}
		if (n < min || n > max || n != (int) n) throw invalid("整数必须在 " + min + "～" + max + "：" + value);
		return (int) n;
	}

	private static Integer optionalInt(Map<?, ?> input, String key, int min, int max) {
		return input.containsKey(key) ? integer(input.get(key), min, max) : null;
	}

	private static Map<?, ?> optionalMap(Map<?, ?> input, String key) {
		if (!input.containsKey(key)) return Map.of();
		if (input.get(key) instanceof Map<?, ?> nested) return nested;
		throw invalid("字段应为对象：" + key);
	}

	private static void knownKeys(Map<?, ?> input, Set<String> keys) {
		if (input == null) throw invalid("需要规则对象");
		for (Object key : input.keySet()) if (!keys.contains(key)) throw invalid("未知字段：" + key);
	}

	private static String resourceId(Object input) {
		if (!(input instanceof String s) || !ID.matcher(s).matches()) throw invalid("需要完整的命名空间 ID：" + input);
		return s;
	}

	private static String source(Object input) {
		String value = String.valueOf(input).toLowerCase(Locale.ROOT);
		if (!value.matches("[a-z_]+")) throw invalid("生成来源格式无效：" + input);
		return value;
	}

	private static <T extends Enum<T>> T parseEnum(Class<T> type, Object value) {
		try {
			return Enum.valueOf(type, String.valueOf(value).toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException error) {
			throw invalid("未知" + type.getSimpleName() + "：" + value);
		}
	}

	private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
