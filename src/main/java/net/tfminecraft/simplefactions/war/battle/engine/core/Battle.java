package net.tfminecraft.simplefactions.war.battle.engine.core;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.war.battle.enums.LifeType;
import net.tfminecraft.simplefactions.war.battle.events.BattleStartedEvent;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyLedger;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService;
import net.tfminecraft.simplefactions.war.battle.engine.capture.BattleCapturePoints;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.capture.PointManager;
import net.tfminecraft.simplefactions.war.battle.engine.raid.BattleRaidSetup;
import net.tfminecraft.simplefactions.war.battle.engine.raid.RaidAttackerEliminationService;
import net.tfminecraft.simplefactions.war.battle.engine.raid.RaidWinService;
import net.tfminecraft.simplefactions.war.battle.engine.win.BattleTimeCap;
import net.tfminecraft.simplefactions.war.battle.engine.win.FieldControlService;
import net.tfminecraft.simplefactions.war.battle.engine.win.FieldWinService;
import net.tfminecraft.simplefactions.war.battle.engine.win.SiegeContestService;
import net.tfminecraft.simplefactions.war.battle.engine.win.SiegeWinService;
import net.tfminecraft.simplefactions.war.battle.template.CapturePointDefinition;
import net.tfminecraft.simplefactions.war.battle.template.ContestArea;
import net.tfminecraft.simplefactions.war.battle.ui.BattleInventoryManager;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidBossBarService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.kyori.adventure.text.Component;

public class Battle {
	private String id;
	private String displayName;
	private List<BattleSide> sides = new ArrayList<BattleSide>();
	private List<CapturePoint> points = new ArrayList<CapturePoint>();
	private boolean friendlyFire;
	private boolean keepInventory;
	private boolean lootEnabled;
	// Off by default: a death in battle must not hand a full mana bar back.
	private boolean manaRefillOnRespawn;
	private boolean teleport;
	private final transient Map<Player, Runnable> launchArrivals = new LinkedHashMap<>();
	private boolean started;
	private Instant startedAt;
	private boolean locked;
	private int lives;
	private LifeType lt;
	private PointManager pm;
	private Integer provinceId;
	private BattleType battleType;
	private Integer warId;
	private CampaignSideRole offensiveCoalition;
	private String templateName;
	private ContestArea contestArea;
	private int contestDurationSeconds;
	private DefenderRespawnMode defenderRespawnMode;
	private Integer defenderLives;
	private CapturePointDefinition raidTarget;
	private boolean navalVariant;
	private Location navalSpawn;
	private Set<Integer> allowedProvinceIds = Collections.emptySet();
	private boolean sequentialCapture;
	private boolean capturePointsEnabled;
	// Staff can switch control victory off for one field battle, leaving lives and retreat.
	private boolean controlVictory = true;
	private int contestHoldRemainingSeconds;
	private boolean campaignRaid;
	private boolean staffHold;
	private boolean firstBattleOfWar;
	private List<PointStart> pointStarts = new ArrayList<>();
	// Field battle control per side id, kept in insertion order for display.
	private final Map<String, Double> controlScores = new LinkedHashMap<>();
	private final Set<net.tfminecraft.tlibs.character.CharacterRef> participants = new HashSet<>();

	/** A capture point as it stood when the battle started, for a staff restart. */
	public record PointStart(String pointId, String controllerSideId, int captureProgress, String advanceSideId) {}

	/** Staff stopped this battle; the campaign scheduler must not start it again on its own. */
	public boolean isStaffHold() {
		return staffHold;
	}

	public void setStaffHold(boolean staffHold) {
		this.staffHold = staffHold;
	}

	/** This start was the war's first battle, so stopping it with no result should undo that. */
	public boolean isFirstBattleOfWar() {
		return firstBattleOfWar;
	}

	public void setFirstBattleOfWar(boolean firstBattleOfWar) {
		this.firstBattleOfWar = firstBattleOfWar;
	}

	/** Control a side has built up in a field battle; 0 when it has none. */
	public double getControl(String sideId) {
		if (sideId == null) {
			return 0.0;
		}
		Double score = controlScores.get(sideId.toLowerCase(Locale.ROOT));
		return score == null ? 0.0 : score;
	}

