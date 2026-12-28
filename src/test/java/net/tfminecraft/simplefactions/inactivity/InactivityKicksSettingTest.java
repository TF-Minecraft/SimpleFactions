package net.tfminecraft.simplefactions.inactivity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.loaders.ConfigLoader;

class InactivityKicksSettingTest {
	@TempDir
	Path dir;

	private boolean previousInactivityKicksEnabled;
	private String previousWorldName;

	@BeforeEach
	void setUp() {
		previousInactivityKicksEnabled = Cache.inactivityKicksEnabled;
		previousWorldName = Cache.worldName;
	}

	@AfterEach
	void tearDown() {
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
	void malformedNonBooleanLogsWarningAndStaysEnabled() throws Exception {
		Cache.inactivityKicksEnabled = false;
		Server server = mock(Server.class);
		Logger logger = mock(Logger.class);
		try (var bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getServer).thenReturn(server);
			bukkit.when(Bukkit::getLogger).thenReturn(logger);
			loadConfig("world-name: TFMC_Map\nenable-inactivity-kicks: \"false\"\n");
		}
		assertTrue(Cache.inactivityKicksEnabled);
		verify(logger).warning(contains("enable-inactivity-kicks must be a boolean"));
	}
}
