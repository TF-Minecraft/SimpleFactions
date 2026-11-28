package net.tfminecraft.simplefactions.map;

import net.tfminecraft.simplefactions.identity.Members;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.government.stability.BankruptcyMemo;
import net.tfminecraft.simplefactions.government.stability.StabilityMemo;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.map.export.ChronicleExport;
import net.tfminecraft.simplefactions.map.export.CoalitionMapExport;
import net.tfminecraft.simplefactions.map.export.OccupationMapExport;
import net.tfminecraft.simplefactions.map.export.Markers;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.ProvinceHandler;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarCopy;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.installation.InstallationTransferService;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.tiers.CountyLand;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.enums.Terrain;

public class MapSystem {
	private Compiler compiler = new Compiler();
	
	private int lastUpdate = 300;
	private int fullUpdate = 0;
	private boolean mapUploadInProgress;
	
	private HashMap<String, List<String>> queues = new HashMap<>();
	/** The coalition payload last exported, and the one the website last accepted. */
	private volatile String coalitionsExported;
	private volatile String coalitionsPublished;
	
	public void tick() {
		if (!Cache.provincesEnabled) {
			return;
		}
		lastUpdate++;
		fullUpdate++;
		// Checked first and unconditionally. As an else-branch it could be starved
		// indefinitely by a queue that happened to be non-empty on the crossing tick.
		if(fullUpdate > 3600) {
			queueAllNations();
			return;
		}
		if(lastUpdate > 300) {
			// Trade and chronicle move continuously with no map queue involvement, so the
			// quiet path still ships them. Gating everything on the queue left a silent
			// server with no data at all.
			if(!queues.isEmpty()) {
				updateMap();
			} else {
				updateLiveData();
			}
		}
	}
	
	public void queueAllNations() {
		fullUpdate = 0;
		// The hourly refresh also re-sends coalitions, in case the website lost them.
		coalitionsPublished = null;
		for(Faction f : FactionManager.factions) {
			enqueue("nation", f.getRGB());
		}
		updateMap();
	}

	public void uploadAll() {
		prepareUploadFiles();
		uploadPreparedFiles();
	}

	/** Export JSON payloads to MapAPI / Input (main thread). */
	public void prepareUploadFiles() {
		prepareLiveFiles();
		prepareMapFiles();
	}

	/** Cheap payloads that change continuously and ship on every cycle, written right away (main thread). */
	public void prepareLiveFiles() {
		writeAll(buildLiveFiles());
	}

	/**
	 * Builds the live payloads from live state (main thread) and returns the ones still to be written, so the
	 * map cycles can write them off the main thread. Coalitions are small and written here, as before.
	 */
	List<MapFile> buildLiveFiles() {
		SimpleFactions.getInstance().getProvinceManager().recalculateIfNeeded();
		List<MapFile> files = new ArrayList<>();
		files.addAll(provincesFile());
		files.addAll(guildsFile());
		files.addAll(chronicleFile());
		exportCoalitions();
		return files;
	}

	/** One payload built from live state, or none (logged) when building it failed. */
	static List<MapFile> live(String name, java.util.function.Supplier<com.google.gson.JsonElement> build, boolean pretty) {
		try {
			return List.of(new MapFile(new File("plugins/SimpleFactions/MapAPI/" + name + ".json"), build.get(), pretty));
		} catch (Exception e) {
			Bukkit.getLogger().severe("[SimpleFactions] Failed to export " + name + ".json");
			e.printStackTrace();
			return List.of();
		}
	}

	private List<MapFile> provincesFile() {
		return live("province_data", compiler::provincesJson, true);
	}

	private List<MapFile> guildsFile() {
		return live("guilds", compiler::guildsJson, true);
	}

	private static List<MapFile> chronicleFile() {
		// Not pretty printed: this one ships 288 times a day.
		return Cache.chronicleEnabled ? live("chronicle", MapSystem::chronicleJson, false) : List.of();
	}

