package net.tfminecraft.simplefactions.war.history;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.war.actions.WarActions;

/** {@code /war admin history status|upload-battles}. */
public final class WarHistoryAdmin {
	public static final Reply USAGE = Reply.of("war.admin.history.usage");
	public static final String UPLOAD_RISK =
			"sends every archived war battle to the website, where it shows on the public war pages.";

	private WarHistoryAdmin() {
	}

	/** {@code args} start at {@code admin}. */
	public static void handle(Player player, String[] args) {
		String action = args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : "";
		switch (action) {
			case "status" -> statusLines().forEach(line -> line.send(player));
			case "upload-battles" -> upload(player);
			default -> USAGE.send(player);
		}
	}

	private static void upload(Player player) {
		if (!WarHistory.isRecording()) {
			Texts.send(player, "war.admin.history.not-recording");
			return;
		}
		Texts.send(player, "war.admin.history.queueing");
		WarHistory.queueArchive(SimpleFactions.plugin, queued -> Texts.send(player, "war.admin.history.queued",
				"count", queued));
	}

	static List<Reply> statusLines() {
		List<Reply> lines = new ArrayList<>();
		WarHistorySender.Status status = WarHistory.status();
		lines.add(Reply.of(Cache.warHistoryEnabled ? "war.admin.history.status-on" : "war.admin.history.status-off"));
		if (status == null) {
			lines.add(Reply.of("war.admin.history.not-started"));
		} else {
			lines.add(Reply.of("war.admin.history.waiting", "events", status.events(),
					"battles", status.battles()));
			lines.add(Reply.of("war.admin.history.last-sent",
					"time", status.lastSuccess() == null ? "never this run" : status.lastSuccess()));
			if (status.lastError() != null) {
				lines.add(Reply.of("war.admin.history.last-error", "error", status.lastError(), "time", String.valueOf(status.lastErrorAt())));
			}
		}
		actionLines(lines);
		return lines;
	}

	/** The website's votes and call to arms answers, applied here. */
	private static void actionLines(List<Reply> lines) {
		lines.add(Reply.of(Cache.warActionsEnabled ? "war.admin.history.actions-on" : "war.admin.history.actions-off"));
		var actions = WarActions.status();
		if (actions == null) {
			lines.add(Reply.of("war.admin.history.not-polling"));
			return;
		}
		lines.add(Reply.of("war.admin.history.applied", "applied", actions.appliedThisRun(),
				"remembered", actions.remembered(),
				"time", actions.lastPoll() == null ? "never this run" : actions.lastPoll()));
		if (actions.lastError() != null) {
			lines.add(Reply.of("war.admin.history.last-error", "error", actions.lastError(), "time", String.valueOf(actions.lastErrorAt())));
		}
	}
}