	public void setControl(String sideId, double score) {
		if (sideId == null) {
			return;
		}
		String key = sideId.toLowerCase(Locale.ROOT);
		if (score <= 0.0 || Double.isNaN(score)) {
			controlScores.remove(key);
			return;
		}
		controlScores.put(key, score);
	}

	public Map<String, Double> getControlScores() {
		return Map.copyOf(controlScores);
	}

	public void restoreControlScores(Map<String, Double> scores) {
		controlScores.clear();
		if (scores == null) {
			return;
		}
		for (Map.Entry<String, Double> entry : scores.entrySet()) {
			if (entry.getValue() != null) {
				setControl(entry.getKey(), entry.getValue());
			}
		}
	}

	public void resetControl() {
		controlScores.clear();
	}

	public List<PointStart> getPointStarts() {
		return List.copyOf(pointStarts);
	}

	public void setPointStarts(List<PointStart> starts) {
		pointStarts = starts == null ? new ArrayList<>() : new ArrayList<>(starts);
	}

	/** Records each side's lives and each capture point as the battle starts. */
	public void snapshotStart() {
		for (BattleSide side : sides) {
			side.setStartLives(side.getLives());
		}
		List<PointStart> starts = new ArrayList<>();
		for (CapturePoint point : points) {
			starts.add(new PointStart(point.getId(),
					point.getController() == null ? null : point.getController().getId(),
					point.getCaptureProgress(), point.getAdvanceSideId()));
		}
		pointStarts = starts;
	}

	/** Puts the capture points back as they were at the start. Points added later keep their state. */
	public void restorePointStarts() {
		for (PointStart start : pointStarts) {
			CapturePoint point = getPointById(start.pointId());
			if (point == null) {
				continue;
			}
			point.setController(start.controllerSideId() == null ? null : getSideById(start.controllerSideId()));
			point.setCaptureProgress(start.captureProgress());
			point.setAdvanceSideId(start.advanceSideId());
		}
	}

	public Set<net.tfminecraft.tlibs.character.CharacterRef> getParticipants() {
		return Set.copyOf(participants);
	}

	public void restoreParticipants(java.util.Collection<net.tfminecraft.tlibs.character.CharacterRef> saved) {
		participants.clear();
		if (saved != null) participants.addAll(saved);
	}

	public void captureParticipant(Player player) {
		net.tfminecraft.simplefactions.identity.Members.session(player)
				.map(net.tfminecraft.tlibs.character.CharacterSession::ref).ifPresent(participants::add);
		// Fighters who join mid-battle count even if they leave before doing anything.
		BattleSide side = stats == null ? null : getSideByPlayer(player);
		if (side != null) stats.fighter(player, side);
	}

	private final Map<String, Integer> recordedSideCasualties = new LinkedHashMap<>();
	// Staff overrides for campaign vehicle use: vehicle UUID -> the side allowed to use it.
	private final Map<String, String> forcedVehicles = new LinkedHashMap<>();
	// Emergency switch: every vehicle can be used by either side.
	private boolean allVehiclesUsable;
	private net.tfminecraft.simplefactions.war.stats.BattleStats stats;

	/** This battle's live stats, created when missing (a battle saved before stats existed). */
	public net.tfminecraft.simplefactions.war.stats.BattleStats stats() {
		if (stats == null) {
			stats = new net.tfminecraft.simplefactions.war.stats.BattleStats();
		}
		return stats;
	}

	public net.tfminecraft.simplefactions.war.stats.BattleStats getStats() {
		return stats;
	}

	public void setStats(net.tfminecraft.simplefactions.war.stats.BattleStats stats) {
		this.stats = stats;
	}

