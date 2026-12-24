package net.tfminecraft.simplefactions.war.battle.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.bukkit.Location;

import net.tfminecraft.simplefactions.database.BattleData;
import net.tfminecraft.simplefactions.database.BattleSideData;
import net.tfminecraft.simplefactions.database.CapturePointData;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.war.battle.enums.LifeType;
import net.tfminecraft.simplefactions.war.battle.template.BattleLocation;
import net.tfminecraft.simplefactions.war.battle.template.CapturePointDefinition;
import net.tfminecraft.simplefactions.war.battle.template.ContestArea;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;

public final class BattleMapper {
	private BattleMapper() {
	}

	public static BattleData toData(Battle battle) {
		if (battle == null) {
			return null;
		}
		BattleData data = new BattleData();
		data.id = battle.getId();
		data.participants = battle.getParticipants();
		data.displayName = battle.getDisplayName();
		data.battleType = battle.getBattleType() != null ? battle.getBattleType().toJson() : null;
		data.warId = battle.getWarId();
		data.offensiveCoalition = battle.getOffensiveCoalition() != null
				? battle.getOffensiveCoalition().toJson()
				: null;
		data.provinceId = battle.getProvinceId();
		data.templateName = battle.getTemplateName();
		data.friendlyFire = battle.hasFriendlyFire();
		data.keepInventory = battle.hasKeepInventory();
		data.lootEnabled = battle.hasLootEnabled();
		data.manaRefillOnRespawn = battle.hasManaRefillOnRespawn();
		data.teleport = battle.hasTeleport();
		data.locked = battle.isLocked();
		data.lives = battle.getLives();
		data.lifeType = battle.getLifeType() != null ? battle.getLifeType().name() : LifeType.COLLECTIVE.name();
		data.sequentialCapture = battle.isSequentialCapture();
		data.capturePointsEnabled = battle.isCapturePointsEnabled();
		data.controlVictoryOff = !battle.isControlVictory();
		data.campaignRaid = battle.isCampaignRaid();
		data.started = battle.hasStarted();
		if (battle.getStartedAt() != null) {
			data.startedAt = battle.getStartedAt().toString();
		}
		data.contestDurationSeconds = battle.getContestDurationSeconds();
		data.contestHoldRemainingSeconds = battle.getContestHoldRemainingSeconds();
		data.defenderRespawnMode = battle.getDefenderRespawnMode() != null
				? battle.getDefenderRespawnMode().name()
				: null;
		data.defenderLives = battle.getDefenderLives();
		data.navalVariant = battle.isNavalVariant();
		data.sideCasualties = new LinkedHashMap<>(battle.getRecordedSideCasualties());
		data.forcedVehicles = new LinkedHashMap<>(battle.getForcedVehicles());
		data.allVehiclesUsable = battle.isAllVehiclesUsable();
		data.stats = battle.getStats();
		data.navalSpawn = BattleLocation.fromBukkitLocation(battle.getNavalSpawn());
		if (battle.getContestArea() != null) {
			data.contestMin = battle.getContestArea().getMin();
			data.contestMax = battle.getContestArea().getMax();
		}
		data.raidTarget = battle.getRaidTarget();
		for (BattleSide side : battle.getSides()) {
			data.sides.add(toSideData(side));
		}
		for (CapturePoint point : battle.getPoints()) {
			data.points.add(toPointData(point));
		}
		for (Battle.PointStart start : battle.getPointStarts()) {
			CapturePointData pointData = new CapturePointData();
			pointData.id = start.pointId();
			pointData.controllerSideId = start.controllerSideId();
			pointData.captureProgress = start.captureProgress();
			pointData.advanceSideId = start.advanceSideId();
			data.startPoints.add(pointData);
		}
		if (battle.hasStarted()) {
			for (CapturePoint point : battle.getPointManager().getPoints()) {
				CapturePointData pointData = new CapturePointData();
				pointData.id = point.getId();
				pointData.controllerSideId = point.getController() != null ? point.getController().getId() : null;
				pointData.captureProgress = point.getCaptureProgress();
				data.livePoints.add(pointData);
			}
		}
		data.controlScores = new LinkedHashMap<>(battle.getControlScores());
		data.staffHold = battle.isStaffHold();
		data.firstBattleOfWar = battle.isFirstBattleOfWar();
		return data;
	}

