package com.summy.threat.api;

import com.summy.threat.Config;
import com.summy.threat.ServerConfigLayout;
import com.summy.threat.api.event.ThreatConfigChangedEvent;
import com.summy.threat.SummyThreat;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** ST 全部 SERVER 配置的类型化读写接口。只允许服务端脚本调用写方法。 */
public final class ThreatConfigApi {
	private static final Map<String, Key> KEYS = new LinkedHashMap<>();
	private static final Map<String, List<String>> GROUPS = new LinkedHashMap<>();
	private static final ThreadLocal<Boolean> EVENT_WRITE = ThreadLocal.withInitial(() -> false);
	private static Map<String, ?> lastPublished = Map.of();
	// 旧脚本仍能查询，已不属于可配置的 Forge 规范。
	private static final Map<String, String> FIXED_MODES = Map.of(
			"generation.multiplayer.normal_pcf_mode", "weighted",
			"generation.multiplayer.boss_anchor", "highest");

	private record Key(String path, ForgeConfigSpec.ConfigValue<?> value,
			ForgeConfigSpec.ValueSpec spec, String type) {
	}

	static {
		scan(Config.SPEC.getSpec());
	}

	private ThreatConfigApi() {
	}

	public static List<String> groups() {
		return List.copyOf(GROUPS.keySet());
	}

	public static List<String> keys(String group) {
		if ("directional_skill_hostility".equals(group)) {
			return List.of(group);
		}
		if (group != null) {
			String prefix = group + ".";
			var canonical = KEYS.keySet().stream().filter(path -> path.startsWith(prefix)).toList();
			if (!canonical.isEmpty()) {
				return canonical;
			}
			String legacy = ServerConfigLayout.legacyGroupPrefix(group);
			String legacyPrefix = legacy + ".";
			var aliases = KEYS.keySet().stream().map(ServerConfigLayout::legacyPath)
					.filter(path -> path.startsWith(legacyPrefix))
					.map(path -> group + path.substring(legacy.length())).toList();
			if (!aliases.isEmpty()) {
				return aliases;
			}
		}
		throw new IllegalArgumentException("未知配置分组：" + group);
	}

	public static String type(String path) {
		return FIXED_MODES.containsKey(canonicalPath(path)) ? "string" : require(path).type();
	}

	public static Object get(String path) {
		String fixed = FIXED_MODES.get(canonicalPath(path));
		return fixed != null ? fixed : jsValue(readValue(require(path).value()));
	}

	public static Object defaultValue(String path) {
		String fixed = FIXED_MODES.get(canonicalPath(path));
		return fixed != null ? fixed : jsValue(require(path).value().getDefault());
	}

	/** 当前全部配置值快照，供重载事件与调试展示。 */
	public static Map<String, Object> snapshot() {
		Map<String, Object> out = new LinkedHashMap<>();
		KEYS.forEach((path, key) -> out.put(path, jsValue(readValue(key.value()))));
		return out;
	}

	public static boolean isLoaded() {
		return Config.SPEC.isLoaded();
	}

	public static Object set(String path, Object value) {
		return setMany(Map.of(path, value)).get(path);
	}

	/** 先验证全部键，再统一写入；不会产生部分写入。返回 newValues。 */
	public static Map<String, Object> setMany(Map<String, ?> values) {
		if (!Config.SPEC.isLoaded()) {
			throw new IllegalStateException("SERVER 配置尚未加载；请在 ServerEvents.loaded 后写配置");
		}
		var server = ServerLifecycleHooks.getCurrentServer();
		if (server != null && !server.isSameThread()) {
			throw new IllegalStateException("配置写入必须在服务端线程执行");
		}
		if (EVENT_WRITE.get()) {
			throw new IllegalStateException("禁止在 SummyThreatEvents.config.changed 内递归写配置");
		}
		Map<String, Key> requested = new LinkedHashMap<>();
		Map<String, Map.Entry<String, ?>> winners = new LinkedHashMap<>();
		for (Map.Entry<String, ?> entry : values.entrySet()) {
			String path = entry.getKey();
			String canonical = canonicalPath(path);
			if (FIXED_MODES.containsKey(canonical)) {
				throw new IllegalArgumentException("配置为只读兼容项：" + canonical);
			}
			Key key = require(path);
			requested.put(path, key);
			// 新、上一版、最旧路径同时传入时，按与 TOML 一致的顺序选值。
			winners.merge(key.path(), entry, (first, next) ->
					ServerConfigLayout.pathPriority(next.getKey().trim())
							> ServerConfigLayout.pathPriority(first.getKey().trim()) ? next : first);
		}
		Map<String, Parsed> parsed = new LinkedHashMap<>();
		winners.forEach((canonical, entry) -> {
			Key key = requested.get(entry.getKey());
			parsed.put(canonical, new Parsed(key, parse(key, entry.getValue())));
		});
		if (parsed.isEmpty()) {
			return Map.of();
		}
		var max = parsed.get("difficulty.max_tl");
		var global = parsed.get("difficulty.global_tl");
		var mode = parsed.get("difficulty.no_mercy");
		var preset = mode == null ? Config.NO_MERCY.get() : (com.summy.threat.scaling.NoMercy) mode.value();
		com.summy.threat.scaling.ThreatLevelTables.validate(preset.maximum(max == null ? Config.SCALING_MAX_TL.get() : (Integer) max.value()),
				global == null ? Config.SCALING_GLOBAL_TL.get() : (Integer) global.value());
		Map<String, Object> oldValues = new LinkedHashMap<>();
		for (Parsed change : parsed.values()) {
			oldValues.put(change.key().path(), jsValue(change.key().value().get()));
		}
		writeAll(parsed.values(), oldValues, "api");
		Map<String, Object> result = new LinkedHashMap<>();
		requested.forEach((path, key) -> result.put(path, jsValue(parsed.get(key.path()).value())));
		return result;
	}

