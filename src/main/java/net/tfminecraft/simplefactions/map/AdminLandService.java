package net.tfminecraft.simplefactions.map;

import java.util.ArrayList;
import java.util.List;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.installation.InstallationTransferService;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarCopy;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;

/**
 * Staff overrides for land: hand a province to a realm, or unseat a guild capital.
 * Both skip prestige, caps and border rules, but still leave every realm's claims valid.
 */
public final class AdminLandService {
	private AdminLandService() {
	}

	/** Gives {@code province} to {@code to}, taking it from its current owner if needed. */
	public static List<Reply> forceClaim(Faction to, int province) {
		List<Reply> lines = new ArrayList<>();
		if (province <= 0) {
			lines.add(Reply.of("land.admin.no-province"));
			return lines;
		}
		Province site = SimpleFactions.getInstance().getProvinceManager().get(province);
		if (site == null || !site.isValid() || site.isSea()) {
			lines.add(Reply.of("land.admin.no-province"));
			return lines;
		}
		if (to.ownsProvince(province)) {
			lines.add(Reply.of("land.admin.already-owns", "faction", Texts.name(to.getName()), "province", province));
			return lines;
		}
		if (CivilWarBorderLock.isLocked(to)) {
			lines.add(CivilWarCopy.CANNOT_CLAIM);
			return lines;
		}
		Faction owner = FactionManager.getByProvince(province);
		if (owner != null) {
			if (owner.getCapital() == province) {
				lines.add(Reply.of("land.admin.is-capital", "province", province, "faction", Texts.name(owner.getName())));
				return lines;
			}
			if (CivilWarBorderLock.isLocked(owner)) {
				lines.add(CivilWarCopy.CANNOT_STEAL);
				return lines;
			}
			InstallationTransferService.transfer(owner, to, province);
			// Gain it before the owner loses it, so land that connected through it stays connected.
			to.addProvince(province);
			FactionManager.getMap().unclaim(null, owner, province);
			lines.add(Reply.of("land.admin.taken", "province", province, "faction", Texts.name(owner.getName())));
		} else {
			to.addProvince(province);
		}
		lines.add(Reply.of("land.admin.given", "province", province, "faction", Texts.name(to.getName())));
		if (!to.getProvinceHandler().previewLegalProvinces(to.getProvinces()).contains(province)) {
			lines.add(Reply.of("land.admin.not-connected", "faction", Texts.name(to.getName())));
		}
		return lines;
	}

	/** Unseats a guild's capital and drops any land that only that capital was holding. */
	public static List<Reply> forceRemoveCapital(Guild guild) {
		List<Reply> lines = new ArrayList<>();
		Faction faction = guild.getFaction();
		if (!guild.hasCapital()) {
			lines.add(Reply.of("land.admin.no-capital", "guild", Texts.name(guild.getName())));
			return lines;
		}
		int capital = guild.getCapital();
		if (guild.isBase() || capital == faction.getCapital()) {
			lines.add(Reply.of("land.admin.is-faction-capital", "province", capital, "faction", Texts.name(faction.getName())));
			return lines;
		}
		if (CivilWarBorderLock.isLocked(faction)) {
			lines.add(CivilWarCopy.CANNOT_UNCLAIM);
			return lines;
		}
		List<Integer> before = new ArrayList<>(faction.getProvinces());
		guild.setCapital(-1);
		faction.getProvinceHandler().revalidateClaims();
		before.removeAll(faction.getProvinces());
		lines.add(Reply.of("land.admin.capital-removed", "guild", Texts.name(guild.getName()), "province", capital));
		if (!before.isEmpty()) {
			lines.add(Reply.of("land.admin.cut-off", "faction", Texts.name(faction.getName()), "provinces", before));
		}
		return lines;
	}
}