	/** Writes built payloads; one that fails is logged and does not stop the others. */
	static void writeAll(List<MapFile> files) {
		for (MapFile file : files) {
			try {
				file.write();
			} catch (Exception e) {
				Bukkit.getLogger().severe("[SimpleFactions] Failed to export " + file.file().getName());
				e.printStackTrace();
			}
		}
	}

	/** Nation geometry and markers, only worth regenerating when the map queue has work. */
	public void prepareMapFiles() {
		exportMarkers();
		compiler.exportAllFactionsToNationJson();
	}

	/** POST exported files to ProvinceSystem (safe off main thread). */
	public void uploadPreparedFiles() {
		uploadLiveFiles();
		RestServer.upload("nation", new File("plugins/SimpleFactions/MapAPI/nation.json"));
		RestServer.upload("map_markers", new File("plugins/SimpleFactions/MapAPI/map_markers.json"));
		RestServer.upload("county", new File("plugins/SimpleFactions/Input/county.json"));
		RestServer.upload("duchy", new File("plugins/SimpleFactions/Input/duchy.json"));
		RestServer.upload("kingdom", new File("plugins/SimpleFactions/Input/kingdom.json"));
		RestServer.upload("empire", new File("plugins/SimpleFactions/Input/empire.json"));
		File regions = new File("plugins/SimpleFactions/Input/regions.json");
		if (regions.isFile()) {
			RestServer.upload("regions", regions);
		}
	}

	public void uploadLiveFiles() {
		RestServer.upload("province_data", new File("plugins/SimpleFactions/MapAPI/province_data.json"));
		RestServer.upload("guilds", new File("plugins/SimpleFactions/MapAPI/guilds.json"));
		RestServer.upload("chronicle", new File("plugins/SimpleFactions/MapAPI/chronicle.json"));
		// Every coalition upload makes the website repaint its layer, so only send changes.
		// Send the exported string itself: the file may already hold a later export. One
		// upload at a time, so what is recorded as published is what the website last took.
		synchronized (coalitionUploadLock) {
			String coalitions = coalitionsExported;
			if (coalitions != null && !coalitions.equals(coalitionsPublished)
					&& RestServer.sendJson("coalitions", coalitions)) {
				coalitionsPublished = coalitions;
			}
		}
	}

	private final Object coalitionUploadLock = new Object();

	private static final String COALITIONS_FILE = "plugins/SimpleFactions/MapAPI/coalitions.json";

	public void exportCoalitions() {
		try {
			coalitionsExported = CoalitionMapExport.write(new File(COALITIONS_FILE));
		} catch (Exception e) {
			coalitionsExported = null;
			Bukkit.getLogger().severe("[SimpleFactions] Failed to export coalitions.json");
			e.printStackTrace();
		}
	}
	
