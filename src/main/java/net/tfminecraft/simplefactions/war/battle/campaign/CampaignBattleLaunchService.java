package net.tfminecraft.simplefactions.war.battle.campaign;

import net.tfminecraft.simplefactions.identity.Members;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleFactory;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattlePlacementValidator;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.campaign.BattleNamingService;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.enums.CampaignBattleKind;
import net.tfminecraft.simplefactions.war.campaign.progression.AttackerNavalContestService;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignCapabilityService;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignOffensiveForfeitService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleAutoresolveService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.schedule.CampaignScheduleService;
import net.tfminecraft.simplefactions.war.campaign.schedule.ScheduledCampaignBattle;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;

public final class CampaignBattleLaunchService {
	private static final DateTimeFormatter SCHEDULED_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
			.withZone(BattleWindowService.SCHEDULE_ZONE);
	private static final Map<String, Reply> belligerentStartFailure = new ConcurrentHashMap<>();
	private static final Map<String, Reply> adminStartFailure = new ConcurrentHashMap<>();
	private static final java.util.Set<String> heldDueAlerts = ConcurrentHashMap.newKeySet();

	private CampaignBattleLaunchService() {
	}

	static void resetStartFailureAlertsForTests() {
		belligerentStartFailure.clear();
		adminStartFailure.clear();
		heldDueAlerts.clear();
	}

	public static Battle prepareScheduledBattle(War war) {
		if (war == null || !war.isActive()) {
			return null;
		}
		Battle existing = BattleManager.getByWarId(war.getId());
		if (existing != null) {
			Reply mismatch = preparedSiegeMismatch(war, existing);
			if (mismatch != null) {
				logWarning(mismatch.shipped());
				broadcastStartFailure(war, existing, mismatch);
				return null;
			}
			CampaignBattleRosterService.ensureEnrolled(war, existing);
			return existing;
		}

		Integer provinceId = war.getScheduledBattleProvinceId();
		if (provinceId == null) {
			provinceId = BattleScheduleService.resolveScheduledProvinceId(war);
		}
		if (provinceId == null) {
			return null;
		}

		Battle battle = createCampaignBattle(war, provinceId, false);
		alertStaffOfScheduledBattle(war, battle);
		return battle;
	}

	/** Simulated result. Does not create or start a live battle. */
	public static Battle launchAutoresolveBattle(War war) {
		if (war == null || !war.isActive()) {
			return null;
		}
		BattleAutoresolveService.resolve(war);
		return null;
	}

	public static boolean tryStartScheduledBattle(War war, Instant now) {
		if (war == null || !war.isActive() || now == null) {
			return false;
		}
		if (war.getBattleSchedulePhase() != BattleSchedulePhase.SCHEDULED) {
			return false;
		}
		Instant scheduledAt = war.getScheduledBattleAt();
		if (scheduledAt == null || now.isBefore(scheduledAt)) {
			return false;
		}

		Battle battle = BattleManager.getByWarId(war.getId());
		// A running battle was started by staff or an earlier tick; a held one waits for staff.
		if (battle != null && battle.hasStarted()) {
			return false;
		}
		if (battle != null && battle.isStaffHold()) {
			if (heldDueAlerts.add(battle.getId() + "@" + scheduledAt)) {
				logWarning(battle.getDisplayName() + " is due but on hold by staff.");
				sendToOnlineAdmins(Reply.of("battle.admin.notice-due-on-hold",
						"battle", Texts.name(battle.getDisplayName()), "id", war.getId()));
			}
			return false;
		}
		Reply mismatch = preparedSiegeMismatch(war, battle);
		if (mismatch != null) {
			logWarning(mismatch.shipped());
			broadcastStartFailure(war, battle, mismatch);
			return false;
		}

		Integer provinceId = war.getScheduledBattleProvinceId();
		if (provinceId == null) {
			provinceId = BattleScheduleService.resolveScheduledProvinceId(war);
		}
		if (provinceId != null
				&& CampaignOffensiveForfeitService.applyIfBattleOffensiveCannotAttack(war, provinceId)) {
			return true;
		}
		if (provinceId != null
				&& AttackerNavalContestService.applyIfAttackerHasNoBerthedNavy(war, provinceId)) {
			return true;
		}

		if (battle == null) {
			battle = prepareScheduledBattle(war);
		}
		Reply startError = startPreparedBattle(war, battle);
		if (startError != null) {
			if (broadcastStartFailure(war, battle, startError)) {
				logWarning("Could not start scheduled battle: " + startError.shipped());
			}
			return false;
		}
		return true;
	}

	/** Returns null on success, or why it cannot start. */
	public static Reply startPreparedBattle(War war, Battle battle) {
		if (battle == null) {
			return Reply.of("battle.start.no-battle");
		}
		if (battle.hasStarted()) {
			return Reply.of("battle.start.already-started");
		}
		Reply mismatch = preparedSiegeMismatch(war, battle);
		if (mismatch != null) return mismatch;
		CampaignBattleRosterService.ensureEnrolledForced(war, battle);
		Reply error = battle.start();
		if (error == null) {
			clearStartFailureAlerts(war, battle.getId());
			war.setFirstBattleStarted(true);
			WarManager.persist(war);
		}
		return error;
	}

	/** Keep saved staff placement intact until an administrator explicitly resets a migrated siege. */
	private static Reply preparedSiegeMismatch(War war, Battle battle) {
		if (war == null || battle == null || battle.hasStarted()) return null;
		ScheduledCampaignBattle slot = CampaignScheduleService.currentSlot(war).orElse(null);
		if (slot != null && slot.kind() == CampaignBattleKind.SIEGE
				&& (!java.util.Objects.equals(battle.getProvinceId(), slot.provinceId())
						|| battle.getBattleType() != BattleType.SIEGE)) {
			return Reply.of("battle.start.siege-moved");
		}
		return null;
	}

