package net.tfminecraft.simplefactions.war.battle.ui;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyLedger;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;

/** The {@code /battle info} chat summary: state, timers, and each side's lives and soldiers. */
public final class BattleInfoFormatter {
	private BattleInfoFormatter() {}

	public static List<Reply> lines(Battle battle, Instant now) {
		List<Reply> lines = new ArrayList<>();
		String type = battle.getBattleType() == null ? "battle" : battle.getBattleType().name().toLowerCase(Locale.ROOT);
		List<String> details = new ArrayList<>(List.of(battle.getId(), type));
		if (battle.getWarId() != null) {
			details.add(Texts.word("battle.admin.info.war", "id", battle.getWarId()));
		}
		if (battle.getProvinceId() != null) {
			details.add(Texts.word("battle.admin.info.province", "id", battle.getProvinceId()));
		}
		lines.add(Reply.of("battle.admin.info.heading", "battle", Texts.name(battle.getDisplayName()),
				"details", String.join(", ", details)));
		lines.add(state(battle, now));
		String timeLeft = timeLeft(battle, now);
		if (timeLeft != null) {
			lines.add(Reply.of("battle.admin.info.time-cap", "time", timeLeft));
		}
		if (battle.hasStarted() && battle.getBattleType() == BattleType.SIEGE) {
			lines.add(Reply.of("battle.admin.info.siege", "seconds", battle.getContestHoldRemainingSeconds()));
		}
		Map<String, Integer> casualties = BattleCasualtyLedger.getSideCasualties(battle);
		for (BattleSide side : battle.getSides()) {
			int online = 0;
			for (Warband band : side.getBands()) {
				online += band.getPlayers().size();
			}
			String max = side.getMaxLives() > 0 ? "/" + side.getMaxLives() : "";
			lines.add(Reply.of("battle.admin.info.side", "side", side.getId(), "lives", side.getLives() + max,
					"online", online, "members", side.getAllParticipants(),
					"casualties", casualties.getOrDefault(side.getId().toLowerCase(Locale.ROOT), 0)));
		}
		for (CapturePoint point : battle.getPoints()) {
			BattleSide controller = point.getController();
			lines.add(controller == null ? Reply.of("battle.admin.info.point-free", "point", point.getId())
					: Reply.of("battle.admin.info.point", "point", point.getId(), "side", controller.getId(),
							"progress", point.getCaptureProgress()));
		}
		return lines;
	}

	private static Reply state(Battle battle, Instant now) {
		if (battle.hasStarted()) {
			Instant started = battle.getStartedAt();
			return started == null ? Reply.of("battle.admin.info.running")
					: Reply.of("battle.admin.info.running-for", "time", minutes(Duration.between(started, now)));
		}
		return Reply.of(battle.isStaffHold() ? "battle.admin.info.on-hold" : "battle.admin.info.not-started");
	}

	private static String timeLeft(Battle battle, Instant now) {
		if (!battle.hasStarted() || battle.getWarId() == null || battle.getStartedAt() == null
				|| !Cache.battleTimeCapEnabled || Cache.battleTimeCapMinutes <= 0
				|| (battle.getBattleType() != BattleType.FIELD && battle.getBattleType() != BattleType.SIEGE)) {
			return null;
		}
		Instant deadline = battle.getStartedAt().plusSeconds(Cache.battleTimeCapMinutes * 60L);
		return minutes(Duration.between(now, deadline));
	}

	private static String minutes(Duration duration) {
		long seconds = Math.max(0, duration.getSeconds());
		return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
	}
}
