package com.summy.threat;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.EnumGetMethod;
import com.summy.threat.scaling.NoMercy;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.FileWatcher;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.core.utils.CommentedConfigWrapper;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlWriter;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ConfigFileTypeHandler;
import net.minecraftforge.fml.config.IConfigEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** 仅给 ST 的 SERVER 配置接入迁移；仍由 Forge 管理装载、同步和卸载。 */
final class ServerConfigFile extends ModConfig {
	static final String NAME = SummyThreat.MOD_ID + "-server.toml";
	private final ConfigFileTypeHandler handler;

	ServerConfigFile(ModContainer container) {
		super(Type.SERVER, Config.SPEC, container, NAME);
		handler = new ConfigFileTypeHandler() {
			@Override
			public Function<ModConfig, CommentedFileConfig> reader(Path directory) {
				return modConfig -> open(directory.resolve(modConfig.getFileName()), container);
			}
		};
	}

	static Path templatePath() {
		return FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()).resolve(NAME);
	}

	@Override
	public ConfigFileTypeHandler getHandler() {
		return handler;
	}

	private CommentedFileConfig open(Path path, ModContainer container) {
		// 监听与 Forge 的卸载使用相同的路径写法。
		path = path.toAbsolutePath();
		var file = new OrderedFile(path, edited -> publishReload(container, edited));
		try {
			Files.createDirectories(path.getParent());
			if (Files.notExists(path)) {
				Path template = templatePath();
				if (Files.exists(template)) {
					Files.copy(template, path);
				}
			}
			file.load();
			FileWatcher.defaultInstance().setWatch(path, () -> {
				try {
					if (getConfigData() == file && file.reload()) {
						publishReload(container, file);
					}
				} catch (ParsingException | UncheckedIOException | IllegalArgumentException e) {
					SummyThreat.LOGGER.warn("[Summy Threat] 未能重载 {}，继续使用上一次有效配置", file.getNioPath(), e);
				}
			});
			return file;
		} catch (IOException e) {
			throw new UncheckedIOException("无法加载 ST 服务端配置：" + path, e);
		}
	}

	private void publishReload(ModContainer container, OrderedFile file) {
		if (getConfigData() == file) {
			Config.SPEC.afterReload();
			container.dispatchConfigEvent(IConfigEvent.reloading(this));
		}
	}

	static final class OrderedFile extends CommentedConfigWrapper<CommentedConfig> implements CommentedFileConfig {
		private final Path path;
		private final Consumer<OrderedFile> onBulkEdit;
		private String lastWritten;

		OrderedFile(Path path) {
			this(path, file -> {});
		}

		OrderedFile(Path path, Consumer<OrderedFile> onBulkEdit) {
			super(newConfig());
			this.path = path;
			this.onBulkEdit = onBulkEdit;
		}

		private static CommentedConfig newConfig() {
			return TomlFormat.instance().createConfig(LinkedHashMap::new);
		}

		@Override
		public synchronized void load() {
			reload();
		}

		synchronized boolean reload() {
			return load(true);
		}

		synchronized void readTemplate() {
			load(false);
		}

		private static int effectiveMaximum(UnmodifiableConfig values) {
			var preset = values.getEnum("difficulty.no_mercy", NoMercy.class, EnumGetMethod.NAME_IGNORECASE);
			return preset.maximum(values.get("difficulty.max_tl"));
		}

		private void validateLevels(CommentedConfig edited) {
			int maximum = effectiveMaximum(edited);
			com.summy.threat.scaling.ThreatLevelTables.validate(maximum, edited.get("difficulty.global_tl"));
			if (lastWritten != null && maximum != effectiveMaximum(config) && this == ThreatConfigSession.activeWorld()) {
				com.summy.threat.scaling.ScriptedThreatRules.active().validateMaximum(maximum);
			}
		}

		private boolean load(boolean writeCorrections) {
			try {
				boolean exists = Files.exists(path);
				String source = exists ? Files.readString(path) : "";
				if (source.equals(lastWritten)) {
					return false;
				}
				var edited = newConfig();
				TomlFormat.instance().createParser().parse(source, edited, ParsingMode.REPLACE);
				boolean corrected = ServerConfigLayout.normalize(edited, Config.SPEC);
				try {
					validateLevels(edited);
				} catch (IllegalArgumentException error) {
					if (lastWritten != null) throw error;
					SummyThreat.LOGGER.warn("[Summy Threat] {}：{}；首次加载回退到自动 TL", path, error.getMessage());
					edited.set("difficulty.global_tl", -1);
					corrected = true;
				}
				if (corrected && writeCorrections) {
					if (exists && !source.isBlank() && lastWritten == null) {
						// 首次迁移前保留原文件，供管理员核对或回退。
						Path backup = path.resolveSibling(path.getFileName() + ".before-configured-layout.bak");
						if (Files.notExists(backup)) {
							Files.copy(path, backup);
						}
					}
					write(new TomlWriter().writeToString(edited));
				} else {
					lastWritten = source;
				}
				replaceContents(edited);
				return true;
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		/** 按现有格式一次写入整批草稿，写入成功后才更新运行值。 */
		void applyEdits(Map<List<String>, Object> updates) {
			if (writeUpdates(updates)) onBulkEdit.accept(this);
		}

		boolean writeUpdates(Map<List<String>, Object> updates) {
			return editCopy(edited -> updates.forEach((key, value) -> edited.set(key,
					value instanceof Enum<?> option ? option.name() : value)));
		}

		private synchronized boolean editCopy(Consumer<CommentedConfig> update) {
			var edited = newConfig();
			TomlFormat.instance().createParser().parse(new TomlWriter().writeToString(config), edited, ParsingMode.REPLACE);
			update.accept(edited);
			ServerConfigLayout.normalize(edited, Config.SPEC);
			validateLevels(edited);
			String serialized = new TomlWriter().writeToString(edited);
			boolean changed = !serialized.equals(lastWritten);
			if (changed) {
				try {
					write(serialized);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
				replaceContents(edited);
			}
			return changed;
		}

		private void replaceContents(CommentedConfig edited) {
			config.valueMap().clear();
			config.valueMap().putAll(edited.valueMap());
			config.commentMap().clear();
			config.commentMap().putAll(edited.commentMap());
		}

		@Override
		public synchronized <T> T getRaw(List<String> key) {
			return super.getRaw(key);
		}

		@Override
		public synchronized <T> T set(List<String> key, Object value) {
			T previous = super.set(key, value);
			save();
			return previous;
		}

		@Override
		public void putAll(UnmodifiableConfig values) {
			if (editCopy(edited -> edited.putAll(values))) onBulkEdit.accept(this);
		}

		@Override
		public synchronized void save() {
			String serialized = new TomlWriter().writeToString(config);
			if (!serialized.equals(lastWritten)) {
				try {
					write(serialized);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			}
		}

		private void write(String serialized) throws IOException {
			Files.createDirectories(path.getParent());
			// 完整 TOML 写完再替换；监听器和其他读者看不到中途截断的文件。
			Path temporary = Files.createTempFile(path.getParent(), "summy-threat-config-", ".tmp");
			try {
				Files.writeString(temporary, serialized);
				try {
					Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
				}
				lastWritten = serialized;
			} finally {
				Files.deleteIfExists(temporary);
			}
		}

		@Override
		public Path getNioPath() {
			return path;
		}

		@Override
		public File getFile() {
			return path.toFile();
		}

		@Override
		public void close() {
			// 所有读写均为同步操作，不保留文件句柄。
		}
	}
}
