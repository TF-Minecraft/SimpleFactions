package net.tfminecraft.simplefactions.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.api.GatewayClient;
import net.tfminecraft.simplefactions.loaders.ConfigLoader;
import net.tfminecraft.simplefactions.map.ProvinceGrid;
import net.tfminecraft.simplefactions.map.fertility.FertilityProvinceResolver;
import net.tfminecraft.simplefactions.war.history.WarHistory;

class MapUploadSettingTest {
	@TempDir
	Path dir;

	private SimpleFactions previousPlugin;
	private boolean previousMapEnabled;
	private boolean previousMapUploadEnabled;
	private boolean previousProvincesEnabled;
	private boolean previousChronicleEnabled;
	private boolean previousWarHistoryEnabled;
	private boolean previousWarActionsEnabled;
	private String previousWorldName;
	private String previousMapRef;

	@BeforeEach
	void setUp() {
		previousPlugin = SimpleFactions.plugin;
		previousMapEnabled = Cache.mapEnabled;
		previousMapUploadEnabled = Cache.mapUploadEnabled;
		previousProvincesEnabled = Cache.provincesEnabled;
		previousChronicleEnabled = Cache.chronicleEnabled;
		previousWarHistoryEnabled = Cache.warHistoryEnabled;
		previousWarActionsEnabled = Cache.warActionsEnabled;
		previousWorldName = Cache.worldName;
		previousMapRef = Cache.mapRef;
		SimpleFactions.plugin = null;
	}

	@AfterEach
	void tearDown() {
		SimpleFactions.plugin = previousPlugin;
		Cache.mapEnabled = previousMapEnabled;
		Cache.mapUploadEnabled = previousMapUploadEnabled;
		Cache.provincesEnabled = previousProvincesEnabled;
		Cache.chronicleEnabled = previousChronicleEnabled;
		Cache.warHistoryEnabled = previousWarHistoryEnabled;
		Cache.warActionsEnabled = previousWarActionsEnabled;
		Cache.worldName = previousWorldName;
		Cache.mapRef = previousMapRef;
	}

	private void loadConfig(String yaml) throws Exception {
		Path file = dir.resolve("config.yml");
		Files.writeString(file, yaml);
		new ConfigLoader().loadConfig(file.toFile());
	}

	@Test
	void missingKeyBehavesExactlyLikeTodayWhenMapIsEnabled() throws Exception {
		loadConfig("""
				world-name: TFMC_Map
				enable-provinces: true
				enable-map: true
				enable-chronicle: true
				map-reference: main
				""");

		assertTrue(Cache.provincesEnabled);
		assertTrue(Cache.mapEnabled);
		assertTrue(Cache.mapUploadEnabled);
		assertTrue(FertilityProvinceResolver.isActive());

		try (var gateway = mockStatic(GatewayClient.class)) {
			gateway.when(() -> GatewayClient.request(eq("POST"), endsWith("/data/upload/coalitions"), anyString()))
					.thenReturn(GatewayClient.Result.success("{}"));
			gateway.when(() -> GatewayClient.request(eq("GET"), endsWith("/api/regenerate/queued"), nullable(String.class)))
					.thenReturn(GatewayClient.Result.success("{}"));
			gateway.when(() -> GatewayClient.request(eq("GET"), eq("/generator/banner"), eq(null)))
					.thenReturn(GatewayClient.Result.success("[\"WHITE.BASE\"]"));

			assertTrue(RestServer.sendJson("coalitions", "{\"coalitions\":[]}"));
			RestServer.commenceRegen("queued");
			assertEquals(List.of("WHITE.BASE"), RestServer.fetchBannerList());

			gateway.verify(() -> GatewayClient.request(eq("POST"), eq("/main/data/upload/coalitions"), eq("{\"coalitions\":[]}")));
			gateway.verify(() -> GatewayClient.request(eq("GET"), endsWith("/api/regenerate/queued"), eq(null)));
			gateway.verify(() -> GatewayClient.request(eq("GET"), eq("/generator/banner"), eq(null)));
		}
	}

	@Test
	void explicitTrueEnablesUploadsAndMapFeatures() throws Exception {
		loadConfig("""
				world-name: TFMC_Map
				enable-provinces: true
				enable-map: true
				enable-map-upload: true
				map-reference: main
				""");

		assertTrue(Cache.mapEnabled);
		assertTrue(Cache.mapUploadEnabled);
		assertTrue(FertilityProvinceResolver.isActive());

		try (var gateway = mockStatic(GatewayClient.class)) {
			gateway.when(() -> GatewayClient.request(eq("POST"), endsWith("/data/upload/coalitions"), anyString()))
					.thenReturn(GatewayClient.Result.success("{}"));
			assertTrue(RestServer.sendJson("coalitions", "{\"coalitions\":[]}"));
		}
	}