	public static Battle fromData(BattleData data) {
		if (data == null || data.id == null || data.id.isBlank()) {
			return null;
		}
		Battle battle = new Battle(data.id);
		battle.restoreParticipants(data.participants);
		battle.setDisplayName(data.displayName);
		battle.setBattleType(parseBattleType(data.battleType));
		battle.setWarId(data.warId);
		battle.setOffensiveCoalition(CampaignSideRole.fromJson(data.offensiveCoalition));
		battle.setProvinceId(data.provinceId);
		battle.setTemplateName(data.templateName);
		battle.setFriendlyFire(data.friendlyFire);
		battle.setKeepInventory(data.keepInventory);
		// Files written before loot existed carry no key. Campaign raids are the only
		// battles that ship with it off, so derive the rest as on.
		battle.setLootEnabled(data.lootEnabled != null ? data.lootEnabled : !data.campaignRaid);
		battle.setManaRefillOnRespawn(data.manaRefillOnRespawn);
		battle.setTeleport(data.teleport);
		battle.setLocked(data.locked);
		battle.setLives(data.lives);
		battle.setLifeType(parseLifeType(data.lifeType));
		battle.setSequentialCapture(data.sequentialCapture);
		battle.setCapturePointsEnabled(data.capturePointsEnabled);
		battle.setControlVictory(!data.controlVictoryOff);
		battle.setCampaignRaid(data.campaignRaid);
		battle.setStarted(data.started);
		if (data.startedAt != null && !data.startedAt.isBlank()) {
			battle.setStartedAt(Instant.parse(data.startedAt));
		}
		battle.setContestDurationSeconds(data.contestDurationSeconds);
		battle.setContestHoldRemainingSeconds(data.contestHoldRemainingSeconds);
		battle.setDefenderRespawnMode(parseDefenderRespawnMode(data.defenderRespawnMode));
		battle.setDefenderLives(data.defenderLives);
		battle.setNavalVariant(data.navalVariant);
		battle.restoreSideCasualties(data.sideCasualties);
		battle.restoreForcedVehicles(data.forcedVehicles);
		battle.setAllVehiclesUsable(data.allVehiclesUsable);
		battle.setStats(data.stats);
		battle.setNavalSpawn(toLocation(data.navalSpawn));
		if (data.contestMin != null && data.contestMax != null) {
			battle.setContestArea(new ContestArea(data.contestMin, data.contestMax));
		}
		battle.setRaidTarget(data.raidTarget);

		for (BattleSideData sideData : java.util.Objects.requireNonNullElse(data.sides, List.<BattleSideData>of())) {
			BattleSide side = fromSideData(sideData, battle.getLives());
			if (side != null) {
				battle.addSide(side);
			}
		}
		for (CapturePointData pointData : java.util.Objects.requireNonNullElse(data.points, List.<CapturePointData>of())) {
			CapturePoint point = fromPointData(pointData, battle);
			if (point != null) {
				battle.addPoint(point);
			}
		}
		battle.getPointManager().setPoints(battle.getPoints());
		restoreLivePoints(battle, data.livePoints);
		battle.restoreControlScores(data.controlScores);
		List<Battle.PointStart> starts = new ArrayList<>();
		for (CapturePointData start : java.util.Objects.requireNonNullElse(data.startPoints, List.<CapturePointData>of())) {
			if (start != null && start.id != null) {
				starts.add(new Battle.PointStart(start.id, start.controllerSideId, start.captureProgress, start.advanceSideId));
			}
		}
		battle.setPointStarts(starts);
		battle.setStaffHold(data.staffHold);
		battle.setFirstBattleOfWar(data.firstBattleOfWar);
		return battle;
	}

