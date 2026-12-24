package net.tfminecraft.simplefactions.government.movement.admin;

import java.util.ArrayList;
import java.util.List;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarStartService;
import net.tfminecraft.simplefactions.government.movement.Movement;
import net.tfminecraft.simplefactions.government.movement.MovementOutcomeService;
import net.tfminecraft.simplefactions.government.movement.MovementOutcomeSource;
import net.tfminecraft.simplefactions.government.movement.Pool;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;

public final class MovementAdminService {
	public static final Reply USAGE = Reply.of("movement.admin.usage");
	public static final Reply JOIN_USAGE = Reply.of("movement.admin.usage-join");
	public static final Reply LEAVE_USAGE = Reply.of("movement.admin.usage-leave");
	public static final Reply DEMANDS_USAGE = Reply.of("movement.admin.usage-demands");
	public static final Reply TARGET_USAGE = Reply.of("movement.admin.usage-target");

	private MovementAdminService() {}

	public record Result(boolean ok, Reply message) {}

	public static List<Reply> listLines() {
		List<Reply> lines = new ArrayList<>();
		if (FactionManager.factions == null || FactionManager.factions.isEmpty()) {
			lines.add(Reply.of("movement.admin.none"));
			return lines;
		}
		for (Faction faction : FactionManager.factions) {
			if (faction == null) {
				continue;
			}
			for (Movement movement : faction.getGovernment().getMovements()) {
				if (movement == null) {
					continue;
				}
				lines.add(formatListLine(faction, movement));
			}
		}
		if (lines.isEmpty()) {
			lines.add(Reply.of("movement.admin.none"));
		}
		return lines;
	}

	public static Result joinSupporter(String movementId, String memberType, String targetId) {
		return mutateMember(true, movementId, null, memberType, targetId);
	}

	public static Result leaveSupporter(String movementId, String memberType, String targetId) {
		return mutateMember(false, movementId, null, memberType, targetId);
	}

	public static Result joinCause(String movementId, String causeIndex, String memberType, String targetId) {
		return mutateMember(true, movementId, causeIndex, memberType, targetId);
	}

	public static Result leaveCause(String movementId, String causeIndex, String memberType, String targetId) {
		return mutateMember(false, movementId, causeIndex, memberType, targetId);
	}

	public static Result joinBacker(String movementId, String factionId) {
		return mutateBacker(true, movementId, factionId);
	}

	public static Result leaveBacker(String movementId, String factionId) {
		return mutateBacker(false, movementId, factionId);
	}

	public static Result demands(String movementId, String outcome) {
		Movement movement = resolveMovement(movementId);
		if (movement == null) {
			return new Result(false, Reply.of("movement.admin.unknown", "id", movementId));
		}
		if (outcome == null) {
			return new Result(false, DEMANDS_USAGE);
		}
		Reply missingTarget = missingTargetReason(movement);
		if (missingTarget != null) {
			return new Result(false, missingTarget);
		}
		if (outcome.equalsIgnoreCase("accept")) {
			LogManager.movement(
					"ADMIN_DEMANDS_ACCEPT movementId=%s faction=%s power=%.1f",
					movement.getId(),
					movement.getFaction() != null ? movement.getFaction().getId() : "-",
					movement.getPower());
			MovementOutcomeService.apply(movement, MovementOutcomeSource.ACCEPTED);
			persist(movement);
			return new Result(true, Reply.of("movement.admin.demands-accepted", "id", movement.getId()));
		}
		if (outcome.equalsIgnoreCase("reject") || outcome.equalsIgnoreCase("decline")) {
			LogManager.movement(
					"ADMIN_DEMANDS_REJECT movementId=%s faction=%s power=%.1f",
					movement.getId(),
					movement.getFaction() != null ? movement.getFaction().getId() : "-",
					movement.getPower());
			Reply error = CivilWarStartService.start(movement, true);
			if (error != null) {
				return new Result(false, error);
			}
			persist(movement);
			return new Result(true, Reply.of("movement.admin.demands-rejected", "id", movement.getId()));
		}
		return new Result(false, DEMANDS_USAGE);
	}

	public static Result target(String movementId, String causeIndex, String player) {
		Movement movement = resolveMovement(movementId);
		if (movement == null) {
			return new Result(false, Reply.of("movement.admin.unknown", "id", movementId));
		}
		if (movement.isFrozen()) {
			return new Result(false, Reply.of("movement.admin.frozen"));
		}
		Cause cause = resolveCause(movement, causeIndex);
		if (cause == null) {
			return new Result(false, Reply.of("movement.admin.unknown-cause", "index", causeIndex));
		}
		if (cause.getProposal() == null || !cause.getProposal().isPoliticalActionProposal()
				|| cause.getProposal().getPoliticalAction().getAction()
						!= net.tfminecraft.simplefactions.government.movement.Action.CHANGE_LEADER) {
			return new Result(false, Reply.of("movement.admin.no-wanted-leader"));
		}
		if (player == null || player.isBlank()) {
			return new Result(false, TARGET_USAGE);
		}
		Faction host = movement.getFaction();
		String key = host == null ? null : memberKey(host.getMembers(), player);
		if (key == null || !host.canBecomeLeader(key)) {
			return new Result(false, Reply.of("movement.admin.not-eligible", "player", player));
		}
		cause.getProposal().setTarget(key);
		persist(movement);
		return new Result(true, Reply.of("movement.admin.target-set",
				"id", movement.getId(), "index", causeIndex, "player", Members.display(key)));
	}

