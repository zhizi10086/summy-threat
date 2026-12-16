package com.summy.threat;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigTracker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 内置配置页使用的草稿基线，区分新世界模板、当前存档和远程同步值。 */
public final class ThreatConfigSession {
	public enum Scope { TEMPLATE, WORLD, REMOTE, UNAVAILABLE }

	private final Scope scope;
	private final ServerConfigFile.OrderedFile world;
	private final Map<List<String>, Object> values = new LinkedHashMap<>();

	private ThreatConfigSession(Scope scope, ServerConfigFile.OrderedFile world, UnmodifiableConfig source) {
		this.scope = scope;
		this.world = world;
		readValues(Config.SPEC.getValues(), List.of(), source);
	}

	public static ThreatConfigSession open(Scope scope) {
		return switch (scope) {
			case TEMPLATE -> {
				try {
					var template = new ServerConfigFile.OrderedFile(ServerConfigFile.templatePath());
					template.readTemplate();
					yield new ThreatConfigSession(scope, null, template);
				} catch (RuntimeException failure) {
					SummyThreat.LOGGER.warn("无法读取 ST 新世界配置模板", failure);
					yield new ThreatConfigSession(Scope.UNAVAILABLE, null, null);
				}
			}
			case WORLD -> {
				var file = activeWorld();
				yield file == null ? new ThreatConfigSession(Scope.UNAVAILABLE, null, null)
						: new ThreatConfigSession(scope, file, file);
			}
			case REMOTE -> Config.SPEC.isLoaded()
					? new ThreatConfigSession(scope, null, null)
					: new ThreatConfigSession(Scope.UNAVAILABLE, null, null);
			case UNAVAILABLE -> new ThreatConfigSession(scope, null, null);
		};
	}

	static ServerConfigFile.OrderedFile activeWorld() {
		var config = ConfigTracker.INSTANCE.fileMap().get(ServerConfigFile.NAME);
		return config != null && config.getConfigData() instanceof ServerConfigFile.OrderedFile file ? file : null;
	}

	/** API 已逐键校验；一次替换文件并清除 Forge 旧值缓存，变更事件仍由 API 发布。 */
	public static boolean writeServerBatch(Map<List<String>, Object> updates) {
		var file = activeWorld();
		if (file == null) return false;
		if (file.writeUpdates(updates)) Config.SPEC.afterReload();
		return true;
	}

	private void readValues(UnmodifiableConfig group, List<String> parent, UnmodifiableConfig source) {
		group.valueMap().forEach((key, child) -> {
			var path = new ArrayList<>(parent);
			path.add(key);
			if (child instanceof UnmodifiableConfig nested) {
				readValues(nested, path, source);
			} else if (child instanceof ForgeConfigSpec.ConfigValue<?> value) {
				ForgeConfigSpec.ValueSpec spec = Config.SPEC.getSpec().get(path);
				Object fallback = spec.getDefault();
				Object current = source != null ? source.getRaw(path)
						: scope == Scope.REMOTE ? value.get() : fallback;
				if (source != null && current instanceof String && fallback instanceof Enum<?> option) {
					current = source.getEnum(path, option.getDeclaringClass());
				}
				if (fallback instanceof Double && current instanceof Number number) current = number.doubleValue();
				values.put(List.copyOf(path), current instanceof List<?> list ? List.copyOf(list) : current);
			}
		});
	}

	public Scope scope() {
		return scope;
	}

	public Object current(List<String> path) {
		return values.get(path);
	}

	public void apply(Map<List<String>, Object> updates) {
		updates.forEach((path, value) -> {
			ForgeConfigSpec.ValueSpec spec = Config.SPEC.getSpec().get(path);
			if (spec == null || value == null || !spec.test(value)) {
				throw new IllegalArgumentException(String.join(".", path));
			}
		});
		switch (scope) {
			case TEMPLATE -> {
				// 重新读模板，保留编辑期间其他工具修改的键。
				var template = new ServerConfigFile.OrderedFile(ServerConfigFile.templatePath());
				template.readTemplate();
				template.applyEdits(updates);
			}
			case WORLD -> {
				if (world != activeWorld()) throw new IllegalStateException("ST 当前世界配置已卸载");
				world.applyEdits(updates);
			}
			default -> throw new IllegalStateException("ST 当前配置不可编辑");
		}
		values.putAll(updates);
	}
}
