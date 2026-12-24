package net.tfminecraft.simplefactions.war.battle.persistence;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import net.tfminecraft.simplefactions.database.BattleData;
import net.tfminecraft.simplefactions.database.BattleSideData;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.database.JsonUtil;
import net.tfminecraft.simplefactions.database.SaveFiles;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.campaign.BattleNamingService;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleRosterService;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.capture.BattleCapturePoints;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidBattleService;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidBossBarService;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidResumeService;

public final class BattlePersistenceService {
	private static final Database DATABASE = new Database();
	private static BukkitTask autosaveTask;
	/** Warbands in the save folder that a battle which could not be loaded has, or may have. */
	private static final Set<String> HELD_BANDS = new HashSet<>();

	private BattlePersistenceService() {
	}

	public static void startAutosave() {
		stopAutosave();
		autosaveTask = Bukkit.getScheduler().runTaskTimer(
				SimpleFactions.plugin,
				BattlePersistenceService::saveAll,
				1200L,
				1200L);
	}

	public static void stopAutosave() {
		if (autosaveTask != null) {
			autosaveTask.cancel();
			autosaveTask = null;
		}
	}

	public static void loadAll() {
		WarbandManager.resetForTests();
		BattleManager.resetForTests();
		HELD_BANDS.clear();

		for (Warband warband : DATABASE.loadWarbands()) {
			if (WarbandManager.getByString(warband.getId()) == null) {
				WarbandManager.addWarband(warband);
			}
		}

		Map<Battle, File> manualBattles = new LinkedHashMap<>();
		boolean unknownBands = false;
		for (File file : listBattleFiles()) {
			BattleData data = SaveFiles.read(file, () -> JsonUtil.readJson(file, BattleData.class));
			if (data == null) {
				unknownBands = true;
				continue;
			}
			if (data.id != null && !isCampaignBattleValid(data)) {
				if (Database.isWarHeld(data.warId)) {
					SaveFiles.hold(file, "its war " + data.warId + " cannot be restored", null);
					holdBands(data);
				} else {
					DATABASE.deleteBattleFile(data.id);
				}
				continue;
			}
			Battle battle = SaveFiles.read(file, () -> restore(data));
			if (battle == null) {
				unknownBands = true;
				continue;
			}
			try {
				if (battle.getWarId() != null) {
					CampaignRaidResumeService.applyLoadedBattle(battle);
				}
				if (battle.getWarId() == null) {
					manualBattles.put(battle, file);
					continue;
				}
				if (BattleManager.getByString(battle.getId()) != null
						|| (!battle.isCampaignRaid() && BattleManager.getByWarId(battle.getWarId()) != null)) {
					setAsideDuplicate(file);
					continue;
				}
				BattleManager.addBattle(battle);
				War war = WarManager.getById(battle.getWarId());
				if (war != null && war.isActive() && !CampaignRaidBattleService.isCampaignRaidBattle(war, battle)) {
					CampaignBattleRosterService.ensureEnrolled(war, battle);
				}
			} catch (Exception e) {
				if (BattleManager.get().contains(battle)) {
					e.printStackTrace();
				} else {
					SaveFiles.hold(file, "it cannot be resumed", e);
					unknownBands = true;
				}
			}
		}

		Battle keptManual = chooseManualBattle(new ArrayList<>(manualBattles.keySet()));
		if (manualBattles.size() > 1 && SimpleFactions.plugin != null) {
			SimpleFactions.plugin.getLogger().warning(
					"Multiple manual battle files found; keeping "
							+ (keptManual != null ? keptManual.getId() : "none")
							+ " and removing duplicates.");
		}
		for (Battle battle : manualBattles.keySet()) {
			if (battle == keptManual) {
				if (BattleManager.getByString(battle.getId()) == null) {
					BattleManager.addBattle(battle);
				}
			} else {
				setAsideDuplicate(manualBattles.get(battle));
			}
		}

		if (unknownBands) {
			// Which warbands an unreadable battle has is only in its file, so all that are left stay.
			Set<String> referenced = collectReferencedWarbandIds();
			for (Warband warband : WarbandManager.get()) {
				if (!referenced.contains(warband.getId())) HELD_BANDS.add(warband.getId());
			}
		}

		CampaignRaidResumeService.resumeAll();
	}

	/** A repaired battle can meet the one that took its place, so the one left out of play keeps its content. */
	private static void setAsideDuplicate(File file) {
		SaveFiles.hold(file, "another battle has its place", null);
		try {
			SaveFiles.moveAside(file);
		} catch (IOException e) {
			// Still held, so the next save leaves it alone.
			e.printStackTrace();
		}
	}

	private static Battle restore(BattleData data) {
		Battle battle = BattleMapper.fromData(data);
		if (battle != null) {
			normalizeCapturePointsAfterLoad(battle);
			linkWarbands(battle, data);
		}
		return battle;
	}

	private static void holdBands(BattleData data) {
		for (BattleSideData side : Objects.requireNonNullElse(data.sides, List.<BattleSideData>of())) {
			if (side != null && side.warbandIds != null) HELD_BANDS.addAll(side.warbandIds);
		}
	}