	/** Hands the stats over once, for archiving, and leaves none behind. */
	public net.tfminecraft.simplefactions.war.stats.BattleStats takeStats() {
		net.tfminecraft.simplefactions.war.stats.BattleStats taken = stats;
		stats = null;
		return taken;
	}
	public List<CapturePoint> getPoints() {
		return points;
	}
	public void setPoints(List<CapturePoint> points) {
		this.points = points;
	}
	public boolean isLocked() {
		return locked;
	}
	public void setLocked(boolean locked) {
		this.locked = locked;
	}
	public Battle(String id) {
		this.id = id;
		this.friendlyFire = true;
		this.keepInventory = true;
		this.lootEnabled = true;
		this.manaRefillOnRespawn = false;
		this.teleport = false;
		this.started = false;
		this.locked = true;
		this.lt = LifeType.COLLECTIVE;
		this.lives = 25;
		pm = new PointManager(this);
	}
	public LifeType getLifeType() {
		return lt;
	}
	public void setLifeType(LifeType lt) {
		this.lt = lt;
	}
	public String getId() {
		return this.id;
	}

	public String getDisplayName() {
		return displayName != null && !displayName.isBlank() ? displayName : id;
	}

	public void setDisplayName(String displayName) {
		this.displayName = displayName;
	}

	public void setLives(int l) {
		this.lives = l;
	}
	public int getLives() {
		return this.lives;
	}
	public void addSide(BattleSide s) {
		this.sides.add(s);
	}
	public void removeSide(String s) {
		for(int i = 0; i<sides.size(); i++) {
			if(sides.get(i).getId().equalsIgnoreCase(s)) {
				sides.remove(i);
			}
		}
	}
	
	public void addPoint(CapturePoint p) {
		this.points.add(p);
	}
	public void removePoint(CapturePoint p) {
		if (p != null) {
			removePointById(p.getId());
		}
	}

	public boolean removePointById(String id) {
		if (id == null) {
			return false;
		}
		for (int i = 0; i < points.size(); i++) {
			if (points.get(i).getId().equalsIgnoreCase(id)) {
				points.remove(i);
				return true;
			}
		}
		return false;
	}
	public PointManager getPointManager() {
		return this.pm;
	}
	public List<Player> getPlayers(){
		List<Player> players = new ArrayList<Player>();
		for(BattleSide s : sides) {
			for(Warband w : s.getBands()) {
				for(Player p : w.getPlayers()) {
					players.add(p);
				}
			}
		}
		return players;
	}
	public BattleSide getSideById(String id) {
		for(BattleSide s : sides) {
			if(s.getId().equalsIgnoreCase(id)) return s;
		}
		return null;
	}
	public BattleSide getSideByMemberId(java.util.UUID memberId) {
		for (BattleSide s : sides) {
			for (Warband w : s.getBands()) {
				if (w.hasMember(memberId)) return s;
			}
		}
		return null;
	}

	public BattleSide getSideByPlayer(Player p) {
		for(BattleSide s : sides) {
			if(s.hasPlayer(p)) return s;
		}
		return null;
	}
	public CapturePoint getPointById(String id) {
		for(CapturePoint p : points) {
			if(p.getId().equalsIgnoreCase(id)) return p;
		}
		return null;
	}
	public boolean hasFriendlyFire() {
		return this.friendlyFire;
	}
	public boolean hasKeepInventory() {
		return this.keepInventory;
	}
	public boolean hasLootEnabled() {
		return this.lootEnabled;
	}
	public boolean hasManaRefillOnRespawn() {
		return this.manaRefillOnRespawn;
	}
	public boolean hasTeleport() {
		return teleport;
	}
	public void setTeleport(boolean teleport) {
		this.teleport = teleport;
	}
	public boolean hasStarted() {
		return this.started;
	}

	public void setStarted(boolean started) {
		this.started = started;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public void setStartedAt(Instant startedAt) {
		this.startedAt = startedAt;
	}

	public Map<String, Integer> getRecordedSideCasualties() {
		if (recordedSideCasualties.isEmpty()) {
			return Map.of();
		}
		return Map.copyOf(recordedSideCasualties);
	}

	public void setRecordedSideCasualty(String sideId, int count) {
		if (sideId == null) {
			return;
		}
		String key = sideId.toLowerCase(Locale.ROOT);
		if (count <= 0) {
			recordedSideCasualties.remove(key);
			return;
		}
		recordedSideCasualties.put(key, count);
	}

	public void restoreSideCasualties(Map<String, Integer> casualties) {
		recordedSideCasualties.clear();
		if (casualties == null) {
			return;
		}
		for (Map.Entry<String, Integer> entry : casualties.entrySet()) {
			if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) {
				continue;
			}
			recordedSideCasualties.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
		}
	}