	@Test
	void explicitFalseStopsUploadsWhileKeepingLocalMapFeaturesActive() throws Exception {
		loadConfig("""
				world-name: TFMC_S2
				enable-provinces: true
				enable-map: true
				enable-map-upload: false
				enable-chronicle: false
				map-reference: tutorial
				""");

		assertTrue(Cache.provincesEnabled);
		assertTrue(Cache.mapEnabled);
		assertFalse(Cache.mapUploadEnabled);
		assertTrue(FertilityProvinceResolver.isActive());
		assertFalse(WarHistory.isRecording());

		// Local province lookup still works via ProvinceGrid.
		SimpleFactions plugin = mock(SimpleFactions.class);
		ProvinceGrid grid = mock(ProvinceGrid.class);
		when(grid.getAt(120, 240)).thenReturn(7);
		when(plugin.getProvinceGrid()).thenReturn(grid);
		SimpleFactions.plugin = plugin;

		World world = mock(World.class);
		when(world.getName()).thenReturn("TFMC_S2");
		Player player = mock(Player.class);
		when(player.getLocation()).thenReturn(new Location(world, 120.5, 64.0, 240.5));
		assertEquals(7, RestServer.getProvince(player));

		// Uploads, regen, and banner fetches send zero requests.
		Path uploadFile = Files.writeString(dir.resolve("regions.json"), "{}");
		try (var gateway = mockStatic(GatewayClient.class)) {
			assertFalse(RestServer.sendJson("coalitions", "{\"coalitions\":[]}"));
			assertFalse(RestServer.send("regions", uploadFile.toFile()));
			RestServer.upload("regions", uploadFile.toFile());
			RestServer.commenceRegen("queued");
			RestServer.commenceRegen("trade");
			RestServer.commenceRegen("fullregen");
			assertNull(RestServer.fetchBannerList());

			gateway.verify(() -> GatewayClient.request(anyString(), anyString(), nullable(String.class)), never());
		}
	}

	@Test
	void malformedNonBooleanValueFailsClosed() throws Exception {
		Server server = mock(Server.class);
		Logger logger = mock(Logger.class);
		try (var bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getServer).thenReturn(server);
			bukkit.when(Bukkit::getLogger).thenReturn(logger);
			loadConfig("""
					world-name: TFMC_S2
					enable-provinces: true
					enable-map: true
					enable-map-upload: "false"
					""");
		}

		assertTrue(Cache.mapEnabled);
		assertFalse(Cache.mapUploadEnabled);
	}

	@Test
	void deferredReloadStagesUploadFlagUntilCommitOrAbort() {
		Cache.mapUploadEnabled = false;
		Cache.beginMapUploadReload();
		Cache.setMapUploadEnabled(true);
		assertFalse(Cache.mapUploadEnabled, "must not publish before commit");
		Cache.abortMapUploadReload();
		assertFalse(Cache.mapUploadEnabled, "abort keeps previous value");

		Cache.beginMapUploadReload();
		Cache.setMapUploadEnabled(true);
		assertFalse(Cache.mapUploadEnabled);
		Cache.commitMapUploadReload();
		assertTrue(Cache.mapUploadEnabled, "commit publishes staged value");
	}

	@Test
	void mapDisabledOrProvincesDisabledStopsMapUploadsWhilePreservingMissingKeyBannerBehavior() throws Exception {
		loadConfig("""
				enable-provinces: true
				enable-map: false
				""");
		assertFalse(Cache.mapEnabled);
		assertTrue(Cache.mapUploadEnabled);
		assertFalse(FertilityProvinceResolver.isActive());

		try (var gateway = mockStatic(GatewayClient.class)) {
			assertFalse(RestServer.sendJson("coalitions", "{\"coalitions\":[]}"));
			RestServer.commenceRegen("queued");
			gateway.verify(() -> GatewayClient.request(anyString(), anyString(), nullable(String.class)), never());
		}

		loadConfig("""
				enable-provinces: false
				enable-map: true
				enable-map-upload: true
				""");
		assertFalse(Cache.provincesEnabled);
		assertFalse(Cache.mapEnabled);
		assertFalse(FertilityProvinceResolver.isActive());
	}
}
