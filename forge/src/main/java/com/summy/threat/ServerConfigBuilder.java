package com.summy.threat;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** 用已注册的目录路径生成 Forge 翻译键；配置值仍由 Forge 校验。 */
final class ServerConfigBuilder extends ForgeConfigSpec.Builder {
	private final List<String> directory = new ArrayList<>();

	@Override
	public ForgeConfigSpec.Builder push(String path) {
		for (String segment : path.split("\\.")) {
			// 多级分组也要逐级注册，否则 Configured 的中间目录没有翻译。
			translation(labelKey(segment));
			super.push(List.of(segment));
			directory.add(segment);
		}
		return this;
	}

	@Override
	public ForgeConfigSpec.Builder pop(int count) {
		super.pop(count);
		directory.subList(directory.size() - count, directory.size()).clear();
		return this;
	}

	@Override
	public <T> ForgeConfigSpec.ConfigValue<T> define(String key, T value) {
		translation(labelKey(key));
		return super.define(key, value);
	}

	@Override
	public ForgeConfigSpec.BooleanValue define(String key, boolean value) {
		translation(labelKey(key));
		return super.define(key, value);
	}

	@Override
	public <V extends Enum<V>> ForgeConfigSpec.EnumValue<V> defineEnum(String key, V value) {
		translation(labelKey(key));
		return super.defineEnum(key, value);
	}

	@Override
	public ForgeConfigSpec.IntValue defineInRange(String key, int value, int min, int max) {
		translation(labelKey(key));
		return super.defineInRange(key, value, min, max);
	}

	@Override
	public ForgeConfigSpec.DoubleValue defineInRange(String key, double value, double min, double max) {
		translation(labelKey(key));
		return super.defineInRange(key, value, min, max);
	}

	@Override
	public <T> ForgeConfigSpec.ConfigValue<List<? extends T>> defineListAllowEmpty(
			String key, List<? extends T> value, Predicate<Object> validator) {
		translation(labelKey(key));
		return super.defineListAllowEmpty(key, value, validator);
	}

	private String labelKey(String key) {
		String prefix = directory.isEmpty() ? "" : String.join(".", directory) + ".";
		return "summy_threat.configuration." + prefix + key;
	}
}
