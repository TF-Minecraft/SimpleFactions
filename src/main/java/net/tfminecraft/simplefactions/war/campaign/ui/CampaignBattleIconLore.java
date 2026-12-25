package net.tfminecraft.simplefactions.war.campaign.ui;

import net.tfminecraft.simplefactions.war.wounds.WarWounds;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.tfminecraft.simplefactions.army.Military;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.war.campaign.runtime.pick.BattleInstallationPickService;
import net.tfminecraft.simplefactions.war.campaign.runtime.pick.BattleSiegeFortService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.Participant;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.messages.MenuText;

final class CampaignBattleIconLore {
	private static final List<String> VEHICLE_CATEGORY_ORDER = List.of("ships", "aircraft", "land_vehicles");
	private static final Map<String, String> VEHICLE_CATEGORY_LABELS = Map.of(
			"ships", "menu.campaign.ships",
			"aircraft", "menu.campaign.aircraft", "land_vehicles", "menu.campaign.land-vehicles");

	private CampaignBattleIconLore() {}

	static void appendSoldiers(List<String> lore, War war) {
		if (lore == null || war == null) {
			return;
		}
		MenuText.add(lore, "menu.campaign.attackers", "count", countSoldiers(war.getAttackers()));
		MenuText.add(lore, "menu.campaign.defenders", "count", countSoldiers(war.getDefenders()));
	}

	static void appendVehiclesIfLocked(List<String> lore, War war) {
		if (lore == null || war == null) {
			return;
		}
		if (!BattleInstallationPickService.isLocked(war, CampaignClock.now())) {
			return;
		}
		if (SimpleFactions.getInstance() == null) {
			return;
		}
		PlayerVehicleRegistry registry = SimpleFactions.getVehicleRegistry();
		if (registry == null) {
			return;
		}
		Map<String, Map<String, Integer>> counts = new LinkedHashMap<>();
		for (String category : VEHICLE_CATEGORY_ORDER) {
			counts.put(category, new TreeMap<>());
		}
		// An older record with no faction id can match two same-named picks, so count it once.
		Set<String> counted = new java.util.HashSet<>();
		for (Map.Entry<String, String> picked : inPlayInstallations(war)) {
			for (PlayerVehicleRecord record : registry.getByInstallation(picked.getKey(), picked.getValue())) {
				if (record == null || record.getVehicleTypeId() == null || !counted.add(record.getVehicleUuid())) {
					continue;
				}
				if (!VehiclesConfigLoader.showsOnUpcomingBattleIcon(record.getVehicleTypeId())) {
					continue;
				}
				String category = VehiclesConfigLoader.getCategoryId(record.getVehicleTypeId()).orElse("");
				Map<String, Integer> byType = counts.get(category);
				if (byType == null) {
					continue;
				}
				String typeId = record.getVehicleTypeId().toLowerCase(Locale.ROOT);
				byType.put(typeId, byType.getOrDefault(typeId, 0) + 1);
			}
		}
		boolean any = counts.values().stream().anyMatch(map -> !map.isEmpty());
		if (!any) {
			return;
		}
		MenuText.add(lore, "menu.campaign.vehicles");
		for (String category : VEHICLE_CATEGORY_ORDER) {
			Map<String, Integer> byType = counts.get(category);
			if (byType == null || byType.isEmpty()) {
				continue;
			}
			MenuText.add(lore, VEHICLE_CATEGORY_LABELS.get(category));
			for (Map.Entry<String, Integer> entry : byType.entrySet()) {
				MenuText.add(lore, "menu.campaign.vehicle", "vehicle", entry.getKey(), "count", entry.getValue());
			}
		}
	}

	static int countSoldiers(Side side) {
		if (side == null || side.getMainParticipants() == null) {
			return 0;
		}
		int total = 0;
		for (Participant participant : side.getMainParticipants()) {
			total += countMilitary(participant.getLeader());
			if (participant.getSubjects() != null) {
				for (Faction subject : participant.getSubjects()) {
					total += countMilitary(subject);
				}
			}
			for (Faction secondary : participant.getJoinedSecondaries()) {
				total += countMilitary(secondary);
			}
		}
		return total;
	}

	private static int countMilitary(Faction faction) {
		if (faction == null || faction.getMilitary() == null) {
			return 0;
		}
		Military military = faction.getMilitary();
		int total = 0;
		for (Regiment regiment : military.getRegiments()) {
			if (regiment == null || regiment.isLevy() || regiment.isEquipment()) {
				continue;
			}
			total += Math.max(0, WarWounds.availableSlots(faction, regiment));
		}
		return total;
	}

	/** Faction id and installation id pairs, including the fort on the scheduled province. */
	private static Set<Map.Entry<String, String>> inPlayInstallations(War war) {
		Set<Map.Entry<String, String>> picked = new LinkedHashSet<>();
		if (war.getBattleInstallationPicks() != null) {
			for (Map.Entry<String, ? extends Set<String>> factionPicks : war.getBattleInstallationPicks().entrySet()) {
				if (factionPicks.getValue() == null) {
					continue;
				}
				for (String installationId : factionPicks.getValue()) {
					picked.add(new java.util.AbstractMap.SimpleImmutableEntry<>(factionPicks.getKey(), installationId));
				}
			}
		}
		BattleSiegeFortService.currentSiegeFortOwner(war).ifPresent(owner ->
				BattleSiegeFortService.currentSiegeFortInstallationId(war).ifPresent(id ->
						picked.add(new java.util.AbstractMap.SimpleImmutableEntry<>(owner.getId(), id))));
		return picked;
	}

}