	private static File warbandFile(String warbandId) {
		return new File("plugins/SimpleFactions/Warbands", "warband_" + warbandId + ".json");
	}

	public static void saveAll() {
		purgeOrphanManualWarbands();
		Set<String> battleIds = new HashSet<>();
		Set<String> referencedWarbandIds = collectReferencedWarbandIds();
		for (Battle battle : BattleManager.get()) {
			battleIds.add(battle.getId());
			DATABASE.saveBattle(battle);
		}
		for (Warband warband : WarbandManager.get()) {
			if (referencedWarbandIds.contains(warband.getId())) {
				DATABASE.saveWarband(warband);
			}
		}
		pruneStaleFiles(battleIds, referencedWarbandIds);
	}

	public static void persistBattle(Battle battle) {
		if (battle == null) {
			return;
		}
		DATABASE.saveBattle(battle);
	}

	public static void persistWarband(Warband warband) {
		if (warband == null) {
			return;
		}
		if (collectReferencedWarbandIds().contains(warband.getId())) {
			DATABASE.saveWarband(warband);
		}
	}

	public static void deleteManualBattle(Battle battle) {
		if (battle == null || battle.getWarId() != null) {
			return;
		}
		Set<String> remainingReferences = new HashSet<>();
		for (Battle other : BattleManager.get()) {
			if (other != battle) {
				remainingReferences.addAll(warbandIdsOnBattle(other));
			}
		}
		removeBattleWarbands(battle, remainingReferences);
		BattleManager.deleteBattle(battle);
		DATABASE.deleteBattleFile(battle.getId());
	}

	public static void deleteCampaignBattle(Battle battle) {
		if (battle == null || battle.getWarId() == null) {
			return;
		}
		purgeCampaignWarbandsForBattle(battle);
		purgeLegacyCampaignWarbandsForWar(battle.getWarId());
		BattleManager.deleteBattle(battle);
		DATABASE.deleteBattleFile(battle.getId());
	}

	public static void deleteRaidBattle(Battle battle) {
		if (battle == null) {
			return;
		}
		CampaignRaidBossBarService.clear(battle);
		removeAutoBattleWarbands(battle);
		BattleManager.deleteBattle(battle);
		DATABASE.deleteBattleFile(battle.getId());
	}

	public static void purgeCampaignWarbandsForBattle(Battle battle) {
		if (battle == null || battle.getWarId() == null) {
			return;
		}
		removeAutoBattleWarbands(battle);
		for (BattleSide side : battle.getSides()) {
			side.getBands().clear();
			side.getUnreadBandIds().clear();
		}
	}

	public static void purgeCampaignWarbandsForWar(int warId) {
		Battle battle = BattleManager.getByWarId(warId);
		if (battle != null) {
			purgeCampaignWarbandsForBattle(battle);
		}
		purgeLegacyCampaignWarbandsForWar(warId);
	}

	private static void purgeLegacyCampaignWarbandsForWar(int warId) {
		Set<String> referenced = collectReferencedWarbandIds();
		for (String sideId : List.of(BattleTemplate.ATTACKER_SIDE, BattleTemplate.DEFENDER_SIDE)) {
			String id = Warband.campaignSideWarbandId(warId, sideId);
			Warband band = WarbandManager.getByString(id);
			if (band != null && band.isFaction() && sideId.equals(band.getCampaignSideId())
					&& referenced.stream().noneMatch(reference -> reference.equalsIgnoreCase(id))) {
				purgeCampaignWarband(id);
			}
		}
	}

	private static void purgeCampaignWarband(String warbandId) {
		Warband warband = WarbandManager.getByString(warbandId);
		if (warband != null) {
			WarbandManager.deleteWarband(warband);
		}
		DATABASE.deleteWarbandFile(warbandId);
	}

	public static Set<String> collectReferencedWarbandIds() {
		Set<String> ids = new LinkedHashSet<>();
		for (Battle battle : BattleManager.get()) {
			ids.addAll(warbandIdsOnBattle(battle));
		}
		return ids;
	}

	public static void deleteWarband(Warband warband) {
		if (warband == null) {
			return;
		}
		String warbandId = warband.getId();
		WarbandManager.deleteWarband(warband);
		DATABASE.deleteWarbandFile(warbandId);
	}

	/** A hand-made warband that is in no battle. */
	public static boolean isIdleManualWarband(Warband warband) {
		return !warband.isFaction() && !collectReferencedWarbandIds().contains(warband.getId());
	}

	/**
	 * Removes hand-made warbands that are left over: in no battle, and with no member online. Members
	 * who log out leave the band, so there are never more of these than players online.
	 */
	public static void purgeOrphanManualWarbands() {
		List<Warband> toRemove = new ArrayList<>();
		for (Warband warband : WarbandManager.get()) {
			if (warband.getOnlineMembers().isEmpty() && isIdleManualWarband(warband)) {
				toRemove.add(warband);
			}
		}
		for (Warband warband : toRemove) {
			WarbandManager.deleteWarband(warband);
			if (HELD_BANDS.contains(warband.getId())) WarbandCharacters.hold(warbandFile(warband.getId()));
			else DATABASE.deleteWarbandFile(warband.getId());
		}
	}

