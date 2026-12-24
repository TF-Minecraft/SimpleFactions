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
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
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
	static final Reply NOT_A_VASSAL = Reply.of("land.cede.not-a-vassal");
	static final Reply NO_LONGER_VALID = Reply.of("land.cede.invalid");

	private CedeService() {
	}

	/** Offers the province {@code vassal}'s leader stands in to the vassal's overlord. */
	public static void request(Player p, Faction vassal, int province) {
		Faction overlord = FactionManager.getByString(RelationManager.getOverlord(vassal));
		Reply problem = problem(vassal, overlord, province);
		if (problem != null) {
			problem.send(p);
			return;
		}
		Player leader = Members.player(overlord.getLeader());
		if (leader == null) {
			Texts.send(p, "land.cede.leader-offline", "faction", Texts.name(overlord.getName()));
			return;
		}
		if (RequestManager.hasRequest(leader)) {
			Texts.send(p, "request.busy");
			return;
		}
		Texts.send(leader, "land.cede.offer", "faction", Texts.name(vassal.getName()), "province", province);
		Texts.send(leader, "request.accept");
		Texts.send(leader, "request.timeout");
		Texts.send(p, "land.cede.offered", "province", province, "faction", Texts.name(overlord.getName()));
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
			NO_LONGER_VALID.send(p);
			return;
		}
		Reply problem = problem(vassal, overlord, province);
		if (problem != null) {
			problem.send(p);
			return;
		}
		InstallationTransferService.transfer(vassal, overlord, province);
		// Gain it before the vassal loses it, so land that connected through it stays connected.
		overlord.addProvince(province);
		FactionManager.getMap().unclaim(null, vassal, province);
		Texts.send(p, "land.cede.gained", "province", province, "faction", Texts.name(overlord.getName()));
		Player vassalLeader = Members.player(vassal.getLeader());
		if (vassalLeader != null) {
			Texts.send(vassalLeader, "land.cede.accepted", "faction", Texts.name(overlord.getName()), "province", province);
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
	static Reply problem(Faction vassal, Faction overlord, int province) {
		if (overlord == null || !RelationManager.isOverlord(vassal, overlord)) {
			return NOT_A_VASSAL;
		}
		if (province <= 0 || !vassal.ownsProvince(province)) {
			return Reply.of("land.cede.not-owned", "faction", Texts.name(vassal.getName()));
		}
		if (vassal.getCapital() == province) {
			return Reply.of("land.cede.capital");
		}
		if (CivilWarBorderLock.isLocked(vassal) || CivilWarBorderLock.isLocked(overlord)) {
			return Reply.of("land.cede.borders-frozen");
		}
		double cost = TitleManager.getClaimCost(overlord);
		if (overlord.getPrestige() < cost) {
			return Reply.of("land.cede.prestige", "faction", Texts.name(overlord.getName()),
					"needed", cost, "current", overlord.getPrestige());
		}
		if (TitleLoader.getByProvince(province) == null && CountyLand.mustFormCounty(overlord)) {
			return Reply.of("land.cede.form-county", "faction", Texts.name(overlord.getName()), "count", CountyLand.claimCap());
		}
		// Mirrors the title check that losing the province runs (Title.destroy over the vassal's realm):
		// a lost title, its own or a subject's, can drop a parent title, lower the vassal's rank and
		// release its own subjects.
		Title title = TitleLoader.getByProvince(province);
		if (title != null && wouldDissolve(vassal, title, province)) {
			return Reply.of("land.cede.costs-title", "province", province, "faction", Texts.name(vassal.getName()), "title", Texts.name(title.getName()));
		}
		List<Integer> gained = new ArrayList<>(overlord.getProvinces());
		gained.add(province);
		if (!overlord.getProvinceHandler().previewLegalProvinces(gained).contains(province)) {
			return Reply.of("land.cede.not-connected", "province", province, "faction", Texts.name(overlord.getName()));
		}
		List<Integer> kept = new ArrayList<>(vassal.getProvinces());
		kept.remove(Integer.valueOf(province));
		Set<Integer> connected = vassal.getProvinceHandler().previewLegalProvinces(kept);
		List<Integer> cutOff = kept.stream().filter(id -> !connected.contains(id)).sorted().toList();
		if (!cutOff.isEmpty()) {
			return Reply.of("land.cede.cuts-off", "province", province, "provinces", cutOff, "faction", Texts.name(vassal.getName()));
		}
		return null;
	}
}