	public void clearRecordedSideCasualties() {
		recordedSideCasualties.clear();
	}

	/** The side staff assigned this vehicle to for this battle, or null. */
	public String getForcedVehicleSide(String vehicleUuid) {
		return vehicleUuid == null ? null : forcedVehicles.get(vehicleUuid);
	}

	public Map<String, String> getForcedVehicles() {
		return Map.copyOf(forcedVehicles);
	}

	/** Assigns the vehicle to a side, or removes the assignment when sideId is null. */
	public void setForcedVehicleSide(String vehicleUuid, String sideId) {
		if (vehicleUuid == null) {
			return;
		}
		if (sideId == null) {
			forcedVehicles.remove(vehicleUuid);
			return;
		}
		forcedVehicles.put(vehicleUuid, sideId);
	}

	public void restoreForcedVehicles(Map<String, String> vehicles) {
		forcedVehicles.clear();
		if (vehicles == null) {
			return;
		}
		for (Map.Entry<String, String> entry : vehicles.entrySet()) {
			setForcedVehicleSide(entry.getKey(), entry.getValue());
		}
	}

	public boolean isAllVehiclesUsable() {
		return allVehiclesUsable;
	}

	public void setAllVehiclesUsable(boolean allVehiclesUsable) {
		this.allVehiclesUsable = allVehiclesUsable;
	}
	
	public void setFriendlyFire(boolean b) {
		this.friendlyFire = b;
	}
	public void setKeepInventory(boolean b) {
		this.keepInventory = b;
	}
	public void setLootEnabled(boolean b) {
		this.lootEnabled = b;
	}
	public void setManaRefillOnRespawn(boolean b) {
		this.manaRefillOnRespawn = b;
	}
	/** Null when it started, else why not. */
	public Reply start() {
		if(this.started) return null;
		if (battleType != BattleType.RAID) {
			Reply startError = BattlePlacementValidator.validateForStart(this);
			if (startError != null) {
				return startError;
			}
		}
		net.tfminecraft.simplefactions.war.core.War war = warId == null ? null
				: net.tfminecraft.simplefactions.managers.WarManager.getById(warId);
		firstBattleOfWar = war != null && !war.hasFirstBattleStarted();
		this.started = true;
		this.startedAt = Instant.now();
		controlScores.clear();
		this.stats = new net.tfminecraft.simplefactions.war.stats.BattleStats();
		participants.clear();
		getAllParticipants().forEach(this::captureParticipant);
		fireStartedEvent();
		if (!this.started) {
			return Reply.of("battle.start.ended-at-once");
		}
		if (battleType == BattleType.RAID) {
			BattleRaidSetup.onStart(this);
		} else {
			BattleBoundsService.resolveAllowedProvinces(this);
			if (warId != null && (battleType == BattleType.FIELD || battleType == BattleType.SIEGE)) {
				BattleLivesService.applyCampaignLives(this);
			}
			if (battleType == BattleType.SIEGE) {
				contestHoldRemainingSeconds = BattleContestSetup.getEffectiveDurationSeconds(this);
			}
			if (battleType == BattleType.FIELD) {
				FieldWinService.checkFieldWin(this);
			} else if (battleType == BattleType.SIEGE) {
				SiegeWinService.checkSiegeWin(this);
			}
		}
		if (battleType == BattleType.FIELD && isCapturePointsEnabled() && isSequentialCapture()) {
			BattleCapturePoints.syncLinearChain(this);
		}
		staffHold = false;
		snapshotStart();
		startTitle();
		pm.setPoints(this.points);
		if(teleport) {
			for(Player p : getAllParticipants()) {
				BattleSide side = getSideByPlayer(p);
				if (side == null || side.getSpawn() == null) {
					continue;
				}
				teleportAtLaunch(p, side.getSpawn());
				if(battleType == BattleType.FIELD && pm.getPoints().size() > 0) {
					Battle b = this;
					new BukkitRunnable()
					{
						public void run()
						{
							BattleInventoryManager inv = new BattleInventoryManager();
							inv.spawnList(p, b);
						}
					}.runTaskLater(SimpleFactions.plugin, 2L);	
				}
			}
		}
		return null;
	}