	private static Battle createCampaignBattle(War war, int provinceId, boolean immediateStart) {
		ScheduledCampaignBattle slot = CampaignScheduleService.currentSlot(war)
				.filter(current -> current.provinceId() == provinceId)
				.orElse(null);
		BattleType type = CampaignBattleTypeResolver.resolve(war, slot);
		String battleId = campaignBattleId(war.getId(), provinceId);
		// A replacement battle reuses the id, so its first failure must alert again.
		clearStartFailureAlerts(war, battleId);

		Battle battle = BattleFactory.createBlank(type, battleId);
		battle.setWarId(war.getId());
		battle.setProvinceId(provinceId);
		battle.setOffensiveCoalition(CampaignCapabilityService.battleOffensiveCoalition(war));
		battle.setLocked(false);
		battle.setTeleport(true);
		BattleFactory.applyCampaignDefault(battle);
		if (slot != null
				&& (slot.kind() == CampaignBattleKind.NAVAL
						|| slot.kind() == CampaignBattleKind.NAVAL_INVASION)) {
			battle.setNavalVariant(true);
		}
		BattleNamingService.applyCampaignName(battle, war, provinceId, type, slot);
		BattleManager.addBattle(battle);
		CampaignBattleRosterService.ensureEnrolled(war, battle);
		BattlePersistenceService.persistBattle(battle);
		return battle;
	}

	static String campaignBattleId(int warId, int provinceId) {
		return "campaign_w" + warId + "_p" + provinceId;
	}

	static boolean broadcastStartFailure(War war, Battle battle, Reply error) {
		Object battleName = battle != null ? Texts.name(battle.getDisplayName()) : Reply.of("battle.campaign.unnamed");
		String key = failureKey(war, battle);
		if (belligerentStartFailure.putIfAbsent(key, error) == null) {
			broadcastToBelligerents(war,
					Reply.of("battle.campaign.could-not-start", "battle", battleName, "reason", error));
		}
		Reply previousAdmin = adminStartFailure.put(key, error);
		if (!error.equals(previousAdmin)) {
			sendToOnlineAdmins(
					Reply.of("battle.admin.notice-could-not-start", "battle", battleName, "reason", error));
			return true;
		}
		return false;
	}

	private static void clearStartFailureAlerts(War war, String battleId) {
		String key = battleId.toLowerCase(Locale.ROOT);
		belligerentStartFailure.remove(key);
		adminStartFailure.remove(key);
		String warKey = failureKey(war, null);
		belligerentStartFailure.remove(warKey);
		adminStartFailure.remove(warKey);
	}

	private static String failureKey(War war, Battle battle) {
		if (battle != null && battle.getId() != null && !battle.getId().isBlank()) {
			return battle.getId().toLowerCase(Locale.ROOT);
		}
		return war != null ? "war-" + war.getId() : "unknown";
	}

	private static void alertStaffOfScheduledBattle(War war, Battle battle) {
		List<Reply> missing = BattlePlacementValidator.validate(battle);
		Instant scheduledAt = war != null ? war.getScheduledBattleAt() : null;
		String type = scheduledBattleTypeLabel(battle);
		String missingInLog = missing.isEmpty() ? "none"
				: missing.stream().map(Reply::shipped).collect(Collectors.joining("; "));
		logWarning(battle.getDisplayName()
				+ " (" + type + ") province " + battle.getProvinceId()
				+ " at " + (scheduledAt == null ? "unscheduled" : formatScheduledTime(scheduledAt))
				+ ". Still missing: " + missingInLog);
		sendToOnlineAdmins(Reply.of("battle.admin.notice-scheduled", "battle", Texts.name(battle.getDisplayName()),
				"type", type, "province", battle.getProvinceId(),
				"time", scheduledAt == null ? Reply.of("battle.admin.unscheduled") : formatScheduledTime(scheduledAt),
				"missing", missing.isEmpty() ? Reply.of("battle.admin.nothing-missing")
						: missing.stream().map(Reply::plain).collect(Collectors.joining("; "))));
	}

	static String scheduledBattleTypeLabel(Battle battle) {
		if (battle != null && battle.isNavalVariant()) {
			return "naval";
		}
		if (battle != null && battle.getBattleType() == BattleType.SIEGE) {
			return "siege";
		}
		return "field";
	}

	static String formatScheduledTime(Instant scheduledAt) {
		return SCHEDULED_TIME.format(scheduledAt) + " CET";
	}

	private static void logWarning(String plain) {
		Logger logger = SimpleFactions.plugin != null ? SimpleFactions.plugin.getLogger() : null;
		if (logger == null) {
			logger = Bukkit.getLogger();
		}
		if (logger != null) {
			logger.warning("[SimpleFactions] " + plain);
		}
	}

	private static void sendToOnlineAdmins(Reply message) {
		for (Player player : Bukkit.getOnlinePlayers()) {
			if (player != null && player.isOnline() && Permissions.isAdmin(player)) {
				message.send(player);
			}
		}
	}

	private static void broadcastToBelligerents(War war, Reply message) {
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(war.getAttackers())) {
			Player player = Members.player(memberName);
			if (player != null && player.isOnline()) {
				message.send(player);
			}
		}
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(war.getDefenders())) {
			Player player = Members.player(memberName);
			if (player != null && player.isOnline()) {
				message.send(player);
			}
		}
	}
}