	public static Object reset(String path) {
		return set(path, defaultValue(path));
	}

	public static void notifyReload(Map<String, ?> currentValues) {
		var server = ServerLifecycleHooks.getCurrentServer();
		if (server != null && !server.isSameThread()) {
			server.execute(() -> notifyReload(snapshot()));
			return;
		}
		publish("reload", Map.of(), currentValues, currentValues);
	}

	public static void resetNotifications() {
		lastPublished = Map.of();
	}

	private static void publish(String source, Map<String, ?> oldValues,
			Map<String, ?> newValues, Map<String, ?> snapshot) {
		if (snapshot.equals(lastPublished)) {
			return;
		}
		lastPublished = Map.copyOf(snapshot);
		var server = ServerLifecycleHooks.getCurrentServer();
		SummyThreat.applyServerConfiguration(server);
		EVENT_WRITE.set(true);
		try {
			MinecraftForge.EVENT_BUS.post(new ThreatConfigChangedEvent(source, oldValues, newValues));
		} finally {
			EVENT_WRITE.remove();
		}
		if (server != null) {
			com.summy.threat.network.ModNetwork.broadcastRegistry(server);
		}
	}

	private static void writeAll(Collection<Parsed> changes, Map<String, Object> oldValues,
			String source) {
		Map<List<String>, Object> updates = new LinkedHashMap<>();
		for (Parsed change : changes) updates.put(change.key().value().getPath(), change.value());
		if (!com.summy.threat.ThreatConfigSession.writeServerBatch(updates)) {
			writeFallback(changes, oldValues);
		}
		Map<String, Object> newValues = new LinkedHashMap<>();
		for (Parsed change : changes) {
			newValues.put(change.key().path(), jsValue(change.key().value().get()));
		}
		publish(source, oldValues, newValues, snapshot());
	}

