package net.tfminecraft.simplefactions.laws;

import java.util.List;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;

public final class CanHaveLaw {
	private CanHaveLaw() {}

	public static boolean canHave(Faction faction, Law law) {
		return blockReason(faction, law) == null;
	}

	public static Reply blockReason(Faction faction, Law law) {
		if (law == null) {
			return Reply.of("law.unknown");
		}
		if (isCurrentInGroup(faction, law)) {
			return null;
		}
		Reply lockReason = lockReason(faction, law, System.currentTimeMillis());
		if (lockReason != null) {
			return lockReason;
		}
		Reply requirementReason = requirementsReason(faction, law);
		if (requirementReason != null) {
			return requirementReason;
		}
		Reply communityReason = communityReason(faction, law);
		if (communityReason != null) {
			return communityReason;
		}
		return compatibilityReason(faction, law);
	}

	/** Why the law's group cannot be switched yet, or null if it can. */
	public static Reply lockReason(Faction faction, Law law, long now) {
		if (faction == null || faction.getLawHandler() == null || law == null || law.getGroup() == null) {
			return null;
		}
		if (isCurrentInGroup(faction, law)) {
			return null;
		}
		LawGroup group = faction.getLawHandler().getGroup(law.getGroup());
		if (group == null) {
			return null;
		}
		long remaining = group.lockRemaining(now);
		if (remaining <= 0) {
			return null;
		}
		return Reply.of("law.locked", "time", formatRemaining(remaining));
	}

	public static String formatRemaining(long millis) {
		long minutes = Math.max(1, (millis + 59_999) / 60_000);
		long days = minutes / 1440;
		long hours = minutes % 1440 / 60;
		long mins = minutes % 60;
		if (days > 0) return days + "d " + hours + "h";
		if (hours > 0) return hours + "h " + mins + "m";
		return mins + "m";
	}

	private static boolean isCurrentInGroup(Faction faction, Law law) {
		Law current = currentInGroup(faction, law);
		return current != null && current.getId() != null && current.getId().equalsIgnoreCase(law.getId());
	}

	private static Law currentInGroup(Faction faction, Law law) {
		if (faction == null || faction.getLawHandler() == null || law.getGroup() == null) {
			return null;
		}
		LawGroup group = faction.getLawHandler().getGroup(law.getGroup());
		if (group == null) {
			return null;
		}
		return group.getCurrent();
	}

	private static Reply requirementsReason(Faction faction, Law law) {
		List<String> requirements = law.getRequirements();
		if (requirements == null || requirements.isEmpty()) {
			return null;
		}
		for (String line : requirements) {
			if (line == null || line.isBlank()) {
				continue;
			}
			Reply reason = requirementReason(faction, line.trim());
			if (reason != null) {
				return reason;
			}
		}
		return null;
	}

	private static Reply requirementReason(Faction faction, String line) {
		String[] parts = line.split("\\s+");
		String verb = parts[0].toLowerCase();
		if ("has_law".equals(verb)) {
			if (parts.length < 2) {
				return Reply.of("law.bad-requirement");
			}
			String id = parts[1];
			if (!hasCurrentLaw(faction, id)) {
				return Reply.of("law.requires", "law", id);
			}
			return null;
		}
		if ("not_law".equals(verb)) {
			if (parts.length < 2) {
				return Reply.of("law.bad-requirement");
			}
			String id = parts[1];
			if (hasCurrentLaw(faction, id)) {
				return Reply.of("law.excludes", "law", id);
			}
			return null;
		}
		return Reply.of("law.bad-requirement");
	}

	private static boolean hasCurrentLaw(Faction faction, String lawId) {
		if (faction == null || faction.getLawHandler() == null || lawId == null) {
			return false;
		}
		List<Law> current = faction.getLawHandler().getCurrentLaws();
		for (Law law : current) {
			if (law != null && law.getId() != null && law.getId().equalsIgnoreCase(lawId)) {
				return true;
			}
		}
		return false;
	}

	private static Reply communityReason(Faction faction, Law law) {
		if (faction == null || faction.getLawHandler() == null || law.getGroup() == null) {
			return null;
		}
		String group = law.getGroup();
		if (!group.equalsIgnoreCase("economy") && !group.equalsIgnoreCase("military")) {
			return null;
		}
		Law government = currentLaw(faction, "government");
		if (government == null || government.getId() == null || !government.getId().equalsIgnoreCase("community")) {
			return null;
		}
		if (law.getId() != null && law.getId().equalsIgnoreCase("decentralized")) {
			return null;
		}
		Law current = currentInGroup(faction, law);
		if (current != null && current.getId() != null && current.getId().equalsIgnoreCase("decentralized")) {
			return Reply.of("law.community-fixed");
		}
		return Reply.of("law.community-replaced");
	}

	private static Law currentLaw(Faction faction, String groupId) {
		LawGroup group = faction.getLawHandler().getGroup(groupId);
		if (group == null) return null;
		return group.getCurrent();
	}

	private static Reply compatibilityReason(Faction faction, Law law) {
		Law current = currentInGroup(faction, law);
		if (current == null || current.getId() == null) {
			return null;
		}
		if (law.getCompatibility(current.getId()) <= 0) {
			return Reply.of("law.incompatible");
		}
		return null;
	}
}