	public void updateMap() {
		if (mapUploadInProgress) return;
		lastUpdate = 0;
		compiler.exportQueue(queues);
		Database db = new Database();
		for(Faction fac : FactionManager.factions) {
			db.saveFaction(fac);
		}
		// Live payloads are built here and written with the upload, as on the quiet path.
		List<MapFile> liveFiles = buildLiveFiles();
		prepareMapFiles();
		File queueFile = new File("plugins/SimpleFactions/MapAPI/queue.json");
		SimpleFactions plugin = SimpleFactions.getInstance();
		// New changes belong to the next publication, including another change to the same nation.
		queues = new HashMap<>();
		mapUploadInProgress = true;
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			try {
				writeAll(liveFiles);
				RestServer.upload("queue", queueFile);
				uploadPreparedFiles();
				RestServer.commenceRegen("queued");
			} finally {
				Bukkit.getScheduler().runTask(plugin, () -> mapUploadInProgress = false);
			}
		});
	}

	/**
	 * Quiet path: no queued map work, so ship only the continuously changing payloads.
	 * Skips the per-faction save loop because nothing here reads Data/*.json.
	 */
	public void updateLiveData() {
		lastUpdate = 0;
		// Built here from live state; serializing and writing them (most of the cost) happens with the upload.
		List<MapFile> liveFiles = buildLiveFiles();
		// Leader character names live in Data/*.json and ship in nation.json,
		// which the quiet path otherwise skips. A name learned since the last
		// cycle re-exports just that file, so it reaches the map within one
		// cycle rather than at the next hourly full update.
		boolean shipNation = leaderNamesChanged;
		leaderNamesChanged = false;
		if (shipNation) {
			Database db = new Database();
			for (Faction fac : FactionManager.factions) {
				db.saveFaction(fac);
			}
			compiler.exportAllFactionsToNationJson();
		}
		SimpleFactions plugin = SimpleFactions.getInstance();
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			writeAll(liveFiles);
			uploadLiveFiles();
			if (shipNation) {
				RestServer.upload("nation", new File("plugins/SimpleFactions/MapAPI/nation.json"));
			}
			RestServer.commenceRegen("trade");
		});
	}

	private volatile boolean leaderNamesChanged;

	/** A realm or guild leader's character name changed; see LeaderCharacters. */
	public void markLeaderNamesChanged() {
		leaderNamesChanged = true;
	}
	
	public void fullRegen() {
		lastUpdate = 0;
		coalitionsPublished = null;
		Database db = new Database();
		for(Faction fac : FactionManager.factions) {
			db.saveFaction(fac);
		}
		List<MapFile> liveFiles = buildLiveFiles();
		prepareMapFiles();
		SimpleFactions plugin = SimpleFactions.getInstance();
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			writeAll(liveFiles);
			uploadPreparedFiles();
			RestServer.commenceRegen("fullregen");
		});
	}
	
	public void enqueue(String type, String value) {
		if(queues.containsKey(type)) {
			if(queues.get(type).contains(value)) return;
			queues.get(type).add(value);
			return;
		}
		queues.put(type, new ArrayList<>(Arrays.asList(value)));
	}

	public void enqueueOccupationFromWar(War war) {
		for (String rgb : OccupationMapExport.nationRgbsToEnqueue(war, FactionManager::getByProvince)) {
			enqueue("nation", rgb);
		}
	}
	
	public void clear() {
		queues.clear();
	}
	
	public void claim(Player p, Faction f, int pid, boolean sea) {
		claim(p, f, pid, sea, false);
	}

	public void claimForCapital(Player p, Faction f, int pid, boolean sea) {
		claim(p, f, pid, sea, true);
	}

	private void claim(Player p, Faction f, int pid, boolean sea, boolean forCapital) {
		if(pid == 0) {
			p.sendMessage("§cThis location has no province!");
			return;
		} else if(f.ownsProvince(pid)) {
			p.sendMessage("§cYour faction already owns this province!");
			return;
		} else if (CivilWarBorderLock.isLocked(f)) {
			p.sendMessage(CivilWarCopy.CANNOT_CLAIM);
			return;
		} else {
			Province province = SimpleFactions.getInstance().getProvinceManager().get(pid);
			if(province.getTerrain().equals(Terrain.WATER) || province.getTerrain().equals(Terrain.SEA)) {
				p.sendMessage("§cThis location has no province!");
				return;
			}
		}
		if(!f.getProvinceHandler().canClaim(pid, sea)) {
			p.sendMessage(f.getProvinceHandler().getClaimDeniedReason(pid, sea));
			return;
		}
		Faction owner = FactionManager.getByProvince(pid);
		boolean stolen = false;
		if (owner != null) {
			if(TitleManager.overProvinceCap(owner)) {
				if (CivilWarBorderLock.isLocked(owner)) {
					p.sendMessage(CivilWarCopy.CANNOT_STEAL);
					return;
				}
				stolen = true;
			} else {
				p.sendMessage("§cProvince already claimed by " + owner.getName() + "!");
		    	return;
			}
		}
		claimProvince(p, f, owner, pid, stolen, forCapital);
	}

	private void claimProvince(
			Player p,
			Faction f,
			Faction owner,
			int province,
			boolean stolen,
			boolean forCapital) {
		double cost = TitleManager.getClaimCost(f);
		if(f.getPrestige() < cost) {
			p.sendMessage("§cYou need at least §f" + cost + "§c prestige to claim a new province §7(currently " + f.getPrestige() + ")");
			return;
		}
		if(!forCapital
				&& TitleLoader.getByProvince(province) == null
				&& CountyLand.mustFormCounty(f)) {
			p.sendMessage("§cYou have " + CountyLand.claimCap() + " connected untitled provinces. Stand in them and form a county first!");
		    return;
		}
		if(stolen) {
			Player leader = Members.player(owner.getLeader());
			if(leader != null) leader.sendMessage(f.getName()+" §cclaimed one of your provinces since you lacked the prestige to hold it!");
			InstallationTransferService.transfer(owner, f, province);
			// Gain it before the owner loses it, so land that connected through it stays connected.
			f.addProvince(province);
			unclaim(null, owner, province);
			enqueue("nation", owner.getRGB());
		} else {
			f.addProvince(province);
		}
		p.sendMessage(stolen ? "§aSuccessfully  claimed province "+province+" §afrom "+owner.getName() : "§aSuccessfully  claimed province "+province);
	}

	public Faction getRelocationTarget(Player p) {
		Guild guild = FactionManager.getGuildByLeader(Members.key(p));
		if(guild == null) return null;
		if(guild.isBase()) return null;
		if(!guild.hasCapital()) return null;
		int location = RestServer.getProvince(p);
		if(guild.getCapital() == location) return null;
		Province prov = SimpleFactions.getInstance().getProvinceManager().get(location);
		if(!prov.isValid() || prov.isSea()) return null;
		Faction owner = prov.getOwner();
		if(owner != null) return owner;
		owner = guild.getFaction();
		if(owner.getProvinceHandler().canClaim(location, true, guild)) return owner;
		return null;
	}
	
	public void unclaim(Player p, Faction f, int province) {
		if(province == 0) {
			if(p != null) p.sendMessage("§cThis location has no province!");
			return;
		} else if(!f.getProvinces().contains(province)) {
			if(p != null) p.sendMessage("§cYour faction does not own this province!");
			return;
		}
		if(f.getCapital() == province) {
			if(p != null) p.sendMessage("§cCannot unclaim the capital!");
			return;
		}
		if (p != null && CivilWarBorderLock.isLocked(f)) {
			p.sendMessage(CivilWarCopy.CANNOT_UNCLAIM);
			return;
		}
		if(p != null) p.sendMessage("§aSuccessfully  unclaimed province "+province);
		var lieges = ProvinceHandler.liegeConnections(f);
		f.removeProvince(province, true);
		f.getProvinceHandler().revalidateClaims();
		// Overlords' land may have connected through this province.
		ProvinceHandler.dropCutOff(lieges);
	}

	public void exportProvinces() {
		writeAll(provincesFile());
	}

	public void exportGuilds() {
		writeAll(guildsFile());
	}

	public void exportMarkers() {
		try {
			File out = new File("plugins/SimpleFactions/MapAPI/map_markers.json");
			Markers.export(out);
		} catch (Exception e) {
			Bukkit.getLogger().severe("[SimpleFactions] Failed to export map_markers.json");
			e.printStackTrace();
		}
	}

	/**
	 * The chronicle payload with the per-export memos in place (main thread). The snapshot reads every
	 * guild's net income, which asks each treasury whether it is bankrupt many times over (realm income
	 * walks its member guilds' ledgers), and each ask was a SQLite query: 0.3-0.5 s on the server thread
	 * every live cycle on Main. The export only reads, so one answer per treasury and one stability report
	 * per faction hold for it.
	 */
	static com.google.gson.JsonObject chronicleJson() {
		BankruptcyMemo.Run bankruptcy = BankruptcyMemo.begin();
		StabilityMemo.Run stability = StabilityMemo.begin();
		try {
			return ChronicleExport.build();
		} finally {
			StabilityMemo.end(stability);
			BankruptcyMemo.end(bankruptcy);
		}
	}

	public void exportChronicle() {
		writeAll(chronicleFile());
	}
}
