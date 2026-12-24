package net.tfminecraft.simplefactions.war.campaign.admin;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.resolution.WarReparationsService;

public final class WarReparationsAdminService {
	public static final Reply USAGE =
			Reply.of("war.admin.reparations.usage");

	private WarReparationsAdminService() {}

	public record ApplyResult(boolean ok, Reply message) {}

	public static ApplyResult apply(String fromFactionId, String toFactionId, String percentArg, String daysArg) {
		if (fromFactionId == null || fromFactionId.isBlank() || toFactionId == null || toFactionId.isBlank()) {
			return new ApplyResult(false, USAGE);
		}
		Faction payer = FactionManager.getByString(fromFactionId);
		Faction payee = FactionManager.getByString(toFactionId);
		if (payer == null) {
			return new ApplyResult(false, Reply.of("war.admin.unknown-faction", "id", fromFactionId));
		}
		if (payee == null) {
			return new ApplyResult(false, Reply.of("war.admin.unknown-faction", "id", toFactionId));
		}

		double percent = Cache.warReparationsIncomePercent;
		int days = Cache.warReparationsDays;
		if (percentArg != null && !percentArg.isBlank()) {
			try {
				percent = Double.parseDouble(percentArg);
			} catch (NumberFormatException ignored) {
				return new ApplyResult(false, Reply.of("war.admin.reparations.bad-percent"));
			}
		}
		if (daysArg != null && !daysArg.isBlank()) {
			try {
				days = Integer.parseInt(daysArg);
			} catch (NumberFormatException ignored) {
				return new ApplyResult(false, Reply.of("war.admin.reparations.bad-days"));
			}
		}
		if (!Double.isFinite(percent) || percent <= 0 || days <= 0) {
			return new ApplyResult(false, Reply.of("war.admin.reparations.not-positive"));
		}

		if (!WarReparationsService.apply(payer, payee, percent, days)) {
			return new ApplyResult(false, Reply.of("war.admin.reparations.failed"));
		}
		Database database = new Database();
		for (Faction affected : WarReparationsService.payerAndVassals(payer)) {
			database.saveFaction(affected);
		}
		return new ApplyResult(
				true,
				Reply.of("war.admin.reparations.added", "payer", payer.getId(), "payee", payee.getId(),
						"percent", formatPercent(percent), "days", days));
	}

	private static String formatPercent(double percent) {
		if (percent == Math.rint(percent)) {
			return String.valueOf((long) percent);
		}
		return String.valueOf(percent);
	}
}
