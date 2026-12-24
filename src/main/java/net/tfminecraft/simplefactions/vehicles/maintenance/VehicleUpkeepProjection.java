package net.tfminecraft.simplefactions.vehicles.maintenance;


import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleOwnershipQueries;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.player.income.PlayerCashflow;
import net.tfminecraft.simplefactions.player.income.PlayerLedger;
import net.tfminecraft.simplefactions.government.proposal.FeeKind;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.fees.VehicleFeeService;

public final class VehicleUpkeepProjection {
    private VehicleUpkeepProjection() {}

    /** What one vehicle costs its payer a day: its upkeep and the realm's tax on it. */
    public record VehicleCost(String vehicle, String typeId, double upkeep, double tax) {
        public double total() {
            return upkeep + tax;
        }
    }

    public static double projectedDailyUpkeep(UUID playerUuid) {
        if (playerUuid == null) {
            return 0.0;
        }
        return projected(playerUuid, SimpleFactions.getVehicleRegistry(), false);
    }

    public static double projectedDailyUpkeep(String playerName, PlayerVehicleRegistry registry) {
        return projected(character(playerName), registry, false);
    }

    public static double projectedDailyTax(String playerName, PlayerVehicleRegistry registry) {
        return projected(character(playerName), registry, true);
    }

    private static UUID character(String name) {
        UUID character = Members.characterId(name);
        if (character != null) return character;
        if (name == null || name.isBlank() || org.bukkit.Bukkit.getServer() == null) return null;
        return Members.session(org.bukkit.Bukkit.getPlayerExact(name)).map(session -> session.ref().characterId()).orElse(null);
    }

    /**
     * Upkeep and tax for several characters in one pass, from one listing of the personal vehicles.
     * The listing is fetched when a projection first needs it, as a single projection does.
     */
    public static final class Pass {
        private final PlayerVehicleRegistry registry;
        private List<VehicleOwnershipQueries.PersonalVehicle> vehicles;

        public Pass(PlayerVehicleRegistry registry) {
            this.registry = registry;
        }

        public double dailyUpkeep(String playerName) {
            return projected(character(playerName), registry, false, this::vehicles);
        }

        public double dailyTax(String playerName) {
            return projected(character(playerName), registry, true, this::vehicles);
        }

        /** The vehicles behind {@link #dailyUpkeep} and {@link #dailyTax}, without those that cost nothing. */
        public List<VehicleCost> costs(String playerName) {
            UUID character = character(playerName);
            List<VehicleCost> costs = new ArrayList<>();
            for (var vehicle : paidBy(character, registry, this::vehicles)) {
                var cost = new VehicleCost(vehicle.vehicle(), vehicle.typeId(),
                        VehiclesConfigLoader.getUpkeep(vehicle.typeId()), tax(character, vehicle.typeId()));
                if (cost.total() > 0.0) costs.add(cost);
            }
            return costs;
        }

        private List<VehicleOwnershipQueries.PersonalVehicle> vehicles() {
            if (vehicles == null) vehicles = VehicleOwnershipQueries.allPersonalVehicles(registry);
            return vehicles;
        }
    }

    private static double projected(UUID character, PlayerVehicleRegistry registry, boolean tax) {
        return projected(character, registry, tax, () -> VehicleOwnershipQueries.allPersonalVehicles(registry));
    }

    private static double projected(UUID character, PlayerVehicleRegistry registry, boolean tax,
            Supplier<List<VehicleOwnershipQueries.PersonalVehicle>> vehicles) {
        double total = 0;
        for (var vehicle : paidBy(character, registry, vehicles)) {
            total += tax ? tax(character, vehicle.typeId()) : VehiclesConfigLoader.getUpkeep(vehicle.typeId());
        }
        return Formatter.formatDouble(total);
    }

    /** The personal vehicles this character pays for; the listing is only fetched for a known character. */
    private static List<VehicleOwnershipQueries.PersonalVehicle> paidBy(UUID character, PlayerVehicleRegistry registry,
            Supplier<List<VehicleOwnershipQueries.PersonalVehicle>> vehicles) {
        if (character == null || registry == null) return List.of();
        return vehicles.get().stream()
                .filter(vehicle -> registry.getByVehicleUuid(vehicle.vehicle())
                        .filter(row -> character.equals(row.getPlayerUuid())).isPresent())
                .toList();
    }

    private static double tax(UUID character, String typeId) {
        var quote = VehicleFeeService.quote(FeeKind.VEHICLE_TAX, Members.key(character), typeId);
        return quote == null ? 0.0 : quote.amount();
    }

    /** Settled tax once the day has charged it, otherwise the projected tax. */
    public static double displayVehicleTax(PlayerLedger ledger, UUID playerUuid) {
        if (ledger == null) {
            return 0.0;
        }
        double settled = ledger.getAmount(PlayerCashflow.VEHICLE_TAX);
        if (settled != 0.0 || ledger.getAmount(PlayerCashflow.VEHICLE_UPKEEP) != 0.0 || playerUuid == null) {
            return settled;
        }
        double projected = projected(playerUuid, SimpleFactions.getVehicleRegistry(), true);
        return projected > 0.0 ? -projected : 0.0;
    }

    public static double displayVehicleExpense(PlayerLedger ledger, UUID playerUuid) {
        if (ledger == null) {
            return 0.0;
        }
        double settled = ledger.getAmount(PlayerCashflow.VEHICLE_UPKEEP);
        if (settled != 0.0) {
            return settled;
        }
        double projected = projectedDailyUpkeep(playerUuid);
        return projected > 0.0 ? -projected : 0.0;
    }

    public static double displayNetDaily(PlayerLedger ledger, UUID playerUuid) {
        if (ledger == null) {
            return 0.0;
        }
        double net = ledger.getNetDaily();
        double settledVehicle = ledger.getAmount(PlayerCashflow.VEHICLE_UPKEEP);
        double displayVehicle = displayVehicleExpense(ledger, playerUuid);
        if (settledVehicle == 0.0 && displayVehicle < 0.0) {
            net += displayVehicle;
        }
        double settledTax = ledger.getAmount(PlayerCashflow.VEHICLE_TAX);
        double displayTax = displayVehicleTax(ledger, playerUuid);
        if (settledTax == 0.0 && displayTax < 0.0) {
            net += displayTax;
        }
        return net;
    }
}
