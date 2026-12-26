package net.tfminecraft.simplefactions.rest;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.entity.Player;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.map.ProvinceGrid;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.api.GatewayClient;

public class RestServer {
	private RestServer() {}
	private static final Gson gson = new Gson();
	private static final String REGEN_HASH = "47a4921f7506514aec2d1471b424d8ae";

	private static Logger logger() {
		SimpleFactions plugin = SimpleFactions.getInstance();
		return plugin != null ? plugin.getLogger() : Logger.getLogger(RestServer.class.getName());
	}

	public static List<String> fetchBannerList() {
		if (!Cache.areMapUploadsAllowed()) return null;
		try {
			GatewayClient.Result result = GatewayClient.request("GET", "/generator/banner", null);
			if (!result.ok) {
				logger().warning("fetchBannerList failed: " + result.error);
				return null;
			}

			Type listType = new TypeToken<ArrayList<String>>() {}.getType();
			return gson.fromJson(result.body, listType);
		} catch (Exception e) {
			logger().log(Level.WARNING, "Failed to fetch banner list", e);
			return null;
		}
	}

	public static int getProvince(Player p) {
		if (!Cache.provincesEnabled || !Cache.mapEnabled) return -2;
		org.bukkit.Location location = p.getLocation();
		if (location.getWorld() == null || !location.getWorld().getName().equals(Cache.worldName)) return -2;
		SimpleFactions plugin = SimpleFactions.getInstance();
		if (plugin == null) return -2;
		ProvinceGrid grid = plugin.getProvinceGrid();
		if (grid == null) return -2;
		return grid.getAt(location.getBlockX(), location.getBlockZ());
	}

	public static void upload(String mode, File file) {
		send(mode, file);
	}

	/** Uploads like {@link #upload} and says whether the website took it. */
	public static boolean send(String mode, File file) {
		return post(mode, () -> {
			try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
				return JsonParser.parseReader(reader);
			}
		});
	}

	/** Uploads this exact JSON, rather than whatever a file holds by the time it is read. */
	public static boolean sendJson(String mode, String json) {
		return post(mode, () -> JsonParser.parseString(json));
	}

	private static boolean post(String mode, Callable<JsonElement> source) {
		if (!Cache.mapEnabled || !Cache.areMapUploadsAllowed()) return false;
		if (mode.equals("chronicle") && !Cache.chronicleEnabled) return false;

		try {
			var payload = source.call();

			validate(mode, payload);

			String path = "/" + Cache.mapRef + "/data/upload/" + mode;
			GatewayClient.Result result = GatewayClient.request(
				"POST",
				path,
				payload.toString()
			);

			if (result.ok) {
				logger().info(mode + " data uploaded");
				return true;
			}
			logger().warning("Upload failed for " + mode + ": " + result.error);
		} catch (Exception e) {
			logger().log(Level.WARNING, "Upload failed for " + mode, e);
		}
		return false;
	}

	static void validate(String mode, JsonElement payload) {
		if (mode.equals("nation") && !payload.isJsonObject())
			throw new IllegalStateException("nation upload must be JSON object");

		if ((mode.equals("provinces") || mode.equals("guilds")) && !payload.isJsonArray())
			throw new IllegalStateException(mode + " upload must be JSON array");

		if (mode.equals("map_markers") && !payload.isJsonObject())
			throw new IllegalStateException("map_markers upload must be JSON object");

		if (mode.equals("map_markers")) {
			var obj = payload.getAsJsonObject();
			if (!obj.has("settlements") || !obj.get("settlements").isJsonArray())
				throw new IllegalStateException("map_markers upload must include settlements array");
			if (obj.has("installations") && !obj.get("installations").isJsonArray())
				throw new IllegalStateException("map_markers installations must be a JSON array");
			if (obj.has("forts") && !obj.get("forts").isJsonArray())
				throw new IllegalStateException("map_markers forts must be a JSON array");
		}

		if (mode.equals("chronicle")) {
			if (!payload.isJsonObject())
				throw new IllegalStateException("chronicle upload must be JSON object");
			var obj = payload.getAsJsonObject();
			if (!obj.has("captured_at"))
				throw new IllegalStateException("chronicle upload must include captured_at");
			if (!obj.has("factions") || !obj.get("factions").isJsonArray())
				throw new IllegalStateException("chronicle upload must include factions array");
		}

		if (mode.equals("regions") && !payload.isJsonObject())
			throw new IllegalStateException("regions upload must be JSON object");
	}

	public static void commenceRegen(String regenType) {
		if (!Cache.mapEnabled || !Cache.areMapUploadsAllowed()) return;

		try {
			String path = "/" + Cache.mapRef + "/" + REGEN_HASH + "/api/regenerate/" + regenType;
			GatewayClient.Result result = GatewayClient.request("GET", path, null);
			logger().info("Regeneration request response: " + (result.ok ? "OK" : result.error));

			if (result.ok) {
				logger().info("Regeneration triggered successfully.");
			} else {
				logger().warning("Regeneration failed: " + result.error);
			}
		} catch (Exception e) {
			logger().log(Level.WARNING, "Failed to request regeneration", e);
		}
	}
}