	/** Vehicle seats must be released synchronously after a successful launch move, before remount. */
	public void onLaunchArrival(Player player, Runnable action) {
		launchArrivals.put(player, action);
	}

	public void forgetLaunchArrival(Player player, Runnable action) {
		launchArrivals.remove(player, action);
	}

	public void teleportAtLaunch(Player player, Location destination) {
		Runnable arrival = launchArrivals.remove(player);
		if (player.teleport(destination) && arrival != null && arrivedAt(player, destination)) arrival.run();
	}

	public static boolean arrivedAt(Player player, Location destination) {
		Location actual = player.getLocation();
		return actual != null && destination.isWorldLoaded() && actual.getWorld() == destination.getWorld()
				&& actual.distanceSquared(destination) < 0.0001;
	}

	private void fireStartedEvent() {
		if (SimpleFactions.plugin == null) {
			return;
		}
		org.bukkit.plugin.PluginManager plugins = Bukkit.getPluginManager();
		if (plugins == null) {
			return;
		}
		plugins.callEvent(new BattleStartedEvent(
				getId(),
				getBattleType(),
				getWarId(),
				BattleParticipantCollector.collect(this), getParticipants()));
	}

	public void end() {
		if(!this.started) return;
		this.started = false;
		allowedProvinceIds = Collections.emptySet();
		contestHoldRemainingSeconds = 0;
		SiegeContestService.clearBattleState(this);
		RaidAttackerEliminationService.clearBattleState(this);
		FieldWinService.clearEmptySideTracking(this);
		BattleCasualtyLedger.clear(this);
		pm.end(getAllParticipants());
		if (campaignRaid) {
			CampaignRaidBossBarService.clear(this);
		}
		for(BattleSide s : sides) {
			s.removeBossBar();
		}
	}
	public List<Player> getAllParticipants(){
		List<Player> list = new ArrayList<Player>();
		for(BattleSide s : sides) {
			for(Warband w : s.getBands()) {
				for(Player p : w.getPlayers()) {
					list.add(p);
				}
			}
		}
		return list;
	}
	public void endTitle() {
		Component title = Texts.part("battle.live.over");
		for(Player p : getAllParticipants()) {
			Texts.title(p, title, Component.empty(), 5, 40, 5);
			p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
		}
	}
	public void startTitle() {
		Component title = Texts.part("battle.live.started");
		for(Player p : getAllParticipants()) {
			Texts.title(p, title, Component.empty(), 5, 40, 5);
			new BukkitRunnable()
			{
				public void run()
				{
					p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
				}
			}.runTaskLater(SimpleFactions.plugin, 1L);		
		}
	}
	private void tickPoints() {
		if (capturePointsEnabled && !pm.getPoints().isEmpty()) {
			pm.tick();
		}
	}
	
	public void tick() {
		if(!started) return;
		if (campaignRaid) {
			CampaignRaidBossBarService.tickCampaignRaid(this);
		} else {
			for(BattleSide s : sides) {
				s.updateBossBar(getAllParticipants());
			}
		}
		tickPoints();
		if (battleType == BattleType.FIELD || battleType == BattleType.SIEGE) {
			BattleTimeCap.check(this);
			if (!started) {
				return;
			}
		}
		if (battleType == BattleType.FIELD) {
			FieldControlService.tick(this);
			if (!started) {
				return;
			}
			FieldWinService.checkFieldWin(this);
		}
		if (battleType == BattleType.SIEGE) {
			SiegeContestService.tick(this);
			SiegeWinService.checkSiegeWin(this);
		}
		if (battleType == BattleType.RAID) {
			RaidWinService.checkRaidWin(this);
		}
	}
	public List<BattleSide> getSides() {
		return this.sides;
	}

	public Integer getProvinceId() {
		return provinceId;
	}

	public void setProvinceId(Integer provinceId) {
		this.provinceId = provinceId;
	}

	public BattleType getBattleType() {
		return battleType;
	}

	public void setBattleType(BattleType battleType) {
		this.battleType = battleType;
	}

	public Integer getWarId() {
		return warId;
	}

	public void setWarId(Integer warId) {
		this.warId = warId;
	}