	private static void removeAutoBattleWarbands(Battle battle) {
		Set<String> remainingReferences = new HashSet<>();
		for (Battle other : BattleManager.get()) {
			if (other != battle) remainingReferences.addAll(warbandIdsOnBattle(other));
		}
		for (String warbandId : warbandIdsOnBattle(battle)) {
			if (remainingReferences.stream().noneMatch(reference -> reference.equalsIgnoreCase(warbandId))) {
				purgeCampaignWarband(warbandId);
			}
		}
	}

	private static void removeBattleWarbands(Battle battle, Set<String> stillReferencedElsewhere) {
		for (String warbandId : warbandIdsOnBattle(battle)) {
			if (stillReferencedElsewhere.contains(warbandId)) {
				continue;
			}
			Warband warband = WarbandManager.getByString(warbandId);
			if (warband != null && !warband.isFaction()) {
				WarbandManager.deleteWarband(warband);
				DATABASE.deleteWarbandFile(warbandId);
			}
		}
	}

	private static Set<String> warbandIdsOnBattle(Battle battle) {
		Set<String> ids = new LinkedHashSet<>();
		for (BattleSide side : battle.getSides()) {
			for (Warband warband : side.getBands()) {
				if (warband != null) {
					ids.add(warband.getId());
				}
			}
		}
		return ids;
	}

	private static void linkWarbands(Battle battle, BattleData data) {
		if (data.sides == null) {
			return;
		}
		for (BattleSideData sideData : data.sides) {
			if (sideData == null || sideData.id == null) {
				continue;
			}
			BattleSide side = battle.getSideById(sideData.id);
			for (String warbandId : Objects.requireNonNullElse(sideData.warbandIds, List.<String>of())) {
				Warband warband = WarbandManager.getByString(warbandId);
				if (warband != null) {
					side.addBand(warband);
				} else if (WarbandCharacters.isHeld(warbandFile(warbandId))) {
					side.getUnreadBandIds().add(warbandId);
				}
			}
		}
	}

	private static boolean isCampaignBattleValid(BattleData data) {
		if (data.warId == null) {
			return true;
		}
		War war = WarManager.getById(data.warId);
		return war != null && war.isActive();
	}

	private static Battle chooseManualBattle(List<Battle> manualBattles) {
		if (manualBattles.isEmpty()) {
			return null;
		}
		for (Battle battle : manualBattles) {
			if (battle.hasStarted()) {
				return battle;
			}
		}
		return manualBattles.get(manualBattles.size() - 1);
	}

	private static List<File> listBattleFiles() {
		List<File> files = new ArrayList<>();
		// No isFile() here: it is false for a file in a folder that may be listed but not entered.
		for (File file : SaveFiles.list(new File("plugins/SimpleFactions/Battles"))) {
			if (!file.isDirectory() && file.getName().startsWith("battle_") && file.getName().endsWith(".json")) {
				files.add(file);
			}
		}
		return files;
	}

	private static void normalizeCapturePointsAfterLoad(Battle battle) {
		if (battle != null && battle.isSequentialCapture() && !battle.getPoints().isEmpty()) {
			BattleCapturePoints.syncLinearChain(battle);
		}
	}

	private static void pruneStaleFiles(Set<String> battleIds, Set<String> warbandIds) {
		File battleFolder = new File("plugins/SimpleFactions/Battles");
		if (battleFolder.exists() && battleFolder.isDirectory()) {
			for (File file : Objects.requireNonNullElse(battleFolder.listFiles(), new File[0])) {
				if (!file.isFile() || !file.getName().startsWith("battle_") || !file.getName().endsWith(".json")) {
					continue;
				}
				String id = file.getName().substring("battle_".length(), file.getName().length() - ".json".length());
				if (!battleIds.contains(id) && !SaveFiles.isHeld(file)) {
					file.delete();
				}
			}
		}
		File warbandFolder = new File("plugins/SimpleFactions/Warbands");
		if (warbandFolder.exists() && warbandFolder.isDirectory()) {
			for (File file : Objects.requireNonNullElse(warbandFolder.listFiles(), new File[0])) {
				if (!file.isFile() || !file.getName().startsWith("warband_") || !file.getName().endsWith(".json")) {
					continue;
				}
				String id = file.getName().substring("warband_".length(), file.getName().length() - ".json".length());
				if (!warbandIds.contains(id) && !HELD_BANDS.contains(id) && !WarbandCharacters.isHeld(file)) {
					net.tfminecraft.simplefactions.database.DurableJson.forgetPublished(file.toPath());
					if (file.delete()) {
						// A band this prune unlinks may stay loaded; its next save starts a new file.
						for (Warband loaded : WarbandManager.get()) {
							if (loaded.getId().equals(id)) loaded.restoreStoredFields(new com.google.gson.JsonObject());
						}
					}
				}
			}
		}
	}
}
