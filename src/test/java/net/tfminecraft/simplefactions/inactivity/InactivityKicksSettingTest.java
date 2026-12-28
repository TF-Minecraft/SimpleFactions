package net.tfminecraft.simplefactions.inactivity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.ConfigLoader;

class InactivityKicksSettingTest {
	@TempDir
	Path dir;

	private SimpleFactions previousPlugin;
	private boolean previousInactivityKicksEnabled;
	private String previousWorldName;

	@BeforeEach
	void setUp() {
		previousPlugin = SimpleFactions.plugin;
		previousInactivityKicksEnabled = Cache.inactivityKicksEnabled;
		previousWorldName = Cache.worldName;
	}

	@AfterEach
	void tearDown() {
		SimpleFactions.plugin = previousPlugin;
		Cache.inactivityKicksEnabled = previousInactivityKicksEnabled;
		Cache.worldName = previousWorldName;
	}

	private void loadConfig(String yaml) throws Exception {
		Path file = dir.resolve("config.yml");
		Files.writeString(file, yaml);
		new ConfigLoader().loadConfig(file.toFile());
	}

	@Test
	void missingKeyDefaultsToTrue() throws Exception {
		Cache.inactivityKicksEnabled = false;
		loadConfig("");
		assertTrue(Cache.inactivityKicksEnabled);

		Cache.inactivityKicksEnabled = false;
		loadConfig("world-name: TFMC_Map\n");
		assertTrue(Cache.inactivityKicksEnabled);
	}

	@Test
	void explicitTrueAndFalseAreRespected() throws Exception {
		loadConfig("world-name: TFMC_S2\nenable-inactivity-kicks: false\n");
		assertFalse(Cache.inactivityKicksEnabled);

		loadConfig("world-name: TFMC_Map\nenable-inactivity-kicks: true\n");
		assertTrue(Cache.inactivityKicksEnabled);
	}

	@Test
	void malformedNonBooleanIsRejectedWithoutEnablingKicks() throws Exception {
		for (String raw : new String[] {"\"false\"", "null", "~", ""}) {
			Cache.inactivityKicksEnabled = false;
			assertThrows(IllegalStateException.class, () ->
					loadConfig("world-name: TFMC_S2\nenable-inactivity-kicks: " + raw + "\n"));
			assertFalse(Cache.inactivityKicksEnabled);
		}
	}

	@Test
	void failedReloadRestoresPreviousInactivityKicksFlag() {
		Cache.inactivityKicksEnabled = false;
		SimpleFactions plugin = mock(SimpleFactions.class);
		doAnswer(inv -> {
			Cache.inactivityKicksEnabled = true;
			throw new IllegalStateException("broken war.yml");
		}).when(plugin).loadConfigs();
		SimpleFactions.plugin = plugin;

		assertThrows(IllegalStateException.class, SimpleFactions::reloadConfigs);
		assertFalse(Cache.inactivityKicksEnabled);
	}
}