	private static Reply missingTargetReason(Movement movement) {
		for (Cause cause : movement.getCauses()) {
			if (cause == null) {
				continue;
			}
			if (cause.getProposal().isPoliticalActionProposal() && cause.getProposal().needsTarget()) {
				if (!cause.getProposal().hasTarget()) return Reply.of("movement.admin.target-missing");
				if (!cause.getProposal().checkTarget()) return Reply.of("movement.admin.target-invalid");
			}
		}
		return null;
	}

	private static Result mutateMember(
			boolean joining,
			String movementId,
			String causeIndex,
			String memberType,
			String targetId) {
		Movement movement = resolveMovement(movementId);
		if (movement == null) {
			return new Result(false, Reply.of("movement.admin.unknown", "id", movementId));
		}
		Cause cause = null;
		if (causeIndex != null) {
			cause = resolveCause(movement, causeIndex);
			if (cause == null) {
				return new Result(false, Reply.of("movement.admin.unknown-cause", "index", causeIndex));
			}
		}
		Object obj = resolveMember(movement, cause, memberType, targetId);
		if (obj == null) {
			return new Result(false, Reply.of("movement.admin.unknown-member", "type", memberType, "target", targetId));
		}
		if (joining) {
			return joinMember(movement, cause, obj, memberType, targetId);
		}
		return leaveMember(movement, cause, obj, memberType, targetId);
	}

	private static Result mutateBacker(boolean joining, String movementId, String factionId) {
		Movement movement = resolveMovement(movementId);
		if (movement == null) {
			return new Result(false, Reply.of("movement.admin.unknown", "id", movementId));
		}
		if (factionId == null || factionId.isBlank()) {
			return new Result(false, joining ? JOIN_USAGE : LEAVE_USAGE);
		}
		Faction backer = FactionManager.getByString(factionId);
		if (backer == null) {
			return new Result(false, Reply.of("movement.admin.unknown-faction", "faction", factionId));
		}
		if (joining) {
			if (movement.isFrozen()) {
				return new Result(false, Reply.of("movement.admin.frozen"));
			}
			if (movement.getForeignBackers().contains(backer)) {
				return new Result(false, Reply.of("movement.admin.already-backer"));
			}
			Reply block = movement.foreignBackerBlockReason(backer, true);
			if (block != null) {
				return new Result(false, block);
			}
			movement.joinAsForeignBacker(backer);
			persist(movement);
			return new Result(true, Reply.of("movement.admin.backer-added", "faction", backer.getId(), "id", movement.getId()));
		}
		if (!movement.getForeignBackers().contains(backer)) {
			return new Result(false, Reply.of("movement.admin.not-backer"));
		}
		movement.leaveAsForeignBacker(backer);
		persist(movement);
		return new Result(true, Reply.of("movement.admin.backer-removed", "faction", backer.getId(), "id", movement.getId()));
	}

	private static Result joinMember(Movement movement, Cause cause, Object obj, String type, String target) {
		if (movement.isFrozen()) {
			return new Result(false, Reply.of("movement.admin.frozen"));
		}
		if (isPresent(movement, cause, obj)) {
			return new Result(false, Reply.of("movement.admin.already-in"));
		}
		Reply block = movement.joinBlockReason(obj, cause, true);
		if (block != null) {
			return new Result(false, block);
		}
		movement.join(obj, cause);
		if (!isPresent(movement, cause, obj)) {
			return new Result(false, Reply.of("movement.admin.not-added"));
		}
		persist(movement);
		Reply where = where(cause);
		return new Result(true, Reply.of("movement.admin.added",
				"type", type, "target", target, "id", movement.getId(), "where", where));
	}

	private static Result leaveMember(Movement movement, Cause cause, Object obj, String type, String target) {
		if (!isPresent(movement, cause, obj)) {
			return new Result(false, Reply.of("movement.admin.not-in"));
		}
		movement.leave(obj, cause);
		persist(movement);
		Reply where = where(cause);
		return new Result(true, Reply.of("movement.admin.removed",
				"type", type, "target", target, "id", movement.getId(), "where", where));
	}

	private static Reply where(Cause cause) {
		return cause == null ? Reply.of("movement.admin.where-supporters")
				: Reply.of("movement.admin.where-cause", "index", cause.getIndex());
	}

	private static Movement resolveMovement(String movementId) {
		if (movementId == null || movementId.isBlank()) {
			return null;
		}
		return FactionManager.getMovementById(movementId);
	}

	private static Cause resolveCause(Movement movement, String indexArg) {
		try {
			int index = Integer.parseInt(indexArg);
			if (index < 0 || index >= movement.getCauses().size()) {
				return null;
			}
			return movement.getCauses().get(index);
		} catch (NumberFormatException ignored) {
			return null;
		}
	}

