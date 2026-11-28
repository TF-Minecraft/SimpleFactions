package net.tfminecraft.simplefactions.objects.request;

import net.tfminecraft.simplefactions.objects.Faction;

/** A vassal's offer of one of its provinces, waiting on its overlord's leader. */
public final class CedeRequest extends Request {
	private final Faction vassal;
	private final Faction overlord;
	private final int province;

	public CedeRequest(Faction vassal, Faction overlord, int province) {
		super(vassal.getOrCreateMainGuild());
		this.vassal = vassal;
		this.overlord = overlord;
		this.province = province;
	}

	public Faction getVassal() {
		return vassal;
	}

	public Faction getOverlord() {
		return overlord;
	}

	public int getProvince() {
		return province;
	}
}
