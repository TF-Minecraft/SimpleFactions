package net.tfminecraft.simplefactions.messages;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** A server's own {@code messages.yml}. Close it to go back to the texts in the jar. */
public final class OwnTexts implements AutoCloseable {
	public static final String RENAMED = "Renamed";

	private final Plugin plugin = mock(Plugin.class);
	private final Path file;

	public OwnTexts(Path folder, String yaml) {
		when(plugin.getName()).thenReturn("SimpleFactions");
		when(plugin.getDataFolder()).thenReturn(folder.toFile());
		when(plugin.getLogger()).thenReturn(Logger.getLogger("OwnTexts"));
		when(plugin.getResource("messages.yml")).thenAnswer(call -> OwnTexts.class.getResourceAsStream("/messages.yml"));
		file = folder.resolve("messages.yml");
		write(yaml);
	}

	/** Every menu title, item name, line of lore and button says the same. */
	public static OwnTexts renamedMenus(Path folder) {
		YamlConfiguration renamed = new YamlConfiguration();
		YamlConfiguration shipped = shipped();
		for (String key : shipped.getKeys(true)) {
			if (key.startsWith("menu.") && shipped.isString(key) && !key.matches(".*\\.(type|text|sound)")) {
				renamed.set(key, RENAMED);
			}
		}
		return new OwnTexts(folder, renamed.saveToString());
	}

	public static YamlConfiguration shipped() {
		return YamlConfiguration.loadConfiguration(new InputStreamReader(
				OwnTexts.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
	}

	public void write(String yaml) {
		try {
			Files.writeString(file, yaml);
		} catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		Texts.load(plugin);
	}

	@Override
	public void close() {
		Texts.unload();
	}
}