	private static Object resolveMember(Movement movement, Cause cause, String type, String target) {
		if (type == null || target == null || target.isBlank()) {
			return null;
		}
		return switch (type.toLowerCase(java.util.Locale.ROOT)) {
			case "citizen" -> memberKey(citizenCandidates(movement, cause), target);
			case "guild" -> FactionManager.getGuildByString(target);
			case "vassal" -> FactionManager.getByString(target);
			default -> null;
		};
	}

	/** Current pool citizens plus the host's members, so staff can remove a citizen who has since left. */
	private static List<String> citizenCandidates(Movement movement, Cause cause) {
		Pool pool = cause == null ? movement.getSupporters() : cause.getPool();
		List<String> keys = new ArrayList<>(pool.getCitizens());
		if (movement.getFaction() != null) keys.addAll(movement.getFaction().getCompleteMemberList());
		return keys;
	}

	/** A member key typed as-is, or found by Minecraft or character name. */
	static String memberKey(List<String> keys, String input) {
		if (keys.contains(input)) return input;
		return Members.find(keys, input);
	}

	private static boolean isPresent(Movement movement, Cause cause, Object obj) {
		Pool pool = cause == null ? movement.getSupporters() : cause.getPool();
		if (obj instanceof String citizen) {
			return pool.getCitizens().contains(citizen);
		}
		if (obj instanceof Guild guild) {
			return pool.getGuilds().contains(guild);
		}
		return pool.getFactions().contains((Faction) obj);
	}

	private static Reply formatListLine(Faction host, Movement movement) {
		String leader = movement.getLeader() == null ? "None" : Members.display(movement.getLeader());
		String phase = movement.getPhase() == null ? "-" : movement.getPhase().name();
		int supporters = movement.getSupporters() == null ? 0 : movement.getSupporters().getAllMembers().size();
		int backers = movement.getForeignBackers() == null ? 0 : movement.getForeignBackers().size();
		return Reply.of("movement.admin.line",
				"id", movement.getId(), "host", host.getId(), "leader", leader, "phase", phase,
				"frozen", movement.isFrozen(), "causes", movement.getCauses().size(),
				"supporters", supporters, "backers", backers);
	}

	private static void persist(Movement movement) {
		Faction host = movement.getFaction();
		if (host != null) {
			new Database().saveFaction(host);
		}
	}

	public static List<String> allMovementIds() {
		List<String> ids = new ArrayList<>();
		if (FactionManager.factions == null) {
			return ids;
		}
		for (Faction faction : FactionManager.factions) {
			if (faction == null) {
				continue;
			}
			for (Movement movement : faction.getGovernment().getMovements()) {
				if (movement != null && movement.getId() != null) {
					ids.add(movement.getId());
				}
			}
		}
		return ids;
	}

	public static List<String> hostCitizenNames(Movement movement) {
		Faction host = movement.getFaction();
		if (host == null || host.getOrCreateMainGuild() == null || host.getOrCreateMainGuild().getMembers() == null) {
			return List.of();
		}
		return Members.display(host.getOrCreateMainGuild().getMembers());
	}

	public static List<String> hostGuildIds(Movement movement) {
		List<String> ids = new ArrayList<>();
		Faction host = movement.getFaction();
		if (host == null || host.getGuildHandler() == null) {
			return ids;
		}
		for (Guild guild : host.getGuildHandler().getGuilds()) {
			if (guild == null || guild.isBase() || guild.getId() == null) {
				continue;
			}
			ids.add(guild.getId());
		}
		return ids;
	}

	public static List<String> hostSubjectIds(Movement movement) {
		List<String> ids = new ArrayList<>();
		Faction host = movement.getFaction();
		if (host == null || host.getSubjects() == null) {
			return ids;
		}
		for (Faction subject : host.getSubjects()) {
			if (subject != null && subject.getId() != null) {
				ids.add(subject.getId());
			}
		}
		return ids;
	}

	public static List<String> otherFactionIds(Movement movement) {
		List<String> ids = new ArrayList<>();
		Faction host = movement.getFaction();
		String hostId = host == null ? null : host.getId();
		if (FactionManager.factions == null) {
			return ids;
		}
		for (Faction faction : FactionManager.factions) {
			if (faction == null || faction.getId() == null) {
				continue;
			}
			if (hostId != null && faction.getId().equalsIgnoreCase(hostId)) {
				continue;
			}
			ids.add(faction.getId());
		}
		return ids;
	}

	public static List<String> wantedLeaderNames(Movement movement) {
		List<String> names = new ArrayList<>();
		Faction host = movement == null ? null : movement.getFaction();
		if (host == null || host.getMembers() == null) {
			return names;
		}
		for (String member : host.getMembers()) {
			if (host.canBecomeLeader(member)) {
				names.add(Members.display(member));
			}
		}
		return names;
	}

	public static List<String> causeIndices(Movement movement) {
		List<String> indices = new ArrayList<>();
		for (int i = 0; i < movement.getCauses().size(); i++) {
			indices.add(String.valueOf(i));
		}
		return indices;
	}
}
