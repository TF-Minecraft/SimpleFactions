package net.tfminecraft.simplefactions.objects;

import org.bukkit.Location;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattlePlacementValidator;

public final class BankPlacementValidator {
	private static final Reply PROVINCE_RESOLVE_ERROR = Reply.of("common.province-unresolved");
	private static final Reply NO_PROVINCE_ERROR = Reply.of("common.no-province");
	private static final Reply GUILD_CAPITAL_ERROR = Reply.of("treasury.bank-guild-capital");
	private static final Reply FACTION_CAPITAL_ERROR = Reply.of("treasury.bank-faction-capital");

	private BankPlacementValidator() {
	}

	public static Reply failureReasonForGuild(Guild guild, Location location) {
		return failureReasonForGuild(guild, BattlePlacementValidator.provinceAt(location));
	}

	public static Reply failureReasonForFaction(Faction faction, Location location) {
		return failureReasonForFaction(faction, BattlePlacementValidator.provinceAt(location));
	}

	public static Reply failureReasonForGuild(Guild guild, int provinceAtLocation) {
		if (guild == null || !guild.hasCapital()) {
			return null;
		}
		int capital = guild.getCapital();
		if (capital <= 0) {
			return null;
		}
		return failureReasonForCapital(capital, provinceAtLocation, GUILD_CAPITAL_ERROR);
	}

	public static Reply failureReasonForFaction(Faction faction, int provinceAtLocation) {
		if (faction == null || !faction.hasCapital()) {
			return null;
		}
		int capital = faction.getCapital();
		if (capital <= 0) {
			return null;
		}
		return failureReasonForCapital(capital, provinceAtLocation, FACTION_CAPITAL_ERROR);
	}

	private static Reply failureReasonForCapital(int capital, int provinceAtLocation, Reply wrongProvinceMessage) {
		if (provinceAtLocation == -2) {
			return PROVINCE_RESOLVE_ERROR;
		}
		if (provinceAtLocation <= 0) {
			return NO_PROVINCE_ERROR;
		}
		if (provinceAtLocation != capital) {
			return wrongProvinceMessage;
		}
		return null;
	}
}