	public CampaignSideRole getOffensiveCoalition() {
		return offensiveCoalition;
	}

	public void setOffensiveCoalition(CampaignSideRole offensiveCoalition) {
		this.offensiveCoalition = offensiveCoalition;
	}

	public String getTemplateName() {
		return templateName;
	}

	public void setTemplateName(String templateName) {
		this.templateName = templateName;
	}

	public ContestArea getContestArea() {
		return contestArea;
	}

	public void setContestArea(ContestArea contestArea) {
		this.contestArea = contestArea;
	}

	public int getContestDurationSeconds() {
		return contestDurationSeconds;
	}

	public void setContestDurationSeconds(int contestDurationSeconds) {
		this.contestDurationSeconds = contestDurationSeconds;
	}

	public DefenderRespawnMode getDefenderRespawnMode() {
		return defenderRespawnMode;
	}

	public void setDefenderRespawnMode(DefenderRespawnMode defenderRespawnMode) {
		this.defenderRespawnMode = defenderRespawnMode;
	}

	public Integer getDefenderLives() {
		return defenderLives;
	}

	public void setDefenderLives(Integer defenderLives) {
		this.defenderLives = defenderLives;
	}

	public CapturePointDefinition getRaidTarget() {
		return raidTarget;
	}

	public void setRaidTarget(CapturePointDefinition raidTarget) {
		this.raidTarget = raidTarget;
	}

	public boolean isNavalVariant() {
		return navalVariant;
	}

	public void setNavalVariant(boolean navalVariant) {
		this.navalVariant = navalVariant;
	}

	public Location getNavalSpawn() {
		return navalSpawn;
	}

	public void setNavalSpawn(Location navalSpawn) {
		this.navalSpawn = navalSpawn;
	}

	public boolean isCampaignRaid() {
		return campaignRaid;
	}

	public void setCampaignRaid(boolean campaignRaid) {
		this.campaignRaid = campaignRaid;
	}

	public void clearSides() {
		for (BattleSide side : sides) {
			side.removeBossBar();
		}
		sides.clear();
	}

	public void clearPoints() {
		points.clear();
	}

	public void clearTemplateMetadata() {
		contestArea = null;
		contestDurationSeconds = 0;
		defenderRespawnMode = null;
		defenderLives = null;
		raidTarget = null;
		navalVariant = false;
		navalSpawn = null;
		campaignRaid = false;
	}

	public void resetBaseSettings() {
		friendlyFire = true;
		keepInventory = true;
		lootEnabled = true;
		manaRefillOnRespawn = false;
		allVehiclesUsable = false;
		teleport = false;
		locked = true;
		lt = LifeType.COLLECTIVE;
		lives = 25;
		sequentialCapture = false;
		capturePointsEnabled = false;
		controlVictory = true;
	}

	public Set<Integer> getAllowedProvinceIds() {
		return allowedProvinceIds;
	}

	public void setAllowedProvinceIds(Set<Integer> allowedProvinceIds) {
		if (allowedProvinceIds == null || allowedProvinceIds.isEmpty()) {
			this.allowedProvinceIds = Collections.emptySet();
		} else {
			this.allowedProvinceIds = Collections.unmodifiableSet(new HashSet<>(allowedProvinceIds));
		}
	}

	public boolean isSequentialCapture() {
		return sequentialCapture;
	}

	public void setSequentialCapture(boolean sequentialCapture) {
		this.sequentialCapture = sequentialCapture;
	}

	/** Whether this field battle can be won by control; config can still switch it off for all. */
	public boolean isControlVictory() {
		return controlVictory;
	}

	public void setControlVictory(boolean controlVictory) {
		this.controlVictory = controlVictory;
	}

	public boolean isCapturePointsEnabled() {
		return capturePointsEnabled;
	}

	public void setCapturePointsEnabled(boolean capturePointsEnabled) {
		this.capturePointsEnabled = capturePointsEnabled;
	}

	public int getContestHoldRemainingSeconds() {
		return contestHoldRemainingSeconds;
	}

	public void setContestHoldRemainingSeconds(int contestHoldRemainingSeconds) {
		this.contestHoldRemainingSeconds = Math.max(0, contestHoldRemainingSeconds);
	}
}