	private static void writeFallback(Collection<Parsed> changes, Map<String, Object> oldValues) {
		try {
			for (Parsed change : changes) write(change.key().value(), change.value());
			Config.SPEC.save();
		} catch (RuntimeException exception) {
			try {
				rollback(changes, oldValues);
				Config.SPEC.save();
			} catch (RuntimeException rollbackFailure) {
				exception.addSuppressed(rollbackFailure);
			}
			throw new IllegalStateException("配置写入失败：" + exception.getMessage(), exception);
		}
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void write(ForgeConfigSpec.ConfigValue value, Object parsed) {
		value.set(parsed);
	}

	private static void rollback(Collection<Parsed> changes, Map<String, Object> oldValues) {
		for (Parsed change : changes) {
			if (!oldValues.containsKey(change.key().path())) {
				continue;
			}
			Object old = oldValues.get(change.key().path());
			Object raw = parse(change.key(), old);
			write(change.key().value(), raw);
		}
	}

	private static String canonicalPath(String path) {
		return ServerConfigLayout.canonicalPath(path == null ? "" : path.trim());
	}

	private static Key require(String path) {
		Key key = KEYS.get(canonicalPath(path));
		if (key == null) {
			throw new IllegalArgumentException("未知配置键：" + path);
		}
		return key;
	}

	private static Object parse(Key key, Object input) {
		Object parsed = switch (key.type()) {
			case "boolean" -> parseBoolean(input);
			case "integer" -> parseInteger(input);
			case "double" -> parseDouble(input);
			case "string" -> Objects.toString(input, "");
			case "enum" -> parseEnum(key.value().getDefault(), input);
			case "list" -> parseList(input);
			default -> throw new IllegalArgumentException("不支持的配置类型：" + key.type());
		};
		if (!key.spec().test(parsed)) {
			throw new IllegalArgumentException(key.path() + " 不在声明范围或类型不匹配：" + input);
		}
		return parsed;
	}

	private static Boolean parseBoolean(Object value) {
		if (value instanceof Boolean bool) {
			return bool;
		}
		String text = Objects.toString(value, "").trim().toLowerCase(Locale.ROOT);
		if ("true".equals(text)) {
			return true;
		}
		if ("false".equals(text)) {
			return false;
		}
		throw new IllegalArgumentException("需要 boolean：" + value);
	}

	private static Integer parseInteger(Object value) {
		if (value instanceof Number number && number.doubleValue() == number.intValue()) {
			return number.intValue();
		}
		try {
			return Integer.parseInt(Objects.toString(value).trim());
		} catch (NumberFormatException exception) {
			throw new IllegalArgumentException("需要整数：" + value);
		}
	}

	private static Double parseDouble(Object value) {
		double parsed;
		if (value instanceof Number number) {
			parsed = number.doubleValue();
		} else {
			try {
				parsed = Double.parseDouble(Objects.toString(value).trim());
			} catch (NumberFormatException exception) {
				throw new IllegalArgumentException("需要数值：" + value);
			}
		}
		if (!Double.isFinite(parsed)) {
			throw new IllegalArgumentException("需要有限数值：" + value);
		}
		return parsed;
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static Object parseEnum(Object defaultValue, Object input) {
		if (!(defaultValue instanceof Enum enumValue)) {
			throw new IllegalArgumentException("枚举默认值异常");
		}
		String expected = Objects.toString(input, "").trim();
		for (Object candidate : enumValue.getDeclaringClass().getEnumConstants()) {
			if (((Enum) candidate).name().equalsIgnoreCase(expected)) {
				return candidate;
			}
		}
		throw new IllegalArgumentException("未知枚举值：" + input);
	}

	private static List<String> parseList(Object input) {
		if (input instanceof Collection<?> collection) {
			List<String> out = new ArrayList<>();
			for (Object element : collection) {
				out.add(Objects.toString(element));
			}
			return out;
		}
		if (input != null && input.getClass().isArray()) {
			int length = java.lang.reflect.Array.getLength(input);
			List<String> out = new ArrayList<>(length);
			for (int i = 0; i < length; i++) {
				out.add(Objects.toString(java.lang.reflect.Array.get(input, i)));
			}
			return out;
		}
		throw new IllegalArgumentException("需要字符串列表：" + input);
	}

	private static Object jsValue(Object value) {
		if (value instanceof Enum<?> enumValue) {
			return enumValue.name().toLowerCase(Locale.ROOT);
		}
		if (value instanceof List<?> list) {
			return List.copyOf(list);
		}
		return value;
	}

	private static void scan(UnmodifiableConfig spec) {
		// 直接沿完整规范的顺序扫描，包含由记录和帮助方法注册的技能子表。
		scan(spec, List.of());
	}

	private static void scan(UnmodifiableConfig spec, List<String> parent) {
		for (var entry : spec.valueMap().entrySet()) {
			var segments = new ArrayList<>(parent);
			segments.add(entry.getKey());
			if (entry.getValue() instanceof UnmodifiableConfig child) {
				scan(child, segments);
			} else if (entry.getValue() instanceof ForgeConfigSpec.ValueSpec valueSpec) {
				ForgeConfigSpec.ConfigValue<?> value = Config.SPEC.getValues().get(segments);
				String path = String.join(".", segments);
				String group = segments.get(0);
				KEYS.put(path, new Key(path, value, valueSpec, typeOf(value.getDefault())));
				GROUPS.computeIfAbsent(group, ignored -> new ArrayList<>()).add(path);
			}
		}
	}

	private static String typeOf(Object value) {
		if (value instanceof Boolean) {
			return "boolean";
		}
		if (value instanceof Integer || value instanceof Long) {
			return "integer";
		}
		if (value instanceof Number) {
			return "double";
		}
		if (value instanceof Enum<?>) {
			return "enum";
		}
		if (value instanceof List<?>) {
			return "list";
		}
		return "string";
	}

	private static Object readValue(ForgeConfigSpec.ConfigValue<?> value) {
		return Config.SPEC.isLoaded() ? value.get() : value.getDefault();
	}

	private record Parsed(Key key, Object value) {
	}
}