	private static BattleSideData toSideData(BattleSide side) {
		BattleSideData data = new BattleSideData();
		data.id = side.getId();
		data.spawn = BattleLocation.fromBukkitLocation(side.getSpawn());
		data.jail = BattleLocation.fromBukkitLocation(side.getJail());
		for (Location respawn : side.getRespawnPoints()) {
			BattleLocation location = BattleLocation.fromBukkitLocation(respawn);
			if (location != null) {
				data.respawnPoints.add(location);
			}
		}
		data.lives = side.getLives();
		data.maxLives = side.getMaxLives();
		data.startLives = side.getStartLives();
		data.forces = side.hasForces() ? side.getForces() : null;
		data.livesOverride = side.getLivesOverride();
		data.lifeType = side.getLt() != null ? side.getLt().name() : LifeType.COLLECTIVE.name();
		for (Warband warband : side.getBands()) {
			if (warband != null) {
				data.warbandIds.add(warband.getId());
			}
		}
		for (String unread : side.getUnreadBandIds()) {
			if (!data.warbandIds.contains(unread)) data.warbandIds.add(unread);
		}
		return data;
	}

	private static BattleSide fromSideData(BattleSideData data, int defaultLives) {
		if (data == null || data.id == null) {
			return null;
		}
		LifeType lifeType = parseLifeType(data.lifeType);
		int initialLives = data.maxLives > 0 ? data.maxLives : defaultLives;
		BattleSide side = new BattleSide(data.id, lifeType, initialLives);
		side.setSpawn(toLocation(data.spawn));
		side.setJail(toLocation(data.jail));
		for (BattleLocation respawn : java.util.Objects.requireNonNullElse(data.respawnPoints, List.<BattleLocation>of())) {
			Location location = toLocation(respawn);
			if (location != null) {
				side.addRespawnPoint(location);
			}
		}
		int lives = data.lives;
		int maxLives = data.maxLives > 0 ? data.maxLives : lives;
		side.restoreLives(lives, maxLives);
		side.setStartLives(data.startLives);
		side.setForces(data.forces);
		side.setLivesOverride(data.livesOverride);
		return side;
	}

	private static CapturePointData toPointData(CapturePoint point) {
		CapturePointData data = new CapturePointData();
		data.id = point.getId();
		data.location = BattleLocation.fromBukkitLocation(point.getLoc());
		data.controllerSideId = point.getController() != null ? point.getController().getId() : null;
		data.captureProgress = point.getCaptureProgress();
		data.sequenceIndex = point.getSequenceIndex();
		data.advanceSideId = point.getAdvanceSideId();
		return data;
	}

	/** A running battle picks up its points where they stood, not where they started. */
	private static void restoreLivePoints(Battle battle, List<CapturePointData> live) {
		for (CapturePointData state : java.util.Objects.requireNonNullElse(live, List.<CapturePointData>of())) {
			if (state == null || state.id == null) {
				continue;
			}
			for (CapturePoint point : battle.getPointManager().getPoints()) {
				if (!point.getId().equalsIgnoreCase(state.id)) {
					continue;
				}
				BattleSide controller = state.controllerSideId == null ? null : battle.getSideById(state.controllerSideId);
				if (controller != null) {
					point.setController(controller);
				}
				point.setCaptureProgress(state.captureProgress);
			}
		}
	}

	private static CapturePoint fromPointData(CapturePointData data, Battle battle) {
		if (data == null || data.id == null || data.location == null) {
			return null;
		}
		Location location = toLocation(data.location);
		if (location == null) {
			return null;
		}
		BattleSide controller = data.controllerSideId != null
				? battle.getSideById(data.controllerSideId)
				: null;
		if (controller == null && !battle.getSides().isEmpty()) {
			controller = battle.getSides().get(0);
		}
		CapturePoint point = new CapturePoint(data.id, location, controller, data.captureProgress);
		point.setSequenceIndex(data.sequenceIndex);
		point.setAdvanceSideId(data.advanceSideId);
		if (data.controllerSideId != null) {
			BattleSide resolved = battle.getSideById(data.controllerSideId);
			if (resolved != null) {
				point.setController(resolved);
			}
		}
		return point;
	}

	private static Location toLocation(BattleLocation location) {
		return location != null ? location.toBukkitLocation() : null;
	}

	private static BattleType parseBattleType(String value) {
		return BattleType.fromJson(value);
	}

	private static LifeType parseLifeType(String value) {
		if (value == null || value.isBlank()) {
			return LifeType.COLLECTIVE;
		}
		try {
			return LifeType.valueOf(value.toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return LifeType.COLLECTIVE;
		}
	}

	private static DefenderRespawnMode parseDefenderRespawnMode(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return DefenderRespawnMode.valueOf(value.toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
