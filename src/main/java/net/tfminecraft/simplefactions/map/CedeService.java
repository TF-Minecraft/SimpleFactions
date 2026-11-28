package net.tfminecraft.simplefactions.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.installation.InstallationTransferService;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.RequestManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.request.CedeRequest;
import net.tfminecraft.simplefactions.tiers.CountyLand;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;

/**
 * A vassal hands one of its provinces to its overlord, who accepts it. The province moves with its
 * installations, without passing through unclaimed hands, as long as it connects to the overlord's
 * realm and the vassal's remaining land stays connected to the vassal's capital.
 */
public final class CedeService {
	static final String NOT_A_VASSAL = "§cOnly a vassal can cede land, and only to its overlord.";
	static final String NO_LONGER_VALID = "§cThat offer of land is no longer valid.";

	private CedeService() {
	}

	/** Offers the province {@code vassal}'s leader stands in to the vassal's overlord. */
	public static void request(Player p, Faction vassal, int province) {
		Faction overlord = FactionManager.getByString(RelationManager.getOverlord(vassal));
		String problem = problem(vassal, overlord, province);
		if (problem != null) {
			p.sendMessage(problem);
			return;
		}
		Player leader = Members.player(overlord.getLeader());
		if (leader == null) {
			p.sendMessage("§cThe leader of " + overlord.getName() + " §cis not online");
			return;
		}
		if (RequestManager.hasRequest(leader)) {
			p.sendMessage("§cThe target is already considering another request.");
			return;
		}
		leader.sendMessage(vassal.getName() + " §7offers to cede province §f" + province + " §7to you");
		leader.sendMessage("§7Type §a/faction accept §7to accept");
		leader.sendMessage("§7Request will time out in 60 seconds");
		p.sendMessage("§aOffered province " + province + " §ato " + overlord.getName());
		RequestManager.addRequest(p, leader, new CedeRequest(vassal, overlord, province));
	}

	/** The overlord's leader takes the offered province, if nothing has changed that forbids it. */
	public static void accept(Player p) {
		if (!(RequestManager.getRequest(p) instanceof CedeRequest req)) return;
		Faction vassal = req.getVassal();
		Faction overlord = req.getOverlord();
		int province = req.getProvince();
		if (FactionManager.getByLeader(Members.key(p)) != overlord
				|| FactionManager.getByString(vassal.getId()) != vassal
				|| FactionManager.getByString(overlord.getId()) != overlord) {
			p.sendMessage(NO_LONGER_VALID);
			return;
		}
		String problem = problem(vassal, overlord, province);
		if (problem != null) {
			p.sendMessage(problem);
			return;
		}
		InstallationTransferService.transfer(vassal, overlord, province);
		// Gain it before the vassal loses it, so land that connected through it stays connected.
		overlord.addProvince(province);
		FactionManager.getMap().unclaim(null, vassal, province);
		p.sendMessage("§aProvince " + province + " §ais now part of " + overlord.getName());
		Player vassalLeader = Members.player(vassal.getLeader());
		if (vassalLeader != null) {
			vassalLeader.sendMessage(overlord.getName() + " §aaccepted province " + province);
		}
	}

	private static boolean wouldDissolve(Faction vassal, Title title, int province) {
		List<Title> realmTitles = TitleManager.getTitles(vassal);
		if (!realmTitles.contains(title)) return false;
		List<Integer> realm = new ArrayList<>(TitleManager.getProvinces(vassal));
		realm.remove(Integer.valueOf(province));
		return !title.canBeHeld(vassal, realm, realmTitles);
	}

	/** Why {@code vassal} cannot cede {@code province} to {@code overlord} now, or null when it can. */
	static String problem(Faction vassal, Faction overlord, int province) {
		if (overlord == null || !RelationManager.isOverlord(vassal, overlord)) {
			return NOT_A_VASSAL;
		}
		if (province <= 0 || !vassal.ownsProvince(province)) {
			return "§c" + vassal.getName() + " §cdoes not own this province!";
		}
		if (vassal.getCapital() == province) {
			return "§cA capital cannot be ceded.";
		}
		if (CivilWarBorderLock.isLocked(vassal) || CivilWarBorderLock.isLocked(overlord)) {
			return "§cBorders are frozen by a civil war; land cannot change hands.";
		}
		double cost = TitleManager.getClaimCost(overlord);
		if (overlord.getPrestige() < cost) {
			return "§c" + overlord.getName() + " §cneeds at least §f" + cost
					+ "§c prestige to hold another province §7(currently " + overlord.getPrestige() + ")";
		}
		if (TitleLoader.getByProvince(province) == null && CountyLand.mustFormCounty(overlord)) {
			return "§c" + overlord.getName() + " §chas " + CountyLand.claimCap()
					+ " connected untitled provinces and must form a county first!";
		}
		// Mirrors the title check that losing the province runs (Title.destroy over the vassal's realm):
		// a lost title, its own or a subject's, can drop a parent title, lower the vassal's rank and
		// release its own subjects.
		Title title = TitleLoader.getByProvince(province);
		if (title != null && wouldDissolve(vassal, title, province)) {
			return "§cCeding province " + province + " §cwould cost " + vassal.getName() + " §cthe title "
					+ title.getName() + "§c.";
		}
		List<Integer> gained = new ArrayList<>(overlord.getProvinces());
		gained.add(province);
		if (!overlord.getProvinceHandler().previewLegalProvinces(gained).contains(province)) {
			return "§cProvince " + province + " §cdoes not connect to " + overlord.getName() + "§c's realm.";
		}
		List<Integer> kept = new ArrayList<>(vassal.getProvinces());
		kept.remove(Integer.valueOf(province));
		Set<Integer> connected = vassal.getProvinceHandler().previewLegalProvinces(kept);
		List<Integer> cutOff = kept.stream().filter(id -> !connected.contains(id)).sorted().toList();
		if (!cutOff.isEmpty()) {
			return "§cCeding province " + province + " §cwould cut provinces " + cutOff
					+ " §coff from " + vassal.getName() + "§c's capital.";
		}
		return null;
	}
}
